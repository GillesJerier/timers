# Gorilla Training (Android)

A native Android workout timer and training week reader (Kotlin + Jetpack Compose), for personal use, installed from an APK.

The app was first called Gorilla Timer: its package, its backup format and the APK file keep that name, so updates and old backups still work.

## Features
- **Training log:** sets are logged in the timer (load in kg, reps, RPE), filled in from the previous set or the last session. They stay on the phone, in a database. A block left half-way resumes at the next set.
- **Progress:** best set, estimated 1RM (Epley, on sets of 10 reps or less at RPE 8 or more) and curve for each exercise, with a search; CSV exports; a summary at the end of each session.
- **Sharing:** finished sessions go to Health Connect (Android 14 or newer, off by default), and a summary can be pasted in Strava.
- **Backup:** everything in one file, by hand or automatically after each block, in a folder chosen once.
- **Session timers:** each block of the day starts its own timer, already set: rests between sets (adjustable), EMOM, For Time with its rounds, ladders. The exercise to do shows under the clock. Blocks with lines the app doesn't understand get no timer.
- **Training week:** share the weekly program PDF with the app (Android 15 or newer), pick the track, and the day's session is on the home screen. The PDF is read on the phone; lines the app doesn't understand are shown word for word.
- **Modes:** For Time (optional cap), AMRAP, EMOM (or Death by: no round limit), Tabata, Custom intervals, and Mix (chain any of them with rests).
- Get-ready countdown, big digital clock (portrait and landscape), colour per phase, round counter with splits.
- Beeps, voice cues in English or French ("Go", "Rest, 1 minute", "Round 3", "Halfway", "One minute left", "Ten seconds left" in rests…), vibration.
- Keeps running with the screen off: a foreground service with a notification (pause / stop) and a wake lock.
- Presets, workout history and settings, stored on the phone.

## Design
A calm teal night with one lime light: screens sit on a teal to black gradient, content floats on glass cards
(translucent fills, no blur), and lime marks the one thing to do or watch. The timer is a ring of ticks that light up
around heavy digits; their colour and the pill under them give the phase (amber get ready, lime work, blue rest, grey paused).
Colours and text styles are in `ui/Theme.kt`, the glass and the small charts in `ui/Glass.kt`.
Text is set in Manrope, the clock in Archivo Expanded (both SIL Open Font License, see `licenses/`), as static weights in `app/src/main/res/font/`.

## Layout
- `core/`: the timer engine and the weekly program reader, pure Kotlin with unit tests (`./gradlew -PcoreOnly=true :core:test` runs without the Android SDK).
- `app/`: the Android app (screens, service, sounds, storage).

The program documents are paid content and this repository is public: never commit one, nor a real session.
The tests use made-up sessions.

## Getting the APK
The **Android APK** GitHub Actions workflow builds the app on every push to `master` or a `claude/` branch, and on every pull request to `master`, that touches `android/`.
On `master` it then signs it and publishes it as the release `apk-latest`. On the phone, open
`https://github.com/GillesJerier/timers/releases/latest/download/gorilla-timer.apk`,
then allow your browser to install unknown apps.

### Trying a branch before it reaches master
Every other branch, and every pull request from this repository, is built as **Gorilla (test)**
(`com.gorilla.timer.preview`): the same release build, installed next to Gorilla Training with
its own data, so the real app is never touched. It is published as the pre-release
`preview-<branch>`, with `/` in the branch name turned into `-`:

`https://github.com/GillesJerier/timers/releases/download/preview-<branch>/gorilla-test.apk`

The link is also in a comment on the branch's pull request, updated by each new build, and in the summary of the workflow run. The test app is signed with a debug key that
changes from one build to the next: uninstall the previous test app before installing a newer one.
To try it with your own data, export a backup from Gorilla Training and restore it in the test app.
The pre-release is deleted with its branch.

## Signing
Every update must be signed with the same key, or Android refuses it. The `release` job of the workflow
signs the APK with two secrets of the **`release` environment** (Settings → Environments → release), which
only `master` can use; the build job, which runs the code of any branch, gets no secret:
- `SIGNING_KEYSTORE_BASE64`: the keystore file, base64-encoded
- `SIGNING_PASSWORD`: its password (key alias `gorilla`)

Without them nothing is published: the release job stops with an error.
Keep a copy of the keystore somewhere safe: if it's lost, the app has to be uninstalled (losing presets and history) before
a build signed with a new key can be installed. Never commit it.

To build locally with the Android SDK: `./gradlew :app:assembleRelease`, with a `keystore.properties` file
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) next to `settings.gradle.kts`.
