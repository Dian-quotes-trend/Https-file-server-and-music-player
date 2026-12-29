# FSI Browser Compatibility Repair — Chrome-Class Web, TikTok, Instagram and Android Intents

**Repository:** `Dian-quotes-trend/Https-file-server-and-music-player`  
**Branch:** `main`  
**Primary entry point:** `app/src/main/java/com/example/ui/hub/ServerHubBrowserScreen.kt`  
**Supporting code:** `BrowserCommonUi.kt`, `BrowserUrlHelper.kt`, `BrowserAdBlocker.kt`, `BrowserDownloadManager.kt`, `ServerHubActivity.kt`

## 1. Objective

Repair and strengthen the LAN FileBox FSI browser so that it behaves like a capable modern mobile browser, supports complex websites and web applications, provides reliable TikTok mobile streaming and downloads, and handles Android app links/intents safely.

Instagram currently fails in FSI with the reported symptom: **the page opens and displays only the single word “meta”**. Treat this as an unresolved rendering/navigation failure. Do not assume the cause and do not implement a hard-coded Instagram-specific text workaround. Instrument the failure, identify its actual source, then fix the underlying issue.

This is an implementation specification for AI Studio. Inspect the current source again before editing because this document records the code state observed during the audit and files may have changed.

## 2. Critical architecture clarification

The current in-app browser is based on Android System WebView (Chromium), not the full Google Chrome application. Removing the `wv` token from a user-agent does not convert WebView into Chrome and does not provide Chrome-only APIs, extensions, browser services, or all Chrome behaviour.

Implement a **two-tier browser architecture**:

1. **Embedded FSI browser:** retain WebView for the integrated, multi-tab LAN FileBox experience, downloads, bookmarks, history, browser controls and local integration.
2. **Real browser handoff:** when a site requires Chrome-specific capabilities or the user chooses “Open in Chrome”, launch the installed Chrome browser explicitly if available. Otherwise offer the Android default browser. Use Chrome Custom Tabs only as a separate supported handoff mode, not as a claim that the embedded WebView is Chrome.

Do not bundle, download, sideload, or impersonate Google Chrome. Do not depend on Chrome being installed. The embedded browser must remain useful when Chrome is absent.

## 3. Non-negotiable preservation and security rules

- Keep the existing LAN FileBox browser UI, tabs, bookmarks, history, incognito mode, desktop mode, split view, find-in-page, page source, zoom, downloads and fullscreen functionality.
- Preserve the current local server and FSI Web UI behaviour.
- Do not break Chess, WhatsApp/Baileys, file serving, backups, or unrelated Server Hub features.
- Do not change application ID, signing configuration, release workflow or versioning as part of this browser repair.
- Do not clear existing browser cookies, saved credentials, bookmarks, history or downloads as a migration workaround.
- Never log passwords, cookies, authorization headers, OAuth codes, tokens, signed media URLs or private query parameters.
- Keep SSL certificate errors blocked. Never add a “proceed anyway” path for public websites.
- Keep file/content access and universal file-URL access disabled for ordinary web pages.
- Do not add an unrestricted JavaScript bridge. If a bridge is truly required, it must be narrowly scoped, origin-validated, documented and security-reviewed. Prefer existing safe Android APIs.
- Never silently launch arbitrary app schemes or exported components. Resolve, validate and launch only safe, user-initiated intents.
- Do not weaken Android package visibility or export rules to make a link work.
- Do not claim full Chrome parity. State clearly which functions use embedded WebView and which hand off to the installed browser.

## 4. Existing code observations to verify

### 4.1 Main browser — `ServerHubBrowserScreen.kt`

The inspected implementation already includes:

