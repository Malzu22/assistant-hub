package com.alzu.assistanthub;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** All the hub's settings, kept on the phone. */
final class Prefs {

    static final String DEFAULT_URGENT =
            "urgent, asap, right away, immediately, emergency, deadline, due today, overdue, "
            + "action required, action needed, needs your approval, approve, approval, confirm, "
            + "waiting for you, waiting on you, reply needed, respond, payment, failed, declined, "
            + "expires, expiring, security, verify, sign, signature, final notice, cancelled";

    static final String DEFAULT_IMPORTANT =
            "ready, done, finished, completed, your answer, response is ready, draft, review, "
            + "update, reminder, tomorrow, today, meeting, appointment, invoice, quote, offer, "
            + "question, found, report, summary, results";

    static final String DEFAULT_LOW =
            "tip, tips, try, new feature, discover, explore, newsletter, weekly digest, "
            + "did you know, check out, introducing, promo, sale";

    static final String DEFAULT_PROJECTS =
            "Adam Sports Car: adam sports, title, webdealer, customer, deal\n"
            + "Adam Rapid Towing: tow, towing, wrecker, google ads\n"
            + "Rush Motors: rush motors, auction, as-is, dealer license, investor\n"
            + "Antinoz: antinoz, gelato, cafe\n"
            + "YouTube: gullibury, youtube, short, episode, channel\n"
            + "Books: book, novel, kdp, chapter, third hello\n"
            + "Apps: app, apk, website, github";

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences("hub", Context.MODE_PRIVATE);
    }

    // ---- which apps are watched ----

    boolean isWatched(String pkg) {
        Sources.Src s = Sources.find(pkg);
        boolean def = s != null && s.onByDefault;
        return sp.getBoolean("watch_" + pkg, def);
    }

    void setWatched(String pkg, boolean on) {
        sp.edit().putBoolean("watch_" + pkg, on).apply();
        if (Sources.find(pkg) == null) {
            Set<String> extra = new HashSet<>(customPkgs());
            if (on) extra.add(pkg); else extra.remove(pkg);
            sp.edit().putStringSet("custom_pkgs", extra).apply();
        }
    }

    Set<String> customPkgs() {
        return new HashSet<>(sp.getStringSet("custom_pkgs", new HashSet<String>()));
    }

    /** Gmail is only caught for these addresses, so personal mail stays out. Empty means every account. */
    String gmailAccounts() { return sp.getString("gmail_accounts", ""); }
    void setGmailAccounts(String v) { sp.edit().putString("gmail_accounts", v).apply(); }

    boolean gmailAccountAllowed(String account) {
        List<String> list = splitWords(gmailAccounts());
        if (list.isEmpty()) return true;
        if (account == null) return false;
        String a = account.toLowerCase(Locale.US);
        for (String w : list) if (a.contains(w)) return true;
        return false;
    }

    // ---- priority words ----

    String urgentWords() { return sp.getString("urgent_words", DEFAULT_URGENT); }
    String importantWords() { return sp.getString("important_words", DEFAULT_IMPORTANT); }
    String lowWords() { return sp.getString("low_words", DEFAULT_LOW); }

    void setWords(String urgent, String important, String low) {
        sp.edit().putString("urgent_words", urgent)
                .putString("important_words", important)
                .putString("low_words", low).apply();
    }

    // ---- projects ----

    String projects() { return sp.getString("projects", DEFAULT_PROJECTS); }
    void setProjects(String v) { sp.edit().putString("projects", v).apply(); }

    // ---- alerts ----

    boolean alertImportant() { return sp.getBoolean("alert_important", false); }
    void setAlertImportant(boolean v) { sp.edit().putBoolean("alert_important", v).apply(); }

    // ---- "I'm waiting on an answer from..." ----

    Set<String> waiting() {
        return new HashSet<>(sp.getStringSet("waiting", new HashSet<String>()));
    }

    void setWaiting(Set<String> keys) {
        sp.edit().putStringSet("waiting", new HashSet<>(keys)).apply();
    }

    /** Known second accounts seen so far, so they can be picked in the waiting list. */
    Set<String> seenSources() {
        return new HashSet<>(sp.getStringSet("seen_sources", new HashSet<String>()));
    }

    void addSeenSource(String key) {
        Set<String> s = seenSources();
        if (s.add(key)) sp.edit().putStringSet("seen_sources", s).apply();
    }

    static String sourceKey(String pkg, int userId) {
        return pkg + "#" + userId;
    }

    static List<String> splitWords(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String part : s.split("[,\\n]")) {
            String w = part.trim().toLowerCase(Locale.US);
            if (!w.isEmpty()) out.add(w);
        }
        return out;
    }
}
