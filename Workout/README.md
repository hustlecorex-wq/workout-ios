# Workout for iPhone

The Android workout app (`Business Dashboard/project/Main Business Dashboard/workout-app`,
package `com.hustlecorex.workout`) ported to the iPhone with Kotlin Multiplatform and
Compose Multiplatform. The same Kotlin runs on both: the domain (progression, rep-out,
ladders, game, music rules), the Room database, sync, the Tick bridge and every screen.
Only the parts that talk to the phone itself are written per platform.

Display name **Workout**, bundle ID `com.hustlecorex.workout`, URL scheme `workout://`
(Tick's widget opens `workout://open`), iOS 18 and up, iPhone only, portrait, dark only.

## Layout

```
Workout/
  shared/                       the Kotlin module (Gradle)
    src/commonMain/             everything shared, package com.hustlecorex.workout
      domain/ data/ ui/ notify/ music/ App.kt   ported from the Android app
      platform/                 the stand-ins for Android and JDK APIs (see below)
      composeResources/font/    Inter, the Android res/font files
    src/iosMain/                iPhone code: Keychain, notifications, audio, photos, Room path
    src/desktopMain/            a desktop window and stand-ins, to run the UI on a PC
    src/desktopTest/            the Android unit tests, run on the JVM
  iosApp/                       the Xcode side (XcodeGen)
    project.yml                 the project; Workout.xcodeproj is generated on the Mac
    App/AppDelegate.swift       the only Swift: hosts the Compose UI, routes the reminder button
    Resources/Assets.xcassets   AppIcon (from the Android launcher icon) and LaunchBackground
    icon.svg                    the launcher icon redrawn as SVG, source of icon-1024.png
  app.env                       SCHEME / BUNDLE_IDS / PROJECT_DIR for scripts/ci-build.sh
  tools/compare-android.sh      which shared files still match the Android ones
  docs/                         screenshots from the desktop window
```

## How it is built

**On the Mac (CI).** `scripts/ci-build.sh` runs `xcodegen` in `iosApp/` and then
`xcodebuild`. A Run Script phase in the Xcode target calls
`./gradlew :shared:embedAndSignAppleFrameworkForXcode`, which compiles the Kotlin for
exactly what Xcode is building (Debug simulator arm64 for a compile check, Release
device arm64 for TestFlight) into a static `Shared.framework`, and copies the Compose
resources (the fonts) into the app. `project.yml` says why this was chosen over a
prebuilt XCFramework. Needs JDK 17 (the workflow sets it up when Workout is in the
list). The first run downloads Gradle, the dependencies and the Kotlin/Native toolchain
inside the Xcode build, so it is slow once.

**On the Windows PC.** Everything except the final iOS link:

```
export JAVA_HOME="C:/Program Files/Microsoft/jdk-17.0.20.101-hotspot"
./gradlew :shared:desktopTest                 # the 242 Android tests + 7 shim tests
./gradlew :shared:compileKotlinDesktop        # common + desktop code, JVM
./gradlew :shared:compileCommonMainKotlinMetadata   # proves commonMain uses no JVM API
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
./gradlew :shared:run                         # the app in a desktop window
```

The two iOS compile tasks work on Windows because `gradle.properties` turns on
`kotlin.native.enableKlibsCrossCompilation`: every line of `iosMain` is type-checked
against the real iOS SDK bindings (UIKit, AVFAudio, UserNotifications, Security,
PhotosUI) without a Mac. What cannot run here is linking `Shared.framework` and
compiling the Swift.

This PC is short on RAM. With the default `-Xmx4g` (sized for CI) the Gradle JVM can
die with "insufficient memory". Locally run Gradle with a smaller heap:

```
./gradlew --no-daemon "-Dorg.gradle.jvmargs=-Xmx2200m -XX:MaxMetaspaceSize=700m -XX:TieredStopAtLevel=1" ...
```

The desktop window keeps its data in `~/.workout-desktop` (or `$WORKOUT_DESKTOP_HOME`).
It reads the live dashboard API (weights, photo status) but **never writes to it**:
`platform/Http.kt` refuses every non-GET request on the desktop unless
`WORKOUT_DESKTOP_LIVE_WRITES=1`, because a tick clicked on the PC would otherwise land in
the production tables.

## Screenshots (desktop window, same Compose code as the iPhone)

`docs/desktop-home.png` (Home on 2026-11-15, history read from the dashboard) and
`docs/desktop-rope.png` (the Rope tab). They show the shared UI rendering with the
bundled Inter font; they are not iPhone screenshots.

## What maps to what

| Android | iPhone |
|---|---|
| `MainActivity` + `WorkoutApp` | `App.kt` (`App()`, `onAppStart()`, `onAppForeground()`) hosted by `iosMain/MainViewController.kt` and `AppDelegate.swift` |
| Room 2.6 on Android | Room 2.8 KMP, same entities, DAOs, version 1, `BundledSQLiteDriver`, file in the app's Documents folder |
| `SharedPreferences` (every `*Prefs`, `BodyStore`, `MeasureStore`, outbox) | `platform/Context.kt`: the same `getSharedPreferences(name)` API over one JSON object per file in `NSUserDefaults` |
| `EncryptedSharedPreferences` (Supabase URL and anon key) | the Keychain, this app's own access group. CI bakes both into Info.plist from GitHub secrets and `BuildLinks` copies them in on first launch |
| `tick.properties` token (build time) | Tick's own device token, read from the shared Keychain group `<TeamID>.com.mikolas.tick.shared` |
| `body.properties` token (build time) | GitHub secret `WORKOUT_BODY_TOKEN`, baked into Info.plist by `postgen.sh`, copied to the Keychain on first launch |
| `HttpURLConnection` | Ktor with the Darwin engine (`platform/Http.kt`), same requests and error messages |
| AlarmManager + boot receiver + WorkManager backstop | seven repeating weekly `UNCalendarNotificationTrigger` notifications, one per weekday |
| NotificationListener + MediaSessionManager (pause Spotify) | a non-mixable `AVAudioSession` (interrupts other audio like a call) |
| `AudioTrack` timer cues, `ToneGenerator` beep | the same synthesised PCM (`CueSynth`) as WAV through `AVAudioPlayer` in a mixable session |
| `Vibrator` patterns | Compose `LocalHapticFeedback` (Taptic Engine) |
| `View.keepScreenOn` | `UIApplication.idleTimerDisabled` |
| `PickMultipleVisualMedia` + `BitmapFactory` | `PHPickerViewController` + `UIGraphicsImageRenderer`, 1600 px JPEG at 85 % |
| `R.font.inter_*` | Compose Multiplatform resources |
| `Toast`, `Intent.ACTION_VIEW`, `BackHandler`, `LocalContext` | `platform/UiShims.kt` (a toast pill, `ExternalLinks`), CMP `BackHandler`, `platform.LocalContext` |
| `java.util.Calendar`, `String.format`, `Math.round`, `System.currentTimeMillis`, `Uri.encode` | `platform/JavaShims.kt` and `platform/Calendar.kt`: the same names and behaviour on kotlinx-datetime, tested against the JDK in `PlatformShimsTest` |

## Common vs per platform

- **Common (commonMain): everything in the Android app except the four Android-only
  classes** (`WorkoutApp`, `MusicBlockService`, `ReminderReceiver`/`BootReceiver`,
  `DailyBackstopWorker`). Of the 72 ported files, 24 are byte-identical to Android, 19
  differ only in import lines, and the rest differ where an Android API was swapped
  (`tools/compare-android.sh` lists them).
- **Per platform: `platform/Platform.kt`** declares every `expect`: secrets, the Tick
  token, the HTTP engine, keep-screen-on, sound, the music session, the reminder
  scheduler, the photo picker, the prefs file store. `iosMain` has the iPhone actuals
  (about 540 lines), `desktopMain` the stand-ins.
- The Swift side is about 55 lines and holds no logic.

## Keeping it in step with the Android app

1. Run `tools/compare-android.sh`. `SAME` and `IMPORTS` files can be copied straight
   from Android (for `IMPORTS`, keep this file's import block: it swaps
   `android.content.Context` for `com.hustlecorex.workout.platform.Context` and similar).
2. For a `DIFF(n)` file, `tools/compare-android.sh "" <path>` shows the diff; carry the
   Android change into this version by hand.
3. Copy changed tests from `app/src/test` into `shared/src/desktopTest`. Two lines
   differ on purpose (`MusicTest`, `V31Test` spell the dash characters as `\u2014`).
4. New Android code that calls `java.*` or `android.*` will compile for the desktop
   but not for iOS. `./gradlew :shared:compileCommonMainKotlinMetadata` catches that.
5. Never change the Room schema here without the same Migration on Android: both read
   the same version-1 tables.

## What behaves differently on the iPhone (honest list)

- **No-music sessions.** Android paused Spotify through Notification access, in the
  foreground and the background, and showed an ongoing "No music" notification with a
  pause count. iOS lets no app pause another. The iPhone version activates a
  non-mixable audio session, which interrupts Spotify like a phone call, when a red
  session starts, after every logged set, and every 4 seconds while Workout is on
  screen. Music started while Workout is in the background keeps playing until Workout
  is opened again. There is no ongoing notification. Releasing the block tells other
  apps they may resume (Spotify usually does). No permission is needed, so the
  "Allow notification access" button and dialog are gone.
- **Daily reminder.** Android built the text when the alarm fired. iOS shows text fixed
  when the notification was scheduled, so the app schedules seven repeating weekly
  reminders, each with that weekday's plan as of the last time the app was opened, and
  rebuilds them every time it comes to the front. A day far ahead can show a slightly
  stale plan (a phase change, a gym/home switch) if the app was not opened in between.
  Repeating notifications cannot silently stop, so there is no backstop. The "Start"
  button opens the app and starts today's session (an open workout is resumed, never
  replaced). The exact-alarm and Do Not Disturb notices are replaced by one line about
  Settings and Focus; iOS has no per-channel bypass.
