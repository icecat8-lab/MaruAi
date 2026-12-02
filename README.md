# MaruAi

Image Upscaler Application for Android powered by RRDBNet Architecture.

<br />

<p align="left">
  <a href="https://github.com/icecat8-lab/VVA">
    <img src="https://img.shields.io/badge/VVA-Framework-blue?style=flat-square&logo=github" alt="VVA Framework" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/Apache-License 2.0-yellow.svg?style=flat-square" alt="Apache License 2.0" />
  </a>
</p>


---

## 🌟 Overview
**MaruAi** is an Android application designed for **4x image upscaling**. the application user data privacy without relying on external cloud servers.

## 🛠️ Technical Stack
- **AI Architecture:** Utilizes the advanced **RRDBNet (Residual in Residual Dense Block)** architecture, significantly preserving sharp edges, line art, and vibrant colors specifically optimized for illustrations.
- **Core Engine:** The AI inference runs on **[VVA](https://github.com/icecat8-lab/VVA)** (Vulkan GPU with an automatic CPU fallback). The VVA library (an AAR) is downloaded from the VVA release at build time, so the app contains no native code of its own.
- **Model choice:** the main screen has a *Photo / Anime* switch that picks which of the two upscale models is used (the choice is remembered).
- **Image processing in Rust:** `native/maru_image` (no external crates) does the Lanczos resizing of the input photo. If the library cannot load, the app falls back to its Kotlin code.

---


---

## 📱 Screenshots

| Main Screen | Settings Screen |
| :---: | :---: |
| <img src="YOUR_IMAGE_URL_1" width="240" /> | <img src="YOUR_IMAGE_URL_2" width="240" /> |
