# Adding a strap

unstrap works with the Amazfit Helio Strap. Its code is split so another strap can be added without touching the screens, the scores or either phone's Bluetooth code. This page says how.

**A second strap can't be switched on for users yet.** The app doesn't store which strap a reading came from, so two straps would mix in one history. You can write and test a strap now, and it is switched on once the app can keep them apart.

## Before you write code

Open an issue and wait for a reply. Say:

- Which strap, and its firmware version.
- What it can send: live heart rate, history, sleep, battery.
- Whether it needs a key or an account to connect, and where the key comes from.
- How you know what it sends: its maker's documents, a Bluetooth standard, or traffic you recorded from your own strap.

Don't copy code from Gadgetbridge or any other AGPL or GPL project. Reading another project's notes is fine.

## How it fits together

| Folder | What it holds |
|---|---|
| `core/` | What the app asks of any strap. It names no strap and no phone. |
| `straps/<name>/` | One strap. It uses `core` and nothing else of ours. |
| `straps/testing/` | The tests every strap has to pass, and a pretend Bluetooth link. |
| `straps/pretend-helio/` | A made up Helio Strap. The tests use it, and the iPhone app in the simulator. |
| `protocol/` | The Helio Strap. It came first, so it has its own folder. |
| `app/` | The Android app. `Straps.kt` lists the straps it knows. |
| `iphone/` | The iPhone app, at its start. |

A strap gets an open Bluetooth connection and hands back plain readings. It never opens the database, shows text or works out a score.

## The steps

1. **Copy `straps/heartrate`.** It is the smallest strap: live heart rate from any chest strap that follows the Bluetooth standard. Name the folder after your strap and add it to `settings.gradle.kts`.
2. **Write the `StrapKind`.** It holds the strap's id, its name, whether it needs a key, how to recognise it in a Bluetooth search, and its facts. The id is stored with the data, so it never changes.
3. **Write the `Strap`.** Opening, login, battery and firmware come first. Then the extras it has:
   - `liveHeartRate` for heart rate as it is measured.
   - `history` for what it recorded while the app was away.
   - `syncCalls` if the strap says by itself when it has something new. On an iPhone that is what wakes the app at night.
   - Leave out what the strap can't do.
4. **Write its tests.** Extend `StrapContractTest` and build a bench that answers as your strap does, using `PretendLink`. Use bytes recorded from a real strap. Test your own parsers beside it.
5. **Run them on both phones' code** (the iPhone line needs a Mac with Xcode):

```bash
./gradlew :straps:<name>:jvmTest :straps:<name>:detektMainJvm
```

```bash
./gradlew :straps:<name>:iosSimulatorArm64Test
```

6. **Add it to CI.** Put the same tasks in `.github/workflows/android.yml`, next to the heart rate strap's.
7. **Open a draft pull request** with the strap's firmware, what was sent and what came back.

## Rules for readings

- Times are seconds since 1970 in UTC.
- Hand values over as the strap measured them, without a correction of your own.
- Leave out a reading the strap marks as bad. Never send a zero for it.
- Say which kind of HRV the strap sends, RMSSD or SDNN. The two can't be compared.
- Something only your strap has, such as its maker's own score, is a type in your module. The app needs a change to store it, so ask in the issue first.
- Store first, then move the place on (`setPlace`). A sync that stops halfway then loses nothing.

## Facts about the sensors

Straps measure differently, so each one says what it reads and how often in `StrapFacts`. Scores will take their limits from there, never from the strap's name.

- Put in only what you saw on a real strap, or what the maker or the standard states.
- `wobble` is how far a reading moves from night to night on someone whose body didn't change. Leave it null until someone has measured it. A guess makes a score look surer than it is.

## Recordings

Before you add recorded traffic to the repository, take out:

- The strap's Bluetooth address and serial number.
- Keys, tokens and anything from an account.
- Health data you don't want public. Everything in the repository is.

## What isn't covered yet

Alarms, buzzing, settings, workouts run on the strap and firmware updates still work with the Helio only. They join the shared rules when a second strap needs them.