- WebView configuration through `configureModernWebView()`.
- JavaScript and DOM storage.
- Cookie acceptance and third-party cookies outside incognito.
- Mobile/desktop user-agent switching through `BrowserUrlHelper.buildModernUserAgent()`.
- Multiple windows/pop-ups and a popup WebView.
- Web file chooser support.
- Runtime WebView permission request handling for camera and microphone.
- Custom fullscreen media view.
- Download listener handling, including data/blob paths.
- Intent routing through `BrowserUrlHelper.decideIntentNavigation()`.
- SSL error cancellation.
- Renderer crash handling and recreation.
- Lifecycle pause/resume and timer management.
- Ad-block interception.

Audit every callback and state transition for stale callbacks, duplicate pending requests, missing cleanup and races. In particular inspect `onPermissionRequest`, `onCreateWindow`, `onDownloadStart`, `shouldOverrideUrlLoading`, `onRenderProcessGone`, and all popup lifecycle paths.

### 4.2 Separate local FSI WebView — `BrowserCommonUi.kt` and `ServerHubActivity.kt`

There are additional WebView construction/configuration paths used for the local FSI Web UI. Do not fix only the main browser while leaving the other WebView with inconsistent behaviour.

Create or reuse a shared configuration and policy layer where safe, but preserve the different trust boundary of the local loopback UI. Do not apply public-site external intent rules in a way that breaks the local application UI.

Review all WebView construction sites in the repository, not just the three named files. Search for `WebView(`, `WebChromeClient`, `WebViewClient`, `setDownloadListener`, `onPermissionRequest`, and `shouldOverrideUrlLoading`.

### 4.3 URL and intent policy — `BrowserUrlHelper.kt`

Current code has a limited safe deep-link scheme allowlist and handles `intent://` parsing, fallback URLs and user-gesture suppression. It currently blocks `market:` in typed URL resolution while listing it as an external deep-link scheme. Review and make the policy consistent.

The current desktop UA builder uses the detected WebView Chrome token when available, but falls back to a hard-coded Chrome 131 string. The mobile path strips the WebView marker and otherwise retains the platform UA. Do not fabricate a Chrome version. Prefer the actual WebView default UA and expose its Chromium/WebView version in diagnostics. A desktop UA can request desktop site layout, but must not be represented as a real desktop Chrome runtime.

### 4.4 Ad blocker — `BrowserAdBlocker.kt`

The blocker returns an empty successful response for blocked subresources. Its domain list includes analytics and attribution services, not only obvious ad hosts. Some modern sites may rely on services in these categories for authentication, navigation, anti-abuse checks or application startup.

Add per-site bypass/allowlist support and diagnostics. Do not globally disable the blocker as the default fix. If a domain is allowlisted for a site, only apply the exception to that site’s requests and do not create a global bypass accidentally.

### 4.5 Download manager — `BrowserDownloadManager.kt`

The manager supports HTTP and data-URI downloads, progress, cancellation and retry. Preserve the existing canonical Downloads-root and sanitized filename protections.

Review authenticated downloads carefully: browser downloads may require the current User-Agent, Cookie header and Referer. Do not persist or expose these secrets in UI, logs, notifications or long-lived download history.

The existing blob path extracts a data URI through page JavaScript and polling. This can consume substantial memory for large videos because base64 expands data and creates multiple in-memory copies. Replace or improve this path for large blobs with a bounded, chunked transfer design that does not introduce an unrestricted JavaScript bridge. Define size limits and clear failure feedback rather than risking an out-of-memory crash.

## 5. Instagram “meta” failure — mandatory diagnostic and repair

Reported behaviour: opening Instagram inside FSI displays only the word **“meta”**.

Do not guess whether this is an HTTP response, page title, page body, redirect, script error, ad-block side effect or an app-link handoff. Instrument and reproduce it.

### 5.1 Add safe diagnostics

For the main frame only, collect a redacted diagnostic record containing:

