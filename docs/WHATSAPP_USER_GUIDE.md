# WhatsApp Engine — User Installation Guide

LAN FileBox lets you install, start, stop, repair, and update the local WhatsApp engine directly from inside the app (no Termux, Node.js install, npm, or external server required).

## Requirements
- An **`arm64-v8a`** Android phone or tablet (Android 7.0+ / API 24+; see note below for Android 10+)
- Internet connection during initial setup
- Enough free internal storage for the runtime package (~3x archive size + 32 MB buffer)

## First-Time Setup
1. Open **LAN FileBox** and tap the **WhatsApp** tab (or open **WhatsApp** from the Web UI).
2. You will see **WHATSAPP ENGINE NOT INSTALLED** along with your device architecture and free storage.
3. Tap **INSTALL & START**.
4. Watch live setup progress across all 4 stages:
   - **Runtime package** (downloads the verified package from GitHub Releases)
   - **Toolkit dependencies** (downloads production `wa-toolkit` packages)
   - **Native bridge** (validates SHA-256 checksums and extracts safely to private storage)
   - **Final verification** (runs integrity checks and starts the local loopback server)
5. You can tap **Cancel Setup** at any time—partial temporary files are cleaned up automatically.

## Starting, Stopping & Managing the Engine
Once setup completes, the button switches to **START WHATSAPP ENGINE**. When running, you can view:
- **RUNNING** status badge
- **Node.js** and **Toolkit** versions
- **Local API Health** (`127.0.0.1:38411`)
- **Connected WhatsApp number**, **Connection state**, and **Engine uptime**

Available controls:
- **STOP ENGINE** / **RESTART ENGINE**
- **HEALTH** (checks runtime files and live localhost `/health`)
- **REPAIR** (re-verifies and fixes missing/corrupt files **without** deleting your WhatsApp login, chats, or media)
- **CHECK FOR UPDATES** (checks GitHub Releases for a newer runtime version)

## Updating the Runtime
When a newer version is available, an **UPDATE AVAILABLE** banner shows your current and new versions:
- Tap **UPDATE NOW** to download and verify the update in a staging folder before switching safely (your WhatsApp login, chats, and media stay untouched).
- Tap **LATER** to dismiss the reminder and continue using your current version.

## Important Security & Compatibility Notes
- **Privacy:** All WhatsApp files live inside app-private storage (`files/whatsapp/`), excluded from Android Auto Backup and completely hidden from LAN FileBox's shared file browser.
- **LAN PIN Lock:** Always enable **PIN Lock** in LAN FileBox Settings before opening the full-screen W-MD WhatsApp Web UI from another device on Wi-Fi.
- **Android 10+ Note:** Android 10 and newer restrict executing downloaded `.so` binaries from writable app data folders. If you see a W^X notice after downloading, install the runtime-enabled APK release from GitHub Releases so Android maps `libnode.so` safely as read-only code.
