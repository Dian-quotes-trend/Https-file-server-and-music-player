# LAN FileBox — Engineering Roadmap

**Repository:** `Dian-quotes-trend/Https-file-server-and-music-player`  
**Baseline:** Stable release 4.7 (versionCode 11)  
**Status:** Planning document — none of the work below is implemented by this file.

This roadmap prioritizes reliability and protection of existing functionality before expanding the feature set. Work should be delivered in small, independently testable changes.

## 1. Non-negotiable preservation rules

Every implementation task must follow these rules:

1. Preserve the existing application ID, package identity, release signing key, signing configuration, and update compatibility. Do not rotate signing keys or change the application identity.
2. Preserve the working LAN file server, browser, music player, device controls, storage tools, backup/restore, Chess, and existing navigation.
3. Preserve the WhatsApp engine architecture: local on-device Node/Baileys runtime, pinned `@whiskeysockets/baileys` version `7.0.0-rc14`, Keystore-protected loopback proxy, foreground service, SSE/API routes, and existing authentication state.
4. Do not wipe, reset, migrate destructively, or silently replace WhatsApp credentials, message history, settings, TLS material, or user files.
5. Do not expose the WhatsApp engine or private APIs on the LAN. Do not introduce an external Node installation, Termux dependency, remote WhatsApp server, or cloud dependency for core local features.
6. Do not enable WhatsApp groups or alter currently disabled group/channel/broadcast behavior unless separately requested and explicitly designed.
7. Preserve existing browser compatibility requirements, including legacy ES5/CSS2-compatible W-MD behavior where applicable.
8. Do not replace the existing Chess implementation or UI when adding Ludo. Follow the separate `ludo.md` specification.
9. Do not claim success when an operation has failed or has not been verified. Surface actionable errors and retain diagnostic evidence without leaking secrets.
10. Keep the existing release workflow behavior: manual debug APK builds and automatic signed release builds on the configured push trigger. Do not weaken signing or secret handling.
11. For every APK build, increment `versionName` by 0.1 and `versionCode` by 1, following the project's versioning convention.
12. Avoid unrelated refactors in feature commits. A feature should not require broad changes to unrelated subsystems.

## 2. Priority overview

| Priority | Workstream | Outcome |
|---|---|---|
| P0 | WhatsApp event-delivery reliability | Prevent missed/stale incoming-message updates |
| P0 | File-server resource limits | Protect the app from connection/thread exhaustion |
| P1 | Network exposure and access visibility | Make listening interfaces and access policy explicit |
| P1 | Automated quality gates | Catch regressions before APK release |
| P1 | Privacy and remote-action audit | Make sensitive device access understandable and reviewable |
| P2 | Recycle Bin and safer deletion | Recover accidentally deleted files |
| P2 | Resumable transfers | Improve reliability of large transfers |
| P2 | Trusted LAN device manager | Manage devices, sessions, and access levels |
| P2 | Backup history and recovery | Improve confidence in backups and restores |
| P3 | Complete Games Center | Add Ludo alongside existing Chess |
| P3 | Source modularization | Make future maintenance safer and easier |

Priority labels describe recommended order, not an assertion that a defect or feature has already been implemented.

---

## 3. P0 — Reliability and correctness

### 3.1 WhatsApp incoming-message delivery

Use the findings in `docs/whatsapp/WHATSAPP-INCOMING-MESSAGE-DELIVERY-AUDIT.md` as the starting point. Reconfirm them against the current source before editing.

**Required work**

- Give each SSE worker/reconnection attempt an ownership token or generation ID. An obsolete worker must never overwrite the running state of a newer worker during cleanup.
- Track distinct timestamps/counters for socket frames, Baileys events, `messages.upsert` receipt, processing start/completion, persistence, and UI emission.
- Make the watchdog detect a stalled incoming-message pipeline even when unrelated socket traffic continues.
- Detect gaps in the bounded event buffer. If the consumer cursor is older than the oldest retained sequence, trigger a deterministic full refresh/resynchronization rather than silently continuing.
- Prevent overlapping W-MD polling requests with a single in-flight guard.
- Instrument queue depth, oldest queued item age, and processing lag around serialized upsert work.
- Keep history synchronization and live-message processing observable and testable.

**Tests**

- Old SSE worker exits after a replacement worker starts.
- Reconnect while a previous connection is blocked or closing.
- Socket traffic continues but no message upsert arrives.
- Event sequence cursor falls behind the retained buffer.
- History sync and a new live message arrive together.
- Duplicate/replayed events do not create duplicate persisted messages.
- Pause, stop, restart, and service destruction leave no stale worker.

**Preserve**

Do not change the Baileys version, clear authentication, enable groups, change the loopback-only security boundary, or replace the current runtime.

### 3.2 File-server resource management

Review `FileServerEngine.kt` connection acceptance and request lifecycle.

**Required work**

