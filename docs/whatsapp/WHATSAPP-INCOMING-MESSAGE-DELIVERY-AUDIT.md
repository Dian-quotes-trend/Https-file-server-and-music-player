# LAN FileBox WhatsApp Incoming-Message Delivery Audit

**Prepared for:** AI Studio implementation review  
**Repository:** `Dian-quotes-trend/Https-file-server-and-music-player`  
**Audited branch:** `main`  
**Audited commit:** `61890e9b662b111c37ea4d5b7f8b287ae815cc6e` (2026-12-28)  
**Scope:** Baileys socket → `messages.upsert` → persistent store → Node SSE → Android SSE client/event buffer → native UI and W-MD UI.

> This document records code-level findings and hypotheses. It does not change the WhatsApp implementation, credentials, runtime, or stable APK. Findings marked **confirmed** are directly visible in the audited source. Suspicions require runtime diagnostics or reproduction before they should be treated as root cause.

---

## 1. Executive assessment

The strongest code-level suspect is an **Android SSE worker ownership race**. A reconnect can start a replacement reader while the previous reader is still unwinding. The old reader's `finally` block can then clear shared state belonging to the new reader. It can mark SSE disconnected, clear the active connection reference, and set the shared running flag to false.

There is a second, separate observability gap: the Baileys watchdog treats low-level WebSocket frames and general Baileys events as proof of activity. It does not have a separate watchdog for actual `messages.upsert` delivery. A socket can therefore look open and active while the application message event path has stopped delivering messages.

These two defects can coexist:
- If Baileys receives and stores messages but Android does not display them, investigate SSE and UI delivery first.
- If the Baileys `upsertsSeen` counter itself stops advancing during a controlled incoming-message test, investigate the Baileys socket/event layer rather than Android rendering.
- If `upsertsSeen` advances but `messagesStored` does not, investigate filtering, message parsing, duplicates, or the serialized processing queue.

**Do not wipe or regenerate the linked-device authentication state as a troubleshooting step.** Nothing in this static review justifies destroying the session.

---

## 2. Findings ranked by severity

### F-01 — Confirmed: SSE reconnect worker can overwrite the replacement worker's state

**File:** `app/src/main/java/com/example/lanfilebox/whatsapp/WhatsAppApiClient.kt`  
**Functions:** `startSse()`, `stopSse()`, `reconnectSse()`

Current lifecycle:
1. `stopSse()` sets the shared `sseRunning` flag to false, disconnects `activeSseConn`, interrupts `sseThread`, and clears the thread reference.
2. `reconnectSse()` immediately calls `startSse()`.
3. `startSse()` sets the same shared flag to true and starts a new worker.
4. The previous worker can still be unwinding from `readLine()`, `disconnect()`, or interruption.
5. Its `finally` block unconditionally sets `sseRunning=false`, updates `sseConnected=false`, and clears `activeSseConn`.

The old worker does check whether it is the current thread before clearing `sseThread`, but that ownership check does **not** protect the other shared fields.

**Impact:** a late-finishing old worker can make the new worker appear stopped or disconnected. It can also null the new worker's active connection reference. This is a credible explanation for intermittent live-message delivery loss after reconnects or service recovery.

**Required implementation:**
- Introduce a monotonically increasing SSE generation/session ID.
- Capture the generation and worker-local connection when a worker starts.
- Every state mutation in the worker's `catch`/`finally` path must first verify that its generation is still current.
- Never let an old worker clear a newer worker's connection reference.
- Prefer a worker-local stop signal or generation cancellation over one global Boolean shared by overlapping workers.
- Make stop/reconnect serialized or idempotent, and wait for the old worker to terminate before starting a replacement when practical.
- Add a deterministic test that delays the old worker's `finally` until after the replacement has started, then verifies that the replacement remains running and connected.

### F-02 — Confirmed: Baileys watchdog does not distinguish WebSocket traffic from message-event delivery

**File:** `app/src/main/assets/wa-toolkit/src/client.js`  
**Functions:** `_bind()`, `_startWatchdog()`, `_upsert()`

The `live()` wrapper calls `touch()` for any registered Baileys event. In addition, raw WebSocket `message` and `pong` frames also update `_lastEventAt`.

