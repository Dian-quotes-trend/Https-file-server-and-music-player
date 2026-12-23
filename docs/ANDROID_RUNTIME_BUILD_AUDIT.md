# Android Node.js Runtime Build Audit

Audit scope: Node.js `22.14.0`, Android NDK `29.0.14206865`, Android API 30, `arm64-v8a`, the runtime release workflow, the APK workflow, and the backport script. No runtime compilation was started for this audit.

## Findings

### Fixes independently checked

- The failed runtime run #5 used the NDK r29 API-30 AArch64 compiler and failed at `deps/uv/src/unix/linux.c:2316` because `LLONG_MAX` was undeclared. Its logged command included `--std=gnu89`. [`apply_libuv_4743`](../scripts/apply_node22_android_patches.py) changes only the libuv compile option to `--std=gnu11`; the current workflow's generated-makefile preflight rejects `gnu89` and requires `gnu11`.
- The current workflow run #6 passed generated-file preflight before entering compilation: Android/arm64/shared-node configuration, zlib CPU-features objects, V8 host trap-handler objects, libuv's object and language standard, and distinct host/target compiler bindings were checked. This validates patch application and GYP selection, not successful compilation or linking.
- The patch script uses exact-match replacements and fails when expected upstream source patterns are absent. Its zlib and V8 edits are narrowly targeted. The API-30 Android NDK compiler is explicitly selected for target C/C++, with host GCC/G++ kept separate.
- The APK workflow verifies the downloaded release checksum and size, AArch64 ELF type and 16 KB `LOAD` alignment, then checks required native libraries in the finished APK. Those release and packaging gates remain unchanged.
- The runtime release is already isolated in a `workflow_dispatch` workflow with a separate write-enabled publish job dependent on successful build/artifact verification. APK builds are separate; they fetch only a released runtime and can be marked runtime-disabled when one is unavailable.

### Historical failures and what they establish

- Run #1 failed before configuration because Node selected Python 3.14, which Node 22.14's configure rejected. Pinning and verifying Python 3.13 addressed that observed issue.
- Run #3 reached the V8 host `mksnapshot` link and reported unresolved `v8_internal_simulator_ProbeMemory`, `RegisterDefaultTrapHandler`, and `TryHandleSignal`. This predates the latest patch/preflight sequence; the current run's source-selection preflight passes, but the host link still needs a successful runtime build to prove the issue resolved.
- Run #4 failed in preflight because it searched generated GYP files for source names rather than object names. The current preflight uses `.o` targets, and run #6 passed it.
- Run #5 failed while compiling libuv with the `LLONG_MAX` diagnostic described above. Run #6 has applied the language-standard patch and passed preflight, but at audit time its compile step was still running.

## Compatibility matrix and residual risks

| Component | Evidence and assessment |
|---|---|
| NDK r29 / API 30 / ARM64 | The workflows install NDK `29.0.14206865`, use `aarch64-linux-android30-clang{,++}`, and verify the generated host/target assignments. This confirms configuration, not end-to-end NDK compatibility. |
| V8 | Node 22.14 includes V8. The earlier host-link failure is concrete evidence of a prior blocker. Current preflight confirms expected host POSIX/simulator object selection and excludes the simulator object from target makefiles; successful link/runtime verification remains outstanding. |
| libuv | The run #5 compile failure is confirmed. The `gnu11` backport is present and the current preflight verifies the generated target makefile. Only a successful compile can close this risk. |
| zlib | The Android `cpu-features.c` wrapper and GYP source addition are present; current preflight confirms both resulting object targets. The current build has not yet established a completed zlib link. |
| ICU | The configure invocation explicitly uses `--without-intl`, so ICU is intentionally not built and ICU/locale compatibility is not tested. This also means full Node.js `Intl` behavior is not a supported assumption for this runtime. |
| OpenSSL | Node's Android configure uses `--openssl-no-asm`; logged commands show `OPENSSL_NO_ASM`. This avoids the assembly path but has not yet been validated through a complete Android link and runtime smoke test. |
| 16 KB ELF pages | Link flags request `-Wl,-z,max-page-size=16384`; strict ELF checks reject any `LOAD` segment below `0x4000` for runtime/bridge libraries and the packaged C++ runtime when present. Do not relax these checks. |

No additional V8, ICU, OpenSSL, zlib, or NDK incompatibility is asserted without a reproducible failing compiler/linker diagnostic. The successful preflight is useful evidence but not a substitute for the pending compile and ELF/runtime gates.

## Pipeline optimization assessment

| Area | Current state / recommendation | Estimated improvement |
|---|---|---|
| Gradle/dependency cache | APK workflow already enables the Gradle cache through `setup-java`. No npm lockfile exists for `wa-toolkit`; caching installed `node_modules` would be unsafe. Keep npm cache changes out until dependency resolution is locked or a download-cache-only experiment is measured. | No additional measured savings. |
| Node source archive | The verified 45.54 MiB archive downloaded in about 1 second in the observed attempts. Cache restore/save overhead is likely comparable to or greater than the transfer, while SHA-256 verification must still run. Do not add a cache now. | Estimated near zero; no change recommended. |
| Reusable host tools / Android SDK | The hosted runner already supplies GCC/G++; current NDK/CMake installation took about 5 seconds in run #6. Caching the full SDK/NDK is large and adds restore/licensing complexity. | Estimated under 1 minute at current observed setup times. |
| Intermediate objects | Do not restore `out/` or native `.o` files across jobs/runs; target/API, NDK, compiler, host toolchain, Node sources, patches, and configure flags must all match. A compiler-content cache (e.g. ccache) could be evaluated later with keys including source/archive SHA, patch-script SHA, NDK/compiler identity, host image/toolchain, target ABI/API, linker flags, and every configure option; verify cache hits by full command identity before adoption. | Estimated 20–50% of repeat compile time if a measured ccache pilot has broad hits; this is a planning estimate, not a result. No cache was added. |
| Parallel compilation | Already runs `make -j"$(nproc)"`; the change uses GNU make target output synchronization only to keep each target's full command and diagnostics together. | No compile-time improvement expected. |
| Configuration | Node configuration runs once before compilation; the compile step only re-exports its toolchain environment. Do not repeat configure to obtain diagnostics. | No avoidable repeat observed. |
| Release/APK separation | Already implemented: release creation requires a manual dispatch and successful build; APK builds consume only a previously published verified release. Preserve this gate. | Avoids compilation on ordinary APK builds; no separate estimate available. |

## Failure reporting changes

The runtime workflow now records the complete Node.js configure/preflight log and compile log, prints the final 120 compiler/linker lines on compile failure, and groups parallel make output by target without reducing the commands shown. Both logs are uploaded as an artifact after the build job, including failure paths.

The APK workflow records runtime-download/verification, Gradle assembly, and final native-packaging verification output. Its failure artifact now contains those logs alongside Gradle reports. Existing checksum, ELF, alignment, and loopback constraints are preserved.

## Validation and sources

- Previous runtime Actions runs: [#1](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/51328694979), [#3](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/51339457680), [#4](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/51377562390), and [#5](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/51385389525).
- Current runtime run [#6](https://github.com/Dian-quotes-trend/Https-file-server-and-music-player/actions/runs/51397824571) passed preflight and was compiling at audit time. It was already running before this branch was created; this work did not trigger it.
- Local checks performed for this change are recorded in the pull request description. No Android runtime or APK build was triggered by this audit.
