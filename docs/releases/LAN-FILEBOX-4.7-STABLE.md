# LAN FileBox 4.7 — First Stable Release

**Status:** Stable  
**Version name:** 4.7  
**Version code:** 11  
**Release date:** 2026-12-27  
**Package:** `com.aistudio.lanfilebox.k7m4xp`  
**Minimum Android:** 7.0 (API 24)  
**Target Android:** API 36  
**Native ABI:** `arm64-v8a` (WhatsApp engine runtime)

## Release and build

- **Build workflow:** [Successful signed release build](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/52124611180)
- **Artifact:** `lan-filebox-release-apk-wa-1.1.0`
- **Artifact size:** 62,899,825 bytes (about 62.9 MB)
- **Source commit:** `62a146b242a39447a248e98dde851417e1ab8a14`
- **Signing:** Permanent release keystore. CI completed APK signature verification successfully.
- **Artifact archive SHA-256:** `9ca9f6a04e18c6ba15d70263624a102bd8f21852abfa8a51b180ece1cc0060bd`
  - This checksum identifies the GitHub Actions artifact ZIP, not the extracted APK file.

## Stable verification

The user confirmed that this version installed, runs correctly, and successfully accepts subsequent app updates. This confirms the permanent signing-key continuity for the tested installation path.

## Capabilities

1. **LAN file server:** Browse phone files from a browser on the same network; upload, download, preview, and stream supported files.
2. **File management:** Recursive file search, image/video/audio gallery filters, and storage operations.
3. **Access control and sharing:** PIN-protected access, authenticated sessions, and share links with expiry and usage limits.
4. **Music player:** Local music playback, queue management, and sleep timer.
5. **WhatsApp engine:** Install and manage the local WhatsApp runtime, start/stop/restart, health checks, repair, and runtime update checks. Requires an ARM64 device.
6. **Server hub and device integrations:** Browser-based host controls and supported device integrations.
7. **Trusted Wi-Fi automation:** Configure server start/stop behaviour around trusted Wi-Fi networks.
8. **Chess:** Built-in chess functionality.

## Installation

1. Open the [successful GitHub Actions build](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/52124611180).
2. Download `lan-filebox-release-apk-wa-1.1.0` from the Artifacts section.
3. Extract the ZIP and install `app-release.apk`.

## Update compatibility

All future release APKs must be signed using the same permanent release keystore. Do not replace or regenerate that key. Increase `versionName` by 0.1 and `versionCode` by 1 for each future app build.

## Known limitation

The APK is currently distributed as a GitHub Actions artifact rather than a permanent GitHub Release asset. The artifact archive checksum is recorded above; an extracted-APK SHA-256 has not yet been recorded.