The watchdog skips its active health probe whenever `_lastEventAt` is recent. Consequently, unrelated socket frames or other Baileys events can keep the watchdog satisfied even when no `messages.upsert` events are being processed.

The code already tracks `syncDiag.lastUpsertAt`, `upsertsSeen`, `messagesStored`, and `lastMessageStoredAt`, but the watchdog does not use a distinct message-event/processing signal.

**Impact:** an apparently open WebSocket may remain classified as healthy even if the message event path becomes silent. This resembles reports from other Baileys users describing a connected session that stops emitting `messages.upsert`, but external reports do not prove that this exact failure is occurring here.

**Required implementation:**
- Track separate timestamps/counters for:
  - last raw WebSocket frame/pong;
  - last Baileys application event;
  - last `messages.upsert` received;
  - last upsert batch fully processed;
  - last message persisted and emitted to the local API.
- Expose all of them in diagnostics.
- Do not reconnect merely because no user messages arrived for a while; a quiet chat is normal. Instead, use a controlled diagnostic test message and compare these counters across each layer.
- Add a manual “receive-path probe” workflow that tells the operator to send a fresh message from another device, then records whether the upsert, store, server event, Android event buffer, and UI each observed it.
- Consider a separate socket/application health policy only after validating which Baileys signals are reliable for the pinned version.

### F-03 — Confirmed: Android health recovery tests process/API health, not end-to-end WhatsApp receive health

**File:** `app/src/main/java/com/example/lanfilebox/whatsapp/WhatsAppForegroundService.kt`

The supervisor checks the local engine health endpoint and fetches the connection status. If the connection state is `open` and HTTP health succeeds, it treats the engine as healthy and continues. It reconnects SSE only when the SSE connection or ping timestamp appears stale.

That is useful for detecting a dead Node process or a dead local event stream, but it does not prove that Baileys is receiving and processing new messages. It inherits the observability gap in F-02.

**Required implementation:**
- Keep process health, WhatsApp socket health, message-upsert activity, and Android SSE health as separate status dimensions.
- Never label the whole receive path healthy solely because `/health` returns success or `connectionState=open`.
- Surface a diagnostic warning when the operator performs a receive test and the socket is open but no upsert is observed.

### F-04 — Plausible: serialized upsert chain can build a backlog during full-history sync

**File:** `app/src/main/assets/wa-toolkit/src/client.js`  
**Functions:** `_bind()`, `_upsert()`, `_one()`

Every incoming upsert appends work to one shared promise chain:

```js
this.chain = this.chain.then(() => this._upsert(u)).catch(...)
```

Each batch is processed serially, and each message in a batch is awaited in turn. The Android runtime defaults `SYNC_FULL_HISTORY=true`. Initial history synchronization can therefore place substantial work ahead of new messages.

The code correctly avoids awaiting status media downloads and emits ordinary messages before starting optional media downloads. That reduces one source of blocking. However, there is no explicit queue-depth, oldest-pending-age, or processing-lag metric.

**Impact:** a large history backlog or an unexpectedly slow handler can delay newer live messages. This is more likely to cause long delays than a permanent stop, but it should be measured.

**Required implementation:**
- Track pending batch count, pending message count, oldest queued timestamp, last processed batch time, and maximum processing duration.
- Add a stress test that queues a large history append followed by a fresh `notify` message and asserts that the new message is processed within a bounded time.
- Avoid unbounded promise-chain growth. If processing is redesigned, preserve ordering for messages that update the same chat/message and do not drop messages.
- Record `receivedPendingNotifications` from Baileys connection updates so diagnostics can distinguish initial offline/history catch-up from steady-state live delivery.

### F-05 — Confirmed: W-MD polling can miss refresh triggers if the Android event ring buffer overflows

**Files:**
- `app/src/main/java/com/example/lanfilebox/whatsapp/WhatsAppApiClient.kt`
- `app/src/main/java/com/example/lanfilebox/whatsapp/WhatsAppProxyHandler.kt`
- `app/src/main/java/com/example/lanfilebox/whatsapp/WhatsAppWebUiModule.kt`

