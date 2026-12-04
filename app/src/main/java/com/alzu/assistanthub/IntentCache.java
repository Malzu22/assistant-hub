package com.alzu.assistanthub;

import android.app.PendingIntent;

import java.util.LinkedHashMap;
import java.util.Map;

/** Remembers each caught notification's own "open" action, so tapping in the hub opens the exact chat. */
final class IntentCache {
    private static final int MAX = 300;

    private static final Map<Long, PendingIntent> MAP = new LinkedHashMap<Long, PendingIntent>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, PendingIntent> e) {
            return size() > MAX;
        }
    };

    private IntentCache() {}

    static synchronized void put(long id, PendingIntent pi) {
        if (pi != null) MAP.put(id, pi);
    }

    static synchronized PendingIntent get(long id) {
        return MAP.get(id);
    }
}
