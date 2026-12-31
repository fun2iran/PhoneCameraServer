# Phone Camera Server

Android phone camera recorder and local browser viewer. The phone's own Wi-Fi hotspot is the network; internet access and an external router are not required.

## Product priorities

1. **Fast, correct review is the primary feature.** Capture, indexing, storage and browser playback must be designed together.
2. Continuous recording uses a low-bitrate H.264 profile and a circular archive.
3. Motion events are stored separately at higher quality and are never removed by circular cleanup.
4. Recording should continue with the screen off after the user starts it while the app is visible. Android or vendor battery management may still stop it.

## Default settings

| Setting | Initial default |
|---|---:|
| Continuous archive size limit | 500 MiB |
| Continuous retention target | 24 hours |
| Continuous video | H.264, 320x240, 5-10 fps, low bitrate |
| Segment length | 1 minute |
| Motion event pre-roll | 3 seconds, if pipeline supports it |
| Motion event post-roll | 10 seconds |
| Event video | Highest stable supported profile; target 720p |
| Motion torch | On after motion confirmation |
| Normal review speeds | 1x, 2x, 4x, 8x, 16x |
| Network | Local hotspot only; no cloud upload |

The 500 MiB cap and 24-hour retention are independent limits. Delete the oldest continuous segments when either limit is exceeded. Never automatically delete protected event clips. Warn before protected files exhaust device storage.

All quality values are targets, not guaranteed capabilities. Query Camera2 output sizes and MediaCodec capabilities on the actual phone. Validate every selected profile.

## Review modes: exact timing

The app must offer two distinct sampled-overview modes, in addition to normal video playback:

| Capture sampling | Overview playback | Speed-up | 24-hour source becomes |
|---|---:|---:|---:|
| One frame every 1 second (1 fps) | 30 fps | 30x | 48 minutes |
| One frame every 500 ms (2 fps) | 60 fps | 30x | 48 minutes |

**Important:** Both modes are 30x and both take 48 minutes to review 24 hours. The 500 ms mode does not make the review 24 minutes; it captures twice as many frames and plays them at twice the output frame rate.

For the 500 ms / 60 fps mode, each captured image represents 500 ms of source time and is displayed for 1/60 second in the overview. The player must preserve capture order and timestamps, not interpolate invented motion. The 1-second / 30 fps mode follows the same rule.

Do not implement this as 172,800 individual HTTP image requests. Use a continuous indexed media stream or a local overview video/playlist with sequential decoding, bounded buffering and direct seeking. Keep overview media separate from the original continuous archive so users can inspect the original footage around an interesting moment.

A 60 fps *playback timeline* is not proof that the phone can capture, encode or decode every other stream at 60 fps. The phone must be benchmarked for sustained camera capture, hardware H.264 encode/decode, storage writes, thermal throttling and screen-off operation. If the phone cannot sustain a 60 fps encoded overview, use a 2 fps source stream with a player that schedules/repeats each decoded frame on the 60 Hz display; do not silently drop source samples. Measure actual presentation cadence in Chrome on the laptop. The laptop browser performs the review; its display, decoder and network path are part of the performance test.

## Recording and playback architecture

- Use Camera2 and MediaCodec H.264. Do not build long recordings by saving JPEG frames.
- Write short, independently recoverable MP4 segments (initial target: 1 minute) and maintain a timestamp index. A damaged segment must not corrupt the full archive.
- Use frequent enough keyframes for responsive seeking. Seek to the nearest segment/keyframe; never scan or download the whole day's archive to seek.
- Build the sampled overview as a sequential media stream with timestamps and an index that maps overview frames back to source time.
- Browser player: timeline, date/time selection, event markers, direct seeking, bounded prefetch and a small rolling cache. Test in desktop Chrome.
- Keep normal accelerated playback distinct from sampled overview. Normal 16x playback of 24 hours takes 90 minutes. The two 30x overview modes each take 48 minutes and intentionally omit source frames.
- Motion detection uses a downscaled analysis stream and temporal filtering, with configurable sensitivity/cooldown. Suppress the scene-wide brightness change caused by torch activation.
- Do not assume two simultaneous camera/encoder outputs work. Query and test the exact Camera2 stream combination on the phone. If unsupported, switch profiles at a controlled segment boundary and disclose the gap.
- Control torch through the active camera session; never open a second camera session to toggle flash.

## Android lifecycle and reliability

- Use a camera foreground service with persistent notification and Stop action.
- Start it from the visible activity after camera permission is granted. Android 13 restricts background camera access. Do not promise restart after force-stop or reboot without user action.
- Use a partial wake lock only when necessary; release it on stop and failure.
- Handle camera disconnects, encoder failure, storage exhaustion, thermal throttling, hotspot address changes, browser disconnects and process restart.
- Keep all footage local. Never upload video to GitHub or a cloud service.
- Bind the local web server to the phone's private hotspot/LAN interface and require a random local access token for archive access.

## Settings UI

Provide settings in the Android app and laptop browser for:
- continuous recording on/off;
- storage limit and retention hours;
- continuous resolution, frame rate and bitrate;
- event quality, pre-roll and post-roll;
- motion sensitivity and cooldown;
- torch on motion;
- normal playback speed and both overview sampling/playback modes;
- protected-event storage warning and manual deletion;
- archive size, event storage, free space, recording status and temperature warning where available.

Apply changes safely at segment boundaries or through a controlled restart; never alter an open MP4 in place.

## Device acceptance tests (must pass before claiming the app works)

1. Run continuous capture for at least 2 hours with the screen off; verify no unexplained gaps, corrupt segments or process death.
2. Verify actual 1 fps and 2 fps sampling against monotonic capture timestamps; no duplicate/missing samples except explicitly recorded failures.
3. Generate both overview modes and verify duration, frame order, seek mapping and audio-free playback.
4. Play each overview in desktop Chrome from the phone hotspot. Measure startup delay, dropped frames, buffering, seek latency and sustained displayed cadence. For 60 fps mode, verify 60 Hz presentation on a 60 Hz display where available.
5. Repeat while continuous recording and motion analysis are active. Monitor CPU, memory, battery, temperature and storage throughput.
6. Test low storage, network disconnect/reconnect, camera errors, app Stop, and protected-event retention.
7. Test motion event pre-roll/post-roll and torch behavior; ensure torch switching does not create a false motion loop.

A successful GitHub Actions build proves compilation only. It does not prove any device acceptance test.

## Current repository status

**Prototype only — not yet a recorder.** The current Java app is a basic Camera2 JPEG/MJPEG live-view prototype. It does not implement H.264 recording, circular storage, motion detection, event clips, foreground-service recording, searchable timeline, either sampled overview mode, or configurable settings. It has not been validated on the Redmi A2+.

## Build

GitHub Actions builds a debug APK for ARMv7 (armeabi-v7a). Open Actions, select the latest successful **Build Android APK** run, and download the **PhoneCameraServer-debug-apk** artifact.

## Device target


- Phone hotspot with laptop connected directly
- No internet connection required for local viewing


## Build status

The current implementation milestone is a foreground CameraX recorder writing one-minute MP4 files into app-private storage. Device performance and recording continuity still require on-device testing.
