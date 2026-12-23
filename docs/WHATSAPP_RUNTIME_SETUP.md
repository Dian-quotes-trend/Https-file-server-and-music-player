# WhatsApp Engine Runtime Setup & Release Process (`wa-toolkit`)

LAN FileBox includes a **self-installing WhatsApp Engine Manager** (`WhatsAppEngineManager.kt`) that manages the embedded Node.js 20+ runtime and unmodified **`wa-toolkit`** (`@whiskeysockets/baileys@7.0.0-rc14`, `pino`, `qrcode-terminal`) directly inside Android private storage.

For end-user setup instructions, see [`WHATSAPP_USER_GUIDE.md`](WHATSAPP_USER_GUIDE.md).

## Verified Baseline Results (From `wa-toolkit.zip`)
- `npm run check`: **PASS**
- `node test/run.test.js` (against `fake-baileys.js`): **55/55 PASS** (NOT live WhatsApp servers)
- `npm install --omit=dev --omit=optional` (skips `sharp`): **27 MB**, 80 packages, **0 native `.node`/`.so` addons**
- `import('@whiskeysockets/baileys')` on Node 22: **PASS** (`whatsapp-rust-bridge` uses WASM)

## Important Platform Constraints (Honest Disclosure)
1. **Node.js 20+ Requirement:** Official `nodejs-mobile/nodejs-mobile` stops at `v18.20.4`, whereas `wa-toolkit` and Baileys `7.0.0-rc14` require **`node >= 20.0.0`**. Never downgrade to Node.js 18.
2. **Android 10+ (API 29+) W^X Enforcement:** On apps targeting API 29+ (`targetSdk = 36`), Android SELinux forbids `dlopen()` of `.so` shared libraries from writable app data directories (`files/whatsapp/runtime/`). Therefore:
   - `WhatsAppEngineManager` verifies downloaded runtime packages safely in private storage and **honestly displays a W^X notice** rather than pretending an unexecutable `.so` is running.
   - To execute `libnode.so` and `libwa_node_bridge.so` on Android 10+ physical devices, bundle them inside the APK's read-only `jniLibs/arm64-v8a/` directory (which Android extracts/maps safely as read-only executable code via `System.loadLibrary()`).
3. **Google Play Policy:** Runtime downloading of native `.so` code violates Google Play's Dynamic Code Loading (DCL) policy. Use self-installed runtime downloads **only** for direct sideloaded / GitHub-distributed builds; ship Play builds with bundled or omitted native runtime.
4. **Supported ABIs:** Initially **`arm64-v8a` only**. Other ABIs are rejected cleanly by the installer until tested runtime binaries are published.

## Expected Manifest URL
`WhatsAppEngineManager.DEFAULT_MANIFEST_URL` fetches:
```
https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/latest/download/runtime-manifest.json
```
Publishing a release via the workflow below (with `make_latest: "true"`) resolves this URL automatically. Until the first release is published, the API returns HTTP `404` and the installer displays `MANIFEST_ERROR` honestly.

## Two-Workflow Architecture (Required Before Push)
1. **`.github/workflows/build-whatsapp-runtime.yml` (`workflow_dispatch` only)**
   - Job `build-runtime-arm64` (`permissions: contents: read`):
     - Installs **Android NDK r27** (`27.2.12479018`) and **CMake 3.22.1**
     - Cross-compiles `libnode.so` from official `https://nodejs.org/dist/v<version>/node-v<version>.tar.xz` (SHA-256 verified against `SHASUMS256.txt`) — **or** verifies a supplied prebuilt HTTPS `libnode.so` + SHA-256
     - Strictly asserts ELF `ARM aarch64`, exported `node::Start(int, char**)` symbol (`_ZN4node5StartEiPPc`), and **16 KB (`0x4000`) `LOAD` alignment**
     - Compiles `app/src/main/cpp/wa_node_bridge.cpp` → `libwa_node_bridge.so`, verifies ELF `aarch64`, JNI entry symbol, and strict 16 KB alignment
     - Stages `wa-toolkit` in a temp directory, runs `node --check android-entry.js`, `npm run check`, `npm install --omit=dev --omit=optional` (skipping `sharp`), confirms zero native `.node`/`.so` addons in `node_modules/`, verifies Baileys ESM import, and zips `wa-deps-<version>.zip`
     - Generates `runtime-manifest.json` with exact byte sizes and SHA-256 checksums via environment variables
   - Job `publish-release` (`permissions: contents: write`, `needs: build-runtime-arm64`):
     - Re-verifies every archive's size and SHA-256 digest against `runtime-manifest.json`
     - Publishes `wa-runtime-<version>` with `make_latest: "true"`

