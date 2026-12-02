# Stage 6 — Audio and Input

## Implemented in the Android host

- Keyboard key down/up events are normalized and submitted to a bounded native event queue.
- Mouse movement, buttons and wheel events are normalized.
- Gamepad buttons arrive through Android key events; joystick axes include X/Y, Z/RZ, triggers and hat axes.
- Touch-control buttons can emit Android key down/up events.
- Android PCM playback uses a streaming `AudioTrack` endpoint (16-bit PCM, mono/stereo, default 48 kHz).
- Native queue diagnostics expose accepted/dropped event counts.

## Important integration boundary

This stage currently implements the Android-side input normalization/queue and PCM playback endpoint. It does **not** yet inject input into Wine or capture audio from Wine. A guest-side transport still has to connect the queue to the selected Wine window/input backend (for example SDL/X11) and deliver Wine audio through a guest audio server/IPC PCM stream to `AudioOutput.writePcm16`.

Therefore, do not describe keyboard, mouse, gamepad or Windows audio as end-to-end working until that guest transport is implemented and tested with a real Windows program on a MediaTek device.

## Synchronization

- Input events are timestamped in the native queue with monotonic nanoseconds.
- The queue is bounded (512 events); overflow drops the oldest event and increments a counter.
- AudioTrack owns Android audio buffering and blocks on PCM writes. The future IPC producer must use a bounded PCM ring buffer and avoid blocking the UI/input thread.
- No artificial coupling of input and audio clocks is introduced. A/V sync must be measured after the guest audio transport and game presentation path exist.
