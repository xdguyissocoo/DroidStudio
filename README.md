[![Build APK](https://github.com/xdguyissocoo/DroidStudio/actions/workflows/build.yml/badge.svg)](https://github.com/xdguyissocoo/DroidStudio/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/xdguyissocoo/DroidStudio)](https://github.com/xdguyissocoo/DroidStudio/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android-3DDC84.svg)](https://www.android.com)

![DroidStudio banner](docs/banner.png)

**DroidStudio** is a VS Code–inspired Android IDE that runs entirely on your phone. It bundles an embedded Linux-style build environment, so you can write, preview, compile, sign, and install a real Android APK **without a PC, Termux, or root**.

## Features

- **VS Code–style dark UI** — title/status bar, tabbed **Code / Preview / Terminal**, collapsible file explorer, gutter line numbers, and a monospace output panel.
- **Syntax highlighting** — VS Code Dark+ colors for Java, XML/HTML, Dart, and Kotlin.
- **Live Preview** — instant WebView rendering for HTML/JS, and formatted source preview for other files.
- **Embedded Linux build environment** — ships inside the APK:
  - `aapt2` native binary + 53 shared libraries
  - `busybox` static shell (`sh`, `ls`, `cat`, `mkdir`, `cp`, `rm`, `grep`, `find`, `tar`, `unzip`, `wget`, `sed`, `awk`, …)
  - Eclipse Java Compiler (`ecj`), Android D8 DEX compiler, `apksigner` (all dexed for Android ART)
  - `android.jar` (API 33 stubs) and a debug signing keystore
- **One-tap Build APK** — `aapt2 compile` → `aapt2 link` → `ecj` → `d8` → `zip` → `apksigner`, with live logs in a background `:tools` process.
- **Install button** — opens the freshly built APK in the Android installer; the signed APK is also saved to `Downloads/DroidStudio/`.
- **Built-in Linux Terminal** — run `help`, `build`, `aapt2 ...`, `ecj ...`, `d8 ...`, `apksigner ...`, or any busybox command in your project directory.
- **Project templates** — **Android App (Java)**, **Flutter App (Dart)**, and **HTML / Web Page**, plus a ready-to-build `HelloDroid` sample opened on first launch.
- **Flutter support** — create and edit Flutter projects with Dart syntax highlighting and live preview; when the Flutter SDK is installed on the device, **Build APK** runs `flutter build apk --debug`.

## Quick start

1. Download `DroidStudio.apk` from the [latest release](https://github.com/xdguyissocoo/DroidStudio/releases/latest) and install it on Android 7.0+ (arm64, API 24+).
2. First launch extracts the ~39 MB embedded toolchain into the app's private `files/toolchain` directory (one time only).
3. The `HelloDroid` sample project opens automatically. Tap **Build APK** → wait ~10–30 s → tap **Install**.
4. Tap **Projects** to create a new Android, Flutter, or Web project.
5. Open the **Terminal** tab and type `help` to explore the embedded Linux environment.

## Build DroidStudio from source

No Gradle is required. On Linux with Android build tools (`aapt2`, `d8`, `apksigner`, JDK 8+, `zip`, `keytool`):

```sh
# Copy an Android API 33 android.jar into libs/ (used to compile DroidStudio itself)
mkdir -p libs && cp /path/to/android.jar libs/android.jar
./build.sh
```

The toolchain assets in `assets/toolchain/` and native libraries in `lib/arm64-v8a/` are committed to the repo, so `./build.sh` immediately produces a complete offline-capable `DroidStudio.apk`. `prepare_native.sh` regenerates the native libraries from a Termux-like environment (requires `patchelf`).

## Architecture

```
DroidStudio/
├── AndroidManifest.xml           # activity, :tools service, ApkProvider
├── build.sh                      # manual aapt2 → javac → d8 → zip → apksigner build
├── prepare_native.sh             # regenerates bundled aapt2/busybox + shared libs
├── src/com/droidstudio/
│   ├── MainActivity.java         # VS Code-style IDE UI, templates, explorer, preview
│   ├── ToolService.java          # isolated :tools process: builds & shell commands
│   ├── LinuxEnv.java             # toolchain extraction & Java/native tool runners
│   ├── SyntaxHighlighter.java    # VS Code Dark+ regex highlighter
│   └── ApkProvider.java          # serves last built APK to the installer
├── assets/toolchain/             # ecj, d8, signer (dexed), android.jar, debug.jks, 53 libs
├── lib/arm64-v8a/                # libaapt2.so, libbusybox.so
├── res/                          # layouts, colors, mipmap launcher icons
└── docs/banner.png
```

## Known limitations

- **arm64 Android only** — the bundled `aapt2` and `busybox` binaries are `arm64-v8a`.
- **Flutter builds** require the Flutter SDK to be installed on the device (not bundled; ~1 GB+); DroidStudio detects `pubspec.yaml` and invokes `flutter build apk --debug` automatically when available. Java Android projects build 100% offline.
- **Kotlin source compilation** is not bundled; Kotlin files can be edited with highlighting, but compiling them needs the Kotlin compiler on-device.

## Permissions

- `REQUEST_INSTALL_PACKAGES` — install APKs built by DroidStudio
- Storage read/write — project files and APK export (MediaStore on Android 10+)
- Internet — optional (for Flutter/wget tooling)

## License

MIT — see [LICENSE](LICENSE).
