# WhatsApp Engine Runtime Setup & Release Process (`wa-toolkit`)

LAN FileBox includes a **self-installing WhatsApp Engine Manager** (`WhatsAppEngineManager.kt`) that manages the embedded Node.js 20+ runtime and unmodified **`wa-toolkit`** (`@whiskeysockets/baileys@7.0.0-rc14`, `pino`, `qrcode-terminal`) directly inside Android private storage.

For end-user setup instructions, see [`WHATSAPP_USER_GUIDE.md`](WHATSAPP_USER_GUIDE.md).
For the independent build audit, compatibility evidence, residual risks, and optimization estimates, see [`ANDROID_RUNTIME_BUILD_AUDIT.md`](ANDROID_RUNTIME_BUILD_AUDIT.md).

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
     - Installs **Python 3.13** (`actions/setup-python@v5`), **Android NDK r29** (`29.0.14206865`), and **CMake 3.22.1**
     - Downloads and SHA-256 verifies official `https://nodejs.org/dist/v<version>/node-v<version>.tar.xz` against `SHASUMS256.txt` (**or** verifies a supplied prebuilt HTTPS `libnode.so` + SHA-256)
     - Applies **`scripts/apply_node22_android_patches.py`** — a reproducible, fail-fast, idempotent backport of upstream Node.js Android arm64 fixes (issue [`nodejs/node#65771`](https://github.com/nodejs/node/issues/65771)):
       - **PR `#65772`**: separates Android target compilers (`CC_target`/`CXX_target`) from Linux host compilers (`CC_host`/`CXX_host`) in `android_configure.py` and forwards extra `./configure` options
       - **PR `#65773`**: compiles Android NDK `cpu-features.c` inside zlib (`deps/zlib/android-cpu-features.c` + `deps/zlib/zlib.gyp`)
       - **PR `#65774`**: selects required V8 POSIX and host simulator trap-handler sources on `OS=="android"` (`tools/v8_gypfiles/v8.gyp`) while keeping unsafe Android target trap-handler activation disabled (`deps/v8/src/trap-handler/trap-handler.h`)
       - **`libuv#4743`** (closes `libuv#4742`): switches `deps/uv/uv.gyp` from `--std=gnu89` to `--std=gnu11` so Android NDK r29 Bionic `<limits.h>` exposes `LLONG_MAX` for `deps/uv/src/unix/linux.c`
     - Runs a fast **preflight stage** after `./android-configure` (defaults to API **`30`**) before starting `make`: asserts `config.gypi` (`target_arch=arm64`, `node_shared=true`, `OS=android`), verifies `out/deps/zlib/zlib.target.mk` lists `android-cpu-features.o` and `cpu_features.o`, verifies `out/tools/v8_gypfiles/v8_base_without_compiler.host.mk` lists `handler-inside-posix.o`, `handler-outside-posix.o`, and `handler-outside-simulator.o` (and rejects `handler-outside-simulator.o` in any `*.target.mk`), verifies `out/deps/uv/libuv.target.mk` lists `deps/uv/src/unix/linux.o` with `--std=gnu11` (and rejects `--std=gnu89`), and verifies host (`gcc`/`g++`) vs. target (`aarch64-linux-android30-clang`/`clang++`) separation in `out/Makefile`
     - Cross-compiles `libnode.so` with `-Wl,-z,max-page-size=16384`, strictly asserts ELF `ARM aarch64`, exported `node::Start(int, char**)` symbol (`_ZN4node5StartEiPPc`), and **16 KB (`0x4000`) `LOAD` alignment**
     - Compiles `app/src/main/cpp/wa_node_bridge.cpp` → `libwa_node_bridge.so`, verifies ELF `aarch64`, JNI entry symbol, and strict 16 KB alignment
     - Checks `DT_NEEDED` on both libraries and packages matching NDK r29 **`libc++_shared.so`** (verified ELF `aarch64` + 16 KB alignment) into `wa-runtime-<version>-arm64-v8a.zip` whenever required
     - Stages `wa-toolkit` in a temp directory, runs `node --check android-entry.js`, `npm run check`, `npm install --omit=dev --omit=optional` (skipping `sharp`), confirms zero native `.node`/`.so` addons in `node_modules/`, verifies Baileys ESM import, and zips `wa-deps-<version>.zip`
     - Generates `runtime-manifest.json` with exact byte sizes, SHA-256 checksums, and `minAndroidSdk` matching the configured `android_api_level` (default `30`)
   - Job `publish-release` (`permissions: contents: write`, `needs: build-runtime-arm64`):
     - Re-verifies every archive's size and SHA-256 digest against `runtime-manifest.json`
     - Publishes `wa-runtime-<version>` with `make_latest: "true"`

2. **`.github/workflows/build-apk.yml` (`push` to `main` + `workflow_dispatch`)**
   - `permissions: contents: read`
   - Installs **Android NDK r29** (`29.0.14206865`) and **CMake 3.22.1**
   - Fetches `runtime-manifest.json` from `releases/latest/download/runtime-manifest.json` (or an explicit `runtime_tag` input)
   - If the release exists: verifies URL origin, byte size, SHA-256, ELF `aarch64`, and strict 16 KB alignment, places **`libnode.so`**, **`libwa_node_bridge.so`**, and (when required by `DT_NEEDED`) **`libc++_shared.so`** into `app/src/main/jniLibs/arm64-v8a/`, builds the APK (Gradle skips duplicate CMake rebuild when prebuilt `libwa_node_bridge.so` is already present), verifies the finished APK zip contains all required `lib/arm64-v8a/*.so` libraries, and uploads `lan-filebox-debug-apk-wa-<version>`
   - If no runtime release exists yet: fails clearly when `require_runtime=true`, otherwise emits a loud warning and names the artifact **`lan-filebox-debug-apk-RUNTIME-DISABLED`**

## Expected User Flow (Android 10+ W^X Compliant)
1. Install runtime-enabled **LAN FileBox APK** (contains read-only `libnode.so`, `libwa_node_bridge.so`, and `libc++_shared.so` if required inside `lib/arm64-v8a/`).
2. Open **WhatsApp** tab → native runtime is detected immediately inside the APK (`WhatsAppNodeBridge` preloads `c++_shared` before `node` when packaged).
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
  "minAndroidSdk": 30,
  "dependenciesUrl": "https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/releases/download/wa-runtime-1.0.0/wa-deps-1.0.0.zip",
  "dependenciesSizeBytes": 0,
  "dependenciesSha256": "<64-char lowercase hex>",
  "releaseNotes": "Node.js 22 LTS arm64-v8a runtime (NDK r29, API 30, upstream PR #65772/#65773/#65774 backports)"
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
