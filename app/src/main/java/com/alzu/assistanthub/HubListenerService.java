package com.alzu.assistanthub;

import android.app.Notification;
import android.content.Intent;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Set;

/**
 * Android hands this service a copy of every notification once "Notification access" is turned on
 * for Assistant Hub. It keeps only the watched assistant apps, sorts them and alerts when needed.
 */
public class HubListenerService extends NotificationListenerService {

    static final String ACTION_CHANGED = "com.alzu.assistanthub.CHANGED";

    @Override
    public void onListenerConnected() {
        Alerts.ensureChannels(this);
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) for (StatusBarNotification sbn : active) handle(sbn, true);
        } catch (Exception ignored) {
            // Some phones refuse this right after connecting; new notifications still arrive.
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            handle(sbn, false);
        } catch (Exception ignored) {
            // Never let one odd notification stop the hub.
        }
    }

    private void handle(StatusBarNotification sbn, boolean backfill) {
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals(getPackageName())) return;

        Prefs prefs = new Prefs(this);
        if (!prefs.isWatched(pkg)) return;

        Notification n = sbn.getNotification();
        if (n == null) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;   // "3 new messages" bundles
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;   // "thinking..." progress bars

        Bundle x = n.extras;
        if (x == null) return;

        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String convo = str(x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        String account = str(x.getCharSequence(Notification.EXTRA_SUB_TEXT));
        String body = bestBody(x);

        if (title.isEmpty() && !convo.isEmpty()) title = convo;
        if (title.isEmpty() && body.isEmpty()) return;

        if (Sources.GMAIL.equals(pkg) && !prefs.gmailAccountAllowed(account)) return;

        int userId = sbn.getUser() == null ? 0 : sbn.getUser().hashCode();

        Item it = new Item();
        it.ts = sbn.getPostTime() > 0 ? sbn.getPostTime() : System.currentTimeMillis();
        it.pkg = pkg;
        it.userId = userId;
        it.label = Sources.label(this, pkg, userId);
        it.title = title;
        it.body = body;
        it.account = account;
        it.prio = Rules.priority(prefs, it.fullText());
        it.project = Rules.project(prefs, it.fullText() + "\n" + account);

        String key = it.sourceKey();
        prefs.addSeenSource(key);

        Set<String> waiting = prefs.waiting();
        boolean waitedFor = !backfill && waiting.contains(key);
        if (waitedFor) {
            it.waitedFor = true;
            it.prio = Rules.URGENT;
        }

        long id = HubDb.get(this).insert(it);
        if (id < 0) return; // already caught this exact update
        it.id = id;
        IntentCache.put(id, n.contentIntent);

        if (waitedFor) {
            waiting.remove(key);          // the answer came, stop waiting
            prefs.setWaiting(waiting);
        }

        if (!backfill) {
            if (it.prio == Rules.URGENT) Alerts.post(this, it, true);
            else if (it.prio == Rules.IMPORTANT && prefs.alertImportant()) Alerts.post(this, it, false);
        }

        sendBroadcast(new Intent(ACTION_CHANGED).setPackage(getPackageName()));
    }

    /** Takes the fullest text the app put in: the long text, the last chat message, inbox lines, or the short text. */
    private static String bestBody(Bundle x) {
        String big = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (!big.isEmpty()) return big;

        Parcelable[] msgs = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs != null && msgs.length > 0) {
            StringBuilder sb = new StringBuilder();
            int from = Math.max(0, msgs.length - 3);   // last few messages of the chat
            for (int i = from; i < msgs.length; i++) {
                if (!(msgs[i] instanceof Bundle)) continue;
                Bundle m = (Bundle) msgs[i];
                String t = str(m.getCharSequence("text"));
                if (t.isEmpty()) continue;
                if (sb.length() > 0) sb.append("\n");
                sb.append(t);
            }
            if (sb.length() > 0) return sb.toString();
        }

        CharSequence[] lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null && lines.length > 0) {
            StringBuilder sb = new StringBuilder();
            for (CharSequence l : lines) {
                if (l == null) continue;
                if (sb.length() > 0) sb.append("\n");
                sb.append(l);
            }
            if (sb.length() > 0) return sb.toString();
        }

        return str(x.getCharSequence(Notification.EXTRA_TEXT));
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
