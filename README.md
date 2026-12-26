# Diansybextech App Releases

Public release and download hub for Android apps published by **Dian Sybex Tech**.

This repository currently distributes **LAN FileBox**. Application source code and build workflows remain in this repository; downloadable APKs are published as assets attached to GitHub Releases.

## Apps

- [LAN FileBox](releases/lan-filebox/update.json) — Android file server, browser-based file access and remote host tools.

## Downloading

1. Open [Releases](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases).
2. Choose a release explicitly marked **Stable** in the app's update manifest.
3. Download the APK asset attached to that release.
4. Verify its SHA-256 checksum against the value recorded in the release notes and manifest.
5. Install the APK on a compatible Android device. Android may ask you to allow installation from the app or browser used to open the APK.

A GitHub release being the newest release does **not** automatically make it stable. Runtime component releases (for example, WhatsApp engine runtime archives) are not LAN FileBox app releases.

## Release channels

| Channel | Meaning |
|---|---|
| Draft | Internal preparation; not a public recommendation |
| Testing | Public or invited testing; may contain defects |
| Pre-release | Candidate build awaiting final verification |
| Stable | Verified app release recommended for general use |
| Deprecated | Previously published release that should no longer be installed |

The selected release for each channel is stored independently in that app's manifest under `releases/`.

## Publishing a stable LAN FileBox release

1. Build the APK using the existing Android workflow. Do not change the app's build workflow just to update release metadata.
2. Install and test the exact APK intended for publication.
3. Confirm its version name, version code, Android compatibility and signing/update compatibility.
4. Calculate the APK's SHA-256 checksum and exact file size.
5. Create a GitHub Release with a unique app-specific tag, for example `lan-filebox-v4.6.0`, and attach the verified APK.
6. Update [the LAN FileBox manifest](releases/lan-filebox/update.json) with the release tag, asset URL, checksum, size, publication date, changelog and compatibility.
7. Set `channels.stable` to that exact release record only after verification. Keep testing and pre-release selections separate.
8. Preserve previous release records. Never promote a build automatically just because it is newer.

## Release metadata

- [App catalog](releases/apps.json)
- [LAN FileBox update manifest](releases/lan-filebox/update.json)
- [LAN FileBox release record template](releases/lan-filebox/release-template.json)

The stable channel is intentionally empty until a complete APK release has been tested and its binary, checksum and metadata have been verified. Existing WhatsApp runtime archives are separate dependencies, not app installers.