- **Haptics** are the system's confirm and tick feedback, not the Android vibration
  patterns. **The beep** is a synthesised 1 kHz tone, not ToneGenerator's.
- **Tick bridge** sends the same `/api/daily/signal` body with Tick's own device token.
  If Tick is not installed and signed in on the phone, the bridge is off. Android also
  woke Tick's widget with a broadcast; iOS cannot reload another app's widget.
- **Sync and the Body app link come set up.** CI writes the Supabase URL, anon key and
  Body token into Info.plist from the repo's Actions secrets (`WORKOUT_SUPABASE_URL`,
  `WORKOUT_SUPABASE_KEY`, `WORKOUT_BODY_TOKEN`, see `postgen.sh`); never in git.
  `BuildLinks.seed` copies them into the Keychain once, only into empty slots, so a
  value typed in Settings wins. A local build without the secrets works as before.
- **No data comes over from the Android phone.** The iPhone database starts empty.
  The first launch syncs and pulls every workout back from the dashboard. Phone-only Android data does not move: runs, the rope log, week-tracker
  ticks before install, tape and scale entries, saved exercise order, band choices,
  game "seen" state. The week tracker and program are seeded fresh.
- **Number keyboards.** The iPhone decimal pad has no Done key; tap outside the field
  or the dialog's button.
- **Back.** iOS has no back button. Every screen that used Android back has its own
  on-screen back, close or minimise control; the edge swipe works where Compose
  Multiplatform supports it.
- **Supabase key storage** falls back to plain app storage, and says so in Settings,
  only if the Keychain refuses a write (an unsigned build).

## iOS code that has not been run yet

Compiled to klibs on Windows (type-checked against the iOS SDK) but never linked or
run: `shared/src/iosMain/**` (`MainViewController.kt`, `platform/Keychain.ios.kt`,
`platform/Platform.ios.kt`, `platform/PhotoPicker.ios.kt`, `data/Database.ios.kt`) and
`iosApp/App/AppDelegate.swift` plus `iosApp/project.yml`, which nothing on this PC can
compile. The first CI compile run is the first link.
