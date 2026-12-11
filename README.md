# MaruAi

Android app for **4x image upscaling**, powered by an RRDBNet model that runs fully on-device (Vulkan GPU).

<p align="left">
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/Apache-License 2.0-yellow.svg?style=flat-square" alt="Apache License 2.0" />
  </a>
</p>

---

## Overview

MaruAi enlarges images 4x without any cloud service: your pictures never leave the phone. Everything is automatic — pick an image, choose *Photo* or *Anime*, and the app upscales it 4x at full resolution (the best tile size for your device is measured on first launch).

## Technical stack

- **AI architecture:** RRDBNet (Residual in Residual Dense Block), trained from scratch. It keeps sharp edges, line art and colours. Two models: *Photo* and *Anime*.
- **Inference engine:** runs on the **Vulkan GPU** and is built together with the app in CI (the GPU kernels are compiled to SPIR-V). The app requires Vulkan; devices without it are not supported.
- **Device setup:** the first time you press *Upscale*, the app tests the GPU and measures each model to pick its tile size (one time only, it runs again once after an update that changes the method). The photo editor works without it.
- **Home screen:** the app opens on a home page with a big logo and two actions, *Upscale 4x* and *Edit photo*.
- **Photo editor:** pro-style filters (tone curves, vibrance that protects skin tones, split toning), colour adjustments, natural skin smoothing that keeps pore texture, skin brightness and tone, a smooth jawline slimmer and subtle bigger eyes, all on-device. Faces and the person are found with ML Kit (models bundled in the app, no Internet needed); filters and colour changes only touch the person, never the background. The preview updates in real time while you drag a slider. Press and hold the preview to compare with the original.
- **Saving:** always PNG (lossless).

## Building

GitHub Actions workflow **Maru_Ai** (run it manually and give a version name) builds the release APK (signed with the debug key).

## Notes

- There is no input size limit: images are upscaled at full resolution, always 4x. Very large images need a lot of memory and time, and if the result cannot fit in the phone's memory the app shows an error instead.
- The app is Android-only (Kotlin + Vulkan). An iOS version would need a new GPU backend.

---

## Screenshots

Add screenshots to a `screenshots/` folder and link them here.