2. **`.github/workflows/build-apk.yml` (`push` to `main` + `workflow_dispatch`)**
   - `permissions: contents: read`
   - Fetches `runtime-manifest.json` from `releases/latest/download/runtime-manifest.json` (or an explicit `runtime_tag` input)
   - If the release exists: verifies URL origin, byte size, SHA-256, ELF `aarch64`, and strict 16 KB alignment, places **`libnode.so` and `libwa_node_bridge.so`** into `app/src/main/jniLibs/arm64-v8a/`, builds the APK (Gradle skips duplicate CMake rebuild when prebuilt `libwa_node_bridge.so` is already present), verifies the finished APK zip contains both `lib/arm64-v8a/libnode.so` and `lib/arm64-v8a/libwa_node_bridge.so`, and uploads `lan-filebox-debug-apk-wa-<version>`
   - If no runtime release exists yet: fails clearly when `require_runtime=true`, otherwise emits a loud warning and names the artifact **`lan-filebox-debug-apk-RUNTIME-DISABLED`**

## Expected User Flow (Android 10+ W^X Compliant)
1. Install runtime-enabled **LAN FileBox APK** (contains read-only `libnode.so` + `libwa_node_bridge.so` inside `lib/arm64-v8a/`).
2. Open **WhatsApp** tab → native runtime is detected immediately inside the APK.
3. Tap **Install / Start** → downloads & SHA-256 verifies pure JavaScript **`wa-deps-<version>.zip`** into private `files/whatsapp/engine/node_modules/` (never downloads `.so` binaries on Android 10+).
4. Embedded Node.js starts on `127.0.0.1:38411` → Baileys starts → connect WhatsApp via QR or 8-character pairing code.

## Manifest Schema (`runtime-manifest.json`)
```json
{
  "runtimeVersion": "1.0.0",
  "abi": "arm64-v8a",
  "nodeVersion": "22.14.0",
  "toolkitVersion": "1.0.0",
  "downloadUrl": "https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/download/wa-runtime-1.0.0/wa-runtime-1.0.0-arm64-v8a.zip",
  "archiveSizeBytes": 0,
  "sha256": "<64-char lowercase hex>",
  "minAndroidSdk": 24,
  "dependenciesUrl": "https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/download/wa-runtime-1.0.0/wa-deps-1.0.0.zip",
  "dependenciesSizeBytes": 0,
  "dependenciesSha256": "<64-char lowercase hex>",
  "releaseNotes": "Initial Node.js 20+ arm64-v8a runtime"
}
```

## Physical Device Testing Checklist
Before marking WhatsApp integration production-ready, verify on a physical `arm64-v8a` Android device:
1. Install the runtime-enabled APK (`lan-filebox-debug-apk-wa-<version>`) and open **WhatsApp** tab.
2. Verify device ABI (`arm64-v8a`), packaged native runtime detection, and storage check pass.
3. Verify `wa-deps-<version>.zip` downloads, passes SHA-256 verification, and engine starts on `127.0.0.1:38411` with `GET /health` returning `{"ok":true}`.
4. Pair a real WhatsApp account via QR or 8-char pairing code.
5. Verify personal chats, contacts sync, media download, and status publishing work.
6. Verify **Stop**, **Restart**, **Check Health**, **Repair**, and **Update** preserve `files/whatsapp/auth/`, `store/`, and `media/`.
7. Verify LAN FileBox file browser cannot access `files/whatsapp/` and the Bearer API key never appears in browser network responses.
