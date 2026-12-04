package com.alzu.assistanthub;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The one feed: every assistant's updates, most urgent and unread first. */
public class MainActivity extends Activity {

    private HubDb db;
    private Prefs prefs;

    private LinearLayout setupBox;
    private TextView summary;
    private TextView waitingLine;
    private LinearLayout filterRow;
    private LinearLayout projectRow;
    private HorizontalScrollView projectScroll;
    private TextView emptyView;
    private final FeedAdapter adapter = new FeedAdapter();

    private int view = HubDb.VIEW_ALL;
    private String sourceKey = null;
    private String project = null;

    private final BroadcastReceiver changed = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            refresh();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        db = HubDb.get(this);
        prefs = new Prefs(this);
        Alerts.ensureChannels(this);
        setTitle("Assistant Hub");

        int pad = Ui.dp(this, 12);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        setupBox = new LinearLayout(this);
        setupBox.setOrientation(LinearLayout.VERTICAL);
        setupBox.setPadding(pad, pad, pad, pad);
        root.addView(setupBox);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(pad, Ui.dp(this, 8), pad, 0);
        summary = Ui.text(this, "", 15, true);
        top.addView(summary);
        waitingLine = Ui.text(this, "", 14, false);
        waitingLine.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        waitingLine.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickWaiting();
            }
        });
        top.addView(waitingLine);
        root.addView(top);

        HorizontalScrollView fs = new HorizontalScrollView(this);
        fs.setHorizontalScrollBarEnabled(false);
        filterRow = new LinearLayout(this);
        filterRow.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 4));
        fs.addView(filterRow);
        root.addView(fs);

        projectScroll = new HorizontalScrollView(this);
        projectScroll.setHorizontalScrollBarEnabled(false);
        projectRow = new LinearLayout(this);
        projectRow.setPadding(pad, Ui.dp(this, 2), pad, Ui.dp(this, 6));
        projectScroll.addView(projectRow);
        root.addView(projectScroll);

        emptyView = Ui.text(this, "", 15, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(Ui.dp(this, 32), Ui.dp(this, 48), Ui.dp(this, 32), 0);
        root.addView(emptyView);

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setDividerHeight(Ui.dp(this, 1));
        list.setOnItemClickListener((parent, v, pos, id) -> open(adapter.items.get(pos)));
        list.setOnItemLongClickListener((parent, v, pos, id) -> {
            actions(adapter.items.get(pos));
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(HubListenerService.ACTION_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(changed, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(changed, f);
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(changed);
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------- screen

    private void refresh() {
        buildSetup();

        int[] counts = db.counts();
        summary.setText(counts[0] == 0 ? "All caught up"
                : counts[0] + " unread" + (counts[1] > 0 ? " · " + counts[1] + " urgent" : ""));

        Set<String> waiting = prefs.waiting();
        if (waiting.isEmpty()) {
            waitingLine.setText("Waiting on an answer? Tap here to get alerted the moment it lands.");
            waitingLine.setTextColor(0xFF888888);
        } else {
            List<String> names = new ArrayList<>();
            for (String k : waiting) names.add(labelFor(k));
            waitingLine.setText("Waiting on: " + TextUtils.join(", ", names) + "  (tap to change)");
            waitingLine.setTextColor(Ui.ACCENT);
        }

        buildFilters();
        adapter.items = db.query(view, sourceKey, project);
        adapter.notifyDataSetChanged();

        if (!adapter.items.isEmpty()) emptyView.setVisibility(View.GONE);
        else {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText(listenerEnabled()
                    ? "Nothing here yet. New updates from your assistants will show up here."
                    : "Turn on notification access above so the hub can catch your assistants' updates.");
        }
    }

    private void buildSetup() {
        setupBox.removeAllViews();
        boolean access = listenerEnabled();
        boolean alerts = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        if (access && alerts) {
            setupBox.setVisibility(View.GONE);
            return;
        }
        setupBox.setVisibility(View.VISIBLE);
        setupBox.setBackground(Ui.round(this, 0x22E2553D, 0));
        if (!access) {
            setupBox.addView(Ui.text(this, "Step 1: let the hub read notifications", 16, true));
            TextView t = Ui.text(this, "Tap the button, find Assistant Hub and switch it on. If the switch is greyed out "
                    + "or Samsung says the setting is restricted, tap App info, then the ⋮ menu, then "
                    + "\"Allow restricted settings\", and try again.", 14, false);
            t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
            setupBox.addView(t);
            LinearLayout row = new LinearLayout(this);
            row.addView(button("Notification access", v ->
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
            row.addView(button("App info", v -> startActivity(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))));
            setupBox.addView(row);
        }
        if (!alerts) {
            setupBox.addView(Ui.text(this, "Allow the hub's own alerts", 16, true));
            setupBox.addView(button("Allow alerts", v ->
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1)));
        }
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private void buildFilters() {
        filterRow.removeAllViews();
        addChip(filterRow, "All", view == HubDb.VIEW_ALL && sourceKey == null, Ui.ACCENT, v -> {
            view = HubDb.VIEW_ALL;
            sourceKey = null;
            refresh();
        });
        addChip(filterRow, "Urgent", view == HubDb.VIEW_URGENT, Rules.priorityColor(Rules.URGENT), v -> {
            view = view == HubDb.VIEW_URGENT ? HubDb.VIEW_ALL : HubDb.VIEW_URGENT;
            refresh();
        });
        addChip(filterRow, "Unread", view == HubDb.VIEW_UNREAD, Ui.ACCENT, v -> {
            view = view == HubDb.VIEW_UNREAD ? HubDb.VIEW_ALL : HubDb.VIEW_UNREAD;
            refresh();
        });
        for (final String key : db.sourcesPresent()) {
            String pkg = key.substring(0, key.lastIndexOf('#'));
            addChip(filterRow, labelFor(key), key.equals(sourceKey), Sources.color(pkg), v -> {
                sourceKey = key.equals(sourceKey) ? null : key;
                refresh();
            });
        }

        projectRow.removeAllViews();
        List<Rules.Project> projects = Rules.parseProjects(prefs.projects());
        projectScroll.setVisibility(projects.isEmpty() ? View.GONE : View.VISIBLE);
        if (!projects.isEmpty()) {
            TextView lbl = Ui.text(this, "Projects ", 13, true);
            lbl.setGravity(Gravity.CENTER_VERTICAL);
            projectRow.addView(lbl, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        for (final Rules.Project pr : projects) {
            addChip(projectRow, pr.name, pr.name.equals(project), 0xFF1F2A44, v -> {
                project = pr.name.equals(project) ? null : pr.name;
                refresh();
            });
        }
    }

    private void addChip(LinearLayout row, String label, boolean selected, int color, View.OnClickListener l) {
        TextView c = Ui.chip(this, label, selected, color);
        c.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Ui.dp(this, 8));
        row.addView(c, lp);
    }

    private String labelFor(String key) {
        int i = key.lastIndexOf('#');
        return Sources.label(this, key.substring(0, i), Integer.parseInt(key.substring(i + 1)));
    }

    private boolean listenerEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        String me = new ComponentName(this, HubListenerService.class).flattenToString();
        String meShort = new ComponentName(this, HubListenerService.class).flattenToShortString();
        return flat.contains(me) || flat.contains(meShort);
    }

    // ---------------------------------------------------------------- actions

    /** Opens the exact chat in the assistant's own app when possible, otherwise just the app. */
    private void open(Item it) {
        db.setRead(it.id, true);
        PendingIntent pi = IntentCache.get(it.id);
        if (pi != null) {
            try {
                Bundle opts = null;
                if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions ao = ActivityOptions.makeBasic();
                    ao.setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    opts = ao.toBundle();
                }
                pi.send(this, 0, null, null, null, null, opts);
                refresh();
                return;
            } catch (Exception ignored) {
                // falls through to opening the app
            }
        }
        if (it.userId != 0 && openInOtherProfile(it)) {
            refresh();
            return;
        }
        Intent li = getPackageManager().getLaunchIntentForPackage(it.pkg);
        if (li != null) {
            if (it.userId != 0) {
                Toast.makeText(this, "Opened the main " + Sources.appLabel(this, it.pkg)
                        + ". Switch to your second account there.", Toast.LENGTH_LONG).show();
            }
            startActivity(li);
        } else {
            showFull(it);
        }
        refresh();
    }

    private boolean openInOtherProfile(Item it) {
        try {
            LauncherApps la = getSystemService(LauncherApps.class);
            if (la == null) return false;
            for (UserHandle uh : la.getProfiles()) {
                if (uh.hashCode() != it.userId) continue;
                List<LauncherActivityInfo> acts = la.getActivityList(it.pkg, uh);
                if (acts != null && !acts.isEmpty()) {
                    la.startMainActivity(acts.get(0).getComponentName(), uh, null, null);
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void actions(final Item it) {
        final String[] opts = {
                "Show full text",
                it.read ? "Mark as unread" : "Mark as read",
                "Make urgent",
                "Make important",
                "Make normal",
                "Copy text",
                "Delete"};
        new AlertDialog.Builder(this)
                .setTitle(it.label)
                .setItems(opts, (d, which) -> {
                    switch (which) {
                        case 0: showFull(it); break;
                        case 1: db.setRead(it.id, !it.read); break;
                        case 2: db.setPriority(it.id, Rules.URGENT); break;
                        case 3: db.setPriority(it.id, Rules.IMPORTANT); break;
                        case 4: db.setPriority(it.id, Rules.NORMAL); break;
                        case 5: copy(it); break;
                        case 6: db.delete(it.id); break;
                        default: break;
                    }
                    refresh();
                })
                .show();
    }

    private void showFull(Item it) {
        db.setRead(it.id, true);
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(it.title)) sb.append(it.title).append("\n\n");
        if (!TextUtils.isEmpty(it.body)) sb.append(it.body).append("\n\n");
        sb.append(DateUtils.formatDateTime(this, it.ts,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME));
        if (!TextUtils.isEmpty(it.account)) sb.append("\n").append(it.account);
        sb.append("\nPriority: ").append(Rules.priorityName(it.prio));
        if (!TextUtils.isEmpty(it.project)) sb.append("\nProject: ").append(it.project);
        new AlertDialog.Builder(this)
                .setTitle(it.label)
                .setMessage(sb.toString())
                .setPositiveButton("Open app", (d, w) -> open(it))
                .setNegativeButton("Close", null)
                .show();
    }

    private void copy(Item it) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(it.label, it.fullText().trim()));
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    /** "I'm waiting on an answer from..." Pick assistants; the next update from each rings loudly. */
    private void pickWaiting() {
        Set<String> candidates = new LinkedHashSet<>();
        for (Sources.Src s : Sources.KNOWN) {
            if (prefs.isWatched(s.pkg)) candidates.add(Prefs.sourceKey(s.pkg, 0));
        }
        for (String p : prefs.customPkgs()) candidates.add(Prefs.sourceKey(p, 0));
        candidates.addAll(prefs.seenSources());
        final List<String> keys = new ArrayList<>(candidates);
        final Set<String> chosen = prefs.waiting();
        String[] labels = new String[keys.size()];
        boolean[] checked = new boolean[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            labels[i] = labelFor(keys.get(i));
            checked[i] = chosen.contains(keys.get(i));
        }
        new AlertDialog.Builder(this)
                .setTitle("Waiting on an answer from")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> {
                    if (isChecked) chosen.add(keys.get(which));
                    else chosen.remove(keys.get(which));
                })
                .setPositiveButton("Save", (d, w) -> {
                    prefs.setWaiting(chosen);
                    refresh();
                })
                .setNeutralButton("Clear all", (d, w) -> {
                    prefs.setWaiting(new LinkedHashSet<String>());
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------------------------------------------------------------- menu

    @Override
    public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "Settings").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        m.add(0, 2, 1, "I'm waiting on…");
        m.add(0, 3, 2, "Mark all read");
        m.add(0, 4, 3, "Clear read items");
        m.add(0, 5, 4, "Test alert");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem mi) {
        switch (mi.getItemId()) {
            case 1: startActivity(new Intent(this, SettingsActivity.class)); return true;
            case 2: pickWaiting(); return true;
            case 3: db.markAllRead(); refresh(); return true;
            case 4:
                int n = db.clearRead();
                Toast.makeText(this, "Cleared " + n, Toast.LENGTH_SHORT).show();
                refresh();
                return true;
            case 5: Alerts.test(this); return true;
            default: return super.onOptionsItemSelected(mi);
        }
    }

    // ---------------------------------------------------------------- list

    private final class FeedAdapter extends BaseAdapter {
        List<Item> items = new ArrayList<>();

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return items.get(i).id; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Context c = MainActivity.this;
            Row row;
            if (convert == null) {
                row = new Row(c);
                convert = row.root;
                convert.setTag(row);
            } else {
                row = (Row) convert.getTag();
            }
            row.bind(items.get(pos));
            return convert;
        }
    }

    private static final class Row {
        final LinearLayout root;
        final View bar;
        final TextView head;
        final TextView title;
        final TextView body;

        Row(Context c) {
            root = new LinearLayout(c);
            root.setOrientation(LinearLayout.HORIZONTAL);
            bar = new View(c);
            root.addView(bar, new LinearLayout.LayoutParams(Ui.dp(c, 6), ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            int p = Ui.dp(c, 12);
            col.setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 10));
            head = Ui.text(c, "", 12, false);
            title = Ui.text(c, "", 16, true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            body = Ui.text(c, "", 14, false);
            body.setMaxLines(5);
            body.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(head);
            col.addView(title);
            col.addView(body);
            root.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        void bind(Item it) {
            bar.setBackgroundColor(Rules.priorityColor(it.prio));
            StringBuilder h = new StringBuilder();
            h.append(it.label).append("  ·  ")
                    .append(DateUtils.getRelativeTimeSpanString(it.ts, System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE));
            if (it.waitedFor) h.append("  ·  ANSWER YOU WAITED FOR");
            else if (it.prio > 0) h.append("  ·  ").append(Rules.priorityName(it.prio).toUpperCase());
            if (!TextUtils.isEmpty(it.project)) h.append("  ·  ").append(it.project);
            head.setText(h.toString());
            head.setTextColor(Sources.color(it.pkg));
            head.setTypeface(Typeface.DEFAULT_BOLD);

            title.setText(TextUtils.isEmpty(it.title) ? it.label : it.title);
            title.setVisibility(View.VISIBLE);
            body.setText(it.body);
            body.setVisibility(TextUtils.isEmpty(it.body) ? View.GONE : View.VISIBLE);
            root.setAlpha(it.read ? 0.55f : 1f);
        }
    }
}