The Android event ring buffer is limited to 200 entries. W-MD polls it every three seconds using a sequence cursor. The W-MD code detects a server restart when `latestSeq < wmdLastSeq`, but it does not detect a gap where the oldest retained event is newer than `wmdLastSeq + 1`.

When the buffer has wrapped, W-MD can advance its cursor to `latestSeq` without knowing that one or more message events were discarded. It then may not reload the chat/message data that those lost events should have refreshed.

**Required implementation:**
- Return `oldestSeq` as well as `latestSeq` from the event-buffer endpoint.
- If `sinceSeq < oldestSeq - 1`, mark the response as `gap=true` and force a full chats refresh plus active-thread refresh.
- Add tests for buffer overflow and sequence gaps.
- Consider increasing the buffer only as a secondary measure; a larger buffer does not replace gap detection.

### F-06 — Plausible: W-MD polling requests can overlap

**File:** `app/src/main/java/com/example/lanfilebox/whatsapp/WhatsAppWebUiModule.kt`  
**Function:** `wmdPollEvents()`

A fixed three-second interval starts a new poll without an explicit in-flight guard. If a request takes longer than three seconds, multiple polls can overlap and return out of order.

The cursor only moves forward when `latestSeq` is larger, which reduces some damage, but duplicate or out-of-order responses can still cause redundant reloads and make event ordering harder to reason about.

**Required implementation:**
- Add a `wmdPollInFlight` guard.
- Clear it on both success and failure.
- On failure, retain the cursor and retry on the next interval.
- Do not let an older response overwrite newer connection/UI state.

---

## 3. Configuration and message-filter review

The following settings are visible in the current code:

- Baileys dependency is pinned to `@whiskeysockets/baileys 7.0.0-rc14`.
- `SYNC_FULL_HISTORY` defaults to `true`.
- `markOnlineOnConnect` is `false`.
- Baileys keepalive interval is 15 seconds.
- The configured browser identity is macOS/Chrome, with Ubuntu/Chrome fallback.
- The socket uses the local persistent message store for `getMessage`.

I did **not** find a clear configuration mistake that independently explains all incoming personal messages stopping. In particular, `markOnlineOnConnect=false` is an intentional setting in this project and should not be changed casually.

The JID filter accepts personal phone-number JIDs (`@s.whatsapp.net`) and LID JIDs (`@lid`). It deliberately excludes groups, channels, broadcast lists, and other non-personal JIDs. This is consistent with the project's current personal-chat-only scope. If the missing messages are group messages, that is expected filtering rather than a receive failure. If one-to-one messages are missing, verify the actual `remoteJid` and whether it is PN or LID before changing the filter.

`SYNC_FULL_HISTORY=true` can make first-link/recovery synchronization heavier. It is a performance/backlog suspicion, not proof that the setting is the cause. Do not simply turn it off: doing so changes history-sync behavior and may leave chat/contact history incomplete.

---

## 4. Evidence-based diagnostic decision tree

During a controlled test, send one new plain-text message from a second WhatsApp account/device to the linked account. Record the time and inspect these stages in order:

| Observation | Most likely fault domain |
|---|---|
| Baileys `upsertsSeen` does not change | WhatsApp/Baileys socket, protocol session, or event emitter |
| `upsertsSeen` changes but `messagesStored` does not | JID filter, empty/stub payload, duplicate rejection, unwrap/parser, or handler exception |
| `messagesStored` changes but Node emits no `message` event | Client event logic or silent-append classification |
| Node emits `message`, but Android `latestSeq` does not advance | Node SSE route, Android SSE reader, or local loopback bridge |
| Android `latestSeq` advances but native UI does not update | SharedFlow collector/ViewModel event handling |
| Android `latestSeq` advances but W-MD does not update | W-MD polling cursor, buffer gap, XHR, or render/reload logic |
| Native tab updates but W-MD does not | W-MD-only UI/polling issue |
| Neither UI updates, but stored chat history contains the new message | Event transport/UI refresh path, not Baileys receive/storage |

The existing diagnostics already expose `upsertsSeen`, `messagesStored`, `messagesSkipped`, `lastMessageSkipReason`, `lastUpsertAt`, and `lastMessageStoredAt`. Preserve these fields in reports. Add the missing per-layer counters before attempting speculative config changes.

