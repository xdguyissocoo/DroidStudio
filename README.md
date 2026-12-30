[![Build APK](https://github.com/xdguyissocoo/DroidStudio/actions/workflows/build.yml/badge.svg)](https://github.com/xdguyissocoo/DroidStudio/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/xdguyissocoo/DroidStudio)](https://github.com/xdguyissocoo/DroidStudio/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android-3DDC84.svg)](https://www.android.com)

![DroidStudio banner](docs/banner.png)

A lightweight, VS Code–inspired Android IDE that runs on mobile. DroidStudio lets you browse project files, edit code with a dark theme and line numbers, preview web/markup files live, and build a signed APK on-device with a single tap.

## Features

- **VS Code–style dark UI** — familiar dark editor, sidebar file explorer, tabbed Code/Preview view, and output panel.
- **Code editor** — monospace editor with line numbers and quick file switching.
- **Live Preview** — instantly preview HTML/JS/Dart/XML content in the built-in WebView tab.
- **Quick Build (APK)** — one-tap **Build APK** button runs the on-device build pipeline (`aapt2` → `javac` → `d8` → `apksigner`) and produces a signed `app-debug.apk`.
- **Project management** — create/open projects stored in the app's workspace; auto-generates a runnable `build.sh` for Android projects.
- **Flutter/Dart friendly** — detects `.dart` files, provides syntax-aware editing and preview placeholder; ready for Flutter project scaffolding (runs `flutter` if installed on device).
- **On-device & portable** — no Gradle required for the core build flow; works with the Termux/Android toolchain.

## How it works

1. Open DroidStudio and tap **Open Project** (or create a new one).
2. Pick a file from the sidebar to edit.
3. Switch to **Preview** for live HTML/JS rendering.
4. Tap **Build APK** to compile and sign your Android project. The APK is saved in the project folder and copied to `/sdcard/Download/` when available.

## Build (from source)

This repo uses a simple shell build script (no Gradle). Requirements: `aapt2`, `javac` (JDK 8+), `d8`, `apksigner`, `zip`, `keytool`.

```sh
./build.sh
```

The signed APK is written to `DroidStudio.apk`.

## Project structure

```
DroidStudio/
├── AndroidManifest.xml
├── build.sh
├── src/com/droidstudio/      # Java sources
├── res/                      # Layouts, values, mipmap icons
├── libs/                     # android.jar (build-time)
└── keystore/                 # debug signing key (generated)
```

## Permissions

- Storage (read/write) — open/save projects and export APKs
- Internet — optional (for future integrations)

## Notes

- Full on-device APK building requires the Android build toolchain (`aapt2`, `javac`, `d8`, `apksigner`) to be installed on the device (e.g. via Termux). If the toolchain is missing, DroidStudio still works as an editor/previewer and exports projects.
- Flutter APK builds require a Flutter/Dart SDK installed on the device.

## License

MIT
