package com.alzu.assistanthub;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.Arrays;
import java.util.List;

/** The assistant apps the hub knows by name. Android IDs checked on Google Play, Dec 2026. */
final class Sources {

    static final String GMAIL = "com.google.android.gm";

    static final class Src {
        final String pkg;
        final String label;
        final int color;
        final boolean onByDefault;

        Src(String pkg, String label, int color, boolean onByDefault) {
            this.pkg = pkg;
            this.label = label;
            this.color = color;
            this.onByDefault = onByDefault;
        }
    }

    static final List<Src> KNOWN = Arrays.asList(
            new Src("com.facebook.aura", "Muse", 0xFF0866FF, true),
            new Src("com.anthropic.claude", "Claude", 0xFFD97757, true),
            new Src("com.anthropic.aibo", "Claude Duet", 0xFFB5523A, true),
            new Src("com.openai.chatgpt", "ChatGPT", 0xFF10A37F, true),
            new Src("com.google.android.apps.bard", "Gemini", 0xFF4285F4, true),
            new Src(GMAIL, "Gmail", 0xFFEA4335, false),
            new Src("com.facebook.stella", "Meta AI", 0xFF7B61FF, false),
            new Src("com.whatsapp", "WhatsApp", 0xFF25D366, false));

    private Sources() {}

    static Src find(String pkg) {
        for (Src s : KNOWN) if (s.pkg.equals(pkg)) return s;
        return null;
    }

    static String appLabel(Context c, String pkg) {
        Src s = find(pkg);
        if (s != null) return s.label;
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (Exception e) {
            return pkg;
        }
    }

    /** userId 0 is the normal phone. Anything else is Secure Folder or Dual Messenger, so a second account. */
    static String label(Context c, String pkg, int userId) {
        String base = appLabel(c, pkg);
        return userId == 0 ? base : base + " (2nd)";
    }

    static int color(String pkg) {
        Src s = find(pkg);
        if (s != null) return s.color;
        int h = pkg.hashCode();
        return 0xFF000000 | (0x404040 + (h & 0x7F7F7F));
    }

    static boolean isInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getApplicationInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
