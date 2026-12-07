# Good Practice (Android)

Personal Android app with two parts:

1. **Plans**: reminders with a date/time, optional end time, once or every day. At the time, a sticky
   notification with a soft chime appears. Only the plan list can clear it ("Stop alert" or the switch).
2. **App blocker**: block apps (YouTube, Facebook…) every day in a time window, e.g. 7:00 PM – 10:00 AM.
   **Lock** a schedule for 1–90 days (default 10): during the lock it can't be turned off, shortened,
   or deleted, and this app's own permission / uninstall pages close automatically.

Kotlin + Jetpack Compose, minSdk 26 (Android 8), no internet permission, data stays on the phone.

## Build and install

1. Install **Android Studio** (it includes Java and the Android SDK).
2. *File → Open* this folder and wait for the Gradle sync.
3. Phone: *Settings → About phone →* tap *Build number* 7 times, then turn on *Developer options → USB debugging*.
4. Connect the phone and press **Run ▶**. Or build an APK: *Build → Build App Bundle(s) / APK(s) → Build APK(s)*
   and copy `app/build/outputs/apk/debug/app-debug.apk` to the phone.

## First start (Setup tab)

- Allow **Notifications** and **Exact alarms**.
- Turn on **App blocker (accessibility)**. On Android 13+ a sideloaded app shows "Restricted setting":
  *App info → ⋮ → Allow restricted settings*, then turn it on again.
- Turn on **Uninstall shield** *before* locking a schedule.
- Set **Battery** to unrestricted (and *Autostart* on Xiaomi/Oppo/Vivo).

## Honest limits

- On Android 14+ users can swipe away any "ongoing" notification. The app puts it back at once.
- The lock is strong, not unbreakable: Safe Mode boot (disables third-party apps), a factory reset or
  changing the phone's clock can get around it. Settings-page protection matches English text.
- Blocking covers apps, not websites (youtube.com in a browser still works).
- If you lock yourself in by mistake: reboot into Safe Mode and uninstall the app.
