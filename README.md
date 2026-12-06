# Screen Recorder

A Fabric client-side mod that records Minecraft gameplay to MP4 at native speed. Press `N` to start/stop recording, `Ctrl+N` to open settings. Videos are saved to the `screenshots/` folder.

## Features

- **Full-frame recording**: captures the completely composited frame — world, HUD, open GUI screens, and shader post-processing. What you see is what gets recorded.
- **Shader compatible**: works with Iris/OptiFine-style shader setups. Verified with BSL Classic, MakeUp UltraFast, SoftVoxelsLite, CelShade, and Complementary (COM) low/high. Other Iris-based shader packs work on the same principle.
- **Audio recording**: optional game audio and/or microphone, encoded to AAC.
- **Configurable quality**: resolution presets from 160P to 4K and frame rates from 10 to 90 fps.
- **Auto bilingual UI**: the settings screen and chat messages automatically switch between Chinese and English based on the Minecraft language setting (Chinese `zh*` → Chinese, all other languages → English).
- ** Wide compatibility**: a single jar supports Minecraft 1.20.x and 1.21.x (`>=1.20 <=1.21.99`). Coexists with 20+ popular Fabric mods including Sodium, Iris, Lithium, Phosphor, Starlight, Jade, Mod Menu, REI, Tweakeroo, Malilib, Gamma Utils, EntityCulling, Veinminer, OreHarvester, LuckPerms, Baritone, DangoMusic, Fabric Language Kotlin, Cloth Config, and more.

## Requirements

- Fabric Loader >= 0.15.0
- Fabric API
- Java 17+
- **FFmpeg** must be installed. On PC, install FFmpeg and add it to PATH. On Android/Termux: `pkg install ffmpeg`.

## Usage

| Key | Action |
|-----|--------|
| `N` | Start / stop recording |
| `Ctrl+N` | Open settings (quality, frame rate, game audio, microphone) |

Recordings are saved to `screenshots/recording_YYYY-MM-DD_HH.MM.SS.mp4`.

## Building

Standard Fabric project. Run `gradle build`, then copy `build/libs/screenrecorder-*.jar` (the remapped jar, not `-sources.jar`) into your mods folder.

## License

GPL-3.0. See [LICENSE](LICENSE).
