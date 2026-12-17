# AppTimer

Tracks how long the apps you choose are open each day. Each app's timer runs only while that app
is on screen, pauses when you leave, resumes from the same total when you come back, and resets at midnight.

## Features
- Pick any installed apps to track (searchable list with icons)
- Per app: live timer, its own daily limit (5–240 min), open counter, 7-day chart
- Floating, draggable timer bubble over the app you're using: green → amber at 70% → red past the limit
- 5-second "Still want to open <app>?" pause screen at the start of each session
- Notifications at 70% and 100% of each app's limit
- Home screen: total across all apps, streak of days under every limit, 7-day average, chart
- Home screen widget (2×2 ring with today's total and opens)
- Starts again by itself after a reboot

## Build the APK with GitHub (no Android Studio)
1. Sign in at github.com → **+** (top right) → **New repository** → name `AppTimer`, Private → **Create repository**.
2. Click **uploading an existing file**. Drag in everything **inside** this folder, including the `.github` folder
   (Mac: Cmd+Shift+. shows hidden folders; Windows: View → Show → Hidden items). Click **Commit changes**.
3. Check that `.github/workflows/build.yml` is in the repo. If the upload skipped it:
   **Add file → Create new file**, type `.github/workflows/build.yml` as the name, paste the contents of
   that file from this folder, and commit.
4. Open the **Actions** tab. A run called "Build APK" starts on its own (if Actions asks, click **Enable**).
   Wait about 4–6 minutes for the green tick.
5. Go to the repo's main page → **Releases** (right side) → newest build → tap **AppTimer.apk**.
   Open this link on your phone to download it straight there.
6. Tap the downloaded file → allow **Install unknown apps** for your browser or Files app → **Install**.

Every time you change a file in the repo, GitHub builds a new APK automatically.

## Other way: build on your laptop from the command line
1. Install JDK 17 (e.g. Temurin).
2. Download Android "Command line tools only" from developer.android.com/studio, unzip, and run
   `sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"`.
3. Set `ANDROID_HOME` to that SDK folder.
4. In this folder run `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).
   The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## First run on the phone
1. Open AppTimer and tap **Allow** on each setup item:
   - **Usage access**: find AppTimer and switch it on. If it's greyed out with "Restricted setting":
     Settings → Apps → AppTimer → ⋮ (top right) → **Allow restricted settings**, then try again.
   - **Display over other apps**: switch on.
   - **Notifications**: allow.
   - **Run in background**: allow.
2. On Motorola also: Settings → Apps → AppTimer → **App battery usage → Unrestricted**.
3. Tap **+ Add apps**, tick the apps to track, tap **Done**. Tap any app on the home screen to set its limit.
4. Optional widget: long-press the home screen → Widgets → AppTimer.

## How it works
`TrackerService` is a foreground service that reads the system's app-usage events every second
(`UsageStatsManager.queryEvents`) to see which app is on screen. While a tracked app is in front and the
screen is on, it adds the elapsed time to that app's total for today in SharedPreferences
(key `t_<package>_<date>`), so every day starts from zero.
