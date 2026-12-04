package com.alzu.assistanthub;

/** One caught update. */
final class Item {
    long id;
    long ts;
    String pkg;
    int userId;
    String label;
    String title;
    String body;
    String account;
    int prio;
    boolean prioManual;
    String project;
    boolean read;
    boolean waitedFor;

    String sourceKey() {
        return Prefs.sourceKey(pkg, userId);
    }

    String fullText() {
        return (title == null ? "" : title) + "\n" + (body == null ? "" : body);
    }
}
