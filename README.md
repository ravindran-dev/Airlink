<p align="center">
  <img src="docs/logo.svg" width="280" alt="AirLink logo" />
</p>

# AirLink

AirLink is a production-quality Android application that enables extremely fast, secure, peer-to-peer file sharing with an experience that feels as smooth as AirDrop. It relies entirely on Android's public APIs without utilizing any proprietary protocols or assets.

## Core Features
* **Zero-Configuration Discovery:** Seamlessly find nearby devices using a combination of BLE Advertising/Scanning and Wi-Fi Direct.
* **Instant Peer-to-Peer Transfer:** Uses high-speed direct TCP sockets over a Local Area Network or Wi-Fi Direct Group.
* **End-to-End Encryption:** Implements Elliptic Curve Diffie-Hellman (ECDH) key exchange combined with AES-256-GCM encryption for all network traffic.
* **Touch to Send:** Pick files, then bring the phones together. If several phones are around, AirLink finds the one you touched, and asks when it can’t tell. One line links the two phones on screen and fills up as the files travel. The file slides out of one screen and into the other.
* **Share Apps:** Send apps installed on your phone, including ones Google Play delivers in several parts. The other phone installs them after its owner agrees.

## Architecture
The application is built using a modern **Clean Architecture** approach with a heavily modularized structure to enforce separation of concerns and lightning-fast incremental builds.

### Multi-Module Structure
* `:app`: The main application module containing the Jetpack Compose navigation graph and Hilt entry points.
* `:core:*`: Foundational services such as `:core:bluetooth`, `:core:wifi`, `:core:crypto`, `:core:sockets`, `:core:storage`, and `:core:notification`.
* `:domain`: Pure Kotlin module defining all core models (e.g., `Device`, `TransferJob`) and interface repositories.
* `:data`: Implements domain repositories utilizing dependencies from the core modules.
* `:designsystem`: A unified Compose library hosting the AirLink theme, custom fonts, colors, and highly reusable, polished widgets (e.g., `PrimaryButton`, `BottomSheet`, `LinkStage`, `Radar`).
* `:feature:*`: Independent UI flows including `:feature:discovery`, `:feature:transfer`, `:feature:receive`, `:feature:history`, `:feature:qr`, `:feature:profile`, and `:feature:settings`.

## Build Instructions
1. Open the project in Android Studio (Jellyfish or newer recommended).
2. Ensure you have JDK 21 and the Android SDK for API 34 installed.
3. Build the project (use `gradlew.bat` on Windows):
   ```bash
   ./gradlew assembleDebug
   ```
4. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```

## Updates
AirLink checks this repository's GitHub releases when it starts and offers newer versions. See [docs/RELEASING.md](docs/RELEASING.md) for how to publish one. Checking for updates is the only time the app uses the internet.

## Design Overview
- **Color:** Navy and white with a blue-to-cyan gradient for the main action and the link. Light, dark and system themes.
- **Tab bar:** A floating glass capsule, drawn with [Kyant0/backdrop](https://github.com/Kyant0/backdrop) (Apache License 2.0). Before Android 12 it is a plain surface.
- **Typography:** `Sora` for headings and `Onest` for everything else, both under the SIL Open Font License (see `designsystem/src/main/assets/licenses`).
- **The link:** One line joins the two phones. It is dotted while they look for each other, fills with progress, and breaks where a transfer stopped.
- **Accessibility:** Layouts adapt to large text and small screens, and animations stop when Android's animations are turned off.

## Security
Every transfer starts with an ECDH key agreement, and everything after it is encrypted with AES-256-GCM using a new nonce for every frame.

The key agreement does not yet verify who is on the other end, so an attacker who can actively intercept the connection could pose as the other phone.

<!-- about-the-author:start -->

<br />

<p align="center">
  <img src="https://raw.githubusercontent.com/ravindran-dev/ravindran-dev/main/assets/author-banner.svg" width="100%" alt="About the Author" />
</p>

<p align="center">
  <a href="https://github.com/ravindran-dev">
    <img src="https://avatars.githubusercontent.com/ravindran-dev?size=220" width="110" alt="Ravindran S" />
  </a>
</p>

<h3 align="center">Ravindran S</h3>

<p align="center">
  <b>AI &amp; ML Engineer · Linux Systems Builder · Full-Stack Developer</b><br />
  B.E. CSE (AI &amp; ML) at Chennai Institute of Technology, Chennai, India
</p>

<p align="center">
  I build keyboard-first Linux desktops, small and fast edge-AI models, and full-stack products.
</p>

<p align="center">
  <img src="https://raw.githubusercontent.com/ravindran-dev/ravindran-dev/main/assets/focus.svg" width="90%" alt="Linux and systems · Edge AI and ML · Full-stack · Open source (AWS s2n-tls contributor)" />
</p>

<p align="center">
  <img src="https://skillicons.dev/icons?i=py,cpp,rust,go,ts,react,fastapi,pytorch,linux,arch,docker,aws&theme=dark" alt="Python, C++, Rust, Go, TypeScript, React, FastAPI, PyTorch, Linux, Arch, Docker, AWS" />
</p>

<p align="center">
  <a href="https://ravindran-dev.github.io"><img src="https://img.shields.io/badge/Portfolio-ravindran--dev.github.io-7C3AED?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Portfolio" /></a>
  <a href="https://github.com/ravindran-dev"><img src="https://img.shields.io/badge/GitHub-ravindran--dev-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub" /></a>
  <a href="https://www.linkedin.com/in/ravindran-s-982702327"><img src="https://img.shields.io/badge/LinkedIn-Ravindran%20S-0A66C2?style=for-the-badge&logo=linkedin&logoColor=white" alt="LinkedIn" /></a>
  <br />
  <a href="https://leetcode.com/u/ravindrans_dev/"><img src="https://img.shields.io/badge/LeetCode-ravindrans__dev-FFA116?style=for-the-badge&logo=leetcode&logoColor=111111" alt="LeetCode" /></a>
  <a href="https://stackoverflow.com/users/32134462/ravindran-s"><img src="https://img.shields.io/badge/Stack%20Overflow-Ravindran%20S-F58025?style=for-the-badge&logo=stackoverflow&logoColor=white" alt="Stack Overflow" /></a>
  <a href="mailto:ravindrans.dev@gmail.com"><img src="https://img.shields.io/badge/Email-ravindrans.dev%40gmail.com-EA4335?style=for-the-badge&logo=gmail&logoColor=white" alt="Email" /></a>
</p>

<p align="center">
  <sub>If this project helped you, a star on the repo means a lot.</sub>
</p>

<p align="center">
  <img src="https://raw.githubusercontent.com/ravindran-dev/ravindran-dev/main/assets/footer.svg" width="100%" alt="" />
</p>

<!-- about-the-author:end -->
