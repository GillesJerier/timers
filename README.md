# Gorilla Training

A personal Android app for training: workout timers, and the week of a training program read
from its PDF, with logged sets and progress. Native Kotlin and Jetpack Compose, installed from an
APK, outside the Play Store.

## Install it on the phone
Open this link on the phone, then allow the browser to install unknown apps:

**https://github.com/GillesJerier/timers/releases/latest/download/gorilla-timer.apk**

It is always the latest build of `master`. An update installs over the app and keeps its data.
Android 8 or newer; reading a program PDF needs Android 15 or newer.

## What it does
- **Timers:** For Time, AMRAP, EMOM (or Death by), Tabata, custom intervals, and Mix to chain
  them with rests. Big clock, round counter with splits, presets and history.
- **Voice and sounds:** beeps and a voice in English or French. It says:
  - the phase: "Get ready", "Round 3, go!", "Rest, 1 minute";
  - "Halfway there!" and "One minute left";
  - "Ten seconds left" at the end of a rest.
- **Keeps running:** the timer goes on with the screen off or the app in the background.
- **Training week:** share the weekly program PDF with the app, pick the track, and each day's
  session is on the home screen, each block with its timer ready. The PDF is read on the phone.
- **Training log and progress:** loads, reps and RPE logged in the timer, best sets, estimated
  1RM and curves, CSV export, Health Connect and a summary to paste in Strava.
- **Backup:** everything in one file, by hand or automatically in a folder of your choice.

The full list, the design and the code layout are in [`android/README.md`](android/README.md).

## Repository
| Path | What |
|---|---|
| [`android/core/`](android/core) | Timer engine, program reader, checks of imported files: pure Kotlin, with unit tests |
| [`android/app/`](android/app) | The Android app: screens, timer service, sounds and voice, storage |
| [`.github/workflows/android.yml`](.github/workflows/android.yml) | Builds the APK; on `master`, signs it and publishes it as the `apk-latest` release |
| [`.github/workflows/tests.yml`](.github/workflows/tests.yml) | The **Unit tests** check, on every pull request to `master` |
| [`.github/dependabot.yml`](.github/dependabot.yml) | Weekly updates of Gradle dependencies and of the actions |

## Working on it
- **Branches and PRs:** work on a branch and open a pull request to `master`.
- **Merging publishes:** merging into `master` publishes a new APK at once.
- **Unit tests:** run them without the Android SDK. From `android/`:

  ```bash
  ./gradlew -PcoreOnly=true :core:test
  ```

- **Full build:** building the app itself needs the Android SDK: `./gradlew :app:assembleRelease`.
- **Signing:** the release key is kept in the `release` environment of the repository, which
  only `master` can use. Never commit a keystore or its password; see
  [Signing](android/README.md#signing).
- **Program content:** the program PDFs and their sessions are paid content, and this repository
  is public. Never commit one; the tests use made-up sessions.

## History
The repository started as an Angular timer web app. It was replaced by this Android app and
removed; it is still in the Git history.
