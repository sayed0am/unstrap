# The iPhone plan

unstrap is an Android app. This page says how it gets to the iPhone, in which order, and what a pull request for that work needs. It adds to [CONTRIBUTING.md](../CONTRIBUTING.md), whose rules still hold.

The goal is one app on two phones: the same scores and the same screens, from the same code. The same split lets people add other straps ([adding-a-strap.md](adding-a-strap.md)).

Nothing here changes the app for Android users. Every pull request leaves the Android app working as before.

## What is decided

| Question | Answer |
|---|---|
| Shared code | Kotlin Multiplatform, in this repository. A fix to a score reaches both phones at once. |
| Screens | Compose Multiplatform. The [Halo design](design/halo) is our own, so it looks the same on both phones. |
| Only on iPhone | Swift, for the app's entry point, HealthKit and widgets. |
| Oldest iOS | iOS 26, so an iPhone 11 or newer. |
| Branch | iPhone work goes into `ios-develop`, not `main`. `main` is merged into it after every Android release. |
| Branch names | `ios/<what it does>`, cut from `ios-develop`. |

## Where things go

| Folder | What it holds | What it may use |
|---|---|---|
| `core/` | Scores, models, the database, settings, repositories, and what the app asks of any strap | Nothing else of ours |
| `protocol/` | The Helio Strap. It moves to `straps/helio/` later. | `core` |
| `straps/<name>/` | Every other strap | `core` |
| `ui/` | The screens, their view models and words, the theme, fonts and shared parts | `core` |
| `app/` | What only Android has: services, notifications, Bluetooth, Health Connect, widgets, the map, and what puts the screens together | Everything |
| `iphone/` | What only the iPhone has. For now it is a test app. | Everything |

`core` and `ui` never name a strap or a phone. Code in `app/` that uses the Helio's own types needs plain `core` types before it can move.

## The steps

