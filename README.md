# Tap Replay

Record a series of taps on your Android phone and replay them, once or in a loop.
No root, no computer, no ads, no internet access. Android 8.0 or newer.

## Install

1. Download the APK from the Releases page and open it on your phone.
2. Open Tap Replay, read what the accessibility permission is for, and turn the service on.
3. If the switch is greyed out, try it once, then open **App info**, tap **⋮** and choose
   **Allow restricted settings**. Android asks for this on apps installed outside a store.
4. Optional: add the **Tap Replay** tile to the panel you swipe down from the top. It shows
   and hides the floating bar.

## Use

| Button | What it does |
|---|---|
| ● | Starts recording. Tap as usual; each tap also reaches the app you are using. |
| ■ | Stops recording or replaying. |
| ▶ | Replays the chosen recording. |
| ☰ | Opens your recordings, where you can choose, rename, delete and adjust them. |
| ✕ | Hides the bar. |

While recording, the screen border is red when the app is ready and amber for a moment after
each tap. Wait for red before the next tap.

Each recording has its own number of repeats, extra wait between repeats, and speed. Speed
changes the waits between touches, not the length of a hold or a swipe.

## Limits

- One finger at a time. A hold or swipe reaches the app only after you lift your finger.
- A replay does not look at the screen. If a popup appears or something loads slowly, the
  next taps land in the wrong place, so leave some spare time when you record.
- You can tap the screen during a replay, but a replayed tap interrupts a finger you are
  holding down.
- Some apps and games forbid automation. Check their rules first.

## Privacy

Recordings are stored only on your phone. The app has no internet permission and cannot read
what is on your screen. A recording holds the position and timing of every touch, so do not
record yourself typing a password or PIN.

## Build

Needs JDK 17 or newer and the Android SDK.

```
./gradlew testDebugUnitTest assembleDebug
```

## License

[MIT](LICENSE)
