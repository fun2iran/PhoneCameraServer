# Phone Camera Server

Android phone camera recorder and local browser viewer. The phone's own Wi-Fi hotspot is the network; internet access and an external router are not required.

## Product priorities

1. **Fast review is the primary feature.** Recording format, file layout, indexing and browser playback must be designed together so a long recording can be searched and reviewed quickly.
2. Continuous recording uses a low-bitrate profile and a circular archive.
3. Motion events are stored separately at a higher quality and are never removed by circular cleanup.
4. The recorder should continue with the screen off after the user starts it while the app is visible. Android may still stop it if the user force-stops the app, the OS kills it, or device-specific battery management intervenes.

## Default settings (all user-configurable)

| Setting | Initial default |
|---|---:|
| Continuous archive size limit | 500 MiB |
| Continuous retention target | 24 hours |
| Continuous video | H.264, 320x240, 5-10 fps, low bitrate |
| Segment length | 1 minute |
| Motion event pre-roll | 3 seconds, if encoder pipeline supports it |
| Motion event post-roll | 10 seconds |
| Event video | Highest stable profile supported by the phone; initial target 720p |
| Motion torch | On, after motion confirmation |
| Review speeds | 1x, 2x, 4x, 8x, 16x |
| Network | Local hotspot only; no cloud upload |

The storage cap and retention period are separate limits. The circular archive removes the oldest continuous segments when either limit is exceeded. Motion-event files are outside this cleanup policy. The app must show storage usage and warn when event files or other protected files consume too much space; it must never silently delete protected events.

The initial quality values are starting points, not guaranteed device capabilities. The app must query supported Camera2 output sizes and encoder capabilities and select a stable profile. Settings must be validated against the phone's actual capabilities.

## Recording and playback architecture

- Use Camera2 for capture and MediaCodec for H.264 encoding. Do not build long recordings by saving individual JPEG frames.
- Use short, independently recoverable MP4 segments plus a timestamp/index database. A damaged or interrupted segment must not corrupt the entire day's archive.
- Keep segment duration and keyframe interval short enough for accurate seeking. The browser timeline must jump to the nearest segment/keyframe rather than download or scan the entire day's video.
- Provide a continuous timeline, date/time selection, thumbnails or event markers, and direct segment seeking.
- Provide normal accelerated playback (up to 16x initially) and a separate sampled-frame overview/time-lapse mode for scanning long periods quickly. At 16x, 24 hours still takes 90 minutes to watch; compressing 24 hours into 10 minutes requires 144x and therefore must be a sampled overview that skips source frames. Never label that overview as full-frame smooth playback.
- A high-speed review cannot show every source frame while compressing 24 hours into a few minutes. The UI must distinguish accelerated playback from sampled overview; it must not claim lossless, perfectly smooth real-time detail at extreme speeds.
- Browser playback should use buffered prefetching and a small rolling cache so moving between adjacent segments has minimal delay. The exact container/playlist strategy must be validated in desktop Chrome before it is finalized.
- Motion detection should use a downscaled analysis stream and temporal filtering, with configurable sensitivity and a cooldown. Ignore the scene-wide brightness change caused by switching the torch so it does not retrigger itself.
- Event recording must not depend on a second camera instance. The implementation must first verify whether the phone supports the required simultaneous Camera2 output/encoder combination. If it does not, use a controlled camera-session/profile switch and clearly handle the short transition; do not pretend both qualities are being recorded simultaneously.
- Torch control must be coordinated through the active camera session. Never open a second camera session just to toggle the flash.

## Android lifecycle and safety

- Run capture in a foreground service with a persistent notification and an explicit Stop action.
- Start the camera service from the visible activity after camera permission is granted. On Android 13, background camera access is subject to foreground-service and while-in-use restrictions; do not promise that recording can automatically restart after force-stop or reboot without a user action.
- Use a partial wake lock only when necessary and release it on stop/failure.
- Handle camera disconnects, storage exhaustion, thermal warnings, hotspot address changes, browser disconnects and process restarts.
- Keep recording local. Do not upload video to GitHub, a cloud service, or any remote server.
- The local web server should expose only the phone's private hotspot/LAN interface and should not be exposed to the public internet. Add a random local access token before enabling archive downloads.

## Settings UI

Provide settings in the Android app and mirror essential controls in the laptop browser:

- continuous recording on/off;
- storage limit and retention hours;
- continuous resolution, frame rate and bitrate presets;
- event resolution/quality, pre-roll and post-roll;
- motion sensitivity and cooldown;
- torch on motion;
- playback speed and overview sampling rate;
- protected-event storage warning and manual deletion;
- current archive size, event storage size, free device storage, recording status and temperature warning where available.

Changing recording settings while active must be applied safely (at a segment boundary or with a controlled restart), not by corrupting an open file.

## Current repository status

**Prototype only — not yet a 24-hour recorder.** The current Java app is a basic Camera2 JPEG/MJPEG live-view prototype. It does not yet implement H.264 recording, circular storage, motion detection, event clips, foreground-service recording, a searchable timeline, playback acceleration, or configurable settings. A successful GitHub Actions build proves compilation only; it does not prove camera operation or thermal stability on the Redmi A2+.

## Build

GitHub Actions builds a debug APK for ARMv7 (armeabi-v7a). Open Actions, select the latest successful **Build Android APK** run, and download the **PhoneCameraServer-debug-apk** artifact.

## Device target

- Xiaomi Redmi A2+ (Android 13 / API 33)
- ARMv7 (armeabi-v7a)
- Phone hotspot with laptop connected directly
- No internet connection required for local viewing
