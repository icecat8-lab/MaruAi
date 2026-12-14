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
- **Home screen:** the app opens on a home page with the logo and a menu where every tool is its own button: Upscale, Filters, Adjust, and the 13 retouch modes. Tapping a tool asks for a photo and opens the editor straight on that tool; a tool strip at the bottom switches tools without going back.
- **Photo editor:** pro-style filters and colour adjustments, plus 13 retouch modes with original Maru icons: Shape (slim face, V-chin, nose, lips), Body (longer legs, slimmer body), AI Beauty and Auto retouch (one-tap presets), Hair (colour and shine), Makeup (lips, blush, eyeshadow, brows), Plump (cheeks, forehead, fill hollows), Eyes (bigger, brighter, dark circles), Contour (shadow and highlight), Skin tone, Skin detail (smooth, blemishes, texture), Lighting and a Retouch brush (spot, smooth, brighten). Everything runs on-device; faces and the person are found with ML Kit (models bundled, no Internet). Filters and colour changes only touch the person. The preview updates in real time.
- **Saving:** always PNG (lossless).

## Building

GitHub Actions workflow **Maru_Ai** (run it manually and give a version name) builds the release APK (signed with the debug key).

## Notes

- There is no input size limit: images are upscaled at full resolution, always 4x. Very large images need a lot of memory and time, and if the result cannot fit in the phone's memory the app shows an error instead.
- The app is Android-only (Kotlin + Vulkan). An iOS version would need a new GPU backend.

---

## Screenshots

Add screenshots to a `screenshots/` folder and link them here.
