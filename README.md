<div align="center">

<img src="docs/icon.png" width="128" alt="Apk Repacker Revived icon">

# Apk Repacker Revived

**Decompile, patch, rebuild and sign Android apps. Entirely on your phone.**

[![Build and release](https://github.com/riyadmondol2006/ApkRepacker-Revived/actions/workflows/release.yml/badge.svg)](https://github.com/riyadmondol2006/ApkRepacker-Revived/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/riyadmondol2006/ApkRepacker-Revived?include_prereleases&label=download)](https://github.com/riyadmondol2006/ApkRepacker-Revived/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE.md)
![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3DDC84?logo=android&logoColor=white)

</div>

Apk Repacker Revived is an APK editor that runs on the device itself. Pick an installed app or an
APK file, decompile it with **apktool 3**, change its code or resources, rebuild it with a bundled
`aapt2`, sign it and install it. Apps that come as split APKs can be merged into one ordinary APK
first (**AntiSplit**). No computer needed.

It is a modernised continuation of [ApkRepacker](https://github.com/MrIkso/ApkRepacker) by MrIkso:
a new engine, a new toolchain, a reworked patcher and a full Material 3 Expressive interface.

<p align="center">
  <img src="docs/screenshots/projects-export.png" width="23%" alt="Projects">
  <img src="docs/screenshots/apps-split.png" width="23%" alt="Installed apps with Split badges">
  <img src="docs/screenshots/patcher.png" width="23%" alt="Patcher">
  <img src="docs/screenshots/code-editor.png" width="23%" alt="Code editor">
</p>

## Download

Grab the latest signed APK from the **[Releases page](https://github.com/riyadmondol2006/ApkRepacker-Revived/releases/latest)**.
Every push to `main` is built and published there automatically (see [Releases](#releases)).

On first start the app asks for **All files access** so it can read and write folders directly. It
works without it, only slower for folder export and import (see [Permissions](#permissions)).

## What it does

### Decompile and rebuild
- Decompile installed apps or APK files: resources only, code (smali) only, everything, or just unpack.
- All the usual apktool flags: only main classes, no debug info, keep broken resources, skip assets,
  force the manifest, and more. Save your choices as the default.
- Rebuild with the bundled 16 KB-aligned `aapt2`: debuggable, user-CA network security config, copy
  the original manifest and `META-INF`, no PNG crunch, force.
- Sign with v1, v2, v3 and v4 signatures, using the built-in key or your own keystore.
- **Create a signing key** on the phone (Settings > Create a key file): a JKS, PKCS12 or BKS
  keystore, or a pk8 key with its `x509.pem` certificate, and use it right away.
- **Signature info** for any APK or installed app: which schemes verify, the signer certificate with
  its SHA-256 and SHA-1 fingerprints, and whether the APK installs as an update over the app on the
  device or needs it uninstalled first.

### Split APK apps and AntiSplit
- Apps installed as split APKs (a base APK plus configuration splits) are marked **Split** in the
  Installed Apps list.
- Apps installed as one APK get **Save APK**, which copies the APK wherever you choose.
- **AntiSplit & save APK** merges the base and every split into one ordinary APK and saves it
  wherever you choose: **signed** (ready to install, with your signing key from Settings) or
  **unsigned** (to sign later with your own key).
- Split-APK archives (`.apks`, `.xapk`, `.apkm`, or a `.zip` of APKs) opened in **My Files** get the
  same actions: convert & save, convert then decompile or simple edit, or use just the base APK.
- **Decompile** and **Simple edit** on a split app ask first: *AntiSplit* (merge everything, then
  use the merged APK) or *Base APK only*.
- The merge is binary, done with [ARSCLib](https://github.com/REAndroid/ARSCLib): nothing is
  decompiled, so it is fast and lossless (a 300 MB app merges in about 10 s). The app then:
  - finds the base APK itself, so service-only apps without a launcher work too;
  - refuses mismatched files, such as splits of another app or version;
  - removes every split requirement from the manifest;
  - keeps native libraries uncompressed and 16 KB page-aligned when the app needs that.
- Merges run in the background with notifications, and are cached per app version, so decompiling
  the same app again is instant.
- Apps protected by Google Play's anti-tamper check (PairIP) get a warning: a re-signed copy usually
  refuses to run. Encrypted `.apkm` files can't be opened by any tool.

### Patcher
- Apply one or more `.zip` patches to the open project. Each patch is a small script
  (`patch.txt`) of rules: replace text or smali with regular expressions, add or remove files, merge
  resources and more. **[How to make patches](docs/PATCH_FORMAT.md)**.
- The patch list shows the author, the number of rules and an **Edits code** tag for each patch.
- If a patch edits smali but the project was decompiled without it, you are asked whether to
  decompile the code now, continue anyway, or cancel. Only the code is decompiled; your decoded
  resources are left alone.
- **Fast**: consecutive rules that target the same files run in a single pass, with several files
  handled at once. The result is identical to running the rules one by one (checked byte for byte
  over thousands of files). On a Pixel 8 a five-rule patch over about 5,600 smali files went from
  20 s to 2 s, and the 19-rule demo patch takes about 2 s.
- **Native scanner**: rules that search many files first ask a small Rust library
  (`native/patchscan`) which files can match at all, reading them in parallel. The Java rule then
  runs only on those files, so the result and the log are exactly the same as without it (checked
  byte for byte, plus 115,000 fuzzed regexes against Android's own regex engine). On a Pixel 8 that
  makes patching 3-5x faster on big apps: a 19-rule patch over 59,000 smali files dropped from 29 s
  to 10 s.
- **Works with APK Editor patches**: Windows line endings, a BOM, a patch zipped inside a folder,
  `" />"` in a MATCH (apktool writes `"/>"`), `[MERGE]` resource bundles, and activities added
  without `android:exported` (required on Android 12+) are all handled. `[SIGNATURE_REVISE]` finds
  the original certificate in v1, v2 or v3 signatures, or in the installed app.

### Projects: save and load
- **Export** any project as a **ZIP** (a few seconds for a 7,000-file project) or into a **folder**.
- **Import** a project from a ZIP or a folder. A folder of several projects imports them all, and
  projects made with desktop apktool load too.
- Name clashes are handled for you (`Name (2)`), and the ZIP import refuses entries that try to
  escape the project folder.

### Edit in the app
- A code editor with syntax highlighting, tabs, find and replace (regex), go to line and a symbol bar.
- File manager with image viewer, copy, move, rename and a project tree. **Batch rename** several
  items at once with a pattern (`#` numbering, `%n` name, `%E` extension, size, date, time), find &
  replace (plain or regex) and a live preview; names can even be swapped between files.
- Editors for strings, colours and dimens, and project-wide search.

### Works in the background
Decompiling, building, patching and exporting or importing all run as **foreground services**:

- Leave the app, lock the phone or switch apps. The work keeps going and is not killed.
- A progress notification while it runs and a **finished** notification when it ends.
- A wake lock keeps the CPU awake for the length of a job (with a time limit), and the app can ask to
  be excluded from battery optimisation so long jobs are not paused.
- Come back at any time. The screen re-attaches to the running job and its log, instead of starting
  over.

### Interface
Material 3 Expressive: spring motion, adaptive layouts (bottom bar on phones, navigation rail on wide
screens), predictive back, light and dark themes, an alternative Rena colour scheme and Material You
dynamic colour.

## Quick start

1. **Decompile**: *Installed Apps* → pick an app → *Decompile*.
2. **Edit**: open the project from *Home*; change files in the editor, or tap the patch icon to apply
   patches.
3. **Build**: tap the wrench. The signed APK is written to the output folder and offered for install.

## Permissions

| Permission | Why |
|---|---|
| All files access | Read and write folders you choose directly (fast folder export/import, file manager). Optional. |
| Notifications | Progress and finished notifications for background jobs. |
| Foreground service (data sync) | Keeps long jobs alive when the app is in the background. |
| Ignore battery optimisation | Asked once, so very long jobs are not throttled. Optional. |
| Wake lock | Keeps the CPU running during a job. Released when it ends. |
| Install / uninstall packages | Install the rebuilt app and remove the original. |
| Query all packages | List the apps you can decompile. |

## Works on every device

- **Low-RAM friendly**: bulk jobs use as many worker threads as the device's cores *and* memory
  allow (up to 8 on a flagship, 2 on a small phone), and stream data instead of loading whole
  projects into memory.
- **Built for Android 6.0 to 16** (API 23 to 36): notification permission, foreground-service types,
  scoped storage and the 6-hour data-sync limit are handled, with fallbacks for older versions.
  Developed and tested on a Pixel 8.
- Tablets and wide screens get a navigation rail and multi-column lists.

## Build from source

You need **JDK 17 or newer**, the Android SDK with an NDK, and Rust ([rustup](https://rustup.rs))
for the native patch scanner. `native/patchscan/rust-toolchain.toml` pins the Rust release and its
Android targets, so rustup installs them on the first build.

```bash
./gradlew :app:assembleDebug      # debug APK
./gradlew :app:assembleRelease    # R8-minified release APK (unsigned unless signing env vars are set)
```

APKs are written to `app/build/outputs/apk/`. A build you make is signed with your own key, so
uninstall the release version first (or change `applicationId` in `app/build.gradle` to keep both).

Every third-party component needs an entry in [`third_party/`](third_party/README.md): the build
stops with a list of anything that has none, such as a newly added dependency.

| Tool | Version |
|---|---|
| Gradle | 9.8.1 |
| Android Gradle Plugin | 9.4.1 |
| Kotlin | 2.4.20 |
| Material Components | 1.14.0 |
| apktool | 3.0.3 |
| Rust (native patch scanner) | 1.99.1 (pinned), `regex` + `rayon` |

The `app` module is Kotlin only. The other modules are `codeeditor`, `colorpicker`, `common`,
`expandablerecyclerview`, `photoview` and `vectormaster`.

Projects are stored in `Android/data/com.riyadm.apkrepacker/files/projects`.

## Releases

Every push to `main` builds a **signed release APK** with GitHub Actions and publishes it as a
GitHub Release, with notes listing the new commits. The version goes up by itself: each push
publishes the next patch version (`v1.0.6`, `v1.0.7`, ...) with a matching `versionCode`, and a
new major or minor version starts when you raise `versionName` in `app/build.gradle`. To set it up for your
own fork you only add your signing key as repository secrets: **[docs/RELEASING.md](docs/RELEASING.md)**
walks through it step by step.

## About the developer

**Riyad M.** is a mobile application security consultant, security researcher and reverse engineer
based in Bangladesh, working with teams worldwide. Android security analysis, Frida scripting, SSL
pinning and integrity check bypass, and mobile forensics are the main areas of work.

| | |
|---|---|
| Website | [riyadm.com](https://riyadm.com) |
| Telegram | [@riyadmondol2006](https://t.me/riyadmondol2006) (preferred) |
| WhatsApp | [wa.me/8801711798409](https://wa.me/8801711798409) |
| Email | [riyadmondol2006@gmail.com](mailto:riyadmondol2006@gmail.com) |
| This project | [riyadmondol2006/ApkRepacker-Revived](https://github.com/riyadmondol2006/ApkRepacker-Revived) |
| Telegram channel | [@ApkRepacker](https://t.me/ApkRepacker) (updates and releases) |
| GitHub | [riyadmondol2006](https://github.com/riyadmondol2006) |
| LinkedIn | [riyadmondol2006](https://www.linkedin.com/in/riyadmondol2006) |
| YouTube | [@reversesio](https://www.youtube.com/@reversesio) |
| X / Twitter | [@riyadmondol2006](https://x.com/riyadmondol2006) |
| Reversesio | [reversesio.com](https://reversesio.com) |

### Other projects

- [Android Signature & Integrity Check Bypass](https://github.com/riyadmondol2006/Android-Signature-And-Integrity-Check-Bypass)
- [Frida Sign Hook Generator](https://github.com/riyadmondol2006/Frida-Sign-Hook-Generator)
- [Android Root Detection Bypass (Frida)](https://github.com/riyadmondol2006/Android-Root-Detection-Bypass---Frida-Script)
- [SSL Root Frida Bypass](https://github.com/riyadmondol2006/SSL-Root-Frida-bypass)
- [Frida DEX Dump](https://github.com/riyadmondol2006/Frida-Dex-Dump)
- [iOS SSL Bypass & Traffic Monitor](https://github.com/riyadmondol2006/ios-ssl-bypass-and-traffic-monitor)

## Credits

Based on the original [ApkRepacker](https://github.com/MrIkso/ApkRepacker) by MrIkso. Split APKs
are merged with [ARSCLib](https://github.com/REAndroid/ARSCLib) by REAndroid; the idea of an on-device
merger comes from [AntiSplit-M](https://github.com/AbdurazaaqMohammed/AntiSplit-M). APKs are decoded
and built with [Apktool](https://github.com/iBotPeaches/Apktool), resources are compiled with
[ReVanced's aapt2 build](https://github.com/ReVanced/aapt2), and Java is decompiled with
[jadx](https://github.com/skylot/jadx).

Every third-party library, code file, binary, icon and data file is listed, with its copyright
notices and the complete license text, under **About → Licenses & legal notices** in the app and in
[`third_party/`](third_party/README.md).

## Responsible use

Use this tool only on apps you own or have permission to modify. You are responsible for following
the law and the terms of any app you change.

## License

Apk Repacker Revived is free software under the [GNU General Public License v3.0](LICENSE.md) and
comes with ABSOLUTELY NO WARRANTY. It is a modified version of ApkRepacker by MrIkso; see
[NOTICE.md](NOTICE.md) for the copyright and modification notices, and [`third_party/`](third_party/README.md)
for the licenses of the components it contains. Each GitHub release carries the source code of that
version and of its third-party components.