- Initial requested URL host and path (strip query and fragment).
- Final committed URL host and path (strip query and fragment).
- Page title.
- Main-frame navigation and redirect sequence, with query/fragment removed.
- Main-frame HTTP status when available.
- Main-frame WebView error code and description.
- SSL error category (never certificate contents or secrets).
- WebView console error/warning message with sensitive values redacted and bounded length.
- Whether the page was blocked by the ad blocker.
- Whether an external intent was attempted, suppressed, blocked or fell back.
- WebView package/provider version and Android API level.
- Whether incognito, desktop mode and per-site blocker bypass were enabled.

Do not record page HTML, cookies, authorization headers, form values, passwords, tokens, OAuth query strings or full signed URLs. Diagnostics must be user-visible and copyable, but redacted by construction.

### 5.2 Reproduction matrix

Test Instagram in this order:

1. Fresh ordinary tab, mobile mode, non-incognito, ad blocker on.
2. Same URL with per-site ad-block bypass.
3. Same URL with third-party cookies allowed.
4. Same URL after clearing only the relevant Instagram site cache if necessary; never clear all browser data automatically.
5. Instagram login and session restoration.
6. Feed and profile navigation.
7. Reels/video playback and fullscreen.
8. Upload chooser and camera/microphone permission prompts.
9. OAuth/app-link redirects and external-app fallback.
10. Open the same URL in real Chrome to determine whether the failure is WebView-specific.

Compare the page title, final URL, main-frame status, console and redirect diagnostics. Confirm whether “meta” is the page title, visible body text or an error message before changing code.

### 5.3 Likely failure classes to investigate, not assume

- WebView UA/client detection or an incorrect desktop/mobile mode.
- Required cookies or third-party cookie state.
- A blocked script, API, identity or attribution dependency.
- A failed main-frame redirect or app-link handling.
- Unsupported Web APIs or media capabilities in the installed WebView provider.
- A JavaScript exception during site bootstrap.
- Runtime camera/microphone permission lifecycle problems.
- WebView renderer crash or stale popup/WebView state.

Do not hard-code an Instagram user-agent or HTML response unless a reproducible compatibility test proves it is necessary. Prefer a per-site compatibility profile that is explicit, reversible and limited to the relevant host.

## 6. Modern WebView compatibility profile

Build a clear, testable configuration profile for modern public websites.

Requirements:

- JavaScript enabled for ordinary browser tabs.
- DOM storage enabled.
- Correct cookie policy, with third-party cookies enabled for normal mode and disabled/isolated for private mode as designed.
- Wide viewport and responsive layout.
- User-gesture media playback policy chosen deliberately; do not force autoplay globally if it causes power or privacy problems.
- Multiple windows/pop-ups supported with lifecycle-safe ownership.
- Web permissions gated by secure origin, Android runtime permission and explicit user consent.
- Geolocation permission requests gated by secure origin and Android location permission; preserve per-origin decisions safely.
- Web notifications must not be falsely advertised as supported if the host does not implement them.
- Safe Browsing enabled when supported.
- Mixed-content policy should be the least permissive compatible setting. Do not leave `MIXED_CONTENT_ALWAYS_ALLOW` as a blanket default. Test legacy sites and use a narrow exception only when justified.
- File/content access remains disabled for public pages.
- Renderer priority and lifecycle handling must remain memory-conscious.
- Do not force hardware layers or offscreen preraster on heavy media pages without evidence.
- Preserve certificate validation and cancellation of public SSL errors.
- Keep media fullscreen enter/exit and Android back handling correct.
- Add support for page title, favicon, progress and main-frame failure reporting.

Do not set a hard-coded Chrome version. Use `WebSettings.getDefaultUserAgent(context)` as the actual WebView provider identity. If removing the `wv` token for compatibility, document that it is only a compatibility UA and never claim it changes the engine.

## 7. TikTok mobile streaming and downloads

TikTok must default to the mobile website profile when opened in the embedded browser. Do not automatically enable desktop mode.

### 7.1 Mobile streaming

Verify:

