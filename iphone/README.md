# unstrap on the iPhone

The start of the iPhone app. For now it has one plain screen and one job: to find out whether an iPhone keeps the strap connected and synced through a night by itself. It counts what arrives and stores no readings.

It needs a Mac with Xcode 26 or newer, Java 21 (`brew install openjdk@21`) and iOS 26, so an iPhone 11 or newer.

## In the simulator

Open `iphone/unstrap.xcodeproj`, pick a simulator and press Run. The simulator has no Bluetooth, so the app talks to a made up strap: choose **Use the pretend strap**. The switch and the button at the bottom move it out of reach and make it ask for a sync.

**Screens with made up readings** opens the app's real screens, the same code as on Android, with two weeks of made up data and a made up strap. You can start a workout there, and open You and the strap's page. They aren't joined to a real strap yet, and a run has no map.

## On your iPhone

1. Make `iphone/Signing.local.xcconfig`. Git ignores it.

   ```
   DEVELOPMENT_TEAM = ABCDE12345
   PRODUCT_BUNDLE_IDENTIFIER = com.example.unstrap
   ```

2. Pick your iPhone in Xcode and press Run.
3. Disconnect the strap from every other app, Zepp too: it can only be linked to one phone at a time.
4. Paste the strap's key and choose **Pair**.

## The overnight test

1. Pair, wait for the first sync, then lock the iPhone and leave the app alone. Don't swipe it away: iOS then stops waking it.
2. In the morning, look before you do anything else. **Syncs** should show some that say "app in the background", and **Minutes received** should be near 1,440 of 1,440.
3. Share the log from the **Log** page. It says when iOS woke the app, why, and how long each sync took. It never holds the key or a reading, only how many came and from when.

## How it fits together

| Folder | What it holds |
|---|---|
| `App/` | The screen and the Keychain, in Swift. |
| `src/commonMain/` | `StrapKeeper` keeps the strap connected and decides when to sync. |
| `src/appleMain/` | Bluetooth through CoreBluetooth. The Mac test app uses it too. |
| `src/iosMain/` | What joins the two, and iOS's extra time in the background. |
| `src/iosSimulatorArm64Main/` | The simulator's pretend Bluetooth. The build for an iPhone has none of it. |

Two things differ from Android, because iOS puts a waiting app to sleep and wakes it only for Bluetooth:

- When the strap asks for a sync, it starts at once. Android waits up to a minute first, as Zepp does.
- After a connection that fails, the app waits before the next try: 5 s, 15 s, 1 min, then 5 min. In the background iOS allows about half a minute, so there the next try comes by then.
