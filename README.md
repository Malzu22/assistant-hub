# Assistant Hub (version 1)

One Android app on the Samsung that catches every update from Mohammed's AI assistants, sorts them by priority and rings right away for urgent ones or for an answer he is waiting on. No AI services, no APIs, no extra cost: everything runs on the phone.

## What version 1 does

- Catches notifications from: Muse (`com.facebook.aura`), Claude (`com.anthropic.claude`), Claude Duet (`com.anthropic.aibo`), ChatGPT incl. Dots (`com.openai.chatgpt`), Gemini incl. Spark (`com.google.android.apps.bard`). Gmail, Meta AI, WhatsApp and any other app can be switched on in settings. Package names checked on Google Play, Dec 4 2026.
- A second copy of an app in Secure Folder or Dual Messenger (the iPhone Muse account) shows as "Muse (2nd)".
- One feed: unread first, then Urgent, Important, Normal, newest first. Filter by Urgent, Unread, assistant or project.
- Priority by editable keyword lists (urgent / important / low words). Long-press any item to change its priority.
- "I'm waiting on…": pick assistants; the next update from each rings loudly and is marked "Answer you waited for".
- Projects: one per line, `Name: word, word`. Updates are tagged automatically.
- Tap an item to open the exact chat in the assistant's app (while the hub has been running since it arrived), otherwise the app itself.
- Gmail can be limited to the assistants' own addresses.
- Data stays on the phone for 30 days.

## Build

Google's Android download site is blocked from the cloud computer that wrote this, so the APK is built by GitHub Actions (`.github/workflows/build.yml`), which has the Android SDK built in:

1. Push this folder to a private GitHub repo.
2. GitHub builds it on every push (Actions tab > Build APK).
3. Download the `AssistantHub-apk` artifact; inside is `AssistantHub.apk`.

Local build with Android Studio also works: open the folder, then Build > Build APK(s) > release.

The signing key `app/hub-release.jks` (password in `app/build.gradle`) is kept with the code so every new version installs over the old one. Keep the repo private.

## Install on the Samsung

1. Open `AssistantHub.apk` on the phone and allow installing from that app when asked.
2. Open Assistant Hub and tap **Notification access**, switch Assistant Hub on.
   If the switch is greyed out ("restricted setting"): App info > ⋮ > Allow restricted settings, then try again.
3. Allow the hub's alerts when asked.
4. App info > Battery > **Unrestricted**, so Samsung never puts it to sleep.
5. Menu > Test alert to hear the urgent sound. Menu > Settings > "Alert sound and Do Not Disturb" to let it ring through Do Not Disturb.

## Second Muse account (the iPhone one)

Install Muse a second time in **Secure Folder** (or Dual Messenger if Samsung offers Muse there) and sign in with the iPhone account. Its updates appear as "Muse (2nd)". Check once that they arrive: some Samsung settings hide Secure Folder notification text while it is locked (Secure Folder settings > Notifications > show content).

## Code map

- `HubListenerService.java` catches notifications and pulls out the fullest text.
- `Rules.java` priority and project matching (whole-word keywords).
- `HubDb.java` local SQLite store.
- `Alerts.java` the hub's own loud / quiet alerts.
- `MainActivity.java` the feed. `SettingsActivity.java` settings.
- `Sources.java` the known assistant apps.