- Mobile TikTok landing page, login and navigation.
- Video feed playback.
- Inline and fullscreen playback.
- Audio/video synchronization.
- Scroll and feed interaction.
- Pause/resume after app background/foreground.
- Screen rotation and fullscreen exit.
- Low-memory renderer recovery.

Use the actual WebView provider version. Do not assume a Chrome UA fixes unsupported APIs or codecs.

### 7.2 Downloads

Support normal browser download flows:

- HTTP/HTTPS downloads.
- Redirected download URLs.
- Authenticated downloads using short-lived request headers.
- Correct User-Agent, Cookie and Referer forwarding where required.
- Content-Disposition and MIME-based safe filename selection.
- Data URI downloads.
- Blob downloads, including large files using bounded transfer.
- Progress, cancellation, retry and completion notifications.
- Unknown content length and chunked transfer.
- Clear failure messages for expired links, denied access, unsupported scheme, storage errors and network loss.

Security and privacy requirements:

- Accept downloads only through approved HTTP/HTTPS or explicitly handled local data/blob paths.
- Never write outside the canonical Downloads directory.
- Sanitize filenames and prevent path traversal.
- Do not log signed URLs or auth headers.
- Do not silently retry expired signed links with stale credentials.
- Never bypass site DRM, access controls or account restrictions. Support only content the user is authorized to download and the site permits.

### 7.3 Download implementation design

Create a request snapshot at the moment the download is initiated, containing only the headers required to complete that download. Keep it in memory for the shortest practical duration. Redact it from all observable state.

For large blob downloads, avoid transferring a whole base64 payload through a single JavaScript result. Use a bounded chunk protocol or a supported native download mechanism, with strict origin/session binding, per-chunk limits, timeout, cancellation and cleanup. Do not add an unrestricted JS bridge.

## 8. Android intents and app interoperability

Make link handling comprehensive but safe.

Support and test the following categories:

- `https://` and `http://` remain in the browser by default.
- `intent://` links parsed with Android intent URI rules.
- `market://` links through Play Store when installed, otherwise safe web fallback.
- `mailto:`, `tel:`, `sms:` and `smsto:` through the appropriate Android handlers.
- Common app links such as WhatsApp, Telegram, YouTube and TikTok where the relevant app is installed.
- OAuth and SSO redirect chains.
- `target=_blank` and JavaScript-created windows.
- File upload and document picker intents.
- Download/open-file intents with MIME type and content URI grants.
- Share links through Android Sharesheet.
- External browser handoff, including explicit Chrome selection where installed.

### Intent security rules

- Require a real user gesture for app launches except for narrowly defined, safe browser fallback behaviour.
- Parse `intent://` with `Intent.parseUri`, then remove explicit component and selector.
- Reject dangerous data schemes including `file:`, `content:`, `javascript:`, `data:` and `blob:` when they appear as external launch targets.
- Validate target package and scheme against a documented allowlist or a safe resolver policy.
- Never launch the LAN FileBox package as an external target.
- Validate `browser_fallback_url` as HTTP/HTTPS, and prevent fallback loops.
- Handle ActivityNotFoundException, SecurityException and resolver failures with a useful in-browser message.
- Do not use package-name substring matching as a security boundary.
- Avoid hard-coding package IDs for every vendor. Prefer Android resolver behaviour where safe and offer a user choice when multiple compatible apps exist.
- Check Android package visibility behaviour on supported OS versions. Do not assume `resolveActivity` sees every installed app when visibility declarations are required.
- Do not silently suppress user-initiated links that have a valid safe fallback.

### Chrome handoff

Add a visible “Open in Chrome” action:

1. Verify Chrome is installed and can resolve an ACTION_VIEW HTTPS intent.
2. Launch with explicit package `com.android.chrome` and BROWSABLE category.
3. If Chrome is unavailable, offer the system default browser.
4. Keep the current embedded tab and session intact.
5. Explain that cookies/session data may not be shared between WebView and Chrome; do not promise shared login state.

