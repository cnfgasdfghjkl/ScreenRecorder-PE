# Screen Recorder (PE)

Pojav/FCL (Android) Edition of Screen Recorder. Records Minecraft gameplay to MP4 with **native microphone audio** via Android AAudio (JNI) — no Termux, no ffmpeg audio devices required.

## Why PE?
On Android/Pojav/FCL, Termux ffmpeg has no pulse/dshow audio input device, so enabling audio made FFmpeg exit immediately and produced no output file. The PE edition captures the microphone directly through Android's AAudio API (compiled native library bundled in the jar), then muxes the WAV into the MP4 with FFmpeg.

## Notes
- **Microphone**: works via AAudio.
- **Game audio**: NOT available on Android — the system does not allow one app to capture another app's playback. The PC edition supports it.
- Video capture still uses FFmpeg (system or bundled). Press `N` to record, `Ctrl+N` for settings.
- Auto CN/EN UI based on the Minecraft language setting.

## License
GPL-3.0.
