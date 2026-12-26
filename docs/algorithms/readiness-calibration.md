# Readiness calibration against the strap

**Status: collecting data.** Started 2026-10-16. Revisit after about two weeks of daily data, around **2026-10-30**. unstrap's Readiness formula stays as it is until then.

## Why

The strap computes its own Readiness (channel module `0x0049`). unstrap computes its own as well (see [recovery.md](recovery.md)). The two can disagree a lot. On the first day:

| | Strap | unstrap |
|---|---|---|
| Readiness | 91 | 52 |
| HRV part | 89 (62 ms overnight) | none yet: no HRV baseline ("learning 0/14 nights") |
| Resting HR part | 86 (66 bpm) | none yet |
| Skin temperature part | 100 | none yet |
| Breathing (AHI) part | 100 | none yet |
| Sleep | not a part of the strap's score | 3h 30m asleep, scored low; carries most of the 52 |

A single day can't support a fit, so we collect first. Possible changes once there's data:

* Scale unstrap's HRV and resting-HR parts to match the strap's (HRV 30 % and RHR 22 % of our weight).
* Use the strap's parts while unstrap's own baselines are still learning.
* Keep unstrap's sleep parts either way. The strap leaves sleep out, so its score reads high after a short night.

## What is collected

* **When:** at the end of every sync (`HistorySync.syncReadiness`), unstrap asks the strap for its score (`08 <since>`).
* **What comes back:** one record per day. Asking for the last 7 days returned 4 to 8 records each time on firmware 3.27.0.1 ([#120](https://github.com/sayed0am/unstrap/issues/120), from another strap, not repeated on ours). This page used to say the strap holds only its latest score. That came from a test on 3.25.0.3, probably on a strap with one day of data.
* **What unstrap asks for:** scores after the newest one it has, as Zepp does, so days missed between syncs come with the next one. With none saved it asks for about the last 2 days, so a new install misses older scores the strap may still hold.
* **Stored in:** table `strap_readiness`, one row per local day (`day` = local midnight, epoch seconds).
  * `score`
  * `hrvScore`, `restingHrScore`, `skinTemperatureScore`, `breathingScore`
  * `sleepHrv` (ms) and `sleepRestingHr` (bpm)
  * `algorithmVersion` (the strap reported `4.3`). A score marked `4.4` seems to be made by Zepp's phone code and written back to the strap. It combines the parts differently (see "Soft-minimum fusion"), so don't compare the two as one. unstrap keeps a `4.3` score it has saved when a `4.4` one arrives for the same day. If Zepp writes its score before unstrap syncs, the `4.3` one is already gone from the strap
* **unstrap's own score is not stored.** It is computed from the synced data (`RecoveryEngine`), so the score for any past day can be recomputed during the comparison.

**Gaps:** in a check of 44 days (2026-11-07 to 2026-12-20), the 13 without a score were the ones with no sleep recorded, or about an hour of it. How many days the strap keeps isn't tested, so sync at least once a week while collecting.

## Pulling the data

On a debug build connected over adb:

```bash
adb shell run-as org.openstrap.app cat databases/openstrap.db > openstrap.db
adb shell run-as org.openstrap.app cat databases/openstrap.db-wal > openstrap.db-wal
sqlite3 openstrap.db "SELECT date(day, 'unixepoch', 'localtime'), score, hrvScore, restingHrScore, skinTemperatureScore, breathingScore, sleepHrv, sleepRestingHr FROM strap_readiness ORDER BY day"
```

## Check-in and nightly inputs

Agreement with the strap is agreement with another unvalidated score, so the review also needs a within-user test ([evidence-review.md](evidence-review.md), implementation step 1):

* **Morning check-in** (Today screen, before noon): how you feel, 1 (poor) to 5 (great). Table `check_in`, one row per local day.
* **Tags** were removed from the app: they changed no score. Old rows in table `day_tag` are still exported, imported and written to the backtest CSV.
* **unstrap's own nightly inputs**, logged each time the day's score is computed. Table `night_metrics`: `hrvLn` (`hrv_n`, ln of the mean gated RMSSD, 5–200 ms), `rhrLowest30` (`rhr_n`), `rhrMeanSleep`, `rhrP10`, the sample counts, and the strap's `sleepHrv` / `sleepRestingHr` for the same night.

All of these are in the CSV backup (`check_in.csv`, `day_tag.csv`, `night_metrics.csv`).

## Backtest harness

`Backtest` (`app/src/main/kotlin/org/openstrap/app/data/Backtest.kt`) replays `RecoveryEngine` one day at a time and writes one CSV line per day: our Readiness and every contributor, the nightly inputs, the strap's score and parts, the check-in and the tags. Each day only sees data up to its own end, as the phone would have.

Run it on a pulled database (with its `-wal` beside it) or on a CSV backup zip:

```bash
./gradlew testDebugUnitTest --tests '*BacktestTest*replay*' \
  -Pbacktest=/path/to/openstrap.db -PbacktestProfile=1990,Male,450 -PbacktestOut=/tmp/backtest.csv
```

The profile is birth year, sex and, when you set your own, sleep need in minutes. The database is copied first, so Room's migration never touches the original. Without `-PbacktestOut` the CSV goes to `app/build/backtest.csv`. The days use the machine's time zone, so run it in the zone the data was recorded in.

### Replay of 2026-12-25

39 days, 16 of them scored, before and after leaving out sleeps logged off the body and scoring sleep balance by the average shortfall ([calculations.md](calculations.md)):

| | Before | After |
|---|---|---|
| Sleep balance, mean (range) | 41 (0 to 82) | 85 (58 to 100) |
| Readiness, mean | 68.8 | 73.0 |
| Strap's score above ours, mean | 21.2 | 16.9 |

Readiness moved by −3 to +8 a day. Being closer to the strap isn't the reason for the change, as the strap leaves sleep out. There were too few check-ins on scored days to compare against how the days felt.

The same replay showed Energy at wake hardly moving with the night. What changed and the numbers are in [recovery.md](recovery.md#energy-0100-minute-by-minute), "Sleep length".

## Soft-minimum fusion

The strap and Zepp's phone code both combine their parts with a soft minimum: each part weighs e^(−k·(s/100)²), and the score is Σ w·s / Σ w, cut to a whole number. They use a different k:

| Algorithm | Runs on | k | A part at 0 counts |
|---|---|---|---|
| 4.3 | the strap | about 2.77 | 16× a perfect one |
| 4.4 | Zepp's phone code (analysis `native/06-readiness.md` §4.8) | 1 | 2.7× a perfect one |

**How we know the strap's k.** Reported in [#120](https://github.com/sayed0am/unstrap/issues/120) from the strap's own log, then checked on 31 strap scores of version 4.3 from another strap (2026-11-07 to 2026-12-20, firmware 3.27.0.1):

* 28 of them have all four parts (HRV, resting HR, skin temperature, breathing). k = 2.77 gives every one exactly. k = 1 gives 6 of 28.
* Any single k from 2.67 to 2.80 fits all 28. The strap's log in #120 narrows it to 2.755 to 2.792, which we haven't repeated.
* The other 3 have two parts, both 100, and a score of 99. That is probably rounding on the strap.
* The first day's record above (89, 86, 100, 100) gives 91 with k = 2.77 and 92 with k = 1.

Until 2026-12-26 this page used k = 1 for the strap. That only matched the first record with breathing left out, which the strap doesn't do.

unstrap uses a weighted mean, and caps the score at worst + 30 when a physiological part is below 40. `Recovery.softMinimum` keeps unstrap's importance weights and adds the strap's: w = weight · e^(−k·(s/100)²), score = Σ w·s / Σ w. It drops the red-flag cap; the Alert cap stays. The app still shows the weighted mean (`SOFT_MIN_FUSION` is off). The backtest writes both scores side by side for each day: `readiness` (shown), `readiness_soft_min`, then `strap_score` and `strap_algorithm_version`. The fusion uses the k of that day's version, and the strap's when there is no strap score.

At the review (about 2026-11-06, once there are 14+ scored nights), run the backtest and compare:

* `readiness` against `readiness_soft_min`: how often they differ by more than 5, and on which days. Expect the soft minimum lower on days with one weak part and close to the mean on even days. Check that it still catches the red-flag days (`capped` true, no alert) without the hard cap.
* Each against `strap_score`: mean difference and spread. The strap leaves sleep out, so also compare with the sleep columns (`c_sleep`, `c_sleep_balance`) set aside.
* The check-in: which of the two tracks `check_in` better. Agreement with the strap alone isn't evidence either way.

Switch `SOFT_MIN_FUSION` on only if the soft minimum is at least as good on both, and record the numbers here.

**Also test whether the strap scores against population curves only** (`native/06` §9, idea 1). For each `strap_readiness` row, compute Zepp's population-curve HRV and RHR parts from the row's own `strap_sleep_hrv` / `strap_sleep_resting_hr` and the user's age (§4.3, §4.4), fuse them with the skin temperature and breathing parts by the soft minimum (equal base weights, the k of the row's `strap_algorithm_version`) and compare with `strap_score`. If they keep matching after 7+ nights, the strap has no personal history and unstrap could reproduce its score exactly; if they drift apart, the strap keeps its own baselines and the z-curves in §4.3–4.5 are the model to fit.

## When revisiting

1. Check that there are at least 10–14 days of rows and that unstrap's baselines have finished learning.
2. For each day, recompute unstrap's Readiness and its contributors. Put them next to the strap's score and parts.
3. Compare part by part:
   * our HRV balance against the strap's `hrvScore`
   * our resting HR against `restingHrScore`
   * our temperature against `skinTemperatureScore`

   Then compare the overall score with the sleep parts left out.
4. Decide between rescaling our parts, falling back to the strap's parts while learning, or leaving the formula alone. Record the decision and the numbers here, and update [recovery.md](recovery.md).