## 9. Permissions and WebChromeClient lifecycle

Review camera, microphone, protected media, MIDI and geolocation.

- Keep each pending permission request associated with its originating WebView and origin.
- Prevent a second request from overwriting a first unresolved request.
- Cancel/deny pending requests when a tab closes, WebView is destroyed, origin changes or the activity is disposed.
- Request Android runtime permissions only when the site requests the corresponding Web resource and the user has not already granted it.
- Grant only resources actually requested and permitted by Android.
- Never grant resources solely because the origin is HTTPS.
- Reject requests from insecure origins.
- Do not grant protected media or MIDI automatically without checking whether the resource is supported and appropriate.
- Handle permission denial and “don’t ask again” with clear UI.
- Ensure permission callbacks cannot target a destroyed or replaced WebView.
- Check the Android manifest for required CAMERA, RECORD_AUDIO and location permissions, but do not add permissions without a feature requirement and user-facing rationale.
- Ensure file chooser callbacks receive exactly one result, including cancellation and WebView teardown.

## 10. Pop-ups, OAuth and multiple windows

- Implement `onCreateWindow` and `onCloseWindow` with deterministic ownership.
- A popup must either become a managed browser tab/popup or be safely routed to a browser fallback.
- Do not silently drop OAuth windows.
- Preserve the initiating tab and its navigation state.
- Avoid reusing a WebView that has already been destroyed.
- Ensure one active file chooser and one permission request per WebView.
- Close popup views and cancel outstanding callbacks during teardown.
- Test login flows that open a new window and then redirect back to the original page.

## 11. Per-site compatibility controls

Add a small site information/compatibility panel with:

- Site origin.
- Secure connection status.
- Current mobile/desktop mode.
- Cookies allowed/blocked status.
- Ad blocker state and a per-site “Allow site resources” toggle.
- Permission state for camera, microphone and location.
- “Open in Chrome”.
- “Reload site”.
- “Copy redacted diagnostics”.

Site exceptions must be stored by normalized registrable host where practical, not arbitrary substring. Do not allow a malicious host such as `instagram.com.attacker.example` to inherit Instagram exceptions.

Private/incognito mode must not persist new site exceptions unless the user explicitly chooses a non-private persistent setting.

## 12. Browser diagnostics and support mode

Create a redacted browser diagnostics report accessible from the browser overflow menu.

Include:

- Android version/API.
- WebView provider package and version.
- Current page origin.
- Effective mobile/desktop profile.
- Incognito state.
- Cookie policy.
- Ad-block state and blocked request count.
- Download state counts.
- Pending file chooser/permission/popup state counts (not their content).
- Last main-frame error and HTTP status.
- Renderer crash count.
- Intent decision outcome.
- Media fullscreen state.

Do not include browsing history, full URLs with queries, cookies, page source, user input or account details.

Add a temporary diagnostic switch for verbose browser event collection. It must be off by default, redacted and bounded, and must not change the site's runtime behaviour.

## 13. Tests required

Add unit tests for pure URL/intent policy and instrumentation/UI tests for WebView lifecycle and site compatibility.

### URL and intent unit tests

- HTTP/HTTPS remains internal.
- User-initiated safe intent launches.
- Non-user-initiated deep-link probes are suppressed without interrupting page render.
- Safe fallback loads only once.
- Fallback loops are rejected.
- Malformed intent URIs are blocked.
- Explicit component/selector is removed.
- Self-target package is blocked.
- Dangerous schemes are blocked.
- Unknown schemes are rejected.
- Market links use Play Store or HTTPS fallback.
- App not installed produces a useful fallback.
- OAuth HTTPS redirects remain in the correct browser flow.
- Host matching rejects suffix-spoof domains.

### Download tests

