# AirLink

AirLink is a production-quality Android application that enables extremely fast, secure, peer-to-peer file sharing with an experience that feels as smooth as AirDrop. It relies entirely on Android's public APIs without utilizing any proprietary protocols or assets.

## Core Features
* **Zero-Configuration Discovery:** Seamlessly find nearby devices using a combination of BLE Advertising/Scanning and Wi-Fi Direct.
* **Instant Peer-to-Peer Transfer:** Uses high-speed direct TCP sockets over a Local Area Network or Wi-Fi Direct Group.
* **End-to-End Encryption:** Implements Elliptic Curve Diffie-Hellman (ECDH) key exchange combined with AES-256-GCM encryption for all network traffic.
* **Premium Design System:** A beautifully crafted Material 3 UI featuring dark slate colors, custom glassmorphism components, and dynamic micro-animations.

## Architecture
The application is built using a modern **Clean Architecture** approach with a heavily modularized structure to enforce separation of concerns and lightning-fast incremental builds.

### Multi-Module Structure
* `:app`: The main application module containing the Jetpack Compose navigation graph and Hilt entry points.
* `:core:*`: Foundational services such as `:core:bluetooth`, `:core:wifi`, `:core:crypto`, `:core:sockets`, `:core:storage`, and `:core:notification`.
* `:domain`: Pure Kotlin module defining all core models (e.g., `Device`, `TransferJob`) and interface repositories.
* `:data`: Implements domain repositories utilizing dependencies from the core modules.
* `:designsystem`: A unified Compose library hosting the AirLink theme, custom fonts, colors, and highly reusable, polished widgets (e.g., `GlassCard`, `GlassButton`, `AirLinkRadar`).
* `:feature:*`: Independent UI flows including `:feature:discovery`, `:feature:transfer`, `:feature:receive`, `:feature:history`, `:feature:qr`, `:feature:profile`, and `:feature:settings`.

## Build Instructions
1. Open the project in Android Studio (Jellyfish or newer recommended).
2. Ensure you have the Android SDK for API 34 installed.
3. Build the project:
   ```bash
   .\gradlew.bat assembleDebug
   ```
4. Run unit tests:
   ```bash
   .\gradlew.bat test
   ```

## Design Overview
AirLink leverages a sophisticated UI aesthetic:
- **Color Palette:** HSL-tailored premium colors including `PrimaryPurple`, `SecondaryIndigo`, `AccentCyan`, and deep `DarkBackground` hues.
- **Glassmorphism:** Frosted glass effects via the custom `GlassCard` composable, ensuring an immersive depth effect on modern Android devices.
- **Typography:** Uses Google's modern `Outfit` font family.
- **Animations:** Fluid state transitions, radar pulse animations for device discovery, and liquid-like circular progress indicators for file transfers.

## Security
Every transfer initiates an ECDH key agreement followed by symmetric AES-256-GCM encryption. Nonces are dynamically generated per frame to prevent replay attacks, ensuring military-grade security over public or untrusted Wi-Fi environments.

<!-- about-the-author:start -->

<br />

<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=gradient&customColorList=6,11,20&height=120&section=header&text=About%20the%20Author&fontSize=30&fontColor=ffffff&fontAlignY=65&animation=fadeIn" width="100%" alt="About the Author" />

<a href="https://github.com/ravindran-dev">
  <img src="https://avatars.githubusercontent.com/ravindran-dev?size=220" width="110" alt="Ravindran S" />
</a>

<h3>Ravindran S</h3>

<a href="https://github.com/ravindran-dev">
  <img src="https://readme-typing-svg.demolab.com?font=Fira+Code&weight=500&size=16&duration=2800&pause=900&color=7F3FF2&center=true&vCenter=true&width=520&height=32&lines=AI+%26+ML+Engineer;Linux+%26+Systems+Builder;Full-Stack+Developer;Edge+AI+%C2%B7+Wayland+%C2%B7+Rust" alt="AI & ML Engineer · Linux & Systems Builder · Full-Stack Developer" />
</a>

