<div align="center">
    <p><b>Due to the complexity of the project and lack of any revenue, the project has been discontinued.</b></p>
</div>

<div align="center">
    <p>
    <h3>
      <b>
        Twoyi Platform
      </b>
    </h3>
  </p>
  <p>
    <b>
      A lightweight Android container
    </b>
    <br/>
  </p>
  <p>

[![contributions welcome](https://img.shields.io/badge/Contributions-welcome-brightgreen?logo=github)](CODE_OF_CONDUCT.md) [![Website](https://img.shields.io/badge/Website-available-brightgreen?logo=e)](https://twoyi.io)
  </p>
  <p>
    <sub>
      Made with ❤︎ by
      <a href="https://github.com/tiann">
        weishu
      </a>
    </sub>
  </p>
  <br />
  <p>
    <a href="https://twoyi.io">
      <img
        src="https://github.com/twoyi/twoyi/blob/main/assets/twoyi_screen.jpg?raw=true"
        alt="Screenshot"
        width="25%"
      />
    </a>
  </p>
</div>

[README 中文版](README_CN.md)

## Introduction

Twoyi is a lightweight Android container. It runs a nearly complete Android system as a normal app (no root required) on Android. Additionally, it supports Android 8.1 ~ 12.

## Capability

1. Use Taichi·Yang without unlocking the bootloader. Xposed, EdXposed and LSPosed will be supported.
2. Use root on non-rooted devices.
3. Use a few Magisk modules.
4. Implement additional system components such as virtual camera by virtualizing the HAL layer.
5. Do security research such as shelling.

## Features

1. Twoyi is a rootless Android system-level container, which runs a nearly complete Android system as a normal app and is mostly isolated from the main system.
2. The internal Android version is Android 8.1 and Android 10 will be supported.
3. Booting up twoyi is very fast (within three seconds) except for the initialization process.
4. Twoyi is an open source project.
5. The internal system of twoyi will be fully customizable. Because its system is open source, you can fork the project to compile your own system. You can also customize the system components, such as the HAL layer to implement virtual cameras, virtual sensors and other special features.

## Building

Twoyi contains two parts:

1. The twoyi app, which is actually a UI rendering engine.
2. The internal ROM of twoyi.

This repository contains the twoyi app, and the twoyi ROM is currently being turned into open-source.  Therefore, at this moment, the ROM cannot be compiled from source yet.

### Build the App manually

#### Install Rust

Twoyi is partially written in Rust, so it's nessesary to [install Rust and Cargo](https://www.rust-lang.org/tools/install) first.

#### Install cargo-xdk

Please refer to [cargo-xdk](https://github.com/tiann/cargo-xdk).

You can check if it is installed by running `./gradlew cargoBuild`. If it succeeded, you will see libtwoyi.so in `app/src/main/jniLibs/arm64-v8a`.

The upstream build historically used NDK 22. This fork uses NDK r28c with Rust 1.85.1 to resolve the missing libunwind linker dependency.

#### Integrating rootfs

Currently you cannot build the ROM yourself, instead you can use the prebuilt ROM.
To do that, extract rootfs.7z from the official release apk and copy it to `app/src/main/assets`.

### Build the app with Android Studio

Build it with Android Studio normally.

### Build the ROM

WIP

## Discussion

[Telegram Group](https://t.me/twoyi)

## Contact Me

twsxtd@gmail.com

## Android 16 host preview (0.6.0)

Compile API 36; retain legacy target 27 for executable rootfs and NDK r28c for the newly compiled Rust library. The launcher selects Android 8.1–16 profiles. CI restores only the official 8.1 ROM; later versions require trusted, separately ported Twoyi ARM64 rootfs archives and are unverified. Standard AOSP images are incompatible. FPS is requested rather than measured; the host EGL test is not guest GPU validation. The original loader and renderer remain prebuilt, so Android 16 runtime and 16 KB page support are not guaranteed. Stop the guest before switching profiles. No device test has been completed.

## 0.6.1 lightweight installation

The APK no longer embeds the approximately 200 MiB ROM. The launcher downloads the original official release and extracts its rootfs, verifies it against the SHA-256 embedded during CI, and stores the archive locally. The smaller APK is checked for ZIP integrity, signature, manifest and native payload before release. This addresses distribution failures, but device installation and guest boot still require testing.

## 0.6.3 direct ROM downloads

The launcher now downloads actual .7z rootfs files without opening a browser or downloading another APK. The unmodified original Android 8.1 ROM is extracted in CI from the upstream 0.5.4 APK and published separately under the fixed ROM release tag. The app verifies the embedded SHA-256. Other guest versions require a trusted direct HTTPS .7z link and a published SHA-256, or a local compatible archive. No official ready-to-boot ROM links were verified for these versions; the original legacy engine may not support them. The Android version is checked on extraction before switching profiles. APKs, HTML pages and stock Android images are not accepted as ROM downloads.

## 0.7.0 experimental second engine: Android 13

Android 8.1 continues to use the original Twoyi engine. Android 13 uses the rootless Wayondroid engine (tawcroot, binderd, gfxstream) in the same APK, with a preconfigured, SHA-256-pinned 1,157,079,790-byte LineageOS 20 GAPPS `.vrom` from the official Wayondroid GitHub release. The app downloads and unpacks it locally without opening another app. GPU is off by default for untested Xclipse devices; optional gfxstream is experimental. See `third_party/wayondroid/NOTICE.md` for exact engine source and GPL license. Android 10/12 still have no verified compatible runtime/ROM. No physical-device test of this integration has been performed.

## 0.7.1 — parallel ROM downloads

All built-in and custom ROM downloads use a shared downloader with up to 28 concurrent HTTP byte ranges. Completed segment bytes survive transient network failures and are reused on retry; each segment gets five attempts. A server that does not honor ranges falls back to one stream. Full SHA-256 is checked before a ROM is accepted. Parallel assembly temporarily needs approximately twice the compressed ROM size in free space; actual throughput depends on the network and server.

## 0.7.2 — emulator dashboard and boot console

A dark native dashboard replaces the debug-style launcher. Android 13 has an overlay with elapsed time, live native log tails, actual display-frame detection before hiding the boot screen, immersive guest view with navigation and menu, plus a diagnostic export. This does not establish that the guest boots on every device. GPU remains opt-in.

## Permanent APK signing

For CI, configure repository Settings > Secrets and variables > Actions with `KEYSTORE_BASE64` (Base64 PKCS12 private keystore) and `KEYSTORE_PASSWORD` (its password). The fixed key alias is `twoyi`; the key and store passwords are identical. CI uses the permanent key even for the debug APK and checks its certificate fingerprint before publication. Keep the key and password outside Git and back them up securely. The workflow fails before APK publication if secrets are absent or the signer does not match the pinned certificate. Previously published APKs signed with other debug certificates may require a one-time uninstall, which deletes app-private ROMs and data; back up first. Future updates signed with the same permanent key and non-decreasing version code can install in place, subject to normal Android installation checks.
