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