- Replace unbounded connection/thread growth with a bounded executor or equivalent controlled concurrency mechanism.
- Define a maximum active connection count and a predictable overload response.
- Set and enforce read/idle timeouts so clients cannot hold workers indefinitely.
- Ensure sockets, streams, and worker slots are released on success, client disconnect, malformed request, timeout, and server shutdown.
- Keep large-file streaming and byte-range behavior intact; do not buffer entire files in memory.
- Record rejected/timeout connections in diagnostics without recording sensitive request bodies or credentials.

**Tests**

- Concurrent clients at and above the configured limit.
- Slow headers and clients that disconnect mid-transfer.
- Large file and byte-range transfers.
- Stop/restart while requests are active.
- Verify worker count and resource usage return to baseline after load.

### 3.3 Network binding and exposure policy

Review the bind-address fallback in `HttpFileServerService` and the UI that reports the active address.

- Make fallback from a selected interface to a wildcard bind an explicit, documented policy.
- Clearly show the actual listening interface/address and whether the server is reachable from the LAN.
- Warn when a wildcard bind is active.
- Ensure the WhatsApp Node/API service remains bound to loopback only.
- Keep PIN/session authorization, guest restrictions, share permissions, and HTTPS behavior consistent.
- Do not silently broaden network exposure when a selected interface disappears.

**Tests:** selected-interface failure, Wi-Fi changes, Ethernet changes where supported, boot startup, and stop/restart behavior.

---

## 4. P1 — Build quality, security visibility, and diagnostics

### 4.1 CI quality gates

Before creating a release APK, run the project's available automated checks.

Recommended pipeline order:

1. Checkout and configure the existing JDK/Android SDK toolchain.
2. Validate Gradle wrapper and dependency resolution.
3. Run unit tests.
4. Run Android lint (with reviewed, documented exceptions rather than blanket suppression).
5. Assemble the intended APK variant.
6. Verify APK signature and expected package/version metadata.
7. Publish the APK and release notes only after all required checks pass.

Keep the existing manual debug build workflow and automatic release workflow. Avoid duplicating expensive work unnecessarily; reusable workflow steps are preferable where appropriate.

**Test coverage targets**

- File-server path validation, authentication, range requests, and concurrency.
- WhatsApp SSE lifecycle, sequence-gap recovery, and message pipeline health.
- Backup encryption, wrong password, tampered archive, and restore safety.
- Storage cleanup candidate analysis and deletion safeguards.
- TLS configuration and certificate lifecycle.
- Chess rules and game-session behavior.
- New Ludo rules and AI behavior when implemented.

### 4.2 Privacy and permissions center

Create a central screen that explains the relationship between Android permissions and app features.

Show:

- Permission state and the Android settings page for each permission.
- Which LAN-host capabilities depend on each permission.
- Whether a capability is enabled, unavailable, or waiting for permission.
- Active remote sessions and the access role granted to each session.
- Recent sensitive remote actions, with timestamps and outcome.
- A quick way to disable individual remote capabilities.

Do not expose private message contents, contact details, precise location, SMS bodies, tokens, or other sensitive payloads in audit logs. Record action type, actor/session, timestamp, and result where possible.

### 4.3 Diagnostics improvements

- Separate local engine health from actual WhatsApp socket readiness and incoming-message delivery health.
- Show last successful message-upsert and persistence times, queue lag, SSE state, and reconnect count.
- Redact secrets, session tokens, phone numbers where not required, and message contents from exported reports.
- Keep a copy/share diagnostic report action.
- Distinguish unavailable permissions, unsupported Android APIs, network failures, and internal errors.

---

## 5. P2 — File management and transfer features

### 5.1 File Recycle Bin

Add an opt-in or clearly explained recoverable-delete workflow.

- Move supported files to an app-managed trash area instead of immediately deleting them.
- Preserve original location and metadata needed for restoration.
- Support restore, permanent delete, and empty-bin actions.
- Offer a configurable retention period and storage-usage display.
- Handle unavailable/removable volumes and permission loss safely.
- Clearly explain limitations for locations where atomic move or recoverable deletion is not supported.

**Safety requirements**

- Never silently convert a failed move into permanent deletion.
- Confirm bulk permanent deletion.
- Revalidate canonical paths and volume identity before restore or deletion.
- Exclude WhatsApp credentials, TLS private keys, and app-private runtime data from general cleanup.

### 5.2 Resumable large-file transfers

Improve the existing transfer experience with a queue and resumable upload/download support where the client and storage provider permit it.

- Pause, resume, cancel, and retry.
- Persist transfer metadata safely across process death.
- Use bounded chunks and stream data; never load an entire large file into memory.
- Verify completed files with SHA-256 where practical.
- Detect changed source files and invalid partial data before resuming.
- Display progress, speed, bytes transferred, and actionable failure reasons.
- Clean up abandoned partial files according to a safe retention policy.

Do not break existing simple upload/download clients or byte-range compatibility.

### 5.3 Trusted LAN device manager

Build on existing client history, session roles, trusted-Wi-Fi controls, and share management.

