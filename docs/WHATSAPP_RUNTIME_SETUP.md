# Embedded Node.js 20+ Runtime Setup (`wa-toolkit`)

The real, unmodified **`wa-toolkit`** source (`@whiskeysockets/baileys@7.0.0-rc14`, `pino`, `qrcode-terminal`) is packaged in `app/src/main/assets/wa-toolkit/` alongside the Android loopback launcher (`android-entry.js`) and C++ JNI bridge (`app/src/main/cpp/wa_node_bridge.cpp`).

## Verified Baseline Results (From `wa-toolkit.zip`)
- `npm run check`: **PASS**
- `node test/run.test.js` (against `fake-baileys.js`): **55/55 PASS** (not live WhatsApp servers)
- `npm install --omit=dev --omit=optional` (skips `sharp`): **27 MB**, 80 packages, **0 native `.node`/`.so` addons**
- `import('@whiskeysockets/baileys')` on Node 22: **PASS** (`whatsapp-rust-bridge` uses WASM, no native build needed)

## Why the Native Binary Is Gated (Exact Compatibility Blocker)
1. Official `nodejs-mobile/nodejs-mobile` stops at **`v18.20.4`**, whereas `wa-toolkit` and `@whiskeysockets/baileys@7.0.0-rc14` require **`node >= 20.0.0`**.
2. Invoking `libnode.so` (Node 20+/24+) on Android requires compiling `app/src/main/cpp/wa_node_bridge.cpp` with **Android NDK r27+ & CMake** and linking with **`-Wl,-z,max-page-size=16384`** for Android 15/16 (`targetSdk 36`) 16 KB page-size compliance.
3. The cloud build environment does not have Android NDK or CMake preinstalled, and committing an unverified 70–113 MB third-party `libnode.so` would break cloud builds without proving execution on an actual `arm64-v8a` device.

## Steps to Activate Live Embedded Node.js on an `arm64-v8a` Build Machine
1. Install **NDK r27+** and **CMake 3.22.1+** via Android Studio SDK Manager (`sdkmanager "ndk;27.2.12479018" "cmake;3.22.1"`).
2. Place a trusted, **16 KB aligned** Node.js 20+/24+ `arm64-v8a` `libnode.so` at:
   `app/src/main/jniLibs/arm64-v8a/libnode.so`
   Verify alignment:
   ```bash
   readelf -lW app/src/main/jniLibs/arm64-v8a/libnode.so | grep LOAD
   ```
   Confirm `Align` is `0x4000` (16384) rather than `0x1000`.
3. Install production JS dependencies inside the packaged toolkit (skipping `sharp`):
   ```bash
   cd app/src/main/assets/wa-toolkit
   npm install --omit=dev --omit=optional --no-audit --no-fund
   ```
4. Enable `externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }` and `ndk { abiFilters += "arm64-v8a" }` in `app/build.gradle.kts`, then build the debug APK.
5. Verify on a real `arm64-v8a` Android device: engine starts on `127.0.0.1:38411`, `/health` returns `{"ok":true}`, QR or pairing code links to a real WhatsApp account, messages/media/contacts/statuses work, and LAN FileBox file manager cannot access `files/whatsapp/`.

> **Security Note:** Always enable **LAN PIN Lock** in LAN FileBox Settings when accessing the full-screen W-MD WhatsApp Web UI from another device on Wi-Fi. The toolkit Bearer API key stays sealed in Android Keystore and is never sent to any browser.