- HTTP download with cookies, UA and Referer.
- Redirected authenticated download.
- Data URI.
- Small blob.
- Large blob chunking and bounded memory.
- Cancellation and retry.
- Expired signed URL failure.
- Content-Disposition filename sanitization.
- Path traversal rejection.
- Storage permission/failure handling.
- No credential/header leakage in logs or UI.

### WebView tests

- Mobile UA and desktop mode are distinct; no hard-coded fake Chrome version.
- Instagram diagnostic captures page title, final host/path, HTTP status and console errors.
- Instagram “meta” symptom is reproduced and root cause documented.
- Instagram page renders in embedded WebView after fix.
- Instagram login/feed/Reels tests are performed where account access is available; do not invent successful results.
- Per-site ad-block bypass changes only the selected site's requests.
- TikTok mobile streaming and fullscreen work on a real device.
- TikTok download flows are verified with permitted test content.
- Camera/microphone permission request, denial, grant, tab close and WebView destroy races.
- Popup/OAuth flow.
- Renderer crash and recovery.
- Activity pause/resume and orientation change.
- Android back behaviour.
- Chrome handoff with Chrome installed and absent.
- Existing LAN FSI Web UI remains functional.

### Device verification

Test on a physical Android device using the installed WebView provider. Record:

- Android version.
- WebView provider/version.
- Device model class.
- Network type.
- Test outcome and any reproducible failure.

A screenshot alone is not a passing test. Confirm actual playback, login, navigation, downloads and external app launch.

## 14. Suggested source boundaries

Use the existing package structure. Suggested responsibilities (not mandatory new filenames):

- `BrowserWebViewConfig`: shared safe WebView configuration.
- `BrowserSiteCompatibilityPolicy`: per-site UA/cookie/ad-block/feature decisions.
- `BrowserIntentRouter`: safe external intent resolution and Chrome handoff.
- `BrowserPermissionCoordinator`: origin-bound permission requests and lifecycle.
- `BrowserDownloadCoordinator`: authenticated HTTP and bounded blob transfer.
- `BrowserDiagnostics`: redacted event and report model.
- Existing `ServerHubBrowserScreen`: Compose UI and tab state orchestration.
- Existing `BrowserCommonUi`: reusable UI and local FSI WebView integration.

Avoid a giant rewrite of `ServerHubBrowserScreen.kt`. Extract small components incrementally and preserve current behaviour.

## 15. Implementation sequence

1. Re-fetch current `main` source and map every WebView construction site.
2. Add the redacted diagnostics first.
3. Reproduce and identify the Instagram “meta” failure before applying a targeted fix.
4. Audit and repair the main-frame navigation and intent router.
5. Repair WebChromeClient permissions and popup lifecycle.
6. Add per-site ad-block exceptions and verify Instagram.
7. Improve TikTok mobile profile, streaming and fullscreen.
8. Harden HTTP/data/blob download flows, including bounded large-blob handling.
9. Add Chrome/default-browser handoff.
10. Align shared and local FSI WebView configuration without crossing trust boundaries.
11. Add unit, instrumentation and regression tests.
12. Run the full existing test suite and relevant lint/build checks.
13. Report exact changed files, tests actually run, results, device/provider versions and any remaining limitations.

## 16. Final acceptance criteria

The task is complete only when:

- The embedded browser remains stable and integrated with LAN FileBox.
- TikTok uses a true mobile layout by default and verified mobile video playback works.
- Authorized downloads work through supported HTTP, data and blob flows, with progress and safe storage.
- Instagram no longer displays only “meta”; the actual root cause is recorded and the repaired page is verified.
- Camera/microphone prompts work only after secure-origin and Android permission checks.
- OAuth, app links, file pickers, pop-ups and common Android intents have safe, tested behaviour.
- Chrome handoff opens the actual installed Chrome app when requested and available.
- The browser does not pretend WebView is full Chrome.
- Public SSL errors remain blocked.
- No credentials or private URL data leak through diagnostics.
- All existing browser functions and local FSI Web UI continue to work.
- Chess, WhatsApp, LAN file serving, backup and unrelated features remain unchanged.