- Give remembered devices user-editable labels.
- Show last seen, current connection, and recent transfer activity.
- Allow revoking a device's sessions without invalidating unrelated devices.
- Support per-device access roles and read-only restrictions.
- Offer a clear forget-device action.
- Do not treat an IP address alone as a durable device identity; account for DHCP changes and shared networks.

### 5.4 Backup history and recovery center

Build on the existing encrypted backup implementation and trusted-Wi-Fi synchronization.

- Keep versioned snapshots with timestamps and backup summaries.
- Provide configurable retention and storage limits.
- Verify archive integrity before offering a restore.
- Provide a restore preview showing which categories will be affected.
- Stage and validate restore data before replacing live data.
- Preserve the existing AES-256-GCM encryption format and compatibility unless a separately versioned migration is designed.
- Clearly warn that restoring WhatsApp authentication data can replace the current linked-device session; require explicit confirmation and a safe recovery path.

---

## 6. P3 — Games Center

Implement the existing `ludo.md` specification as a separate feature.

- Add Ludo beside Chess in the existing Games area.
- Support 2–4 seats with human and on-device computer players.
- Use a shared, deterministic rules engine for human and AI moves.
- Provide Easy, Normal, and Hard computer difficulty without manipulating dice probabilities.
- Implement legal move selection, captures, safe squares, home lanes, exact finish, turn rules, and win detection.
- Add sound effects with an in-game mute control and silent fallback.
- Save and restore games safely across app restarts.
- Keep the current Chess UI, engine, preferences, and game state behavior unchanged.

**Tests:** rules engine edge cases, AI legal-move validation, turn transitions, saved-game recovery, sound toggle, and 2/3/4-seat combinations.

---

## 7. P3 — Source modularization

Large files increase review cost and make unrelated regressions harder to spot. Refactor incrementally, only after the affected behavior is covered by tests.

Potential extraction areas:

- `WebUiTemplate.kt`: split HTML/JavaScript/CSS assets and feature-specific template sections while preserving generated output and legacy browser support.
- `HttpFileServerService.kt`: extract API route handlers and lifecycle collaborators without changing service ownership or route contracts.
- `ServerHubActivity.kt`: split screen sections, dialogs, and reusable UI components.
- `WhatsAppWebUiModule.kt`: separate UI assets and narrowly scoped UI modules without changing bridge/API behavior.
- `HostPhoneManager.kt`, `HostAudioManager.kt`, and other large host managers: separate data mapping, permission checks, and operations behind stable interfaces.

**Refactoring rules**

- One subsystem at a time.
- Capture baseline tests before moving code.
- Preserve public function signatures and persisted preference keys unless migration is explicitly required.
- Compare generated web UI and API responses before and after extraction.
- Avoid mass formatting or unrelated renaming in the same change.

---

## 8. Android platform compatibility

Maintain a repeatable device/API test matrix, with particular attention to Android 14, 15, and 16 behavior.

Test:

- Foreground-service start restrictions and service-type declarations.
- Boot-start behavior and user-visible notifications.
- Exact-alarm and full-screen-intent permission availability.
- Battery optimization, Doze, and background execution.
- Notification permission and notification-listener behavior.
- Storage access framework and removable-volume behavior.
- Bluetooth, location, SMS, phone, and accessibility permission revocation while the app is running.
- Process death, app update, device reboot, and low-storage recovery.

Do not assume that a permission or background behavior available on one Android version is available on every supported version. Use capability checks and explain unavailable functionality in the UI.

---

## 9. Delivery and release checklist

Every implementation pull request or commit should include:

- [ ] Clear scope and user-visible behavior.
- [ ] Files/modules changed and why.
- [ ] Preservation checks for unrelated features.
- [ ] Unit tests and relevant integration tests.
- [ ] Manual test steps for real Android hardware where needed.
- [ ] Failure-path and permission-revocation handling.
- [ ] No secrets, credentials, or personal content in logs.
- [ ] No destructive migration or credential reset.
- [ ] Version name/code increment for an APK build.
- [ ] Release APK signature verified against the established signing identity.
- [ ] APK installed as an update over the current stable app where practical.
- [ ] Release notes describe changes, limitations, and recovery instructions.

A documentation-only change does not require an APK version increment.

## 10. Recommended execution order

1. Re-read the current WhatsApp delivery audit and source; implement the SSE ownership and event-gap fixes with regression tests.
2. Add bounded file-server concurrency and socket timeout tests.
3. Review and harden wildcard network-bind fallback behavior.
4. Add test/lint gates to the existing workflows.
5. Build the privacy and permissions center.
6. Implement Recycle Bin with safe recovery semantics.
7. Implement resumable transfers.
8. Add trusted-device management.
9. Improve backup history and restore previews.
10. Implement Ludo from `ludo.md`.
11. Modularize large source files incrementally.

**Definition of success:** LAN FileBox becomes more reliable and easier to maintain while existing stable features, user data, WhatsApp sessions, update compatibility, and release signing remain intact.