---

## 5. AI Studio implementation plan

AI Studio should treat this document as an audit and implementation specification, not permission to rewrite unrelated app features.

### Phase A — Repair SSE worker ownership
1. Implement generation-safe SSE worker lifecycle.
2. Ensure only the current generation can mutate `sseConnected`, `sseThread`, and `activeSseConn`.
3. Ensure stop, reconnect, and service shutdown are idempotent.
4. Add deterministic race tests, including old-worker-finally-after-new-worker-start.

### Phase B — Instrument Baileys receive path
1. Add distinct WebSocket, Baileys-event, upsert-received, upsert-processed, store, and emitted-event timestamps/counters.
2. Capture `receivedPendingNotifications` and history-sync state.
3. Add queue-depth and processing-lag metrics.
4. Do not treat an idle chat as a failed connection.
5. Add a controlled receive-test mode that uses a real incoming message and reports the last successful stage.

### Phase C — Make W-MD event polling loss-aware
1. Add `oldestSeq` and `gap` to the Android buffered-events response.
2. Force a full data refresh when a sequence gap is detected.
3. Prevent overlapping W-MD polls.
4. Keep the ES5/CSS2 compatibility requirement for the W-MD page.

### Phase D — Regression tests
Required automated tests:
- Old SSE worker cannot stop or clear a replacement worker.
- Repeated reconnect requests leave exactly one active SSE reader.
- A new `messages.upsert` reaches persistent storage and emits a `message` event.
- A large history append does not indefinitely starve a subsequent `notify` message.
- PN and LID personal JIDs are accepted; group/channel/broadcast JIDs remain excluded by design.
- Event-buffer overflow is detected and W-MD performs a full refresh.
- W-MD polling never has more than one request in flight.
- A stopped engine does not get accidentally restarted by a stale worker or watchdog.

### Phase E — Build and verification
- Run the existing Node toolkit syntax check and test suite.
- Run Android unit/instrumentation tests covering the SSE lifecycle and UI event flow.
- Verify the embedded toolkit assets in the APK are the exact tested files.
- Install over the existing app using the existing permanent release signing key.
- Test receiving several new one-to-one messages after the screen is off and after the app UI is reopened.
- Do not publish a new stable release until the live receive test passes.

---

## 6. Explicit non-goals / safety constraints

- Do not delete, regenerate, or reset the Baileys auth directory.
- Do not change the Baileys package version as part of this repair unless a separate compatibility investigation justifies it.
- Do not enable groups or broaden the JID filter as a shortcut.
- Do not move the WhatsApp engine to Termux, a remote server, or an external Node installation.
- Do not remove the Keystore-protected loopback API, foreground service, or local-only network boundary.
- Do not claim success from a green HTTP health check alone.
- Keep changes focused on WhatsApp delivery and tests; do not modify unrelated LAN file-server, music, chess, or hub features.

---

## 7. External technical references

- [Baileys official event documentation](https://github.com/WhiskeySockets/docs/blob/main/concepts/events.mdx) — event emitter usage, `messages.upsert`, history synchronization, and `receivedPendingNotifications`.
- [Baileys troubleshooting documentation](https://github.com/WhiskeySockets/docs/blob/main/advanced/troubleshooting.mdx) — connection lifecycle and reconnect handling.
- [Baileys event reference](https://whiskeysockets.mintlify.app/concepts/event-reference) — message event types and payload overview.
- [Community issue describing a “deaf” but connected Baileys session](https://github.com/WhiskeySockets/Baileys/issues/2491) — a similar reported symptom. This is anecdotal evidence, not proof of the same root cause or applicability to this pinned release candidate.

---

## 8. Audit conclusion

The repository contains at least one concrete Android SSE lifecycle race and a separate Baileys watchdog blind spot that can fail to detect a silent message-event path. These should be addressed before changing WhatsApp configuration or resetting the linked session.

The most important next test is a controlled incoming one-to-one message with counters captured at every stage. That test will tell whether the live message is lost before Baileys emits it, between Node and Android, or only at the UI layer.