**Do not mark the work complete based only on compiling or showing a browser screenshot. Report the functional test evidence.**


---

# 17. Prior FSI browser changes — read before implementation

**This section supersedes any earlier assumption that these items have not yet been implemented.** The repository history contains targeted browser changes from the preceding work session. AI Studio must inspect and preserve them, not duplicate them or overwrite them with an older version.

The following commits were found on `main` before this specification update:

| Commit | File(s) | Change already made |
|---|---|---|
| `930c69acf922b4bf270647940aa93960ffaea026` | `app/src/main/java/com/example/ui/hub/ServerHubBrowserScreen.kt` | Added Android runtime camera/microphone permission requests for WebView pages, HTTPS-origin check and pending permission request state. |
| `b1caaa4c94aec9d59c2e285a3277d1e40e154596` | `app/src/main/java/com/example/lanfilebox/hub/BrowserUrlHelper.kt` | Added `instagram`, `fb`, `fb-messenger` and `threads` to the safe app deep-link scheme list. |
| `9b3d4723d742be8998fa20e9cf2593b85bc45620` | `app/src/main/AndroidManifest.xml` | Added browsable intent/package-visibility declarations for the Instagram, Facebook, Messenger and Threads schemes. |
| `b14e3f6d19d06ad515d24e3117dc365140d7d504` | `app/src/test/java/com/example/AllNewFeaturesTest.kt` | Added a unit test for Meta app deep-link resolution, including the unavailable-app case. |

These are existing repository changes, not proposed changes. Keep them unless a demonstrated defect requires a narrowly scoped correction. Do not remove or revert them as part of this task.

## 17.1 Existing Meta app deep-link implementation

The current `BrowserUrlHelper.SAFE_APP_DEEP_LINK_SCHEMES` includes:

- `instagram:`
- `fb:`
- `fb-messenger:`
- `threads:`

The current manifest declares browsable intent visibility for those schemes. The existing test checks that installed handlers can be offered a launch and that an unavailable Instagram handler returns `WebIntentResolution.Blocked`.

**Important limitation:** these changes only add native app-scheme routing and package visibility. They do not prove that `https://www.instagram.com/` renders correctly inside WebView. They do not fix Instagram HTML/JavaScript bootstrap, page redirects, cookies, blocked resources or main-frame rendering. Do not report the “meta” page issue as fixed because these deep-link changes exist.

## 17.2 Existing camera/microphone permission implementation

The current main browser has:

- A `pendingWebPermissionRequest` state slot.
- An Activity Result launcher for Android camera and microphone runtime permissions.
- An HTTPS-origin check before granting web resources.
- A callback that grants requested camera/microphone resources when the corresponding Android runtime permission is granted.

AI Studio must audit this implementation rather than adding a second independent permission launcher or another competing permission state.

Specific issues to verify and fix only if confirmed:

1. The implementation uses one mutable pending request slot. Confirm that simultaneous or successive WebView requests cannot overwrite or incorrectly complete one another.
2. Bind the pending request to its originating WebView/tab generation and origin. Deny and clear it when the tab closes, the WebView is replaced/destroyed, the origin changes or the host is disposed.
3. Ensure the Activity Result callback cannot grant a stale request after navigation or WebView teardown.
4. The current callback includes protected-media and MIDI resources in its grant list without a separate user-consent/resource policy. Review each resource independently; never grant unsupported or unrequested resources as a side effect of camera/microphone permission.
5. Ensure every request is completed exactly once and exceptions from stale WebView permission objects are handled safely.
6. Test denial, partial grant, “don’t ask again”, repeated prompts, tab switching and activity recreation.

Do not remove the existing HTTPS-origin requirement.

## 17.3 Existing user-agent implementation that still needs correction

The current `BrowserUrlHelper.kt` still contains:

