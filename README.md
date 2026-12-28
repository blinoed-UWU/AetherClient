# AetherClient & AetherLauncher

<div align="center">

```
    ___        __  __                  ______ ___            __
   /   | ___  / /_/ /_  ___  _____    / ____// (_)__  ____  / /_
  / /| |/ _ \/ __/ __ \/ _ \/ ___/   / /    / / / _ \/ __ \/ __/
 / ___ /  __/ /_/ / / /  __/ /      / /___ / / /  __/ / / / /_
/_/  |_\___/\__/_/ /_/\___/_/       \____//_/_/\___/_/ /_/\__/
```

**Minimalist Liquid Glass Minecraft 1.21.11 Fabric Client & Native Desktop Launcher**

[![GitHub Release](https://img.shields.io/github/v/release/blinoed-UWU/AetherClient?style=for-the-badge&logo=github&color=7c4dff)](https://github.com/blinoed-UWU/AetherClient/releases/latest)
[![Interactive Web Studio](https://img.shields.io/badge/Web_Studio-Live_Demo-7c5cff?style=for-the-badge&logo=googlechrome&logoColor=white)](https://blinoed-UWU.github.io/AetherClient/)
[![CI](https://github.com/blinoed-UWU/AetherClient/actions/workflows/ci.yml/badge.svg)](https://github.com/blinoed-UWU/AetherClient/actions/workflows/ci.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.11-brightgreen?style=for-the-badge&logo=minecraft)](https://fabricmc.net/)
[![Fabric](https://img.shields.io/badge/Modloader-Fabric-orange?style=for-the-badge&logo=fabric)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-21%2B-blue?style=for-the-badge&logo=openjdk)](https://openjdk.org/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-purple?style=for-the-badge&logo=kotlin)](https://kotlinlang.org/)
[![Platforms](https://img.shields.io/badge/Platform-Linux%20%7C%20Windows-lightgrey?style=for-the-badge&logo=linux)](https://github.com/blinoed-UWU/AetherClient/releases/latest)
[![License](https://img.shields.io/badge/License-GPL--3.0-success?style=for-the-badge)](LICENSE)

*Hardware-accelerated NanoVG rendering, Dual Kawase Blur shaders, 77 modules (854 settings) across 6 categories, 23 HUD widgets with live Minecraft textures/skins, Mixin-safe selective JVM bytecode agent, and an interactive browser studio.*

[Live Web Studio](https://blinoed-UWU.github.io/AetherClient/) • [Features](#-key-features) • [Installation](#-installation) • [Build from Source](#-building-from-source) • [Architecture](#-architecture) • [Configuration](#-configuration--controls) • [Releases](https://github.com/blinoed-UWU/AetherClient/releases/latest)

---

</div>

## ✨ Key Features

### 🌐 Interactive Web Studio ([blinoed-UWU.github.io/AetherClient](https://blinoed-UWU.github.io/AetherClient/))
- Try the full **ClickGUI** (7 tabs, HSB + Alpha + HEX picker, 8 live previews, `Ctrl+K` Spotlight) directly in your browser without downloading.
- Drag, scale, and snap all **23 HUD widgets** over an animated voxel scene (`Aurora`, `Dusk`, `PvP Arena`, `The End`).
- Browse every single one of the **77 modules and 854 settings** with *what / where / when* docs and 1-click jump into the live ClickGUI.
- Preview the synced **AetherLauncher v1.3.0** interface in Dark & Light modes.

---

### 💎 Minimalist Liquid Glass ClickGUI & HUD Editor (`720×468`)
- **NanoVG Hardware Vector Engine + Dual Kawase Blur**: Crisp anti-aliased typography (`Inter` / `Noto`), smooth animations, sculpted frosted glass cards with top-edge specular sheen, and GPU-accelerated background blur isolated from Blaze3D via `GlStateGuard`.
- **Redesigned `720×468` ClickGUI**: 6 categories + Favorites, instant search & `Ctrl+K` Spotlight, status footer (`N/77 active`, active glass material, dynamic bind & `RMB` reset hints), **8 live NanoVG previews** (`TargetHUD`, `Crosshair`, `Watermark`, `CustomHotbar`, `CustomBossbar`, `ChinaHat`, `CustomScoreboard`, `JumpCircles`), keybind capture, and an inline **HSB + Alpha + HEX** color picker.
- **Interactive HUD Editor**: Drag-and-drop positioning with magnetic grid snapping, widget drawer, and mouse scroll wheel scaling.
- **23 Redesigned HUD Widgets** with real Minecraft item textures & player skin avatars (`McTextureBridge`):
  - `TargetHud`, `ArmorHud`, `ArmorHudPro`, `InventoryHud`, `CooldownsHud`, `PotionsHud`
  - `DynamicIslandHud`, `WatermarkHud`, `ArrayListHud`, `RadarHud`, `CompassHud`, `FpsPingGraphHud`
  - `KeystrokesHud`, `SpeedometerHud`, `SessionStatsHud`, `ComboCounterHud`, `HotkeysHud`, `CoordsHud`, `StatsHud`
  - `ClockMemoryHud`, `ItemCounterHud`, `MediaPlayerHud`, `StopwatchHud`

---

### 🔮 Visuals, World & Atmosphere (77 Modules · 854 Settings across 6 Categories)
- **World & Camera**:
  - **Waypoints (`WaypointsModule`)**: Distance-scaled 3D world markers and off-screen edge arrows.
  - **Custom Sky (`CustomSky`)**, **Ambience (`Ambience`)**, **Time Changer (`TimeChanger`)**, **Weather (`Weather`)**, **Fullbright (`Fullbright`)**.
  - **Freecam (`Freecam`)**, **FreeLook (`FreeLook`)**, **Zoom (`Zoom`)**, **Dynamic FOV (`DynamicFov`)**, **Aspect Ratio (`AspectRatio`)**, **Motion Blur (`MotionBlur`)**, **Color Filter (`ColorFilter`)**.
- **Combat Visuals & Awareness**:
  - **2D / 3D ESP, Tracers, Hitboxes, Arrows, Item Radius**: Friend/enemy color coding (`.friend add <name>`), health bars, armor icons, and held item labels.
  - **TNT Timer (`TNTTimer`)**: Live fuse countdown above primed TNT.
  - **Pearl Predict (`PearlPredict`)**: Ballistic trajectory arc with 3D landing box and ground ring.
  - **China Hat (`ChinaHat`)**, **Jump Circles (`JumpCircles`)**, **Breadcrumbs (`Breadcrumbs`)**, **Trails (`Trails`)**, **Hit Particles (`HitParticles`)**, **Hit Color (`HitColor`)**, **Hit Sound (`HitSound`)**, **Kill Effect (`KillEffect`)**, **World Particles (`WorldParticles`)**.
  - **Viewmodel (`Viewmodel`)**, **Swing Animation (`SwingAnimation`)**, **Item Physics (`ItemPhysics`)**, **Custom Hotbar (`CustomHotbar`)**, **Crosshair (`Crosshair`)**, **HP Focus (`HpFocus`)**, **Damage Vignette (`DamageVignette`)**, **Totem Effects (`TotemEffects`)**, **Saturation Overlay (`SaturationOverlay`)**, **NoRender (`NoRender`)**.
- **Player & PvP Assistance**:
  - **Mace Helper (`MaceHelper`)**: Fall-distance critical smash timing with cobweb/water/slow-falling checks and optional post-smash Wind Charge swap.
  - **Fast Swap (`FastSwap`)**: Dual-mode offhand priority swap between Totem of Undying and spheres/talismans with hotbar fallback.
  - **Click Pearl (`ClickPearl`)**: Quick ender-pearl throw with automatic slot restoration.
  - **Auto Tool (`AutoTool`)**: Block-hardness tool selection with durability protection (≤ 5).

---

### 📦 Utility & QoL
- **Shulker Preview (`ShulkerPreview`)**: Clean container tooltip rendering real item icons and stack counts.
- **Chat Enhancements (`ChatEnhancements`)**: Timestamps, anti-spam duplicate stacking, and click-to-copy.
- **Screenshot Pro (`ScreenshotPro`)**: Instant clipboard copy & screenshot workflow enhancements.
- **Inventory Arranger (`InventoryArranger`)**, **Chest Stealer (`ChestStealer`)**, **Item Scroller (`ItemScroller`)**, **Auto TP Accept (`AutoTpAccept`)**, **Name Protect (`NameProtect`)**, **Discord Rich Presence**.

---

### 🚀 Minimalist Desktop Launcher (`AetherLauncher v1.3.1`)
- **Clean 2-Column Desktop UI**: Play/Inject (with `Ctrl+K` hint), Profiles & Friends Manager (clean `⋯` menu), Live System Diagnostics, and Settings with **live Mini-ClickGUI Theme Preview** & Material 3 Dynamic Palette Styles (Dark & Light themes).
- **Zero-Setup Dynamic JVM Injection**:
  - Bundles `jdk.attach` (`libattach.so`) directly inside the portable Linux `AppImage` runtime, plus `ProcessHandle.allProcesses()` discovery fallback.
  - Supports **PrismLauncher**, **FreesmLauncher**, **Modrinth App**, and **Official Minecraft** (`instance.cfg` `-javaagent:` patching).
- **Mixin-Safe Selective Bytecode Agent (`AetherAgentLoader` + `AetherClassTransformer`)**:
  - Hooks 22 Minecraft 1.21.11 intermediary classes while copying all untouched Mixin methods byte-for-byte with their original `StackMapTable` frames (tested against 48+ mod packs including Sodium, Flashback, ImmediatelyFast, Zoomify, ShulkerBoxTooltip, Xaero's Minimap).
  - Isolated `URLClassLoader` shim with versioned staging (`aether-agent-<sha8>.jar`) and per-class resilient retransformation.
  - In-game **UnHook** cleanly reverts bytecode and frees client classloaders without restarting Minecraft.
- **Built-in OTA Auto-Updater**: Checks GitHub Releases directly with SemVer comparison and atomic JAR updates.

---

## 📥 Installation

Choose the distribution for your platform from the [latest release](https://github.com/blinoed-UWU/AetherClient/releases/latest):

| Platform | Format | Description | Direct Download |
| :--- | :---: | :--- | :---: |
| **Linux** | `.AppImage` | Portable self-contained binary with bundled JRE + `jdk.attach` | [AetherLauncher.AppImage](https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.AppImage) |
| **Windows** | `.exe` | Native x64 launcher executable with embedded JAR & agent | [AetherLauncher.exe](https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.exe) |
| **Cross-Platform** | `.jar` | Universal executable Uber JAR (requires Java 21+) | [AetherLauncher.jar](https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.jar) |
| **Bundle Archive** | `.zip` | All-in-one archive (`AppImage`, `EXE`, `Launcher JAR`, `Agent JAR`) | [AetherLauncher.zip](https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.zip) |
| **Fabric Agent** | `.jar` | Standalone Java agent for `-javaagent:` or dynamic attach | [aether-agent.jar](https://github.com/blinoed-UWU/AetherClient/releases/latest/download/aether-agent.jar) |
| **Checksums** | `.txt` | SHA-256 checksums for all release artifacts | [SHA256SUMS.txt](https://github.com/blinoed-UWU/AetherClient/releases/latest/download/SHA256SUMS.txt) |

### Option A: Native Launcher (Recommended)
1. Download **`AetherLauncher.AppImage`** (Linux) or **`AetherLauncher.exe`** (Windows).
2. On Linux, mark executable and run:
   ```bash
   chmod +x AetherLauncher.AppImage
   ./AetherLauncher.AppImage
   ```
3. Launch **Minecraft 1.21.11 Fabric**.
4. Click **Инжектить Aether** (`Inject Aether`) on the Play screen or launch directly via a configured Prism/Freesm instance.

### Option B: Manual JVM Argument (`-javaagent`)
Add the following argument to your launcher's JVM flags:
```bash
-javaagent:"/path/to/aether-agent.jar"
```

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 21** or newer (OpenJDK / Eclipse Temurin)
- **Git**

### Build Commands
```bash
git clone https://github.com/blinoed-UWU/AetherClient.git
cd AetherClient

# 1. Build bridge, compile & test client, verify bytecode hooks & assemble agent
./gradlew :bridge:build :client:checkstyleMain :client:test :client:remapJar :agent:test :agent:assemble

# 2. Test & package Desktop Launcher (distributable + Uber JAR)
./gradlew :launcher:desktopTest :launcher:createDistributable :launcher:packageUberJarForCurrentOS

# 3. Package portable Linux AppImage (after syncing appdir/bin and appdir/lib)
bash launcher/dist/package_appimage.sh
```

Compiled outputs:
- `agent/build/libs/aether-agent.jar`
- `client/build/libs/aether-client-1.0.0.jar`
- `launcher/dist/AetherLauncher.AppImage`
- `launcher/dist/AetherLauncher.jar`
- `launcher/dist/AetherLauncher.exe`
- `launcher/dist/AetherLauncher.zip`

---

## 🏛️ Architecture

```mermaid
flowchart TD
    subgraph Launcher ["AetherLauncher v1.3.1 (Compose Desktop / Kotlin)"]
        UI["Minimalist Liquid Glass Material 3 UI"]
        RADAR["Process Radar (HotSpot Attach + ProcessHandle)"]
        IM["InstanceManager (Prism / Freesm / Modrinth)"]
        UPDATER["UpdateManager (GitHub Releases OTA)"]
    end

    subgraph TargetJVM ["Minecraft 1.21.11 Fabric JVM"]
        ATTACH["HotSpot Attach Listener"]
        LOADER["AetherAgentLoader (Isolated URLClassLoader)"]
        AGENT["AetherAgentMain (Per-Class Retransform)"]
        TRANSFORMER["AetherClassTransformer (Selective Method ASM)"]

        subgraph Knot ["KnotClassLoader (Fabric + Mods)"]
            MINECRAFT["Minecraft 1.21.11 (22 Hooked Classes)"]
            BRIDGE["AetherBridge (Bootstrap ClassLoader)"]
            CLIENT["AetherClient Core (77 Modules / 23 HUDs)"]
            NVG["NanoVG + Dual Kawase Blur + McTextureBridge"]
            GUARD["GlStateGuard (Blaze3D Isolation)"]
        end
    end

    UI --> RADAR
    RADAR -->|Dynamic Attach| ATTACH
    ATTACH --> LOADER
    IM -->|instance.cfg -javaagent| LOADER
    LOADER --> AGENT
    AGENT --> TRANSFORMER
    TRANSFORMER -->|Mixin-Safe Hooks| MINECRAFT
    MINECRAFT <--> BRIDGE
    BRIDGE <--> CLIENT
    CLIENT --> GUARD
    GUARD --> NVG
```

---

## 🎮 Configuration & Controls

- **`Right Shift`**: Open / Close the ClickGUI & HUD Editor.
- **`Middle Click` (СКМ)**: Quick-toggle player as Friend.
- **In-Game Chat Commands**:
  - `.help` — Show all available client commands.
  - `.toggle <module>` — Toggle any module from chat.
  - `.bind <module> <key>` — Bind or clear a module hotkey.
  - `.config <save|load|list|delete> [name]` — Manage configuration profiles.
  - `.wp <add|remove|list> ...` — Manage 3D waypoints.
  - `.friend <add|remove|list> [username]` — Manage friends whitelist.
- **Config Storage**:
  - Linux: `~/.local/share/AetherClient/configs/`
  - Windows: `%APPDATA%\AetherClient\configs\`

---

## ⚖️ License & Disclaimer

AetherClient is distributed under the **GNU General Public License v3.0**. See [`LICENSE`](LICENSE) for details.

*Disclaimer: AetherClient is an educational modding project exploring JVM bytecode instrumentation, OpenGL/NanoVG rendering, and cross-platform Compose Desktop engineering. Use responsibly on servers where client modifications are permitted.*
