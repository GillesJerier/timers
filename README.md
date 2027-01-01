# Gorilla Training

A personal Android app for training: workout timers, plus the week of a training program read
from its PDF, with logged sets and progress. Native Kotlin and Jetpack Compose, installed from an
APK outside the Play Store.

## Install

On the phone, open this link, then allow the browser to install unknown apps:

**<https://github.com/GillesJerier/timers/releases/latest/download/gorilla-timer.apk>**

- It is always the latest build of `master`; no other branch publishes an APK.
- An update installs over the app and keeps its data.
- Needs Android 8 or newer. Reading a program PDF needs Android 15 or newer.

## Features

- **Timers:** For Time, AMRAP, EMOM (or Death by), Tabata, custom intervals, and Mix to chain
  them with rests. Big clock, round counter with splits, presets and history.
- **Voice and sounds:** beeps, vibration, and a voice in English or French. It announces:
  - each phase: "Get ready", "Round 3, go!", "Rest, 1 minute";
  - in work phases of 1 minute or more, "Halfway there!", and in those of 3 minutes or more,
    "One minute left";
  - in rests, "One minute left" when they last longer than 1 minute, and "Ten seconds left"
    when they last longer than 10 seconds;
  - "Time! Great work." at the end.
- **Keeps running** with the screen off or the app in the background.
- **Training week:** share the weekly program PDF with the app and pick the track; each day's
  session is on the home screen, with a timer ready for each block it can read. The PDF is read
  on the phone.
- **Log and progress:** load, reps and RPE logged in the timer; best sets, estimated 1RM and
  curves; CSV export; Health Connect, and a summary to paste in Strava.
- **Backup:** everything in one file, by hand or automatically in a folder of your choice.

Details, design and code layout: [`android/README.md`](android/README.md).

## Repository

| Path | Contents |
|---|---|
| [`android/core/`](android/core) | Timer engine, program reader, checks of imported files: pure Kotlin, with unit tests |
| [`android/app/`](android/app) | The Android app: screens, timer service, sounds and voice, storage |
| [`.github/workflows/android.yml`](.github/workflows/android.yml) | **Android APK**: builds the app; on `master`, signs it and publishes it as the `apk-latest` release |
| [`.github/workflows/tests.yml`](.github/workflows/tests.yml) | **Unit tests**: the check run on every pull request to `master` |
| [`.github/dependabot.yml`](.github/dependabot.yml) | Weekly updates of the Gradle dependencies and of the actions |

## Working on it

1. Work on a branch and open a pull request to `master`. The **Unit tests** check runs on every
   pull request.
2. Merging into `master` publishes a new APK at once (when the change touches `android/` or the
   APK workflow).

Run the unit tests from `android/`; they don't need the Android SDK:

```bash
./gradlew -PcoreOnly=true :core:test
```

Building the app itself needs the Android SDK:

```bash
./gradlew :app:assembleRelease
```

### Rules

- **Signing:** the release key lives in the `release` environment of the GitHub repository,
  which only `master` can use. Never commit a keystore or its password. See
  [Signing](android/README.md#signing).
- **Program content:** the program PDFs and their sessions are paid content, and this
  repository is public. Never commit one; the tests use made-up sessions.

## History

The repository started as an Angular timer web app. This Android app replaced it; the Angular
code was removed and is still in the Git history.