- `FALLBACK_CHROME_VERSION = "131.0.0.0"`.
- A hard-coded fallback mobile Chrome user-agent.
- A desktop UA fallback that also uses the hard-coded Chrome 131 version.
- A unit test that explicitly expects the Chrome 131 fallback.

This conflicts with the requirement to report the actual WebView provider identity and not fabricate a Chrome version. AI Studio must update the implementation and its tests together:

- Prefer the current WebView provider's actual default UA.
- Do not invent a Chrome version if the provider UA cannot be read.
- Keep desktop layout mode separate from claims about the actual browser engine.
- Preserve a safe platform UA fallback rather than fabricating a Chrome build.
- Update the existing test assertions so they test the new correct behaviour and no longer require Chrome 131.

Do not blindly delete UA compatibility logic. Verify mobile/desktop behaviour on TikTok and Instagram after the change.

## 17.4 Existing deep-link fallback gap to assess

For a direct safe app scheme such as `instagram://...`, current `parseWebIntentUrl()` returns `Blocked` when no installed app resolves the intent. Unlike the `intent://` path, it does not itself have a browser fallback URL.

AI Studio should assess whether a safe, deterministic HTTPS fallback can be derived for supported schemes (for example Instagram web URL) without guessing arbitrary URL transformations or creating redirect loops. If no trustworthy mapping exists, show a useful user-facing message and preserve the original page. Do not silently swallow user-initiated navigation.

Do not conflate this app-scheme fallback issue with the reported Instagram web-page “meta” rendering symptom.

## 17.5 What is not yet proven by the prior changes

The preceding commits do not provide evidence that any of the following has been completed:

- Instagram HTTPS page rendering fixed.
- Instagram feed, login, Reels or upload verified.
- TikTok authenticated downloads verified.
- Large blob downloads converted to bounded/chunked transfer.
- Full Chrome handoff verified.
- All app intent categories covered.
- Per-site ad-block exceptions implemented and tested.
- All WebView construction sites aligned.
- Permission lifecycle race tests added.
- Physical-device browser compatibility tests passed.

Treat these as open work until AI Studio supplies test evidence.

# 18. AI Studio execution ownership — do not manually patch source

**The user explicitly requires AI Studio to implement the browser repair. This document is the instruction artifact; ChatGPT must not make direct/manual application-source changes for this task.**

AI Studio must:

1. Read this entire file and inspect the latest repository source and commit history.
2. Treat the prior commits in Section 17 as existing implementation.
3. Produce a short audit report identifying what is already present, what is defective, and the exact source/test files it intends to modify.
4. Implement the remaining fixes directly in the repository using the AI Studio workflow.
5. Preserve existing working code and make small, targeted changes. No sweeping WebView rewrite and no duplicate permission, deep-link or manifest declarations.
6. Update tests alongside every behaviour change.
7. Run the relevant tests and build checks, and report actual results.
8. Do not claim Instagram, TikTok, Chrome handoff or device compatibility is fixed without the corresponding test evidence.

### Explicit no-duplicate instructions

- Do not re-add the Meta app schemes to `BrowserUrlHelper.kt`.
- Do not duplicate the Meta scheme declarations in `AndroidManifest.xml`.
- Do not add a second camera/microphone permission launcher or another unrelated pending permission state.
- Do not re-add the Meta deep-link unit test under a different name.
- Do not retain or reintroduce the hard-coded Chrome 131 fallback merely to satisfy an old test.
- Do not change unrelated app modules or remove previous browser fixes.

### First task for AI Studio

Before implementation, compare the current `main` branch with the four prior commits listed above. Then inspect the live source for the actual Instagram “meta” symptom. Confirm whether the word appears as the page title, visible page content, an error message or an intent/redirect result. Only after that diagnosis should AI Studio change the relevant code.

**The user wants the Markdown specification updated for AI Studio, not a manual code patch from ChatGPT.**
