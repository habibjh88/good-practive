# Good Practice (Android)

Personal Android app with two parts:

1. **Plans**: reminders with a date/time, optional end time, once or every day. At the time, a sticky
   notification with a soft chime appears. Only the plan list can clear it ("Stop alert" or the switch).
2. **Daily list**: things to do every day (optional time, images/PDFs for details). One sticky notification
   lists what's still left ("2 of 4 left"; first 3 shown, then "+N more"). It rings when the day starts and at
   each item's time, and stays until every item is checked as done. A new day starts at **sunset** (calculated
   on the phone from your approximate location) or at a fixed time; then everything is unchecked again.
3. **App blocker**: block apps (YouTube, Facebook…) every day in a time window, e.g. 7:00 PM – 10:00 AM.

Kotlin + Jetpack Compose, minSdk 26 (Android 8), no internet permission, data stays on the phone.
Location (approximate, rounded to ~1 km) is used only to calculate sunset and is stored only on the phone.
Attachments are private copies inside the app (images and PDF only, max 20 MB each).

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
- Set **Battery** to unrestricted (and *Autostart* on Xiaomi/Oppo/Vivo).

## Honest limits

- On Android 14+ users can swipe away any "ongoing" notification. The app puts it back at once.
- Blocking covers apps, not websites (youtube.com in a browser still works).
