# YO Clip

Instant-replay game clipping for Windows, like Medal. YO Clip keeps recording the last moments of your screen in the background. Press a hotkey and that moment is saved as a clip.

## Features

- **Instant replay buffer**: always recording; press **F8** to save the last 15 s – 5 min.
- **Hardware encoding**: auto-detects NVIDIA NVENC, AMD AMF or Intel Quick Sync, with a CPU (x264) fallback.
- **Desktop Duplication capture** (fast, GPU), with an automatic fallback to GDI capture.
- **Game audio** captured straight from Windows (no Stereo Mix or virtual cable needed), plus an optional **microphone**.
- **Auto game naming**: clips are named after the game or app in the foreground.
- **In-game toast and sound** when a clip is saved.
- **Screenshots** (**F10**): saved to `Screenshots/` and copied to your clipboard.
- **Clip library**: thumbnails, hover previews, search, sort, favorites, rename, delete (to Recycle Bin), export.
- **Clip editor**: playback speed, frame stepping (Shift+←/→), and trimming with drag handles or **I** / **O** keys. Trims can be frame-accurate or fast lossless.
- **Tray app**: runs in the background, with an option to launch with Windows. **Shift+F8** turns the buffer on or off.
- **Settings**: monitor, resolution, FPS (30/60/120), quality, encoder, hotkeys, clips folder.

Clips are saved to `Videos\YO Clip` by default.

## Build the .exe

Requirements: Node.js 20+.

```bash
cd yo-clip
npm install
npm run dist            # installer + portable exe  -> dist/
npm run dist:portable   # portable exe only
```

`npm run dist` downloads a static ffmpeg build into `vendor/` and bundles it into the app. Build on Windows to get the installer. On Linux only the portable exe can be built, because the installer step needs wine. The GitHub Actions workflow `.github/workflows/yo-clip.yml` builds both on `windows-latest` and uploads them as the `YOClip-Windows` artifact.

## Develop

```bash
npm start
```

## How it works

ffmpeg records the screen (`ddagrab`/`gdigrab`) into rolling 2-second MPEG-TS segments in a temp folder, with a keyframe every second. The main process trims the segment set to the longest clip length. When you press the hotkey, YO Clip waits for the current segment to finish, then concatenates the newest segments into an MP4 with `-c copy`. No re-encoding is needed, so saving takes about a second whatever the clip length. System audio comes from Chromium's WASAPI loopback (`getDisplayMedia`) in a hidden window and is streamed into ffmpeg as raw PCM.
