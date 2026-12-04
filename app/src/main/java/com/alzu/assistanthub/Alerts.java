package com.alzu.assistanthub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;

/** The hub's own alerts: loud for urgent and for answers you were waiting on, quiet for important. */
final class Alerts {

    static final String CH_URGENT = "urgent";
    static final String CH_IMPORTANT = "important";

    private Alerts() {}

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel urgent = new NotificationChannel(CH_URGENT,
                "Urgent and waited-for answers", NotificationManager.IMPORTANCE_HIGH);
        urgent.setDescription("Rings and pops up right away");
        urgent.enableVibration(true);
        urgent.setVibrationPattern(new long[]{0, 400, 200, 400, 200, 600});
        urgent.enableLights(true);
        urgent.setLightColor(0xFFE0392B);
        urgent.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        nm.createNotificationChannel(urgent);

        NotificationChannel important = new NotificationChannel(CH_IMPORTANT,
                "Important updates", NotificationManager.IMPORTANCE_DEFAULT);
        important.setDescription("A normal notification, only if turned on in hub settings");
        nm.createNotificationChannel(important);
    }

    static int smallIcon(Context c) {
        int id = c.getResources().getIdentifier("ic_stat_hub", "drawable", c.getPackageName());
        return id != 0 ? id : android.R.drawable.ic_dialog_info;
    }

    static void post(Context c, Item it, boolean urgentChannel) {
        ensureChannels(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;

        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, (int) it.id, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String head = it.waitedFor ? "Answer from " + it.label
                : Rules.priorityName(it.prio) + " · " + it.label;
        String text = (it.title == null || it.title.isEmpty() ? "" : it.title + ": ")
                + (it.body == null ? "" : it.body);

        Notification n = new Notification.Builder(c, urgentChannel ? CH_URGENT : CH_IMPORTANT)
                .setSmallIcon(smallIcon(c))
                .setContentTitle(head)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(Sources.color(it.pkg))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setWhen(it.ts)
                .setShowWhen(true)
                .build();
        nm.notify((int) (it.id % Integer.MAX_VALUE), n);
    }

    static void test(Context c) {
        Item it = new Item();
        it.id = 999999;
        it.ts = System.currentTimeMillis();
        it.pkg = c.getPackageName();
        it.label = "Assistant Hub";
        it.title = "Test alert";
        it.body = "This is how an urgent update or a waited-for answer will look and sound.";
        it.prio = Rules.URGENT;
        post(c, it, true);
    }
}
