package com.alzu.assistanthub;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Local store on the phone. Nothing leaves the device. */
final class HubDb extends SQLiteOpenHelper {

    static final long KEEP_MS = 30L * 24 * 60 * 60 * 1000;
    private static final long DEDUPE_MS = 24L * 60 * 60 * 1000;

    private static HubDb instance;

    static synchronized HubDb get(Context c) {
        if (instance == null) instance = new HubDb(c.getApplicationContext());
        return instance;
    }

    private HubDb(Context c) {
        super(c, "hub.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE items (_id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, pkg TEXT, uid INTEGER, "
                + "label TEXT, title TEXT, body TEXT, account TEXT, prio INTEGER, prio_manual INTEGER DEFAULT 0, "
                + "project TEXT, is_read INTEGER DEFAULT 0, waited INTEGER DEFAULT 0, sig TEXT)");
        db.execSQL("CREATE INDEX idx_sig ON items(sig)");
        db.execSQL("CREATE INDEX idx_ts ON items(ts)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {}

    static String signature(Item it) {
        return it.pkg + "#" + it.userId + "#" + (it.title == null ? "" : it.title) + "#"
                + (it.body == null ? "" : it.body).hashCode();
    }

    /** Saves the item; returns its id, or -1 when the same update was already caught in the last day. */
    synchronized long insert(Item it) {
        SQLiteDatabase db = getWritableDatabase();
        String sig = signature(it);
        Cursor c = db.rawQuery("SELECT _id FROM items WHERE sig=? AND ts>? LIMIT 1",
                new String[]{sig, String.valueOf(it.ts - DEDUPE_MS)});
        try {
            if (c.moveToFirst()) return -1;
        } finally {
            c.close();
        }
        ContentValues v = new ContentValues();
        v.put("ts", it.ts);
        v.put("pkg", it.pkg);
        v.put("uid", it.userId);
        v.put("label", it.label);
        v.put("title", it.title);
        v.put("body", it.body);
        v.put("account", it.account);
        v.put("prio", it.prio);
        v.put("project", it.project);
        v.put("waited", it.waitedFor ? 1 : 0);
        v.put("sig", sig);
        long id = db.insert("items", null, v);
        db.delete("items", "ts<?", new String[]{String.valueOf(System.currentTimeMillis() - KEEP_MS)});
        return id;
    }

    static final int VIEW_ALL = 0;
    static final int VIEW_URGENT = 1;
    static final int VIEW_UNREAD = 2;

    /** Unread first, then highest priority, then newest. */
    synchronized List<Item> query(int view, String sourceKey, String project) {
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        if (view == VIEW_URGENT) where.append(" AND prio>=2");
        if (view == VIEW_UNREAD) where.append(" AND is_read=0");
        if (sourceKey != null) {
            int i = sourceKey.lastIndexOf('#');
            where.append(" AND pkg=? AND uid=?");
            args.add(sourceKey.substring(0, i));
            args.add(sourceKey.substring(i + 1));
        }
        if (project != null) {
            where.append(" AND project=?");
            args.add(project);
        }
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM items WHERE " + where
                        + " ORDER BY is_read ASC, prio DESC, ts DESC LIMIT 500",
                args.toArray(new String[0]));
        List<Item> out = new ArrayList<>();
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    synchronized Set<String> sourcesPresent() {
        Set<String> out = new LinkedHashSet<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT pkg, uid, MAX(ts) m FROM items GROUP BY pkg, uid ORDER BY m DESC", null);
        try {
            while (c.moveToNext()) out.add(Prefs.sourceKey(c.getString(0), c.getInt(1)));
        } finally {
            c.close();
        }
        return out;
    }

    synchronized int[] counts() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT SUM(CASE WHEN is_read=0 THEN 1 ELSE 0 END), "
                        + "SUM(CASE WHEN is_read=0 AND prio>=2 THEN 1 ELSE 0 END) FROM items", null);
        try {
            if (c.moveToFirst()) return new int[]{c.getInt(0), c.getInt(1)};
        } finally {
            c.close();
        }
        return new int[]{0, 0};
    }

    synchronized void setRead(long id, boolean read) {
        ContentValues v = new ContentValues();
        v.put("is_read", read ? 1 : 0);
        getWritableDatabase().update("items", v, "_id=?", new String[]{String.valueOf(id)});
    }

    synchronized void markAllRead() {
        ContentValues v = new ContentValues();
        v.put("is_read", 1);
        getWritableDatabase().update("items", v, "is_read=0", null);
    }

    synchronized void setPriority(long id, int prio) {
        ContentValues v = new ContentValues();
        v.put("prio", prio);
        v.put("prio_manual", 1);
        getWritableDatabase().update("items", v, "_id=?", new String[]{String.valueOf(id)});
    }

    synchronized void delete(long id) {
        getWritableDatabase().delete("items", "_id=?", new String[]{String.valueOf(id)});
    }

    synchronized int clearRead() {
        return getWritableDatabase().delete("items", "is_read=1", null);
    }

    /** Re-sorts everything after the priority words or projects change. Manual priorities are kept. */
    synchronized void reapplyRules(Prefs p) {
        SQLiteDatabase db = getWritableDatabase();
        Cursor c = db.rawQuery("SELECT * FROM items", null);
        db.beginTransaction();
        try {
            while (c.moveToNext()) {
                Item it = read(c);
                ContentValues v = new ContentValues();
                if (!it.prioManual && !it.waitedFor) v.put("prio", Rules.priority(p, it.fullText()));
                v.put("project", Rules.project(p, it.fullText() + "\n" + (it.account == null ? "" : it.account)));
                db.update("items", v, "_id=?", new String[]{String.valueOf(it.id)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            c.close();
        }
    }

    private static Item read(Cursor c) {
        Item it = new Item();
        it.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        it.ts = c.getLong(c.getColumnIndexOrThrow("ts"));
        it.pkg = c.getString(c.getColumnIndexOrThrow("pkg"));
        it.userId = c.getInt(c.getColumnIndexOrThrow("uid"));
        it.label = c.getString(c.getColumnIndexOrThrow("label"));
        it.title = c.getString(c.getColumnIndexOrThrow("title"));
        it.body = c.getString(c.getColumnIndexOrThrow("body"));
        it.account = c.getString(c.getColumnIndexOrThrow("account"));
        it.prio = c.getInt(c.getColumnIndexOrThrow("prio"));
        it.prioManual = c.getInt(c.getColumnIndexOrThrow("prio_manual")) == 1;
        it.project = c.getString(c.getColumnIndexOrThrow("project"));
        it.read = c.getInt(c.getColumnIndexOrThrow("is_read")) == 1;
        it.waitedFor = c.getInt(c.getColumnIndexOrThrow("waited")) == 1;
        return it;
    }
}
