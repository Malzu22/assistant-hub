package com.alzu.assistanthub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** What to watch, which words make something urgent, the projects, and phone setup shortcuts. */
public class SettingsActivity extends Activity {

    private Prefs prefs;
    private LinearLayout col;
    private LinearLayout appsBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        setTitle("Hub settings");

        ScrollView sv = new ScrollView(this);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        col.setPadding(p, p, p, Ui.dp(this, 48));
        sv.addView(col);
        setContentView(sv);

        // ---- assistants
        section("Assistants to watch",
                "A second copy of an app (Secure Folder or Dual Messenger) is caught automatically and shows as \"(2nd)\".");
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(appsBox);
        buildApps();
        col.addView(button("Add another app", v -> pickApp()));

        // ---- gmail
        section("Gmail addresses to catch",
                "Turn on Gmail above, then list the assistants' email addresses here (comma between them). "
                        + "Only mail to these addresses is caught, so your other mail stays out. Leave empty to catch all Gmail.");
        final EditText gmail = field(prefs.gmailAccounts(), false);
        gmail.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        col.addView(gmail);

        // ---- priority
        section("Urgent words", "Any of these makes an update urgent: it goes to the top and rings right away.");
        final EditText urgent = field(prefs.urgentWords(), true);
        col.addView(urgent);
        section("Important words", "These go above normal updates.");
        final EditText important = field(prefs.importantWords(), true);
        col.addView(important);
        section("Low words", "These keep an update out of Important (tips, promos).");
        final EditText low = field(prefs.lowWords(), true);
        col.addView(low);

        // ---- projects
        section("Projects", "One per line, as  Name: word, word, word. An update that mentions a word goes under that project.");
        final EditText projects = field(prefs.projects(), true);
        col.addView(projects);

        // ---- alerts
        section("Alerts", null);
        final CheckBox alertImportant = new CheckBox(this);
        alertImportant.setText("Also notify me (quietly) for Important updates");
        alertImportant.setChecked(prefs.alertImportant());
        col.addView(alertImportant);
        col.addView(button("Alert sound and Do Not Disturb", v -> {
            Alerts.ensureChannels(this);
            Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                    .putExtra(Settings.EXTRA_CHANNEL_ID, Alerts.CH_URGENT);
            startActivity(i);
        }));
        col.addView(button("Send a test alert", v -> Alerts.test(this)));

        Button save = button("Save", v -> {
            prefs.setGmailAccounts(gmail.getText().toString().trim());
            prefs.setWords(urgent.getText().toString(), important.getText().toString(), low.getText().toString());
            prefs.setProjects(projects.getText().toString());
            prefs.setAlertImportant(alertImportant.isChecked());
            HubDb.get(this).reapplyRules(prefs);
            Toast.makeText(this, "Saved. Everything was re-sorted.", Toast.LENGTH_SHORT).show();
            finish();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 16);
        col.addView(save, lp);

        Button reset = button("Put back the starting words and projects", v -> new AlertDialog.Builder(this)
                .setMessage("Replace your priority words and projects with the starting ones?")
                .setPositiveButton("Replace", (d, w) -> {
                    urgent.setText(Prefs.DEFAULT_URGENT);
                    important.setText(Prefs.DEFAULT_IMPORTANT);
                    low.setText(Prefs.DEFAULT_LOW);
                    projects.setText(Prefs.DEFAULT_PROJECTS);
                })
                .setNegativeButton("Cancel", null).show());
        col.addView(reset);

        // ---- phone setup
        section("Phone setup",
                "Samsung can put apps to sleep. Set Assistant Hub's battery to Unrestricted so it never misses an update.");
        col.addView(button("Notification access", v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        col.addView(button("Battery settings", v ->
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))));
        col.addView(button("App info (Allow restricted settings, Battery)", v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))));
    }

    private void buildApps() {
        appsBox.removeAllViews();
        List<String> pkgs = new ArrayList<>();
        for (Sources.Src s : Sources.KNOWN) pkgs.add(s.pkg);
        List<String> custom = new ArrayList<>(prefs.customPkgs());
        Collections.sort(custom);
        for (String c : custom) if (!pkgs.contains(c)) pkgs.add(c);

        for (final String pkg : pkgs) {
            CheckBox cb = new CheckBox(this);
            boolean installed = Sources.isInstalled(this, pkg);
            cb.setText(Sources.appLabel(this, pkg) + (installed ? "" : "  (not on this phone)"));
            cb.setChecked(prefs.isWatched(pkg));
            cb.setOnCheckedChangeListener((btn, on) -> prefs.setWatched(pkg, on));
            appsBox.addView(cb);
        }
    }

    private void pickApp() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        TreeMap<String, String> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            if (ai.packageName.equals(getPackageName())) continue;
            byName.put(String.valueOf(ai.loadLabel(pm)) + "  ", ai.packageName);
        }
        final List<String> names = new ArrayList<>(byName.keySet());
        final List<String> ids = new ArrayList<>(byName.values());
        Set<String> watched = prefs.customPkgs();
        for (Sources.Src s : Sources.KNOWN) if (prefs.isWatched(s.pkg)) watched.add(s.pkg);
        boolean[] checked = new boolean[ids.size()];
        for (int i = 0; i < ids.size(); i++) checked[i] = watched.contains(ids.get(i));
        new AlertDialog.Builder(this)
                .setTitle("Watch these apps")
                .setMultiChoiceItems(names.toArray(new String[0]), checked,
                        (d, which, on) -> prefs.setWatched(ids.get(which), on))
                .setPositiveButton("Done", (d, w) -> buildApps())
                .show();
    }

    private void section(String title, String note) {
        TextView t = Ui.text(this, title, 17, true);
        t.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 4));
        col.addView(t);
        if (note != null) {
            TextView n = Ui.text(this, note, 13, false);
            n.setAlpha(0.75f);
            n.setPadding(0, 0, 0, Ui.dp(this, 6));
            col.addView(n);
        }
    }

    private EditText field(String value, boolean multi) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(14);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setMinLines(2);
            e.setMaxLines(10);
        }
        return e;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }
}