<p>
  <img src="https://img.shields.io/badge/B.E.%20CSE%20(AI%20%26%20ML)-Chennai%20Institute%20of%20Technology-7F3FF2?style=flat-square" alt="B.E. CSE (AI & ML), Chennai Institute of Technology" />
  <img src="https://img.shields.io/badge/Based%20in-Chennai%2C%20India-1f2937?style=flat-square" alt="Chennai, India" />
</p>

<sub>I build keyboard-first Linux desktops, small and fast edge-AI models, and full-stack products that run where people need them.</sub>

<br /><br />

<table>
  <tr>
    <td align="center" width="25%"><img src="https://raw.githubusercontent.com/Tarikul-Islam-Anik/Animated-Fluent-Emojis/master/Emojis/Animals/Penguin.png" width="36" alt="" /><br /><b>Linux &amp; Systems</b><br /><sub>Wayland desktops, Arch tooling, kernel-level security</sub></td>
    <td align="center" width="25%"><img src="https://raw.githubusercontent.com/Tarikul-Islam-Anik/Animated-Fluent-Emojis/master/Emojis/Hand%20gestures/Brain.png" width="36" alt="" /><br /><b>Edge AI &amp; ML</b><br /><sub>Sub-1 GFLOP vision models, local LLM agents</sub></td>
    <td align="center" width="25%"><img src="https://raw.githubusercontent.com/Tarikul-Islam-Anik/Animated-Fluent-Emojis/master/Emojis/Objects/Laptop.png" width="36" alt="" /><br /><b>Full-Stack</b><br /><sub>FastAPI, TypeScript and Next.js, native Kotlin</sub></td>
    <td align="center" width="25%"><img src="https://raw.githubusercontent.com/Tarikul-Islam-Anik/Animated-Fluent-Emojis/master/Emojis/Objects/Keyboard.png" width="36" alt="" /><br /><b>R NVIM</b><br /><sub>A fast, keyboard-first Neovim setup</sub></td>
  </tr>
</table>

<br />

<img src="https://skillicons.dev/icons?i=py,cpp,rust,go,ts,react,fastapi,pytorch,linux,arch,docker,aws&theme=dark" alt="Python, C++, Rust, Go, TypeScript, React, FastAPI, PyTorch, Linux, Arch, Docker, AWS" />

<br /><br />

<a href="https://ravindran-dev.github.io"><img src="https://img.shields.io/badge/Portfolio-ravindran--dev.github.io-7F3FF2?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Portfolio" /></a>
<a href="https://github.com/ravindran-dev"><img src="https://img.shields.io/badge/GitHub-ravindran--dev-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub" /></a>
<a href="https://www.linkedin.com/in/ravindran-s-982702327"><img src="https://img.shields.io/badge/LinkedIn-Ravindran%20S-0A66C2?style=for-the-badge&logo=linkedin&logoColor=white" alt="LinkedIn" /></a>
<br />
<a href="https://leetcode.com/u/ravindrans_dev/"><img src="https://img.shields.io/badge/LeetCode-ravindrans__dev-FFA116?style=for-the-badge&logo=leetcode&logoColor=111111" alt="LeetCode" /></a>
<a href="https://stackoverflow.com/users/32134462/ravindran-s"><img src="https://img.shields.io/badge/Stack%20Overflow-Ravindran%20S-F58025?style=for-the-badge&logo=stackoverflow&logoColor=white" alt="Stack Overflow" /></a>
<a href="mailto:ravindrans.dev@gmail.com"><img src="https://img.shields.io/badge/Email-ravindrans.dev%40gmail.com-EA4335?style=for-the-badge&logo=gmail&logoColor=white" alt="Email" /></a>

<br /><br />

<a href="https://github.com/ravindran-dev"><img src="https://img.shields.io/github/followers/ravindran-dev?label=Follow%20%40ravindran-dev&style=social" alt="Follow @ravindran-dev" /></a>

<sub>If this project helped you, a star on the repo means a lot.</sub>

<img src="https://capsule-render.vercel.app/api?type=waving&color=gradient&customColorList=6,11,20&height=90&section=footer" width="100%" alt="" />

</div>

<!-- about-the-author:end -->