| Step | What | State |
|---|---|---|
| 0 | Strap code shared, with login, live heart rate and history sync working from a Mac | Done ([#134](https://github.com/sayed0am/unstrap/pull/134)) |
| 1 | Scores to `core` | Done |
| Test | A night with a real iPhone and a real strap | Done, it passed twice |
| 2 | Database to `core` | Done ([#153](https://github.com/sayed0am/unstrap/pull/153)) |
| 3 | Settings to `core` | Done ([#156](https://github.com/sayed0am/unstrap/pull/156)) |
| 4 | Repositories to `core`, view models to `ui` | Done ([#170](https://github.com/sayed0am/unstrap/pull/170)) |
| 5 | Theme, words, shared parts and screens to `ui` | The base ([#171](https://github.com/sayed0am/unstrap/pull/171)) and the screens are done, the map is left |
| 6 | The iPhone app itself | Test app in `iphone/`, please ask before working on it |

Say in the issue which step you're taking before you start, so two people don't do the same one.

### What the test showed

iOS puts a waiting app to sleep and wakes it only for a few things, such as a message from the strap. The test had to show whether that is enough for the night to arrive by itself. It is.

- Two people each ran it for a night, on two iPhones and two strap firmwares (3.18 and 3.27). Both got all 1,440 minutes of the day.
- The strap asked for a sync during the night, about every six hours, and the app answered in the background.
- When the strap went out of reach, the app connected again by itself.

So steps 2 to 5 go ahead as planned. The steps for the test are in [`iphone/README.md`](../iphone/README.md).

## Step 1: scores

Scores come out exactly as before. This was checked on months of real data, in time zones with and without clock changes.

- Every score is in `org.openstrap.core.scores`, and so are the engines that read the database and run them, such as `RecoveryEngine`. The tests of the rules are in `commonTest` and run on the JVM and on the iPhone simulator.
- A score returns what it found. The words for it are in `ui/`, in `presentation/` and next to the screens, and so are day names and number formats that follow the phone's language.
- `core` and `ui` use `kotlinx-datetime`. Only Android's own code still uses `java.time`, and only where Android asks for it.
- The compiler lets you compare the two kinds of date, which are never equal. The `MixedDateComparison` check in `:app:detektDebug` finds that.

When you change a score:

- Use `rounded()`, not `kotlin.math.round`, which rounds a half to the even number, or `roundToInt`, which fails on NaN.
- Test the days when the clocks change, and a time zone that isn't yours.
- The last digits of `exp`, `ln` and `pow` can differ between the JVM and an iPhone. Compare those with a small tolerance, and the score people see exactly.
- Leave `baseline-prof.txt` alone. It is recorded again before a release.

## Step 2: database

This is people's real history, and it can't be downloaded again.

- Room stays, at the same version. The files in `core/schemas/` stay the same to the byte.
- Every older version must still update to the current one, and backups made by older versions must still restore. The migration tests stay and pass.
- The database goes inside `core`, not into a module of its own, so the scores keep using the same types. `core` gets an Android target for Room.
- It comes in small pull requests. The row types, the queries, the database class, its converters and its migrations are in `core`. Only the call that opens the file is in `app/`.
- It is tried on a real phone, over a copy of real data, before it is merged. The maintainer does that.

## Step 3: settings

- DataStore stays, with the same file and the same keys, so nobody has to set up the app or pair again.
- On the iPhone the strap's key goes into the Keychain, never into the settings file. `SettingsStore` takes a `SecretSafe` for that.
- What still needs `java.time`, words shown on screen or workout types is in `app/`, in `AppSettings.kt`.
- The real phone check from step 2 applies here too.

## Step 4: repositories and view models

- What a phone has to do itself, such as notifications, location or the health store, goes behind a small interface in `core`, in `org.openstrap.core.phone`. Each phone has its own version.
- Move one area at a time, such as sleep, then activity.
- The repositories the screens read from are in `org.openstrap.core.repositories`, and what picks the layout of Today is in `org.openstrap.core.today`.
- Every view model the screens share is in `ui/`. What is left in `app/` holds Android things or words: the live workout's line, app icons and route maps.
- What the pages ask of a strap is `StrapLink`, and its firmware is `StrapFirmware`, both in `org.openstrap.core.strap`. Backups, the phone's health store and staying connected in the background are `Backups`, `HealthStore` and `BackgroundLink` in `org.openstrap.core.phone`. What the phone has to allow first is asked by each app itself.
- A strap's alarms and health settings are `StrapAlarms` and `StrapHealthSettings` in `org.openstrap.core.strap`, in plain types that fit any strap. The Helio Strap's own numbers, and which settings it changes together, stay in `protocol/`.
- A view model takes its time and zone from `PhoneClock` in `org.openstrap.core.today`, so its tests can move them by hand.
- A view model never holds words for the screen. When something fails it gives the strap's own reason or none, and the screen says it.
- The backup zip, what goes in it and how it comes back are in `org.openstrap.core.backup`. Each phone opens the file, makes the copy of the database it is read from (`DatabaseCopies`) and sets the timer of automatic backup. Android uses Java's zip and the iPhone one of its own, and `ZipTest` checks that each opens the other's.
- A class that moves to `core` or `ui` and is passed to a screen has to be covered by `config/compose-stability.conf`. Without that the screen redraws more often, and no test shows it.

## Step 5: screens

It comes in three pull requests: the base, the screens, and the workout map, which is the only file that uses a map library made for Android.

- The screenshot tests keep running on Android and their pictures don't change. A changed picture means the move changed the look.
- The theme and the fonts are in `org.openstrap.ui.theme`. Both phones read the same two font files, in `ui/src/androidMain/res/font`.
- The words are in `ui/src/commonMain/composeResources`, in English, Spanish and Simplified Chinese. A screen reads them with `stringResource(Res.string.x)`, other code with `Strings.app`. Compose fills in only `%1$s` and `%1$d`, so write a number with decimals with `Strings.app.number` first. `SharedStringsTest` checks all three languages.
- Words that Android reads outside the screens, such as in notifications and widgets, stay in `app/`, behind `PhoneStrings`.
- The cards, buttons, rows, sheets and charts are in `org.openstrap.ui.parts`, what they draw with is in `drawing`, and the small pictures on cards are in `pictures`. A screen that moves uses them as they are.
- What a part needs from the phone itself is a small `expect` function with an Android and an iPhone side, such as in `PhoneCanvas.kt`. `PartsOnIphoneTest` checks those by their pixels.
- The screens are sorted by what they are: `today`, `sleep`, `recovery`, `activity`, `detail`, `workout`, `rewards`, `weight`, `alarms`, `device`. The words and plans they share are in `presentation` and `dashboard`.
- What a screen needs from the phone, such as its location, sharing a picture or the strap's live heart rate, it asks of `LocalPhone`. The Strap page asks `StrapSetup`, and the map is `LocalWorkoutMap`. Each app gives its own.
- Health Connect, the app's own updates and phone alerts are only on Android, so their pages stay in `app/`. So does what puts the screens together, in `ui/root`.
- The iPhone simulator shows the screens with made up readings ([`iphone/README.md`](../iphone/README.md)). Look there when you change one.
- A name loses its `Glow` when its file moves and a plain name fits, in a commit of its own. `Halo` names stay, and so does `Glow` where it means the light.

## Step 6: the iPhone app

The first version has pairing, sync, Today, Sleep, Recovery and Activity. Notifications, workouts and Apple Health come after that, widgets later.

Some things will differ, because iOS doesn't allow them:

- The strap can't buzz for calls or for other apps' notifications.
- Anything that runs on a timer while the app is closed has to use a notification set ahead of time, or wait for the strap.

## What each pull request needs

- One step, or one part of it.
- The checks in [CONTRIBUTING.md](../CONTRIBUTING.md#checks), and the shared code on the iPhone simulator, which needs a Mac with Xcode:

```bash
./gradlew :core:iosSimulatorArm64Test :ui:iosSimulatorArm64Test :protocol:iosSimulatorArm64Test :straps:heartrate:iosSimulatorArm64Test :iphone:iosSimulatorArm64Test
```

- A line on what you didn't check, such as a real phone or a real strap.
- No keys, Bluetooth addresses, serial numbers or health data, in the code or in the pull request.

## Not decided yet

- When `ios-develop` goes into `main`.
- How people will get the iPhone app.

This page changes as the work goes on. If something in it looks wrong, say so in [#135](https://github.com/sayed0am/unstrap/issues/135).
