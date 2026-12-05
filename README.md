# MaruAi

Android app for **4x image upscaling**, powered by an RRDBNet model that runs fully on-device (Vulkan GPU).

<p align="left">
  <a href="https://github.com/icecat8-lab/VVA">
    <img src="https://img.shields.io/badge/VVA-Framework-blue?style=flat-square&logo=github" alt="VVA Framework" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/Apache-License 2.0-yellow.svg?style=flat-square" alt="Apache License 2.0" />
  </a>
</p>

---

## Overview

MaruAi enlarges images 4x without any cloud service: your pictures never leave the phone (see [PRIVACY.md](PRIVACY.md)). Everything is automatic — pick an image, choose *Photo* or *Anime*, and the app picks the best tile size and input size for your device on first launch.

## Technical stack

- **AI architecture:** RRDBNet (Residual in Residual Dense Block), trained from scratch. It keeps sharp edges, line art and colours. Two models: *Photo* and *Anime*.
- **Inference engine:** **[VVA](https://github.com/icecat8-lab/VVA)**, running on the **Vulkan GPU**. The app requires Vulkan (devices without it are not supported). VVA is built together with the app from the embedded copy in `vva/` (Gradle module `:vva-android`; the GPU kernels are compiled to SPIR-V in CI), so no separate library release is needed.
- **First launch:** a one-time *Calibrate* step tests the GPU and measures each model to pick its tile size and maximum input size. It runs again once after an update that changes the calibration method.
- **Image processing in Rust:** `native/maru_image` (no external crates) does the Lanczos resizing of the input photo. If the library cannot load, the app falls back to its Kotlin code.
- **Saving:** PNG (lossless, default) or JPEG, chosen in Settings.

## Building

GitHub Actions workflow **Maru_Ai** (run it manually and give a version name) builds the APK and the AAB.

### Publishing to Google Play

Google Play needs an **AAB signed with your own key**. Without one, CI signs with a temporary debug key: that build installs fine but cannot be uploaded to Play and cannot update an older install.

1. Create a key once (keep the file and passwords safe — if you lose it you cannot update the app under the same key):
   ```sh
   keytool -genkeypair -v -keystore maru-release.jks -alias maru \
     -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 maru-release.jks > maru-release.b64
   ```
2. In the GitHub repo go to **Settings → Secrets and variables → Actions** and add:

   | Secret | Value |
   | --- | --- |
   | `MARU_KEYSTORE_BASE64` | contents of `maru-release.b64` |
   | `MARU_KEYSTORE_PASSWORD` | the keystore password |
   | `MARU_KEY_ALIAS` | `maru` (the alias you used) |
   | `MARU_KEY_PASSWORD` | the key password |

3. Run the workflow. The AAB in the artifact/release is signed and ready to upload. The version code is the workflow run number, so it grows on every build.
4. In Play Console you also need: the privacy policy URL (`https://github.com/icecat8-lab/MaruAi/blob/main/PRIVACY.md`), the *Data safety* form (the app collects no data), and the *foreground service* declaration (type: data processing, used to keep an image job running while the app is in the background).

## Notes

- The input photo is reduced to at most 1024 px on the long edge and about 1 MP (less on slower GPUs, measured per model at calibration) before the x4 upscale, to keep one image to roughly under a minute. Change `MAX_INPUT_EDGE`, `MAX_INPUT_PIXELS` and `TARGET_SECONDS` in `MainActivity.kt` to trade time for size.
- The app is Android-only (Kotlin + Vulkan). An iOS version would need a new GPU backend.

---

## Screenshots

Add screenshots to a `screenshots/` folder and link them here.
