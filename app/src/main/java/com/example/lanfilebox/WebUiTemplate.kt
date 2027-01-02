package com.example.lanfilebox

import android.os.Build
import com.example.BuildConfig
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule

object WebUiTemplate {
  fun buildPinGateHtml(errorMessage: String = "", accentHex: String? = AccentColorBus.accentHex.value): String {
    val safeErr = escapeHtml(errorMessage)
    val accentStyle = AccentColorEngine.buildWebUiAccentStyleBlock(accentHex)
    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<meta name="apple-mobile-web-app-title" content="LAN FileBox">
<link rel="apple-touch-icon" sizes="180x180" href="/apple-touch-icon.png">
<link rel="apple-touch-icon-precomposed" sizes="180x180" href="/apple-touch-icon-precomposed.png">
<title>Unlock LAN FileBox</title>
<style>
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    background-color: #0b1120;
    color: #f1f5f9;
    font-family: -apple-system, "Helvetica Neue", Helvetica, Arial, sans-serif;
    font-size: 14px;
  }
  .gate-wrap {
    max-width: 390px;
    margin: 42px auto;
    padding: 0 16px;
  }
  .gate-card {
    background-color: #111c2e;
    border: 1px solid #2b3b52;
    border-radius: 18px;
    padding: 20px;
    text-align: center;
  }
  .gate-title {
    font-size: 20px;
    font-weight: bold;
    color: #f8fafc;
    margin: 0 0 6px 0;
  }
  .gate-sub {
    font-size: 12px;
    color: #93a8c1;
    margin: 0 0 14px 0;
  }
  .pin-input {
    width: 100%;
    padding: 12px 14px;
    font-size: 22px;
    letter-spacing: 5px;
    text-align: center;
    background-color: #0b1119;
    border: 1px solid #2f435e;
    border-radius: 12px;
    color: #f8fafc;
    margin-bottom: 12px;
  }
  .pin-pad {
    width: 230px;
    margin: 0 auto 12px auto;
    border-collapse: separate;
    border-spacing: 8px;
  }
  .pad-btn {
    width: 60px;
    height: 52px;
    border-radius: 14px;
    background-color: #1c293a;
    border: 1px solid #2f435e;
    color: #f8fafc;
    font-size: 20px;
    font-weight: bold;
    cursor: pointer;
  }
  .unlock-btn {
    width: 100%;
    padding: 12px 16px;
    border-radius: 12px;
    border: 1px solid #38bdf8;
    background-color: #0284c7;
    color: #ffffff;
    font-size: 15px;
    font-weight: bold;
    cursor: pointer;
  }
  .gate-err {
    margin-top: 10px;
    font-size: 12px;
    color: #fda4af;
    min-height: 16px;
  }
  .gate-brand {
    margin-top: 14px;
    font-size: 11px;
    color: #7f94ad;
  }
</style>
$accentStyle
</head>
<body>
  <div class="gate-wrap">
    <div class="gate-card">
      <h1 class="gate-title">LAN FileBox Locked</h1>
      <p class="gate-sub">Enter host access PIN to open files, media &amp; controls.</p>
      <form id="pinGateForm" action="/api/auth/login" method="POST">
        <input type="password" id="pinInput" name="pin" class="pin-input" placeholder="••••" autocomplete="off">
        <table class="pin-pad">
          <tr>
            <td><button type="button" class="pad-btn" data-pin-ch="1">1</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="2">2</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="3">3</button></td>
          </tr>
          <tr>
            <td><button type="button" class="pad-btn" data-pin-ch="4">4</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="5">5</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="6">6</button></td>
          </tr>
          <tr>
            <td><button type="button" class="pad-btn" data-pin-ch="7">7</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="8">8</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="9">9</button></td>
          </tr>
          <tr>
            <td><button type="button" class="pad-btn" id="pinClearBtn">C</button></td>
            <td><button type="button" class="pad-btn" data-pin-ch="0">0</button></td>
            <td><button type="button" class="pad-btn" id="pinBackBtn">&larr;</button></td>
          </tr>
        </table>
        <button type="submit" class="unlock-btn" id="unlockBtn">Unlock</button>
      </form>
      <div class="gate-err" id="gateErr">$safeErr</div>
      <div class="gate-brand">LAN FileBox &bull; Created by ${DeveloperInfo.DEVELOPER_NAME}</div>
    </div>
  </div>
<script>
(function() {
  /* Strict ES5 only */
  function gEl(id) { return document.getElementById(id); }
  function submitPin(evt) {
    if (evt && evt.preventDefault) { evt.preventDefault(); }
    var pinVal = (gEl("pinInput").value || "").replace(/^\s+|\s+$/g, "");
    if (!pinVal) {
      gEl("gateErr").innerHTML = "Enter PIN code first.";
      return false;
    }
    var xhr = new XMLHttpRequest();
    xhr.open("POST", "/api/auth/login", true);
    xhr.setRequestHeader("Content-Type", "application/x-www-form-urlencoded");
    xhr.onreadystatechange = function() {
      if (xhr.readyState === 4) {
        if (xhr.status >= 200 && xhr.status < 300) {
          var backUrl = (window.location.pathname || "/") + (window.location.search || "") + (window.location.hash || "");
          window.location.href = backUrl || "/";
        } else {
          var msg = "Incorrect PIN code.";
          try {
            var parsed = JSON.parse(xhr.responseText);
            if (parsed && parsed.error) { msg = parsed.error; }
          } catch (e) {}
          gEl("gateErr").innerHTML = msg;
          gEl("pinInput").value = "";
        }
      }
    };
    xhr.send("pin=" + encodeURIComponent(pinVal));
    return false;
  }
  gEl("pinGateForm").onsubmit = submitPin;
  gEl("pinClearBtn").onclick = function() { gEl("pinInput").value = ""; gEl("gateErr").innerHTML = ""; };
  gEl("pinBackBtn").onclick = function() {
    var v = gEl("pinInput").value || "";
    if (v.length > 0) { gEl("pinInput").value = v.substring(0, v.length - 1); }
  };
  document.onclick = function(e) {
    e = e || window.event;
    var node = e.target || e.srcElement;
    while (node && node !== document) {
      if (node.getAttribute) {
        var ch = node.getAttribute("data-pin-ch");
        if (ch) {
          gEl("pinInput").value = (gEl("pinInput").value || "") + ch;
          return;
        }
      }
      node = node.parentNode;
    }
  };
})();
</script>
</body>
</html>""".trimIndent()
  }

  fun buildHtml(
    currentPath: String = "/",
    batteryPercent: Int = -1,
    isCharging: Boolean = false,
    usedText: String = "0 B",
    totalText: String = "0 B",
    freeText: String = "0 B",
    usedPercent: Int = 0,
    initialItemsJson: String = "[]",
    deviceModel: String = Build.MODEL.ifBlank { "Android Host" },
    pinLockEnabled: Boolean = false,
    geminiEnabled: Boolean = false,
    userRole: String = "admin",
    accentHex: String? = AccentColorBus.accentHex.value,
    proUnlocked: Boolean = true,
  ): String {
    val safePath = escapeJs(normalizePath(currentPath))
    val safeRole = escapeJs(if (userRole == "guest") "guest" else "admin")
    val accentStyle = AccentColorEngine.buildWebUiAccentStyleBlock(accentHex)
    val safeItemsJson = sanitizeJsonForScript(initialItemsJson)
    val safeModel = escapeHtml(deviceModel.ifBlank { "Android Host" })
    val batteryLabel =
      if (batteryPercent >= 0) {
        "$batteryPercent%${if (isCharging) " (Charging)" else ""}"
      } else {
        "N/A"
      }
    val batShort = if (batteryPercent >= 0) "$batteryPercent%" else "--%"
    val batSub = if (isCharging) "Charging" else "On battery"
    val clampedPct = usedPercent.coerceIn(0, 100)
    val clampedBat = batteryPercent.coerceIn(0, 100)
    val batDash = 100 - clampedBat
    val stoDash = 100 - clampedPct
    val assistantNavHtml =
      if (geminiEnabled) {
        """
      <div class="nav-item" id="tabAssistantNavItem">
        <button type="button" class="nav-btn" id="tabAssistantBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9L12 3z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg></span><span class="nav-lbl">Assistant</span>
        </button>
      </div>"""
      } else {
        ""
      }
    val assistantPanelHtml =
      if (geminiEnabled) {
        """
    <!-- TAB 7: ASSISTANT (Optional Firebase AI Logic Gemini Assistant) -->
    <div id="tabAssistantPanel" style="display:none;">
      <div class="card">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Gemini AI Assistant</span>
            <span class="tier-badge tier-std">STANDARD</span>
            <span class="player-badge" id="aiStatusBadge">READY</span>
          </div>
          <div class="player-head-right">
            <div class="ai-subtab-bar">
              <button type="button" class="ai-subtab-btn active" id="aiSubChatBtn">Chat</button>
              <button type="button" class="ai-subtab-btn" id="aiSubActionsBtn">Actions</button>
            </div>
          </div>
        </div>
        <div id="aiInitBanner" class="ai-confirm-card" style="display:none;margin-bottom:8px;"></div>

        <div id="aiSubChatPanel">
          <div class="util-note" style="margin-bottom:8px;">
            Free-form conversational Gemini chat via host-side Firebase AI Logic (no API key in browser). Messages in this sub-tab never modify files or trigger device actions.
            <span style="float:right;">
              <button type="button" class="btn btn-sm btn-slate" id="aiNewChatBtn" style="margin:0;">New Chat</button>
            </span>
            <span style="display:block;clear:both;"></span>
          </div>
          <div class="ai-chat-box" id="aiPureChatLog">
            <div class="ai-msg ai-msg-bot">Ask me anything — brainstorm ideas, draft text, explain code, summarize notes, or plan your workflow. Switch to Actions when you want me to control the phone or manage files.</div>
          </div>
          <table class="form-table" style="margin-top:10px;">
            <tr>
              <td>
                <input type="text" id="aiPureChatInput" class="txt-input" placeholder="Chat with Gemini...">
              </td>
              <td class="act-cell" style="padding-left:6px;white-space:nowrap;">
                <button type="button" class="btn btn-sm btn-green" id="aiPureChatSendBtn" style="margin-bottom:0;">Send</button>
              </td>
            </tr>
          </table>
        </div>

        <div id="aiSubActionsPanel" style="display:none;">
          <div class="util-note" style="margin-bottom:8px;">
            Device-aware assistant powered by Firebase AI Logic. Destructive actions (delete, move, notification replies) always require explicit confirmation before running.
            <span style="float:right;">
              <button type="button" class="btn btn-sm btn-slate" id="aiClearBtn" style="margin:0;">Clear Log</button>
            </span>
            <span style="display:block;clear:both;"></span>
          </div>
          <div class="ai-quick-bar" id="aiQuickChipsBar">
            <button type="button" class="ai-quick-chip" data-ai-quick="Check battery and storage status">Battery &amp; Storage</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="List mounted storage drives and free space">List Drives</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="List files in the current folder">List Current Folder</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="Turn flashlight on">Flashlight On</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="Turn flashlight off">Flashlight Off</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="Set media volume to 50%">Volume 50%</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="Set screen brightness to 60%">Brightness 60%</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="List installed apps">List Apps</button>
            <button type="button" class="ai-quick-chip" data-ai-quick="Ring my phone to help find it">Ring Phone</button>
          </div>
          <div class="ai-chat-box" id="aiChatLog">
            <div class="ai-msg ai-msg-bot">Ask me to check battery/storage, list OTG/SD drives, find/move/summarize files, inspect images, list or launch apps, control flashlight, volume, brightness, ringer, alerts, clipboard, speech, or Accessibility.</div>
          </div>
          <div class="ai-confirm-card" id="aiConfirmBox" style="display:none;">
            <div class="ai-confirm-title">Confirmation Required</div>
            <div class="ai-confirm-text" id="aiConfirmText"></div>
            <div style="margin-top:8px;">
              <button type="button" class="btn btn-sm btn-red" id="aiConfirmYesBtn">Confirm Action</button>
              <button type="button" class="btn btn-sm btn-slate" id="aiConfirmNoBtn">Cancel</button>
            </div>
          </div>
          <table class="form-table" style="margin-top:10px;">
            <tr>
              <td>
                <input type="text" id="aiPromptInput" class="txt-input" placeholder="e.g. List drives, move report.pdf to /Docs, turn flashlight on...">
              </td>
              <td class="act-cell" style="padding-left:6px;white-space:nowrap;">
                <button type="button" class="btn btn-sm btn-green" id="aiSendBtn" style="margin-bottom:0;">Run</button>
              </td>
            </tr>
          </table>
        </div>
      </div>
    </div>"""
      } else {
        ""
      }

    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<meta name="apple-mobile-web-app-title" content="LAN FileBox">
<link rel="apple-touch-icon" sizes="180x180" href="/apple-touch-icon.png">
<link rel="apple-touch-icon-precomposed" sizes="180x180" href="/apple-touch-icon-precomposed.png">
<title>LAN FileBox</title>
<style>
  /* Strict iPad 2 / iOS 9.3.5 Safari CSS: no CSS Grid, no CSS custom properties */
  * {
    box-sizing: border-box;
    -webkit-tap-highlight-color: rgba(56, 189, 248, 0.22);
  }
  html, body {
    margin: 0;
    padding: 0;
    background-color: #0b1120;
    color: #f1f5f9;
    font-family: -apple-system, "Helvetica Neue", Helvetica, Arial, sans-serif;
    font-size: 14px;
    line-height: 1.45;
    -webkit-font-smoothing: antialiased;
  }
  a {
    color: #38bdf8;
    text-decoration: none;
  }
  /* Minimalist Top Header + Segmented Navigation */
  .topbar {
    background-color: #0f1827;
    border-bottom: 1px solid #243449;
    padding: 14px 16px 12px 16px;
  }
  .topbar-inner {
    max-width: 1080px;
    margin: 0 auto;
  }
  .topbar-table {
    display: table;
    width: 100%;
  }
  .topbar-left {
    display: table-cell;
    vertical-align: middle;
  }
  .topbar-right {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
  }
  .brand-lockup {
    display: inline-block;
    vertical-align: middle;
  }
  .brand-logo {
    display: inline-block;
    width: 38px;
    height: 38px;
    vertical-align: middle;
    margin-right: 11px;
    background-color: #0d1622;
    border: 1px solid #2a415d;
    border-radius: 12px;
    padding: 6px;
  }
  .brand-text-group {
    display: inline-block;
    vertical-align: middle;
  }
  .brand-title {
    font-size: 21px;
    font-weight: bold;
    color: #f8fafc;
    letter-spacing: -0.3px;
    display: inline-block;
    vertical-align: middle;
  }
  .brand-credit {
    display: inline-block;
    background-color: #152538;
    border: 1px solid #2a4766;
    color: #7dd3fc;
    font-size: 11px;
    font-weight: bold;
    padding: 2px 9px;
    border-radius: 999px;
    margin-left: 8px;
    vertical-align: middle;
  }
  .version-pill {
    display: inline-block;
    background-color: #102a24;
    border: 1px solid #10b981;
    color: #6ee7b7;
    font-size: 10px;
    font-weight: bold;
    font-family: "Courier New", Courier, monospace;
    padding: 2px 8px;
    border-radius: 999px;
    margin-left: 6px;
    vertical-align: middle;
    letter-spacing: 0.3px;
  }
  .hero-console-lbl {
    font-size: 10px;
    font-weight: bold;
    color: #38bdf8;
    letter-spacing: 0.9px;
    text-transform: uppercase;
  }
  .brand-sub {
    display: block;
    font-size: 12px;
    color: #94a3b8;
    margin-top: 2px;
    word-break: break-all;
  }
  /* Pill Navigation Bar (Overview / Files / Controls) */
  .nav-shell {
    max-width: 1080px;
    margin: 12px auto 0 auto;
    padding: 0 14px;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
  }
  .nav-bar {
    background-color: #141d29;
    border: 1px solid #253345;
    border-radius: 16px;
    padding: 5px;
    display: table;
    width: 100%;
    table-layout: fixed;
    box-sizing: border-box;
  }
  .nav-item {
    display: table-cell;
    text-align: center;
    vertical-align: middle;
  }
  .nav-btn {
    display: block;
    width: 100%;
    background: transparent;
    border: none;
    border-radius: 12px;
    color: #8ea3bc;
    font-size: 12px;
    font-weight: bold;
    padding: 9px 4px;
    cursor: pointer;
    font-family: inherit;
    white-space: nowrap;
  }
  .nav-btn:hover {
    color: #e6edf5;
    background-color: #1a2636;
  }
  .nav-btn.active {
    background-color: #0e3854;
    color: #7dd3fc;
    box-shadow: inset 0 0 0 1px #1d6b9a;
  }
  /* Main Container */
  .wrap {
    max-width: 1080px;
    margin: 14px auto 0 auto;
    padding: 0 14px 36px 14px;
  }
  .sec-heading {
    font-size: 13px;
    font-weight: bold;
    color: #7dd3fc;
    letter-spacing: 0.4px;
    margin: 14px 4px 8px 4px;
  }
  .sec-sub {
    font-size: 12px;
    color: #7f94ad;
    margin: -4px 4px 8px 4px;
  }
  .card {
    background-color: #151e29;
    border: 1px solid #253345;
    border-radius: 18px;
    padding: 15px 16px;
    margin-bottom: 14px;
    box-shadow: 0 3px 12px rgba(0, 0, 0, 0.24);
  }
  .section-head {
    margin-bottom: 10px;
    padding-bottom: 8px;
    border-bottom: 1px solid #212e3f;
  }
  .card-title {
    font-size: 12px;
    font-weight: bold;
    color: #9fb3ca;
    margin: 0;
    text-transform: uppercase;
    letter-spacing: 0.7px;
    display: inline-block;
    vertical-align: middle;
  }
  .section-hint {
    font-size: 12px;
    color: #778ca6;
    margin-left: 8px;
    vertical-align: middle;
  }
  /* Hero Card (Overview Top Surface) */
  .hero-card {
    background-color: #111c2e;
    background-image: -webkit-linear-gradient(135deg, #162840 0%, #111c2e 100%);
    background-image: linear-gradient(135deg, #162840 0%, #111c2e 100%);
    border: 1px solid #2b3b52;
    border-radius: 22px;
    padding: 16px;
    margin-bottom: 14px;
    box-shadow: 0 6px 20px rgba(0, 0, 0, 0.36);
  }
  .hero-row-table {
    display: table;
    width: 100%;
    margin-bottom: 12px;
  }
  .hero-left {
    display: table-cell;
    vertical-align: middle;
  }
  .hero-right {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
  }
  .status-pill {
    display: inline-block;
    background-color: #103223;
    border: 1px solid #1e6c45;
    color: #6ee7b7;
    font-size: 12px;
    font-weight: bold;
    padding: 4px 11px;
    border-radius: 999px;
    vertical-align: middle;
  }
  .status-dot {
    display: inline-block;
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background-color: #22c55e;
    margin-right: 6px;
    vertical-align: middle;
  }
  .hero-model {
    font-size: 12px;
    color: #93a8c1;
    font-weight: bold;
  }
  .hero-svc-title {
    font-size: 17px;
    font-weight: bold;
    color: #f8fafc;
  }
  .hero-svc-sub {
    font-size: 12px;
    color: #8ea3bc;
    margin-top: 2px;
  }
  .hero-well {
    background-color: #0e151f;
    border: 1px solid #233348;
    border-radius: 15px;
    overflow: hidden;
  }
  .hero-well-top {
    padding: 12px 14px;
    display: table;
    width: 100%;
  }
  .hero-well-info {
    display: table-cell;
    vertical-align: middle;
  }
  .hero-well-act {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
    white-space: nowrap;
  }
  .hero-well-label {
    font-size: 11px;
    color: #8ea3bc;
    margin-bottom: 3px;
  }
  .hero-well-path {
    font-size: 14px;
    font-weight: bold;
    color: #7dd3fc;
    word-break: break-all;
  }
  .hero-chips-row {
    margin-top: 7px;
    line-height: 1.8;
  }
  .stat-chip {
    display: inline-block;
    background-color: #141f2d;
    border: 1px solid #29384d;
    color: #dbe6f2;
    font-size: 11px;
    padding: 3px 9px;
    border-radius: 999px;
    margin-right: 5px;
    margin-bottom: 3px;
    vertical-align: middle;
  }
  .bar-track {
    display: inline-block;
    width: 68px;
    height: 7px;
    background-color: #243245;
    border-radius: 4px;
    overflow: hidden;
    vertical-align: middle;
    margin-left: 6px;
  }
  .bar-fill {
    display: block;
    height: 7px;
    background-color: #22c55e;
    background-image: -webkit-linear-gradient(left, #16a34a 0%, #38bdf8 100%);
    background-image: linear-gradient(to right, #16a34a 0%, #38bdf8 100%);
  }
  .hero-well-footer {
    border-top: 1px solid #1e2c3e;
    display: table;
    width: 100%;
    table-layout: fixed;
  }
  .hero-foot-cell {
    display: table-cell;
    text-align: center;
    border-right: 1px solid #1e2c3e;
  }
  .hero-foot-cell:last-child {
    border-right: none;
  }
  .hero-foot-btn {
    display: block;
    width: 100%;
    background: transparent;
    border: none;
    color: #7dd3fc;
    font-size: 12px;
    font-weight: bold;
    padding: 10px 8px;
    cursor: pointer;
    font-family: inherit;
    text-decoration: none;
  }
  .hero-foot-btn:hover {
    background-color: #162231;
  }
  /* Responsive Multi-Column Vitals & Quick Actions Grid (iPad 2 Safari safe float layout) */
  .two-col-grid {
    margin: 0;
    overflow: hidden;
    zoom: 1;
  }
  .two-col-grid:after {
    content: "";
    display: table;
    clear: both;
  }
  .vital-tile {
    display: block;
    float: left;
    width: 48.8%;
    margin: 0 0 10px 0;
    min-height: 102px;
    background-color: #151e29;
    border: 1px solid #253345;
    border-radius: 18px;
    padding: 13px 14px;
    font-size: 13px;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.20);
  }
  .vital-head {
    display: table;
    width: 100%;
    margin-bottom: 8px;
  }
  .vital-ring-cell {
    display: table-cell;
    width: 40px;
    vertical-align: middle;
  }
  .vital-label-cell {
    display: table-cell;
    vertical-align: middle;
    font-size: 12px;
    font-weight: bold;
    color: #93a8c1;
  }
  .ring-wrap {
    position: relative;
    width: 34px;
    height: 34px;
  }
  .vital-val {
    font-size: 20px;
    font-weight: bold;
    color: #f8fafc;
    line-height: 1.2;
    margin-bottom: 2px;
  }
  .vital-sub {
    font-size: 12px;
    color: #8ea3bc;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  /* Services Stacked Rows */
  .svc-row {
    background-color: #151e29;
    border: 1px solid #253345;
    border-radius: 18px;
    padding: 12px 14px;
    margin-bottom: 9px;
    display: table;
    width: 100%;
    cursor: pointer;
  }
  .svc-row:hover {
    border-color: #38bdf8;
    background-color: #182331;
  }
  .svc-icon-cell {
    display: table-cell;
    width: 48px;
    vertical-align: middle;
  }
  .svc-badge {
    display: inline-block;
    width: 38px;
    height: 38px;
    border-radius: 50%;
    background-color: #13283d;
    border: 1px solid #254b6e;
    text-align: center;
    padding-top: 8px;
  }
  .svc-info-cell {
    display: table-cell;
    vertical-align: middle;
  }
  .svc-title {
    font-size: 14px;
    font-weight: bold;
    color: #f1f5f9;
  }
  .svc-sub {
    font-size: 12px;
    color: #8ea3bc;
    margin-top: 1px;
  }
  .svc-right-cell {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
    white-space: nowrap;
    padding-left: 8px;
  }
  /* Quick Action Tiles & Tools Tiles */
  .action-tile {
    -webkit-appearance: none;
    appearance: none;
    display: block;
    float: left;
    width: 48.8%;
    margin: 0 0 10px 0;
    min-height: 112px;
    background-color: #151e29;
    border: 1px solid #253345;
    border-radius: 18px;
    padding: 14px;
    font-size: 13px;
    font-family: inherit;
    cursor: pointer;
    text-align: left;
    color: #e6edf5;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.20);
  }
  .two-col-grid > .vital-tile:nth-child(2n),
  .two-col-grid > .action-tile:nth-child(2n) {
    float: right;
    clear: none;
  }
  .two-col-grid > .vital-tile:nth-child(2n+1),
  .two-col-grid > .action-tile:nth-child(2n+1) {
    float: left;
    clear: left;
  }
  .action-tile:hover {
    border-color: #38bdf8;
    background-color: #182331;
  }
  .action-tile-title {
    font-size: 14px;
    font-weight: bold;
    color: #f8fafc;
    margin-top: 9px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .action-tile-sub {
    font-size: 12px;
    color: #8ea3bc;
    margin-top: 2px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .toggle-pill-card {
    background-color: #151e29;
    border: 1px solid #253345;
    border-radius: 18px;
    padding: 12px 14px;
    margin-bottom: 14px;
    display: table;
    width: 100%;
  }
  /* Buttons */
  .btn {
    display: inline-block;
    background-color: #0284c7;
    background-image: -webkit-linear-gradient(top, #0ea5e9 0%, #0284c7 100%);
    background-image: linear-gradient(to bottom, #0ea5e9 0%, #0284c7 100%);
    color: #ffffff;
    border: 1px solid #0369a1;
    border-radius: 999px;
    padding: 8px 14px;
    font-size: 13px;
    font-weight: bold;
    text-decoration: none;
    cursor: pointer;
    margin-right: 5px;
    margin-bottom: 4px;
    vertical-align: middle;
    line-height: 1.2;
  }
  .btn:hover {
    background-color: #0369a1;
  }
  .btn:active {
    background-color: #075985;
    background-image: none;
  }
  .btn-sm {
    padding: 6px 11px;
    font-size: 12px;
  }
  .btn-slate {
    background-color: #202d3d;
    background-image: -webkit-linear-gradient(top, #27374b 0%, #1d2938 100%);
    background-image: linear-gradient(to bottom, #27374b 0%, #1d2938 100%);
    border-color: #34475f;
    color: #e2e8f0;
  }
  .btn-slate:hover {
    background-color: #2a3b50;
  }
  .btn-green {
    background-color: #16a34a;
    background-image: -webkit-linear-gradient(top, #22c55e 0%, #15803d 100%);
    background-image: linear-gradient(to bottom, #22c55e 0%, #15803d 100%);
    border-color: #166534;
    color: #ffffff;
  }
  .btn-amber {
    background-color: #d97706;
    background-image: -webkit-linear-gradient(top, #f59e0b 0%, #b45309 100%);
    background-image: linear-gradient(to bottom, #f59e0b 0%, #b45309 100%);
    border-color: #92400e;
    color: #ffffff;
  }
  .btn-red {
    background-color: #dc2626;
    background-image: -webkit-linear-gradient(top, #ef4444 0%, #b91c1c 100%);
    background-image: linear-gradient(to bottom, #ef4444 0%, #b91c1c 100%);
    border-color: #991b1b;
    color: #ffffff;
  }
  .btn-active {
    background-color: #0369a1;
    background-image: -webkit-linear-gradient(top, #0284c7 0%, #0369a1 100%);
    background-image: linear-gradient(to bottom, #0284c7 0%, #0369a1 100%);
    border-color: #38bdf8;
    color: #ffffff;
  }
  /* Host Device Audio Console */
  .player-card {
    background-color: #141d29;
    background-image: -webkit-linear-gradient(top, #182332 0%, #131b26 100%);
    background-image: linear-gradient(to bottom, #182332 0%, #131b26 100%);
    border: 1px solid #2b3f57;
    border-top: 2px solid #38bdf8;
    border-radius: 18px;
    padding: 15px 16px;
    margin-bottom: 14px;
    box-shadow: 0 4px 14px rgba(0, 0, 0, 0.3);
  }
  .player-head-table {
    display: table;
    width: 100%;
    margin-bottom: 10px;
  }
  .player-head-left {
    display: table-cell;
    vertical-align: middle;
  }
  .player-head-right {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
  }
  .player-badge {
    display: inline-block;
    background-color: #1e293b;
    border: 1px solid #334155;
    color: #94a3b8;
    font-size: 11px;
    font-weight: bold;
    letter-spacing: 0.4px;
    padding: 3px 9px;
    border-radius: 999px;
    margin-left: 6px;
    vertical-align: middle;
  }
  .player-badge.playing {
    background-color: #134e2a;
    border-color: #22c55e;
    color: #bbf7d0;
  }
  .player-badge.paused {
    background-color: #78350f;
    border-color: #f59e0b;
    color: #fde68a;
  }
  .player-badge.alerting {
    background-color: #7f1d1d;
    border-color: #ef4444;
    color: #fecaca;
  }
  .vol-group {
    display: inline-block;
    background-color: #0e141d;
    border: 1px solid #263549;
    border-radius: 999px;
    padding: 3px 5px;
    vertical-align: middle;
  }
  .vol-label {
    font-size: 12px;
    font-weight: bold;
    color: #cbd5e1;
    padding: 0 6px;
    vertical-align: middle;
  }
  .vol-group .btn {
    margin: 0 2px;
    padding: 4px 9px;
    font-size: 12px;
  }
  .player-well {
    background-color: #0d131c;
    border: 1px solid #223044;
    border-radius: 14px;
    padding: 12px 14px;
    margin-bottom: 12px;
  }
  .player-info-table {
    display: table;
    width: 100%;
    margin-bottom: 8px;
  }
  .player-track-cell {
    display: table-cell;
    vertical-align: middle;
  }
  .player-time-cell {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
    white-space: nowrap;
    padding-left: 12px;
  }
  .player-track-name {
    font-size: 15px;
    font-weight: bold;
    color: #f8fafc;
    word-break: break-word;
  }
  .player-time {
    font-family: "Courier New", Courier, monospace;
    font-size: 13px;
    font-weight: bold;
    color: #bae6fd;
  }
  .audio-prog-track {
    width: 100%;
    height: 11px;
    background-color: #1f2b3c;
    border: 1px solid #2c3c52;
    border-radius: 6px;
    overflow: hidden;
    cursor: pointer;
  }
  .audio-prog-fill {
    width: 0%;
    height: 100%;
    background-color: #22c55e;
    background-image: -webkit-linear-gradient(left, #16a34a 0%, #38bdf8 100%);
    background-image: linear-gradient(to right, #16a34a 0%, #38bdf8 100%);
  }
  .player-controls {
    line-height: 2.2;
  }
  .ctrl-divider {
    display: inline-block;
    width: 1px;
    height: 20px;
    background-color: #2a394e;
    margin: 0 7px 0 3px;
    vertical-align: middle;
  }
  .queue-drawer {
    display: none;
    margin-top: 10px;
    background-color: #0d131c;
    border: 1px solid #243347;
    border-radius: 12px;
    max-height: 210px;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
  }
  .queue-row {
    display: block;
    padding: 8px 12px;
    border-bottom: 1px solid #1b2636;
    color: #cbd5e1;
    font-size: 13px;
    cursor: pointer;
  }
  .queue-row:hover {
    background-color: #182332;
  }
  .queue-row.current {
    background-color: #133148;
    color: #7dd3fc;
    font-weight: bold;
  }
  .queue-empty {
    padding: 14px;
    color: #a3b5cc;
    font-size: 12px;
    text-align: center;
  }
  /* Host Utilities Deck */
  .util-card {
    background-color: #111c2e;
    border: 1px solid #2b3b52;
    border-radius: 18px;
    padding: 14px 16px;
    margin-bottom: 14px;
    box-shadow: 0 3px 12px rgba(0, 0, 0, 0.28);
  }
  .util-body {
    margin-top: 10px;
  }
  .util-well {
    background-color: #0b1120;
    border: 1px solid #243449;
    border-radius: 13px;
    padding: 11px 12px;
    margin-bottom: 10px;
  }
  .util-well:last-child {
    margin-bottom: 0;
  }
  .util-label {
    font-size: 11px;
    font-weight: bold;
    color: #8fa3bc;
    text-transform: uppercase;
    letter-spacing: 0.6px;
    margin-bottom: 7px;
  }
  .util-note {
    font-size: 11px;
    color: #7c92ad;
    margin-top: 5px;
    word-break: break-word;
  }
  .select-input {
    background-color: #0c121a;
    color: #f1f5f9;
    border: 1px solid #2f4056;
    border-radius: 10px;
    padding: 6px 9px;
    font-size: 12px;
    vertical-align: middle;
    margin-right: 5px;
    margin-bottom: 4px;
  }
  /* Two-Column Control Split (Safe Table Layout for iPad 2 Safari) */
  .split-grid {
    display: table;
    width: 100%;
    table-layout: fixed;
    border-collapse: separate;
    border-spacing: 0;
    margin-bottom: 14px;
  }
  .split-col-main {
    display: table-cell;
    width: 58%;
    vertical-align: top;
    padding-right: 7px;
  }
  .split-col-side {
    display: table-cell;
    width: 42%;
    vertical-align: top;
    padding-left: 7px;
  }
  .split-col-main .card,
  .split-col-side .card {
    margin-bottom: 0;
    height: 100%;
  }
  .util-split {
    margin-bottom: 0;
  }
  .util-col-left {
    display: table-cell;
    width: 48%;
    vertical-align: top;
    padding-right: 6px;
  }
  .util-col-right {
    display: table-cell;
    width: 52%;
    vertical-align: top;
    padding-left: 6px;
  }
  /* Breadcrumbs & Search */
  .crumbs {
    background-color: #0e141d;
    border: 1px solid #222f42;
    border-radius: 12px;
    padding: 8px 10px;
    margin-bottom: 10px;
    word-wrap: break-word;
    line-height: 1.9;
  }
  .crumb-link {
    display: inline-block;
    background-color: #1a2636;
    border: 1px solid #2a3b52;
    color: #7dd3fc;
    font-size: 12px;
    font-weight: bold;
    padding: 2px 9px;
    border-radius: 999px;
    vertical-align: middle;
  }
  .crumb-link:hover {
    background-color: #223349;
  }
  .crumb-sep {
    color: #64748b;
    margin: 0 5px;
    font-weight: bold;
    vertical-align: middle;
  }
  .crumb-tag {
    display: inline-block;
    background-color: #1e3a5f;
    border: 1px solid #2f5a8f;
    color: #bae6fd;
    font-size: 12px;
    font-weight: bold;
    padding: 2px 9px;
    border-radius: 999px;
    margin-left: 8px;
    vertical-align: middle;
  }
  .form-table {
    width: 100%;
    border-collapse: collapse;
    margin-bottom: 6px;
  }
  .form-table:last-child {
    margin-bottom: 0;
  }
  .form-table td {
    padding: 2px;
    vertical-align: middle;
  }
  .txt-input {
    width: 100%;
    background-color: #0c121a;
    color: #f1f5f9;
    border: 1px solid #2f4056;
    border-radius: 10px;
    padding: 8px 11px;
    font-size: 14px;
    font-family: inherit;
  }
  .txt-input:focus {
    outline: none;
    border-color: #38bdf8;
  }
  textarea.txt-input {
    resize: vertical;
    min-height: 54px;
  }
  /* Upload Well */
  .upload-well {
    background-color: #0e141d;
    border: 1px dashed #334761;
    border-radius: 12px;
    padding: 10px 11px;
  }
  .upload-well.drag-over {
    border-color: #2dd4bf;
    background-color: #13222f;
  }
  .file-input {
    color: #cbd5e1;
    font-size: 13px;
    max-width: 100%;
    margin-right: 8px;
    margin-bottom: 6px;
    vertical-align: middle;
  }
  .upload-prog-box {
    display: none;
    margin-top: 9px;
  }
  .upload-prog-bg {
    width: 100%;
    height: 10px;
    background-color: #212d3d;
    border-radius: 5px;
    overflow: hidden;
  }
  .upload-prog-fill {
    width: 0%;
    height: 10px;
    background-color: #38bdf8;
  }
  .status-line {
    margin-top: 9px;
    padding: 7px 10px;
    background-color: #101824;
    border: 1px solid #223044;
    border-radius: 10px;
    font-size: 12px;
    color: #93c5fd;
    min-height: 30px;
  }
  /* File Explorer Table */
  .table-card {
    padding: 0;
    overflow: hidden;
  }
  .explorer-head {
    padding: 12px 16px;
    background-color: #182230;
    border-bottom: 1px solid #263549;
  }
  .explorer-head-table {
    display: table;
    width: 100%;
  }
  .explorer-head-left {
    display: table-cell;
    vertical-align: middle;
  }
  .explorer-head-right {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
  }
  .count-pill {
    display: inline-block;
    background-color: #0f1722;
    border: 1px solid #2b3c52;
    color: #9fb3ca;
    font-size: 11px;
    font-weight: bold;
    padding: 2px 9px;
    border-radius: 999px;
    margin-left: 8px;
    vertical-align: middle;
  }
  .table-scroll {
    width: 100%;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
  }
  .data-table {
    width: 100%;
    border-collapse: collapse;
  }
  .data-table th {
    background-color: #121a24;
    color: #a8bdd6;
    font-size: 11px;
    font-weight: bold;
    text-transform: uppercase;
    letter-spacing: 0.6px;
    text-align: left;
    padding: 10px 14px;
    border-bottom: 1px solid #27364a;
  }
  .data-table td {
    padding: 10px 14px;
    border-bottom: 1px solid #1f2b3b;
    vertical-align: middle;
    word-break: break-word;
  }
  .data-table tr:nth-child(even) td {
    background-color: #121a24;
  }
  .data-table tr:hover td {
    background-color: #1a2534;
  }
  .dir-link {
    color: #7dd3fc;
    font-weight: bold;
    text-decoration: none;
  }
  .dir-link:hover {
    color: #bae6fd;
    text-decoration: underline;
  }
  .file-name-text {
    color: #edf2f7;
    font-weight: 500;
  }
  .meta-cell {
    color: #a5bad2;
    font-size: 12px;
    white-space: nowrap;
  }
  .act-cell {
    white-space: nowrap;
    text-align: right;
  }
  .data-table th.act-cell {
    text-align: right;
  }
  .empty-cell {
    text-align: center;
    color: #a5bad2;
    padding: 28px 16px;
    font-size: 14px;
  }
  .empty-state-box {
    max-width: 420px;
    margin: 6px auto;
    padding: 18px 16px;
    border-radius: 12px;
    background-color: #131d2b;
    border: 1px solid #2b3e56;
    text-align: center;
  }
  .error-state-box {
    max-width: 440px;
    margin: 6px auto;
    padding: 18px 16px;
    border-radius: 12px;
    background-color: #36131b;
    border: 1px solid #7f293c;
    text-align: center;
  }
  .empty-state-title {
    color: #eef4fb;
    font-size: 14px;
    font-weight: bold;
    margin-bottom: 6px;
  }
  .empty-state-hint {
    color: #a5bad2;
    font-size: 12px;
    margin-bottom: 12px;
    line-height: 1.45;
  }
  .error-state-box .empty-state-title {
    color: #fecdd3;
  }
  .error-state-box .empty-state-hint {
    color: #fda4af;
  }
  /* List Thumbnail & SVG File Icons */
  .name-cell-wrap {
    display: table;
    width: 100%;
  }
  .name-thumb-cell {
    display: table-cell;
    width: 44px;
    vertical-align: middle;
    padding-right: 10px;
  }
  .name-text-cell {
    display: table-cell;
    vertical-align: middle;
  }
  .thumb-box-sm {
    position: relative;
    width: 40px;
    height: 40px;
    border-radius: 10px;
    background-color: #0d1520;
    border: 1px solid #26364b;
    overflow: hidden;
    text-align: center;
  }
  .thumb-svg-sm {
    display: block;
    width: 40px;
    height: 40px;
    padding: 8px;
  }
  .thumb-img-sm {
    display: none;
    position: absolute;
    top: 0;
    left: 0;
    width: 40px;
    height: 40px;
    object-fit: cover;
  }
  /* Grid Gallery Layout (iPad 2 Safari safe float cards, no CSS Grid) */
  .grid-wrap {
    display: none;
    padding: 14px 12px 6px 12px;
    overflow: hidden;
    zoom: 1;
  }
  .grid-wrap:after {
    content: "";
    display: table;
    clear: both;
  }
  .grid-card {
    display: block;
    float: left;
    width: 23.65%;
    margin: 0 1.8% 12px 0;
    background-color: #101722;
    border: 1px solid #263549;
    border-radius: 14px;
    overflow: hidden;
    font-size: 13px;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.25);
  }
  .grid-wrap > .grid-card:nth-child(4n) {
    margin-right: 0;
  }
  .grid-wrap > .grid-card:nth-child(4n+1) {
    clear: left;
  }
  .grid-card:hover {
    border-color: #38bdf8;
  }
  .grid-media {
    position: relative;
    display: block;
    width: 100%;
    height: 124px;
    background-color: #090e15;
    border-bottom: 1px solid #1f2d3f;
    text-align: center;
    overflow: hidden;
    cursor: pointer;
  }
  .grid-svg-box {
    display: block;
    width: 56px;
    height: 56px;
    margin: 34px auto 0 auto;
  }
  .grid-thumb-img {
    display: none;
    width: 100%;
    height: 124px;
    object-fit: cover;
  }
  .grid-kind-tag {
    position: absolute;
    top: 7px;
    right: 7px;
    background-color: rgba(11, 16, 24, 0.85);
    border: 1px solid #324660;
    color: #cbd5e1;
    font-size: 10px;
    font-weight: bold;
    padding: 2px 6px;
    border-radius: 6px;
  }
  .grid-chk-wrap {
    position: absolute;
    top: 6px;
    left: 6px;
    background-color: rgba(11, 16, 24, 0.88);
    border: 1px solid #324660;
    border-radius: 7px;
    padding: 4px 6px;
    z-index: 4;
    cursor: pointer;
  }
  .batch-bar {
    background-color: #101925;
    border: 1px solid #263952;
    border-radius: 12px;
    padding: 8px 10px;
    margin: 0 0 10px 0;
  }
  .batch-bar .btn {
    margin-bottom: 3px;
  }
  .batch-count-pill {
    display: inline-block;
    background-color: #162538;
    border: 1px solid #2c435f;
    color: #7dd3fc;
    border-radius: 999px;
    font-size: 11px;
    font-weight: bold;
    padding: 3px 9px;
    margin: 0 8px 3px 4px;
    vertical-align: middle;
  }
  .batch-chk-cell {
    width: 34px;
    text-align: center;
    vertical-align: middle;
  }
  .batch-chk {
    width: 18px;
    height: 18px;
    vertical-align: middle;
    cursor: pointer;
  }
  .btn.disabled-btn {
    opacity: 0.45;
  }
  .grid-body {
    padding: 9px 10px 10px 10px;
  }
  .grid-title {
    font-size: 13px;
    font-weight: bold;
    color: #e6edf5;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    margin-bottom: 3px;
  }
  .grid-title a {
    color: #7dd3fc;
  }
  .grid-meta {
    font-size: 11px;
    color: #8ea3bc;
    margin-bottom: 8px;
  }
  .grid-actions {
    line-height: 1.7;
  }
  .grid-actions .btn {
    padding: 4px 8px;
    font-size: 11px;
    margin-right: 4px;
    margin-bottom: 4px;
  }
  /* System Telemetry & Live Request Log */
  .tele-grid-row {
    margin: 0;
    overflow: hidden;
    zoom: 1;
  }
  .tele-grid-row:after {
    content: "";
    display: table;
    clear: both;
  }
  .tele-box {
    display: block;
    float: left;
    width: 23.65%;
    margin: 0 1.8% 8px 0;
    min-height: 78px;
    background-color: #0e141d;
    border: 1px solid #223044;
    border-radius: 12px;
    padding: 9px 11px;
    font-size: 12px;
  }
  .tele-grid-row > .tele-box:nth-child(4n) {
    margin-right: 0;
  }
  .tele-grid-row > .tele-box:nth-child(4n+1) {
    clear: left;
  }
  .tele-val {
    font-size: 14px;
    font-weight: bold;
    color: #f8fafc;
    margin-bottom: 3px;
  }
  .tele-sub {
    font-size: 11px;
    color: #8ea3bc;
    word-break: break-word;
  }
  .wifi-bars {
    display: inline-block;
    vertical-align: middle;
    margin-left: 6px;
  }
  .wifi-b {
    display: inline-block;
    width: 4px;
    margin-right: 2px;
    background-color: #263549;
    vertical-align: bottom;
    border-radius: 1px;
  }
  .wifi-b.on {
    background-color: #22c55e;
  }
  .req-log-box {
    background-color: #090e15;
    border: 1px solid #1f2d3f;
    border-radius: 10px;
    padding: 8px 10px;
    max-height: 165px;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
    font-family: "Courier New", Courier, monospace;
    font-size: 11px;
    color: #cbd5e1;
  }
  .req-row {
    padding: 3px 0;
    border-bottom: 1px solid #141e2b;
    word-break: break-all;
  }
  .req-row:last-child {
    border-bottom: none;
  }
  .stream-row {
    display: table;
    width: 100%;
    margin-bottom: 6px;
  }
  .stream-name {
    display: table-cell;
    width: 62px;
    font-size: 12px;
    font-weight: bold;
    color: #cbd5e1;
    vertical-align: middle;
  }
  .stream-bar-cell {
    display: table-cell;
    vertical-align: middle;
    padding: 0 8px;
  }
  .stream-act-cell {
    display: table-cell;
    width: 116px;
    text-align: right;
    white-space: nowrap;
    vertical-align: middle;
  }
  .stream-bar-bg {
    width: 100%;
    height: 8px;
    background-color: #1f2b3c;
    border-radius: 4px;
    overflow: hidden;
  }
  .stream-bar-fill {
    height: 8px;
    background-color: #38bdf8;
  }
  .footer-brand {
    text-align: center;
    color: #6b7f98;
    font-size: 12px;
    padding: 14px 8px 4px 8px;
    border-top: 1px solid #1e2938;
    margin-top: 10px;
  }
  .footer-link {
    color: #7dd3fc;
    text-decoration: none;
    cursor: pointer;
  }
  .info-table {
    width: 100%;
    border-collapse: collapse;
    margin-top: 6px;
  }
  .info-table td {
    padding: 7px 6px;
    border-bottom: 1px solid #223248;
    font-size: 13px;
    vertical-align: top;
  }
  .info-label {
    color: #93a8c1;
    width: 30%;
  }
  .info-val a {
    color: #7dd3fc;
    text-decoration: none;
    word-break: break-all;
  }
  .report-status {
    margin-top: 8px;
    padding: 8px 10px;
    border-radius: 8px;
    font-size: 12px;
    background-color: #162336;
    border: 1px solid #2e435d;
    color: #cbd5e1;
  }
  .report-status-ok {
    background-color: #0f2c1f;
    border-color: #1e6041;
    color: #86efac;
  }
  .report-status-warn {
    background-color: #2f2410;
    border-color: #6e521d;
    color: #fcd34d;
  }
  /* Media & File Viewer Modal */
  .modal-bg {
    display: none;
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    background-color: rgba(5, 8, 14, 0.90);
    z-index: 1000;
    padding: 12px;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
  }
  .modal-bg.modal-bg-max {
    padding: 4px;
  }
  .modal-panel {
    max-width: 1160px;
    margin: 6px auto;
    background-color: #151e29;
    border: 1px solid #2d3e54;
    border-radius: 16px;
    padding: 14px;
    box-shadow: 0 12px 36px rgba(0, 0, 0, 0.6);
  }
  .modal-panel.modal-panel-max {
    max-width: 99%;
    width: 99%;
    margin: 2px auto;
    padding: 9px 11px;
  }
  .modal-top {
    padding-bottom: 8px;
    margin-bottom: 10px;
    border-bottom: 1px solid #253345;
  }
  .modal-title {
    font-size: 16px;
    font-weight: bold;
    color: #f8fafc;
    word-break: break-all;
    margin-bottom: 7px;
  }
  .modal-toolbar {
    line-height: 1.9;
  }
  .modal-stage {
    text-align: center;
    background-color: #090d13;
    border: 1px solid #222e40;
    border-radius: 12px;
    padding: 10px;
    min-height: 140px;
  }
  .modal-stage.stage-max {
    padding: 6px;
  }
  .modal-stage img.viewer-img {
    max-width: 100%;
    max-height: 70vh;
    height: auto;
    display: inline-block;
    border-radius: 4px;
  }
  .modal-stage img.viewer-img.zoomed {
    max-width: none;
    max-height: none;
  }
  .video-stage-wrap {
    position: relative;
    display: block;
    width: 100%;
    background-color: #000000;
    border-radius: 8px;
    overflow: hidden;
  }
  .modal-stage video.viewer-video {
    width: 100%;
    max-width: 100%;
    max-height: 70vh;
    background-color: #000000;
    border-radius: 4px;
    display: block;
    margin: 0 auto;
  }
  .modal-stage.stage-max video.viewer-video {
    width: 100%;
    max-width: 100%;
    height: 78vh;
    max-height: 82vh;
  }
  .sub-overlay {
    display: none;
    position: absolute;
    left: 4%;
    right: 4%;
    bottom: 48px;
    text-align: center;
    pointer-events: none;
    z-index: 5;
  }
  .sub-cue-pill {
    display: inline-block;
    max-width: 94%;
    background-color: rgba(6, 10, 16, 0.80);
    color: #ffffff;
    padding: 5px 12px;
    border-radius: 6px;
    font-weight: bold;
    line-height: 1.35;
    text-shadow: 0 1px 2px #000000;
    word-wrap: break-word;
  }
  .sub-sz-sm { font-size: 14px; }
  .sub-sz-md { font-size: 18px; }
  .sub-sz-lg { font-size: 23px; }
  .sub-bar {
    margin-top: 8px;
    padding: 7px 10px;
    background-color: #0e141d;
    border: 1px solid #223044;
    border-radius: 10px;
    text-align: left;
    line-height: 1.9;
  }
  .sub-picker {
    display: none;
    margin-bottom: 10px;
    padding: 9px 11px;
    background-color: #0b111a;
    border: 1px solid #2b3e56;
    border-radius: 10px;
    text-align: left;
  }
  .sub-cand-list {
    margin-bottom: 6px;
    line-height: 1.9;
  }
  .sub-status-text {
    font-size: 12px;
    color: #93c5fd;
    margin-left: 6px;
    vertical-align: middle;
  }
  .now-playing {
    color: #93c5fd;
    font-size: 13px;
    font-weight: bold;
    margin-bottom: 8px;
  }
  .viewer-audio-wrap {
    max-width: 560px;
    margin: 26px auto;
    padding: 20px 18px;
    background-color: #161f2b;
    border: 1px solid #2b3a4f;
    border-radius: 10px;
    text-align: center;
  }
  .viewer-audio-icon {
    font-size: 13px;
    font-weight: bold;
    letter-spacing: 0.08em;
    color: #4ade80;
    margin-bottom: 8px;
    text-transform: uppercase;
  }
  .viewer-audio-title {
    font-size: 15px;
    font-weight: bold;
    color: #e2e8f0;
    margin-bottom: 14px;
    word-wrap: break-word;
  }
  .modal-stage audio.viewer-audio {
    width: 100%;
    max-width: 480px;
    display: block;
    margin: 0 auto;
  }
  .viewer-audio-hint {
    font-size: 12px;
    color: #94a3b8;
    margin-top: 10px;
  }
  .audio-target-group {
    display: inline-block;
    white-space: nowrap;
    margin-right: 6px;
    vertical-align: middle;
  }
  .audio-target-lbl {
    font-size: 11px;
    color: #94a3b8;
    font-weight: bold;
    margin-right: 4px;
    vertical-align: middle;
  }
  .has-mini-player {
    padding-bottom: 92px;
  }
  .mini-player-bar {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 60;
    background-color: #131c28;
    border-top: 2px solid #2b3d54;
    padding: 8px 12px;
    box-shadow: 0 -4px 16px rgba(0, 0, 0, 0.45);
  }
  .mini-prog-track {
    width: 100%;
    height: 6px;
    background-color: #263447;
    border-radius: 3px;
    margin-bottom: 6px;
    cursor: pointer;
    overflow: hidden;
  }
  .mini-prog-fill {
    height: 100%;
    width: 0%;
    background-color: #22c55e;
  }
  .mini-row-table {
    width: 100%;
    border-collapse: collapse;
  }
  .mini-row-table td {
    vertical-align: middle;
    padding: 0;
  }
  .mini-info-cell {
    padding-right: 10px;
  }
  .mini-title-line {
    font-size: 13px;
    font-weight: bold;
    color: #f1f5f9;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    max-width: 340px;
  }
  .mini-meta-line {
    font-size: 11px;
    color: #94a3b8;
    margin-top: 2px;
  }
  .mini-ctrl-cell {
    text-align: right;
    white-space: nowrap;
  }
  .mini-ctrl-cell .btn {
    margin: 0 2px;
  }
  .fav-strip {
    background-color: #141e2b;
    border: 1px solid #2a394d;
    border-radius: 8px;
    padding: 6px 8px;
    margin-bottom: 8px;
  }
  .fav-strip-lbl {
    font-size: 11px;
    font-weight: bold;
    color: #fbbf24;
    margin-right: 6px;
    text-transform: uppercase;
    vertical-align: middle;
  }
  .fav-pill {
    display: inline-block;
    background-color: #1e2d40;
    border: 1px solid #334863;
    border-radius: 14px;
    padding: 3px 8px;
    margin: 2px 4px 2px 0;
    font-size: 12px;
    color: #e2e8f0;
    text-decoration: none;
    vertical-align: middle;
  }
  .fav-unpin {
    display: inline-block;
    color: #f87171;
    font-weight: bold;
    margin-left: 5px;
    cursor: pointer;
  }
  .resume-badge {
    display: inline-block;
    background-color: #1d4ed8;
    color: #eff6ff;
    font-size: 10px;
    font-weight: bold;
    padding: 1px 6px;
    border-radius: 10px;
    margin-left: 6px;
    vertical-align: middle;
    white-space: nowrap;
  }
  .sleep-pill {
    display: inline-block;
    background-color: #3b2f13;
    border: 1px solid #a16207;
    color: #fde68a;
    font-size: 10px;
    font-weight: bold;
    padding: 2px 7px;
    border-radius: 10px;
    margin-left: 6px;
    vertical-align: middle;
    white-space: nowrap;
  }
  .sleep-select {
    display: inline-block;
    width: auto;
    min-width: 96px;
    padding: 4px 6px;
    margin: 0 4px 0 4px;
    font-size: 12px;
    vertical-align: middle;
  }
  .vol-profile-row {
    margin-top: 6px;
    padding-top: 6px;
    border-top: 1px solid #263447;
  }
  .vol-profile-lbl {
    font-size: 11px;
    font-weight: bold;
    color: #94a3b8;
    margin-right: 5px;
    vertical-align: middle;
  }
  .modal-stage pre.viewer-text {
    text-align: left;
    margin: 0;
    padding: 12px;
    color: #e2e8f0;
    background-color: #0e141c;
    border-radius: 6px;
    font-family: "Courier New", Courier, monospace;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-wrap: break-word;
    max-height: 70vh;
    overflow: auto;
  }
  .text-editor-panel {
    width: 96%;
    max-width: 980px;
    margin: 24px auto;
    padding: 14px;
    background-color: #141d29;
    border: 1px solid #2b3c52;
    border-radius: 10px;
    box-shadow: 0 18px 42px rgba(0, 0, 0, 0.55);
    color: #e2e8f0;
  }
  .text-editor-head {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    margin-bottom: 8px;
  }
  .text-editor-badge {
    display: inline-block;
    padding: 3px 8px;
    border-radius: 12px;
    font-size: 11px;
    font-weight: bold;
    letter-spacing: 0.5px;
    color: #ffffff;
    background-color: #2563eb;
  }
  .text-editor-badge-new {
    background-color: #15803d;
  }
  .text-editor-name-input {
    flex: 1;
    min-width: 170px;
    padding: 6px 10px;
    border-radius: 6px;
    border: 1px solid #334863;
    background-color: #0d141e;
    color: #f8fafc;
    font-family: "Courier New", Courier, monospace;
    font-size: 13px;
  }
  .text-editor-name-input[readonly] {
    border-color: #243447;
    color: #cbd5e1;
    background-color: #101824;
  }
  .text-editor-dirty {
    display: none;
    padding: 2px 7px;
    border-radius: 10px;
    font-size: 11px;
    font-weight: bold;
    color: #fde68a;
    background-color: #45310f;
    border: 1px solid #785517;
  }
  .text-editor-meta {
    display: flex;
    flex-wrap: wrap;
    justify-content: space-between;
    gap: 6px;
    margin-bottom: 8px;
    font-size: 12px;
    color: #93acc6;
  }
  .text-editor-lang-badge {
    display: inline-block;
    padding: 3px 8px;
    border-radius: 10px;
    font-size: 11px;
    font-weight: bold;
    letter-spacing: 0.4px;
    color: #38bdf8;
    background-color: #12263c;
    border: 1px solid #26486c;
  }
  .text-editor-findbar {
    display: none;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
    margin-bottom: 8px;
    padding: 8px 10px;
    border-radius: 8px;
    background-color: #101925;
    border: 1px solid #283c54;
  }
  .text-editor-find-input {
    flex: 1;
    min-width: 120px;
    padding: 5px 8px;
    border-radius: 6px;
    border: 1px solid #334863;
    background-color: #0b1118;
    color: #f8fafc;
    font-family: "Courier New", Courier, monospace;
    font-size: 12px;
  }
  .text-editor-find-status {
    font-size: 11px;
    color: #93acc6;
  }
  .text-editor-shell {
    display: flex;
    align-items: stretch;
    width: 100%;
    height: 56vh;
    min-height: 280px;
    max-height: 68vh;
    border-radius: 8px;
    border: 1px solid #2b3c52;
    background-color: #0b1118;
    overflow: hidden;
  }
  .text-editor-shell:focus-within {
    border-color: #38bdf8;
  }
  .text-editor-gutter {
    width: 44px;
    flex-shrink: 0;
    padding: 12px 6px 12px 4px;
    border-right: 1px solid #1e2c3d;
    background-color: #0e1621;
    color: #64748b;
    font-family: "Courier New", Courier, monospace;
    font-size: 13px;
    line-height: 1.5;
    text-align: right;
    white-space: pre;
    overflow: hidden;
    user-select: none;
    box-sizing: border-box;
  }
  .text-editor-stage {
    position: relative;
    flex: 1;
    min-width: 0;
    height: 100%;
    overflow: hidden;
  }
  .text-editor-highlight,
  .text-editor-textarea {
    width: 100%;
    height: 100%;
    margin: 0;
    padding: 12px;
    border: none;
    font-family: "Courier New", Courier, monospace;
    font-size: 13px;
    line-height: 1.5;
    tab-size: 2;
    box-sizing: border-box;
    white-space: pre-wrap;
    word-wrap: break-word;
    overflow: auto;
  }
  .text-editor-highlight {
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    color: #f1f5f9;
    background-color: transparent;
    pointer-events: none;
    z-index: 1;
  }
  .text-editor-textarea {
    position: relative;
    z-index: 2;
    background-color: transparent;
    color: #f1f5f9;
    resize: none;
    outline: none;
  }
  .text-editor-textarea.hl-active {
    color: transparent;
    -webkit-text-fill-color: transparent;
    caret-color: #38bdf8;
  }
  .text-editor-textarea.nowrap,
  .text-editor-highlight.nowrap {
    white-space: pre;
    word-wrap: normal;
  }
  .tok-kw { color: #c084fc; font-weight: bold; }
  .tok-str { color: #86efac; }
  .tok-num { color: #fdba74; }
  .tok-cmt { color: #64748b; font-style: italic; }
  .tok-key { color: #7dd3fc; }
  .tok-tag { color: #f472b6; }
  .tok-bool { color: #fbbf24; }
  .text-editor-status {
    margin-top: 8px;
    font-size: 12px;
    color: #93acc6;
    min-height: 16px;
  }
  .text-editor-status-ok {
    color: #4ade80;
  }
  .text-editor-status-err {
    color: #fda4af;
  }
  .modal-stage iframe.viewer-frame {
    width: 100%;
    height: 70vh;
    border: none;
    border-radius: 6px;
    background-color: #ffffff;
  }
  /* Nav Tab Icons + Phone & Bluetooth iPad Styles (strict ES5 / iOS 9.3.5 CSS3) */
  .nav-ico {
    display: inline-block;
    vertical-align: middle;
    margin-right: 6px;
    margin-top: -2px;
  }
  .nav-lbl {
    display: inline-block;
    vertical-align: middle;
  }
  .phone-bt-split {
    display: table;
    width: 100%;
    table-layout: fixed;
  }
  .phone-col {
    display: table-cell;
    width: 50%;
    vertical-align: top;
    padding-right: 7px;
  }
  .bt-col {
    display: table-cell;
    width: 50%;
    vertical-align: top;
    padding-left: 7px;
  }
  .phone-shell {
    background-color: #131c28;
    border: 1px solid #283a52;
    border-radius: 22px;
    padding: 15px 16px;
    margin-bottom: 14px;
    box-shadow: 0 6px 20px rgba(0, 0, 0, 0.30);
  }
  .phone-audio-banner {
    background-color: #0e2a1f;
    border: 1px solid #1d6442;
    color: #86efac;
    border-radius: 10px;
    padding: 7px 11px;
    font-size: 12px;
    font-weight: bold;
    margin-bottom: 10px;
  }
  .sim-bar {
    display: table;
    width: 100%;
    table-layout: fixed;
    background-color: #0d141d;
    border: 1px solid #233348;
    border-radius: 12px;
    padding: 4px;
    margin-bottom: 10px;
  }
  .sim-cell {
    display: table-cell;
    padding: 2px;
    vertical-align: middle;
  }
  .sim-btn {
    display: block;
    width: 100%;
    background: transparent;
    border: 1px solid transparent;
    border-radius: 9px;
    color: #93a8c1;
    padding: 6px 8px;
    cursor: pointer;
    font-family: inherit;
    text-align: center;
  }
  .sim-btn.active {
    background-color: #0e3854;
    border-color: #2478ac;
    color: #e0f2fe;
  }
  .sim-btn-title {
    display: block;
    font-size: 12px;
    font-weight: bold;
  }
  .sim-btn-sub {
    display: block;
    font-size: 10px;
    color: #7f94ad;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .sim-btn.active .sim-btn-sub {
    color: #7dd3fc;
  }
  .phone-subbar {
    display: table;
    width: 100%;
    table-layout: fixed;
    background-color: #0d141d;
    border: 1px solid #233348;
    border-radius: 10px;
    padding: 3px;
    margin-bottom: 12px;
  }
  .phone-subcell {
    display: table-cell;
  }
  .phone-subbtn {
    display: block;
    width: 100%;
    background: transparent;
    border: none;
    border-radius: 8px;
    color: #8ea3bc;
    font-size: 13px;
    font-weight: bold;
    padding: 7px 8px;
    cursor: pointer;
    font-family: inherit;
  }
  .phone-subbtn.active {
    background-color: #1c2d42;
    color: #7dd3fc;
  }
  .dial-display-box {
    background-color: #0b1119;
    border: 1px solid #25364d;
    border-radius: 14px;
    padding: 8px 10px;
    margin-bottom: 8px;
  }
  .dial-display-input {
    width: 100%;
    background: transparent;
    border: none;
    outline: none;
    color: #f8fafc;
    font-size: 26px;
    font-weight: bold;
    letter-spacing: 1px;
    text-align: center;
    font-family: "Helvetica Neue", Helvetica, Arial, sans-serif;
    padding: 4px 2px;
  }
  .dial-quick-row {
    text-align: center;
    margin-top: 2px;
  }
  .keypad-table {
    width: 244px;
    margin: 8px auto 10px auto;
    border-collapse: separate;
    border-spacing: 8px;
  }
  .keypad-table td {
    text-align: center;
    vertical-align: middle;
  }
  .kp-key {
    width: 66px;
    height: 66px;
    border-radius: 33px;
    background-color: #1c293a;
    border: 1px solid #2f435e;
    color: #f8fafc;
    cursor: pointer;
    display: inline-block;
    text-align: center;
    vertical-align: middle;
    padding: 0;
    font-family: inherit;
  }
  .kp-key:hover, .kp-key:active {
    background-color: #273951;
    border-color: #38bdf8;
  }
  .kp-main {
    display: block;
    font-size: 23px;
    font-weight: normal;
    line-height: 1.05;
  }
  .kp-sub {
    display: block;
    font-size: 9px;
    letter-spacing: 1.1px;
    color: #8ea3bc;
    margin-top: 2px;
  }
  .kp-call-btn {
    width: 66px;
    height: 66px;
    border-radius: 33px;
    background-color: #16a34a;
    border: 1px solid #22c55e;
    color: #ffffff;
    cursor: pointer;
    display: inline-block;
    vertical-align: middle;
    padding: 0;
  }
  .kp-call-btn:hover, .kp-call-btn:active {
    background-color: #15803d;
  }
  .kp-aux-btn {
    width: 58px;
    height: 44px;
    border-radius: 22px;
    background-color: #162130;
    border: 1px solid #283a52;
    color: #cbd5e1;
    font-size: 12px;
    font-weight: bold;
    cursor: pointer;
    display: inline-block;
    vertical-align: middle;
    font-family: inherit;
  }
  .kp-aux-btn:hover {
    background-color: #213044;
    color: #f8fafc;
  }
  .phone-status-note {
    background-color: #0e151f;
    border: 1px solid #233348;
    border-radius: 10px;
    padding: 8px 10px;
    font-size: 12px;
    color: #93c5fd;
    margin-top: 8px;
    word-wrap: break-word;
  }
  .phone-status-note.err {
    background-color: #2b131b;
    border-color: #882841;
    color: #fda4af;
  }
  .contact-list-box {
    max-height: 360px;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
  }
  .contact-row {
    display: table;
    width: 100%;
    background-color: #0e151f;
    border: 1px solid #223247;
    border-radius: 12px;
    padding: 8px 10px;
    margin-bottom: 7px;
  }
  .contact-av-cell {
    display: table-cell;
    width: 42px;
    vertical-align: middle;
  }
  .contact-av {
    display: inline-block;
    width: 34px;
    height: 34px;
    border-radius: 17px;
    background-color: #16324a;
    border: 1px solid #275880;
    color: #7dd3fc;
    font-size: 13px;
    font-weight: bold;
    line-height: 32px;
    text-align: center;
  }
  .contact-info-cell {
    display: table-cell;
    vertical-align: middle;
    padding-right: 6px;
  }
  .contact-name {
    font-size: 14px;
    font-weight: bold;
    color: #f1f5f9;
  }
  .contact-num {
    font-size: 12px;
    color: #8ea3bc;
    font-family: "Courier New", Courier, monospace;
  }
  .contact-act-cell {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
    white-space: nowrap;
  }
  .bt-dev-row {
    display: table;
    width: 100%;
    background-color: #0e151f;
    border: 1px solid #223247;
    border-radius: 12px;
    padding: 8px 10px;
    margin-bottom: 7px;
  }
  .bt-ico-cell {
    display: table-cell;
    width: 40px;
    vertical-align: middle;
  }
  .bt-info-cell {
    display: table-cell;
    vertical-align: middle;
    padding-right: 6px;
  }
  .bt-name {
    font-size: 13px;
    font-weight: bold;
    color: #f1f5f9;
    word-break: break-word;
  }
  .bt-sub {
    font-size: 11px;
    color: #8ea3bc;
  }
  .bt-act-cell {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
    white-space: nowrap;
  }
  /* Responsive adaptation based on screen width (3-col on wide landscape, 2-col 1 2 / 3 4 on tablet/phone, 1-col on narrow screens) */
  @media (min-width: 920px) {
    .two-col-grid.three-col-wide > .vital-tile:nth-child(n),
    .two-col-grid.three-col-wide > .action-tile:nth-child(n) {
      float: left;
      clear: none;
      width: 31.8%;
      margin: 0 2.0% 10px 0;
    }
    .two-col-grid.three-col-wide > .vital-tile:nth-child(3n),
    .two-col-grid.three-col-wide > .action-tile:nth-child(3n) {
      margin-right: 0;
    }
    .two-col-grid.three-col-wide > .vital-tile:nth-child(3n+1),
    .two-col-grid.three-col-wide > .action-tile:nth-child(3n+1) {
      clear: left;
    }
  }
  @media (max-width: 780px) {
    .topbar-table, .topbar-left, .topbar-right,
    .player-head-table, .player-head-left, .player-head-right,
    .explorer-head-table, .explorer-head-left, .explorer-head-right,
    .split-grid, .split-col-main, .split-col-side,
    .util-col-left, .util-col-right,
    .phone-bt-split, .phone-col, .bt-col,
    .hero-well-top, .hero-well-info, .hero-well-act {
      display: block;
      width: 100%;
      text-align: left;
      padding-left: 0;
      padding-right: 0;
    }
    .nav-bar {
      table-layout: auto;
      width: auto;
      min-width: 100%;
    }
    .nav-item {
      padding: 0 2px;
      white-space: nowrap;
    }
    .nav-btn {
      padding: 8px 10px;
      font-size: 11px;
    }
    .topbar-right, .explorer-head-right, .hero-well-act {
      margin-top: 8px;
    }
    .player-head-right {
      margin-top: 8px;
    }
    .split-col-main, .util-col-left, .phone-col {
      margin-bottom: 12px;
    }
    .act-cell {
      white-space: normal;
      text-align: left;
    }
    .data-table th.act-cell {
      text-align: left;
    }
    .tele-grid-row > .tele-box:nth-child(n) {
      float: left;
      clear: none;
      width: 48.8%;
      margin: 0 0 8px 0;
    }
    .tele-grid-row > .tele-box:nth-child(2n) {
      float: right;
    }
    .tele-grid-row > .tele-box:nth-child(2n+1) {
      clear: left;
    }
    .grid-wrap > .grid-card:nth-child(n) {
      float: left;
      clear: none;
      width: 48.6%;
      margin: 0 0 12px 0;
    }
    .grid-wrap > .grid-card:nth-child(2n) {
      float: right;
    }
    .grid-wrap > .grid-card:nth-child(2n+1) {
      clear: left;
    }
    .sub-sz-sm { font-size: 12px; }
    .sub-sz-md { font-size: 15px; }
    .sub-sz-lg { font-size: 19px; }
  }
  @media (max-width: 520px) {
    .nav-btn {
      font-size: 11px;
      padding: 8px 10px;
    }
    .nav-ico {
      display: block;
      margin: 0 auto 3px auto;
    }
  }
  @media (max-width: 340px) {
    .two-col-grid > .vital-tile:nth-child(n),
    .two-col-grid > .action-tile:nth-child(n),
    .tele-grid-row > .tele-box:nth-child(n),
    .grid-wrap > .grid-card:nth-child(n) {
      float: none;
      clear: both;
      width: 100%;
      margin: 0 0 10px 0;
    }
  }
  .alert-badge {
    display: inline-block;
    min-width: 18px;
    padding: 1px 5px;
    margin-left: 4px;
    border-radius: 10px;
    background-color: #ef4444;
    color: #ffffff;
    font-size: 10px;
    font-weight: bold;
    line-height: 1.4;
    vertical-align: middle;
  }
  .alert-card {
    background-color: #161f2b;
    border: 1px solid #26364b;
    border-radius: 14px;
    padding: 12px 14px;
    margin-bottom: 10px;
  }
  .alert-head-table {
    display: table;
    width: 100%;
    margin-bottom: 6px;
  }
  .alert-head-left {
    display: table-cell;
    vertical-align: top;
  }
  .alert-head-right {
    display: table-cell;
    vertical-align: top;
    text-align: right;
    white-space: nowrap;
    padding-left: 8px;
  }
  .alert-app {
    font-size: 12px;
    font-weight: bold;
    color: #7dd3fc;
  }
  .alert-time {
    font-size: 11px;
    color: #8ea3bc;
    margin-left: 6px;
  }
  .alert-title {
    font-size: 15px;
    font-weight: bold;
    color: #f8fafc;
    margin-bottom: 3px;
  }
  .alert-body {
    font-size: 13px;
    color: #cbd5e1;
    white-space: pre-wrap;
    word-wrap: break-word;
    margin-bottom: 8px;
  }
  .alert-chip {
    display: inline-block;
    font-size: 10px;
    font-weight: bold;
    padding: 2px 7px;
    border-radius: 999px;
    background-color: #1e2d40;
    color: #93c5fd;
    border: 1px solid #2d425d;
    margin: 0 4px 4px 0;
  }
  .alert-chip.ongoing {
    background-color: #3f2b14;
    color: #fcd34d;
    border-color: #78350f;
  }
  .alert-chip.clearable {
    background-color: #113328;
    color: #6ee7b7;
    border-color: #166534;
  }
  .alert-meta-box {
    margin-top: 8px;
    background-color: #0d141d;
    border: 1px solid #223044;
    border-radius: 10px;
    padding: 8px 10px;
    font-size: 12px;
  }
  .alert-meta-table {
    width: 100%;
    border-collapse: collapse;
  }
  .alert-meta-table td {
    padding: 3px 4px;
    border-bottom: 1px solid #1b2838;
    vertical-align: top;
    word-break: break-all;
  }
  .alert-meta-table td.mk {
    width: 34%;
    color: #8ea3bc;
    font-weight: bold;
  }
  .alert-meta-table td.mv {
    color: #e2e8f0;
  }
  .alert-banner-warn {
    background-color: #382510;
    border: 1px solid #92400e;
    border-radius: 12px;
    padding: 10px 12px;
    color: #fde68a;
    font-size: 13px;
    margin-bottom: 12px;
  }
  .alert-filter-select {
    width: 100%;
    background-color: #0d141d;
    color: #e6edf5;
    border: 1px solid #2b3f57;
    border-radius: 8px;
    padding: 7px 8px;
    font-size: 13px;
  }
  .call-type-pill {
    display: inline-block;
    font-size: 10px;
    font-weight: bold;
    text-transform: uppercase;
    padding: 1px 6px;
    border-radius: 999px;
    margin-right: 5px;
  }
  .call-type-missed, .call-type-rejected, .call-type-blocked {
    background-color: #451a1a;
    color: #fca5a5;
  }
  .call-type-incoming {
    background-color: #113328;
    color: #6ee7b7;
  }
  .call-type-outgoing {
    background-color: #152b47;
    color: #7dd3fc;
  }
  .call-type-other, .call-type-voicemail {
    background-color: #273244;
    color: #cbd5e1;
  }
  .contact-mode-bar {
    display: table;
    width: 100%;
    table-layout: fixed;
    margin-bottom: 8px;
    background-color: #0d141d;
    border: 1px solid #233348;
    border-radius: 8px;
    padding: 2px;
  }
  .contact-mode-cell {
    display: table-cell;
  }
  .contact-mode-btn {
    display: block;
    width: 100%;
    background: transparent;
    border: none;
    border-radius: 6px;
    color: #8ea3bc;
    font-size: 12px;
    font-weight: bold;
    padding: 6px;
    cursor: pointer;
    font-family: inherit;
  }
  .contact-mode-btn.active {
    background-color: #1c2d42;
    color: #7dd3fc;
  }
  .filter-pill-row {
    margin-bottom: 8px;
  }
  .filter-pill-btn {
    display: inline-block;
    background-color: #142030;
    border: 1px solid #2a3e56;
    border-radius: 999px;
    color: #9bb1cb;
    font-size: 12px;
    font-weight: bold;
    padding: 5px 10px;
    margin: 0 5px 5px 0;
    cursor: pointer;
    font-family: inherit;
  }
  .filter-pill-btn.active {
    background-color: #0284c7;
    border-color: #38bdf8;
    color: #ffffff;
  }
  .load-more-wrap {
    text-align: center;
    padding: 8px 0 2px 0;
  }
  .ctrl-card-gap {
    margin-top: 12px;
  }
  .ctrl-row-table {
    width: 100%;
    border-collapse: collapse;
    margin-top: 6px;
  }
  .ctrl-row-table td {
    vertical-align: middle;
    padding: 3px 4px 3px 0;
  }
  .app-row, .sms-row {
    display: table;
    width: 100%;
    table-layout: fixed;
    padding: 8px;
    border-bottom: 1px solid #1f3044;
    background-color: #0e1826;
  }
  .app-info-cell {
    display: table-cell;
    vertical-align: middle;
    overflow: hidden;
  }
  .app-act-cell {
    display: table-cell;
    width: 82px;
    vertical-align: middle;
    text-align: right;
  }
  .app-name {
    font-size: 13px;
    font-weight: bold;
    color: #e6f0fa;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .app-pkg {
    font-size: 11px;
    color: #7e97b4;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .sms-list-box, .apps-list-box {
    max-height: 280px;
    overflow-y: auto;
    border: 1px solid #22344a;
    border-radius: 10px;
    background-color: #0b1420;
    margin-top: 6px;
  }
  .sms-dir-pill {
    display: inline-block;
    font-size: 10px;
    font-weight: bold;
    text-transform: uppercase;
    padding: 2px 6px;
    border-radius: 999px;
    margin-right: 5px;
    background-color: #16324f;
    color: #7dd3fc;
  }
  .sms-dir-pill.sent {
    background-color: #143627;
    color: #86efac;
  }
  .sms-body {
    font-size: 12px;
    color: #d6e4f2;
    margin-top: 4px;
    word-wrap: break-word;
    white-space: pre-wrap;
  }
  .loc-coords-box {
    background-color: #0b1420;
    border: 1px solid #22344a;
    border-radius: 10px;
    padding: 10px;
    margin-top: 8px;
    font-size: 13px;
    color: #dcebfa;
    word-wrap: break-word;
  }
  .notif-actions-wrap {
    margin-top: 8px;
    padding-top: 6px;
    border-top: 1px dashed #22344a;
  }
  .reply-row-table {
    width: 100%;
    border-collapse: collapse;
    margin-top: 6px;
  }
  .reply-row-table td {
    vertical-align: middle;
  }
  .admin-log-box {
    background-color: #0b1420;
    border: 1px solid #22344a;
    border-radius: 8px;
    padding: 8px;
    margin-top: 8px;
    font-family: monospace;
    font-size: 11px;
    color: #a9c4de;
    max-height: 180px;
    overflow-y: auto;
    white-space: pre-wrap;
    word-wrap: break-word;
  }
  .bright-slider {
    width: 100%;
  }
  /* Diagnostics & Capability Tiers (CSS2 safe for iPad 2 Safari) */
  .diag-chip-wrap {
    margin-bottom: 10px;
  }
  .diag-chip {
    display: inline-block;
    background-color: #0e1a29;
    border: 1px solid #263950;
    border-radius: 10px;
    padding: 7px 10px;
    margin: 0 6px 6px 0;
    font-size: 12px;
    color: #d6e4f2;
    vertical-align: top;
  }
  .diag-chip-lbl {
    font-size: 10px;
    color: #7e97b4;
    text-transform: uppercase;
    letter-spacing: 0.4px;
    display: block;
    margin-bottom: 2px;
  }
  .diag-chip-val {
    font-weight: bold;
    font-size: 12px;
  }
  .diag-ok {
    border-color: #1f6f4a;
    background-color: #0f291e;
    color: #86efac;
  }
  .diag-off {
    border-color: #5c3a21;
    background-color: #241911;
    color: #fcd34d;
  }
  .diag-warn {
    border-color: #6b2933;
    background-color: #2a1418;
    color: #fca5a5;
  }
  .diag-table {
    width: 100%;
    border-collapse: collapse;
    margin-top: 6px;
    font-size: 12px;
  }
  .diag-table th {
    text-align: left;
    color: #8ea3bc;
    font-size: 11px;
    text-transform: uppercase;
    padding: 7px 6px;
    border-bottom: 1px solid #253345;
  }
  .diag-table td {
    padding: 8px 6px;
    border-bottom: 1px solid #1d2a3a;
    vertical-align: top;
    color: #d6e4f2;
  }
  .tier-badge {
    display: inline-block;
    font-size: 10px;
    font-weight: bold;
    padding: 2px 6px;
    border-radius: 999px;
    letter-spacing: 0.3px;
    white-space: nowrap;
  }
  .tier-std {
    background-color: #123347;
    color: #7dd3fc;
    border: 1px solid #1e5b80;
  }
  .tier-elev {
    background-color: #362811;
    color: #fcd34d;
    border: 1px solid #6b4e1e;
  }
  .tier-unsup {
    background-color: #36191e;
    color: #fca5a5;
    border: 1px solid #6b2c36;
  }
  .diag-banner-note {
    background-color: #1a2534;
    border: 1px solid #2f4b6e;
    border-radius: 10px;
    padding: 8px 10px;
    margin-bottom: 10px;
    font-size: 12px;
    color: #bae6fd;
  }
  /* Mounted Storage Drives Switcher (CSS2) */
  .drives-bar {
    background-color: #0d1622;
    border: 1px solid #22344a;
    border-radius: 10px;
    padding: 6px 8px;
    margin-bottom: 8px;
  }
  .drives-bar-table {
    display: table;
    width: 100%;
    border-collapse: collapse;
  }
  .drives-bar-left {
    display: table-cell;
    vertical-align: middle;
  }
  .drives-bar-right {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
    width: 96px;
    white-space: nowrap;
  }
  .drive-pill {
    display: inline-block;
    background-color: #162231;
    border: 1px solid #2b4059;
    border-radius: 8px;
    color: #cfe0f2;
    font-size: 12px;
    padding: 6px 10px;
    margin: 2px 5px 2px 0;
    cursor: pointer;
    text-align: left;
    vertical-align: middle;
  }
  .drive-pill.active {
    background-color: #123c5c;
    border-color: #38bdf8;
    color: #f0f9ff;
    font-weight: bold;
  }
  .drive-pill-meta {
    display: block;
    font-size: 10px;
    font-weight: normal;
    color: #93acc6;
    margin-top: 1px;
  }
  .drive-pill.active .drive-pill-meta {
    color: #bae6fd;
  }
  .drive-pill-ro {
    display: inline-block;
    font-size: 9px;
    font-weight: bold;
    background-color: #3a2b12;
    border: 1px solid #75561f;
    color: #fcd34d;
    border-radius: 6px;
    padding: 0 4px;
    margin-left: 4px;
  }
  /* Move Folder Picker Modal (CSS2) */
  .move-modal-bg {
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    background-color: #060b12;
    background-color: rgba(5, 10, 18, 0.86);
    z-index: 9990;
    padding: 18px;
    overflow-y: auto;
  }
  .move-modal-panel {
    max-width: 620px;
    margin: 18px auto;
    background-color: #131d2a;
    border: 1px solid #2e435d;
    border-radius: 14px;
    padding: 14px;
    color: #e6edf5;
  }
  .move-dir-list {
    background-color: #0b1420;
    border: 1px solid #22344a;
    border-radius: 10px;
    max-height: 250px;
    overflow-y: auto;
    margin: 8px 0;
  }
  .move-dir-row {
    display: block;
    width: 100%;
    text-align: left;
    background-color: transparent;
    border: 0;
    border-bottom: 1px solid #1a2736;
    color: #dce8f5;
    padding: 10px 12px;
    font-size: 13px;
    cursor: pointer;
  }
  .move-dir-row:last-child {
    border-bottom: 0;
  }
  .move-dir-row:hover {
    background-color: #16283c;
  }
  .move-picker-crumb {
    display: inline-block;
    font-size: 12px;
    color: #7dd3fc;
    font-weight: bold;
    vertical-align: middle;
    margin-left: 8px;
    word-break: break-all;
  }
  .ai-subtab-bar {
    display: inline-block;
    background-color: #0b1420;
    border: 1px solid #24364b;
    border-radius: 10px;
    padding: 2px;
    white-space: nowrap;
  }
  .ai-subtab-btn {
    display: inline-block;
    border: 0;
    border-radius: 8px;
    background-color: transparent;
    color: #93acc6;
    font-size: 12px;
    font-weight: bold;
    padding: 6px 12px;
    cursor: pointer;
  }
  .ai-subtab-btn.active {
    background-color: #124066;
    color: #f0f9ff;
  }
  .ai-quick-bar {
    margin-bottom: 8px;
  }
  .ai-quick-chip {
    display: inline-block;
    background-color: #162435;
    border: 1px solid #2b425c;
    border-radius: 999px;
    color: #cfe4f8;
    font-size: 11px;
    padding: 5px 10px;
    margin: 2px 4px 2px 0;
    cursor: pointer;
  }
  /* Optional Gemini AI Assistant Panel */
  .ai-chat-box {
    background-color: #0b1420;
    border: 1px solid #22344a;
    border-radius: 12px;
    padding: 10px;
    min-height: 220px;
    max-height: 360px;
    overflow-y: auto;
  }
  .ai-msg {
    padding: 8px 10px;
    border-radius: 10px;
    margin-bottom: 8px;
    font-size: 13px;
    line-height: 1.4;
    word-wrap: break-word;
    white-space: pre-wrap;
  }
  .ai-msg-user {
    background-color: #123552;
    border: 1px solid #1e5b88;
    color: #e6f4ff;
    margin-left: 48px;
  }
  .ai-msg-bot {
    background-color: #162231;
    border: 1px solid #27394f;
    color: #d8e6f4;
    margin-right: 36px;
  }
  .ai-msg-err {
    background-color: #2b151a;
    border: 1px solid #6b2933;
    color: #fecaca;
    margin-right: 36px;
  }
  .ai-tool-tag {
    display: inline-block;
    font-size: 10px;
    font-weight: bold;
    padding: 1px 6px;
    border-radius: 999px;
    background-color: #133247;
    color: #7dd3fc;
    margin-bottom: 4px;
  }
  .ai-confirm-card {
    background-color: #2b1f10;
    border: 1px solid #8a5a19;
    border-radius: 12px;
    padding: 10px 12px;
    margin-top: 10px;
  }
  .ai-confirm-title {
    font-size: 12px;
    font-weight: bold;
    color: #fcd34d;
    margin-bottom: 4px;
  }
  .ai-confirm-text {
    font-size: 13px;
    color: #fef3c7;
    word-wrap: break-word;
  }
${WhatsAppWebUiModule.CSS}
${ChessWebUiModule.CSS}
</style>
$accentStyle
</head>
<body>
  <div class="topbar">
    <div class="topbar-inner">
      <div class="topbar-table">
        <div class="topbar-left">
          <div class="brand-lockup">
            <span class="brand-logo" aria-hidden="true">
              <svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                <rect x="2" y="4" width="20" height="16" rx="4" stroke="#38bdf8" stroke-width="2" fill="#102033"/>
                <path d="M2 9H22" stroke="#38bdf8" stroke-width="1.8"/>
                <circle cx="6.5" cy="6.5" r="1.1" fill="#22c55e"/>
                <circle cx="10.2" cy="6.5" r="1.1" fill="#38bdf8"/>
                <path d="M7 14H17M7 17H13" stroke="#bae6fd" stroke-width="1.8" stroke-linecap="round"/>
              </svg>
            </span>
            <span class="brand-text-group">
              <span class="brand-title" id="pageSectionTitle">Overview</span>
              <span class="brand-credit">Created by ${DeveloperInfo.DEVELOPER_NAME}</span>
              <span class="brand-sub">LAN FileBox &bull; <span id="hostLocationLabel">Folder: $safePath</span></span>
            </span>
          </div>
        </div>
        <div class="topbar-right">
          <span class="version-pill" id="webVersionBadge">v${BuildConfig.VERSION_NAME}${if (BuildConfig.DEBUG) " &bull; Dev" else " &bull; Prod"}</span>
          <span class="player-badge" id="webProStatusBadge" style="margin-left:6px;${if (proUnlocked) "background-color:#133527;border-color:#22c55e;color:#86efac;" else "background-color:#3a2410;border-color:#f59e0b;color:#fde68a;"}">${if (proUnlocked) "PRO" else "FREE TIER"}</span>
          <span class="player-badge" id="guestRoleBadge" style="${if (userRole == "guest") "margin-left:6px;" else "display:none;"}">READ-ONLY GUEST</span>
          <span class="status-pill" style="margin-left:6px;"><span class="status-dot"></span>Online</span>
          <button type="button" class="btn btn-sm btn-slate" id="refreshStatsBtn" style="margin-left:6px;margin-bottom:0;">Refresh</button>
          <button type="button" class="btn btn-sm btn-red" id="lockSessionBtn" style="margin-left:6px;margin-bottom:0;${if (pinLockEnabled) "" else "display:none;"}">Lock</button>
        </div>
      </div>
    </div>
  </div>

  <!-- 5-Tab Segmented Navigation with Icons: Overview / Files / Controls / Phone & BT / Alerts -->
  <div class="nav-shell">
    <div class="nav-bar">
      <div class="nav-item" id="tabOverviewNavItem">
        <button type="button" class="nav-btn active" id="tabOverviewBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><rect x="3" y="3" width="8" height="8" rx="2" stroke="currentColor" stroke-width="2"/><rect x="13" y="3" width="8" height="8" rx="2" stroke="currentColor" stroke-width="2"/><rect x="3" y="13" width="8" height="8" rx="2" stroke="currentColor" stroke-width="2"/><rect x="13" y="13" width="8" height="8" rx="2" stroke="currentColor" stroke-width="2"/></svg></span><span class="nav-lbl">Overview</span>
        </button>
      </div>
      <div class="nav-item" id="tabFilesNavItem">
        <button type="button" class="nav-btn" id="tabFilesBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M3 6a2 2 0 012-2h4l2 2h8a2 2 0 012 2v10a2 2 0 01-2 2H5a2 2 0 01-2-2V6z" stroke="currentColor" stroke-width="2"/></svg></span><span class="nav-lbl">Files</span>
        </button>
      </div>
      <div class="nav-item" id="tabControlsNavItem">
        <button type="button" class="nav-btn" id="tabControlsBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M4 7h10M18 7h2M4 17h4M12 17h8M14 5v4M8 15v4" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg></span><span class="nav-lbl">Controls</span>
        </button>
      </div>
      <div class="nav-item" id="tabPhoneBtNavItem">
        <button type="button" class="nav-btn" id="tabPhoneBtBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M6.6 10.8a15.1 15.1 0 006.6 6.6l2.2-2.2a1 1 0 011-.24c1.12.37 2.33.57 3.6.57a1 1 0 011 1V20a1 1 0 01-1 1C10.61 21 3 13.39 3 4a1 1 0 011-1h3.5a1 1 0 011 1c0 1.27.2 2.48.57 3.6a1 1 0 01-.25 1l-2.22 2.2z" stroke="currentColor" stroke-width="1.8"/></svg></span><span class="nav-lbl">Phone &amp; BT</span>
        </button>
      </div>
      <div class="nav-item" id="tabAlertsNavItem">
        <button type="button" class="nav-btn" id="tabAlertsBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M18 8a6 6 0 10-12 0c0 7-3 9-3 9h18s-3-2-3-9z" stroke="currentColor" stroke-width="1.8"/><path d="M13.73 21a2 2 0 01-3.46 0" stroke="currentColor" stroke-width="1.8"/></svg></span><span class="nav-lbl">Alerts<span id="navAlertCount" class="alert-badge" style="display:none;">0</span></span>
        </button>
      </div>
      <div class="nav-item" id="tabDiagnosticsNavItem">
        <button type="button" class="nav-btn" id="tabDiagnosticsBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M3 12h4l3-7 4 14 3-7h4" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg></span><span class="nav-lbl">Diag</span>
        </button>
      </div>
      <div class="nav-item" id="tabGamesNavItem">
        <button type="button" class="nav-btn" id="tabGamesBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><circle cx="12" cy="7" r="3" stroke="currentColor" stroke-width="1.8"/><path d="M9 12h6l1 5H8l1-5zM6 20h12" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg></span><span class="nav-lbl">Games</span>
        </button>
      </div>
      <div class="nav-item" id="tabWhatsAppNavItem">
        <button type="button" class="nav-btn" id="tabWhatsAppBtn">
          <span class="nav-ico"><svg width="15" height="15" viewBox="0 0 24 24" fill="none"><path d="M21 11.5a8.38 8.38 0 01-.9 3.8 8.5 8.5 0 01-7.6 4.7 8.38 8.38 0 01-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 01-.9-3.8 8.5 8.5 0 014.7-7.6 8.38 8.38 0 013.8-.9h.5a8.48 8.48 0 018 8v.5z" stroke="#22c55e" stroke-width="1.9" stroke-linejoin="round"/></svg></span><span class="nav-lbl">WhatsApp</span>
        </button>
      </div>$assistantNavHtml
    </div>
  </div>

  <div class="wrap">
    <div id="webFreeNoticeBanner" class="card" style="${if (proUnlocked) "display:none;" else "margin-bottom:12px;border-color:#b45309;background-color:#23180c;"}">
      <div style="font-size:13px;font-weight:bold;color:#fde68a;">LAN FileBox Free Tier &bull; Browse-Only Mode</div>
      <div style="font-size:12px;color:#fcd34d;margin-top:4px;">Folder browsing, storage stats, drive overview, search, and up to 2 share links are included. Upgrade to Pro on the host phone to unlock downloads, streaming, viewer, uploads, music, WhatsApp, AI assistant, and remote phone controls.</div>
    </div>
    <!-- TAB 1: OVERVIEW (Hero + 6-Tile Vitals Grid + Services Stack + Quick Actions + Tools) -->
    <div id="tabOverviewPanel">
      <div class="hero-card">
        <div class="hero-row-table">
          <div class="hero-left">
            <span class="hero-console-lbl">Host Control Console</span>
          </div>
          <div class="hero-right">
            <span class="hero-model" id="heroModelLabel">$safeModel</span>
          </div>
        </div>
        <div class="hero-row-table" style="margin-bottom:14px;">
          <div class="hero-left">
            <div class="hero-svc-title">4 of 4 services</div>
            <div class="hero-svc-sub" id="heroReqCount">HTTP Server &bull; Audio &bull; Phone &amp; BT &bull; Controls</div>
          </div>
          <div class="hero-right">
            <button type="button" class="btn btn-sm" id="heroOpenFilesBtn">Open Files</button>
          </div>
        </div>

        <div class="hero-well">
          <div class="hero-well-top">
            <div class="hero-well-info">
              <div class="hero-well-label">Shared host workspace</div>
              <div class="hero-well-path" id="heroFolderLabel">$safePath</div>
              <div class="hero-chips-row">
                <span class="stat-chip" id="batteryChip">Battery: ${escapeHtml(batteryLabel)}</span>
                <span class="stat-chip" id="ramHeaderChip">RAM: --</span>
                <span class="stat-chip" id="wifiHeaderChip">Wi-Fi: --</span>
                <span class="stat-chip" id="storageChip">
                  Storage: ${escapeHtml(usedText)} / ${escapeHtml(totalText)} (${escapeHtml(freeText)} free)
                  <span class="bar-track"><span class="bar-fill" id="storageBarFill" style="width:${clampedPct}%;"></span></span>
                </span>
              </div>
            </div>
            <div class="hero-well-act">
              <button type="button" class="btn btn-sm btn-slate" id="heroGoControlsBtn">Controls &rarr;</button>
            </div>
          </div>
          <div class="hero-well-footer">
            <div class="hero-foot-cell"><button type="button" class="hero-foot-btn" id="heroCopyPathBtn">Browse Files</button></div>
            <div class="hero-foot-cell"><a class="hero-foot-btn" id="downloadCurrentZipBtn" href="/download-zip?path=%2F">Download ZIP</a></div>
            <div class="hero-foot-cell"><button type="button" class="hero-foot-btn" id="heroLogsJumpBtn">Service Logs</button></div>
          </div>
        </div>
      </div>

      <div class="sec-heading">Vitals</div>
      <div class="two-col-grid three-col-wide">
        <div class="vital-tile">
          <div class="vital-head">
            <div class="vital-ring-cell">
              <div class="ring-wrap">
                <svg width="34" height="34" viewBox="0 0 36 36">
                  <circle cx="18" cy="18" r="15.915" fill="none" stroke="#243245" stroke-width="3"/>
                  <circle id="vitalBatRing" cx="18" cy="18" r="15.915" fill="none" stroke="#fbbf24" stroke-width="3" stroke-dasharray="100" stroke-dashoffset="$batDash" stroke-linecap="round" transform="rotate(-90 18 18)"/>
                  <path d="M19 11l-4 7h4l-1 7 5-7h-4l0-7z" fill="#fbbf24"/>
                </svg>
              </div>
            </div>
            <div class="vital-label-cell">Battery</div>
          </div>
          <div class="vital-val" id="vitalBatVal">$batShort</div>
          <div class="vital-sub" id="vitalBatSub">$batSub</div>
        </div>

        <div class="vital-tile">
          <div class="vital-head">
            <div class="vital-ring-cell">
              <div class="ring-wrap">
                <svg width="34" height="34" viewBox="0 0 36 36">
                  <circle cx="18" cy="18" r="15.915" fill="none" stroke="#243245" stroke-width="3"/>
                  <circle id="vitalTempRing" cx="18" cy="18" r="15.915" fill="none" stroke="#f59e0b" stroke-width="3" stroke-dasharray="100" stroke-dashoffset="50" stroke-linecap="round" transform="rotate(-90 18 18)"/>
                  <path d="M18 11v9m-2 0a2 2 0 104 0" stroke="#f59e0b" stroke-width="2" fill="none" stroke-linecap="round"/>
                </svg>
              </div>
            </div>
            <div class="vital-label-cell">Temperature</div>
          </div>
          <div class="vital-val" id="vitalTempVal">-- &deg;C</div>
          <div class="vital-sub" id="vitalTempSub">Thermal Nominal</div>
        </div>

        <div class="vital-tile">
          <div class="vital-head">
            <div class="vital-ring-cell">
              <div class="ring-wrap">
                <svg width="34" height="34" viewBox="0 0 36 36">
                  <circle cx="18" cy="18" r="15.915" fill="none" stroke="#243245" stroke-width="3"/>
                  <circle id="vitalCpuRing" cx="18" cy="18" r="15.915" fill="none" stroke="#38bdf8" stroke-width="3" stroke-dasharray="100" stroke-dashoffset="85" stroke-linecap="round" transform="rotate(-90 18 18)"/>
                  <rect x="13" y="13" width="10" height="10" rx="2" stroke="#38bdf8" stroke-width="1.8" fill="none"/>
                </svg>
              </div>
            </div>
            <div class="vital-label-cell">CPU</div>
          </div>
          <div class="vital-val" id="vitalCpuVal">--%</div>
          <div class="vital-sub" id="vitalCpuSub">-- cores</div>
        </div>

        <div class="vital-tile">
          <div class="vital-head">
            <div class="vital-ring-cell">
              <div class="ring-wrap">
                <svg width="34" height="34" viewBox="0 0 36 36">
                  <circle cx="18" cy="18" r="15.915" fill="none" stroke="#243245" stroke-width="3"/>
                  <circle id="vitalRamRing" cx="18" cy="18" r="15.915" fill="none" stroke="#2dd4bf" stroke-width="3" stroke-dasharray="100" stroke-dashoffset="60" stroke-linecap="round" transform="rotate(-90 18 18)"/>
                  <rect x="12" y="14" width="12" height="8" rx="1.5" stroke="#2dd4bf" stroke-width="1.8" fill="none"/>
                </svg>
              </div>
            </div>
            <div class="vital-label-cell">Memory</div>
          </div>
          <div class="vital-val" id="vitalRamVal">--</div>
          <div class="vital-sub" id="vitalRamSub">free RAM</div>
        </div>

        <div class="vital-tile">
          <div class="vital-head">
            <div class="vital-ring-cell">
              <div class="ring-wrap">
                <svg width="34" height="34" viewBox="0 0 36 36">
                  <circle cx="18" cy="18" r="15.915" fill="none" stroke="#243245" stroke-width="3"/>
                  <circle id="vitalStoRing" cx="18" cy="18" r="15.915" fill="none" stroke="#22c55e" stroke-width="3" stroke-dasharray="100" stroke-dashoffset="$stoDash" stroke-linecap="round" transform="rotate(-90 18 18)"/>
                  <rect x="12" y="13" width="12" height="10" rx="2" stroke="#22c55e" stroke-width="1.8" fill="none"/>
                </svg>
              </div>
            </div>
            <div class="vital-label-cell">Storage</div>
          </div>
          <div class="vital-val" id="vitalStoVal">${escapeHtml(freeText)}</div>
          <div class="vital-sub" id="vitalStoSub">free of ${escapeHtml(totalText)}</div>
        </div>

        <div class="vital-tile">
          <div class="vital-head">
            <div class="vital-ring-cell">
              <div class="ring-wrap">
                <svg width="34" height="34" viewBox="0 0 36 36">
                  <circle cx="18" cy="18" r="15.915" fill="none" stroke="#243245" stroke-width="3"/>
                  <circle id="vitalNetRing" cx="18" cy="18" r="15.915" fill="none" stroke="#38bdf8" stroke-width="3" stroke-dasharray="100" stroke-dashoffset="35" stroke-linecap="round" transform="rotate(-90 18 18)"/>
                  <path d="M15 13v10M15 23l-2.5-2.5M21 23V13M21 13l2.5 2.5" stroke="#38bdf8" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
                </svg>
              </div>
            </div>
            <div class="vital-label-cell">Network</div>
          </div>
          <div class="vital-val" id="vitalNetVal">&darr; 0 B/s</div>
          <div class="vital-sub" id="vitalNetSub">&uarr; 0 B/s</div>
        </div>
      </div>

      <div class="sec-heading">Services</div>
      <div class="svc-row" id="svcFilesRow">
        <div class="svc-icon-cell">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><rect x="3" y="4" width="18" height="16" rx="3" stroke="#38bdf8" stroke-width="2"/><path d="M3 10h18" stroke="#38bdf8" stroke-width="1.8"/></svg>
          </span>
        </div>
        <div class="svc-info-cell">
          <div class="svc-title">HTTP File Server</div>
          <div class="svc-sub">Browse, upload, stream &amp; ZIP folders</div>
        </div>
        <div class="svc-right-cell">
          <span class="status-pill"><span class="status-dot"></span>Running</span>
        </div>
      </div>

      <div class="svc-row" id="svcAudioRow">
        <div class="svc-icon-cell">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M9 17V7l10-2v10" stroke="#7dd3fc" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/><circle cx="7" cy="17.5" r="2.2" fill="#38bdf8"/><circle cx="17" cy="15.5" r="2.2" fill="#38bdf8"/></svg>
          </span>
        </div>
        <div class="svc-info-cell">
          <div class="svc-title">Host Audio Player</div>
          <div class="svc-sub" id="svcAudioSub">Tap to manage playback &amp; queue</div>
        </div>
        <div class="svc-right-cell">
          <span class="player-badge" id="svcAudioPill">IDLE</span>
        </div>
      </div>

      <div class="svc-row" id="telemetryToggleBtn" style="margin-bottom:10px;">
        <div class="svc-icon-cell">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M5 7h14M5 12h14M5 17h9" stroke="#7dd3fc" stroke-width="2" stroke-linecap="round"/></svg>
          </span>
        </div>
        <div class="svc-info-cell">
          <div class="svc-title">Service logs &amp; diagnostics</div>
          <div class="svc-sub" id="svcLogSummary">Recent activity from every service</div>
        </div>
        <div class="svc-right-cell">
          <span class="btn btn-sm btn-slate" style="margin:0;">&gt;</span>
        </div>
      </div>

      <!-- Expandable Detailed Host Telemetry & Live Request Log -->
      <div class="util-card" id="telemetryCard" style="display:none;">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">System &amp; Traffic Telemetry</span>
            <span class="player-badge" id="thermalBadge">NOMINAL</span>
            <span class="section-hint" id="serverUptimeHint">Server uptime: --</span>
          </div>
          <div class="player-head-right">
            <span class="section-hint" id="thumbCacheHint">Thumb cache: --</span>
          </div>
        </div>
        <div class="tele-grid-row">
          <div class="tele-box">
            <div class="util-label">Memory (RAM)</div>
            <div class="tele-val" id="teleRamVal">--</div>
            <div class="tele-sub" id="teleRamSub">--</div>
            <div class="audio-prog-track" style="height:6px;margin-top:6px;">
              <div class="audio-prog-fill" id="ramBarFill"></div>
            </div>
          </div>
          <div class="tele-box">
            <div class="util-label">Battery Diagnostics</div>
            <div class="tele-val" id="teleBatVal">--</div>
            <div class="tele-sub" id="teleBatSub">--</div>
          </div>
          <div class="tele-box">
            <div class="util-label">Wi-Fi Link &amp; Signal</div>
            <div class="tele-val" id="teleWifiVal">--<span class="wifi-bars" id="wifiBars"></span></div>
            <div class="tele-sub" id="teleWifiSub">Uptime: --</div>
          </div>
          <div class="tele-box">
            <div class="util-label">HTTP Server Traffic</div>
            <div class="tele-val" id="teleTrafficVal">0 B</div>
            <div class="tele-sub" id="teleTrafficSub">0 requests</div>
          </div>
        </div>
        <div class="util-label" style="margin-top:6px;">Live Request Log</div>
        <div class="req-log-box" id="reqLogBox">Waiting for HTTP traffic...</div>
      </div>

      <div class="sec-heading">Quick actions</div>
      <div class="two-col-grid three-col-wide">
        <button type="button" class="action-tile" id="qaFilesBtn">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M3 6a2 2 0 012-2h4l2 2h8a2 2 0 012 2v10a2 2 0 01-2 2H5a2 2 0 01-2-2V6z" stroke="#38bdf8" stroke-width="2"/></svg>
          </span>
          <div class="action-tile-title">Files &amp; upload</div>
          <div class="action-tile-sub">Browse, stream video &amp; subtitles</div>
        </button>

        <button type="button" class="action-tile" id="qaAudioBtn">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><polygon points="9,6 19,12 9,18" fill="#38bdf8"/></svg>
          </span>
          <div class="action-tile-title">Host audio</div>
          <div class="action-tile-sub">Play music, queue &amp; shuffle</div>
        </button>

        <button type="button" class="action-tile" id="qaCameraBtn">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><rect x="3" y="6" width="18" height="14" rx="3" stroke="#38bdf8" stroke-width="2"/><circle cx="12" cy="13" r="3" stroke="#7dd3fc" stroke-width="2"/></svg>
          </span>
          <div class="action-tile-title">Remote camera</div>
          <div class="action-tile-sub">Capture photo to host folder</div>
        </button>

        <button type="button" class="action-tile" id="qaClipBtn">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><rect x="6" y="4" width="12" height="16" rx="2" stroke="#38bdf8" stroke-width="2"/><path d="M9 9h6M9 13h6" stroke="#7dd3fc" stroke-width="1.8" stroke-linecap="round"/></svg>
          </span>
          <div class="action-tile-title">Clipboard &amp; voice</div>
          <div class="action-tile-sub">Sync clipboard &amp; TTS alerts</div>
        </button>

        <button type="button" class="action-tile" id="qaPhoneBtBtn">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M6.6 10.8a15.1 15.1 0 006.6 6.6l2.2-2.2a1 1 0 011-.24c1.12.37 2.33.57 3.6.57a1 1 0 011 1V20a1 1 0 01-1 1C10.61 21 3 13.39 3 4a1 1 0 011-1h3.5a1 1 0 011 1c0 1.27.2 2.48.57 3.6a1 1 0 01-.25 1l-2.22 2.2z" stroke="#22c55e" stroke-width="1.9"/></svg>
          </span>
          <div class="action-tile-title">Phone &amp; Bluetooth</div>
          <div class="action-tile-sub">Dual-SIM dialer, USSD &amp; BT scan</div>
        </button>

        <button type="button" class="action-tile" id="qaLogsBtn">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M5 7h14M5 12h14M5 17h9" stroke="#38bdf8" stroke-width="2" stroke-linecap="round"/></svg>
          </span>
          <div class="action-tile-title">Service logs</div>
          <div class="action-tile-sub">Live traffic &amp; telemetry</div>
        </button>
      </div>

      <div class="toggle-pill-card" id="hostAwakeCard">
        <div class="svc-icon-cell">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="4" stroke="#38bdf8" stroke-width="2"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2" stroke="#38bdf8" stroke-width="2" stroke-linecap="round"/></svg>
          </span>
        </div>
        <div class="svc-info-cell">
          <div class="svc-title">Keep host screen awake</div>
          <div class="svc-sub">Prevents display sleep while connected</div>
        </div>
        <div class="svc-right-cell">
          <button type="button" class="btn btn-sm btn-slate" id="screenAwakeBtn">Screen Awake: OFF</button>
        </div>
      </div>

      <div class="sec-heading" id="toolsHeading">Tools</div>
      <div class="sec-sub" id="toolsSub">Instant remote triggers on host hardware</div>
      <div class="two-col-grid tools-grid" id="toolsGridWrap">
        <button type="button" class="action-tile" id="quickTorchTile">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M8 4h8l-1 5v11H9V9L8 4z" stroke="#fbbf24" stroke-width="2" stroke-linejoin="round"/></svg>
          </span>
          <div class="action-tile-title" id="quickTorchTitle">Flashlight</div>
          <div class="action-tile-sub" id="quickTorchSub">Tap to toggle host torch</div>
        </button>

        <button type="button" class="action-tile" id="quickRingTile">
          <span class="svc-badge">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none"><path d="M18 8a6 6 0 10-12 0c0 7-3 9-3 9h18s-3-2-3-9z" stroke="#38bdf8" stroke-width="2"/><path d="M10.3 21a2 2 0 003.4 0" stroke="#7dd3fc" stroke-width="2"/></svg>
          </span>
          <div class="action-tile-title" id="quickRingTitle">Find Host</div>
          <div class="action-tile-sub" id="quickRingSub">Sound ring alert on host</div>
        </button>
      </div>

      <!-- v3.0 Remote Server Admin Card -->
      <div class="util-card ctrl-card-gap" id="adminCard">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Remote Server Admin</span>
            <span class="player-badge playing" id="adminVersionLabel">v${escapeHtml(BuildConfig.VERSION_NAME)}</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-slate" id="adminRefreshLogsBtn">Refresh</button>
            <button type="button" class="btn btn-sm btn-red" id="adminRestartBtn">Restart Server</button>
          </div>
        </div>
        <div class="util-well">
          <div class="util-label">Power &amp; Radio Locks</div>
          <button type="button" class="btn btn-sm btn-slate" id="adminWakeBtn">CPU Wake: --</button>
          <button type="button" class="btn btn-sm btn-slate" id="adminWifiBtn">Wi-Fi Lock: --</button>
          <button type="button" class="btn btn-sm btn-slate" id="adminScreenBtn">Screen Awake: --</button>
          <div class="util-note" id="adminStatusNote">Toggle server locks, update battery protection, or inspect live traffic logs remotely.</div>
        </div>
        <div class="util-well">
          <div class="util-label">Low-Battery Auto-Protect Rule</div>
          <table class="ctrl-row-table">
            <tr>
              <td style="width:36%;">
                <select id="adminBatteryThreshold" class="select-input">
                  <option value="0">Off</option>
                  <option value="10">Below 10%</option>
                  <option value="15">Below 15%</option>
                  <option value="20">Below 20%</option>
                  <option value="25">Below 25%</option>
                </select>
              </td>
              <td style="width:40%;">
                <select id="adminBatteryAction" class="select-input">
                  <option value="stop_server">Stop Server</option>
                  <option value="screen_only">Screen Awake Off</option>
                </select>
              </td>
              <td style="width:24%;text-align:right;padding-right:0;">
                <button type="button" class="btn btn-sm btn-green" id="adminApplyBatteryBtn" style="margin:0;">Save Rule</button>
              </td>
            </tr>
          </table>
        </div>
        <div class="util-label">Recent Server Log</div>
        <div class="admin-log-box" id="adminLogBox">Loading server admin status...</div>
      </div>
    </div>

    <!-- TAB 2: FILES (Breadcrumbs, Search, New Folder, Upload, List/Grid Explorer) -->
    <div id="tabFilesPanel" style="display:none;">
      <div class="split-grid">
        <div class="split-col-main">
          <div class="card">
            <div class="section-head">
              <span class="card-title">Browse, Create &amp; Search</span>
              <span class="section-hint">Navigate folders, create directories, or search</span>
            </div>
            <div class="drives-bar" id="drivesSwitcherBar">
              <div class="drives-bar-table">
                <div class="drives-bar-left" id="drivePillsContainer">
                  <span class="section-hint">Detecting storage drives...</span>
                </div>
                <div class="drives-bar-right">
                  <button type="button" class="btn btn-sm btn-slate" id="refreshDrivesBtn" style="margin:0;">Refresh Drives</button>
                </div>
              </div>
            </div>
            <div class="fav-strip" id="favFoldersBar" style="display:none;"></div>
            <table class="form-table" style="margin-bottom:4px;">
              <tr>
                <td><div class="crumbs" id="breadcrumbBar" style="margin-bottom:0;"></div></td>
                <td class="act-cell" style="padding-left:6px;white-space:nowrap;">
                  <button type="button" class="btn btn-sm btn-slate" id="pinCurrentFolderBtn" style="margin:0;">Pin Folder</button>
                </td>
              </tr>
            </table>
            <table class="form-table">
              <tr>
                <td>
                  <input type="text" id="searchInput" class="txt-input" placeholder="Search files or folders by name...">
                </td>
                <td class="act-cell" style="padding-left:6px;">
                  <button type="button" class="btn" id="searchBtn">Search</button>
                  <button type="button" class="btn btn-slate" id="resetBtn">Reset</button>
                </td>
              </tr>
            </table>
            <table class="form-table" id="newFolderFormTable">
              <tr>
                <td>
                  <input type="text" id="newFolderInput" class="txt-input" placeholder="New folder name in current directory...">
                </td>
                <td class="act-cell" style="padding-left:6px;">
                  <button type="button" class="btn btn-green" id="newFolderBtn">New Folder</button>
                  <button type="button" class="btn btn-slate" id="newTextFileBtn" style="margin-left:4px;">New Text File</button>
                </td>
              </tr>
            </table>
            <div class="filter-pill-row" id="browseFilterRow" style="margin-top:8px;">
              <button type="button" class="filter-pill-btn active" data-browse-filter="all" id="bfAllBtn">All</button>
              <button type="button" class="filter-pill-btn" data-browse-filter="folders" id="bfFoldersBtn">Subfolders</button>
              <button type="button" class="filter-pill-btn" data-browse-filter="images" id="bfImagesBtn">Photos</button>
              <button type="button" class="filter-pill-btn" data-browse-filter="videos" id="bfVideosBtn">Videos</button>
              <button type="button" class="filter-pill-btn" data-browse-filter="audio" id="bfAudioBtn">Music</button>
              <button type="button" class="btn btn-sm btn-slate" id="bfRecursiveBtn" style="margin-left:4px;margin-bottom:0;">Recursive Search: OFF</button>
            </div>
          </div>
        </div>

        <div class="split-col-side" id="uploadFormCard">
          <div class="card">
            <div class="section-head">
              <span class="card-title">Upload Files</span>
              <span class="section-hint">Saves into current folder</span>
            </div>
            <div class="upload-well">
              <form id="uploadForm" method="POST" enctype="multipart/form-data">
                <input type="file" id="fileInput" name="file" class="file-input" multiple>
                <button type="submit" class="btn" id="uploadBtn">Upload</button>
              </form>
              <div class="upload-prog-box" id="uploadProgBox">
                <div class="upload-prog-bg">
                  <div class="upload-prog-fill" id="uploadProgFill"></div>
                </div>
              </div>
            </div>
            <div class="status-line" id="statusLine">Ready on Wi-Fi host.</div>
          </div>
        </div>
      </div>

      <div class="card table-card">
        <div class="explorer-head">
          <div class="explorer-head-table">
            <div class="explorer-head-left">
              <span class="card-title">Files &amp; Folders</span>
              <span class="count-pill" id="itemCountBadge">0 items</span>
              <span class="section-hint" id="filesAudioHint">Tap folder to open &bull; Tap audio to play on host</span>
            </div>
            <div class="explorer-head-right">
              <span class="audio-target-group">
                <span class="audio-target-lbl">Audio:</span>
                <button type="button" class="btn btn-sm btn-slate" id="audioTargetBrowserBtn">Browser UI</button>
                <button type="button" class="btn btn-sm btn-active" id="audioTargetHostBtn">Host</button>
              </span>
              <button type="button" class="btn btn-sm btn-active" id="viewListBtn">List</button>
              <button type="button" class="btn btn-sm btn-slate" id="viewGridBtn">Grid</button>
              <a class="btn btn-sm btn-slate" id="downloadFilesZipBtn" href="/download-zip?path=%2F">Download Folder ZIP</a>
            </div>
          </div>
        </div>
        <div class="batch-bar" id="batchActionBar">
          <button type="button" class="btn btn-sm btn-slate" id="batchSelectAllBtn">Select All</button>
          <button type="button" class="btn btn-sm btn-slate" id="batchSelectFilesBtn">Files Only</button>
          <button type="button" class="btn btn-sm btn-slate" id="batchClearBtn">Clear</button>
          <span class="batch-count-pill" id="batchCountLabel">0 selected</span>
          <button type="button" class="btn btn-sm btn-slate disabled-btn" id="batchShareBtn" disabled="disabled">Share</button>
          <button type="button" class="btn btn-sm btn-slate disabled-btn" id="batchCopyBtn" disabled="disabled">Copy Selected</button>
          <button type="button" class="btn btn-sm btn-slate disabled-btn" id="batchMoveBtn" disabled="disabled">Move Selected</button>
          <button type="button" class="btn btn-sm disabled-btn" id="batchZipBtn" disabled="disabled">Download Selected ZIP</button>
          <button type="button" class="btn btn-sm btn-red disabled-btn" id="batchDeleteBtn" disabled="disabled">Delete Selected</button>
          <form id="batchZipForm" method="POST" action="/batch-zip" style="display:none;"></form>
        </div>
        <div class="table-scroll" id="fileTableWrap">
          <table class="data-table">
            <thead>
              <tr>
                <th class="batch-chk-cell"><input type="checkbox" id="batchHeaderChk" class="batch-chk" title="Select all"></th>
                <th>Name</th>
                <th class="meta-cell">Size</th>
                <th class="meta-cell">Modified</th>
                <th class="act-cell">Actions</th>
              </tr>
            </thead>
            <tbody id="fileListBody"></tbody>
          </table>
        </div>
        <div class="grid-wrap" id="fileGridWrap"></div>
      </div>
    </div>

    <!-- TAB 3: CONTROLS (Host Audio Player + Remote Host Controls Deck) -->
    <div id="tabControlsPanel" style="display:none;">
      <div class="player-card" id="hostAudioCard">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Host Audio Player</span>
            <span class="player-badge" id="audioStateBadge">IDLE</span>
            <span class="section-hint" id="audioQueueLabel"></span>
          </div>
          <div class="player-head-right">
            <span class="audio-target-group">
              <span class="audio-target-lbl">Play in:</span>
              <button type="button" class="btn btn-sm btn-slate" id="ctrlAudioTargetBrowserBtn">Browser UI</button>
              <button type="button" class="btn btn-sm btn-active" id="ctrlAudioTargetHostBtn">Host</button>
            </span>
            <span class="vol-group">
              <button type="button" class="btn btn-sm btn-slate" id="audioVolDownBtn">Vol -</button>
              <span class="vol-label" id="audioVolLabel">Vol: --%</span>
              <button type="button" class="btn btn-sm btn-slate" id="audioVolUpBtn">Vol +</button>
            </span>
          </div>
        </div>

        <div class="player-well">
          <div class="player-info-table">
            <div class="player-track-cell">
              <div class="player-track-name" id="audioTrackName">No audio playing on host device</div>
            </div>
            <div class="player-time-cell">
              <span class="player-time" id="audioTimeLabel">00:00 / 00:00</span>
            </div>
          </div>
          <div class="audio-prog-track" id="audioProgTrack" title="Tap to seek">
            <div class="audio-prog-fill" id="audioProgFill"></div>
          </div>
        </div>

        <div class="player-controls">
          <button type="button" class="btn btn-green" id="playMusicBtn">Play Music</button>
          <button type="button" class="btn" id="audioToggleBtn">Play / Pause</button>
          <span class="ctrl-divider"></span>
          <button type="button" class="btn btn-sm btn-slate" id="audioPrevBtn">&lt;&lt; Prev</button>
          <button type="button" class="btn btn-sm btn-slate" id="audioBackBtn">-15s</button>
          <button type="button" class="btn btn-sm btn-slate" id="audioFwdBtn">+15s</button>
          <button type="button" class="btn btn-sm btn-slate" id="audioNextBtn">Next &gt;&gt;</button>
          <button type="button" class="btn btn-sm btn-red" id="audioStopBtn">Stop</button>
          <span class="ctrl-divider"></span>
          <button type="button" class="btn btn-sm btn-slate" id="audioShuffleBtn">Shuffle: OFF</button>
          <button type="button" class="btn btn-sm btn-slate" id="audioRepeatBtn">Repeat: OFF</button>
          <button type="button" class="btn btn-sm btn-slate" id="audioQueueToggleBtn">Queue</button>
          <span class="ctrl-divider"></span>
          <select id="audioSleepSelect" class="select-input sleep-select" title="Sleep timer">
            <option value="0">Sleep: Off</option>
            <option value="15">Sleep: 15m</option>
            <option value="30">Sleep: 30m</option>
            <option value="45">Sleep: 45m</option>
            <option value="60">Sleep: 60m</option>
            <option value="90">Sleep: 90m</option>
          </select>
          <span class="sleep-pill" id="audioSleepBadge" style="display:none;"></span>
        </div>

        <div class="queue-drawer" id="audioQueueDrawer">
          <div class="queue-empty">Loading queue...</div>
        </div>
      </div>

      <div class="util-card" id="hostUtilitiesCard">
        <div class="player-head-table" style="margin-bottom:0;">
          <div class="player-head-left">
            <span class="card-title">Remote Host Controls</span>
            <span class="player-badge" id="hostStatusBadge">READY</span>
            <span class="section-hint">Find phone, volumes, ringer, alerts, clipboard, voice &amp; snapshot</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-slate" id="hostToolsToggleBtn">Hide Tools</button>
          </div>
        </div>

        <div class="util-body" id="hostUtilitiesBody">
          <div class="split-grid util-split">
            <div class="util-col-left">
              <div class="util-well">
                <div class="util-label">Find Host &amp; Screen Wake</div>
                <button type="button" class="btn btn-sm btn-slate" id="torchBtn">Flashlight: OFF</button>
                <button type="button" class="btn btn-sm btn-amber" id="ringBtn">Ring Host</button>
                <button type="button" class="btn btn-sm btn-slate" id="vibrateBtn">Vibrate</button>
                <button type="button" class="btn btn-sm btn-slate" id="screenAwakeCtrlBtn">Screen Awake: OFF</button>
              </div>
              <div class="util-well">
                <div class="util-label">Volumes &amp; Ringer Mode</div>
                <div class="stream-row">
                  <div class="stream-name">Media</div>
                  <div class="stream-bar-cell"><div class="stream-bar-bg"><div class="stream-bar-fill" id="mediaBarFill" style="width:50%;"></div></div></div>
                  <div class="stream-act-cell">
                    <button type="button" class="btn btn-sm btn-slate" id="mediaVolDownBtn">-</button>
                    <span class="vol-label" id="mediaVolPct" style="padding:0 3px;">--%</span>
                    <button type="button" class="btn btn-sm btn-slate" id="mediaVolUpBtn">+</button>
                  </div>
                </div>
                <div class="stream-row">
                  <div class="stream-name">Ring</div>
                  <div class="stream-bar-cell"><div class="stream-bar-bg"><div class="stream-bar-fill" id="ringBarFill" style="width:50%;"></div></div></div>
                  <div class="stream-act-cell">
                    <button type="button" class="btn btn-sm btn-slate" id="ringVolDownBtn">-</button>
                    <span class="vol-label" id="ringVolPct" style="padding:0 3px;">--%</span>
                    <button type="button" class="btn btn-sm btn-slate" id="ringVolUpBtn">+</button>
                  </div>
                </div>
                <div class="stream-row">
                  <div class="stream-name">Alarm</div>
                  <div class="stream-bar-cell"><div class="stream-bar-bg"><div class="stream-bar-fill" id="alarmBarFill" style="width:50%;"></div></div></div>
                  <div class="stream-act-cell">
                    <button type="button" class="btn btn-sm btn-slate" id="alarmVolDownBtn">-</button>
                    <span class="vol-label" id="alarmVolPct" style="padding:0 3px;">--%</span>
                    <button type="button" class="btn btn-sm btn-slate" id="alarmVolUpBtn">+</button>
                  </div>
                </div>
                <div style="margin-top:6px;">
                  <button type="button" class="btn btn-sm btn-slate" id="ringerNormalBtn">Normal</button>
                  <button type="button" class="btn btn-sm btn-slate" id="ringerVibrateBtn">Vibrate</button>
                  <button type="button" class="btn btn-sm btn-slate" id="ringerSilentBtn">Silent</button>
                </div>
                <div class="vol-profile-row">
                  <span class="vol-profile-lbl">Presets:</span>
                  <button type="button" class="btn btn-sm btn-slate" id="volProfileMuteBtn">Mute</button>
                  <button type="button" class="btn btn-sm btn-slate" id="volProfileNightBtn">Night</button>
                  <button type="button" class="btn btn-sm btn-slate" id="volProfileNormalBtn">Normal</button>
                  <button type="button" class="btn btn-sm btn-slate" id="volProfileLoudBtn">Loud</button>
                </div>
                <div class="util-note" id="ringerNoteLabel">Adjust individual audio streams or apply a volume preset.</div>
              </div>
              <div class="util-well">
                <div class="util-label">Remote Camera Snapshot</div>
                <select id="snapLensSelect" class="select-input">
                  <option value="back">Back Camera</option>
                  <option value="front">Front Camera</option>
                </select>
                <button type="button" class="btn btn-sm btn-slate" id="snapFlashBtn">Flash: OFF</button>
                <button type="button" class="btn btn-sm btn-green" id="snapBtn">Take Photo</button>
                <button type="button" class="btn btn-sm" id="viewLastSnapBtn" style="display:none;">View Photo</button>
                <div class="util-note" id="snapNoteLabel">Saves JPEG into current folder (host Camera permission needed).</div>
              </div>
              <div class="util-well">
                <div class="util-label">Remote Navigation Bridge <span class="tier-badge tier-elev">ELEVATED_OPTIONAL</span></div>
                <div style="margin-bottom:6px;">
                  <button type="button" class="btn btn-sm btn-slate" id="a11yBackBtn">Back</button>
                  <button type="button" class="btn btn-sm btn-slate" id="a11yHomeBtn">Home</button>
                  <button type="button" class="btn btn-sm btn-slate" id="a11yRecentsBtn">Recents</button>
                  <button type="button" class="btn btn-sm btn-slate" id="a11yNotifBtn">Notifs</button>
                </div>
                <table class="form-table">
                  <tr>
                    <td>
                      <input type="text" id="a11yClickInput" class="txt-input" placeholder="Visible button text to tap...">
                    </td>
                    <td class="act-cell" style="padding-left:6px;white-space:nowrap;">
                      <button type="button" class="btn btn-sm btn-slate" id="a11yClickBtn" style="margin-bottom:0;">Tap</button>
                    </td>
                  </tr>
                </table>
                <div class="util-note" id="a11yNoteLabel">Optional AccessibilityService bridge. Checking host status...</div>
              </div>
            </div>

            <div class="util-col-right">
              <div class="util-well">
                <div class="util-label">Shared Wi-Fi Clipboard Sync</div>
                <textarea id="clipboardInput" class="txt-input" rows="2" placeholder="Paste or pull clipboard text between browser and host..."></textarea>
                <div style="margin-top:6px;">
                  <button type="button" class="btn btn-sm btn-slate" id="pullClipBtn">Pull from Host</button>
                  <button type="button" class="btn btn-sm" id="pushClipBtn">Push to Host</button>
                </div>
                <div class="util-note" id="clipboardNoteLabel">Sync snippets in either direction over Wi-Fi.</div>
              </div>
              <div class="util-well">
                <div class="util-label">Speak Text Aloud on Host (TTS)</div>
                <table class="form-table">
                  <tr>
                    <td>
                      <input type="text" id="ttsInput" class="txt-input" placeholder="Type announcement for host speaker...">
                    </td>
                    <td class="act-cell" style="padding-left:6px;">
                      <button type="button" class="btn btn-sm btn-green" id="ttsSpeakBtn">Speak</button>
                      <button type="button" class="btn btn-sm btn-red" id="ttsStopBtn">Silence</button>
                    </td>
                  </tr>
                </table>
              </div>
              <div class="util-well">
                <div class="util-label">Send Alert Banner to Host Screen</div>
                <table class="form-table">
                  <tr>
                    <td>
                      <input type="text" id="alertTitleInput" class="txt-input" placeholder="Alert title (optional)">
                    </td>
                  </tr>
                  <tr>
                    <td>
                      <input type="text" id="alertMsgInput" class="txt-input" placeholder="Message to pop on host screen...">
                    </td>
                  </tr>
                </table>
                <div style="margin-top:6px;">
                  <button type="button" class="btn btn-sm btn-amber" id="sendAlertBtn">Send Alert</button>
                  <button type="button" class="btn btn-sm btn-slate" id="clearAlertBtn">Dismiss Alert</button>
                </div>
                <div class="util-note" id="alertNoteLabel">Displays a heads-up notification and in-app banner on the host device.</div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- v3.0 Display Controls, App Launcher & GPS Location Finder -->
      <div class="util-card ctrl-card-gap" id="displayCard">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Display Controls</span>
            <span class="player-badge" id="displayPermBadge">CHECKING</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-slate" id="displayRefreshBtn">Refresh</button>
          </div>
        </div>
        <div class="util-well">
          <div class="util-label">Screen Brightness (<span id="displayBrightnessVal">--</span>%)</div>
          <table class="ctrl-row-table">
            <tr>
              <td><input type="range" id="displayBrightnessRange" class="bright-slider" min="0" max="100" value="50"></td>
              <td style="width:90px;text-align:right;padding-right:0;">
                <button type="button" class="btn btn-sm btn-green" id="displayBrightnessApplyBtn" style="margin:0;">Apply</button>
              </td>
            </tr>
          </table>
          <div style="margin-top:8px;">
            <button type="button" class="btn btn-sm btn-slate" id="displayAutoBrightBtn">Auto-Brightness: --</button>
            <button type="button" class="btn btn-sm btn-slate" id="displayAutoRotateBtn">Auto-Rotate: --</button>
          </div>
          <table class="ctrl-row-table" style="margin-top:6px;">
            <tr>
              <td style="width:36%;font-size:12px;color:#9bb1cb;">Screen Timeout</td>
              <td>
                <select id="displayTimeoutSelect" class="select-input">
                  <option value="15000">15 seconds</option>
                  <option value="30000">30 seconds</option>
                  <option value="60000">1 minute</option>
                  <option value="120000">2 minutes</option>
                  <option value="300000">5 minutes</option>
                  <option value="600000">10 minutes</option>
                  <option value="1800000">30 minutes</option>
                </select>
              </td>
            </tr>
          </table>
          <div class="util-note" id="displayNoteLabel">Enable Modify System Settings in LAN FileBox &rarr; Settings to control display remotely.</div>
        </div>
      </div>

      <div class="util-card ctrl-card-gap" id="appsCard">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Host App Launcher</span>
            <span class="player-badge" id="appsCountBadge">0</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-slate" id="appsRefreshBtn">Load Apps</button>
          </div>
        </div>
        <table class="form-table">
          <tr>
            <td><input type="text" id="appSearchInput" class="txt-input" placeholder="Search installed apps by name or package..."></td>
            <td class="act-cell" style="padding-left:6px;">
              <button type="button" class="btn btn-sm" id="appSearchBtn">Filter</button>
            </td>
          </tr>
        </table>
        <div class="util-note" id="appsNoteLabel">Tap Launch to open an app directly on the host Android phone.</div>
        <div class="apps-list-box" id="appsListBox">
          <div class="queue-empty">Tap Load Apps to view installed host apps.</div>
        </div>
      </div>

      <div class="util-card ctrl-card-gap" id="locationCard">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">GPS Location Finder</span>
            <span class="player-badge" id="locationStatusBadge">IDLE</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-green" id="locateNowBtn">Locate Now</button>
          </div>
        </div>
        <div class="loc-coords-box" id="locationResultBox">Tap Locate Now to fetch the host phone's GPS coordinates.</div>
        <div style="margin-top:8px;">
          <button type="button" class="btn btn-sm btn-slate" id="copyCoordsBtn" style="display:none;">Copy Coordinates</button>
          <a href="#" id="openMapsLink" target="_blank" class="btn btn-sm" style="display:none;text-decoration:none;">Open in Maps</a>
        </div>
      </div>
    </div>

    <!-- TAB 4: PHONE & BLUETOOTH (iPad-Style Phone App with SIM 1/2 + USSD + Contacts + Bluetooth Controls) -->
    <div id="tabPhoneBtPanel" style="display:none;">
      <div class="phone-bt-split">
        <!-- LEFT COLUMN: iPad Phone App -->
        <div class="phone-col">
          <div class="phone-shell">
            <div class="player-head-table">
              <div class="player-head-left">
                <span class="card-title">Host Phone</span>
                <span class="player-badge" id="phoneCallStateBadge">IDLE</span>
              </div>
              <div class="player-head-right">
                <button type="button" class="btn btn-sm btn-slate" id="phoneRefreshBtn">Sync Phone</button>
              </div>
            </div>

            <div class="phone-audio-banner">
              <svg width="13" height="13" viewBox="0 0 24 24" fill="none" style="vertical-align:middle;margin-right:5px;"><path d="M6.6 10.8a15.1 15.1 0 006.6 6.6l2.2-2.2a1 1 0 011-.24c1.12.37 2.33.57 3.6.57a1 1 0 011 1V20a1 1 0 01-1 1C10.61 21 3 13.39 3 4a1 1 0 011-1h3.5a1 1 0 011 1c0 1.27.2 2.48.57 3.6a1 1 0 01-.25 1l-2.22 2.2z" stroke="#86efac" stroke-width="2"/></svg>
              Call audio stays on host phone (not streamed to browser)
            </div>

            <div class="sim-bar" id="simSelectorBar">
              <div class="sim-cell"><button type="button" class="sim-btn active" id="simFallback1Btn"><span class="sim-btn-title">SIM 1</span><span class="sim-btn-sub">Default</span></button></div>
              <div class="sim-cell"><button type="button" class="sim-btn" id="simFallback2Btn"><span class="sim-btn-title">SIM 2</span><span class="sim-btn-sub">Secondary</span></button></div>
            </div>

            <div class="phone-subbar">
              <div class="phone-subcell"><button type="button" class="phone-subbtn active" id="phoneSubKeypadBtn">Keypad</button></div>
              <div class="phone-subcell"><button type="button" class="phone-subbtn" id="phoneSubTodayBtn">Today (<span id="phoneTodayCount">0</span>)</button></div>
              <div class="phone-subcell"><button type="button" class="phone-subbtn" id="phoneSubRecentBtn">Recent (<span id="phoneRecentCount">0</span>)</button></div>
              <div class="phone-subcell"><button type="button" class="phone-subbtn" id="phoneSubContactsBtn">Contacts (<span id="phoneContactCount">0</span>)</button></div>
              <div class="phone-subcell"><button type="button" class="phone-subbtn" id="phoneSubSmsBtn">SMS</button></div>
            </div>

            <div id="phoneKeypadPane">
              <div class="dial-display-box">
                <input type="text" id="phoneDialInput" class="dial-display-input" placeholder="Enter number or *100#">
                <div class="dial-quick-row">
                  <button type="button" class="btn btn-sm btn-slate" id="phonePlusBtn">+ Prefix</button>
                  <button type="button" class="btn btn-sm btn-slate" id="phoneUssdBtn">*100#</button>
                  <button type="button" class="btn btn-sm btn-slate" id="phoneClearDialBtn">Clear</button>
                </div>
              </div>

              <table class="keypad-table">
                <tr>
                  <td><button type="button" class="kp-key" data-kp="1"><span class="kp-main">1</span><span class="kp-sub">&nbsp;</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="2"><span class="kp-main">2</span><span class="kp-sub">ABC</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="3"><span class="kp-main">3</span><span class="kp-sub">DEF</span></button></td>
                </tr>
                <tr>
                  <td><button type="button" class="kp-key" data-kp="4"><span class="kp-main">4</span><span class="kp-sub">GHI</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="5"><span class="kp-main">5</span><span class="kp-sub">JKL</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="6"><span class="kp-main">6</span><span class="kp-sub">MNO</span></button></td>
                </tr>
                <tr>
                  <td><button type="button" class="kp-key" data-kp="7"><span class="kp-main">7</span><span class="kp-sub">PQRS</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="8"><span class="kp-main">8</span><span class="kp-sub">TUV</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="9"><span class="kp-main">9</span><span class="kp-sub">WXYZ</span></button></td>
                </tr>
                <tr>
                  <td><button type="button" class="kp-key" data-kp="*"><span class="kp-main">*</span><span class="kp-sub">USSD</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="0"><span class="kp-main">0</span><span class="kp-sub">+</span></button></td>
                  <td><button type="button" class="kp-key" data-kp="#"><span class="kp-main">#</span><span class="kp-sub">CODE</span></button></td>
                </tr>
                <tr>
                  <td><button type="button" class="kp-aux-btn" id="phoneSaveQuickBtn">+ Save</button></td>
                  <td>
                    <button type="button" class="kp-call-btn" id="phoneCallBtn" title="Call on Host Phone">
                      <svg width="26" height="26" viewBox="0 0 24 24" fill="none"><path d="M6.6 10.8a15.1 15.1 0 006.6 6.6l2.2-2.2a1 1 0 011-.24c1.12.37 2.33.57 3.6.57a1 1 0 011 1V20a1 1 0 01-1 1C10.61 21 3 13.39 3 4a1 1 0 011-1h3.5a1 1 0 011 1c0 1.27.2 2.48.57 3.6a1 1 0 01-.25 1l-2.22 2.2z" fill="#ffffff"/></svg>
                    </button>
                  </td>
                  <td><button type="button" class="kp-aux-btn" id="phoneBackBtn">&larr;</button></td>
                </tr>
              </table>
            </div>

            <div id="phoneTodayPane" style="display:none;">
              <div class="alert-banner-warn" id="callLogPermBanner" style="display:none;">
                Call Log permission not granted yet. Open <strong>LAN FileBox</strong> on the host phone and tap <strong>Grant</strong> in Phone &amp; BT to load all of today's calls.
              </div>
              <div class="filter-pill-row" id="todayCallsFilterRow">
                <button type="button" class="filter-pill-btn active" data-call-filter="all" id="callFilterAllBtn">All (0)</button>
                <button type="button" class="filter-pill-btn" data-call-filter="missed" id="callFilterMissedBtn">Missed (0)</button>
                <button type="button" class="filter-pill-btn" data-call-filter="incoming" id="callFilterIncomingBtn">Incoming (0)</button>
                <button type="button" class="filter-pill-btn" data-call-filter="outgoing" id="callFilterOutgoingBtn">Outgoing (0)</button>
                <button type="button" class="btn btn-sm btn-slate" id="todayCallsRefreshBtn" style="float:right;margin-bottom:4px;">Refresh</button>
              </div>
              <div class="contact-list-box" id="phoneTodayList">
                <div class="queue-empty">Loading today's call log...</div>
              </div>
            </div>

            <div id="phoneRecentPane" style="display:none;">
              <div style="text-align:right;margin-bottom:8px;">
                <button type="button" class="btn btn-sm btn-slate" id="clearCallHistoryBtn">Clear History</button>
              </div>
              <div class="contact-list-box" id="phoneRecentList">
                <div class="queue-empty">No recent calls placed yet.</div>
              </div>
            </div>

            <div id="phoneContactsPane" style="display:none;">
              <div class="contact-mode-bar">
                <div class="contact-mode-cell"><button type="button" class="contact-mode-btn active" id="contactsModeHostBtn">Host Contacts (100/pg)</button></div>
                <div class="contact-mode-cell"><button type="button" class="contact-mode-btn" id="contactsModeSavedBtn">Saved Shortcuts</button></div>
              </div>
              <div id="hostContactsSection">
                <div class="alert-banner-warn" id="contactsPermBanner" style="display:none;">
                  Contacts permission not granted yet. Open <strong>LAN FileBox</strong> on the host phone and tap <strong>Grant</strong> in Phone &amp; BT to search all phone contacts.
                </div>
                <table class="form-table">
                  <tr>
                    <td><input type="text" id="hostContactSearchInput" class="txt-input" placeholder="Search 11,000+ host contacts by name or number..."></td>
                    <td class="act-cell" style="padding-left:6px;"><button type="button" class="btn btn-sm btn-slate" id="hostContactSearchBtn">Search</button></td>
                  </tr>
                </table>
                <div class="util-note" id="hostContactsSummary" style="margin:6px 0;">Type to search or browse 100 contacts per page.</div>
                <div class="contact-list-box" id="hostContactsList">
                  <div class="queue-empty">Open Host Contacts to load the first 100 entries.</div>
                </div>
                <div class="load-more-wrap">
                  <button type="button" class="btn btn-sm" id="hostContactsLoadMoreBtn" style="display:none;">Load Next 100</button>
                </div>
              </div>
              <div id="savedContactsSection" style="display:none;">
                <table class="form-table">
                  <tr>
                    <td><input type="text" id="contactSearchInput" class="txt-input" placeholder="Filter saved shortcuts..."></td>
                    <td class="act-cell" style="padding-left:6px;"><button type="button" class="btn btn-sm btn-green" id="toggleAddContactBtn">+ Add</button></td>
                  </tr>
                </table>
                <div class="util-well" id="addContactFormBox" style="display:none;">
                  <div class="util-label">Add In-App Contact</div>
                  <table class="form-table">
                    <tr><td><input type="text" id="newContactNameInput" class="txt-input" placeholder="Name (e.g. Home)"></td></tr>
                    <tr><td><input type="text" id="newContactNumInput" class="txt-input" placeholder="Number or code (e.g. +256... or *100#)"></td></tr>
                  </table>
                  <div style="margin-top:6px;">
                    <button type="button" class="btn btn-sm btn-green" id="saveContactBtn">Save Contact</button>
                    <button type="button" class="btn btn-sm btn-slate" id="cancelContactBtn">Cancel</button>
                  </div>
                </div>
                <div class="contact-list-box" id="phoneContactsList">
                  <div class="queue-empty">No contacts saved yet.</div>
                </div>
              </div>
            </div>

            <!-- v3.0 SMS Inbox & Sender Pane -->
            <div id="phoneSmsPane" style="display:none;">
              <div class="alert-banner-warn" id="smsPermBanner" style="display:none;">
                SMS permission is not granted yet. Open <strong>LAN FileBox &rarr; Settings &rarr; SMS Inbox &amp; Send Access</strong> on the host phone to read and send SMS remotely.
              </div>
              <div class="util-well">
                <div class="util-label">Compose SMS via Host SIM</div>
                <table class="form-table">
                  <tr><td><input type="text" id="smsToInput" class="txt-input" placeholder="Recipient phone number..."></td></tr>
                  <tr><td><textarea id="smsBodyInput" class="txt-input" rows="2" placeholder="Write SMS message..."></textarea></td></tr>
                </table>
                <div style="margin-top:6px;">
                  <button type="button" class="btn btn-sm btn-green" id="smsSendBtn">Send SMS</button>
                  <span class="section-hint" id="smsStatusNote" style="margin-left:6px;">Uses currently selected host SIM.</span>
                </div>
              </div>
              <table class="form-table">
                <tr>
                  <td><input type="text" id="smsSearchInput" class="txt-input" placeholder="Search SMS sender or message..."></td>
                  <td class="act-cell" style="padding-left:6px;">
                    <button type="button" class="btn btn-sm" id="smsSearchBtn">Search</button>
                    <button type="button" class="btn btn-sm btn-slate" id="smsRefreshBtn">Refresh</button>
                  </td>
                </tr>
              </table>
              <div class="util-note" id="smsSummaryLabel" style="margin-top:4px;">Loading SMS inbox...</div>
              <div class="sms-list-box" id="smsListContainer">
                <div class="queue-empty">No messages loaded yet.</div>
              </div>
              <div class="load-more-wrap">
                <button type="button" class="btn btn-sm btn-slate" id="smsLoadMoreBtn" style="display:none;">Load More</button>
              </div>
            </div>

            <div class="phone-status-note" id="phoneStatusNote">Ready to dial via host phone.</div>
          </div>
        </div>

        <!-- RIGHT COLUMN: Host Bluetooth Manager -->
        <div class="bt-col">
          <div class="phone-shell">
            <div class="player-head-table">
              <div class="player-head-left">
                <span class="card-title">Host Bluetooth</span>
                <span class="player-badge" id="btPowerBadge">CHECKING</span>
              </div>
              <div class="player-head-right">
                <button type="button" class="btn btn-sm btn-slate" id="btRefreshBtn">Refresh</button>
              </div>
            </div>

            <div class="util-well">
              <div class="util-label">Radio &amp; Discovery</div>
              <button type="button" class="btn btn-sm btn-green" id="btEnableBtn">Turn BT ON</button>
              <button type="button" class="btn btn-sm" id="btScanBtn">Scan Nearby</button>
              <button type="button" class="btn btn-sm btn-slate" id="btSettingsBtn">Host BT Settings</button>
              <div class="util-note" id="btNoteLabel">Manage paired devices or scan nearby hardware from the host phone.</div>
            </div>

            <div class="util-well">
              <div class="util-label">Previously Paired Devices (<span id="btPairedCount">0</span>)</div>
              <div id="btPairedList">
                <div class="queue-empty">No paired devices loaded.</div>
              </div>
            </div>

            <div class="util-well" style="margin-bottom:0;">
              <div class="util-label">Available Nearby Devices (<span id="btNearbyCount">0</span>)</div>
              <div id="btNearbyList">
                <div class="queue-empty">Tap Scan Nearby to search for surrounding Bluetooth devices.</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- TAB 5: ALERTS (Device Notifications with Full Metadata, Filter & Remote Dismiss) -->
    <div id="tabAlertsPanel" style="display:none;">
      <div class="card">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Host Device Notifications</span>
            <span class="player-badge" id="alertsStatusBadge">CHECKING</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-slate" id="alertRefreshBtn">Refresh</button>
            <button type="button" class="btn btn-sm btn-red" id="alertClearAllBtn">Clear Dismissible</button>
          </div>
        </div>

        <div class="alert-banner-warn" id="alertsAccessBanner" style="display:none;">
          Notification Listener Access is disabled on the host phone. Open <strong>LAN FileBox &rarr; Settings &rarr; Notification Listener Access</strong> and enable <strong>LAN FileBox Alerts Bridge</strong> to view and dismiss device notifications remotely.
        </div>

        <table class="form-table" style="margin-bottom:8px;">
          <tr>
            <td style="width:45%;padding-right:6px;">
              <input type="text" id="alertSearchInput" class="txt-input" placeholder="Search title, text, channel, app...">
            </td>
            <td style="width:35%;padding-right:6px;">
              <select id="alertAppFilter" class="alert-filter-select">
                <option value="">All Apps</option>
              </select>
            </td>
            <td style="width:20%;text-align:right;white-space:nowrap;">
              <button type="button" class="btn btn-sm btn-slate" id="alertClearableBtn" style="margin-bottom:0;">Clearable: OFF</button>
            </td>
          </tr>
        </table>
        <div class="util-note" id="alertsSummaryNote" style="margin-bottom:10px;">Loading host notifications...</div>
        <div id="alertsListContainer">
          <div class="queue-empty">No notifications loaded yet.</div>
        </div>
      </div>
    </div>

    <!-- TAB 6: DIAGNOSTICS (Live Service/Permission Chips & Capability Tiers) -->
    <div id="tabDiagnosticsPanel" style="display:none;">
      <div class="card">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Host Diagnostics &amp; Capabilities</span>
            <span class="player-badge" id="diagStatusBadge">CHECKING</span>
          </div>
          <div class="player-head-right">
            <button type="button" class="btn btn-sm btn-slate" id="diagRefreshBtn">Refresh</button>
          </div>
        </div>
        <div class="diag-banner-note" id="diagAiChangeBanner" style="display:none;"></div>
        <div class="diag-chip-wrap" id="diagChipsContainer">
          <div class="queue-empty">Loading diagnostics...</div>
        </div>
        <div class="util-label" style="margin-top:10px;">Capability Tiers (Honest API Matrix)</div>
        <table class="diag-table">
          <thead>
            <tr>
              <th style="width:28%;">Capability</th>
              <th style="width:20%;">Tier</th>
              <th style="width:14%;">Status</th>
              <th style="width:38%;">Details / Setup</th>
            </tr>
          </thead>
          <tbody id="diagCapBody">
            <tr><td colspan="4" class="queue-empty">Loading capability matrix...</td></tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">About &amp; Developer Support</span>
          </div>
          <div class="player-head-right">
            <span class="player-badge">v${BuildConfig.VERSION_NAME}</span>
          </div>
        </div>
        <table class="info-table">
          <tr>
            <td class="info-label">Application</td>
            <td class="info-val">${DeveloperInfo.APP_NAME} (v${BuildConfig.VERSION_NAME})</td>
          </tr>
          <tr>
            <td class="info-label">Developer</td>
            <td class="info-val">${DeveloperInfo.DEVELOPER_NAME}</td>
          </tr>
          <tr>
            <td class="info-label">WhatsApp</td>
            <td class="info-val"><a href="${DeveloperInfo.WHATSAPP_URL}" target="_blank" rel="noopener">${DeveloperInfo.WHATSAPP_DISPLAY}</a></td>
          </tr>
          <tr>
            <td class="info-label">Email</td>
            <td class="info-val"><a href="${DeveloperInfo.EMAIL_URL}">${DeveloperInfo.EMAIL}</a></td>
          </tr>
          <tr>
            <td class="info-label">Website</td>
            <td class="info-val"><a href="${DeveloperInfo.WEBSITE_URL}" target="_blank" rel="noopener">${DeveloperInfo.WEBSITE_HOST}</a></td>
          </tr>
          <tr>
            <td class="info-label">GitHub</td>
            <td class="info-val"><a href="${DeveloperInfo.GITHUB_URL}" target="_blank" rel="noopener">${DeveloperInfo.GITHUB_HANDLE}</a></td>
          </tr>
        </table>
      </div>

      <div class="card">
        <div class="player-head-table">
          <div class="player-head-left">
            <span class="card-title">Report a Bug</span>
          </div>
          <div class="player-head-right">
            <span class="player-badge" id="reportEndpointBadge">SUPPORT</span>
          </div>
        </div>
        <div class="util-label" style="margin-bottom:4px;">Category</div>
        <select id="reportCategorySelect" class="select-input" style="width:100%;margin-bottom:8px;">
          <option value="Web UI">Web UI</option>
          <option value="Crash / Error">Crash / Error</option>
          <option value="USB / SD Drive">USB / SD Drive</option>
          <option value="AI Assistant">AI Assistant</option>
          <option value="Audio / Controls">Audio / Controls</option>
          <option value="Other">Other</option>
        </select>
        <div class="util-label" style="margin-bottom:4px;">Description</div>
        <textarea id="reportDescInput" class="text-input" rows="3" style="width:100%;margin-bottom:8px;" placeholder="Describe the issue or steps to reproduce..."></textarea>
        <div style="margin-bottom:8px;font-size:12px;color:#cbd5e1;">
          <label><input type="checkbox" id="reportIncludeDeviceChk" checked="checked"> Attach safe device summary (model, Android, country/locale, app opens)</label>
        </div>
        <div>
          <button type="button" class="btn btn-sm btn-blue" id="reportSubmitBtn">Send Bug Report</button>
          <a href="${DeveloperInfo.EMAIL_URL}" id="reportEmailFallbackLink" class="btn btn-sm btn-slate" style="text-decoration:none;display:inline-block;">Email Report</a>
          <a href="${DeveloperInfo.WHATSAPP_URL}" id="reportWhatsAppFallbackLink" target="_blank" rel="noopener" class="btn btn-sm btn-slate" style="text-decoration:none;display:inline-block;">WhatsApp Report</a>
        </div>
        <div id="reportStatusBox" class="report-status" style="display:none;"></div>
      </div>
    </div>$assistantPanelHtml
${ChessWebUiModule.HTML}

    <div class="footer-brand"><a href="#info" id="footerInfoLink" class="footer-link">${DeveloperInfo.APP_NAME} &bull; Created by ${DeveloperInfo.DEVELOPER_NAME} &mdash; Info &amp; Support</a></div>
  </div>
${ChessWebUiModule.PROMO_MODAL_HTML}

  <!-- Viewer Modal (Video with Subtitles & Maximize, Image, Text/PDF) with Download & Delete -->
  <div class="modal-bg" id="viewerModal">
    <div class="modal-panel" id="viewerModalPanel">
      <div class="modal-top">
        <div class="modal-title" id="viewerTitle">Viewer</div>
        <div class="modal-toolbar">
          <button type="button" class="btn btn-sm btn-slate" id="viewerPrevBtn" style="display:none;">&larr; Prev</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerNextBtn" style="display:none;">Next &rarr;</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerAutoPlayBtn" style="display:none;">Auto-Play: ON</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerStartOverBtn" style="display:none;">Start Over</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerSlideshowBtn" style="display:none;">Slideshow</button>
          <select id="viewerSlideIntervalSelect" class="select-input sleep-select" style="display:none;" title="Slideshow interval">
            <option value="3">3s</option>
            <option value="5" selected="selected">5s</option>
            <option value="8">8s</option>
            <option value="12">12s</option>
          </select>
          <button type="button" class="btn btn-sm btn-slate" id="viewerSlideLoopBtn" style="display:none;">Loop: ON</button>
          <button type="button" class="btn btn-sm btn-green" id="viewerPlayOnHostBtn" style="display:none;">Play on Host</button>
          <button type="button" class="btn btn-sm btn-slate" id="addSubtitleBtn" style="display:none;">Add Subtitle</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerMaxBtn" style="display:none;">Maximize</button>
          <button type="button" class="btn btn-sm btn-slate" id="toggleZoomBtn" style="display:none;">Toggle Fit / Full</button>
          <button type="button" class="btn btn-sm btn-green" id="viewerEditBtn" style="display:none;">Edit</button>
          <a class="btn btn-sm" id="viewerDownloadBtn" href="#" download>Download</a>
          <button type="button" class="btn btn-sm btn-red" id="viewerDeleteBtn">Delete</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerCloseBtn">Close</button>
        </div>
      </div>
      <div class="sub-picker" id="subtitlePickerBox">
        <div class="util-label" style="margin-bottom:5px;">Load Subtitles (.srt / .vtt)</div>
        <div class="sub-cand-list" id="subCandList"></div>
        <div>
          <input type="file" id="subLocalFileInput" accept=".srt,.vtt,text/vtt,text/plain" class="file-input" style="margin-bottom:4px;">
          <button type="button" class="btn btn-sm btn-red" id="clearSubtitleBtn">Clear Subtitle</button>
        </div>
      </div>
      <div class="modal-stage" id="viewerStage"></div>
    </div>
  </div>

  <!-- Web-Based Text Editor Modal -->
  <div class="move-modal-bg" id="textEditorModal" style="display:none;">
    <div class="text-editor-panel">
      <div class="text-editor-head">
        <span class="text-editor-badge" id="textEditorModeBadge">EDITING</span>
        <span class="text-editor-lang-badge" id="textEditorLangBadge">TXT</span>
        <input type="text" id="textEditorNameInput" class="text-editor-name-input" placeholder="e.g. notes.txt">
        <span class="text-editor-dirty" id="textEditorDirtyBadge">&bull; Unsaved</span>
        <button type="button" class="btn btn-sm btn-active" id="textEditorHlToggleBtn" style="margin:0;">Syntax</button>
        <button type="button" class="btn btn-sm btn-active" id="textEditorWrapToggleBtn" style="margin:0;">Wrap</button>
        <button type="button" class="btn btn-sm btn-slate" id="textEditorFindToggleBtn" style="margin:0;">Find</button>
        <button type="button" class="btn btn-sm btn-green" id="textEditorSaveBtn" style="margin:0;">Save</button>
        <button type="button" class="btn btn-sm btn-slate" id="textEditorCloseBtn" style="margin:0;">Close</button>
      </div>
      <div class="text-editor-meta">
        <span id="textEditorPathLabel">/</span>
        <span id="textEditorStats">1 line &bull; 0 chars &bull; 0 B</span>
      </div>
      <div class="text-editor-findbar" id="textEditorFindBar">
        <input type="text" id="textEditorFindInput" class="text-editor-find-input" placeholder="Find...">
        <input type="text" id="textEditorReplaceInput" class="text-editor-find-input" placeholder="Replace with...">
        <button type="button" class="btn btn-sm btn-slate" id="textEditorFindNextBtn" style="margin:0;">Next</button>
        <button type="button" class="btn btn-sm btn-slate" id="textEditorReplaceOneBtn" style="margin:0;">Replace</button>
        <button type="button" class="btn btn-sm btn-slate" id="textEditorReplaceAllBtn" style="margin:0;">All</button>
        <span class="text-editor-find-status" id="textEditorFindStatus"></span>
      </div>
      <div class="text-editor-shell">
        <div class="text-editor-gutter" id="textEditorGutter" aria-hidden="true">1</div>
        <div class="text-editor-stage">
          <pre class="text-editor-highlight" id="textEditorHighlight" aria-hidden="true"></pre>
          <textarea id="textEditorTextarea" class="text-editor-textarea hl-active" spellcheck="false" autocomplete="off" autocorrect="off" autocapitalize="off" placeholder="Write or edit text here..."></textarea>
        </div>
      </div>
      <div class="text-editor-status" id="textEditorStatus">Tip: Press Ctrl+S to save or Ctrl+F to find and replace.</div>
    </div>
  </div>

  <!-- Move Folder Picker Modal (Single & Batch, Same-Drive & Cross-Drive) -->
  <div class="move-modal-bg" id="moveModal" style="display:none;">
    <div class="move-modal-panel">
      <div class="player-head-table" style="margin-bottom:8px;">
        <div class="player-head-left">
          <span class="card-title" id="moveModalTitle">Move Items</span>
        </div>
        <div class="player-head-right">
          <button type="button" class="btn btn-sm btn-slate" id="moveCancelBtn" style="margin:0;">Cancel</button>
        </div>
      </div>
      <div class="util-note" id="moveSourceSummary" style="margin-bottom:8px;"></div>
      <table class="form-table" style="margin-bottom:8px;">
        <tr>
          <td style="width:110px;font-size:12px;color:#93acc6;white-space:nowrap;">Target Drive:</td>
          <td>
            <select id="moveDestDriveSelect" class="txt-input"></select>
          </td>
        </tr>
      </table>
      <div style="margin-bottom:4px;">
        <button type="button" class="btn btn-sm btn-slate" id="movePickerUpBtn" style="margin:0;">Up</button>
        <span class="move-picker-crumb" id="movePickerBreadcrumb">/</span>
      </div>
      <div class="move-dir-list" id="movePickerList">
        <div style="padding:12px;color:#8fa1b7;font-size:12px;">Loading folders...</div>
      </div>
      <table class="form-table" style="margin-top:8px;">
        <tr>
          <td>
            <input type="text" id="movePickerNewFolderInput" class="txt-input" placeholder="Create new folder inside target...">
          </td>
          <td class="act-cell" style="padding-left:6px;white-space:nowrap;">
            <button type="button" class="btn btn-sm btn-slate" id="movePickerMkdirBtn" style="margin:0;">New Folder</button>
          </td>
        </tr>
      </table>
      <div class="util-note" id="movePickerNote" style="margin-top:8px;">Choose the destination folder and tap Move Here.</div>
      <div style="margin-top:10px;text-align:right;">
        <button type="button" class="btn btn-green" id="moveConfirmBtn">Move Here</button>
      </div>
    </div>
  </div>

  <!-- Temporary Share Link Modal -->
  <div class="move-modal-bg" id="shareModal" style="display:none;">
    <div class="move-modal-panel">
      <div class="player-head-table" style="margin-bottom:8px;">
        <div class="player-head-left">
          <span class="card-title">Temporary Share Link</span>
        </div>
        <div class="player-head-right">
          <button type="button" class="btn btn-sm btn-slate" id="shareCancelBtn" style="margin:0;">Close</button>
        </div>
      </div>
      <div class="util-note" id="shareModalTargetLabel" style="margin-bottom:8px;">Target: /</div>
      <table class="form-table" style="margin-bottom:8px;">
        <tr>
          <td style="width:50%;padding-right:6px;">
            <div class="util-label">Expires In</div>
            <select id="shareTtlSelect" class="select-input">
              <option value="15">15 Minutes</option>
              <option value="60" selected="selected">1 Hour</option>
              <option value="1440">24 Hours</option>
              <option value="10080">7 Days</option>
            </select>
          </td>
          <td style="width:50%;padding-left:6px;">
            <div class="util-label">Max Uses</div>
            <select id="shareMaxUsesSelect" class="select-input">
              <option value="0" selected="selected">Unlimited</option>
              <option value="1">1 Use</option>
              <option value="5">5 Uses</option>
              <option value="20">20 Uses</option>
            </select>
          </td>
        </tr>
      </table>
      <div style="margin-bottom:10px;">
        <button type="button" class="btn btn-green" id="shareCreateBtn" style="margin:0;">Create Read-Only Share Link</button>
      </div>
      <div id="shareResultBox" class="util-well" style="display:none;margin-bottom:10px;">
        <div class="util-label">Shareable URL (works without PIN for this item only)</div>
        <table class="form-table">
          <tr>
            <td><input type="text" id="shareResultUrl" class="txt-input" readonly="readonly"></td>
            <td class="act-cell" style="padding-left:6px;white-space:nowrap;">
              <button type="button" class="btn btn-sm btn-slate" id="shareCopyBtn" style="margin:0;">Copy</button>
            </td>
          </tr>
        </table>
      </div>
      <div class="util-label">Active Share Links</div>
      <div class="move-dir-list" id="shareActiveList" style="max-height:160px;">
        <div style="padding:10px;color:#8fa1b7;font-size:12px;">No active share links.</div>
      </div>
    </div>
  </div>

  <!-- Persistent Audio Engine & Mini-Player Bar (survives tab switches) -->
  <audio id="persistentAudioEl" preload="metadata" style="display:none;"></audio>
  <div class="mini-player-bar" id="miniPlayerBar" style="display:none;">
    <div class="mini-prog-track" id="miniProgTrack" title="Tap to seek">
      <div class="mini-prog-fill" id="miniProgFill"></div>
    </div>
    <table class="mini-row-table">
      <tr>
        <td class="mini-info-cell">
          <div class="mini-title-line">
            <span class="player-badge playing" id="miniModeBadge" style="margin-right:6px;">BROWSER UI</span>
            <span id="miniTrackName">No track selected</span>
          </div>
          <div class="mini-meta-line">
            <span id="miniTimeLabel">00:00 / 00:00</span>
            <span id="miniQueueLabel" style="margin-left:8px;"></span>
            <span class="sleep-pill" id="miniSleepBadge" style="display:none;"></span>
          </div>
        </td>
        <td class="mini-ctrl-cell">
          <button type="button" class="btn btn-sm btn-slate" id="miniPrevBtn">&lt;&lt;</button>
          <button type="button" class="btn btn-sm btn-green" id="miniToggleBtn">Play</button>
          <button type="button" class="btn btn-sm btn-slate" id="miniNextBtn">&gt;&gt;</button>
          <button type="button" class="btn btn-sm btn-slate" id="miniShuffleBtn">Shuf</button>
          <button type="button" class="btn btn-sm btn-slate" id="miniRepeatBtn">Rep</button>
          <button type="button" class="btn btn-sm btn-slate" id="miniHandoffBtn">To Host</button>
          <button type="button" class="btn btn-sm btn-red" id="miniCloseBtn">Stop</button>
        </td>
      </tr>
    </table>
  </div>
${WhatsAppWebUiModule.HTML}
<script>
(function() {
  /* Strict ES5 only: var, function(){}, XMLHttpRequest */
  var currentPath = "$safePath";
  var CURRENT_USER_ROLE = "$safeRole";
  var isGuestRole = (CURRENT_USER_ROLE === "guest");
  var currentQuery = "";
  var browseFilterMode = "all";
  var browseRecursiveSearch = false;
  var shareTargetPath = "";
  var activeViewerPath = "";
  var activeViewerName = "";
  var textEditorMode = "save";
  var textEditorTargetPath = "/";
  var textEditorFileName = "";
  var textEditorInitialContent = "";
  var textEditorDirty = false;
  var textEditorSaving = false;
  var textEditorHighlightOn = true;
  var textEditorWrapOn = true;
  var textEditorFindOpen = false;
  var textEditorLastFindPos = 0;
  var queueDrawerOpen = false;
  var lastRenderedTrackPath = "";
  var snapFlashOn = false;
  var lastSnapPath = "";
  var lastSnapName = "";
  var hostToolsOpen = true;
  var activeTab = "overview";
  var hostGeminiEnabled = ${if (geminiEnabled) "true" else "false"};
  var hostProUnlocked = ${if (proUnlocked) "true" else "false"};
  window.__LANBOX_PRO_UNLOCKED__ = hostProUnlocked;
  function notifyWebProRequired(featureLabel) {
    var what = featureLabel || "this feature";
    var msg = "LAN FileBox Pro is required on the host phone to unlock " + what + ". Open the app on your phone to subscribe or start a trial.";
    setStatus(msg);
    return msg;
  }
  var activeDriveId = "internal";
  var drivesListCache = [];
  var moveSourceDrive = "internal";
  var moveModalMode = "move";
  var movePathsList = [];
  var pickerDriveId = "internal";
  var pickerPath = "/";
  var aiSubTab = "chat";
  var aiPureChatHistory = [];
  var aiPureChatBusy = false;
  var pendingAiConfirmToken = "";
  var aiBusy = false;
  var authReloadPending = false;
  var selectedPathsMap = {};
  var viewerAutoPlay = true;
  var activeRecentCalls = [];
  var activeCallLogFilter = "all";
  var callLogPollBusy = false;
  var contactsMode = "host";
  var hostContactsQuery = "";
  var hostContactsOffset = 0;
  var hostContactsTotal = 0;
  var hostContactsHasMore = false;
  var hostContactsItems = [];
  var hostContactsBusy = false;
  var hostContactDebounceTimer = null;
  var alertsPollBusy = false;
  var alertsClearableOnly = false;
  var alertsPkgFilter = "";
  var alertsExpandedKeys = {};
  var activeAlertsItems = [];
  var alertsSearchTimer = null;
  var smsOffset = 0;
  var smsTotal = 0;
  var smsHasMore = false;
  var smsItems = [];
  var smsBusy = false;
  var appsLoaded = false;
  var lastCoordsText = "";
  var displayAutoBrightCache = false;
  var displayAutoRotateCache = false;
  var adminLocksCache = { wake: true, wifi: true, screen: false };
  var audioPlaybackTarget = "host";
  var uiAudioQueue = [];
  var uiAudioIndex = -1;
  var uiAudioShuffle = false;
  var uiAudioRepeat = "off";
  var uiAudioPath = "";
  var uiAudioName = "";
  var uiAudioActive = false;
  var uiSleepEndsAtMs = 0;
  var uiSleepTimerHandle = null;
  var lastHostAudioStatus = null;
  var pendingHostSeekMs = 0;
  var favFolders = [];
  var mediaResumeMap = {};
  var lastResumeSaveMs = 0;
  var slideshowActive = false;
  var slideshowIntervalSec = 5;
  var slideshowLoop = true;
  var slideshowTimer = null;
  var alertsReplyDrafts = {};
  var lastAlertsSignature = "";
  var lastAlertsAppsSignature = "";
  var pendingAlertsData = null;
  var forceAlertsRerender = false;
  try {
    var savedAudioTarget = window.localStorage && window.localStorage.getItem("lanbox_audio_target");
    if (savedAudioTarget === "browser" || savedAudioTarget === "host") {
      audioPlaybackTarget = savedAudioTarget;
    }
    var savedFavRaw = window.localStorage && window.localStorage.getItem("lanbox_fav_folders");
    if (savedFavRaw) {
      var parsedFav = JSON.parse(savedFavRaw);
      if (parsedFav && parsedFav.length >= 0) { favFolders = parsedFav; }
    }
    var savedResRaw = window.localStorage && window.localStorage.getItem("lanbox_resume_map");
    if (savedResRaw) {
      var parsedRes = JSON.parse(savedResRaw);
      if (parsedRes && typeof parsedRes === "object") { mediaResumeMap = parsedRes; }
    }
    var savedSlideSec = parseInt((window.localStorage && window.localStorage.getItem("lanbox_slide_sec")) || "5", 10);
    if (savedSlideSec === 3 || savedSlideSec === 5 || savedSlideSec === 8 || savedSlideSec === 12) {
      slideshowIntervalSec = savedSlideSec;
    }
    if (window.localStorage && window.localStorage.getItem("lanbox_slide_loop") === "0") {
      slideshowLoop = false;
    }
  } catch (e) {}
  try {
    if (window.localStorage && window.localStorage.getItem("lanbox_autoplay") === "0") {
      viewerAutoPlay = false;
    }
  } catch (e) {}
  var initialItems = [];
  try {
    initialItems = JSON.parse('$safeItemsJson');
  } catch (e) {
    initialItems = [];
  }
  function el(id) {
    return document.getElementById(id);
  }
  function escapeHtml(str) {
    if (str === null || str === undefined) {
      return "";
    }
    return String(str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }
  function setStatus(msg) {
    var sLine = el("statusLine");
    if (sLine) {
      sLine.innerHTML = escapeHtml(msg || "Ready.");
    }
  }
  function setRingPercent(ringId, pct) {
    var ring = el(ringId);
    if (!ring) { return; }
    var p = typeof pct === "number" ? pct : 0;
    if (p < 4) { p = 4; }
    if (p > 100) { p = 100; }
    ring.setAttribute("stroke-dashoffset", String(100 - p));
  }
  function switchTab(tabName) {
    var isProTab = (tabName === "controls" || tabName === "phonebt" || tabName === "alerts" || tabName === "diagnostics" || tabName === "assistant");
    if (isProTab && !hostProUnlocked) {
      notifyWebProRequired(tabName === "assistant" ? "Gemini AI Assistant" : "remote phone & diagnostics tabs");
      tabName = "overview";
    }
    var allowed = (tabName === "files" || tabName === "games" || (!isGuestRole && (tabName === "controls" || tabName === "phonebt" || tabName === "alerts" || tabName === "diagnostics" || tabName === "games" || (tabName === "assistant" && hostGeminiEnabled && el("tabAssistantPanel")))));
    var t = allowed ? tabName : "overview";
    activeTab = t;
    el("tabOverviewPanel").style.display = (t === "overview") ? "block" : "none";
    el("tabFilesPanel").style.display = (t === "files") ? "block" : "none";
    el("tabControlsPanel").style.display = (t === "controls") ? "block" : "none";
    el("tabPhoneBtPanel").style.display = (t === "phonebt") ? "block" : "none";
    if (el("tabAlertsPanel")) {
      el("tabAlertsPanel").style.display = (t === "alerts") ? "block" : "none";
    }
    if (el("tabDiagnosticsPanel")) {
      el("tabDiagnosticsPanel").style.display = (t === "diagnostics") ? "block" : "none";
    }
    if (el("tabGamesPanel")) {
      el("tabGamesPanel").style.display = (t === "games") ? "block" : "none";
    }
    if (el("tabAssistantPanel")) {
      el("tabAssistantPanel").style.display = (t === "assistant") ? "block" : "none";
    }
    el("tabOverviewBtn").className = (t === "overview") ? "nav-btn active" : "nav-btn";
    el("tabFilesBtn").className = (t === "files") ? "nav-btn active" : "nav-btn";
    el("tabControlsBtn").className = (t === "controls") ? "nav-btn active" : "nav-btn";
    el("tabPhoneBtBtn").className = (t === "phonebt") ? "nav-btn active" : "nav-btn";
    if (el("tabAlertsBtn")) {
      el("tabAlertsBtn").className = (t === "alerts") ? "nav-btn active" : "nav-btn";
    }
    if (el("tabDiagnosticsBtn")) {
      el("tabDiagnosticsBtn").className = (t === "diagnostics") ? "nav-btn active" : "nav-btn";
    }
    if (el("tabGamesBtn")) {
      el("tabGamesBtn").className = (t === "games") ? "nav-btn active" : "nav-btn";
    }
    if (el("tabAssistantBtn")) {
      el("tabAssistantBtn").className = (t === "assistant") ? "nav-btn active" : "nav-btn";
    }
    var titleText = "Overview";
    if (t === "files") { titleText = "Files"; }
    else if (t === "controls") { titleText = "Controls"; }
    else if (t === "alerts") { titleText = "Alerts"; }
    else if (t === "phonebt") { titleText = "Phone & BT"; }
    else if (t === "diagnostics") { titleText = "Diagnostics"; }
    else if (t === "games") { titleText = "Games"; }
    else if (t === "assistant") { titleText = "AI Assistant"; }
    el("pageSectionTitle").innerHTML = titleText;
    if (t === "overview") {
      pollAdminStatus();
    } else if (t === "controls") {
      pollDisplayStatus();
      pollAccessibilityStatus();
      if (!appsLoaded) { loadHostApps(); }
    } else if (t === "phonebt") {
      pollPhoneStatus();
      pollBtStatus();
      loadTodayCallLogs();
    } else if (t === "alerts") {
      pollNotifications();
    } else if (t === "diagnostics") {
      pollDiagnostics();
    } else if (t === "games") {
      chessFetchState(!chessLoadedOnce);
    } else if (t === "assistant") {
      pollAiStatus();
    }
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_tab", t);
      }
    } catch (e) {}
  }
  function getQueryParam(name) {
    var search = window.location.search || "";
    if (!search || search.length < 2) { return ""; }
    var pairs = search.substring(1).split("&");
    var i, eq, k;
    for (i = 0; i < pairs.length; i++) {
      eq = pairs[i].indexOf("=");
      k = decodeURIComponent(eq >= 0 ? pairs[i].substring(0, eq) : pairs[i]);
      if (k === name) {
        return decodeURIComponent((eq >= 0 ? pairs[i].substring(eq + 1) : "").replace(/\+/g, " "));
      }
    }
    return "";
  }
  try {
    if (window.localStorage) {
      var savedTab = window.localStorage.getItem("lanbox_tab");
      if (savedTab === "files" || savedTab === "controls" || savedTab === "overview" || savedTab === "phonebt" || savedTab === "alerts" || savedTab === "diagnostics" || savedTab === "games" || (savedTab === "assistant" && hostGeminiEnabled)) {
        activeTab = savedTab;
      }
    }
  } catch (e) {}
  try {
    var reqTabParam = (getQueryParam("tab") || "").toLowerCase();
    var reqHash = (window.location.hash || "").replace(/^#/, "").toLowerCase();
    if (reqTabParam === "browse" || reqTabParam === "files" || reqHash === "browse" || reqHash === "files") {
      activeTab = "files";
    } else if (reqTabParam === "overview" || reqTabParam === "controls" || reqTabParam === "phonebt" || reqTabParam === "alerts" || reqTabParam === "diagnostics" || reqTabParam === "games" || (reqTabParam === "assistant" && hostGeminiEnabled)) {
      activeTab = reqTabParam;
    }
  } catch (e) {}
  function formatBytes(bytes) {
    if (typeof bytes !== "number" || isNaN(bytes) || bytes < 0) {
      return "-";
    }
    if (bytes < 1024) {
      return bytes + " B";
    }
    var kb = bytes / 1024;
    if (kb < 1024) {
      return kb.toFixed(1) + " KB";
    }
    var mb = kb / 1024;
    if (mb < 1024) {
      return mb.toFixed(1) + " MB";
    }
    var gb = mb / 1024;
    return gb.toFixed(2) + " GB";
  }
  var viewMode = "list";
  var telemetryOpen = false;
  var currentItemsCache = [];
  try {
    if (window.localStorage && window.localStorage.getItem("lanbox_view") === "grid") {
      viewMode = "grid";
    }
  } catch (e) {}
  function saveViewMode(mode) {
    viewMode = mode;
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_view", mode);
      }
    } catch (e) {}
  }
  function getExt(name) {
    if (!name) {
      return "";
    }
    var dot = name.lastIndexOf(".");
    if (dot === -1) {
      return "";
    }
    return name.substring(dot + 1).toLowerCase();
  }
  function getMediaKind(name, itemKind) {
    if (itemKind === "folder") { return "folder"; }
    var ext = getExt(name);
    if (ext === "mp4" || ext === "m4v" || ext === "mov" || ext === "mkv" || ext === "webm" || ext === "3gp" || ext === "avi") {
      return "video";
    }
    if (ext === "mp3" || ext === "m4a" || ext === "aac" || ext === "wav" ||
        ext === "ogg" || ext === "flac" || ext === "opus") {
      return "audio";
    }
    if (ext === "jpg" || ext === "jpeg" || ext === "png" || ext === "gif" || ext === "bmp" || ext === "webp" || ext === "svg" || ext === "avif" || ext === "heic" || ext === "heif") {
      return "image";
    }
    if (ext === "pdf") {
      return "pdf";
    }
    if (ext === "zip" || ext === "rar" || ext === "7z" || ext === "tar" || ext === "gz") {
      return "archive";
    }
    if (ext === "apk") {
      return "apk";
    }
    if (ext === "txt" || ext === "log" || ext === "md" || ext === "csv" || ext === "json" ||
        ext === "xml" || ext === "kt" || ext === "java" || ext === "py" || ext === "js" ||
        ext === "html" || ext === "css" || ext === "yml" || ext === "yaml" ||
        ext === "srt" || ext === "vtt") {
      return "text";
    }
    if (ext === "doc" || ext === "docx" || ext === "xls" || ext === "xlsx" || ext === "ppt" || ext === "pptx" || ext === "rtf") {
      return "doc";
    }
    return "none";
  }
  function getKindTagText(kind, isDir) {
    if (isDir || kind === "folder") { return "DIR"; }
    if (kind === "audio") { return "AUD"; }
    if (kind === "video") { return "VID"; }
    if (kind === "image") { return "IMG"; }
    if (kind === "pdf") { return "PDF"; }
    if (kind === "archive") { return "ZIP"; }
    if (kind === "apk") { return "APK"; }
    if (kind === "text" || kind === "code" || kind === "doc") { return "DOC"; }
    return "FILE";
  }
  function getFileSvgHtml(kind, sizePx) {
    var sz = sizePx || 24;
    if (kind === "up") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><path d="M10 19l-7-7 7-7M3 12h18" stroke="#93c5fd" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    }
    if (kind === "folder") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><path d="M3 6a2 2 0 012-2h4l2 2h8a2 2 0 012 2v10a2 2 0 01-2 2H5a2 2 0 01-2-2V6z" fill="#173a5e" stroke="#38bdf8" stroke-width="1.8"/></svg>';
    }
    if (kind === "image") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><rect x="3" y="4" width="18" height="16" rx="2.5" fill="#2f1e0e" stroke="#fbbf24" stroke-width="1.8"/><circle cx="8.5" cy="9.5" r="1.5" fill="#fbbf24"/><path d="M4 17l5-5 4 4 3-3 4 4" stroke="#fde68a" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    }
    if (kind === "video") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><rect x="3" y="5" width="18" height="14" rx="2.5" fill="#25163a" stroke="#c084fc" stroke-width="1.8"/><polygon points="10,9 16,12 10,15" fill="#e9d5ff"/></svg>';
    }
    if (kind === "audio") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="9" fill="#0f2e1e" stroke="#4ade80" stroke-width="1.8"/><path d="M10 15V9l6-1.5V14" stroke="#bbf7d0" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/><circle cx="8.5" cy="15.5" r="1.5" fill="#4ade80"/><circle cx="14.5" cy="14" r="1.5" fill="#4ade80"/></svg>';
    }
    if (kind === "pdf") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><path d="M6 3h8l4 4v14H6V3z" fill="#32131a" stroke="#fb7185" stroke-width="1.8"/><path d="M9 12h6M9 16h4" stroke="#fecdd3" stroke-width="1.7" stroke-linecap="round"/></svg>';
    }
    if (kind === "archive") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><rect x="4" y="4" width="16" height="16" rx="2" fill="#2b2011" stroke="#f59e0b" stroke-width="1.8"/><path d="M12 4v16M9.5 8h5M9.5 12h5" stroke="#fde68a" stroke-width="1.6" stroke-linecap="round"/></svg>';
    }
    if (kind === "apk") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><rect x="4" y="6" width="16" height="13" rx="3" fill="#123020" stroke="#22c55e" stroke-width="1.8"/><path d="M9 6l-1.5-2.5M15 6l1.5-2.5M9 12h6M12 9v6" stroke="#86efac" stroke-width="1.6" stroke-linecap="round"/></svg>';
    }
    if (kind === "text" || kind === "code" || kind === "doc") {
      return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><path d="M6 3h8l4 4v14H6V3z" fill="#132536" stroke="#7dd3fc" stroke-width="1.8"/><path d="M9 11h6M9 15h6" stroke="#bae6fd" stroke-width="1.6" stroke-linecap="round"/></svg>';
    }
    return '<svg width="' + sz + '" height="' + sz + '" viewBox="0 0 24 24" fill="none"><path d="M6 3h8l4 4v14H6V3z" fill="#192330" stroke="#64748b" stroke-width="1.8"/><path d="M14 3v4h4" stroke="#94a3b8" stroke-width="1.6"/></svg>';
  }
  function driveQuerySuffix() {
    return (activeDriveId && activeDriveId !== "internal") ? ("&drive=" + encodeURIComponent(activeDriveId)) : "";
  }
  function getActiveDriveInfo() {
    var i;
    for (i = 0; i < drivesListCache.length; i++) {
      if (drivesListCache[i].id === activeDriveId) {
        return drivesListCache[i];
      }
    }
    return null;
  }
  function getDriveDisplayLabel(driveId) {
    var i;
    for (i = 0; i < drivesListCache.length; i++) {
      if (drivesListCache[i].id === driveId) {
        return drivesListCache[i].label || driveId;
      }
    }
    return (driveId === "internal") ? "Internal Storage" : driveId;
  }
  function thumbUrl(filePath) {
    return "/thumb?path=" + encodeURIComponent(filePath) + driveQuerySuffix();
  }
  function streamUrl(filePath) {
    return "/stream?path=" + encodeURIComponent(filePath) + driveQuerySuffix();
  }
  function previewUrl(filePath) {
    return "/preview?path=" + encodeURIComponent(filePath) + driveQuerySuffix();
  }
  function downloadUrl(filePath) {
    return "/download?path=" + encodeURIComponent(filePath) + driveQuerySuffix();
  }
  function zipUrl(dirPath) {
    return "/download-zip?path=" + encodeURIComponent(dirPath) + driveQuerySuffix();
  }
  function getVideoMime(fileName) {
    var ext = getExt(fileName);
    if (ext === "mp4" || ext === "m4v") { return "video/mp4"; }
    if (ext === "mov") { return "video/quicktime"; }
    if (ext === "webm") { return "video/webm"; }
    if (ext === "mkv") { return "video/x-matroska"; }
    if (ext === "3gp") { return "video/3gpp"; }
    if (ext === "avi") { return "video/x-msvideo"; }
    return "video/mp4";
  }
  function bindThumbImages(container) {
    if (!container) { return; }
    var imgs = container.getElementsByTagName("img");
    var i;
    function showOne(imgEl) {
      imgEl.style.display = "block";
      if (imgEl.previousSibling && imgEl.previousSibling.style) {
        imgEl.previousSibling.style.display = "none";
      }
    }
    function hideOne(imgEl) {
      imgEl.style.display = "none";
      if (imgEl.previousSibling && imgEl.previousSibling.style) {
        imgEl.previousSibling.style.display = "block";
      }
    }
    function handleErr(imgEl) {
      var fallbackSrc = imgEl.getAttribute("data-preview-src");
      if (fallbackSrc && imgEl.getAttribute("data-tried-preview") !== "1") {
        imgEl.setAttribute("data-tried-preview", "1");
        imgEl.src = fallbackSrc;
        return;
      }
      hideOne(imgEl);
    }
    function wireOne(imgEl) {
      imgEl.onload = function() {
        if (imgEl.naturalWidth > 0) {
          showOne(imgEl);
        } else {
          handleErr(imgEl);
        }
      };
      imgEl.onerror = function() {
        handleErr(imgEl);
      };
      if (imgEl.complete) {
        if (imgEl.naturalWidth > 0) {
          showOne(imgEl);
        } else {
          handleErr(imgEl);
        }
      }
    }
    for (i = 0; i < imgs.length; i++) {
      wireOne(imgs[i]);
    }
  }
  function updateViewButtons() {
    var listBtn = el("viewListBtn");
    var gridBtn = el("viewGridBtn");
    var tableWrap = el("fileTableWrap");
    var gridWrap = el("fileGridWrap");
    if (viewMode === "grid") {
      listBtn.className = "btn btn-sm btn-slate";
      gridBtn.className = "btn btn-sm btn-active";
      tableWrap.style.display = "none";
      gridWrap.style.display = "block";
    } else {
      listBtn.className = "btn btn-sm btn-active";
      gridBtn.className = "btn btn-sm btn-slate";
      tableWrap.style.display = "block";
      gridWrap.style.display = "none";
    }
  }
  function renderBreadcrumbs(path) {
    var clean = path || "/";
    if (clean.charAt(0) !== "/") {
      clean = "/" + clean;
    }
    var parts = clean.split("/");
    var rootLbl = getDriveDisplayLabel(activeDriveId);
    var html = '<a href="#" class="crumb-link" data-nav="/">' + escapeHtml(rootLbl) + '</a>';
    var acc = "";
    var i;
    for (i = 0; i < parts.length; i++) {
      if (!parts[i]) {
        continue;
      }
      acc = acc + "/" + parts[i];
      html += '<span class="crumb-sep">/</span>';
      html += '<a href="#" class="crumb-link" data-nav="' + escapeHtml(acc) + '">' + escapeHtml(parts[i]) + '</a>';
    }
    if (currentQuery) {
      html += '<span class="crumb-tag">Search: ' + escapeHtml(currentQuery) + '</span>';
    }
    el("breadcrumbBar").innerHTML = html;
    el("hostLocationLabel").innerHTML = escapeHtml(rootLbl) + ": " + escapeHtml(clean);
    if (el("heroFolderLabel")) {
      el("heroFolderLabel").innerHTML = escapeHtml(clean);
    }
    el("downloadCurrentZipBtn").setAttribute("href", zipUrl(clean));
    if (el("downloadFilesZipBtn")) {
      el("downloadFilesZipBtn").setAttribute("href", zipUrl(clean));
    }
    updatePinCurrentFolderBtn();
    renderFavFolders();
  }
  function isFavFolder(folderPath) {
    var i;
    for (i = 0; i < favFolders.length; i++) {
      if (favFolders[i] && favFolders[i].path === folderPath) { return true; }
    }
    return false;
  }
  function saveFavFolders() {
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_fav_folders", JSON.stringify(favFolders));
      }
    } catch (e) {}
  }
  function toggleFavFolder(folderPath, folderLabel) {
    var cleanPath = folderPath || "/";
    var found = -1;
    var i;
    for (i = 0; i < favFolders.length; i++) {
      if (favFolders[i] && favFolders[i].path === cleanPath) { found = i; break; }
    }
    if (found >= 0) {
      favFolders.splice(found, 1);
      setStatus("Unpinned folder: " + cleanPath);
    } else {
      var lbl = folderLabel || (cleanPath === "/" ? "Root" : cleanPath.split("/").pop());
      favFolders.unshift({ path: cleanPath, label: lbl || cleanPath });
      if (favFolders.length > 24) { favFolders = favFolders.slice(0, 24); }
      setStatus("Pinned folder: " + lbl);
    }
    saveFavFolders();
    updatePinCurrentFolderBtn();
    renderFavFolders();
    if (currentItemsCache && currentItemsCache.length > 0) {
      renderListItems(currentItemsCache);
    }
  }
  function updatePinCurrentFolderBtn() {
    var btn = el("pinCurrentFolderBtn");
    if (!btn) { return; }
    var pinned = isFavFolder(currentPath || "/");
    btn.innerHTML = pinned ? "Pinned ★" : "Pin Folder ☆";
    btn.className = pinned ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
  }
  function renderFavFolders() {
    var bar = el("favFoldersBar");
    if (!bar) { return; }
    if (!favFolders || favFolders.length === 0) {
      bar.style.display = "none";
      bar.innerHTML = "";
      return;
    }
    var html = '<span class="fav-strip-lbl">&#9733; Pinned</span>';
    var i, f;
    for (i = 0; i < favFolders.length; i++) {
      f = favFolders[i];
      if (!f || !f.path) { continue; }
      html += '<span class="fav-pill"><a href="#" class="crumb-link" data-nav="' + escapeHtml(f.path) + '">' + escapeHtml(f.label || f.path) + '</a>' +
        '<span class="fav-unpin" data-fav-toggle="1" data-path="' + escapeHtml(f.path) + '" data-name="' + escapeHtml(f.label || f.path) + '" title="Unpin">&times;</span></span>';
    }
    bar.innerHTML = html;
    bar.style.display = "block";
  }
  function getResumeEntry(filePath) {
    if (!filePath || !mediaResumeMap) { return null; }
    var entry = mediaResumeMap[filePath];
    if (!entry || typeof entry.posSec !== "number" || entry.posSec < 3) { return null; }
    return entry;
  }
  function saveResumeMap() {
    var keys = [];
    var k;
    for (k in mediaResumeMap) {
      if (mediaResumeMap.hasOwnProperty(k)) { keys.push(k); }
    }
    if (keys.length > 200) {
      keys.sort(function(a, b) {
        return (mediaResumeMap[b].updatedAt || 0) - (mediaResumeMap[a].updatedAt || 0);
      });
      var trimmed = {};
      var i;
      for (i = 0; i < 200; i++) { trimmed[keys[i]] = mediaResumeMap[keys[i]]; }
      mediaResumeMap = trimmed;
    }
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_resume_map", JSON.stringify(mediaResumeMap));
      }
    } catch (e) {}
  }
  function saveResumeEntry(filePath, posSec, durSec, forceNow) {
    if (!filePath) { return; }
    var now = (new Date()).getTime();
    if (!forceNow && (now - lastResumeSaveMs) < 3000) { return; }
    lastResumeSaveMs = now;
    if (typeof posSec !== "number" || isNaN(posSec) || posSec < 3) {
      if (mediaResumeMap[filePath]) {
        delete mediaResumeMap[filePath];
        saveResumeMap();
      }
      return;
    }
    if (typeof durSec === "number" && !isNaN(durSec) && durSec > 10 && (posSec / durSec) >= 0.95) {
      if (mediaResumeMap[filePath]) {
        delete mediaResumeMap[filePath];
        saveResumeMap();
      }
      return;
    }
    mediaResumeMap[filePath] = { posSec: Math.floor(posSec), durSec: Math.floor(durSec || 0), updatedAt: now };
    saveResumeMap();
  }
  function clearResumeEntry(filePath) {
    if (filePath && mediaResumeMap[filePath]) {
      delete mediaResumeMap[filePath];
      saveResumeMap();
    }
  }
  function getSelectedBatchPaths() {
    var list = [];
    var k;
    for (k in selectedPathsMap) {
      if (selectedPathsMap.hasOwnProperty(k) && selectedPathsMap[k]) {
        list.push(k);
      }
    }
    return list;
  }
  function computeSelectedBatchBytes() {
    var total = 0;
    var i, item, p;
    for (i = 0; i < currentItemsCache.length; i++) {
      item = currentItemsCache[i];
      p = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + (item.name || ""));
      if (p && selectedPathsMap[p] && !item.isDir && typeof item.size === "number" && item.size > 0) {
        total += item.size;
      }
    }
    return total;
  }
  function updateBatchUi() {
    var sel = getSelectedBatchPaths();
    var count = sel.length;
    var totalBytes = computeSelectedBatchBytes();
    var lbl = el("batchCountLabel");
    var shareBtn = el("batchShareBtn");
    var copyBtn = el("batchCopyBtn");
    var moveBtn = el("batchMoveBtn");
    var zipBtn = el("batchZipBtn");
    var delBtn = el("batchDeleteBtn");
    var hdrChk = el("batchHeaderChk");
    if (lbl) {
      lbl.innerHTML = count + " selected" + (totalBytes > 0 ? (" &bull; " + formatBytes(totalBytes)) : "");
    }
    if (shareBtn) {
      var canShareOne = (count === 1 && !isGuestRole);
      shareBtn.disabled = !canShareOne;
      shareBtn.className = canShareOne ? "btn btn-sm btn-slate" : "btn btn-sm btn-slate disabled-btn";
    }
    if (copyBtn) {
      copyBtn.disabled = (count === 0);
      copyBtn.className = (count === 0) ? "btn btn-sm btn-slate disabled-btn" : "btn btn-sm btn-slate";
    }
    if (moveBtn) {
      moveBtn.disabled = (count === 0);
      moveBtn.className = (count === 0) ? "btn btn-sm btn-slate disabled-btn" : "btn btn-sm btn-slate";
    }
    if (zipBtn) {
      zipBtn.disabled = (count === 0);
      zipBtn.className = (count === 0) ? "btn btn-sm disabled-btn" : "btn btn-sm";
    }
    if (delBtn) {
      delBtn.disabled = (count === 0);
      delBtn.className = (count === 0) ? "btn btn-sm btn-red disabled-btn" : "btn btn-sm btn-red";
    }
    if (hdrChk) {
      hdrChk.checked = (currentItemsCache.length > 0 && count === currentItemsCache.length);
    }
  }
  function toggleBatchPath(path, checked) {
    if (!path) { return; }
    if (checked) {
      selectedPathsMap[path] = true;
    } else {
      delete selectedPathsMap[path];
    }
    updateBatchUi();
  }
  function selectAllBatchItems() {
    selectedPathsMap = {};
    var i, item, p;
    for (i = 0; i < currentItemsCache.length; i++) {
      item = currentItemsCache[i];
      p = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + (item.name || ""));
      if (p) {
        selectedPathsMap[p] = true;
      }
    }
    renderRows(currentItemsCache);
  }
  function selectFilesOnlyBatchItems() {
    selectedPathsMap = {};
    var i, item, p, picked = 0;
    for (i = 0; i < currentItemsCache.length; i++) {
      item = currentItemsCache[i];
      if (item.isDir) { continue; }
      p = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + (item.name || ""));
      if (p) {
        selectedPathsMap[p] = true;
        picked++;
      }
    }
    renderRows(currentItemsCache);
    if (picked === 0) {
      setStatus("No files in this folder to select.");
    }
  }
  function shareSelectedBatchItem() {
    var sel = getSelectedBatchPaths();
    if (sel.length !== 1) {
      setStatus("Select exactly one file or folder to share.");
      return;
    }
    var targetPath = sel[0];
    var targetName = targetPath;
    var slashIdx = targetPath.lastIndexOf("/");
    if (slashIdx >= 0 && slashIdx < targetPath.length - 1) {
      targetName = targetPath.substring(slashIdx + 1);
    }
    openShareModal(targetPath, targetName);
  }
  function clearBatchSelection() {
    selectedPathsMap = {};
    renderRows(currentItemsCache);
  }
  function submitBatchZip() {
    var sel = getSelectedBatchPaths();
    if (sel.length === 0) {
      setStatus("Select files or folders first.");
      return;
    }
    var form = el("batchZipForm");
    if (!form) { return; }
    var html = '<input type="hidden" name="drive" value="' + escapeHtml(activeDriveId) + '">';
    var i;
    for (i = 0; i < sel.length; i++) {
      html += '<input type="hidden" name="path" value="' + escapeHtml(sel[i]) + '">';
    }
    form.innerHTML = html;
    form.submit();
    setStatus("Downloading ZIP for " + sel.length + " selected item(s)...");
  }
  function performBatchDelete() {
    var sel = getSelectedBatchPaths();
    if (sel.length === 0) {
      setStatus("Select files or folders first.");
      return;
    }
    if (!window.confirm("Delete " + sel.length + " selected item(s) permanently?")) {
      return;
    }
    var parts = ["drive=" + encodeURIComponent(activeDriveId)];
    var i;
    for (i = 0; i < sel.length; i++) {
      parts.push("path=" + encodeURIComponent(sel[i]));
    }
    xhrRequest("POST", "/api/batch-delete", parts.join("&"), "application/x-www-form-urlencoded", function(resp) {
      var deletedCount = sel.length;
      try {
        var parsed = JSON.parse(resp);
        if (typeof parsed.deleted === "number") {
          deletedCount = parsed.deleted;
        }
      } catch (e) {}
      selectedPathsMap = {};
      setStatus("Deleted " + deletedCount + " item(s).");
      loadDirectory(currentPath, currentQuery);
      refreshStats();
    }, function(code, respText) {
      setStatus(extractErrorText(respText, "Batch delete failed (HTTP " + code + ")."));
    });
  }
  function renderRows(items) {
    currentItemsCache = items || [];
    updateViewButtons();
    var countBadge = el("itemCountBadge");
    var count = currentItemsCache.length;
    if (countBadge) {
      countBadge.innerHTML = count + (count === 1 ? " item" : " items");
    }
    if (viewMode === "grid") {
      renderGridItems(currentItemsCache);
    } else {
      renderListItems(currentItemsCache);
    }
    updateBatchUi();
  }
  function buildDirectoryStateHtml(stateKind, detailText) {
    var html = "";
    if (stateKind === "loading") {
      html += '<div class="empty-state-box">';
      html += '<div class="empty-state-title">Loading folder&hellip;</div>';
      html += '<div class="empty-state-hint">Reading files from ' + escapeHtml(currentPath || "/") + '.</div>';
      html += '</div>';
      return html;
    }
    if (stateKind === "error") {
      html += '<div class="error-state-box">';
      html += '<div class="empty-state-title">Could not load this folder</div>';
      html += '<div class="empty-state-hint">' + escapeHtml(detailText || "Check your connection or storage access and try again.") + '</div>';
      html += '<button type="button" class="btn btn-sm btn-slate" data-dir-action="retry">Retry</button>';
      html += '</div>';
      return html;
    }
    if (currentQuery) {
      html += '<div class="empty-state-box">';
      html += '<div class="empty-state-title">No matches for &ldquo;' + escapeHtml(currentQuery) + '&rdquo;</div>';
      html += '<div class="empty-state-hint">Try a shorter keyword or clear your search filter.</div>';
      html += '<button type="button" class="btn btn-sm btn-slate" data-dir-action="clear-search">Clear Search</button>';
      html += '</div>';
      return html;
    }
    html += '<div class="empty-state-box">';
    html += '<div class="empty-state-title">This folder is empty</div>';
    html += '<div class="empty-state-hint">Upload files or create a new folder to get started here.</div>';
    html += '<button type="button" class="btn btn-sm btn-slate" data-dir-action="retry">Refresh</button>';
    html += '</div>';
    return html;
  }
  function renderDirectoryState(stateKind, detailText) {
    var stateHtml = buildDirectoryStateHtml(stateKind, detailText);
    var tbody = el("fileListBody");
    var grid = el("fileGridWrap");
    if (viewMode === "grid" && grid) {
      grid.innerHTML = '<div class="empty-cell">' + stateHtml + '</div>';
    } else if (tbody) {
      tbody.innerHTML = '<tr><td colspan="5" class="empty-cell">' + stateHtml + '</td></tr>';
    }
  }
  function renderListItems(items) {
    var tbody = el("fileListBody");
    var html = "";
    var i, item, name, itemPath, isDir, sizeLabel, modLabel, kind, showThumb, openLabel, actions, thumbCell, isSel;
    if (currentPath && currentPath !== "/" && !currentQuery) {
      var slashIdx = currentPath.lastIndexOf("/");
      var parentPath = slashIdx > 0 ? currentPath.substring(0, slashIdx) : "/";
      html += '<tr>';
      html += '<td class="batch-chk-cell">-</td>';
      html += '<td><div class="name-cell-wrap"><div class="name-thumb-cell"><div class="thumb-box-sm"><span class="thumb-svg-sm">' + getFileSvgHtml("up", 22) + '</span></div></div><div class="name-text-cell"><a href="#" class="dir-link" data-nav="' + escapeHtml(parentPath) + '">.. (Parent Folder)</a></div></div></td>';
      html += '<td class="meta-cell">-</td>';
      html += '<td class="meta-cell">-</td>';
      html += '<td class="act-cell">-</td>';
      html += '</tr>';
    }
    if (!items || items.length === 0) {
      html += '<tr><td colspan="5" class="empty-cell">' + buildDirectoryStateHtml("empty", "") + '</td></tr>';
      tbody.innerHTML = html;
      return;
    }
    for (i = 0; i < items.length; i++) {
      item = items[i];
      name = item.name || "";
      itemPath = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + name);
      isDir = !!item.isDirectory;
      isSel = !!selectedPathsMap[itemPath];
      sizeLabel = isDir ? "Folder" : formatBytes(item.size);
      modLabel = item.modified || "-";
      kind = isDir ? "folder" : getMediaKind(name, item.kind);
      showThumb = !isDir && (item.hasThumb || kind === "image" || kind === "video" || kind === "audio");
      thumbCell = '<div class="thumb-box-sm"><span class="thumb-svg-sm">' + getFileSvgHtml(kind, 22) + '</span>';
      if (showThumb) {
        var rowImgFb = (kind === "image") ? (' data-preview-src="' + escapeHtml(previewUrl(itemPath)) + '"') : "";
        thumbCell += '<img class="thumb-img-sm" src="' + escapeHtml(thumbUrl(itemPath)) + '"' + rowImgFb + ' alt="">';
      }
      thumbCell += '</div>';
      actions = "";
      var resumeBadge = "";
      if (isDir) {
        if (!isGuestRole) {
          var dirPinned = isFavFolder(itemPath);
          actions += '<button type="button" class="btn btn-sm ' + (dirPinned ? "btn-active" : "btn-slate") + '" data-fav-toggle="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">' + (dirPinned ? "Pinned ★" : "Pin ☆") + '</button>';
        }
        actions += '<a class="btn btn-sm btn-slate" href="' + escapeHtml(zipUrl(itemPath)) + '">ZIP</a>';
      } else {
        if (kind === "audio" || kind === "video") {
          var resInfo = getResumeEntry(itemPath);
          if (resInfo) {
            resumeBadge = '<span class="resume-badge">Resume ' + formatTimeMs(resInfo.posSec * 1000) + '</span>';
          }
        }
        if (kind === "audio") {
          actions += '<button type="button" class="btn btn-sm btn-green" data-audio-play="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">' + (isGuestRole || audioPlaybackTarget === "browser" ? "Play (Browser UI)" : "Play on Host") + '</button>';
        } else if (kind === "video" || kind === "image" || kind === "pdf" || kind === "text") {
          openLabel = (kind === "video") ? "Play" : "View";
          actions += '<button type="button" class="btn btn-sm btn-green" data-open="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">' + openLabel + '</button>';
          if (kind === "text" && !isGuestRole) {
            actions += '<button type="button" class="btn btn-sm btn-slate" data-edit="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Edit</button>';
          }
        }
        actions += '<a class="btn btn-sm" href="' + escapeHtml(downloadUrl(itemPath)) + '">Download</a>';
      }
      if (!isGuestRole) {
        actions += '<button type="button" class="btn btn-sm btn-slate" data-share="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Share</button>';
        actions += '<button type="button" class="btn btn-sm btn-slate" data-copy="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Copy</button>';
        actions += '<button type="button" class="btn btn-sm btn-slate" data-move="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Move</button>';
        actions += '<button type="button" class="btn btn-sm btn-slate" data-rename="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Rename</button>';
        actions += '<button type="button" class="btn btn-sm btn-red" data-del="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Delete</button>';
      }
      html += '<tr>';
      html += '<td class="batch-chk-cell"><input type="checkbox" class="batch-chk" data-batch-path="' + escapeHtml(itemPath) + '"' + (isSel ? ' checked="checked"' : '') + '></td>';
      if (isDir) {
        html += '<td><div class="name-cell-wrap"><div class="name-thumb-cell">' + thumbCell + '</div><div class="name-text-cell"><a href="#" class="dir-link" data-nav="' + escapeHtml(itemPath) + '">' + escapeHtml(name) + '</a></div></div></td>';
      } else {
        html += '<td><div class="name-cell-wrap"><div class="name-thumb-cell">' + thumbCell + '</div><div class="name-text-cell"><span class="file-name-text">' + escapeHtml(name) + '</span>' + resumeBadge + '</div></div></td>';
      }
      html += '<td class="meta-cell">' + escapeHtml(sizeLabel) + '</td>';
      html += '<td class="meta-cell">' + escapeHtml(modLabel) + '</td>';
      html += '<td class="act-cell">' + actions + '</td>';
      html += '</tr>';
    }
    tbody.innerHTML = html;
    bindThumbImages(tbody);
  }
  function renderGridItems(items) {
    var grid = el("fileGridWrap");
    var html = "";
    var i, item, name, itemPath, isDir, sizeLabel, kind, showThumb, openLabel, actions, mediaAttr, mediaInner, titleHtml, isSel;
    if (currentPath && currentPath !== "/" && !currentQuery) {
      var slashIdx = currentPath.lastIndexOf("/");
      var parentPath = slashIdx > 0 ? currentPath.substring(0, slashIdx) : "/";
      html += '<div class="grid-card">';
      html += '<div class="grid-media" data-nav="' + escapeHtml(parentPath) + '"><span class="grid-svg-box">' + getFileSvgHtml("up", 52) + '</span><span class="grid-kind-tag">UP</span></div>';
      html += '<div class="grid-body"><div class="grid-title"><a href="#" data-nav="' + escapeHtml(parentPath) + '">.. (Parent Folder)</a></div><div class="grid-meta">Go Back</div></div>';
      html += '</div>';
    }
    if (!items || items.length === 0) {
      html += '<div class="empty-cell">' + buildDirectoryStateHtml("empty", "") + '</div>';
      grid.innerHTML = html;
      return;
    }
    for (i = 0; i < items.length; i++) {
      item = items[i];
      name = item.name || "";
      itemPath = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + name);
      isDir = !!item.isDirectory;
      isSel = !!selectedPathsMap[itemPath];
      sizeLabel = isDir ? "Folder" : formatBytes(item.size);
      kind = isDir ? "folder" : getMediaKind(name, item.kind);
      showThumb = !isDir && (item.hasThumb || kind === "image" || kind === "video" || kind === "audio");
      mediaAttr = "";
      if (isDir) {
        mediaAttr = ' data-nav="' + escapeHtml(itemPath) + '"';
      } else if (kind === "audio") {
        mediaAttr = ' data-audio-play="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '"';
      } else if (kind === "video" || kind === "image" || kind === "pdf" || kind === "text") {
        mediaAttr = ' data-open="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '"';
      }
      mediaInner = '<label class="grid-chk-wrap" data-batch-wrap="1"><input type="checkbox" class="batch-chk" data-batch-path="' + escapeHtml(itemPath) + '"' + (isSel ? ' checked="checked"' : '') + '></label>';
      mediaInner += '<span class="grid-svg-box">' + getFileSvgHtml(kind, 52) + '</span>';
      if (showThumb) {
        var gridImgFb = (kind === "image") ? (' data-preview-src="' + escapeHtml(previewUrl(itemPath)) + '"') : "";
        mediaInner += '<img class="grid-thumb-img" src="' + escapeHtml(thumbUrl(itemPath)) + '"' + gridImgFb + ' alt="">';
      }
      mediaInner += '<span class="grid-kind-tag">' + getKindTagText(kind, isDir) + '</span>';
      actions = "";
      if (isDir) {
        actions += '<a class="btn btn-sm btn-slate" href="' + escapeHtml(zipUrl(itemPath)) + '">ZIP</a>';
        titleHtml = '<a href="#" data-nav="' + escapeHtml(itemPath) + '">' + escapeHtml(name) + '</a>';
      } else {
        if (kind === "audio") {
          actions += '<button type="button" class="btn btn-sm btn-green" data-audio-play="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Play</button>';
        } else if (kind === "video" || kind === "image" || kind === "pdf" || kind === "text") {
          openLabel = (kind === "video") ? "Play" : "View";
          actions += '<button type="button" class="btn btn-sm btn-green" data-open="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">' + openLabel + '</button>';
          if (kind === "text" && !isGuestRole) {
            actions += '<button type="button" class="btn btn-sm btn-slate" data-edit="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Edit</button>';
          }
        }
        actions += '<a class="btn btn-sm" href="' + escapeHtml(downloadUrl(itemPath)) + '">DL</a>';
        titleHtml = escapeHtml(name);
      }
      if (!isGuestRole) {
        actions += '<button type="button" class="btn btn-sm btn-slate" data-share="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Share</button>';
        actions += '<button type="button" class="btn btn-sm btn-slate" data-copy="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Copy</button>';
        actions += '<button type="button" class="btn btn-sm btn-slate" data-move="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Move</button>';
        actions += '<button type="button" class="btn btn-sm btn-slate" data-rename="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Ren</button>';
        actions += '<button type="button" class="btn btn-sm btn-red" data-del="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Del</button>';
      }
      html += '<div class="grid-card">';
      html += '<div class="grid-media"' + mediaAttr + '>' + mediaInner + '</div>';
      html += '<div class="grid-body"><div class="grid-title" title="' + escapeHtml(name) + '">' + titleHtml + '</div>';
      html += '<div class="grid-meta">' + escapeHtml(sizeLabel) + '</div>';
      html += '<div class="grid-actions">' + actions + '</div></div></div>';
    }
    grid.innerHTML = html;
    bindThumbImages(grid);
  }
  function xhrRequest(method, url, bodyData, contentType, onDone, onFail) {
    var xhr = new XMLHttpRequest();
    xhr.open(method, url, true);
    if (contentType) {
      xhr.setRequestHeader("Content-Type", contentType);
    }
    xhr.onreadystatechange = function() {
      if (xhr.readyState === 4) {
        if (xhr.status === 401 && !authReloadPending) {
          authReloadPending = true;
          window.location.reload();
          return;
        }
        if (xhr.status === 403) {
          try {
            var p403 = xhr.responseText ? JSON.parse(xhr.responseText) : null;
            if (p403 && p403.error === "PRO_REQUIRED") {
              notifyWebProRequired(p403.feature || "this action");
            }
          } catch (e403) {}
        }
        if (xhr.status >= 200 && xhr.status < 300) {
          if (onDone) {
            onDone(xhr.responseText);
          }
        } else if (onFail) {
          onFail(xhr.status, xhr.responseText);
        }
      }
    };
    xhr.send(bodyData || null);
  }
  function extractErrorText(respText, fallback) {
    var fb = (typeof fallback === "string" && fallback) ? fallback : "Request failed.";
    try {
      if (respText) {
        var parsed = JSON.parse(respText);
        if (parsed && parsed.error) {
          if (typeof parsed.error === "string" && parsed.error) {
            return parsed.error;
          }
          if (typeof parsed.error === "object") {
            if (typeof parsed.error.message === "string" && parsed.error.message) {
              return parsed.error.message;
            }
            if (typeof parsed.error.code === "string" && parsed.error.code) {
              return parsed.error.code;
            }
          }
        }
        if (parsed && typeof parsed.message === "string" && parsed.message) {
          return parsed.message;
        }
      }
    } catch (e) {}
    return fb;
  }
  function renderDrivesBar() {
    var box = el("drivePillsContainer");
    if (!box) { return; }
    if (!drivesListCache || drivesListCache.length === 0) {
      box.innerHTML = '<span class="section-hint">Internal Storage</span>';
      return;
    }
    var html = "";
    var i, d, cls, typeTag, metaTxt, roBadge, isReadable;
    for (i = 0; i < drivesListCache.length; i++) {
      d = drivesListCache[i];
      isReadable = (d.readable !== false);
      cls = (d.id === activeDriveId) ? "drive-pill active" : "drive-pill";
      typeTag = (d.type === "USB_OTG") ? "[USB] " : ((d.type === "SD_CARD") ? "[SD] " : "[Phone] ");
      if (!isReadable) {
        roBadge = '<span class="drive-pill-ro">' + ((d.mountState === "attached") ? "MOUNTING" : "LOCKED") + '</span>';
        metaTxt = d.accessHint || "Grant All Files Access on host phone";
      } else {
        roBadge = (d.writable === false) ? '<span class="drive-pill-ro">RO</span>' : '';
        if (d.totalBytes && d.totalBytes > 0) {
          var fp = (typeof d.freePercent === "number") ? d.freePercent : Math.round(((d.freeBytes || 0) * 100) / d.totalBytes);
          metaTxt = formatBytes(d.freeBytes) + " free (" + fp + "%) / " + formatBytes(d.totalBytes);
        } else {
          metaTxt = (d.mountState === "mounted") ? "Mounted" : "Unavailable";
        }
      }
      html += '<button type="button" class="' + cls + '" data-drive-id="' + escapeHtml(d.id) + '" title="' + escapeHtml(d.accessHint || d.label || d.id) + '">' +
        typeTag + escapeHtml(d.label || d.id) + roBadge +
        '<span class="drive-pill-meta">' + escapeHtml(metaTxt) + '</span></button>';
    }
    box.innerHTML = html;
  }
  function loadDrives(onDone) {
    xhrRequest("GET", "/api/drives", null, null, function(text) {
      try {
        var parsed = JSON.parse(text);
        drivesListCache = parsed.drives || [];
        var foundActive = false;
        var i;
        for (i = 0; i < drivesListCache.length; i++) {
          if (drivesListCache[i].id === activeDriveId && drivesListCache[i].readable !== false) {
            foundActive = true;
            break;
          }
        }
        if (!foundActive && activeDriveId !== "internal") {
          activeDriveId = "internal";
          setStatus("External drive was disconnected or inaccessible. Switched to Internal Storage.");
          loadDirectory("/", "");
        }
        renderDrivesBar();
        renderBreadcrumbs(currentPath);
        if (onDone) { onDone(); }
      } catch (e) {}
    }, function() {});
  }
  function selectDrive(driveId) {
    if (!driveId) { return; }
    var i, info = null;
    for (i = 0; i < drivesListCache.length; i++) {
      if (drivesListCache[i].id === driveId) {
        info = drivesListCache[i];
        break;
      }
    }
    if (info && info.readable === false) {
      var msg = info.accessHint || "Tap Grant Drive Access in LAN FileBox on the phone to browse this drive.";
      setStatus(msg);
      return;
    }
    activeDriveId = driveId;
    currentQuery = "";
    if (el("searchInput")) { el("searchInput").value = ""; }
    selectedPathsMap = {};
    renderDrivesBar();
    loadDirectory("/", "");
    refreshStats();
    setStatus("Switched drive to " + getDriveDisplayLabel(driveId) + ".");
  }
  function setMovePickerNote(msg, isErr) {
    var note = el("movePickerNote");
    if (!note) { return; }
    note.style.color = isErr ? "#fca5a5" : "#cfe0f2";
    note.innerHTML = escapeHtml(msg || "");
  }
  function populateMoveDriveSelect() {
    var sel = el("moveDestDriveSelect");
    if (!sel) { return; }
    var html = "";
    var i, d, lbl;
    if (drivesListCache && drivesListCache.length > 0) {
      for (i = 0; i < drivesListCache.length; i++) {
        d = drivesListCache[i];
        if (d.readable === false) { continue; }
        lbl = (d.label || d.id) + ((d.writable === false) ? " (Read-Only)" : "");
        html += '<option value="' + escapeHtml(d.id) + '"' + (d.id === pickerDriveId ? ' selected="selected"' : '') + '>' + escapeHtml(lbl) + '</option>';
      }
    } else {
      html = '<option value="internal" selected="selected">Internal Storage</option>';
    }
    sel.innerHTML = html;
  }
  function loadMovePickerDirs(driveId, dirPath) {
    pickerDriveId = driveId || "internal";
    pickerPath = dirPath || "/";
    if (el("movePickerBreadcrumb")) {
      el("movePickerBreadcrumb").innerHTML = escapeHtml(getDriveDisplayLabel(pickerDriveId) + ": " + pickerPath);
    }
    var listEl = el("movePickerList");
    if (listEl) {
      listEl.innerHTML = '<div style="padding:12px;color:#8fa1b7;font-size:12px;">Loading folders...</div>';
    }
    var url = "/api/list?path=" + encodeURIComponent(pickerPath) + "&dirsOnly=1" + ((pickerDriveId !== "internal") ? ("&drive=" + encodeURIComponent(pickerDriveId)) : "");
    xhrRequest("GET", url, null, null, function(text) {
      try {
        var parsed = JSON.parse(text);
        if (parsed.path) {
          pickerPath = parsed.path;
          if (el("movePickerBreadcrumb")) {
            el("movePickerBreadcrumb").innerHTML = escapeHtml(getDriveDisplayLabel(pickerDriveId) + ": " + pickerPath);
          }
        }
        var items = parsed.items || [];
        var html = "";
        var i, it, p;
        for (i = 0; i < items.length; i++) {
          it = items[i];
          if (!it.isDirectory) { continue; }
          p = it.path || ((pickerPath === "/" ? "" : pickerPath) + "/" + it.name);
          html += '<button type="button" class="move-dir-row" data-picker-dir="' + escapeHtml(p) + '">[Folder] ' + escapeHtml(it.name || p) + '</button>';
        }
        if (!html) {
          html = '<div style="padding:12px;color:#8fa1b7;font-size:12px;">No subfolders here. You can ' + ((moveModalMode === "copy") ? "copy" : "move") + ' directly into this folder or create a new one below.</div>';
        }
        if (listEl) { listEl.innerHTML = html; }
      } catch (e) {
        if (listEl) { listEl.innerHTML = '<div style="padding:12px;color:#fca5a5;font-size:12px;">Could not read folders.</div>'; }
      }
    }, function(code, respText) {
      if (listEl) {
        listEl.innerHTML = '<div style="padding:12px;color:#fca5a5;font-size:12px;">' + escapeHtml(extractErrorText(respText, "Failed to load folders (HTTP " + code + ").")) + '</div>';
      }
    });
  }
  function openMoveModal(pathsArr, titleLabel, mode) {
    var isCopy = (mode === "copy");
    if (!pathsArr || pathsArr.length === 0) {
      setStatus(isCopy ? "Select files or folders to copy first." : "Select files or folders to move first.");
      return;
    }
    moveModalMode = isCopy ? "copy" : "move";
    moveSourceDrive = activeDriveId || "internal";
    movePathsList = pathsArr;
    pickerDriveId = moveSourceDrive;
    pickerPath = currentPath || "/";
    if (el("moveModalTitle")) {
      el("moveModalTitle").innerHTML = escapeHtml(titleLabel || ((isCopy ? "Copy " : "Move ") + pathsArr.length + " Item(s)"));
    }
    if (el("moveConfirmBtn")) {
      el("moveConfirmBtn").innerHTML = isCopy ? "Copy Here" : "Move Here";
    }
    if (el("moveSourceSummary")) {
      var sample = (pathsArr.length === 1) ? pathsArr[0] : (pathsArr.length + " selected items from " + getDriveDisplayLabel(moveSourceDrive));
      el("moveSourceSummary").innerHTML = (isCopy ? "Copying: <strong>" : "Moving: <strong>") + escapeHtml(sample) + "</strong>";
    }
    if (el("movePickerNewFolderInput")) { el("movePickerNewFolderInput").value = ""; }
    setMovePickerNote(
      isCopy
        ? "Pick a destination drive/folder, then tap Copy Here. Your originals stay untouched and byte size is verified."
        : "Pick a destination drive/folder, then tap Move Here. Cross-drive moves verify byte size before deleting the source.",
      false
    );
    populateMoveDriveSelect();
    if (el("moveModal")) { el("moveModal").style.display = "block"; }
    loadMovePickerDirs(pickerDriveId, pickerPath);
  }
  function closeMoveModal() {
    if (el("moveModal")) { el("moveModal").style.display = "none"; }
    movePathsList = [];
  }
  function createPickerFolder() {
    var inp = el("movePickerNewFolderInput");
    var name = inp ? (inp.value || "").replace(/^\s+|\s+$/g, "") : "";
    if (!name) {
      setMovePickerNote("Enter a folder name first.", true);
      return;
    }
    var body = "path=" + encodeURIComponent(pickerPath) + "&name=" + encodeURIComponent(name) + "&drive=" + encodeURIComponent(pickerDriveId);
    xhrRequest("POST", "/api/mkdir", body, "application/x-www-form-urlencoded", function() {
      if (inp) { inp.value = ""; }
      setMovePickerNote('Created folder "' + name + '".', false);
      loadMovePickerDirs(pickerDriveId, pickerPath);
    }, function(code, respText) {
      setMovePickerNote(extractErrorText(respText, "Could not create folder (HTTP " + code + ")."), true);
    });
  }
  function submitMove() {
    if (!movePathsList || movePathsList.length === 0) {
      closeMoveModal();
      return;
    }
    var isCopy = (moveModalMode === "copy");
    var endpoint = isCopy ? "/api/copy" : "/api/move";
    var confirmBtn = el("moveConfirmBtn");
    if (confirmBtn) { confirmBtn.disabled = true; }
    setMovePickerNote((isCopy ? "Copying " : "Moving ") + movePathsList.length + " item(s)...", false);
    var parts = [
      "sourceDrive=" + encodeURIComponent(moveSourceDrive),
      "destDrive=" + encodeURIComponent(pickerDriveId),
      "destDir=" + encodeURIComponent(pickerPath)
    ];
    var i;
    for (i = 0; i < movePathsList.length; i++) {
      parts.push("path=" + encodeURIComponent(movePathsList[i]));
    }
    xhrRequest("POST", endpoint, parts.join("&"), "application/x-www-form-urlencoded", function(resp) {
      if (confirmBtn) { confirmBtn.disabled = false; }
      var doneCount = movePathsList.length;
      var failCount = 0;
      var failMsg = "";
      try {
        var parsed = JSON.parse(resp);
        if (isCopy && typeof parsed.copied === "number") { doneCount = parsed.copied; }
        else if (!isCopy && typeof parsed.moved === "number") { doneCount = parsed.moved; }
        if (typeof parsed.failed === "number") { failCount = parsed.failed; }
        if (parsed.error) { failMsg = parsed.error; }
      } catch (e) {}
      selectedPathsMap = {};
      closeMoveModal();
      var summary = (isCopy ? "Copied " : "Moved ") + doneCount + " item(s) to " + getDriveDisplayLabel(pickerDriveId) + ":" + pickerPath;
      if (failCount > 0) {
        summary += " (" + failCount + " failed" + (failMsg ? ": " + failMsg : "") + ")";
      }
      setStatus(summary);
      loadDirectory(currentPath, currentQuery);
      refreshStats();
      loadDrives();
    }, function(code, respText) {
      if (confirmBtn) { confirmBtn.disabled = false; }
      setMovePickerNote(extractErrorText(respText, (isCopy ? "Copy" : "Move") + " failed (HTTP " + code + ")."), true);
    });
  }
  function updateBrowseFilterButtons() {
    var ids = { all: "bfAllBtn", folders: "bfFoldersBtn", images: "bfImagesBtn", videos: "bfVideosBtn", audio: "bfAudioBtn" };
    var k;
    for (k in ids) {
      if (ids.hasOwnProperty(k) && el(ids[k])) {
        el(ids[k]).className = (browseFilterMode === k) ? "filter-pill-btn active" : "filter-pill-btn";
      }
    }
    var recBtn = el("bfRecursiveBtn");
    if (recBtn) {
      recBtn.innerHTML = "Recursive Search: " + (browseRecursiveSearch ? "ON" : "OFF");
      recBtn.className = browseRecursiveSearch ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
      recBtn.style.marginLeft = "4px";
      recBtn.style.marginBottom = "0";
    }
  }
  function loadDirectory(path, query) {
    currentPath = path || "/";
    currentQuery = query || "";
    selectedPathsMap = {};
    renderBreadcrumbs(currentPath);
    updateBrowseFilterButtons();
    var url;
    if (browseFilterMode === "images" || browseFilterMode === "videos" || browseFilterMode === "audio") {
      url = "/api/gallery?path=" + encodeURIComponent(currentPath) + "&type=" + encodeURIComponent(browseFilterMode) + driveQuerySuffix();
      if (currentQuery) {
        url += "&q=" + encodeURIComponent(currentQuery);
      }
    } else if (browseRecursiveSearch && currentQuery) {
      url = "/api/search?path=" + encodeURIComponent(currentPath) + "&q=" + encodeURIComponent(currentQuery) + driveQuerySuffix();
    } else {
      url = "/api/list?path=" + encodeURIComponent(currentPath) + driveQuerySuffix();
      if (browseFilterMode === "folders" && !currentQuery) {
        url += "&dirsOnly=1";
      }
      if (currentQuery) {
        url += "&q=" + encodeURIComponent(currentQuery);
      }
    }
    setStatus("Loading " + currentPath + "...");
    renderDirectoryState("loading", "");
    xhrRequest("GET", url, null, null, function(text) {
      try {
        var parsed = JSON.parse(text);
        if (parsed.path) {
          currentPath = parsed.path;
          renderBreadcrumbs(currentPath);
        }
        var rows = parsed.items || [];
        if (browseFilterMode === "folders") {
          var filtered = [];
          var fi;
          for (fi = 0; fi < rows.length; fi++) {
            if (rows[fi] && rows[fi].isDirectory) { filtered.push(rows[fi]); }
          }
          rows = filtered;
        }
        renderRows(rows);
        setStatus("Showing " + rows.length + (rows.length === 1 ? " item" : " items") + " in " + currentPath + ".");
      } catch (e) {
        var parseErr = "Error reading directory list response.";
        setStatus(parseErr);
        renderDirectoryState("error", parseErr);
      }
    }, function(code, respText) {
      if (code === 404 && activeDriveId !== "internal") {
        setStatus("External drive unavailable. Returning to Internal Storage.");
        activeDriveId = "internal";
        loadDrives();
        loadDirectory("/", "");
        return;
      }
      var errMsg = extractErrorText(respText, "Directory load failed (HTTP " + code + ").");
      setStatus(errMsg);
      renderDirectoryState("error", errMsg);
    });
  }
  function openShareModal(targetPath, targetName) {
    if (isGuestRole) { return; }
    shareTargetPath = targetPath || "/";
    if (el("shareModalTargetLabel")) {
      el("shareModalTargetLabel").innerHTML = "Target: <strong>" + escapeHtml((targetName || shareTargetPath) + " (" + shareTargetPath + ")") + "</strong>";
    }
    if (el("shareResultBox")) { el("shareResultBox").style.display = "none"; }
    if (el("shareModal")) { el("shareModal").style.display = "block"; }
    loadActiveShares();
  }
  function closeShareModal() {
    if (el("shareModal")) { el("shareModal").style.display = "none"; }
  }
  function loadActiveShares() {
    var box = el("shareActiveList");
    if (!box) { return; }
    xhrRequest("GET", "/api/shares/list", null, null, function(text) {
      try {
        var parsed = JSON.parse(text);
        var items = parsed.shares || [];
        if (items.length === 0) {
          box.innerHTML = '<div style="padding:10px;color:#8fa1b7;font-size:12px;">No active share links.</div>';
          return;
        }
        var html = "";
        var i, s, usesTxt;
        for (i = 0; i < items.length; i++) {
          s = items[i];
          usesTxt = (s.maxUses && s.maxUses > 0) ? (s.uses + "/" + s.maxUses + " uses") : (s.uses + " uses");
          html += '<div style="padding:7px 9px;border-bottom:1px solid #1f2d3f;font-size:12px;">' +
            '<div style="color:#e2e8f0;font-weight:bold;">' + escapeHtml(s.label || s.targetPath) + '</div>' +
            '<div style="color:#94a3b8;font-size:11px;margin:2px 0;">' + escapeHtml(s.url || ("/s/" + s.token)) + ' &bull; ' + escapeHtml(usesTxt) + '</div>' +
            '<button type="button" class="btn btn-sm btn-red" data-share-revoke="' + escapeHtml(s.token) + '" style="margin:2px 0 0 0;">Revoke</button>' +
          '</div>';
        }
        box.innerHTML = html;
      } catch (e) {}
    }, function() {});
  }
  function createShareLinkAction() {
    var ttlMin = el("shareTtlSelect") ? el("shareTtlSelect").value : "60";
    var maxUses = el("shareMaxUsesSelect") ? el("shareMaxUsesSelect").value : "0";
    var body = "path=" + encodeURIComponent(shareTargetPath) +
      "&drive=" + encodeURIComponent(activeDriveId || "internal") +
      "&ttlMinutes=" + encodeURIComponent(ttlMin) +
      "&maxUses=" + encodeURIComponent(maxUses);
    xhrRequest("POST", "/api/shares/create", body, "application/x-www-form-urlencoded", function(text) {
      try {
        var parsed = JSON.parse(text);
        if (parsed && parsed.url) {
          var fullUrl = (window.location.origin || (window.location.protocol + "//" + window.location.host)) + parsed.url;
          if (el("shareResultUrl")) { el("shareResultUrl").value = fullUrl; }
          if (el("shareResultBox")) { el("shareResultBox").style.display = "block"; }
        }
        loadActiveShares();
      } catch (e) { setStatus("Could not parse created share link."); }
    }, function(code, respText) {
      setStatus(extractErrorText(respText, "Could not create share link (HTTP " + code + ")."));
    });
  }
  function applyGuestModeUi() {
    if (!isGuestRole) { return; }
    audioPlaybackTarget = "browser";
    var hideIds = [
      "tabControlsNavItem", "tabPhoneBtNavItem", "tabAlertsNavItem",
      "tabDiagnosticsNavItem", "tabGamesNavItem", "tabWhatsAppNavItem",
      "tabAssistantNavItem", "adminCard", "uploadFormCard", "newFolderFormTable", "newTextFileBtn",
      "pinCurrentFolderBtn", "batchCopyBtn", "batchMoveBtn", "batchDeleteBtn",
      "viewerDeleteBtn", "viewerEditBtn", "viewerPlayOnHostBtn", "audioTargetHostBtn",
      "qaAudioBtn", "qaCameraBtn", "qaClipBtn", "qaPhoneBtBtn", "qaLogsBtn",
      "svcAudioRow", "telemetryToggleBtn", "heroGoControlsBtn", "heroLogsJumpBtn",
      "hostAwakeCard", "toolsHeading", "toolsSub", "toolsGridWrap"
    ];
    var i, node;
    for (i = 0; i < hideIds.length; i++) {
      node = el(hideIds[i]);
      if (node && node.style) { node.style.display = "none"; }
    }
    if (el("filesAudioHint")) {
      el("filesAudioHint").innerHTML = "Read-Only Guest Access &bull; Browse, stream &amp; download";
    }
  }
  function renderWifiBarsHtml(level) {
    var lvl = typeof level === "number" ? level : 0;
    var h = [5, 8, 11, 14];
    var out = "";
    var idx;
    for (idx = 0; idx < 4; idx++) {
      out += '<span class="wifi-b' + (idx < lvl ? " on" : "") + '" style="height:' + h[idx] + 'px;"></span>';
    }
    return out;
  }
  function refreshStats() {
    var statsUrl = "/api/stats" + ((activeDriveId && activeDriveId !== "internal") ? ("?drive=" + encodeURIComponent(activeDriveId)) : "");
    xhrRequest("GET", statsUrl, null, null, function(text) {
      try {
        var s = JSON.parse(text);
        if (s.deviceModel && el("heroModelLabel")) {
          el("heroModelLabel").innerHTML = escapeHtml(s.deviceModel);
        }
        var bat = (s.batteryPercent !== undefined && s.batteryPercent >= 0) ? (s.batteryPercent + "%") : "N/A";
        var chg = s.isCharging ? " (Charging)" : "";
        el("batteryChip").innerHTML = "Battery: " + escapeHtml(bat + chg);
        el("vitalBatVal").innerHTML = escapeHtml(bat);
        el("vitalBatSub").innerHTML = s.isCharging ? "Charging" : "On battery";
        setRingPercent("vitalBatRing", s.batteryPercent || 0);

        var pct = s.usedPercent !== undefined ? s.usedPercent : 0;
        if (pct < 0) { pct = 0; }
        if (pct > 100) { pct = 100; }
        el("storageChip").innerHTML =
          "Storage: " + escapeHtml(formatBytes(s.usedBytes) + " / " + formatBytes(s.totalBytes) + " (" + formatBytes(s.freeBytes) + " free)") +
          '<span class="bar-track"><span class="bar-fill" style="width:' + pct + '%;"></span></span>';
        el("vitalStoVal").innerHTML = escapeHtml(formatBytes(s.freeBytes));
        el("vitalStoSub").innerHTML = "free of " + escapeHtml(formatBytes(s.totalBytes));
        setRingPercent("vitalStoRing", pct);

        if (s.ramTotalBytes) {
          el("ramHeaderChip").innerHTML = "RAM: " + escapeHtml((s.ramUsedPercent || 0) + "%");
          el("teleRamVal").innerHTML = escapeHtml(formatBytes(s.ramUsedBytes) + " / " + formatBytes(s.ramTotalBytes));
          el("teleRamSub").innerHTML = escapeHtml((s.ramUsedPercent || 0) + "% used") + " &bull; " + escapeHtml(formatBytes(s.ramAvailBytes) + " free");
          el("ramBarFill").style.width = (s.ramUsedPercent || 0) + "%";
          el("vitalRamVal").innerHTML = escapeHtml(formatBytes(s.ramAvailBytes));
          el("vitalRamSub").innerHTML = "free of " + escapeHtml(formatBytes(s.ramTotalBytes));
          setRingPercent("vitalRamRing", s.ramUsedPercent || 0);
        }

        if (typeof s.cpuLoadPercent === "number") {
          el("vitalCpuVal").innerHTML = escapeHtml(s.cpuLoadPercent + "%");
          el("vitalCpuSub").innerHTML = escapeHtml((s.cpuCores || 1) + " cores");
          setRingPercent("vitalCpuRing", s.cpuLoadPercent);
        }

        el("wifiHeaderChip").innerHTML = s.wifiConnected ? ("Wi-Fi: " + (s.wifiLinkMbps ? (s.wifiLinkMbps + " Mbps") : "OK")) : "Wi-Fi: Off";
        var rxLbl = s.rxRateLabel || formatBytes(s.rxBytesPerSec || 0) + "/s";
        var txLbl = s.txRateLabel || formatBytes(s.txBytesPerSec || 0) + "/s";
        el("vitalNetVal").innerHTML = "&darr; " + escapeHtml(rxLbl);
        el("vitalNetSub").innerHTML = "&uarr; " + escapeHtml(txLbl) + (s.wifiLinkMbps ? (" &bull; " + s.wifiLinkMbps + "M") : "");
        setRingPercent("vitalNetRing", s.wifiConnected ? Math.max(25, (s.wifiSignalLevel || 1) * 25) : 8);

        var tempVal = (s.batteryTempC && s.batteryTempC > 0) ? (Number(s.batteryTempC).toFixed(0) + " &deg;C") : "-- &deg;C";
        var tempLabel = (s.batteryTempC && s.batteryTempC > 0) ? (Number(s.batteryTempC).toFixed(1) + " C") : "-- C";
        var voltLabel = (s.batteryVoltageMv && s.batteryVoltageMv > 0) ? ((s.batteryVoltageMv / 1000).toFixed(2) + "V") : "-- V";
        el("vitalTempVal").innerHTML = tempVal;
        el("vitalTempSub").innerHTML = escapeHtml(s.thermalStatus || "Nominal") + " &bull; " + escapeHtml(voltLabel);
        setRingPercent("vitalTempRing", (s.batteryTempC && s.batteryTempC > 0) ? Math.round((s.batteryTempC / 60) * 100) : 40);

        el("teleBatVal").innerHTML = escapeHtml(bat + chg);
        el("teleBatSub").innerHTML = escapeHtml(tempLabel) + " &bull; " + escapeHtml(voltLabel) + " &bull; " + escapeHtml(s.batteryHealth || "Normal");
        var therm = (s.thermalStatus || "Nominal").toUpperCase();
        var tBadge = el("thermalBadge");
        tBadge.innerHTML = escapeHtml(therm);
        tBadge.className = (therm === "HOT" || therm === "CRITICAL" || therm === "EMERGENCY") ? "player-badge alerting" : ((therm === "MODERATE" || therm === "WARM") ? "player-badge paused" : "player-badge playing");
        el("teleWifiVal").innerHTML = escapeHtml(s.wifiConnected ? ((s.wifiSignalDbm > -120 ? (s.wifiSignalDbm + " dBm") : "Connected")) : "Offline") + '<span class="wifi-bars">' + renderWifiBarsHtml(s.wifiSignalLevel || 0) + '</span>';
        el("teleWifiSub").innerHTML = escapeHtml(s.wifiSummary || "Wi-Fi") + " &bull; Device Up: " + escapeHtml(s.deviceUptimeLabel || "--");
        el("serverUptimeHint").innerHTML = "Server uptime: " + escapeHtml(s.serverUptimeLabel || "--");
        el("thumbCacheHint").innerHTML = "Thumb cache: " + escapeHtml((s.thumbCacheFiles || 0) + " items (" + formatBytes(s.thumbCacheBytes || 0) + ")");
        el("teleTrafficVal").innerHTML = escapeHtml(formatBytes(s.bytesServed || 0));
        el("teleTrafficSub").innerHTML = escapeHtml((s.requestsHandled || 0) + " requests served");
        el("heroReqCount").innerHTML = escapeHtml((s.requestsHandled || 0) + " requests") + " &bull; " + escapeHtml(formatBytes(s.bytesServed || 0) + " served");
        el("svcLogSummary").innerHTML = escapeHtml((s.requestsHandled || 0) + " requests") + " &bull; Up " + escapeHtml(s.serverUptimeLabel || "--");
        if (el("lockSessionBtn")) {
          el("lockSessionBtn").style.display = s.pinLockEnabled ? "inline-block" : "none";
        }

        var logs = s.recentRequests || [];
        var logBox = el("reqLogBox");
        if (logs.length === 0) {
          logBox.innerHTML = "No browser requests recorded yet.";
        } else {
          var lHtml = "";
          var li, lr;
          for (li = 0; li < logs.length; li++) {
            lr = logs[li];
            lHtml += '<div class="req-row">[' + escapeHtml(lr.time) + '] ' + escapeHtml(lr.method) + ' ' + escapeHtml(lr.path) + ' -> HTTP ' + lr.status + ' (' + formatBytes(lr.bytes) + ')</div>';
          }
          logBox.innerHTML = lHtml;
        }
      } catch (e) {
        setStatus("Could not parse device stats.");
      }
    }, function(code) {
      setStatus("Stats refresh failed (HTTP " + code + ").");
    });
  }
  function createFolderAction() {
    var input = el("newFolderInput");
    var folderName = (input.value || "").replace(/^\s+|\s+$/g, "");
    if (!folderName) {
      setStatus("Enter a folder name first.");
      return;
    }
    var body = "path=" + encodeURIComponent(currentPath) + "&name=" + encodeURIComponent(folderName) + driveQuerySuffix();
    xhrRequest("POST", "/api/mkdir", body, "application/x-www-form-urlencoded", function() {
      input.value = "";
      setStatus('Created folder "' + folderName + '".');
      loadDirectory(currentPath, currentQuery);
    }, function(code, respText) {
      setStatus(extractErrorText(respText, "Could not create folder (HTTP " + code + ")."));
    });
  }
  function performRename(filePath, oldName) {
    if (!filePath) {
      return;
    }
    var nextName = window.prompt('Rename "' + oldName + '" to:', oldName);
    if (nextName === null) {
      return;
    }
    nextName = nextName.replace(/^\s+|\s+$/g, "");
    if (!nextName || nextName === oldName) {
      return;
    }
    var body = "path=" + encodeURIComponent(filePath) + "&newName=" + encodeURIComponent(nextName) + driveQuerySuffix();
    xhrRequest("POST", "/api/rename", body, "application/x-www-form-urlencoded", function() {
      setStatus('Renamed "' + oldName + '" to "' + nextName + '".');
      loadDirectory(currentPath, currentQuery);
    }, function(code, respText) {
      setStatus(extractErrorText(respText, "Rename failed (HTTP " + code + ")."));
    });
  }
  function setTextEditorStatus(msg, tone) {
    var statusEl = el("textEditorStatus");
    if (!statusEl) { return; }
    statusEl.innerHTML = escapeHtml(msg || "");
    if (tone === "ok") {
      statusEl.className = "text-editor-status text-editor-status-ok";
    } else if (tone === "err") {
      statusEl.className = "text-editor-status text-editor-status-err";
    } else {
      statusEl.className = "text-editor-status";
    }
  }
  function setTextEditorDirty(flag) {
    textEditorDirty = !!flag;
    var badge = el("textEditorDirtyBadge");
    if (badge) {
      badge.style.display = textEditorDirty ? "inline-block" : "none";
    }
  }
  function detectEditorLanguage(fileName) {
    var lower = (fileName || "").toLowerCase();
    var dot = lower.lastIndexOf(".");
    var ext = dot >= 0 ? lower.substring(dot + 1) : "";
    if (ext === "json" || ext === "jsonl") { return "JSON"; }
    if (ext === "js" || ext === "mjs" || ext === "cjs" || ext === "ts") { return "JS"; }
    if (ext === "kt" || ext === "kts") { return "KT"; }
    if (ext === "java") { return "JAVA"; }
    if (ext === "html" || ext === "htm" || ext === "svg") { return "HTML"; }
    if (ext === "xml" || ext === "gradle") { return "XML"; }
    if (ext === "css" || ext === "scss") { return "CSS"; }
    if (ext === "py") { return "PY"; }
    if (ext === "sh" || ext === "bash" || ext === "zsh") { return "SH"; }
    if (ext === "md" || ext === "markdown") { return "MD"; }
    if (ext === "yml" || ext === "yaml" || ext === "toml" || ext === "properties" || ext === "ini") { return "CFG"; }
    return "TXT";
  }
  var CODE_KW_MAP = {
    "fun":1,"val":1,"var":1,"if":1,"else":1,"when":1,"for":1,"while":1,"return":1,
    "class":1,"object":1,"interface":1,"data":1,"sealed":1,"private":1,"public":1,
    "import":1,"package":1,"function":1,"switch":1,"case":1,"break":1,"continue":1,
    "try":1,"catch":1,"finally":1,"throw":1,"new":1,"def":1,"from":1,"as":1,
    "const":1,"let":1,"async":1,"await":1,"extends":1,"implements":1,"void":1,
    "in":1,"is":1,"typeof":1,"export":1,"default":1,"do":1,"elif":1,"pass":1,"with":1
  };
  var CODE_BOOL_MAP = {
    "true":1,"false":1,"null":1,"undefined":1,"none":1,"nil":1,"this":1,"super":1,"self":1
  };
  function tokenizeCodeToHtml(rawText, lang) {
    var src = rawText || "";
    if (src.length === 0) { return " "; }
    if (lang === "TXT" || src.length > 120000) {
      return escapeHtml(src) + "\n";
    }
    var out = [];
    var i = 0;
    var n = src.length;
    var ch, nxt, j, word, lowerWord;
    while (i < n) {
      ch = src.charAt(i);
      nxt = (i + 1 < n) ? src.charAt(i + 1) : "";
      if ((lang !== "PY" && lang !== "SH" && lang !== "CFG") && ch === "/" && nxt === "/") {
        j = src.indexOf("\n", i);
        if (j < 0) { j = n; }
        out.push('<span class="tok-cmt">' + escapeHtml(src.substring(i, j)) + '</span>');
        i = j;
        continue;
      }
      if ((lang !== "PY" && lang !== "SH") && ch === "/" && nxt === "*") {
        j = src.indexOf("*/", i + 2);
        j = (j < 0) ? n : (j + 2);
        out.push('<span class="tok-cmt">' + escapeHtml(src.substring(i, j)) + '</span>');
        i = j;
        continue;
      }
      if ((lang === "PY" || lang === "SH" || lang === "CFG" || lang === "MD") && ch === "#") {
        j = src.indexOf("\n", i);
        if (j < 0) { j = n; }
        var clsHash = (lang === "MD") ? "tok-kw" : "tok-cmt";
        out.push('<span class="' + clsHash + '">' + escapeHtml(src.substring(i, j)) + '</span>');
        i = j;
        continue;
      }
      if (lang === "HTML" || lang === "XML") {
        if (src.substring(i, i + 4) === "<!--") {
          j = src.indexOf("-->", i + 4);
          j = (j < 0) ? n : (j + 3);
          out.push('<span class="tok-cmt">' + escapeHtml(src.substring(i, j)) + '</span>');
          i = j;
          continue;
        }
        if (ch === "<") {
          j = i + 1;
          while (j < n && src.charAt(j) !== ">" && !/[\s>]/.test(src.charAt(j))) { j++; }
          out.push('<span class="tok-tag">' + escapeHtml(src.substring(i, j)) + '</span>');
          i = j;
          continue;
        }
      }
      if (ch === '"' || ch === "'") {
        var quote = ch;
        j = i + 1;
        while (j < n) {
          var c2 = src.charAt(j);
          if (c2 === "\\") { j += 2; continue; }
          if (c2 === quote || c2 === "\n") {
            if (c2 === quote) { j++; }
            break;
          }
          j++;
        }
        var strTok = src.substring(i, j);
        var k = j;
        while (k < n && (src.charAt(k) === " " || src.charAt(k) === "\t")) { k++; }
        var strCls = (lang === "JSON" && k < n && src.charAt(k) === ":") ? "tok-key" : "tok-str";
        out.push('<span class="' + strCls + '">' + escapeHtml(strTok) + '</span>');
        i = j;
        continue;
      }
      if (/[0-9]/.test(ch)) {
        j = i + 1;
        while (j < n && /[0-9a-fA-FxX._]/.test(src.charAt(j))) { j++; }
        out.push('<span class="tok-num">' + escapeHtml(src.substring(i, j)) + '</span>');
        i = j;
        continue;
      }
      if (/[A-Za-z_$]/.test(ch)) {
        j = i + 1;
        while (j < n && /[A-Za-z0-9_$-]/.test(src.charAt(j))) { j++; }
        word = src.substring(i, j);
        lowerWord = word.toLowerCase();
        if (CODE_KW_MAP[lowerWord]) {
          out.push('<span class="tok-kw">' + escapeHtml(word) + '</span>');
        } else if (CODE_BOOL_MAP[lowerWord]) {
          out.push('<span class="tok-bool">' + escapeHtml(word) + '</span>');
        } else {
          out.push(escapeHtml(word));
        }
        i = j;
        continue;
      }
      j = i + 1;
      while (j < n && !/[A-Za-z0-9_$"'\<\>#\/]/.test(src.charAt(j))) { j++; }
      out.push(escapeHtml(src.substring(i, j)));
      i = j;
    }
    return out.join("") + "\n";
  }
  function syncTextEditorScroll() {
    var area = el("textEditorTextarea");
    var hl = el("textEditorHighlight");
    var gutter = el("textEditorGutter");
    if (!area) { return; }
    if (hl) {
      hl.scrollTop = area.scrollTop;
      hl.scrollLeft = area.scrollLeft;
    }
    if (gutter) {
      gutter.scrollTop = area.scrollTop;
    }
  }
  function renderTextEditorVisuals() {
    var area = el("textEditorTextarea");
    var hl = el("textEditorHighlight");
    var gutter = el("textEditorGutter");
    var langBadge = el("textEditorLangBadge");
    var nameInput = el("textEditorNameInput");
    var hlBtn = el("textEditorHlToggleBtn");
    var wrapBtn = el("textEditorWrapToggleBtn");
    if (!area) { return; }
    var fileName = (nameInput && nameInput.value) ? nameInput.value : textEditorFileName;
    var lang = detectEditorLanguage(fileName);
    if (langBadge) {
      langBadge.innerHTML = escapeHtml(lang);
    }
    var val = area.value || "";
    var lineCount = val.length === 0 ? 1 : val.split("\n").length;
    if (gutter) {
      var nums = [];
      var ln;
      var cappedLines = lineCount > 5000 ? 5000 : lineCount;
      for (ln = 1; ln <= cappedLines; ln++) {
        nums.push(String(ln));
      }
      if (lineCount > 5000) { nums.push("..."); }
      gutter.innerHTML = nums.join("\n");
    }
    var useHighlight = textEditorHighlightOn && !area.disabled && val.length <= 120000;
    if (hl) {
      hl.style.display = useHighlight ? "block" : "none";
      hl.innerHTML = useHighlight ? tokenizeCodeToHtml(val, lang) : "";
      hl.className = textEditorWrapOn ? "text-editor-highlight" : "text-editor-highlight nowrap";
    }
    var cls = "text-editor-textarea";
    if (useHighlight) { cls += " hl-active"; }
    if (!textEditorWrapOn) { cls += " nowrap"; }
    area.className = cls;
    if (hlBtn) {
      hlBtn.className = textEditorHighlightOn ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    if (wrapBtn) {
      wrapBtn.className = textEditorWrapOn ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    syncTextEditorScroll();
  }
  function updateTextEditorStats() {
    var area = el("textEditorTextarea");
    var stats = el("textEditorStats");
    if (!area || !stats) { return; }
    var val = area.value || "";
    var lines = val.length === 0 ? 1 : val.split("\n").length;
    var bytes = val.length;
    try {
      bytes = unescape(encodeURIComponent(val)).length;
    } catch (e) {}
    stats.innerHTML = lines + (lines === 1 ? " line" : " lines") + " &bull; " + val.length + " chars &bull; " + formatBytes(bytes);
    renderTextEditorVisuals();
  }
  function toggleTextEditorFind(forceOpen) {
    textEditorFindOpen = (typeof forceOpen === "boolean") ? forceOpen : !textEditorFindOpen;
    var bar = el("textEditorFindBar");
    var btn = el("textEditorFindToggleBtn");
    if (bar) {
      bar.style.display = textEditorFindOpen ? "flex" : "none";
    }
    if (btn) {
      btn.className = textEditorFindOpen ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    if (textEditorFindOpen && el("textEditorFindInput")) {
      try { el("textEditorFindInput").focus(); } catch (e) {}
    }
  }
  function findNextInTextEditor() {
    var area = el("textEditorTextarea");
    var findInput = el("textEditorFindInput");
    var status = el("textEditorFindStatus");
    if (!area || !findInput) { return false; }
    var needle = findInput.value || "";
    if (!needle) {
      if (status) { status.innerHTML = "Enter search text"; }
      return false;
    }
    var hay = area.value || "";
    var startAt = (typeof area.selectionEnd === "number") ? area.selectionEnd : textEditorLastFindPos;
    var idx = hay.indexOf(needle, startAt);
    if (idx < 0 && startAt > 0) {
      idx = hay.indexOf(needle, 0);
    }
    if (idx < 0) {
      if (status) { status.innerHTML = "No match"; }
      return false;
    }
    textEditorLastFindPos = idx + needle.length;
    try {
      area.focus();
      area.selectionStart = idx;
      area.selectionEnd = idx + needle.length;
    } catch (e) {}
    if (status) { status.innerHTML = "Found at char " + (idx + 1); }
    return true;
  }
  function replaceNextInTextEditor() {
    var area = el("textEditorTextarea");
    var findInput = el("textEditorFindInput");
    var repInput = el("textEditorReplaceInput");
    var status = el("textEditorFindStatus");
    if (!area || !findInput || area.disabled) { return; }
    var needle = findInput.value || "";
    if (!needle) { return; }
    var replacement = repInput ? (repInput.value || "") : "";
    var s = area.selectionStart;
    var e = area.selectionEnd;
    if (typeof s === "number" && typeof e === "number" && area.value.substring(s, e) === needle) {
      area.value = area.value.substring(0, s) + replacement + area.value.substring(e);
      area.selectionStart = s;
      area.selectionEnd = s + replacement.length;
      setTextEditorDirty(area.value !== textEditorInitialContent);
      updateTextEditorStats();
      if (status) { status.innerHTML = "Replaced 1 match"; }
    }
    findNextInTextEditor();
  }
  function replaceAllInTextEditor() {
    var area = el("textEditorTextarea");
    var findInput = el("textEditorFindInput");
    var repInput = el("textEditorReplaceInput");
    var status = el("textEditorFindStatus");
    if (!area || !findInput || area.disabled) { return; }
    var needle = findInput.value || "";
    if (!needle) { return; }
    var replacement = repInput ? (repInput.value || "") : "";
    var parts = (area.value || "").split(needle);
    var hits = parts.length - 1;
    if (hits <= 0) {
      if (status) { status.innerHTML = "0 matches"; }
      return;
    }
    area.value = parts.join(replacement);
    setTextEditorDirty(area.value !== textEditorInitialContent);
    updateTextEditorStats();
    if (status) { status.innerHTML = "Replaced " + hits + (hits === 1 ? " match" : " matches"); }
  }
  function openNewTextFileEditor() {
    if (isGuestRole) {
      setStatus("Read-only guest access. Admin PIN required to create files.");
      return;
    }
    if (!hostProUnlocked) {
      notifyWebProRequired("Text File Editor");
      return;
    }
    var modal = el("textEditorModal");
    var badge = el("textEditorModeBadge");
    var nameInput = el("textEditorNameInput");
    var pathLabel = el("textEditorPathLabel");
    var area = el("textEditorTextarea");
    var saveBtn = el("textEditorSaveBtn");
    if (!modal || !area || !nameInput) { return; }
    textEditorMode = "create";
    textEditorTargetPath = currentPath || "/";
    textEditorFileName = "";
    textEditorInitialContent = "";
    if (badge) {
      badge.innerHTML = "NEW FILE";
      badge.className = "text-editor-badge text-editor-badge-new";
    }
    nameInput.value = "";
    nameInput.removeAttribute("readonly");
    nameInput.placeholder = "Enter file name (e.g. notes.txt)";
    if (pathLabel) {
      pathLabel.innerHTML = "Folder: " + escapeHtml(textEditorTargetPath);
    }
    area.value = "";
    area.disabled = false;
    if (saveBtn) {
      saveBtn.disabled = false;
      saveBtn.innerHTML = "Create &amp; Save";
    }
    setTextEditorDirty(false);
    updateTextEditorStats();
    setTextEditorStatus("Enter a filename and content, then click Create & Save (or Ctrl+S).", "");
    modal.style.display = "block";
    try { nameInput.focus(); } catch (e) {}
  }
  function openTextFileEditor(filePath, fileName) {
    if (isGuestRole) {
      setStatus("Read-only guest access. Admin PIN required to edit files.");
      return;
    }
    if (!hostProUnlocked) {
      notifyWebProRequired("Text File Editor");
      return;
    }
    if (!filePath) { return; }
    var modal = el("textEditorModal");
    var badge = el("textEditorModeBadge");
    var nameInput = el("textEditorNameInput");
    var pathLabel = el("textEditorPathLabel");
    var area = el("textEditorTextarea");
    var saveBtn = el("textEditorSaveBtn");
    if (!modal || !area || !nameInput) { return; }
    textEditorMode = "save";
    textEditorTargetPath = filePath;
    textEditorFileName = fileName || "";
    textEditorInitialContent = "";
    if (badge) {
      badge.innerHTML = "EDITING";
      badge.className = "text-editor-badge";
    }
    nameInput.value = textEditorFileName;
    nameInput.setAttribute("readonly", "readonly");
    if (pathLabel) {
      pathLabel.innerHTML = "Path: " + escapeHtml(filePath);
    }
    area.value = "Loading file...";
    area.disabled = true;
    if (saveBtn) {
      saveBtn.disabled = true;
      saveBtn.innerHTML = "Save";
    }
    setTextEditorDirty(false);
    updateTextEditorStats();
    setTextEditorStatus("Loading file from Android device...", "");
    modal.style.display = "block";

    var url = "/api/text?path=" + encodeURIComponent(filePath) + driveQuerySuffix();
    xhrRequest("GET", url, null, null, function(respText) {
      var data;
      try {
        data = JSON.parse(respText);
      } catch (e) {
        area.value = "";
        setTextEditorStatus("Could not parse server response.", "err");
        return;
      }
      if (!data || !data.ok) {
        area.value = "";
        setTextEditorStatus((data && data.error) ? data.error : "Unable to load file.", "err");
        return;
      }
      textEditorFileName = data.name || textEditorFileName;
      textEditorTargetPath = data.path || textEditorTargetPath;
      textEditorInitialContent = (typeof data.content === "string") ? data.content : "";
      nameInput.value = textEditorFileName;
      if (pathLabel) {
        pathLabel.innerHTML = "Path: " + escapeHtml(textEditorTargetPath) + (data.modified ? (" &bull; Modified " + escapeHtml(data.modified)) : "");
      }
      area.value = textEditorInitialContent;
      area.disabled = false;
      if (saveBtn) { saveBtn.disabled = false; }
      setTextEditorDirty(false);
      updateTextEditorStats();
      setTextEditorStatus("Ready. Press Ctrl+S (or Cmd+S) to save changes.", "");
      try { area.focus(); } catch (e) {}
    }, function(code, respText) {
      area.value = "";
      setTextEditorStatus(extractErrorText(respText, "Could not load file (HTTP " + code + ")."), "err");
    });
  }
  function saveTextEditorFile() {
    if (textEditorSaving || isGuestRole) { return; }
    var nameInput = el("textEditorNameInput");
    var area = el("textEditorTextarea");
    var saveBtn = el("textEditorSaveBtn");
    var badge = el("textEditorModeBadge");
    var pathLabel = el("textEditorPathLabel");
    if (!area || !nameInput || area.disabled) { return; }
    var content = area.value || "";
    var fileName = (nameInput.value || "").replace(/^\s+|\s+$/g, "");
    if (textEditorMode === "create") {
      if (!fileName) {
        setTextEditorStatus("Please enter a valid file name (e.g. notes.txt).", "err");
        try { nameInput.focus(); } catch (e) {}
        return;
      }
    }
    textEditorSaving = true;
    if (saveBtn) {
      saveBtn.disabled = true;
      saveBtn.innerHTML = "Saving...";
    }
    setTextEditorStatus("Saving to Android device...", "");
    var body = "mode=" + encodeURIComponent(textEditorMode) +
      "&path=" + encodeURIComponent(textEditorTargetPath) +
      "&content=" + encodeURIComponent(content) +
      driveQuerySuffix();
    if (textEditorMode === "create") {
      body += "&name=" + encodeURIComponent(fileName);
    }
    xhrRequest("POST", "/api/text", body, "application/x-www-form-urlencoded", function(respText) {
      textEditorSaving = false;
      var data = null;
      try { data = JSON.parse(respText); } catch (e) {}
      if (!data || !data.ok) {
        if (saveBtn) {
          saveBtn.disabled = false;
          saveBtn.innerHTML = (textEditorMode === "create") ? "Create &amp; Save" : "Save";
        }
        setTextEditorStatus((data && data.error) ? data.error : "Save failed.", "err");
        return;
      }
      textEditorMode = "save";
      textEditorTargetPath = data.path || textEditorTargetPath;
      textEditorFileName = data.name || fileName;
      textEditorInitialContent = content;
      if (badge) {
        badge.innerHTML = "EDITING";
        badge.className = "text-editor-badge";
      }
      nameInput.value = textEditorFileName;
      nameInput.setAttribute("readonly", "readonly");
      if (pathLabel) {
        pathLabel.innerHTML = "Path: " + escapeHtml(textEditorTargetPath) + (data.modified ? (" &bull; Modified " + escapeHtml(data.modified)) : "");
      }
      if (saveBtn) {
        saveBtn.disabled = false;
        saveBtn.innerHTML = "Save";
      }
      setTextEditorDirty(false);
      updateTextEditorStats();
      var now = new Date();
      var hh = (now.getHours() < 10 ? "0" : "") + now.getHours();
      var mm = (now.getMinutes() < 10 ? "0" : "") + now.getMinutes();
      var ss = (now.getSeconds() < 10 ? "0" : "") + now.getSeconds();
      setTextEditorStatus("Saved \"" + textEditorFileName + "\" at " + hh + ":" + mm + ":" + ss + ".", "ok");
      setStatus("Saved text file \"" + textEditorFileName + "\".");
      loadDirectory(currentPath, currentQuery);
    }, function(code, respText) {
      textEditorSaving = false;
      if (saveBtn) {
        saveBtn.disabled = false;
        saveBtn.innerHTML = (textEditorMode === "create") ? "Create &amp; Save" : "Save";
      }
      setTextEditorStatus(extractErrorText(respText, "Save failed (HTTP " + code + ")."), "err");
    });
  }
  function closeTextEditor() {
    if (textEditorDirty) {
      var leave = window.confirm("Discard unsaved changes?");
      if (!leave) { return; }
    }
    var modal = el("textEditorModal");
    if (modal) { modal.style.display = "none"; }
    setTextEditorDirty(false);
  }
  function stopMediaPlayback() {
    var stage = el("viewerStage");
    var videos = stage.getElementsByTagName("video");
    var i;
    for (i = 0; i < videos.length; i++) {
      try {
        videos[i].pause();
        videos[i].src = "";
      } catch (e) {}
    }
    var audios = stage.getElementsByTagName("audio");
    for (i = 0; i < audios.length; i++) {
      try {
        audios[i].pause();
        audios[i].src = "";
      } catch (e) {}
    }
  }
  var activeAudioDurationMs = 0;
  var audioPollBusy = false;
  var hostPollBusy = false;
  var phonePollBusy = false;
  var btPollBusy = false;
  var activePhoneContacts = [];
  var selectedSimIdCache = "";
  var btScanningCache = false;
  function formatTimeMs(ms) {
    if (typeof ms !== "number" || isNaN(ms) || ms < 0) {
      return "00:00";
    }
    var totalSec = Math.floor(ms / 1000);
    var min = Math.floor(totalSec / 60);
    var sec = totalSec % 60;
    return (min < 10 ? "0" : "") + min + ":" + (sec < 10 ? "0" : "") + sec;
  }
  function loadAudioQueue() {
    if (!queueDrawerOpen) {
      return;
    }
    xhrRequest("GET", "/api/audio/queue", null, null, function(text) {
      try {
        var parsed = JSON.parse(text);
        var items = parsed.items || [];
        var drawer = el("audioQueueDrawer");
        if (items.length === 0) {
          drawer.innerHTML = '<div class="queue-empty">Queue is empty. Tap Play Music to load tracks from current folder.</div>';
          return;
        }
        var html = "";
        var i, qItem, cls;
        for (i = 0; i < items.length; i++) {
          qItem = items[i];
          cls = qItem.current ? "queue-row current" : "queue-row";
          html += '<div class="' + cls + '" data-queue-idx="' + qItem.index + '">' +
            (qItem.index + 1) + '. ' + escapeHtml(qItem.name) +
            (qItem.current ? ' (Now Playing)' : '') +
            '</div>';
        }
        drawer.innerHTML = html;
      } catch (e) {}
    }, function() {});
  }
  function renderAudioStatus(s) {
    if (!s) {
      return;
    }
    lastHostAudioStatus = s;
    var st = s.state || "stopped";
    var badge = el("audioStateBadge");
    var svcPill = el("svcAudioPill");
    if (st === "playing") {
      badge.className = "player-badge playing";
      badge.innerHTML = "PLAYING";
      el("audioToggleBtn").innerHTML = "Pause";
      if (svcPill) { svcPill.className = "player-badge playing"; svcPill.innerHTML = "PLAYING"; }
    } else if (st === "paused") {
      badge.className = "player-badge paused";
      badge.innerHTML = "PAUSED";
      el("audioToggleBtn").innerHTML = "Play";
      if (svcPill) { svcPill.className = "player-badge paused"; svcPill.innerHTML = "PAUSED"; }
    } else {
      badge.className = "player-badge";
      badge.innerHTML = "IDLE";
      el("audioToggleBtn").innerHTML = "Play";
      if (svcPill) { svcPill.className = "player-badge"; svcPill.innerHTML = "IDLE"; }
    }
    var track = s.trackName ? s.trackName : "No audio playing on host device";
    el("audioTrackName").innerHTML = escapeHtml(track);
    if (el("svcAudioSub")) {
      el("svcAudioSub").innerHTML = escapeHtml(s.trackName ? s.trackName : "Tap to manage playback & queue");
    }
    if (s.queueCount && s.queueCount > 0 && s.queueIndex >= 0) {
      el("audioQueueLabel").innerHTML = "Track " + (s.queueIndex + 1) + " of " + s.queueCount;
    } else {
      el("audioQueueLabel").innerHTML = "";
    }
    var pos = typeof s.positionMs === "number" ? s.positionMs : 0;
    var dur = typeof s.durationMs === "number" ? s.durationMs : 0;
    activeAudioDurationMs = dur;
    el("audioTimeLabel").innerHTML = formatTimeMs(pos) + " / " + formatTimeMs(dur);
    if (typeof s.volumePercent === "number") {
      el("audioVolLabel").innerHTML = "Vol: " + s.volumePercent + "%";
    }
    var shufBtn = el("audioShuffleBtn");
    if (shufBtn) {
      shufBtn.innerHTML = s.shuffle ? "Shuffle: ON" : "Shuffle: OFF";
      shufBtn.className = s.shuffle ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    var repBtn = el("audioRepeatBtn");
    if (repBtn) {
      var rep = (s.repeat || "off").toUpperCase();
      repBtn.innerHTML = "Repeat: " + rep;
      repBtn.className = (rep !== "OFF") ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    var pct = dur > 0 ? Math.round((pos / dur) * 100) : 0;
    if (pct < 0) { pct = 0; }
    if (pct > 100) { pct = 100; }
    el("audioProgFill").style.width = pct + "%";
    var trackKey = (s.trackPath || "") + "|" + (s.queueCount || 0) + "|" + (s.shuffle ? "1" : "0");
    if (queueDrawerOpen && trackKey !== lastRenderedTrackPath) {
      lastRenderedTrackPath = trackKey;
      loadAudioQueue();
    }
    if (pendingHostSeekMs > 0 && st === "playing" && dur > 0) {
      var sk = pendingHostSeekMs;
      pendingHostSeekMs = 0;
      sendAudioCommand("seek", "ms=" + encodeURIComponent(String(sk)), "Resumed on host");
    }
    updateSleepTimerDisplay();
    updateMiniPlayerUi();
    if (s.error) {
      setStatus(s.error);
    }
  }
  function sendAudioCommand(action, bodyStr, statusMsg) {
    xhrRequest("POST", "/api/audio/" + action, bodyStr || "", "application/x-www-form-urlencoded", function(text) {
      try {
        var parsed = JSON.parse(text);
        renderAudioStatus(parsed);
        if (queueDrawerOpen) {
          loadAudioQueue();
        }
        if (statusMsg && parsed.trackName) {
          setStatus(statusMsg + ": " + parsed.trackName);
        }
      } catch (e) {
        setStatus("Host audio response error.");
      }
    }, function(code, respText) {
      try {
        var errObj = JSON.parse(respText);
        renderAudioStatus(errObj);
      } catch (e) {}
      setStatus(extractErrorText(respText, "Host audio command failed (HTTP " + code + ")."));
    });
  }
  function pollAudioStatus() {
    if (audioPollBusy) {
      return;
    }
    audioPollBusy = true;
    xhrRequest("GET", "/api/audio/status", null, null, function(text) {
      audioPollBusy = false;
      try {
        var parsed = JSON.parse(text);
        renderAudioStatus(parsed);
      } catch (e) {}
    }, function() {
      audioPollBusy = false;
    });
  }
  function renderHostStatus(h) {
    if (!h) {
      return;
    }
    var badge = el("hostStatusBadge");
    if (h.ringing) {
      badge.className = "player-badge alerting";
      badge.innerHTML = "RINGING";
    } else if (h.torchOn) {
      badge.className = "player-badge paused";
      badge.innerHTML = "TORCH ON";
    } else if (h.ttsSpeaking) {
      badge.className = "player-badge playing";
      badge.innerHTML = "SPEAKING";
    } else {
      badge.className = "player-badge";
      badge.innerHTML = "READY";
    }
    var torchBtn = el("torchBtn");
    if (h.torchSupported === false) {
      torchBtn.innerHTML = "No Flashlight";
      torchBtn.className = "btn btn-sm btn-slate";
      el("quickTorchTitle").innerHTML = "No Flash";
      el("quickTorchSub").innerHTML = "Torch unsupported on host";
    } else if (h.torchOn) {
      torchBtn.innerHTML = "Flashlight: ON";
      torchBtn.className = "btn btn-sm btn-amber";
      el("quickTorchTitle").innerHTML = "Flashlight ON";
      el("quickTorchSub").innerHTML = "Tap to turn host torch off";
    } else {
      torchBtn.innerHTML = "Flashlight: OFF";
      torchBtn.className = "btn btn-sm btn-slate";
      el("quickTorchTitle").innerHTML = "Flashlight";
      el("quickTorchSub").innerHTML = "Tap to toggle host torch";
    }
    var ringBtn = el("ringBtn");
    if (h.ringing) {
      ringBtn.innerHTML = "Stop Ring";
      ringBtn.className = "btn btn-sm btn-red";
      el("quickRingTitle").innerHTML = "Stop Ring";
      el("quickRingSub").innerHTML = "Ringing now &mdash; tap to silence";
    } else {
      ringBtn.innerHTML = "Ring Host";
      ringBtn.className = "btn btn-sm btn-amber";
      el("quickRingTitle").innerHTML = "Find Host";
      el("quickRingSub").innerHTML = "Sound ring alert on host";
    }
    if (h.clipboardNote) {
      el("clipboardNoteLabel").innerHTML = escapeHtml(h.clipboardNote);
    }
    var scrBtn = el("screenAwakeBtn");
    var scrCtrlBtn = el("screenAwakeCtrlBtn");
    var scrTxt = h.keepScreenAwake ? "Screen Awake: ON" : "Screen Awake: OFF";
    var scrCls = h.keepScreenAwake ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    if (scrBtn) {
      scrBtn.innerHTML = scrTxt;
      scrBtn.className = scrCls;
    }
    if (scrCtrlBtn) {
      scrCtrlBtn.innerHTML = scrTxt;
      scrCtrlBtn.className = scrCls;
    }
    if (typeof h.mediaVolumePercent === "number") {
      el("mediaVolPct").innerHTML = h.mediaVolumePercent + "%";
      el("mediaBarFill").style.width = h.mediaVolumePercent + "%";
    }
    if (typeof h.ringVolumePercent === "number") {
      el("ringVolPct").innerHTML = h.ringVolumePercent + "%";
      el("ringBarFill").style.width = h.ringVolumePercent + "%";
    }
    if (typeof h.alarmVolumePercent === "number") {
      el("alarmVolPct").innerHTML = h.alarmVolumePercent + "%";
      el("alarmBarFill").style.width = h.alarmVolumePercent + "%";
    }
    var rMode = (h.ringerMode || "normal").toLowerCase();
    el("ringerNormalBtn").className = (rMode === "normal") ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    el("ringerVibrateBtn").className = (rMode === "vibrate") ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    el("ringerSilentBtn").className = (rMode === "silent") ? "btn btn-sm btn-amber" : "btn btn-sm btn-slate";
    if (h.dndPolicyGranted === false) {
      el("ringerNoteLabel").innerHTML = "DND Access needed in LAN FileBox app on host for Silent mode.";
    } else {
      el("ringerNoteLabel").innerHTML = "Ringer active: " + escapeHtml(rMode.toUpperCase());
    }
    if (h.activeAlertMessage) {
      el("alertNoteLabel").innerHTML = "Active host alert (" + escapeHtml(h.activeAlertTime || "now") + "): " + escapeHtml(h.activeAlertMessage);
    } else {
      el("alertNoteLabel").innerHTML = "Displays a heads-up notification and in-app banner on the host device.";
    }
    if (h.lastSnapshotPath && h.lastSnapshotName) {
      lastSnapPath = h.lastSnapshotPath;
      lastSnapName = h.lastSnapshotName;
      el("viewLastSnapBtn").style.display = "inline-block";
      el("snapNoteLabel").innerHTML = "Last snapshot: " + escapeHtml(h.lastSnapshotName);
    } else if (h.cameraAvailable && !h.cameraPermissionGranted) {
      el("snapNoteLabel").innerHTML = "Grant Camera permission in LAN FileBox app on host to take remote photos.";
    }
  }
  function sendHostCommand(method, endpoint, bodyStr, onParsed) {
    xhrRequest(method, "/api/host/" + endpoint, bodyStr || "", method === "POST" ? "application/x-www-form-urlencoded" : null, function(text) {
      try {
        var parsed = JSON.parse(text);
        renderHostStatus(parsed);
        if (parsed.message) {
          setStatus(parsed.message);
        }
        if (onParsed) {
          onParsed(parsed);
        }
      } catch (e) {
        setStatus("Host utility response error.");
      }
    }, function(code, respText) {
      try {
        var errObj = JSON.parse(respText);
        renderHostStatus(errObj);
      } catch (e) {}
      setStatus(extractErrorText(respText, "Host command failed (HTTP " + code + ")."));
    });
  }
  function pollHostStatus() {
    if (hostPollBusy) {
      return;
    }
    hostPollBusy = true;
    xhrRequest("GET", "/api/host/status", null, null, function(text) {
      hostPollBusy = false;
      try {
        renderHostStatus(JSON.parse(text));
      } catch (e) {}
    }, function() {
      hostPollBusy = false;
    });
  }
  var activeSubCues = [];
  var activeSubName = "";
  var subEnabled = true;
  var subOffsetSec = 0;
  var subSize = "md";
  var subPickerOpen = false;
  var viewerMaximized = false;
  try {
    var savedSubSz = window.localStorage && window.localStorage.getItem("lanbox_sub_sz");
    if (savedSubSz === "sm" || savedSubSz === "md" || savedSubSz === "lg") {
      subSize = savedSubSz;
    }
  } catch (e) {}

  function saveSubSize(sz) {
    subSize = sz;
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_sub_sz", sz);
      }
    } catch (e) {}
  }

  function applyViewerMaximizeState() {
    var bg = el("viewerModal");
    var panel = el("viewerModalPanel");
    var stage = el("viewerStage");
    var maxBtn = el("viewerMaxBtn");
    if (viewerMaximized) {
      bg.className = "modal-bg modal-bg-max";
      panel.className = "modal-panel modal-panel-max";
      stage.className = "modal-stage stage-max";
      maxBtn.innerHTML = "Restore";
      maxBtn.className = "btn btn-sm btn-active";
    } else {
      bg.className = "modal-bg";
      panel.className = "modal-panel";
      stage.className = "modal-stage";
      maxBtn.innerHTML = "Maximize";
      maxBtn.className = "btn btn-sm btn-slate";
    }
  }

  function resetSubtitleState() {
    activeSubCues = [];
    activeSubName = "";
    subEnabled = true;
    subOffsetSec = 0;
    subPickerOpen = false;
    el("subtitlePickerBox").style.display = "none";
    el("subCandList").innerHTML = "";
    el("subLocalFileInput").value = "";
    el("addSubtitleBtn").className = "btn btn-sm btn-slate";
  }

  function parseSubTimestamp(raw) {
    if (!raw) { return NaN; }
    var firstTok = String(raw).replace(/^\s+|\s+$/g, "").split(/\s+/)[0] || "";
    var normalized = firstTok.replace(",", ".");
    var parts = normalized.split(":");
    if (parts.length === 3) {
      var h = parseFloat(parts[0]);
      var m = parseFloat(parts[1]);
      var s = parseFloat(parts[2]);
      if (isNaN(h) || isNaN(m) || isNaN(s)) { return NaN; }
      return (h * 3600) + (m * 60) + s;
    }
    if (parts.length === 2) {
      var m2 = parseFloat(parts[0]);
      var s2 = parseFloat(parts[1]);
      if (isNaN(m2) || isNaN(s2)) { return NaN; }
      return (m2 * 60) + s2;
    }
    return NaN;
  }

  function formatCueHtml(rawLines) {
    var joined = rawLines.join("\n");
    var withNewlines = joined.replace(/<br\s*\/?>/gi, "\n");
    var stripped = withNewlines.replace(/<[^>]+>/g, "");
    return escapeHtml(stripped).replace(/\n/g, "<br>");
  }

  function parseSubtitles(rawText) {
    if (!rawText) { return []; }
    var clean = String(rawText).replace(/^\uFEFF/, "").replace(/\r\n/g, "\n").replace(/\r/g, "\n");
    var lines = clean.split("\n");
    var cues = [];
    var i = 0;
    var n = lines.length;
    while (i < n) {
      var line = lines[i].replace(/^\s+|\s+$/g, "");
      if (!line || line.indexOf("WEBVTT") === 0 || line.indexOf("NOTE") === 0 ||
          line.indexOf("STYLE") === 0 || line.indexOf("REGION") === 0) {
        if (line.indexOf("NOTE") === 0 || line.indexOf("STYLE") === 0 || line.indexOf("REGION") === 0) {
          i++;
          while (i < n && lines[i].replace(/^\s+|\s+$/g, "") !== "") { i++; }
        }
        i++;
        continue;
      }
      var arrowIdx = line.indexOf("-->");
      if (arrowIdx === -1) {
        i++;
        continue;
      }
      var leftPart = line.substring(0, arrowIdx);
      var rightPart = line.substring(arrowIdx + 3);
      var startSec = parseSubTimestamp(leftPart);
      var endSec = parseSubTimestamp(rightPart);
      i++;
      var textLines = [];
      while (i < n) {
        var cur = lines[i];
        if (cur.replace(/^\s+|\s+$/g, "") === "") {
          break;
        }
        textLines.push(cur);
        i++;
      }
      if (!isNaN(startSec) && !isNaN(endSec) && endSec > startSec && textLines.length > 0) {
        cues.push({
          startSec: startSec,
          endSec: endSec,
          html: formatCueHtml(textLines)
        });
      }
      i++;
    }
    return cues;
  }

  function updateSubtitleControlsUi() {
    var toggleBtn = el("subToggleBtn");
    var sizeBtn = el("subSizeBtn");
    var resetBtn = el("subDelayResetBtn");
    var statusEl = el("subStatusLabel");
    if (toggleBtn) {
      toggleBtn.innerHTML = subEnabled ? "CC: ON" : "CC: OFF";
      toggleBtn.className = (subEnabled && activeSubCues.length > 0) ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    if (sizeBtn) {
      sizeBtn.innerHTML = "Size: " + subSize.toUpperCase();
    }
    if (resetBtn) {
      var offStr = (subOffsetSec > 0 ? "+" : "") + subOffsetSec.toFixed(1) + "s";
      resetBtn.innerHTML = "Sync: " + offStr;
    }
    if (statusEl) {
      if (activeSubCues.length > 0) {
        statusEl.innerHTML = escapeHtml(activeSubName + " (" + activeSubCues.length + " cues)");
      } else if (activeSubName) {
        statusEl.innerHTML = escapeHtml("No cues parsed in " + activeSubName);
      } else {
        statusEl.innerHTML = "No subtitle loaded";
      }
    }
  }

  function updateSubtitleOverlay() {
    var vid = el("activeVideoEl");
    var overlay = el("subOverlay");
    var pill = el("subCueText");
    if (!vid || !overlay || !pill) {
      return;
    }
    if (!subEnabled || activeSubCues.length === 0) {
      overlay.style.display = "none";
      pill.innerHTML = "";
      return;
    }
    var t = (vid.currentTime || 0) - subOffsetSec;
    var matches = [];
    var idx, c;
    for (idx = 0; idx < activeSubCues.length; idx++) {
      c = activeSubCues[idx];
      if (t >= c.startSec && t <= c.endSec) {
        matches.push(c.html);
      }
    }
    if (matches.length > 0) {
      pill.className = "sub-cue-pill sub-sz-" + subSize;
      pill.innerHTML = matches.join("<br>");
      overlay.style.display = "block";
    } else {
      overlay.style.display = "none";
      pill.innerHTML = "";
    }
  }

  function applyParsedSubtitles(subName, rawContent) {
    activeSubName = subName || "Subtitle";
    activeSubCues = parseSubtitles(rawContent);
    subEnabled = activeSubCues.length > 0;
    updateSubtitleControlsUi();
    updateSubtitleOverlay();
  }

  function loadHostSubtitleFile(subPath, subName) {
    if (!subPath) { return; }
    var statusEl = el("subStatusLabel");
    if (statusEl) {
      statusEl.innerHTML = "Loading " + escapeHtml(subName || "subtitle") + "...";
    }
    xhrRequest("GET", previewUrl(subPath), null, null, function(txt) {
      applyParsedSubtitles(subName || subPath, txt);
      setStatus("Loaded subtitle: " + (subName || subPath));
    }, function() {
      if (statusEl) {
        statusEl.innerHTML = "Failed loading subtitle.";
      }
      setStatus("Could not load subtitle file.");
    });
  }

  function renderSubtitleCandidates(candidates) {
    var box = el("subCandList");
    if (!box) { return; }
    if (!candidates || candidates.length === 0) {
      box.innerHTML = '<span class="util-note">No .srt or .vtt subtitle files found in this host folder. Pick a file from your device below.</span>';
      return;
    }
    var html = "";
    var i, c, cls;
    for (i = 0; i < candidates.length; i++) {
      c = candidates[i];
      cls = c.matched ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
      html += '<button type="button" class="' + cls + '" data-sub-path="' + escapeHtml(c.path) + '" data-sub-name="' + escapeHtml(c.name) + '">' +
        escapeHtml(c.name) + (c.matched ? " (Match)" : "") + '</button>';
    }
    box.innerHTML = html;
  }

  function discoverSubtitlesForVideo(videoPath) {
    xhrRequest("GET", "/api/subtitles?path=" + encodeURIComponent(videoPath) + driveQuerySuffix(), null, null, function(text) {
      if (activeViewerPath !== videoPath) { return; }
      try {
        var parsed = JSON.parse(text);
        renderSubtitleCandidates(parsed.candidates || []);
        if (parsed.autoMatch) {
          loadHostSubtitleFile(parsed.autoMatch, parsed.autoMatchName || parsed.autoMatch);
        } else {
          updateSubtitleControlsUi();
        }
      } catch (e) {
        updateSubtitleControlsUi();
      }
    }, function() {
      renderSubtitleCandidates([]);
      updateSubtitleControlsUi();
    });
  }

  function getViewableFolderItems() {
    var list = [];
    var i, item, nm, p, k;
    for (i = 0; i < currentItemsCache.length; i++) {
      item = currentItemsCache[i];
      if (!item || item.isDirectory) { continue; }
      nm = item.name || "";
      p = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + nm);
      k = getMediaKind(nm, item.kind);
      if (k === "video" || k === "image" || k === "pdf" || k === "text" || (k === "audio" && audioPlaybackTarget === "browser")) {
        list.push({ path: p, name: nm, kind: k });
      }
    }
    return list;
  }
  function findNextMediaItem(curPath, targetKind) {
    var items = getViewableFolderItems();
    var i, foundIdx = -1;
    for (i = 0; i < items.length; i++) {
      if (items[i].path === curPath) {
        foundIdx = i;
        break;
      }
    }
    if (foundIdx < 0) { return null; }
    for (i = foundIdx + 1; i < items.length; i++) {
      if (items[i].kind === targetKind) {
        return items[i];
      }
    }
    return null;
  }
  function findNextVideoItem(curPath) {
    return findNextMediaItem(curPath, "video");
  }
  function updateAudioTargetUi() {
    var isBrowser = (audioPlaybackTarget === "browser");
    var b1 = el("audioTargetBrowserBtn");
    var h1 = el("audioTargetHostBtn");
    var b2 = el("ctrlAudioTargetBrowserBtn");
    var h2 = el("ctrlAudioTargetHostBtn");
    if (b1) { b1.className = isBrowser ? "btn btn-sm btn-active" : "btn btn-sm btn-slate"; }
    if (h1) { h1.className = !isBrowser ? "btn btn-sm btn-active" : "btn btn-sm btn-slate"; }
    if (b2) { b2.className = isBrowser ? "btn btn-sm btn-active" : "btn btn-sm btn-slate"; }
    if (h2) { h2.className = !isBrowser ? "btn btn-sm btn-active" : "btn btn-sm btn-slate"; }
    var hint = el("filesAudioHint");
    if (hint) {
      hint.innerHTML = isBrowser
        ? "Tap folder to open &bull; Tap audio to play in Browser UI mini-player"
        : "Tap folder to open &bull; Tap audio to play on host";
    }
    updateMiniPlayerUi();
  }
  function setAudioPlaybackTarget(mode) {
    audioPlaybackTarget = (mode === "browser") ? "browser" : "host";
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_audio_target", audioPlaybackTarget);
      }
    } catch (e) {}
    updateAudioTargetUi();
    if (currentItemsCache && currentItemsCache.length > 0) {
      renderListItems(currentItemsCache);
      renderGridItems(currentItemsCache);
    }
    setStatus(audioPlaybackTarget === "browser"
      ? "Audio will play in the persistent Browser UI mini-player."
      : "Audio will play on the host device.");
  }
  function buildUiAudioQueueFromFolder(startPath, startName) {
    var list = [];
    var i, item, nm, p, k, foundIdx = -1;
    for (i = 0; i < currentItemsCache.length; i++) {
      item = currentItemsCache[i];
      if (!item || item.isDirectory) { continue; }
      nm = item.name || "";
      p = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + nm);
      k = getMediaKind(nm, item.kind);
      if (k === "audio") {
        if (p === startPath) { foundIdx = list.length; }
        list.push({ path: p, name: nm });
      }
    }
    if (list.length === 0 || foundIdx < 0) {
      list = [{ path: startPath, name: startName || startPath }];
      foundIdx = 0;
    }
    uiAudioQueue = list;
    uiAudioIndex = foundIdx;
  }
  function playUiAudioTrack(filePath, fileName, seekSecOverride) {
    var aud = el("persistentAudioEl");
    if (!aud) { return; }
    uiAudioPath = filePath;
    uiAudioName = fileName || filePath;
    uiAudioActive = true;
    var resumeEntry = (typeof seekSecOverride === "number") ? { posSec: seekSecOverride } : getResumeEntry(filePath);
    var targetSeek = (resumeEntry && resumeEntry.posSec >= 3) ? resumeEntry.posSec : 0;
    aud.onloadedmetadata = function() {
      if (targetSeek > 0 && (!aud.duration || targetSeek < aud.duration - 2)) {
        try { aud.currentTime = targetSeek; } catch (e) {}
      }
      updateMiniPlayerUi();
    };
    aud.ontimeupdate = function() {
      if (uiAudioPath) {
        saveResumeEntry(uiAudioPath, aud.currentTime || 0, aud.duration || 0, false);
      }
      updateMiniPlayerUi();
    };
    aud.onpause = function() {
      if (uiAudioPath) {
        saveResumeEntry(uiAudioPath, aud.currentTime || 0, aud.duration || 0, true);
      }
      updateMiniPlayerUi();
    };
    aud.onplay = function() { updateMiniPlayerUi(); };
    aud.onended = function() {
      clearResumeEntry(uiAudioPath);
      if (uiAudioRepeat === "one") {
        try { aud.currentTime = 0; aud.play(); } catch (e) {}
        return;
      }
      stepUiAudio(1, true);
    };
    aud.src = streamUrl(filePath);
    if (aud.load) { try { aud.load(); } catch (e) {} }
    if (aud.play) { try { aud.play(); } catch (e) {} }
    updateMiniPlayerUi();
    setStatus("Playing in Browser UI: " + uiAudioName);
  }
  function stepUiAudio(delta, fromAutoEnd) {
    if (!uiAudioQueue || uiAudioQueue.length === 0) { return; }
    var nextIdx;
    if (uiAudioShuffle && uiAudioQueue.length > 1) {
      nextIdx = Math.floor(Math.random() * uiAudioQueue.length);
      if (nextIdx === uiAudioIndex) { nextIdx = (nextIdx + 1) % uiAudioQueue.length; }
    } else {
      nextIdx = uiAudioIndex + delta;
      if (nextIdx >= uiAudioQueue.length) {
        if (uiAudioRepeat === "all" || !fromAutoEnd) { nextIdx = 0; }
        else { stopUiAudio(); return; }
      } else if (nextIdx < 0) {
        nextIdx = uiAudioQueue.length - 1;
      }
    }
    uiAudioIndex = nextIdx;
    var item = uiAudioQueue[nextIdx];
    playUiAudioTrack(item.path, item.name, 0);
  }
  function stopUiAudio() {
    var aud = el("persistentAudioEl");
    if (aud) {
      if (uiAudioPath) {
        saveResumeEntry(uiAudioPath, aud.currentTime || 0, aud.duration || 0, true);
      }
      try { aud.pause(); aud.src = ""; } catch (e) {}
    }
    clearUiSleepTimer();
    uiAudioActive = false;
    uiAudioPath = "";
    uiAudioName = "";
    updateMiniPlayerUi();
  }
  function clearUiSleepTimer() {
    if (uiSleepTimerHandle) {
      window.clearTimeout(uiSleepTimerHandle);
      uiSleepTimerHandle = null;
    }
    uiSleepEndsAtMs = 0;
  }
  function applySleepTimerMinutes(mins) {
    var m = parseInt(String(mins || "0"), 10);
    if (isNaN(m) || m < 0) { m = 0; }
    if (audioPlaybackTarget === "browser") {
      clearUiSleepTimer();
      if (m > 0) {
        uiSleepEndsAtMs = (new Date()).getTime() + (m * 60000);
        uiSleepTimerHandle = window.setTimeout(function() {
          stopUiAudio();
          setStatus("Sleep timer ended — stopped Browser UI audio.");
        }, m * 60000);
        setStatus("Browser UI sleep timer set for " + m + " min.");
      } else {
        setStatus("Sleep timer turned off.");
      }
      updateSleepTimerDisplay();
    } else {
      sendAudioCommand("sleep-timer", "minutes=" + encodeURIComponent(String(m)), m > 0 ? ("Host sleep timer: " + m + " min") : "Host sleep timer off");
    }
  }
  function formatCountdownSec(sec) {
    if (!sec || sec <= 0) { return ""; }
    var m = Math.floor(sec / 60);
    var s = sec % 60;
    return m + ":" + (s < 10 ? "0" : "") + s;
  }
  function updateSleepTimerDisplay() {
    var now = (new Date()).getTime();
    var remSec = 0;
    if (audioPlaybackTarget === "browser") {
      if (uiSleepEndsAtMs > now) { remSec = Math.ceil((uiSleepEndsAtMs - now) / 1000); }
    } else if (lastHostAudioStatus && lastHostAudioStatus.sleepTimerActive) {
      if (lastHostAudioStatus.sleepTimerEndsAtMs && lastHostAudioStatus.sleepTimerEndsAtMs > now) {
        remSec = Math.ceil((lastHostAudioStatus.sleepTimerEndsAtMs - now) / 1000);
      } else {
        remSec = lastHostAudioStatus.sleepTimerRemainingSec || 0;
      }
    }
    var txt = remSec > 0 ? ("Sleep " + formatCountdownSec(remSec)) : "";
    var b1 = el("audioSleepBadge");
    var b2 = el("miniSleepBadge");
    if (b1) { b1.innerHTML = txt; b1.style.display = txt ? "inline-block" : "none"; }
    if (b2) { b2.innerHTML = txt; b2.style.display = txt ? "inline-block" : "none"; }
  }
  function updateMiniPlayerUi() {
    var bar = el("miniPlayerBar");
    if (!bar) { return; }
    var showBrowser = uiAudioActive && audioPlaybackTarget === "browser";
    var showHost = !!(lastHostAudioStatus && (lastHostAudioStatus.state === "playing" || lastHostAudioStatus.state === "paused") && lastHostAudioStatus.trackName);
    var useBrowser = showBrowser || (uiAudioActive && !showHost);
    if (!useBrowser && !showHost) {
      bar.style.display = "none";
      document.body.className = document.body.className.replace(/\bhas-mini-player\b/g, "");
      return;
    }
    bar.style.display = "block";
    if (document.body.className.indexOf("has-mini-player") === -1) {
      document.body.className = (document.body.className ? document.body.className + " " : "") + "has-mini-player";
    }
    var modeBadge = el("miniModeBadge");
    var trackEl = el("miniTrackName");
    var timeEl = el("miniTimeLabel");
    var qEl = el("miniQueueLabel");
    var togBtn = el("miniToggleBtn");
    var shufBtn = el("miniShuffleBtn");
    var repBtn = el("miniRepeatBtn");
    var handBtn = el("miniHandoffBtn");
    var fillEl = el("miniProgFill");
    if (useBrowser) {
      var aud = el("persistentAudioEl");
      var cur = (aud && aud.currentTime) ? aud.currentTime : 0;
      var dur = (aud && aud.duration && !isNaN(aud.duration)) ? aud.duration : 0;
      var playing = aud ? !aud.paused : false;
      modeBadge.innerHTML = "BROWSER UI";
      modeBadge.className = playing ? "player-badge playing" : "player-badge paused";
      trackEl.innerHTML = escapeHtml(uiAudioName || "Audio track");
      timeEl.innerHTML = formatTimeMs(cur * 1000) + " / " + formatTimeMs(dur * 1000);
      qEl.innerHTML = (uiAudioQueue.length > 0 && uiAudioIndex >= 0) ? ((uiAudioIndex + 1) + "/" + uiAudioQueue.length) : "";
      togBtn.innerHTML = playing ? "Pause" : "Play";
      shufBtn.className = uiAudioShuffle ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
      repBtn.innerHTML = uiAudioRepeat === "off" ? "Rep" : ("Rep:" + uiAudioRepeat.toUpperCase());
      repBtn.className = uiAudioRepeat !== "off" ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
      handBtn.innerHTML = "To Host";
      fillEl.style.width = (dur > 0 ? Math.min(100, Math.round((cur / dur) * 100)) : 0) + "%";
    } else {
      var hs = lastHostAudioStatus;
      var hPlaying = hs.state === "playing";
      modeBadge.innerHTML = "HOST";
      modeBadge.className = hPlaying ? "player-badge playing" : "player-badge paused";
      trackEl.innerHTML = escapeHtml(hs.trackName || "Host track");
      timeEl.innerHTML = formatTimeMs(hs.positionMs || 0) + " / " + formatTimeMs(hs.durationMs || 0);
      qEl.innerHTML = (hs.queueCount > 0 && hs.queueIndex >= 0) ? ((hs.queueIndex + 1) + "/" + hs.queueCount) : "";
      togBtn.innerHTML = hPlaying ? "Pause" : "Play";
      shufBtn.className = hs.shuffle ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
      var hRep = (hs.repeat || "off").toUpperCase();
      repBtn.innerHTML = hRep === "OFF" ? "Rep" : ("Rep:" + hRep);
      repBtn.className = hRep !== "OFF" ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
      handBtn.innerHTML = "To Browser";
      var hDur = hs.durationMs || 0;
      fillEl.style.width = (hDur > 0 ? Math.min(100, Math.round(((hs.positionMs || 0) / hDur) * 100)) : 0) + "%";
    }
    updateSleepTimerDisplay();
  }
  function handoffAudioPlayback() {
    var aud = el("persistentAudioEl");
    if (uiAudioActive && audioPlaybackTarget === "browser" && uiAudioPath) {
      var p = uiAudioPath;
      var n = uiAudioName;
      var ms = aud ? Math.floor((aud.currentTime || 0) * 1000) : 0;
      stopUiAudio();
      setAudioPlaybackTarget("host");
      pendingHostSeekMs = ms > 2000 ? ms : 0;
      playHostTrack(p, n);
    } else if (lastHostAudioStatus && lastHostAudioStatus.trackPath) {
      var hp = lastHostAudioStatus.trackPath;
      var hn = lastHostAudioStatus.trackName || hp;
      var hSec = Math.floor((lastHostAudioStatus.positionMs || 0) / 1000);
      sendAudioCommand("pause", "", "");
      setAudioPlaybackTarget("browser");
      buildUiAudioQueueFromFolder(hp, hn);
      playUiAudioTrack(hp, hn, hSec);
    }
  }
  function playAudioByTarget(filePath, fileName) {
    if (!hostProUnlocked) {
      notifyWebProRequired("Audio & Music Playback");
      return;
    }
    if (audioPlaybackTarget === "browser") {
      buildUiAudioQueueFromFolder(filePath, fileName);
      playUiAudioTrack(filePath, fileName);
    } else {
      playHostTrack(filePath, fileName);
    }
  }
  function applyVolumeProfile(profile) {
    xhrRequest("POST", "/api/host/volume-profile", "profile=" + encodeURIComponent(profile), "application/x-www-form-urlencoded", function(text) {
      try {
        var parsed = JSON.parse(text);
        renderHostStatus(parsed);
        if (el("ringerNoteLabel") && parsed.lastMessage) {
          el("ringerNoteLabel").innerHTML = escapeHtml(parsed.lastMessage);
        }
      } catch (e) { pollHostStatus(); }
    }, function(code, text) {
      if (el("ringerNoteLabel")) {
        el("ringerNoteLabel").innerHTML = escapeHtml(extractErrorText(text, "Volume profile failed (HTTP " + code + ")."));
      }
    });
  }
  function stopSlideshow() {
    if (slideshowTimer) {
      window.clearTimeout(slideshowTimer);
      slideshowTimer = null;
    }
    slideshowActive = false;
    updateSlideshowUi();
  }
  function scheduleNextSlide() {
    if (slideshowTimer) { window.clearTimeout(slideshowTimer); slideshowTimer = null; }
    if (!slideshowActive) { return; }
    slideshowTimer = window.setTimeout(function() {
      if (!slideshowActive) { return; }
      var items = getViewableFolderItems();
      var imgs = [];
      var i, curIdx = -1;
      for (i = 0; i < items.length; i++) {
        if (items[i].kind === "image") {
          if (items[i].path === activeViewerPath) { curIdx = imgs.length; }
          imgs.push(items[i]);
        }
      }
      if (imgs.length <= 1) { stopSlideshow(); return; }
      var nextIdx = curIdx + 1;
      if (nextIdx >= imgs.length) {
        if (slideshowLoop) { nextIdx = 0; }
        else { stopSlideshow(); return; }
      }
      openViewer(imgs[nextIdx].path, imgs[nextIdx].name, true);
    }, slideshowIntervalSec * 1000);
  }
  function updateSlideshowUi() {
    var btn = el("viewerSlideshowBtn");
    var sel = el("viewerSlideIntervalSelect");
    var loopBtn = el("viewerSlideLoopBtn");
    var isImg = getMediaKind(activeViewerName) === "image";
    if (btn) {
      btn.style.display = isImg ? "inline-block" : "none";
      btn.innerHTML = slideshowActive ? "Pause Show" : "Slideshow";
      btn.className = slideshowActive ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
    if (sel) {
      sel.style.display = isImg ? "inline-block" : "none";
      sel.value = String(slideshowIntervalSec);
    }
    if (loopBtn) {
      loopBtn.style.display = isImg ? "inline-block" : "none";
      loopBtn.innerHTML = slideshowLoop ? "Loop: ON" : "Loop: OFF";
      loopBtn.className = slideshowLoop ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
  }
  function stepViewer(delta) {
    var items = getViewableFolderItems();
    var i, curIdx = -1;
    for (i = 0; i < items.length; i++) {
      if (items[i].path === activeViewerPath) {
        curIdx = i;
        break;
      }
    }
    if (curIdx < 0) { return; }
    var targetIdx = curIdx + delta;
    if (targetIdx >= 0 && targetIdx < items.length) {
      openViewer(items[targetIdx].path, items[targetIdx].name);
    }
  }
  function updateViewerNavUi(kind) {
    var prevBtn = el("viewerPrevBtn");
    var nextBtn = el("viewerNextBtn");
    var autoBtn = el("viewerAutoPlayBtn");
    var items = getViewableFolderItems();
    var i, curIdx = -1;
    for (i = 0; i < items.length; i++) {
      if (items[i].path === activeViewerPath) {
        curIdx = i;
        break;
      }
    }
    if (prevBtn) {
      prevBtn.style.display = items.length > 1 ? "inline-block" : "none";
      prevBtn.disabled = (curIdx <= 0);
      prevBtn.className = (curIdx <= 0) ? "btn btn-sm btn-slate disabled-btn" : "btn btn-sm btn-slate";
    }
    if (nextBtn) {
      nextBtn.style.display = items.length > 1 ? "inline-block" : "none";
      nextBtn.disabled = (curIdx < 0 || curIdx >= items.length - 1);
      nextBtn.className = (curIdx < 0 || curIdx >= items.length - 1) ? "btn btn-sm btn-slate disabled-btn" : "btn btn-sm btn-slate";
    }
    if (autoBtn) {
      autoBtn.style.display = (kind === "video" || kind === "audio") ? "inline-block" : "none";
      autoBtn.innerHTML = viewerAutoPlay ? "Auto-Play: ON" : "Auto-Play: OFF";
      autoBtn.className = viewerAutoPlay ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    }
  }
  function wireVideoSubtitleEvents() {
    var vid = el("activeVideoEl");
    if (vid) {
      vid.ontimeupdate = function() {
        updateSubtitleOverlay();
        if (activeViewerPath) {
          saveResumeEntry(activeViewerPath, vid.currentTime || 0, vid.duration || 0, false);
        }
      };
      vid.onpause = function() {
        if (activeViewerPath) {
          saveResumeEntry(activeViewerPath, vid.currentTime || 0, vid.duration || 0, true);
        }
      };
      vid.onseeked = updateSubtitleOverlay;
      vid.onended = function() {
        clearResumeEntry(activeViewerPath);
        if (!viewerAutoPlay) { return; }
        var nextVid = findNextVideoItem(activeViewerPath);
        if (nextVid) {
          setStatus("Auto-playing next video: " + nextVid.name);
          openViewer(nextVid.path, nextVid.name);
        }
      };
    }
    var toggleBtn = el("subToggleBtn");
    if (toggleBtn) {
      toggleBtn.onclick = function() {
        subEnabled = !subEnabled;
        updateSubtitleControlsUi();
        updateSubtitleOverlay();
      };
    }
    var sizeBtn = el("subSizeBtn");
    if (sizeBtn) {
      sizeBtn.onclick = function() {
        var next = (subSize === "sm") ? "md" : ((subSize === "md") ? "lg" : "sm");
        saveSubSize(next);
        updateSubtitleControlsUi();
        updateSubtitleOverlay();
      };
    }
    var backBtn = el("subDelayBackBtn");
    if (backBtn) {
      backBtn.onclick = function() {
        subOffsetSec = Math.round((subOffsetSec - 0.5) * 10) / 10;
        updateSubtitleControlsUi();
        updateSubtitleOverlay();
      };
    }
    var resetBtn = el("subDelayResetBtn");
    if (resetBtn) {
      resetBtn.onclick = function() {
        subOffsetSec = 0;
        updateSubtitleControlsUi();
        updateSubtitleOverlay();
      };
    }
    var fwdBtn = el("subDelayFwdBtn");
    if (fwdBtn) {
      fwdBtn.onclick = function() {
        subOffsetSec = Math.round((subOffsetSec + 0.5) * 10) / 10;
        updateSubtitleControlsUi();
        updateSubtitleOverlay();
      };
    }
  }

  function playHostTrack(filePath, fileName) {
    if (!hostProUnlocked) {
      notifyWebProRequired("Host Audio Playback");
      return;
    }
    var body = "path=" + encodeURIComponent(filePath) + "&dir=" + encodeURIComponent(currentPath);
    sendAudioCommand("play", body, "Playing on host");
  }
  function openViewer(filePath, fileName, keepSlideshow) {
    if (!hostProUnlocked) {
      notifyWebProRequired("File Viewer & Streaming");
      return;
    }
    var kind = getMediaKind(fileName);
    if (kind === "audio") {
      playAudioByTarget(filePath, fileName);
      return;
    }
    if (!keepSlideshow) {
      stopSlideshow();
    }
    var stage = el("viewerStage");
    var zoomBtn = el("toggleZoomBtn");
    var addSubBtn = el("addSubtitleBtn");
    var maxBtn = el("viewerMaxBtn");
    var hostHandBtn = el("viewerPlayOnHostBtn");
    var startOverBtn = el("viewerStartOverBtn");
    activeViewerPath = filePath;
    activeViewerName = fileName;
    stopMediaPlayback();
    resetSubtitleState();
    viewerMaximized = false;
    applyViewerMaximizeState();
    zoomBtn.style.display = "none";
    addSubBtn.style.display = "none";
    maxBtn.style.display = "none";
    if (hostHandBtn) { hostHandBtn.style.display = "none"; }
    if (startOverBtn) { startOverBtn.style.display = "none"; }
    var editBtn = el("viewerEditBtn");
    if (editBtn) { editBtn.style.display = "none"; }
    updateViewerNavUi(kind);
    updateSlideshowUi();
    el("viewerTitle").innerHTML = escapeHtml(fileName);
    el("viewerDownloadBtn").setAttribute("href", downloadUrl(filePath));
    if (kind === "video") {
      addSubBtn.style.display = "inline-block";
      maxBtn.style.display = "inline-block";
      var vidResume = getResumeEntry(filePath);
      if (startOverBtn && vidResume) {
        startOverBtn.style.display = "inline-block";
      }
      var vUrl = streamUrl(filePath);
      var vMime = getVideoMime(fileName);
      stage.innerHTML =
        '<div class="now-playing">Streaming Video: ' + escapeHtml(fileName) + (vidResume ? (' (Resuming at ' + formatTimeMs(vidResume.posSec * 1000) + ')') : '') + '</div>' +
        '<div class="video-stage-wrap">' +
          '<video id="activeVideoEl" class="viewer-video" controls="controls" playsinline="playsinline" webkit-playsinline="webkit-playsinline" preload="metadata" src="' + escapeHtml(vUrl) + '">' +
            '<source src="' + escapeHtml(vUrl) + '" type="' + escapeHtml(vMime) + '">' +
          '</video>' +
          '<div class="sub-overlay" id="subOverlay"><span class="sub-cue-pill sub-sz-' + subSize + '" id="subCueText"></span></div>' +
        '</div>' +
        '<div id="viewerMediaError" style="display:none;margin-top:8px;padding:10px;border-radius:8px;background-color:#2a191c;border:1px solid #6b2a34;color:#fecdd3;font-size:13px;">' +
          'Unable to play this video in the embedded viewer. Try downloading it or reopening.' +
          ' <a class="btn btn-sm" style="margin-left:8px;" href="' + escapeHtml(downloadUrl(filePath)) + '">Download</a>' +
        '</div>' +
        '<div class="sub-bar" id="subControlsBar">' +
          '<button type="button" class="btn btn-sm btn-active" id="subToggleBtn">CC: ON</button>' +
          '<button type="button" class="btn btn-sm btn-slate" id="subSizeBtn">Size: ' + subSize.toUpperCase() + '</button>' +
          '<button type="button" class="btn btn-sm btn-slate" id="subDelayBackBtn">-0.5s</button>' +
          '<button type="button" class="btn btn-sm btn-slate" id="subDelayResetBtn">Sync: 0.0s</button>' +
          '<button type="button" class="btn btn-sm btn-slate" id="subDelayFwdBtn">+0.5s</button>' +
          '<span class="sub-status-text" id="subStatusLabel">Checking subtitles...</span>' +
        '</div>';
      wireVideoSubtitleEvents();
      discoverSubtitlesForVideo(filePath);
      var vid = el("activeVideoEl");
      var vErr = el("viewerMediaError");
      if (vid) {
        vid.onerror = function() {
          if (vErr) { vErr.style.display = "block"; }
        };
        if (vidResume && vidResume.posSec >= 3) {
          vid.onloadedmetadata = function() {
            try {
              if (!vid.duration || vidResume.posSec < vid.duration - 2) {
                vid.currentTime = vidResume.posSec;
              }
            } catch (e) {}
          };
        }
        if (vid.load) {
          try { vid.load(); } catch (e) {}
        }
        if (vid.play) {
          try {
            var p = vid.play();
            if (p && p["catch"]) { p["catch"](function() {}); }
          } catch (e) {}
        }
      }
    } else if (kind === "image") {
      zoomBtn.style.display = "inline-block";
      zoomBtn.innerHTML = "Full Size";
      var imgUrl = previewUrl(filePath);
      stage.innerHTML =
        '<img id="activeImgEl" class="viewer-img" src="' + escapeHtml(imgUrl) + '" alt="' + escapeHtml(fileName) + '">' +
        '<div id="viewerMediaError" style="display:none;margin-top:10px;padding:10px;border-radius:8px;background-color:#2a191c;border:1px solid #6b2a34;color:#fecdd3;font-size:13px;">' +
          'Unable to display this image inline.' +
          ' <a class="btn btn-sm" style="margin-left:8px;" href="' + escapeHtml(downloadUrl(filePath)) + '">Download</a>' +
        '</div>';
      var activeImg = el("activeImgEl");
      var imgErr = el("viewerMediaError");
      if (activeImg) {
        activeImg.onerror = function() {
          if (imgErr) { imgErr.style.display = "block"; }
        };
        activeImg.onload = function() {
          if (imgErr) { imgErr.style.display = "none"; }
        };
      }
      if (slideshowActive) { scheduleNextSlide(); }
    } else if (kind === "pdf") {
      stage.innerHTML = '<iframe class="viewer-frame" src="' + escapeHtml(previewUrl(filePath)) + '"></iframe>';
    } else {
      var vEditBtn = el("viewerEditBtn");
      if (vEditBtn && !isGuestRole) {
        vEditBtn.style.display = "inline-block";
      }
      stage.innerHTML = '<pre id="activeTextEl" class="viewer-text">Loading file...</pre>';
      xhrRequest("GET", previewUrl(filePath), null, null, function(txt) {
        var preEl = el("activeTextEl");
        if (preEl) {
          preEl.innerHTML = escapeHtml(txt);
        }
      }, function() {
        var preEl = el("activeTextEl");
        if (preEl) {
          preEl.innerHTML = "Unable to preview text inline. Use Download instead.";
        }
      });
    }
    el("viewerModal").style.display = "block";
  }
  function closeViewer() {
    var vid = el("activeVideoEl");
    if (vid && activeViewerPath) {
      saveResumeEntry(activeViewerPath, vid.currentTime || 0, vid.duration || 0, true);
    }
    stopSlideshow();
    stopMediaPlayback();
    resetSubtitleState();
    viewerMaximized = false;
    applyViewerMaximizeState();
    el("addSubtitleBtn").style.display = "none";
    el("viewerMaxBtn").style.display = "none";
    if (el("viewerPrevBtn")) { el("viewerPrevBtn").style.display = "none"; }
    if (el("viewerNextBtn")) { el("viewerNextBtn").style.display = "none"; }
    if (el("viewerAutoPlayBtn")) { el("viewerAutoPlayBtn").style.display = "none"; }
    if (el("viewerPlayOnHostBtn")) { el("viewerPlayOnHostBtn").style.display = "none"; }
    if (el("viewerStartOverBtn")) { el("viewerStartOverBtn").style.display = "none"; }
    if (el("viewerSlideshowBtn")) { el("viewerSlideshowBtn").style.display = "none"; }
    if (el("viewerSlideIntervalSelect")) { el("viewerSlideIntervalSelect").style.display = "none"; }
    if (el("viewerSlideLoopBtn")) { el("viewerSlideLoopBtn").style.display = "none"; }
    if (el("viewerEditBtn")) { el("viewerEditBtn").style.display = "none"; }
    activeViewerPath = "";
    activeViewerName = "";
    el("viewerModal").style.display = "none";
    el("viewerStage").innerHTML = "";
    if (currentItemsCache && currentItemsCache.length > 0) {
      renderListItems(currentItemsCache);
    }
  }
  function performDelete(filePath, fileName, fromViewer) {
    if (!filePath) {
      return;
    }
    var ok = window.confirm('Delete "' + fileName + '" permanently?');
    if (!ok) {
      return;
    }
    if (fromViewer) {
      stopMediaPlayback();
    }
    var body = "path=" + encodeURIComponent(filePath) + driveQuerySuffix();
    xhrRequest("POST", "/api/delete", body, "application/x-www-form-urlencoded", function() {
      if (fromViewer) {
        closeViewer();
      }
      setStatus('Deleted "' + fileName + '".');
      loadDirectory(currentPath, currentQuery);
      refreshStats();
    }, function(code, respText) {
      setStatus(extractErrorText(respText, 'Delete failed for "' + fileName + '" (HTTP ' + code + ').'));
    });
  }
  function uploadSelectedFiles(files) {
    if (!files || files.length === 0) {
      setStatus("Select or drop one or more files first.");
      return false;
    }
    var formData = new FormData();
    formData.append("path", currentPath);
    if (activeDriveId && activeDriveId !== "internal") {
      formData.append("drive", activeDriveId);
    }
    var i;
    for (i = 0; i < files.length; i++) {
      formData.append("file", files[i]);
    }
    var uploadUrl = "/api/upload?path=" + encodeURIComponent(currentPath) + driveQuerySuffix();
    var xhr = new XMLHttpRequest();
    xhr.open("POST", uploadUrl, true);
    el("uploadProgBox").style.display = "block";
    el("uploadProgFill").style.width = "0%";
    setStatus("Uploading " + files.length + " file(s)...");
    if (xhr.upload) {
      xhr.upload.onprogress = function(e) {
        if (e.lengthComputable && e.total > 0) {
          var pct = Math.round((e.loaded / e.total) * 100);
          el("uploadProgFill").style.width = pct + "%";
        }
      };
    }
    xhr.onreadystatechange = function() {
      if (xhr.readyState === 4) {
        if (xhr.status >= 200 && xhr.status < 300) {
          el("uploadProgFill").style.width = "100%";
          setStatus("Upload complete.");
          var fileInput = el("fileInput");
          if (fileInput) { fileInput.value = ""; }
          loadDirectory(currentPath, currentQuery);
          refreshStats();
        } else {
          el("uploadProgFill").style.width = "0%";
          setStatus(extractErrorText(xhr.responseText, "Upload failed (HTTP " + xhr.status + ")."));
        }
      }
    };
    xhr.send(formData);
    return false;
  }
  function handleUpload(evt) {
    if (evt && evt.preventDefault) {
      evt.preventDefault();
    }
    var fileInput = el("fileInput");
    return uploadSelectedFiles(fileInput ? fileInput.files : null);
  }

  /* Phone & Bluetooth Controller Logic (Strict ES5) */
  function setPhoneNote(msg, isErr) {
    var note = el("phoneStatusNote");
    if (!note) { return; }
    note.className = isErr ? "phone-status-note err" : "phone-status-note";
    note.innerHTML = escapeHtml(msg || "Ready to dial via host phone.");
  }
  function switchPhoneSubTab(mode) {
    var m = (mode === "contacts" || mode === "recent" || mode === "today" || mode === "sms") ? mode : "keypad";
    el("phoneKeypadPane").style.display = (m === "keypad") ? "block" : "none";
    if (el("phoneTodayPane")) {
      el("phoneTodayPane").style.display = (m === "today") ? "block" : "none";
    }
    if (el("phoneRecentPane")) {
      el("phoneRecentPane").style.display = (m === "recent") ? "block" : "none";
    }
    el("phoneContactsPane").style.display = (m === "contacts") ? "block" : "none";
    if (el("phoneSmsPane")) {
      el("phoneSmsPane").style.display = (m === "sms") ? "block" : "none";
    }
    el("phoneSubKeypadBtn").className = (m === "keypad") ? "phone-subbtn active" : "phone-subbtn";
    if (el("phoneSubTodayBtn")) {
      el("phoneSubTodayBtn").className = (m === "today") ? "phone-subbtn active" : "phone-subbtn";
    }
    if (el("phoneSubRecentBtn")) {
      el("phoneSubRecentBtn").className = (m === "recent") ? "phone-subbtn active" : "phone-subbtn";
    }
    el("phoneSubContactsBtn").className = (m === "contacts") ? "phone-subbtn active" : "phone-subbtn";
    if (el("phoneSubSmsBtn")) {
      el("phoneSubSmsBtn").className = (m === "sms") ? "phone-subbtn active" : "phone-subbtn";
    }
    if (m === "today") {
      loadTodayCallLogs();
    } else if (m === "contacts" && contactsMode === "host" && hostContactsItems.length === 0) {
      loadHostContacts(true);
    } else if (m === "sms" && smsItems.length === 0) {
      loadSmsInbox(true);
    }
  }
  function switchContactsMode(mode) {
    contactsMode = (mode === "saved") ? "saved" : "host";
    if (el("contactsModeHostBtn")) {
      el("contactsModeHostBtn").className = (contactsMode === "host") ? "contact-mode-btn active" : "contact-mode-btn";
    }
    if (el("contactsModeSavedBtn")) {
      el("contactsModeSavedBtn").className = (contactsMode === "saved") ? "contact-mode-btn active" : "contact-mode-btn";
    }
    if (el("hostContactsSection")) {
      el("hostContactsSection").style.display = (contactsMode === "host") ? "block" : "none";
    }
    if (el("savedContactsSection")) {
      el("savedContactsSection").style.display = (contactsMode === "saved") ? "block" : "none";
    }
    if (contactsMode === "host" && hostContactsItems.length === 0) {
      loadHostContacts(true);
    }
  }
  function loadTodayCallLogs() {
    if (callLogPollBusy) { return; }
    callLogPollBusy = true;
    xhrRequest("GET", "/api/phone/call-logs?type=" + encodeURIComponent(activeCallLogFilter), null, null, function(text) {
      callLogPollBusy = false;
      try {
        var data = JSON.parse(text);
        renderTodayCallLogs(data);
      } catch (e) {}
    }, function() {
      callLogPollBusy = false;
    });
  }
  function renderTodayCallLogs(data) {
    if (!data) { return; }
    var banner = el("callLogPermBanner");
    if (banner) {
      banner.style.display = (data.callLogPermissionGranted === false) ? "block" : "none";
    }
    var total = data.totalCount || 0;
    var missed = data.missedCount || 0;
    var incoming = data.incomingCount || 0;
    var outgoing = data.outgoingCount || 0;
    if (el("phoneTodayCount")) { el("phoneTodayCount").innerHTML = String(total); }
    if (el("callFilterAllBtn")) {
      el("callFilterAllBtn").innerHTML = "All (" + total + ")";
      el("callFilterAllBtn").className = (activeCallLogFilter === "all") ? "filter-pill-btn active" : "filter-pill-btn";
    }
    if (el("callFilterMissedBtn")) {
      el("callFilterMissedBtn").innerHTML = "Missed (" + missed + ")";
      el("callFilterMissedBtn").className = (activeCallLogFilter === "missed") ? "filter-pill-btn active" : "filter-pill-btn";
    }
    if (el("callFilterIncomingBtn")) {
      el("callFilterIncomingBtn").innerHTML = "Incoming (" + incoming + ")";
      el("callFilterIncomingBtn").className = (activeCallLogFilter === "incoming") ? "filter-pill-btn active" : "filter-pill-btn";
    }
    if (el("callFilterOutgoingBtn")) {
      el("callFilterOutgoingBtn").innerHTML = "Outgoing (" + outgoing + ")";
      el("callFilterOutgoingBtn").className = (activeCallLogFilter === "outgoing") ? "filter-pill-btn active" : "filter-pill-btn";
    }
    var listEl = el("phoneTodayList");
    if (!listEl) { return; }
    if (data.callLogPermissionGranted === false) {
      listEl.innerHTML = '<div class="queue-empty">Grant Call Log permission on host to view all calls for today.</div>';
      return;
    }
    var items = data.items || [];
    if (items.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">No matching calls recorded today.</div>';
      return;
    }
    var html = "";
    var i, c, displayTitle, subParts, typeCls, initials;
    for (i = 0; i < items.length; i++) {
      c = items[i];
      displayTitle = c.name ? c.name : (c.number || "Unknown");
      initials = displayTitle.substring(0, 1).toUpperCase();
      typeCls = "call-type-pill call-type-" + escapeHtml(c.type || "other");
      subParts = '<span class="' + typeCls + '">' + escapeHtml(c.type || "other") + '</span>';
      if (c.name && c.number) { subParts += escapeHtml(c.number) + " &bull; "; }
      if (c.timeLabel) { subParts += escapeHtml(c.timeLabel); }
      if (c.durationSec && c.durationSec > 0) { subParts += " &bull; " + escapeHtml(c.durationLabel || (c.durationSec + "s")); }
      if (c.simLabel) { subParts += " &bull; " + escapeHtml(c.simLabel); }
      html += '<div class="contact-row">' +
        '<div class="contact-av-cell"><span class="contact-av">' + escapeHtml(initials) + '</span></div>' +
        '<div class="contact-info-cell">' +
          '<div class="contact-name">' + escapeHtml(displayTitle) + '</div>' +
          '<div class="contact-num">' + subParts + '</div>' +
        '</div>' +
        '<div class="contact-act-cell">' +
          (c.number ? ('<button type="button" class="btn btn-sm btn-green" data-dial-num="' + escapeHtml(c.number) + '">Call</button>') : '') +
        '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function loadHostContacts(reset) {
    if (hostContactsBusy) { return; }
    hostContactsBusy = true;
    if (reset) {
      hostContactsOffset = 0;
      hostContactsItems = [];
      hostContactsQuery = (el("hostContactSearchInput") ? el("hostContactSearchInput").value : "") || "";
    }
    var url = "/api/phone/host-contacts?q=" + encodeURIComponent(hostContactsQuery) + "&offset=" + hostContactsOffset + "&limit=100";
    var sumEl = el("hostContactsSummary");
    if (sumEl && reset) { sumEl.innerHTML = "Searching host directory..."; }
    xhrRequest("GET", url, null, null, function(text) {
      hostContactsBusy = false;
      try {
        var data = JSON.parse(text);
        var banner = el("contactsPermBanner");
        if (banner) {
          banner.style.display = (data.contactsPermissionGranted === false) ? "block" : "none";
        }
        hostContactsTotal = data.total || 0;
        hostContactsHasMore = !!data.hasMore;
        var batch = data.items || [];
        var i;
        if (reset) {
          hostContactsItems = batch;
        } else {
          for (i = 0; i < batch.length; i++) {
            hostContactsItems.push(batch[i]);
          }
        }
        hostContactsOffset = hostContactsItems.length;
        renderHostContactsList(data.contactsPermissionGranted !== false);
      } catch (e) {
        if (sumEl) { sumEl.innerHTML = "Failed to parse contacts response."; }
      }
    }, function(code) {
      hostContactsBusy = false;
      if (sumEl) { sumEl.innerHTML = "Failed to load contacts (HTTP " + code + ")."; }
    });
  }
  function renderHostContactsList(permitted) {
    var listEl = el("hostContactsList");
    var sumEl = el("hostContactsSummary");
    var moreBtn = el("hostContactsLoadMoreBtn");
    if (moreBtn) {
      moreBtn.style.display = hostContactsHasMore ? "inline-block" : "none";
      if (hostContactsHasMore) {
        var rem = hostContactsTotal - hostContactsItems.length;
        moreBtn.innerHTML = "Load Next " + (rem < 100 ? rem : 100) + " (" + hostContactsItems.length + " / " + hostContactsTotal + ")";
      }
    }
    if (!permitted) {
      if (sumEl) { sumEl.innerHTML = "Contacts permission required on host phone."; }
      if (listEl) { listEl.innerHTML = '<div class="queue-empty">Grant Contacts access in LAN FileBox on the host phone.</div>'; }
      return;
    }
    if (sumEl) {
      if (hostContactsTotal === 0) {
        sumEl.innerHTML = hostContactsQuery ? ('No host contacts match "' + escapeHtml(hostContactsQuery) + '".') : "No phone contacts found on host.";
      } else {
        sumEl.innerHTML = "Showing " + hostContactsItems.length + " of " + hostContactsTotal + " host contacts" + (hostContactsQuery ? (' for "' + escapeHtml(hostContactsQuery) + '"') : "") + ".";
      }
    }
    if (!listEl) { return; }
    if (hostContactsItems.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">No matching contacts.</div>';
      return;
    }
    var html = "";
    var i, c, initials, sub;
    for (i = 0; i < hostContactsItems.length; i++) {
      c = hostContactsItems[i];
      initials = (c.name || "?").substring(0, 1).toUpperCase();
      sub = (c.number || "") + (c.label ? (" &bull; " + c.label) : "");
      html += '<div class="contact-row">' +
        '<div class="contact-av-cell"><span class="contact-av">' + escapeHtml(initials) + '</span></div>' +
        '<div class="contact-info-cell">' +
          '<div class="contact-name">' + escapeHtml(c.name || c.number) + '</div>' +
          '<div class="contact-num">' + sub + '</div>' +
        '</div>' +
        '<div class="contact-act-cell">' +
          '<button type="button" class="btn btn-sm btn-green" data-dial-num="' + escapeHtml(c.number) + '">Call</button>' +
        '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function pollNotifications() {
    if (alertsPollBusy) { return; }
    alertsPollBusy = true;
    var q = (el("alertSearchInput") ? el("alertSearchInput").value : "") || "";
    var url = "/api/notifications?q=" + encodeURIComponent(q) +
      "&pkg=" + encodeURIComponent(alertsPkgFilter) +
      (alertsClearableOnly ? "&clearable=1" : "");
    xhrRequest("GET", url, null, null, function(text) {
      alertsPollBusy = false;
      try {
        renderNotifications(JSON.parse(text));
      } catch (e) {}
    }, function() {
      alertsPollBusy = false;
    });
  }
  function isAlertsReplyFocused() {
    var active = document.activeElement;
    if (!active || !active.getAttribute) { return false; }
    var dKey = active.getAttribute("data-reply-draft-key");
    if (!dKey) { return false; }
    var box = el("alertsListContainer");
    if (!box) { return false; }
    var cur = active;
    while (cur && cur !== document) {
      if (cur === box) { return true; }
      cur = cur.parentNode;
    }
    return false;
  }
  function captureAlertsReplyDrafts() {
    var box = el("alertsListContainer");
    if (!box) { return; }
    var inputs = box.getElementsByTagName("input");
    var i, dk;
    for (i = 0; i < inputs.length; i++) {
      dk = inputs[i].getAttribute && inputs[i].getAttribute("data-reply-draft-key");
      if (dk) {
        if (inputs[i].value) {
          alertsReplyDrafts[dk] = inputs[i].value;
        } else if (alertsReplyDrafts[dk]) {
          delete alertsReplyDrafts[dk];
        }
      }
    }
  }
  function computeAlertsAppsSignature(apps, totalCount) {
    var parts = [String(totalCount || 0), alertsPkgFilter || ""];
    var i;
    for (i = 0; i < apps.length; i++) {
      parts.push((apps[i].packageName || "") + ":" + (apps[i].count || 0));
    }
    return parts.join("|");
  }
  function computeAlertsSignature(data) {
    var items = data.items || [];
    var parts = [data.accessGranted ? "1" : "0", String(items.length)];
    var i, n, bt, exp, aj;
    for (i = 0; i < items.length; i++) {
      n = items[i];
      bt = (n.bigText && n.bigText.length > (n.text || "").length) ? n.bigText : (n.text || "");
      exp = alertsExpandedKeys[n.key] ? "1" : "0";
      var actSig = "";
      if (n.actions && n.actions.length > 0) {
        for (aj = 0; aj < n.actions.length; aj++) {
          actSig += (n.actions[aj].index || 0) + ":" + (n.actions[aj].title || "") + ":" + (n.actions[aj].supportsReply ? "R" : "A") + ",";
        }
      }
      parts.push((n.key || "") + "#" + (n.postTimeMs || 0) + "#" + (n.title || "") + "#" + bt + "#" + (n.isClearable ? "1" : "0") + "#" + exp + "#" + actSig);
    }
    return parts.join("||");
  }
  function renderNotifications(data) {
    if (!data) { return; }
    var totalCount = data.totalCount || 0;
    var navBadge = el("navAlertCount");
    if (navBadge) {
      if (totalCount > 0) {
        navBadge.innerHTML = String(totalCount);
        navBadge.style.display = "inline-block";
      } else {
        navBadge.style.display = "none";
      }
    }
    var statusBadge = el("alertsStatusBadge");
    if (statusBadge) {
      if (!data.accessGranted) {
        statusBadge.innerHTML = "ACCESS OFF";
        statusBadge.className = "player-badge";
      } else if (data.listenerConnected) {
        statusBadge.innerHTML = "LIVE";
        statusBadge.className = "player-badge playing";
      } else {
        statusBadge.innerHTML = "READY";
        statusBadge.className = "player-badge";
      }
    }
    var banner = el("alertsAccessBanner");
    if (banner) {
      banner.style.display = data.accessGranted ? "none" : "block";
    }
    var appSelect = el("alertAppFilter");
    if (appSelect && data.apps) {
      var appsSig = computeAlertsAppsSignature(data.apps, totalCount);
      if (appsSig !== lastAlertsAppsSignature && document.activeElement !== appSelect) {
        lastAlertsAppsSignature = appsSig;
        var optsHtml = '<option value="">All Apps (' + totalCount + ')</option>';
        var ai, appObj, selAttr;
        for (ai = 0; ai < data.apps.length; ai++) {
          appObj = data.apps[ai];
          selAttr = (alertsPkgFilter === appObj.packageName) ? ' selected="selected"' : '';
          optsHtml += '<option value="' + escapeHtml(appObj.packageName) + '"' + selAttr + '>' +
            escapeHtml(appObj.appLabel) + ' (' + (appObj.count || 0) + ')</option>';
        }
        appSelect.innerHTML = optsHtml;
      }
    }
    var items = data.items || [];
    activeAlertsItems = items;
    var sumEl = el("alertsSummaryNote");
    if (sumEl) {
      sumEl.innerHTML = data.accessGranted
        ? ("Showing " + items.length + " of " + totalCount + " active notifications" + (data.lastMessage ? (" &bull; " + escapeHtml(data.lastMessage)) : ""))
        : "Enable Notification Listener Access on the host phone to inspect notifications.";
    }
    var container = el("alertsListContainer");
    if (!container) { return; }
    if (isAlertsReplyFocused() && !forceAlertsRerender) {
      captureAlertsReplyDrafts();
      pendingAlertsData = data;
      return;
    }
    var nextSig = computeAlertsSignature(data);
    if (!forceAlertsRerender && nextSig === lastAlertsSignature) {
      pendingAlertsData = null;
      return;
    }
    captureAlertsReplyDrafts();
    forceAlertsRerender = false;
    pendingAlertsData = null;
    lastAlertsSignature = nextSig;
    if (!data.accessGranted) {
      container.innerHTML = '<div class="queue-empty">Notification access is currently disabled on the host phone.</div>';
      return;
    }
    if (items.length === 0) {
      container.innerHTML = '<div class="queue-empty">No notifications match your current filter.</div>';
      return;
    }
    var html = "";
    var i, n, bodyTxt, expanded, metaRows, actionStr, ek, extrasObj;
    for (i = 0; i < items.length; i++) {
      n = items[i];
      bodyTxt = (n.bigText && n.bigText.length > (n.text || "").length) ? n.bigText : (n.text || "");
      expanded = !!alertsExpandedKeys[n.key];
      html += '<div class="alert-card">' +
        '<div class="alert-head-table">' +
          '<div class="alert-head-left">' +
            '<span class="alert-app">' + escapeHtml(n.appLabel || n.packageName) + '</span>' +
            '<span class="alert-time">' + escapeHtml(n.timeLabel || "") + '</span>' +
          '</div>' +
          '<div class="alert-head-right">' +
            '<button type="button" class="btn btn-sm btn-slate" data-toggle-meta="' + escapeHtml(n.key) + '">' + (expanded ? 'Hide Meta' : 'Metadata') + '</button> ' +
            (n.isClearable ? ('<button type="button" class="btn btn-sm btn-red" data-dismiss-key="' + escapeHtml(n.key) + '">Dismiss</button>') : '') +
          '</div>' +
        '</div>' +
        '<div class="alert-title">' + escapeHtml(n.title || "(No title)") + '</div>' +
        (bodyTxt ? ('<div class="alert-body">' + escapeHtml(bodyTxt) + '</div>') : '') +
        '<div>' +
          '<span class="alert-chip ' + (n.isClearable ? 'clearable' : 'ongoing') + '">' + (n.isClearable ? 'Clearable' : (n.isOngoing ? 'Ongoing' : 'Pinned')) + '</span>' +
          (n.category ? ('<span class="alert-chip">' + escapeHtml(n.category) + '</span>') : '') +
          (n.channelId ? ('<span class="alert-chip">ch: ' + escapeHtml(n.channelId) + '</span>') : '') +
          (n.importance ? ('<span class="alert-chip">' + escapeHtml(n.importance) + '</span>') : '') +
        '</div>';
      if (n.actions && n.actions.length > 0) {
        var actBtnsHtml = "";
        var replyHtml = "";
        var aj, actObj, replyFieldId, draftKey, draftVal;
        for (aj = 0; aj < n.actions.length; aj++) {
          actObj = n.actions[aj];
          if (actObj.supportsReply) {
            replyFieldId = "replyInput_" + i + "_" + actObj.index;
            draftKey = n.key + "|" + actObj.index;
            draftVal = alertsReplyDrafts[draftKey] || "";
            replyHtml += '<table class="reply-row-table"><tr>' +
              '<td><input type="text" id="' + replyFieldId + '" data-reply-draft-key="' + escapeHtml(draftKey) + '" value="' + escapeHtml(draftVal) + '" class="txt-input" placeholder="' + escapeHtml(actObj.replyLabel || "Reply...") + '"></td>' +
              '<td style="width:74px;padding-left:6px;text-align:right;"><button type="button" class="btn btn-sm btn-green" style="margin:0;" data-notif-reply-key="' + escapeHtml(n.key) + '" data-notif-reply-idx="' + String(actObj.index) + '" data-notif-reply-input="' + replyFieldId + '">' + escapeHtml(actObj.title || "Reply") + '</button></td>' +
              '</tr></table>';
          } else {
            actBtnsHtml += '<button type="button" class="btn btn-sm btn-slate" data-notif-action-key="' + escapeHtml(n.key) + '" data-notif-action-idx="' + String(actObj.index) + '">' + escapeHtml(actObj.title || "Action") + '</button> ';
          }
        }
        html += '<div class="notif-actions-wrap">' + actBtnsHtml + replyHtml + '</div>';
      }
      if (expanded) {
        actionStr = (n.actionTitles && n.actionTitles.length > 0) ? n.actionTitles.join(", ") : "";
        metaRows = '';
        metaRows += '<tr><td class="mk">Package</td><td class="mv">' + escapeHtml(n.packageName || "") + '</td></tr>';
        metaRows += '<tr><td class="mk">Key</td><td class="mv">' + escapeHtml(n.key || "") + '</td></tr>';
        metaRows += '<tr><td class="mk">ID / Tag</td><td class="mv">' + escapeHtml(String(n.id)) + (n.tag ? (' / ' + escapeHtml(n.tag)) : '') + '</td></tr>';
        metaRows += '<tr><td class="mk">Priority</td><td class="mv">' + escapeHtml(String(n.priority)) + ' (' + escapeHtml(n.importance || "") + ')</td></tr>';
        metaRows += '<tr><td class="mk">Post Time (ms)</td><td class="mv">' + escapeHtml(String(n.postTimeMs || 0)) + '</td></tr>';
        if (n.subText) { metaRows += '<tr><td class="mk">SubText</td><td class="mv">' + escapeHtml(n.subText) + '</td></tr>'; }
        if (n.infoText) { metaRows += '<tr><td class="mk">InfoText</td><td class="mv">' + escapeHtml(n.infoText) + '</td></tr>'; }
        if (n.summaryText) { metaRows += '<tr><td class="mk">Summary</td><td class="mv">' + escapeHtml(n.summaryText) + '</td></tr>'; }
        if (n.tickerText) { metaRows += '<tr><td class="mk">Ticker</td><td class="mv">' + escapeHtml(n.tickerText) + '</td></tr>'; }
        if (n.groupKey) { metaRows += '<tr><td class="mk">Group Key</td><td class="mv">' + escapeHtml(n.groupKey) + (n.isGroupSummary ? ' (Summary)' : '') + '</td></tr>'; }
        if (n.number) { metaRows += '<tr><td class="mk">Badge Number</td><td class="mv">' + escapeHtml(String(n.number)) + '</td></tr>'; }
        if (actionStr) { metaRows += '<tr><td class="mk">Actions</td><td class="mv">' + escapeHtml(actionStr) + '</td></tr>'; }
        extrasObj = n.extrasSummary || {};
        for (ek in extrasObj) {
          if (extrasObj.hasOwnProperty(ek)) {
            metaRows += '<tr><td class="mk">extra.' + escapeHtml(ek) + '</td><td class="mv">' + escapeHtml(String(extrasObj[ek])) + '</td></tr>';
          }
        }
        html += '<div class="alert-meta-box"><table class="alert-meta-table">' + metaRows + '</table></div>';
      }
      html += '</div>';
    }
    container.innerHTML = html;
  }
  function triggerNotificationAction(key, idx, replyText) {
    var body = "key=" + encodeURIComponent(key) + "&index=" + encodeURIComponent(String(idx));
    if (replyText !== null && replyText !== undefined) {
      body += "&reply=" + encodeURIComponent(replyText);
    }
    xhrRequest("POST", "/api/notifications/action", body, "application/x-www-form-urlencoded", function(text) {
      try {
        var parsed = JSON.parse(text);
        if (parsed.ok) {
          var dk = key + "|" + idx;
          if (alertsReplyDrafts[dk]) { delete alertsReplyDrafts[dk]; }
        }
        forceAlertsRerender = true;
        renderNotifications(parsed);
        setStatus(parsed.ok ? (parsed.lastMessage || "Notification action sent.") : (parsed.error || "Action failed."));
      } catch (e) { forceAlertsRerender = true; pollNotifications(); }
    }, function(code) {
      setStatus("Notification action failed (HTTP " + code + ").");
      pollNotifications();
    });
  }
  function dismissRemoteNotification(key) {
    xhrRequest("POST", "/api/notifications/dismiss", "key=" + encodeURIComponent(key), "application/x-www-form-urlencoded", function(text) {
      try { renderNotifications(JSON.parse(text)); } catch (e) { pollNotifications(); }
    }, function() {
      pollNotifications();
    });
  }
  function clearDismissibleNotifications() {
    xhrRequest("POST", "/api/notifications/clear", "", "application/x-www-form-urlencoded", function(text) {
      try { renderNotifications(JSON.parse(text)); } catch (e) { pollNotifications(); }
    }, function() {
      pollNotifications();
    });
  }
  /* v3.0 Remote Server Admin */
  function pollAdminStatus() {
    xhrRequest("GET", "/api/admin/status", null, null, function(text) {
      try { renderAdminStatus(JSON.parse(text)); } catch (e) {}
    });
  }
  function renderAdminStatus(data) {
    if (!data) { return; }
    if (el("adminVersionLabel") && data.versionName) {
      el("adminVersionLabel").innerHTML = "v" + escapeHtml(data.versionName);
    }
    adminLocksCache.wake = !!data.keepCpuAwake;
    adminLocksCache.wifi = !!data.keepWifiHighPerf;
    adminLocksCache.screen = !!data.keepScreenAwake;
    if (el("adminWakeBtn")) {
      el("adminWakeBtn").innerHTML = "CPU Wake: " + (data.keepCpuAwake ? "ON" : "OFF");
      el("adminWakeBtn").className = data.keepCpuAwake ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
    }
    if (el("adminWifiBtn")) {
      el("adminWifiBtn").innerHTML = "Wi-Fi Lock: " + (data.keepWifiHighPerf ? "ON" : "OFF");
      el("adminWifiBtn").className = data.keepWifiHighPerf ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
    }
    if (el("adminScreenBtn")) {
      el("adminScreenBtn").innerHTML = "Screen Awake: " + (data.keepScreenAwake ? "ON" : "OFF");
      el("adminScreenBtn").className = data.keepScreenAwake ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
    }
    if (el("adminBatteryThreshold") && typeof data.lowBatteryThresholdPercent === "number") {
      el("adminBatteryThreshold").value = String(data.lowBatteryThresholdPercent);
    }
    if (el("adminBatteryAction") && data.lowBatteryAction) {
      el("adminBatteryAction").value = data.lowBatteryAction;
    }
    if (el("adminStatusNote") && data.message) {
      el("adminStatusNote").innerHTML = escapeHtml(data.message);
    }
    var logEl = el("adminLogBox");
    if (logEl) {
      var logs = data.recentRequests || [];
      if (logs.length === 0) {
        logEl.innerHTML = "No recent requests logged yet.";
      } else {
        var lines = [];
        var i, row;
        for (i = 0; i < logs.length; i++) {
          row = logs[i];
          lines.push("[" + (row.time || "--") + "] " + (row.method || "") + " " + (row.path || "") + " -> " + (row.statusCode || 0) + " (" + formatBytes(row.bytes || 0) + ")");
        }
        logEl.innerHTML = escapeHtml(lines.join("\n"));
      }
    }
  }
  function updateAdminLock(field, val) {
    var body = field + "=" + (val ? "1" : "0");
    xhrRequest("POST", "/api/admin/locks", body, "application/x-www-form-urlencoded", function(text) {
      try { renderAdminStatus(JSON.parse(text)); } catch (e) { pollAdminStatus(); }
    });
  }
  function applyAdminBatteryRule() {
    var thr = el("adminBatteryThreshold") ? el("adminBatteryThreshold").value : "0";
    var act = el("adminBatteryAction") ? el("adminBatteryAction").value : "stop_server";
    var body = "threshold=" + encodeURIComponent(thr) + "&action=" + encodeURIComponent(act);
    xhrRequest("POST", "/api/admin/battery", body, "application/x-www-form-urlencoded", function(text) {
      try { renderAdminStatus(JSON.parse(text)); } catch (e) { pollAdminStatus(); }
    });
  }
  function restartHostServer() {
    if (!window.confirm("Restart the LAN FileBox HTTP server now?")) { return; }
    xhrRequest("POST", "/api/admin/restart", "", "application/x-www-form-urlencoded", function() {
      if (el("adminStatusNote")) {
        el("adminStatusNote").innerHTML = "Server restarting... reconnecting shortly.";
      }
      window.setTimeout(pollAdminStatus, 2500);
    });
  }
  /* v3.0 Display Controls */
  function pollDisplayStatus() {
    xhrRequest("GET", "/api/display/status", null, null, function(text) {
      try { renderDisplayStatus(JSON.parse(text)); } catch (e) {}
    });
  }
  function renderDisplayStatus(data) {
    if (!data) { return; }
    var badge = el("displayPermBadge");
    if (badge) {
      badge.innerHTML = data.writeSettingsGranted ? "READY" : "PERM OFF";
      badge.className = data.writeSettingsGranted ? "player-badge playing" : "player-badge";
    }
    if (el("displayBrightnessVal") && typeof data.brightnessPercent === "number") {
      el("displayBrightnessVal").innerHTML = String(data.brightnessPercent);
    }
    if (el("displayBrightnessRange") && typeof data.brightnessPercent === "number") {
      el("displayBrightnessRange").value = String(data.brightnessPercent);
    }
    displayAutoBrightCache = !!data.autoBrightness;
    displayAutoRotateCache = !!data.autoRotate;
    if (el("displayAutoBrightBtn")) {
      el("displayAutoBrightBtn").innerHTML = "Auto-Brightness: " + (data.autoBrightness ? "ON" : "OFF");
      el("displayAutoBrightBtn").className = data.autoBrightness ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
    }
    if (el("displayAutoRotateBtn")) {
      el("displayAutoRotateBtn").innerHTML = "Auto-Rotate: " + (data.autoRotate ? "ON" : "OFF");
      el("displayAutoRotateBtn").className = data.autoRotate ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
    }
    if (el("displayTimeoutSelect") && data.screenTimeoutMs) {
      el("displayTimeoutSelect").value = String(data.screenTimeoutMs);
    }
    if (el("displayNoteLabel")) {
      if (data.error) {
        el("displayNoteLabel").innerHTML = escapeHtml(data.error);
      } else if (data.message) {
        el("displayNoteLabel").innerHTML = escapeHtml(data.message);
      } else if (!data.writeSettingsGranted) {
        el("displayNoteLabel").innerHTML = "Enable Modify System Settings in LAN FileBox &rarr; Settings to control display remotely.";
      } else {
        el("displayNoteLabel").innerHTML = "Display controls ready.";
      }
    }
  }
  function sendDisplayPost(endpoint, body) {
    xhrRequest("POST", "/api/display/" + endpoint, body, "application/x-www-form-urlencoded", function(text) {
      try { renderDisplayStatus(JSON.parse(text)); } catch (e) { pollDisplayStatus(); }
    }, function(code, text) {
      try { renderDisplayStatus(JSON.parse(text)); } catch (e) {
        if (el("displayNoteLabel")) { el("displayNoteLabel").innerHTML = "Display update failed (HTTP " + code + ")."; }
      }
    });
  }
  /* v3.0 Host App Launcher */
  function loadHostApps() {
    var q = (el("appSearchInput") ? el("appSearchInput").value : "") || "";
    var listEl = el("appsListBox");
    if (listEl) { listEl.innerHTML = '<div class="queue-empty">Loading apps...</div>'; }
    xhrRequest("GET", "/api/apps/list?q=" + encodeURIComponent(q), null, null, function(text) {
      appsLoaded = true;
      try { renderHostApps(JSON.parse(text)); } catch (e) {}
    }, function(code) {
      if (listEl) { listEl.innerHTML = '<div class="queue-empty">Failed to load apps (HTTP ' + code + ').</div>'; }
    });
  }
  function renderHostApps(data) {
    if (!data) { return; }
    var apps = data.apps || [];
    if (el("appsCountBadge")) { el("appsCountBadge").innerHTML = String(apps.length); }
    var listEl = el("appsListBox");
    if (!listEl) { return; }
    if (apps.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">No matching launchable apps found.</div>';
      return;
    }
    var html = "";
    var i, a;
    for (i = 0; i < apps.length; i++) {
      a = apps[i];
      html += '<div class="app-row">' +
        '<div class="app-info-cell">' +
          '<div class="app-name">' + escapeHtml(a.label || a.packageName) + '</div>' +
          '<div class="app-pkg">' + escapeHtml(a.packageName || "") + '</div>' +
        '</div>' +
        '<div class="app-act-cell">' +
          '<button type="button" class="btn btn-sm btn-green" style="margin:0;" data-launch-pkg="' + escapeHtml(a.packageName) + '">Launch</button>' +
        '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function launchHostApp(pkg) {
    xhrRequest("POST", "/api/apps/launch", "packageName=" + encodeURIComponent(pkg), "application/x-www-form-urlencoded", function(text) {
      try {
        var parsed = JSON.parse(text);
        if (el("appsNoteLabel")) {
          el("appsNoteLabel").innerHTML = escapeHtml(parsed.ok ? (parsed.message || ("Launched " + pkg)) : (parsed.error || "Launch failed."));
        }
      } catch (e) {}
    }, function(code) {
      if (el("appsNoteLabel")) {
        el("appsNoteLabel").innerHTML = "Launch failed (HTTP " + code + ").";
      }
    });
  }
  /* v3.0 GPS Location Finder */
  function fetchHostLocation(refresh) {
    var badge = el("locationStatusBadge");
    if (badge) { badge.innerHTML = "LOCATING"; }
    var box = el("locationResultBox");
    if (box) { box.innerHTML = "Querying host device GPS / Network location..."; }
    xhrRequest("GET", "/api/location" + (refresh ? "?refresh=1" : ""), null, null, function(text) {
      try { renderHostLocation(JSON.parse(text)); } catch (e) {}
    }, function(code, text) {
      try { renderHostLocation(JSON.parse(text)); } catch (e) {
        if (badge) { badge.innerHTML = "ERROR"; }
        if (box) { box.innerHTML = "Unable to retrieve location (HTTP " + code + ")."; }
      }
    });
  }
  function renderHostLocation(data) {
    var badge = el("locationStatusBadge");
    var box = el("locationResultBox");
    var copyBtn = el("copyCoordsBtn");
    var mapLink = el("openMapsLink");
    if (!data || !data.ok) {
      if (badge) { badge.innerHTML = "UNAVAILABLE"; badge.className = "player-badge"; }
      if (box) { box.innerHTML = escapeHtml((data && data.error) ? data.error : "Location unavailable."); }
      if (copyBtn) { copyBtn.style.display = "none"; }
      if (mapLink) { mapLink.style.display = "none"; }
      return;
    }
    lastCoordsText = data.coordsText || (data.latitude + ", " + data.longitude);
    if (badge) { badge.innerHTML = "FOUND"; badge.className = "player-badge playing"; }
    if (box) {
      box.innerHTML = "<strong>" + escapeHtml(lastCoordsText) + "</strong><br>" +
        "Provider: " + escapeHtml(data.provider || "unknown") +
        " &bull; Accuracy: ~" + Math.round(data.accuracyMeters || 0) + " m" +
        (data.timeLabel ? (" &bull; " + escapeHtml(data.timeLabel)) : "");
    }
    if (copyBtn) { copyBtn.style.display = "inline-block"; }
    if (mapLink && data.mapsUrl) {
      mapLink.href = data.mapsUrl;
      mapLink.style.display = "inline-block";
    }
  }
  /* v3.0 SMS Inbox & Sender */
  function loadSmsInbox(reset) {
    if (smsBusy) { return; }
    smsBusy = true;
    if (reset) {
      smsOffset = 0;
      smsItems = [];
    }
    var q = (el("smsSearchInput") ? el("smsSearchInput").value : "") || "";
    var url = "/api/sms/inbox?q=" + encodeURIComponent(q) + "&offset=" + smsOffset + "&limit=50";
    xhrRequest("GET", url, null, null, function(text) {
      smsBusy = false;
      try {
        var data = JSON.parse(text);
        var banner = el("smsPermBanner");
        if (banner) { banner.style.display = (data.readGranted === false) ? "block" : "none"; }
        smsTotal = data.total || 0;
        smsHasMore = !!data.hasMore;
        var batch = data.items || [];
        var i;
        if (reset) {
          smsItems = batch;
        } else {
          for (i = 0; i < batch.length; i++) { smsItems.push(batch[i]); }
        }
        smsOffset = smsItems.length;
        renderSmsInbox(data.readGranted !== false, data.error || "");
      } catch (e) {}
    }, function(code) {
      smsBusy = false;
      if (el("smsSummaryLabel")) { el("smsSummaryLabel").innerHTML = "Failed to load SMS (HTTP " + code + ")."; }
    });
  }
  function renderSmsInbox(permitted, errMsg) {
    var sumEl = el("smsSummaryLabel");
    var listEl = el("smsListContainer");
    var moreBtn = el("smsLoadMoreBtn");
    if (moreBtn) { moreBtn.style.display = smsHasMore ? "inline-block" : "none"; }
    if (!permitted) {
      if (sumEl) { sumEl.innerHTML = escapeHtml(errMsg || "SMS permission required on host."); }
      if (listEl) { listEl.innerHTML = '<div class="queue-empty">Grant SMS permission on the host phone to read messages.</div>'; }
      return;
    }
    if (sumEl) {
      sumEl.innerHTML = "Showing " + smsItems.length + " of " + smsTotal + " messages.";
    }
    if (!listEl) { return; }
    if (smsItems.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">No SMS messages found.</div>';
      return;
    }
    var html = "";
    var i, m, who, cls;
    for (i = 0; i < smsItems.length; i++) {
      m = smsItems[i];
      who = m.senderName ? (m.senderName + " (" + m.address + ")") : (m.address || "Unknown");
      cls = (m.type === "sent") ? "sms-dir-pill sent" : "sms-dir-pill";
      html += '<div class="sms-row">' +
        '<div><span class="' + cls + '">' + escapeHtml(m.type || "inbox") + '</span><strong>' + escapeHtml(who) + '</strong> <span class="app-pkg">' + escapeHtml(m.timeLabel || "") + '</span></div>' +
        '<div class="sms-body">' + escapeHtml(m.body || "") + '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function sendHostSms() {
    var num = el("smsToInput") ? el("smsToInput").value : "";
    var bodyTxt = el("smsBodyInput") ? el("smsBodyInput").value : "";
    var note = el("smsStatusNote");
    if (note) { note.innerHTML = "Sending SMS via host SIM..."; }
    var body = "number=" + encodeURIComponent(num) + "&body=" + encodeURIComponent(bodyTxt);
    if (selectedSimIdCache) { body += "&simId=" + encodeURIComponent(selectedSimIdCache); }
    xhrRequest("POST", "/api/sms/send", body, "application/x-www-form-urlencoded", function(text) {
      try {
        var parsed = JSON.parse(text);
        if (parsed.ok) {
          if (note) { note.innerHTML = escapeHtml(parsed.message || "SMS sent!"); }
          if (el("smsBodyInput")) { el("smsBodyInput").value = ""; }
          loadSmsInbox(true);
        } else {
          if (note) { note.innerHTML = escapeHtml(parsed.error || "Failed to send SMS."); }
        }
      } catch (e) {}
    }, function(code, text) {
      try {
        var err = JSON.parse(text);
        if (note) { note.innerHTML = escapeHtml(err.error || ("HTTP " + code)); }
      } catch (e) {
        if (note) { note.innerHTML = "Failed to send SMS (HTTP " + code + ")."; }
      }
    });
  }
  function renderRecentCallsList() {
    var listEl = el("phoneRecentList");
    if (!listEl) { return; }
    if (!activeRecentCalls || activeRecentCalls.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">No recent calls placed yet. Calls dialed here or on host appear here.</div>';
      return;
    }
    var html = "";
    var i, r, title, sub, initials;
    for (i = 0; i < activeRecentCalls.length; i++) {
      r = activeRecentCalls[i];
      title = r.contactName ? r.contactName : r.number;
      sub = (r.contactName ? (r.number + " • ") : "") + (r.simLabel || "Default SIM") + (r.timestampLabel ? (" • " + r.timestampLabel) : "");
      initials = (title || "#").substring(0, 1).toUpperCase();
      html += '<div class="contact-row">' +
        '<div class="contact-av-cell"><span class="contact-av">' + escapeHtml(initials) + '</span></div>' +
        '<div class="contact-info-cell">' +
          '<div class="contact-name">' + escapeHtml(title) + '</div>' +
          '<div class="contact-num">' + escapeHtml(sub) + '</div>' +
        '</div>' +
        '<div class="contact-act-cell">' +
          '<button type="button" class="btn btn-sm btn-green" data-dial-num="' + escapeHtml(r.number) + '">Redial</button>' +
        '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function renderContactsList() {
    var listEl = el("phoneContactsList");
    if (!listEl) { return; }
    var filterTxt = (el("contactSearchInput").value || "").toLowerCase();
    var filtered = [];
    var i, c;
    for (i = 0; i < activePhoneContacts.length; i++) {
      c = activePhoneContacts[i];
      if (!filterTxt ||
          (c.name && c.name.toLowerCase().indexOf(filterTxt) !== -1) ||
          (c.phoneNumber && c.phoneNumber.toLowerCase().indexOf(filterTxt) !== -1)) {
        filtered.push(c);
      }
    }
    if (filtered.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">' + (activePhoneContacts.length === 0 ? 'No contacts saved yet. Add one above or from the phone app.' : 'No contacts match search.') + '</div>';
      return;
    }
    var html = "";
    var initials;
    for (i = 0; i < filtered.length; i++) {
      c = filtered[i];
      initials = (c.name || "?").substring(0, 1).toUpperCase();
      html += '<div class="contact-row">' +
        '<div class="contact-av-cell"><span class="contact-av">' + escapeHtml(initials) + '</span></div>' +
        '<div class="contact-info-cell">' +
          '<div class="contact-name">' + escapeHtml(c.name) + '</div>' +
          '<div class="contact-num">' + escapeHtml(c.phoneNumber) + '</div>' +
        '</div>' +
        '<div class="contact-act-cell">' +
          '<button type="button" class="btn btn-sm btn-green" data-dial-num="' + escapeHtml(c.phoneNumber) + '">Call</button> ' +
          '<button type="button" class="btn btn-sm btn-red" data-del-contact="' + escapeHtml(c.id) + '">Del</button>' +
        '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function renderPhoneStatus(p) {
    if (!p) { return; }
    var badge = el("phoneCallStateBadge");
    if (badge) {
      var st = p.callState || "Idle";
      badge.innerHTML = escapeHtml(st.toUpperCase());
      badge.className = (st.indexOf("In Call") !== -1 || st === "Ringing") ? "player-badge playing" : "player-badge";
    }
    selectedSimIdCache = p.selectedSimId || "";
    var simBar = el("simSelectorBar");
    var slots = p.simSlots || [];
    if (simBar) {
      var sHtml = "";
      var si, sl, isAct;
      if (slots.length > 0) {
        for (si = 0; si < slots.length; si++) {
          sl = slots[si];
          isAct = (sl.id === selectedSimIdCache) || (!selectedSimIdCache && si === 0);
          sHtml += '<div class="sim-cell"><button type="button" class="sim-btn' + (isAct ? ' active' : '') + '" data-sim-id="' + escapeHtml(sl.id) + '">' +
            '<span class="sim-btn-title">' + escapeHtml(sl.label || ("SIM " + (si + 1))) + '</span>' +
            '<span class="sim-btn-sub">' + escapeHtml(sl.carrierName || "Active") + '</span>' +
          '</button></div>';
        }
      } else {
        var hintTxt = p.readPhoneStateGranted === false ? "Grant Phone perm on host" : "Single / Default SIM";
        sHtml = '<div class="sim-cell"><button type="button" class="sim-btn active" data-sim-id="sim_1"><span class="sim-btn-title">SIM 1</span><span class="sim-btn-sub">' + escapeHtml(hintTxt) + '</span></button></div>' +
          '<div class="sim-cell"><button type="button" class="sim-btn" data-sim-id="sim_2"><span class="sim-btn-title">SIM 2</span><span class="sim-btn-sub">' + escapeHtml(hintTxt) + '</span></button></div>';
      }
      simBar.innerHTML = sHtml;
    }
    activePhoneContacts = p.contacts || [];
    if (el("phoneContactCount")) {
      el("phoneContactCount").innerHTML = String(activePhoneContacts.length);
    }
    renderContactsList();
    activeRecentCalls = p.recentCalls || [];
    if (el("phoneRecentCount")) {
      el("phoneRecentCount").innerHTML = String(activeRecentCalls.length);
    }
    renderRecentCallsList();
    if (el("phoneTodayCount") && typeof p.todayCallCount === "number") {
      el("phoneTodayCount").innerHTML = String(p.todayCallCount);
    }
    if (p.lastError) {
      setPhoneNote(p.lastError, true);
    } else if (p.lastMessage) {
      setPhoneNote(p.lastMessage, false);
    } else if (p.callPermissionGranted === false) {
      setPhoneNote("Phone call permission not granted yet in LAN FileBox app on host.", true);
    } else if (p.lastDialed) {
      setPhoneNote("Last call: " + p.lastDialed + (p.lastDialedSimLabel ? (" (" + p.lastDialedSimLabel + ")") : ""), false);
    } else {
      setPhoneNote("Ready to dial via host phone.", false);
    }
  }
  function sendPhoneCommand(method, endpoint, bodyStr, onDone) {
    xhrRequest(method, "/api/phone/" + endpoint, bodyStr || null, method === "POST" ? "application/x-www-form-urlencoded" : null, function(text) {
      try {
        var parsed = JSON.parse(text);
        renderPhoneStatus(parsed);
        if (onDone) { onDone(parsed); }
      } catch (e) {
        setPhoneNote("Phone response parse error.", true);
      }
    }, function(code, respText) {
      try {
        var errObj = JSON.parse(respText);
        renderPhoneStatus(errObj);
      } catch (e) {
        setPhoneNote(extractErrorText(respText, "Phone command failed (HTTP " + code + ")."), true);
      }
    });
  }
  function dialHostPhoneNumber(num) {
    var clean = (num || "").replace(/^\s+|\s+$/g, "");
    if (!clean) {
      setPhoneNote("Enter a number or USSD code like *100# first.", true);
      return;
    }
    var body = "number=" + encodeURIComponent(clean) + (selectedSimIdCache ? ("&simId=" + encodeURIComponent(selectedSimIdCache)) : "");
    sendPhoneCommand("POST", "dial", body);
  }
  function pollPhoneStatus() {
    if (phonePollBusy) { return; }
    phonePollBusy = true;
    xhrRequest("GET", "/api/phone/status", null, null, function(text) {
      phonePollBusy = false;
      try { renderPhoneStatus(JSON.parse(text)); } catch (e) {}
    }, function() {
      phonePollBusy = false;
    });
  }
  function btIconSvg(cat) {
    if (cat === "audio") {
      return '<svg width="18" height="18" viewBox="0 0 24 24" fill="none"><path d="M4 14v-2a8 8 0 0116 0v2" stroke="#38bdf8" stroke-width="2"/><rect x="3" y="13" width="4" height="6" rx="2" stroke="#7dd3fc" stroke-width="1.8"/><rect x="17" y="13" width="4" height="6" rx="2" stroke="#7dd3fc" stroke-width="1.8"/></svg>';
    }
    if (cat === "phone") {
      return '<svg width="18" height="18" viewBox="0 0 24 24" fill="none"><rect x="7" y="3" width="10" height="18" rx="2" stroke="#38bdf8" stroke-width="2"/><circle cx="12" cy="18" r="1" fill="#7dd3fc"/></svg>';
    }
    if (cat === "computer") {
      return '<svg width="18" height="18" viewBox="0 0 24 24" fill="none"><rect x="4" y="5" width="16" height="11" rx="2" stroke="#38bdf8" stroke-width="2"/><path d="M2 19h20" stroke="#7dd3fc" stroke-width="2" stroke-linecap="round"/></svg>';
    }
    return '<svg width="18" height="18" viewBox="0 0 24 24" fill="none"><path d="M7 7l10 10-5 5V2l5 5-10 10" stroke="#38bdf8" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  }
  function renderBtDeviceRows(listEl, devices, isPairedList) {
    if (!listEl) { return; }
    if (!devices || devices.length === 0) {
      listEl.innerHTML = '<div class="queue-empty">' + (isPairedList ? 'No paired devices found (or Bluetooth is OFF).' : 'No nearby devices discovered yet.') + '</div>';
      return;
    }
    var html = "";
    var i, d, subTxt, btnLabel;
    for (i = 0; i < devices.length; i++) {
      d = devices[i];
      subTxt = escapeHtml(d.address) + (d.connected ? " &bull; Connected" : (d.rssi ? (" &bull; " + escapeHtml(d.rssi) + " dBm") : ""));
      btnLabel = d.connected ? "Reconnect" : (d.paired ? "Connect" : "Pair / Connect");
      html += '<div class="bt-dev-row">' +
        '<div class="bt-ico-cell"><span class="svc-badge" style="width:32px;height:32px;">' + btIconSvg(d.category) + '</span></div>' +
        '<div class="bt-info-cell">' +
          '<div class="bt-name">' + escapeHtml(d.name || d.address) + '</div>' +
          '<div class="bt-sub">' + subTxt + '</div>' +
        '</div>' +
        '<div class="bt-act-cell">' +
          '<button type="button" class="btn btn-sm ' + (d.connected ? 'btn-active' : 'btn-slate') + '" data-bt-addr="' + escapeHtml(d.address) + '">' + btnLabel + '</button>' +
        '</div>' +
      '</div>';
    }
    listEl.innerHTML = html;
  }
  function renderBtStatus(b) {
    if (!b) { return; }
    var badge = el("btPowerBadge");
    if (badge) {
      if (!b.supported) {
        badge.innerHTML = "UNSUPPORTED";
        badge.className = "player-badge alerting";
      } else if (b.scanning) {
        badge.innerHTML = "SCANNING";
        badge.className = "player-badge paused";
      } else if (b.enabled) {
        badge.innerHTML = "ON";
        badge.className = "player-badge playing";
      } else {
        badge.innerHTML = "OFF";
        badge.className = "player-badge";
      }
    }
    btScanningCache = !!b.scanning;
    var scanBtn = el("btScanBtn");
    if (scanBtn) {
      scanBtn.innerHTML = btScanningCache ? "Stop Scan" : "Scan Nearby";
      scanBtn.className = btScanningCache ? "btn btn-sm btn-amber" : "btn btn-sm";
    }
    var enBtn = el("btEnableBtn");
    if (enBtn) {
      enBtn.innerHTML = b.enabled ? "Bluetooth: ON" : "Turn BT ON";
      enBtn.className = b.enabled ? "btn btn-sm btn-active" : "btn btn-sm btn-green";
    }
    var paired = b.pairedDevices || [];
    var nearby = b.discoveredDevices || [];
    if (el("btPairedCount")) { el("btPairedCount").innerHTML = String(paired.length); }
    if (el("btNearbyCount")) { el("btNearbyCount").innerHTML = String(nearby.length); }
    renderBtDeviceRows(el("btPairedList"), paired, true);
    renderBtDeviceRows(el("btNearbyList"), nearby, false);
    if (b.lastError) {
      el("btNoteLabel").innerHTML = escapeHtml(b.lastError);
    } else if (b.lastMessage) {
      el("btNoteLabel").innerHTML = escapeHtml(b.lastMessage);
    } else if (b.permissionsGranted === false) {
      el("btNoteLabel").innerHTML = "Grant Nearby Devices / Bluetooth permission in LAN FileBox app on host.";
    } else {
      el("btNoteLabel").innerHTML = b.enabled ? ("Adapter: " + escapeHtml(b.adapterName || "Host Bluetooth")) : "Host Bluetooth is OFF. Tap Turn BT ON.";
    }
  }
  function sendBtCommand(endpoint, bodyStr) {
    xhrRequest("POST", "/api/bt/" + endpoint, bodyStr || "", "application/x-www-form-urlencoded", function(text) {
      try { renderBtStatus(JSON.parse(text)); } catch (e) {}
    }, function(code, respText) {
      try {
        renderBtStatus(JSON.parse(respText));
      } catch (e) {
        el("btNoteLabel").innerHTML = escapeHtml(extractErrorText(respText, "Bluetooth error (HTTP " + code + ")."));
      }
    });
  }
  function pollBtStatus() {
    if (btPollBusy) { return; }
    btPollBusy = true;
    xhrRequest("GET", "/api/bt/status", null, null, function(text) {
      btPollBusy = false;
      try { renderBtStatus(JSON.parse(text)); } catch (e) {}
    }, function() {
      btPollBusy = false;
    });
  }

  /* Wire Navigation Tabs & Overview Shortcuts */
  el("tabOverviewBtn").onclick = function() { switchTab("overview"); };
  el("tabFilesBtn").onclick = function() { switchTab("files"); };
  el("tabControlsBtn").onclick = function() { switchTab("controls"); };
  el("tabPhoneBtBtn").onclick = function() { switchTab("phonebt"); };
  if (el("tabAlertsBtn")) {
    el("tabAlertsBtn").onclick = function() { switchTab("alerts"); };
  }
  if (el("tabDiagnosticsBtn")) {
    el("tabDiagnosticsBtn").onclick = function() { switchTab("diagnostics"); };
  }
  if (el("tabGamesBtn")) {
    el("tabGamesBtn").onclick = function() { switchTab("games"); };
  }
  if (el("tabAssistantBtn")) {
    el("tabAssistantBtn").onclick = function() { switchTab("assistant"); };
  }
  /* Diagnostics, Accessibility Bridge & Optional Gemini AI Assistant (ES5) */
  function diagChipHtml(label, value, cls) {
    return '<div class="diag-chip ' + cls + '"><span class="diag-chip-lbl">' + escapeHtml(label) + '</span><span class="diag-chip-val">' + escapeHtml(value) + '</span></div>';
  }
  function tierBadgeHtml(tier) {
    if (tier === "ELEVATED_OPTIONAL") {
      return '<span class="tier-badge tier-elev">ELEVATED_OPTIONAL</span>';
    }
    if (tier === "UNSUPPORTED_API") {
      return '<span class="tier-badge tier-unsup">UNSUPPORTED_API</span>';
    }
    return '<span class="tier-badge tier-std">STANDARD</span>';
  }
  function renderDiagnostics(data) {
    if (!data) { return; }
    var badge = el("diagStatusBadge");
    if (badge) {
      badge.innerHTML = data.serviceRunning ? "ONLINE" : "STANDBY";
      badge.className = data.serviceRunning ? "player-badge playing" : "player-badge";
    }
    var aiBanner = el("diagAiChangeBanner");
    if (aiBanner) {
      if (typeof data.geminiEnabled === "boolean" && data.geminiEnabled !== hostGeminiEnabled) {
        aiBanner.style.display = "block";
        aiBanner.innerHTML = data.geminiEnabled
          ? 'Gemini AI Assistant was turned <strong>ON</strong> in host settings. Reload this page to show the Assistant tab.'
          : 'Gemini AI Assistant was turned <strong>OFF</strong> in host settings. Reload this page to hide the Assistant tab.';
      } else {
        aiBanner.style.display = "none";
      }
    }
    var chipsEl = el("diagChipsContainer");
    if (chipsEl) {
      var addr = (data.boundIp || "--") + ":" + (data.port || "--");
      var chips = "";
      chips += diagChipHtml("Service", data.serviceRunning ? "Running" : "Stopped", data.serviceRunning ? "diag-ok" : "diag-warn");
      chips += diagChipHtml("Bound Endpoint", addr, "diag-ok");
      chips += diagChipHtml("Release", "v" + (data.versionName || "--") + " (" + (data.releaseChannel || "prod") + ")", "diag-ok");
      chips += diagChipHtml("Wake Lock", data.wakeLockHeld ? "Held" : "Released", data.wakeLockHeld ? "diag-ok" : "diag-off");
      chips += diagChipHtml("Wi-Fi Lock", data.wifiLockHeld ? "Held" : "Released", data.wifiLockHeld ? "diag-ok" : "diag-off");
      chips += diagChipHtml("All Files Access", data.allFilesAccessGranted ? "Granted" : "Private Only", data.allFilesAccessGranted ? "diag-ok" : "diag-off");
      chips += diagChipHtml("Notifications", data.notificationAccessGranted ? "Granted" : "Off", data.notificationAccessGranted ? "diag-ok" : "diag-off");
      chips += diagChipHtml("Accessibility Bridge", data.accessibilityEnabled ? "Enabled" : "Off", data.accessibilityEnabled ? "diag-ok" : "diag-off");
      chips += diagChipHtml("Gemini AI", data.geminiEnabled ? "ON" : "OFF (Local Only)", data.geminiEnabled ? "diag-ok" : "diag-off");
      chips += diagChipHtml("Last Boot Start", data.lastBootStart ? data.lastBootStart : "Never recorded", data.lastBootStart ? "diag-ok" : "diag-off");
      chipsEl.innerHTML = chips;
    }
    var tbody = el("diagCapBody");
    if (tbody) {
      var caps = data.capabilities || [];
      if (caps.length === 0) {
        tbody.innerHTML = '<tr><td colspan="4" class="queue-empty">No capability entries reported.</td></tr>';
      } else {
        var rows = "";
        var i;
        for (i = 0; i < caps.length; i++) {
          var c = caps[i];
          var statusTxt = c.available ? '<span style="color:#86efac;font-weight:bold;">Ready</span>' : (c.tier === "UNSUPPORTED_API" ? '<span style="color:#fca5a5;font-weight:bold;">Blocked</span>' : '<span style="color:#fcd34d;font-weight:bold;">Setup</span>');
          var detail = escapeHtml(c.note || "");
          if (c.requiredSetup) {
            detail += '<br><span style="color:#9db4cd;font-size:11px;">Setup: ' + escapeHtml(c.requiredSetup) + '</span>';
          }
          rows += '<tr><td><strong>' + escapeHtml(c.label || c.id || "") + '</strong></td><td>' + tierBadgeHtml(c.tier || "STANDARD") + '</td><td>' + statusTxt + '</td><td>' + detail + '</td></tr>';
        }
        tbody.innerHTML = rows;
      }
    }
  }
  function pollDiagnostics() {
    xhrRequest("GET", "/api/diagnostics", null, null, function(text) {
      try {
        renderDiagnostics(JSON.parse(text));
      } catch (e) {}
    }, function() {});
  }
  function pollAccessibilityStatus() {
    var note = el("a11yNoteLabel");
    if (!note) { return; }
    xhrRequest("GET", "/api/accessibility/status", null, null, function(text) {
      try {
        var data = JSON.parse(text);
        if (data.ready) {
          note.innerHTML = '<span style="color:#86efac;">Bridge active and connected.</span>';
        } else if (data.accessibilityEnabled && !data.connected) {
          note.innerHTML = '<span style="color:#fcd34d;">Enabled in Settings but reconnecting. Toggle it OFF/ON if needed.</span>';
        } else {
          note.innerHTML = '<span style="color:#fcd34d;">Disabled.</span> ' + escapeHtml(data.requiredSetup || "Enable in Android Accessibility Settings.");
        }
      } catch (e) {}
    }, function() {});
  }
  function sendAccessibilityAction(action, targetText) {
    var note = el("a11yNoteLabel");
    var body = "action=" + encodeURIComponent(action || "");
    if (targetText) {
      body += "&text=" + encodeURIComponent(targetText);
    }
    xhrRequest("POST", "/api/accessibility/action", body, "application/x-www-form-urlencoded", function(text) {
      try {
        var data = JSON.parse(text);
        if (note) {
          note.innerHTML = '<span style="color:#86efac;">' + escapeHtml(data.message || ("Executed " + action)) + '</span>';
        }
        setStatus(data.message || ("Accessibility: " + action));
      } catch (e) {
        setStatus("Accessibility action sent.");
      }
    }, function(code, respText) {
      var msg = "Accessibility unavailable (HTTP " + code + ").";
      var setup = "";
      try {
        var err = JSON.parse(respText);
        if (err.reason) { msg = err.reason; }
        if (err.requiredSetup) { setup = err.requiredSetup; }
      } catch (e2) {
        msg = extractErrorText(respText, msg);
      }
      if (note) {
        note.innerHTML = '<span style="color:#fca5a5;">' + escapeHtml(msg) + '</span>' + (setup ? ('<br>' + escapeHtml(setup)) : '');
      }
      setStatus(msg);
    });
  }
  function appendAiMessage(cls, text, toolName) {
    var box = el("aiChatLog");
    if (!box) { return; }
    var div = document.createElement("div");
    div.className = "ai-msg " + cls;
    var html = "";
    if (toolName && toolName !== "none") {
      html += '<span class="ai-tool-tag">TOOL: ' + escapeHtml(toolName) + '</span><br>';
    }
    html += escapeHtml(text || "");
    div.innerHTML = html;
    box.appendChild(div);
    box.scrollTop = box.scrollHeight;
  }
  function showAiConfirmation(token, summary) {
    pendingAiConfirmToken = token || "";
    var box = el("aiConfirmBox");
    var txt = el("aiConfirmText");
    if (box && txt) {
      txt.innerHTML = escapeHtml(summary || "Confirm this action?");
      box.style.display = pendingAiConfirmToken ? "block" : "none";
    }
  }
  function pollAiStatus() {
    var badge = el("aiStatusBadge");
    var banner = el("aiInitBanner");
    xhrRequest("GET", "/api/ai/status", null, null, function(text) {
      try {
        var data = JSON.parse(text);
        if (!data.geminiEnabled) {
          if (badge) { badge.innerHTML = "OFF"; badge.className = "player-badge"; }
          if (banner) { banner.style.display = "none"; }
          return;
        }
        if (data.firebaseReady) {
          if (badge) { badge.innerHTML = "READY"; badge.className = "player-badge playing"; }
          if (banner) { banner.style.display = "none"; }
        } else {
          if (badge) { badge.innerHTML = "SETUP"; badge.className = "player-badge"; }
          if (banner) {
            var msg = data.lastError || "Firebase AI is not initialized in this build.";
            banner.innerHTML = "<div class=\"ai-confirm-title\">Gemini Setup Needed (" + escapeHtml(data.statusLabel || "Not Ready") + ")</div><div class=\"ai-confirm-text\">" + escapeHtml(msg) + "</div>";
            banner.style.display = "block";
          }
        }
      } catch (e) {}
    }, function() {});
  }
  function switchAiSubTab(mode) {
    aiSubTab = (mode === "actions") ? "actions" : "chat";
    var chatPanel = el("aiSubChatPanel");
    var actPanel = el("aiSubActionsPanel");
    var chatBtn = el("aiSubChatBtn");
    var actBtn = el("aiSubActionsBtn");
    if (chatPanel) { chatPanel.style.display = (aiSubTab === "chat") ? "block" : "none"; }
    if (actPanel) { actPanel.style.display = (aiSubTab === "actions") ? "block" : "none"; }
    if (chatBtn) { chatBtn.className = (aiSubTab === "chat") ? "ai-subtab-btn active" : "ai-subtab-btn"; }
    if (actBtn) { actBtn.className = (aiSubTab === "actions") ? "ai-subtab-btn active" : "ai-subtab-btn"; }
    pollAiStatus();
  }
  function appendAiPureMessage(cls, text) {
    var box = el("aiPureChatLog");
    if (!box) { return; }
    var div = document.createElement("div");
    div.className = "ai-msg " + cls;
    div.innerHTML = escapeHtml(text || "");
    box.appendChild(div);
    box.scrollTop = box.scrollHeight;
  }
  function sendAiPureChat() {
    if (aiPureChatBusy) { return; }
    var input = el("aiPureChatInput");
    var sendBtn = el("aiPureChatSendBtn");
    var badge = el("aiStatusBadge");
    if (!input) { return; }
    var msg = (input.value || "").replace(/^\s+|\s+$/g, "");
    if (!msg) { return; }
    appendAiPureMessage("ai-msg-user", msg);
    input.value = "";
    aiPureChatBusy = true;
    if (sendBtn) { sendBtn.disabled = true; }
    if (badge) { badge.innerHTML = "THINKING..."; badge.className = "player-badge playing"; }
    var body = "message=" + encodeURIComponent(msg) + "&history=" + encodeURIComponent(JSON.stringify(aiPureChatHistory));
    xhrRequest("POST", "/api/ai/chat", body, "application/x-www-form-urlencoded", function(text) {
      aiPureChatBusy = false;
      if (sendBtn) { sendBtn.disabled = false; }
      if (badge) { badge.innerHTML = "READY"; badge.className = "player-badge"; }
      try {
        var data = JSON.parse(text);
        var reply = data.reply || data.reason || data.error || "No response.";
        if (data.ok) {
          aiPureChatHistory.push({ role: "user", text: msg });
          aiPureChatHistory.push({ role: "model", text: reply });
          if (aiPureChatHistory.length > 16) {
            aiPureChatHistory = aiPureChatHistory.slice(aiPureChatHistory.length - 16);
          }
          appendAiPureMessage("ai-msg-bot", reply);
        } else {
          appendAiPureMessage("ai-msg-err", reply);
          pollAiStatus();
        }
      } catch (e) {
        appendAiPureMessage("ai-msg-err", "Unexpected chat response.");
      }
    }, function(code, respText) {
      aiPureChatBusy = false;
      if (sendBtn) { sendBtn.disabled = false; }
      if (badge) { badge.innerHTML = "READY"; badge.className = "player-badge"; }
      appendAiPureMessage("ai-msg-err", extractErrorText(respText, "Chat failed (HTTP " + code + ")."));
      pollAiStatus();
    });
  }
  function sendAiCommand(overridePrompt) {
    if (aiBusy) { return; }
    var input = el("aiPromptInput");
    var sendBtn = el("aiSendBtn");
    var badge = el("aiStatusBadge");
    if (!input && !overridePrompt) { return; }
    var prompt = overridePrompt ? String(overridePrompt) : (input.value || "");
    prompt = prompt.replace(/^\s+|\s+$/g, "");
    if (!prompt) { return; }
    appendAiMessage("ai-msg-user", prompt, "");
    if (input && !overridePrompt) { input.value = ""; }
    aiBusy = true;
    showAiConfirmation("", "");
    if (sendBtn) { sendBtn.disabled = true; }
    if (badge) { badge.innerHTML = "THINKING..."; badge.className = "player-badge playing"; }
    var body = "prompt=" + encodeURIComponent(prompt) + "&path=" + encodeURIComponent(currentPath || "/") + driveQuerySuffix();
    xhrRequest("POST", "/api/ai/command", body, "application/x-www-form-urlencoded", function(text) {
      aiBusy = false;
      if (sendBtn) { sendBtn.disabled = false; }
      if (badge) { badge.innerHTML = "READY"; badge.className = "player-badge"; }
      try {
        var data = JSON.parse(text);
        var reply = data.reply || data.reason || data.error || "Done.";
        if (data.requiredSetup) {
          reply += "\nSetup: " + data.requiredSetup;
        }
        appendAiMessage(data.ok ? "ai-msg-bot" : "ai-msg-err", reply, data.tool || "");
        if (!data.ok) {
          pollAiStatus();
        }
        if (data.requiresConfirmation && data.confirmationToken) {
          showAiConfirmation(data.confirmationToken, data.confirmationSummary || reply);
        }
        if (data.tool === "toggle_torch" || data.tool === "set_volume" || data.tool === "set_ringer_mode" || data.tool === "ring_device" || data.tool === "vibrate_device" || data.tool === "set_clipboard" || data.tool === "send_alert" || data.tool === "speak_tts") {
          pollHostStatus();
        }
        if (data.tool === "set_brightness") {
          pollDisplayStatus();
        }
        if (data.tool === "list_drives") {
          loadDrives();
        }
      } catch (e) {
        appendAiMessage("ai-msg-err", "Unexpected response from assistant.", "");
      }
    }, function(code, respText) {
      aiBusy = false;
      if (sendBtn) { sendBtn.disabled = false; }
      if (badge) { badge.innerHTML = "READY"; badge.className = "player-badge"; }
      var msg = extractErrorText(respText, "Assistant request failed (HTTP " + code + ").");
      appendAiMessage("ai-msg-err", msg, "");
      pollAiStatus();
    });
  }
  function respondAiConfirmation(approve) {
    if (!pendingAiConfirmToken) {
      showAiConfirmation("", "");
      return;
    }
    var tok = pendingAiConfirmToken;
    showAiConfirmation("", "");
    var body = "token=" + encodeURIComponent(tok) + "&approve=" + (approve ? "1" : "0");
    xhrRequest("POST", "/api/ai/confirm", body, "application/x-www-form-urlencoded", function(text) {
      try {
        var data = JSON.parse(text);
        appendAiMessage(data.ok ? "ai-msg-bot" : "ai-msg-err", data.reply || "Processed confirmation.", data.tool || "");
        if (data.confirmed && (data.tool === "delete_file" || data.tool === "move_file")) {
          loadDirectory(currentPath, currentQuery);
          refreshStats();
          if (data.tool === "move_file") {
            loadDrives();
          }
        }
      } catch (e) {
        appendAiMessage("ai-msg-bot", "Confirmation processed.", "");
      }
    }, function(code, respText) {
      appendAiMessage("ai-msg-err", extractErrorText(respText, "Confirmation failed (HTTP " + code + ")."), "");
    });
  }
  if (el("diagRefreshBtn")) {
    el("diagRefreshBtn").onclick = function() { pollDiagnostics(); };
  }
  if (el("footerInfoLink")) {
    el("footerInfoLink").onclick = function(evt) {
      if (evt && evt.preventDefault) { evt.preventDefault(); }
      switchTab("diagnostics");
      try { window.scrollTo(0, 0); } catch (e) {}
      return false;
    };
  }
  function updateReportFallbackLinks() {
    var catEl = el("reportCategorySelect");
    var descEl = el("reportDescInput");
    var cat = catEl ? (catEl.value || "Web UI") : "Web UI";
    var desc = descEl ? (descEl.value || "") : "";
    var msg = "LAN FileBox Bug Report\nCategory: " + cat + "\n\n" + desc;
    var emailLink = el("reportEmailFallbackLink");
    if (emailLink) {
      emailLink.href = "${DeveloperInfo.EMAIL_URL}?subject=" + encodeURIComponent("LAN FileBox Bug Report - " + cat) + "&body=" + encodeURIComponent(msg);
    }
    var waLink = el("reportWhatsAppFallbackLink");
    if (waLink) {
      waLink.href = "${DeveloperInfo.WHATSAPP_URL}?text=" + encodeURIComponent(msg);
    }
  }
  if (el("reportCategorySelect")) {
    el("reportCategorySelect").onchange = updateReportFallbackLinks;
  }
  if (el("reportDescInput")) {
    el("reportDescInput").onkeyup = updateReportFallbackLinks;
    el("reportDescInput").onchange = updateReportFallbackLinks;
  }
  if (el("reportSubmitBtn")) {
    el("reportSubmitBtn").onclick = function() {
      var catEl = el("reportCategorySelect");
      var descEl = el("reportDescInput");
      var incEl = el("reportIncludeDeviceChk");
      var btn = el("reportSubmitBtn");
      var box = el("reportStatusBox");
      var cat = catEl ? (catEl.value || "Web UI") : "Web UI";
      var desc = descEl ? (descEl.value || "").replace(/^\s+|\s+$/g, "") : "";
      var inc = (!incEl || incEl.checked) ? "1" : "0";
      if (!desc) {
        if (box) {
          box.style.display = "block";
          box.className = "report-status report-status-warn";
          box.innerHTML = "Please describe the bug or issue before sending.";
        }
        return;
      }
      if (btn) { btn.disabled = true; }
      if (box) {
        box.style.display = "block";
        box.className = "report-status";
        box.innerHTML = "Sending bug report...";
      }
      var body = "category=" + encodeURIComponent(cat) + "&description=" + encodeURIComponent(desc) + "&includeDeviceInfo=" + inc;
      xhrRequest("POST", "/api/report", body, "application/x-www-form-urlencoded", function(text) {
        if (btn) { btn.disabled = false; }
        var data = null;
        try { data = JSON.parse(text); } catch (e) {}
        if (data && data.emailUrl && el("reportEmailFallbackLink")) {
          el("reportEmailFallbackLink").href = data.emailUrl;
        }
        if (data && data.whatsappUrl && el("reportWhatsAppFallbackLink")) {
          el("reportWhatsAppFallbackLink").href = data.whatsappUrl;
        }
        if (box) {
          box.style.display = "block";
          box.className = (data && data.uploaded) ? "report-status report-status-ok" : "report-status report-status-warn";
          box.innerHTML = escapeHtml((data && data.message) ? data.message : "Report processed.");
        }
        if (data && data.uploaded && descEl) {
          descEl.value = "";
        }
      }, function(code, respText) {
        if (btn) { btn.disabled = false; }
        var data = null;
        try { data = JSON.parse(respText); } catch (e) {}
        if (data && data.emailUrl && el("reportEmailFallbackLink")) {
          el("reportEmailFallbackLink").href = data.emailUrl;
        }
        if (data && data.whatsappUrl && el("reportWhatsAppFallbackLink")) {
          el("reportWhatsAppFallbackLink").href = data.whatsappUrl;
        }
        var msg = (data && (data.message || data.error)) ? (data.message || data.error) : ("Could not send report (HTTP " + code + "). Use Email or WhatsApp below.");
        if (box) {
          box.style.display = "block";
          box.className = "report-status report-status-warn";
          box.innerHTML = escapeHtml(msg);
        }
      });
    };
  }
  if (el("a11yBackBtn")) {
    el("a11yBackBtn").onclick = function() { sendAccessibilityAction("back", ""); };
  }
  if (el("a11yHomeBtn")) {
    el("a11yHomeBtn").onclick = function() { sendAccessibilityAction("home", ""); };
  }
  if (el("a11yRecentsBtn")) {
    el("a11yRecentsBtn").onclick = function() { sendAccessibilityAction("recents", ""); };
  }
  if (el("a11yNotifBtn")) {
    el("a11yNotifBtn").onclick = function() { sendAccessibilityAction("notifications", ""); };
  }
  if (el("a11yClickBtn")) {
    el("a11yClickBtn").onclick = function() {
      var inp = el("a11yClickInput");
      var txt = inp ? (inp.value || "").replace(/^\s+|\s+$/g, "") : "";
      if (!txt) { setStatus("Enter a button or label text to tap."); return; }
      sendAccessibilityAction("click", txt);
    };
  }
  if (el("aiSubChatBtn")) {
    el("aiSubChatBtn").onclick = function() { switchAiSubTab("chat"); };
  }
  if (el("aiSubActionsBtn")) {
    el("aiSubActionsBtn").onclick = function() { switchAiSubTab("actions"); };
  }
  if (el("aiPureChatSendBtn")) {
    el("aiPureChatSendBtn").onclick = function() { sendAiPureChat(); };
  }
  if (el("aiPureChatInput")) {
    el("aiPureChatInput").onkeydown = function(evt) {
      evt = evt || window.event;
      if ((evt.keyCode || evt.which) === 13) {
        if (evt.preventDefault) { evt.preventDefault(); }
        sendAiPureChat();
      }
    };
  }
  if (el("aiNewChatBtn")) {
    el("aiNewChatBtn").onclick = function() {
      aiPureChatHistory = [];
      var box = el("aiPureChatLog");
      if (box) {
        box.innerHTML = '<div class="ai-msg ai-msg-bot">Started a new conversation. Ask anything!</div>';
      }
    };
  }
  if (el("aiSendBtn")) {
    el("aiSendBtn").onclick = function() { sendAiCommand(""); };
  }
  if (el("aiPromptInput")) {
    el("aiPromptInput").onkeydown = function(evt) {
      evt = evt || window.event;
      if ((evt.keyCode || evt.which) === 13) {
        if (evt.preventDefault) { evt.preventDefault(); }
        sendAiCommand("");
      }
    };
  }
  if (el("aiClearBtn")) {
    el("aiClearBtn").onclick = function() {
      var box = el("aiChatLog");
      if (box) {
        box.innerHTML = '<div class="ai-msg ai-msg-bot">Action log cleared. Ask anything about your host device or files.</div>';
      }
      showAiConfirmation("", "");
    };
  }
  if (el("aiConfirmYesBtn")) {
    el("aiConfirmYesBtn").onclick = function() { respondAiConfirmation(true); };
  }
  if (el("aiConfirmNoBtn")) {
    el("aiConfirmNoBtn").onclick = function() { respondAiConfirmation(false); };
  }
  el("heroOpenFilesBtn").onclick = function() { switchTab("files"); };
  el("heroCopyPathBtn").onclick = function() { switchTab("files"); };
  el("heroGoControlsBtn").onclick = function() { switchTab("controls"); };
  el("svcFilesRow").onclick = function() { switchTab("files"); };
  el("svcAudioRow").onclick = function() { switchTab("controls"); };
  el("qaFilesBtn").onclick = function() { switchTab("files"); };
  el("qaAudioBtn").onclick = function() { switchTab("controls"); };
  el("qaCameraBtn").onclick = function() { switchTab("controls"); };
  el("qaClipBtn").onclick = function() { switchTab("controls"); };
  el("qaPhoneBtBtn").onclick = function() { switchTab("phonebt"); };
  el("qaLogsBtn").onclick = function() {
    telemetryOpen = true;
    el("telemetryCard").style.display = "block";
    refreshStats();
    try { el("telemetryCard").scrollIntoView(true); } catch (e) {}
  };
  el("quickTorchTile").onclick = function() { sendHostCommand("POST", "torch", ""); };
  el("quickRingTile").onclick = function() { sendHostCommand("POST", "ring", ""); };
  el("heroLogsJumpBtn").onclick = function() {
    telemetryOpen = true;
    el("telemetryCard").style.display = "block";
    refreshStats();
    try { el("telemetryCard").scrollIntoView(true); } catch (e) {}
  };

  /* Wire Alerts Tab Controls */
  if (el("alertRefreshBtn")) {
    el("alertRefreshBtn").onclick = function() { pollNotifications(); };
  }
  if (el("alertClearAllBtn")) {
    el("alertClearAllBtn").onclick = function() { clearDismissibleNotifications(); };
  }
  if (el("alertClearableBtn")) {
    el("alertClearableBtn").onclick = function() {
      alertsClearableOnly = !alertsClearableOnly;
      el("alertClearableBtn").innerHTML = alertsClearableOnly ? "Clearable: ON" : "Clearable: OFF";
      el("alertClearableBtn").className = alertsClearableOnly ? "btn btn-sm btn-green" : "btn btn-sm btn-slate";
      pollNotifications();
    };
  }
  if (el("alertAppFilter")) {
    el("alertAppFilter").onchange = function() {
      alertsPkgFilter = el("alertAppFilter").value || "";
      pollNotifications();
    };
  }
  if (el("alertSearchInput")) {
    el("alertSearchInput").onkeyup = function() {
      if (alertsSearchTimer) { window.clearTimeout(alertsSearchTimer); }
      alertsSearchTimer = window.setTimeout(function() { pollNotifications(); }, 300);
    };
  }

  /* Wire Phone App & Bluetooth Controls */
  el("phoneRefreshBtn").onclick = function() { pollPhoneStatus(); loadTodayCallLogs(); };
  el("phoneSubKeypadBtn").onclick = function() { switchPhoneSubTab("keypad"); };
  if (el("phoneSubTodayBtn")) {
    el("phoneSubTodayBtn").onclick = function() { switchPhoneSubTab("today"); };
  }
  if (el("todayCallsRefreshBtn")) {
    el("todayCallsRefreshBtn").onclick = function() { loadTodayCallLogs(); };
  }
  if (el("phoneSubRecentBtn")) {
    el("phoneSubRecentBtn").onclick = function() { switchPhoneSubTab("recent"); };
  }
  el("phoneSubContactsBtn").onclick = function() { switchPhoneSubTab("contacts"); };
  if (el("phoneSubSmsBtn")) {
    el("phoneSubSmsBtn").onclick = function() { switchPhoneSubTab("sms"); };
  }
  /* Wire v3.0 Admin, Display, Apps, Location & SMS Controls */
  if (el("adminRefreshLogsBtn")) {
    el("adminRefreshLogsBtn").onclick = function() { pollAdminStatus(); };
  }
  if (el("adminWakeBtn")) {
    el("adminWakeBtn").onclick = function() { updateAdminLock("wake", !adminLocksCache.wake); };
  }
  if (el("adminWifiBtn")) {
    el("adminWifiBtn").onclick = function() { updateAdminLock("wifi", !adminLocksCache.wifi); };
  }
  if (el("adminScreenBtn")) {
    el("adminScreenBtn").onclick = function() { updateAdminLock("screen", !adminLocksCache.screen); };
  }
  if (el("adminApplyBatteryBtn")) {
    el("adminApplyBatteryBtn").onclick = function() { applyAdminBatteryRule(); };
  }
  if (el("adminRestartBtn")) {
    el("adminRestartBtn").onclick = function() { restartHostServer(); };
  }
  if (el("displayRefreshBtn")) {
    el("displayRefreshBtn").onclick = function() { pollDisplayStatus(); };
  }
  if (el("displayBrightnessRange")) {
    el("displayBrightnessRange").onchange = function() {
      if (el("displayBrightnessVal")) { el("displayBrightnessVal").innerHTML = String(this.value); }
    };
  }
  if (el("displayBrightnessApplyBtn")) {
    el("displayBrightnessApplyBtn").onclick = function() {
      var val = el("displayBrightnessRange") ? el("displayBrightnessRange").value : "50";
      sendDisplayPost("brightness", "percent=" + encodeURIComponent(val) + "&auto=0");
    };
  }
  if (el("displayAutoBrightBtn")) {
    el("displayAutoBrightBtn").onclick = function() {
      sendDisplayPost("brightness", "auto=" + (displayAutoBrightCache ? "0" : "1"));
    };
  }
  if (el("displayAutoRotateBtn")) {
    el("displayAutoRotateBtn").onclick = function() {
      sendDisplayPost("rotate", "enabled=" + (displayAutoRotateCache ? "0" : "1"));
    };
  }
  if (el("displayTimeoutSelect")) {
    el("displayTimeoutSelect").onchange = function() {
      sendDisplayPost("timeout", "timeoutMs=" + encodeURIComponent(this.value));
    };
  }
  if (el("appsRefreshBtn")) {
    el("appsRefreshBtn").onclick = function() { loadHostApps(); };
  }
  if (el("appSearchBtn")) {
    el("appSearchBtn").onclick = function() { loadHostApps(); };
  }
  if (el("appSearchInput")) {
    el("appSearchInput").onkeyup = function(e) {
      e = e || window.event;
      if ((e.keyCode || e.which) === 13) { loadHostApps(); }
    };
  }
  if (el("locateNowBtn")) {
    el("locateNowBtn").onclick = function() { fetchHostLocation(true); };
  }
  if (el("copyCoordsBtn")) {
    el("copyCoordsBtn").onclick = function() {
      if (lastCoordsText) {
        if (window.prompt) { window.prompt("Copy host GPS coordinates:", lastCoordsText); }
      }
    };
  }
  if (el("smsSendBtn")) {
    el("smsSendBtn").onclick = function() { sendHostSms(); };
  }
  if (el("smsSearchBtn")) {
    el("smsSearchBtn").onclick = function() { loadSmsInbox(true); };
  }
  if (el("smsRefreshBtn")) {
    el("smsRefreshBtn").onclick = function() { loadSmsInbox(true); };
  }
  if (el("smsLoadMoreBtn")) {
    el("smsLoadMoreBtn").onclick = function() { loadSmsInbox(false); };
  }
  if (el("smsSearchInput")) {
    el("smsSearchInput").onkeyup = function(e) {
      e = e || window.event;
      if ((e.keyCode || e.which) === 13) { loadSmsInbox(true); }
    };
  }
  if (el("contactsModeHostBtn")) {
    el("contactsModeHostBtn").onclick = function() { switchContactsMode("host"); };
  }
  if (el("contactsModeSavedBtn")) {
    el("contactsModeSavedBtn").onclick = function() { switchContactsMode("saved"); };
  }
  if (el("hostContactSearchBtn")) {
    el("hostContactSearchBtn").onclick = function() { loadHostContacts(true); };
  }
  if (el("hostContactSearchInput")) {
    el("hostContactSearchInput").onkeyup = function(e) {
      e = e || window.event;
      if ((e.keyCode || e.which) === 13) {
        if (hostContactDebounceTimer) { window.clearTimeout(hostContactDebounceTimer); }
        loadHostContacts(true);
        return;
      }
      if (hostContactDebounceTimer) { window.clearTimeout(hostContactDebounceTimer); }
      hostContactDebounceTimer = window.setTimeout(function() { loadHostContacts(true); }, 350);
    };
  }
  if (el("hostContactsLoadMoreBtn")) {
    el("hostContactsLoadMoreBtn").onclick = function() { loadHostContacts(false); };
  }
  if (el("clearCallHistoryBtn")) {
    el("clearCallHistoryBtn").onclick = function() { sendPhoneCommand("POST", "history/clear", ""); };
  }
  el("phonePlusBtn").onclick = function() {
    el("phoneDialInput").value = (el("phoneDialInput").value || "") + "+";
  };
  el("phoneUssdBtn").onclick = function() {
    el("phoneDialInput").value = "*100#";
  };
  el("phoneClearDialBtn").onclick = function() {
    el("phoneDialInput").value = "";
  };
  el("phoneBackBtn").onclick = function() {
    var cur = el("phoneDialInput").value || "";
    if (cur.length > 0) {
      el("phoneDialInput").value = cur.substring(0, cur.length - 1);
    }
  };
  el("phoneCallBtn").onclick = function() {
    dialHostPhoneNumber(el("phoneDialInput").value || "");
  };
  el("phoneDialInput").onkeydown = function(e) {
    e = e || window.event;
    if ((e.keyCode || e.which) === 13) {
      if (e.preventDefault) { e.preventDefault(); }
      dialHostPhoneNumber(el("phoneDialInput").value || "");
    }
  };
  el("phoneSaveQuickBtn").onclick = function() {
    var cur = (el("phoneDialInput").value || "").replace(/^\s+|\s+$/g, "");
    switchPhoneSubTab("contacts");
    el("addContactFormBox").style.display = "block";
    if (cur) { el("newContactNumInput").value = cur; }
  };
  el("contactSearchInput").onkeyup = function() { renderContactsList(); };
  el("toggleAddContactBtn").onclick = function() {
    var box = el("addContactFormBox");
    box.style.display = (box.style.display === "block") ? "none" : "block";
  };
  el("cancelContactBtn").onclick = function() {
    el("addContactFormBox").style.display = "none";
  };
  el("saveContactBtn").onclick = function() {
    var nm = el("newContactNameInput").value || "";
    var num = el("newContactNumInput").value || "";
    var body = "name=" + encodeURIComponent(nm) + "&number=" + encodeURIComponent(num);
    sendPhoneCommand("POST", "contacts/add", body, function(parsed) {
      if (parsed.ok) {
        el("newContactNameInput").value = "";
        el("newContactNumInput").value = "";
        el("addContactFormBox").style.display = "none";
      }
    });
  };
  el("btRefreshBtn").onclick = function() { pollBtStatus(); };
  el("btEnableBtn").onclick = function() { sendBtCommand("enable", ""); };
  el("btScanBtn").onclick = function() { sendBtCommand("scan", "start=" + (btScanningCache ? "0" : "1")); };
  el("btSettingsBtn").onclick = function() { sendBtCommand("settings", ""); };

  /* Wire Audio Output Target Toggles */
  if (el("audioTargetBrowserBtn")) {
    el("audioTargetBrowserBtn").onclick = function() { setAudioPlaybackTarget("browser"); };
  }
  if (el("audioTargetHostBtn")) {
    el("audioTargetHostBtn").onclick = function() { setAudioPlaybackTarget("host"); };
  }
  if (el("ctrlAudioTargetBrowserBtn")) {
    el("ctrlAudioTargetBrowserBtn").onclick = function() { setAudioPlaybackTarget("browser"); };
  }
  if (el("ctrlAudioTargetHostBtn")) {
    el("ctrlAudioTargetHostBtn").onclick = function() { setAudioPlaybackTarget("host"); };
  }
  if (el("viewerPlayOnHostBtn")) {
    el("viewerPlayOnHostBtn").onclick = function() {
      var p = activeViewerPath;
      var n = activeViewerName;
      closeViewer();
      if (p) { playHostTrack(p, n); }
    };
  }
  if (el("pinCurrentFolderBtn")) {
    el("pinCurrentFolderBtn").onclick = function() {
      toggleFavFolder(currentPath || "/");
    };
  }
  if (el("audioSleepSelect")) {
    el("audioSleepSelect").onchange = function() {
      applySleepTimerMinutes(this.value);
    };
  }
  if (el("volProfileMuteBtn")) { el("volProfileMuteBtn").onclick = function() { applyVolumeProfile("mute"); }; }
  if (el("volProfileNightBtn")) { el("volProfileNightBtn").onclick = function() { applyVolumeProfile("night"); }; }
  if (el("volProfileNormalBtn")) { el("volProfileNormalBtn").onclick = function() { applyVolumeProfile("normal"); }; }
  if (el("volProfileLoudBtn")) { el("volProfileLoudBtn").onclick = function() { applyVolumeProfile("loud"); }; }
  if (el("miniPrevBtn")) {
    el("miniPrevBtn").onclick = function() {
      if (uiAudioActive && audioPlaybackTarget === "browser") { stepUiAudio(-1, false); }
      else { sendAudioCommand("prev", "", "Previous track"); }
    };
  }
  if (el("miniToggleBtn")) {
    el("miniToggleBtn").onclick = function() {
      if (uiAudioActive && audioPlaybackTarget === "browser") {
        var aud = el("persistentAudioEl");
        if (aud) {
          try { if (aud.paused) { aud.play(); } else { aud.pause(); } } catch (e) {}
          updateMiniPlayerUi();
        }
      } else {
        sendAudioCommand("toggle", "dir=" + encodeURIComponent(currentPath), "");
      }
    };
  }
  if (el("miniNextBtn")) {
    el("miniNextBtn").onclick = function() {
      if (uiAudioActive && audioPlaybackTarget === "browser") { stepUiAudio(1, false); }
      else { sendAudioCommand("next", "", "Next track"); }
    };
  }
  if (el("miniShuffleBtn")) {
    el("miniShuffleBtn").onclick = function() {
      if (uiAudioActive && audioPlaybackTarget === "browser") {
        uiAudioShuffle = !uiAudioShuffle;
        updateMiniPlayerUi();
      } else {
        sendAudioCommand("shuffle", "", "");
      }
    };
  }
  if (el("miniRepeatBtn")) {
    el("miniRepeatBtn").onclick = function() {
      if (uiAudioActive && audioPlaybackTarget === "browser") {
        uiAudioRepeat = (uiAudioRepeat === "off") ? "all" : ((uiAudioRepeat === "all") ? "one" : "off");
        updateMiniPlayerUi();
      } else {
        sendAudioCommand("repeat", "", "");
      }
    };
  }
  if (el("miniHandoffBtn")) {
    el("miniHandoffBtn").onclick = function() { handoffAudioPlayback(); };
  }
  if (el("miniCloseBtn")) {
    el("miniCloseBtn").onclick = function() {
      if (uiAudioActive && audioPlaybackTarget === "browser") { stopUiAudio(); }
      else { sendAudioCommand("stop", "", ""); }
    };
  }
  if (el("miniProgTrack")) {
    el("miniProgTrack").onclick = function(ev) {
      ev = ev || window.event;
      var rect = el("miniProgTrack").getBoundingClientRect();
      var x = (ev.clientX || 0) - rect.left;
      var ratio = rect.width > 0 ? Math.max(0, Math.min(1, x / rect.width)) : 0;
      if (uiAudioActive && audioPlaybackTarget === "browser") {
        var aud = el("persistentAudioEl");
        if (aud && aud.duration && !isNaN(aud.duration)) {
          try { aud.currentTime = ratio * aud.duration; } catch (e) {}
          updateMiniPlayerUi();
        }
      } else if (lastHostAudioStatus && lastHostAudioStatus.durationMs > 0) {
        sendAudioCommand("seek", "ms=" + Math.round(ratio * lastHostAudioStatus.durationMs), "");
      }
    };
  }
  if (el("viewerStartOverBtn")) {
    el("viewerStartOverBtn").onclick = function() {
      var vid = el("activeVideoEl");
      if (activeViewerPath) { clearResumeEntry(activeViewerPath); }
      if (vid) { try { vid.currentTime = 0; vid.play(); } catch (e) {} }
      el("viewerStartOverBtn").style.display = "none";
      setStatus("Restarted from beginning.");
    };
  }
  if (el("viewerSlideshowBtn")) {
    el("viewerSlideshowBtn").onclick = function() {
      slideshowActive = !slideshowActive;
      updateSlideshowUi();
      if (slideshowActive) { scheduleNextSlide(); }
      else if (slideshowTimer) { window.clearTimeout(slideshowTimer); slideshowTimer = null; }
    };
  }
  if (el("viewerSlideIntervalSelect")) {
    el("viewerSlideIntervalSelect").onchange = function() {
      var sec = parseInt(this.value || "5", 10);
      if (sec === 3 || sec === 5 || sec === 8 || sec === 12) {
        slideshowIntervalSec = sec;
        try { if (window.localStorage) { window.localStorage.setItem("lanbox_slide_sec", String(sec)); } } catch (e) {}
        if (slideshowActive) { scheduleNextSlide(); }
      }
    };
  }
  if (el("viewerSlideLoopBtn")) {
    el("viewerSlideLoopBtn").onclick = function() {
      slideshowLoop = !slideshowLoop;
      try { if (window.localStorage) { window.localStorage.setItem("lanbox_slide_loop", slideshowLoop ? "1" : "0"); } } catch (e) {}
      updateSlideshowUi();
    };
  }
  if (document.addEventListener) {
    document.addEventListener("input", function(ev) {
      ev = ev || window.event;
      var t = ev.target || ev.srcElement;
      if (t && t.getAttribute && t.getAttribute("data-reply-draft-key")) {
        var dk = t.getAttribute("data-reply-draft-key");
        if (t.value) { alertsReplyDrafts[dk] = t.value; }
        else { delete alertsReplyDrafts[dk]; }
      }
    }, true);
    document.addEventListener("blur", function(ev) {
      ev = ev || window.event;
      var t = ev.target || ev.srcElement;
      if (t && t.getAttribute && t.getAttribute("data-reply-draft-key")) {
        var dk = t.getAttribute("data-reply-draft-key");
        if (t.value) { alertsReplyDrafts[dk] = t.value; }
        else { delete alertsReplyDrafts[dk]; }
        window.setTimeout(function() {
          if (!isAlertsReplyFocused() && pendingAlertsData) {
            renderNotifications(pendingAlertsData);
          }
        }, 180);
      }
    }, true);
  }
  window.onbeforeunload = function() {
    var vid = el("activeVideoEl");
    if (vid && activeViewerPath) { saveResumeEntry(activeViewerPath, vid.currentTime || 0, vid.duration || 0, true); }
    var aud = el("persistentAudioEl");
    if (aud && uiAudioPath) { saveResumeEntry(uiAudioPath, aud.currentTime || 0, aud.duration || 0, true); }
  };

  /* Wire Audio Remote Controls */
  el("playMusicBtn").onclick = function() {
    sendAudioCommand("play", "dir=" + encodeURIComponent(currentPath), "Host playback started");
  };
  el("audioPrevBtn").onclick = function() {
    sendAudioCommand("prev", "", "Previous track");
  };
  el("audioBackBtn").onclick = function() {
    sendAudioCommand("back", "ms=15000", "");
  };
  el("audioToggleBtn").onclick = function() {
    sendAudioCommand("toggle", "dir=" + encodeURIComponent(currentPath), "");
  };
  el("audioFwdBtn").onclick = function() {
    sendAudioCommand("forward", "ms=15000", "");
  };
  el("audioNextBtn").onclick = function() {
    sendAudioCommand("next", "", "Next track");
  };
  el("audioStopBtn").onclick = function() {
    sendAudioCommand("stop", "", "");
  };
  el("audioVolDownBtn").onclick = function() {
    sendAudioCommand("volume", "delta=-1", "");
  };
  el("audioVolUpBtn").onclick = function() {
    sendAudioCommand("volume", "delta=1", "");
  };
  el("audioShuffleBtn").onclick = function() {
    sendAudioCommand("shuffle", "", "");
  };
  el("audioRepeatBtn").onclick = function() {
    sendAudioCommand("repeat", "", "");
  };
  el("audioQueueToggleBtn").onclick = function() {
    queueDrawerOpen = !queueDrawerOpen;
    el("audioQueueDrawer").style.display = queueDrawerOpen ? "block" : "none";
    el("audioQueueToggleBtn").className = queueDrawerOpen ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    if (queueDrawerOpen) {
      loadAudioQueue();
    }
  };
  el("audioProgTrack").onclick = function(e) {
    e = e || window.event;
    if (activeAudioDurationMs <= 0) {
      return;
    }
    var trackEl = el("audioProgTrack");
    var rect = trackEl.getBoundingClientRect();
    var clickX = (e.clientX || 0) - rect.left;
    var ratio = rect.width > 0 ? (clickX / rect.width) : 0;
    if (ratio < 0) { ratio = 0; }
    if (ratio > 1) { ratio = 1; }
    var targetMs = Math.round(ratio * activeAudioDurationMs);
    sendAudioCommand("seek", "ms=" + targetMs, "");
  };

  /* Wire Host Device Utilities */
  el("hostToolsToggleBtn").onclick = function() {
    hostToolsOpen = !hostToolsOpen;
    el("hostUtilitiesBody").style.display = hostToolsOpen ? "block" : "none";
    el("hostToolsToggleBtn").innerHTML = hostToolsOpen ? "Hide Tools" : "Show Tools";
  };
  el("telemetryToggleBtn").onclick = function() {
    telemetryOpen = !telemetryOpen;
    el("telemetryCard").style.display = telemetryOpen ? "block" : "none";
    if (telemetryOpen) {
      refreshStats();
    }
  };
  el("screenAwakeBtn").onclick = function() {
    sendHostCommand("POST", "screen", "");
  };
  el("screenAwakeCtrlBtn").onclick = function() {
    sendHostCommand("POST", "screen", "");
  };
  el("mediaVolDownBtn").onclick = function() { sendHostCommand("POST", "volumes", "stream=media&delta=-1"); };
  el("mediaVolUpBtn").onclick = function() { sendHostCommand("POST", "volumes", "stream=media&delta=1"); };
  el("ringVolDownBtn").onclick = function() { sendHostCommand("POST", "volumes", "stream=ring&delta=-1"); };
  el("ringVolUpBtn").onclick = function() { sendHostCommand("POST", "volumes", "stream=ring&delta=1"); };
  el("alarmVolDownBtn").onclick = function() { sendHostCommand("POST", "volumes", "stream=alarm&delta=-1"); };
  el("alarmVolUpBtn").onclick = function() { sendHostCommand("POST", "volumes", "stream=alarm&delta=1"); };
  el("ringerNormalBtn").onclick = function() { sendHostCommand("POST", "ringer", "mode=normal"); };
  el("ringerVibrateBtn").onclick = function() { sendHostCommand("POST", "ringer", "mode=vibrate"); };
  el("ringerSilentBtn").onclick = function() { sendHostCommand("POST", "ringer", "mode=silent"); };
  el("sendAlertBtn").onclick = function() {
    var title = el("alertTitleInput").value || "";
    var msg = el("alertMsgInput").value || "";
    sendHostCommand("POST", "alert", "title=" + encodeURIComponent(title) + "&message=" + encodeURIComponent(msg), function(parsed) {
      if (parsed.ok) {
        el("alertMsgInput").value = "";
      }
    });
  };
  el("clearAlertBtn").onclick = function() {
    sendHostCommand("POST", "alert", "clear=1");
  };
  el("torchBtn").onclick = function() {
    sendHostCommand("POST", "torch", "");
  };
  el("ringBtn").onclick = function() {
    sendHostCommand("POST", "ring", "");
  };
  el("vibrateBtn").onclick = function() {
    sendHostCommand("POST", "vibrate", "");
  };
  el("pullClipBtn").onclick = function() {
    sendHostCommand("GET", "clipboard", null, function(parsed) {
      el("clipboardInput").value = parsed.clipboardText || "";
      setStatus(parsed.clipboardText ? "Pulled clipboard text from host." : (parsed.clipboardNote || "Host clipboard is empty."));
    });
  };
  el("pushClipBtn").onclick = function() {
    var txt = el("clipboardInput").value || "";
    sendHostCommand("POST", "clipboard", "text=" + encodeURIComponent(txt));
  };
  el("ttsSpeakBtn").onclick = function() {
    var txt = el("ttsInput").value || "";
    sendHostCommand("POST", "tts", "text=" + encodeURIComponent(txt));
  };
  el("ttsInput").onkeydown = function(e) {
    e = e || window.event;
    if ((e.keyCode || e.which) === 13) {
      if (e.preventDefault) { e.preventDefault(); }
      sendHostCommand("POST", "tts", "text=" + encodeURIComponent(el("ttsInput").value || ""));
    }
  };
  el("ttsStopBtn").onclick = function() {
    sendHostCommand("POST", "tts", "stop=1");
  };
  el("snapFlashBtn").onclick = function() {
    snapFlashOn = !snapFlashOn;
    el("snapFlashBtn").innerHTML = snapFlashOn ? "Flash: ON" : "Flash: OFF";
    el("snapFlashBtn").className = snapFlashOn ? "btn btn-sm btn-amber" : "btn btn-sm btn-slate";
  };
  el("snapBtn").onclick = function() {
    var lens = el("snapLensSelect").value || "back";
    var body = "dir=" + encodeURIComponent(currentPath) + "&lens=" + encodeURIComponent(lens) + "&flash=" + (snapFlashOn ? "1" : "0");
    setStatus("Capturing snapshot on host...");
    sendHostCommand("POST", "snapshot", body, function(parsed) {
      loadDirectory(currentPath, currentQuery);
      refreshStats();
      if (parsed.lastSnapshotPath && parsed.lastSnapshotName) {
        openViewer(parsed.lastSnapshotPath, parsed.lastSnapshotName);
      }
    });
  };
  el("viewLastSnapBtn").onclick = function() {
    if (lastSnapPath && lastSnapName) {
      openViewer(lastSnapPath, lastSnapName);
    }
  };
  el("viewListBtn").onclick = function() {
    saveViewMode("list");
    renderRows(currentItemsCache);
  };
  el("viewGridBtn").onclick = function() {
    saveViewMode("grid");
    renderRows(currentItemsCache);
  };

  /* Wire File & Explorer Controls */
  el("refreshStatsBtn").onclick = function() {
    refreshStats();
  };
  if (el("lockSessionBtn")) {
    el("lockSessionBtn").onclick = function() {
      xhrRequest("POST", "/api/auth/logout", "", "application/x-www-form-urlencoded", function() {
        window.location.reload();
      }, function() {
        window.location.reload();
      });
    };
  }
  if (el("batchSelectAllBtn")) {
    el("batchSelectAllBtn").onclick = selectAllBatchItems;
  }
  if (el("batchSelectFilesBtn")) {
    el("batchSelectFilesBtn").onclick = selectFilesOnlyBatchItems;
  }
  if (el("batchShareBtn")) {
    el("batchShareBtn").onclick = shareSelectedBatchItem;
  }
  if (el("batchClearBtn")) {
    el("batchClearBtn").onclick = clearBatchSelection;
  }
  if (el("batchCopyBtn")) {
    el("batchCopyBtn").onclick = function() {
      var sel = getSelectedBatchPaths();
      openMoveModal(sel, "Copy " + sel.length + " Selected Item(s)", "copy");
    };
  }
  if (el("batchMoveBtn")) {
    el("batchMoveBtn").onclick = function() {
      var sel = getSelectedBatchPaths();
      openMoveModal(sel, "Move " + sel.length + " Selected Item(s)", "move");
    };
  }
  if (el("batchZipBtn")) {
    el("batchZipBtn").onclick = submitBatchZip;
  }
  if (el("batchDeleteBtn")) {
    el("batchDeleteBtn").onclick = performBatchDelete;
  }
  if (el("refreshDrivesBtn")) {
    el("refreshDrivesBtn").onclick = function() {
      setStatus("Refreshing storage drives...");
      loadDrives(function() { setStatus("Storage drives refreshed."); });
    };
  }
  if (el("moveCancelBtn")) {
    el("moveCancelBtn").onclick = closeMoveModal;
  }
  if (el("moveConfirmBtn")) {
    el("moveConfirmBtn").onclick = submitMove;
  }
  if (el("movePickerMkdirBtn")) {
    el("movePickerMkdirBtn").onclick = createPickerFolder;
  }
  if (el("movePickerUpBtn")) {
    el("movePickerUpBtn").onclick = function() {
      if (!pickerPath || pickerPath === "/") { return; }
      var idx = pickerPath.lastIndexOf("/");
      var parent = idx > 0 ? pickerPath.substring(0, idx) : "/";
      loadMovePickerDirs(pickerDriveId, parent);
    };
  }
  if (el("moveDestDriveSelect")) {
    el("moveDestDriveSelect").onchange = function() {
      loadMovePickerDirs(el("moveDestDriveSelect").value || "internal", "/");
    };
  }
  if (el("batchHeaderChk")) {
    el("batchHeaderChk").onclick = function() {
      if (el("batchHeaderChk").checked) {
        selectAllBatchItems();
      } else {
        clearBatchSelection();
      }
    };
  }
  el("searchBtn").onclick = function() {
    loadDirectory(currentPath, el("searchInput").value);
  };
  el("searchInput").onkeydown = function(e) {
    e = e || window.event;
    if ((e.keyCode || e.which) === 13) {
      if (e.preventDefault) { e.preventDefault(); }
      loadDirectory(currentPath, el("searchInput").value);
    }
  };
  el("resetBtn").onclick = function() {
    el("searchInput").value = "";
    browseFilterMode = "all";
    browseRecursiveSearch = false;
    loadDirectory(currentPath, "");
  };
  if (el("bfRecursiveBtn")) {
    el("bfRecursiveBtn").onclick = function() {
      browseRecursiveSearch = !browseRecursiveSearch;
      updateBrowseFilterButtons();
      if (el("searchInput") && el("searchInput").value) {
        loadDirectory(currentPath, el("searchInput").value);
      }
    };
  }
  if (el("shareCancelBtn")) {
    el("shareCancelBtn").onclick = closeShareModal;
  }
  if (el("shareCreateBtn")) {
    el("shareCreateBtn").onclick = createShareLinkAction;
  }
  if (el("shareCopyBtn")) {
    el("shareCopyBtn").onclick = function() {
      var inp = el("shareResultUrl");
      if (!inp) { return; }
      inp.focus();
      inp.select();
      try { document.execCommand("copy"); setStatus("Share link copied to clipboard."); } catch (e) {}
    };
  }
  el("newFolderBtn").onclick = function() {
    createFolderAction();
  };
  el("newFolderInput").onkeydown = function(e) {
    e = e || window.event;
    if ((e.keyCode || e.which) === 13) {
      if (e.preventDefault) { e.preventDefault(); }
      createFolderAction();
    }
  };
  if (el("newTextFileBtn")) {
    el("newTextFileBtn").onclick = function() {
      openNewTextFileEditor();
    };
  }
  if (el("viewerEditBtn")) {
    el("viewerEditBtn").onclick = function() {
      var p = activeViewerPath;
      var n = activeViewerName;
      if (!p) { return; }
      closeViewer();
      openTextFileEditor(p, n);
    };
  }
  if (el("textEditorSaveBtn")) {
    el("textEditorSaveBtn").onclick = saveTextEditorFile;
  }
  if (el("textEditorCloseBtn")) {
    el("textEditorCloseBtn").onclick = closeTextEditor;
  }
  if (el("textEditorHlToggleBtn")) {
    el("textEditorHlToggleBtn").onclick = function() {
      textEditorHighlightOn = !textEditorHighlightOn;
      renderTextEditorVisuals();
    };
  }
  if (el("textEditorWrapToggleBtn")) {
    el("textEditorWrapToggleBtn").onclick = function() {
      textEditorWrapOn = !textEditorWrapOn;
      renderTextEditorVisuals();
    };
  }
  if (el("textEditorFindToggleBtn")) {
    el("textEditorFindToggleBtn").onclick = function() {
      toggleTextEditorFind();
    };
  }
  if (el("textEditorFindNextBtn")) {
    el("textEditorFindNextBtn").onclick = findNextInTextEditor;
  }
  if (el("textEditorReplaceOneBtn")) {
    el("textEditorReplaceOneBtn").onclick = replaceNextInTextEditor;
  }
  if (el("textEditorReplaceAllBtn")) {
    el("textEditorReplaceAllBtn").onclick = replaceAllInTextEditor;
  }
  if (el("textEditorTextarea")) {
    var edArea = el("textEditorTextarea");
    edArea.onscroll = syncTextEditorScroll;
    edArea.oninput = function() {
      setTextEditorDirty(edArea.value !== textEditorInitialContent);
      updateTextEditorStats();
    };
    edArea.onkeydown = function(e) {
      e = e || window.event;
      var code = e.keyCode || e.which;
      if ((e.ctrlKey || e.metaKey) && (code === 83)) {
        if (e.preventDefault) { e.preventDefault(); }
        saveTextEditorFile();
        return false;
      }
      if ((e.ctrlKey || e.metaKey) && (code === 70)) {
        if (e.preventDefault) { e.preventDefault(); }
        toggleTextEditorFind(true);
        return false;
      }
      if (code === 9) {
        if (e.preventDefault) { e.preventDefault(); }
        var start = edArea.selectionStart;
        var end = edArea.selectionEnd;
        if (typeof start === "number" && typeof end === "number") {
          var v = edArea.value;
          edArea.value = v.substring(0, start) + "  " + v.substring(end);
          edArea.selectionStart = edArea.selectionEnd = start + 2;
          setTextEditorDirty(edArea.value !== textEditorInitialContent);
          updateTextEditorStats();
        }
        return false;
      }
    };
  }
  if (el("textEditorNameInput")) {
    el("textEditorNameInput").oninput = function() {
      if (textEditorMode === "create") {
        setTextEditorDirty(true);
      }
      renderTextEditorVisuals();
    };
  }
  el("uploadForm").onsubmit = handleUpload;
  (function initUploadDragDrop() {
    var card = el("uploadFormCard");
    if (!card || !card.querySelector) { return; }
    var well = card.querySelector(".upload-well");
    card.ondragover = function(e) {
      if (e && e.preventDefault) { e.preventDefault(); }
      if (well) { well.className = "upload-well drag-over"; }
      return false;
    };
    card.ondragleave = function() {
      if (well) { well.className = "upload-well"; }
    };
    card.ondrop = function(e) {
      if (e && e.preventDefault) { e.preventDefault(); }
      if (well) { well.className = "upload-well"; }
      var dt = e && e.dataTransfer;
      if (dt && dt.files && dt.files.length > 0) {
        uploadSelectedFiles(dt.files);
      }
      return false;
    };
  })();
  el("toggleZoomBtn").onclick = function() {
    var img = el("activeImgEl");
    var btn = el("toggleZoomBtn");
    if (!img) {
      return;
    }
    if (img.className.indexOf("zoomed") !== -1) {
      img.className = "viewer-img";
      btn.innerHTML = "Full Size";
    } else {
      img.className = "viewer-img zoomed";
      btn.innerHTML = "Fit Screen";
    }
  };
  el("addSubtitleBtn").onclick = function() {
    subPickerOpen = !subPickerOpen;
    el("subtitlePickerBox").style.display = subPickerOpen ? "block" : "none";
    el("addSubtitleBtn").className = subPickerOpen ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
  };
  el("viewerMaxBtn").onclick = function() {
    viewerMaximized = !viewerMaximized;
    applyViewerMaximizeState();
  };
  if (el("viewerPrevBtn")) {
    el("viewerPrevBtn").onclick = function() { stepViewer(-1); };
  }
  if (el("viewerNextBtn")) {
    el("viewerNextBtn").onclick = function() { stepViewer(1); };
  }
  if (el("viewerAutoPlayBtn")) {
    el("viewerAutoPlayBtn").onclick = function() {
      viewerAutoPlay = !viewerAutoPlay;
      try {
        if (window.localStorage) {
          window.localStorage.setItem("lanbox_autoplay", viewerAutoPlay ? "1" : "0");
        }
      } catch (e) {}
      updateViewerNavUi(getMediaKind(activeViewerName));
    };
  }
  el("clearSubtitleBtn").onclick = function() {
    activeSubCues = [];
    activeSubName = "";
    el("subLocalFileInput").value = "";
    updateSubtitleControlsUi();
    updateSubtitleOverlay();
  };
  el("subLocalFileInput").onchange = function() {
    var fInput = el("subLocalFileInput");
    if (!fInput.files || fInput.files.length === 0) { return; }
    var file = fInput.files[0];
    if (!window.FileReader) {
      setStatus("This browser cannot read local subtitle files directly; upload it to the host folder first.");
      return;
    }
    var reader = new FileReader();
    reader.onload = function(ev) {
      var res = ev && ev.target ? ev.target.result : "";
      applyParsedSubtitles(file.name || "Local subtitle", res || "");
      subPickerOpen = false;
      el("subtitlePickerBox").style.display = "none";
      el("addSubtitleBtn").className = "btn btn-sm btn-slate";
      setStatus("Loaded subtitle: " + (file.name || "Local file"));
    };
    reader.readAsText(file);
  };
  el("viewerDeleteBtn").onclick = function() {
    performDelete(activeViewerPath, activeViewerName, true);
  };
  el("viewerCloseBtn").onclick = function() {
    closeViewer();
  };
  document.onclick = function(e) {
    e = e || window.event;
    var node = e.target || e.srcElement;
    while (node && node !== document) {
      if (node.tagName === "A" && node.getAttribute && !hostProUnlocked) {
        var linkHref = node.getAttribute("href") || "";
        if (linkHref.indexOf("/download") === 0 || linkHref.indexOf("/preview") === 0 || linkHref.indexOf("/stream") === 0) {
          if (e.preventDefault) { e.preventDefault(); }
          notifyWebProRequired("Downloads & Streaming");
          return;
        }
      }
      if (node.getAttribute) {
        var batchPath = node.getAttribute("data-batch-path");
        if (batchPath) {
          toggleBatchPath(batchPath, !!node.checked);
          return;
        }
        if (node.getAttribute("data-batch-wrap") === "1") {
          var innerChks = node.getElementsByTagName("input");
          if (innerChks && innerChks.length > 0) {
            innerChks[0].checked = !innerChks[0].checked;
            toggleBatchPath(innerChks[0].getAttribute("data-batch-path"), !!innerChks[0].checked);
          }
          if (e.preventDefault) { e.preventDefault(); }
          return;
        }
        var subPath = node.getAttribute("data-sub-path");
        if (subPath) {
          var subName = node.getAttribute("data-sub-name") || subPath;
          loadHostSubtitleFile(subPath, subName);
          subPickerOpen = false;
          el("subtitlePickerBox").style.display = "none";
          el("addSubtitleBtn").className = "btn btn-sm btn-slate";
          return;
        }
        var dirAction = node.getAttribute("data-dir-action");
        if (dirAction === "retry") {
          loadDirectory(currentPath, currentQuery);
          return;
        }
        if (dirAction === "clear-search") {
          if (el("searchInput")) { el("searchInput").value = ""; }
          loadDirectory(currentPath, "");
          return;
        }
        var navTarget = node.getAttribute("data-nav");
        if (navTarget) {
          if (e.preventDefault) { e.preventDefault(); }
          switchTab("files");
          loadDirectory(navTarget, "");
          return;
        }
        var qIdx = node.getAttribute("data-queue-idx");
        if (qIdx !== null && qIdx !== undefined && qIdx !== "") {
          sendAudioCommand("select", "index=" + encodeURIComponent(qIdx), "Switched track");
          return;
        }
        if (node.getAttribute("data-fav-toggle") === "1") {
          toggleFavFolder(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        if (node.getAttribute("data-audio-play") === "1") {
          playAudioByTarget(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        if (node.getAttribute("data-host-play") === "1") {
          playHostTrack(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        if (node.getAttribute("data-open") === "1") {
          openViewer(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        if (node.getAttribute("data-edit") === "1") {
          openTextFileEditor(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        var drivePick = node.getAttribute("data-drive-id");
        if (drivePick) {
          selectDrive(drivePick);
          return;
        }
        var pickerDir = node.getAttribute("data-picker-dir");
        if (pickerDir) {
          loadMovePickerDirs(pickerDriveId, pickerDir);
          return;
        }
        var aiQuick = node.getAttribute("data-ai-quick");
        if (aiQuick) {
          switchAiSubTab("actions");
          sendAiCommand(aiQuick);
          return;
        }
        var bFilter = node.getAttribute("data-browse-filter");
        if (bFilter) {
          browseFilterMode = bFilter;
          loadDirectory(currentPath, el("searchInput") ? el("searchInput").value : "");
          return;
        }
        if (node.getAttribute("data-share") === "1") {
          openShareModal(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        var revokeToken = node.getAttribute("data-share-revoke");
        if (revokeToken) {
          xhrRequest("POST", "/api/shares/revoke", "token=" + encodeURIComponent(revokeToken), "application/x-www-form-urlencoded", function() {
            loadActiveShares();
          }, function() {});
          return;
        }
        if (node.getAttribute("data-copy") === "1") {
          var cpPath = node.getAttribute("data-path");
          var cpName = node.getAttribute("data-name") || cpPath;
          openMoveModal([cpPath], 'Copy "' + cpName + '"', "copy");
          return;
        }
        if (node.getAttribute("data-move") === "1") {
          var mvPath = node.getAttribute("data-path");
          var mvName = node.getAttribute("data-name") || mvPath;
          openMoveModal([mvPath], 'Move "' + mvName + '"', "move");
          return;
        }
        if (node.getAttribute("data-rename") === "1") {
          performRename(node.getAttribute("data-path"), node.getAttribute("data-name"));
          return;
        }
        var simPick = node.getAttribute("data-sim-id");
        if (simPick) {
          selectedSimIdCache = simPick;
          sendPhoneCommand("POST", "sim", "simId=" + encodeURIComponent(simPick));
          return;
        }
        var kpChar = node.getAttribute("data-kp");
        if (kpChar) {
          el("phoneDialInput").value = (el("phoneDialInput").value || "") + kpChar;
          return;
        }
        var dialNum = node.getAttribute("data-dial-num");
        if (dialNum) {
          dialHostPhoneNumber(dialNum);
          return;
        }
        var delContactId = node.getAttribute("data-del-contact");
        if (delContactId) {
          sendPhoneCommand("POST", "contacts/delete", "id=" + encodeURIComponent(delContactId));
          return;
        }
        var callFilterPick = node.getAttribute("data-call-filter");
        if (callFilterPick) {
          activeCallLogFilter = callFilterPick;
          loadTodayCallLogs();
          return;
        }
        var toggleMetaKey = node.getAttribute("data-toggle-meta");
        if (toggleMetaKey) {
          alertsExpandedKeys[toggleMetaKey] = !alertsExpandedKeys[toggleMetaKey];
          pollNotifications();
          return;
        }
        var dismissKey = node.getAttribute("data-dismiss-key");
        if (dismissKey) {
          dismissRemoteNotification(dismissKey);
          return;
        }
        var actKey = node.getAttribute("data-notif-action-key");
        if (actKey) {
          var actIdx = parseInt(node.getAttribute("data-notif-action-idx") || "0", 10);
          triggerNotificationAction(actKey, actIdx, null);
          return;
        }
        var replyKey = node.getAttribute("data-notif-reply-key");
        if (replyKey) {
          var replyIdx = parseInt(node.getAttribute("data-notif-reply-idx") || "0", 10);
          var replyInputId = node.getAttribute("data-notif-reply-input");
          var replyInput = replyInputId ? el(replyInputId) : null;
          var replyTxt = replyInput ? replyInput.value : "";
          triggerNotificationAction(replyKey, replyIdx, replyTxt);
          return;
        }
        var launchPkg = node.getAttribute("data-launch-pkg");
        if (launchPkg) {
          launchHostApp(launchPkg);
          return;
        }
        var btAddr = node.getAttribute("data-bt-addr");
        if (btAddr) {
          sendBtCommand("connect", "address=" + encodeURIComponent(btAddr));
          return;
        }
        if (node.getAttribute("data-del") === "1") {
          performDelete(node.getAttribute("data-path"), node.getAttribute("data-name"), false);
          return;
        }
      }
      node = node.parentNode;
    }
  };
  /* Initial render */
  applyGuestModeUi();
  updateAudioTargetUi();
  switchTab(activeTab);
  renderBreadcrumbs(currentPath);
  if (initialItems && initialItems.length > 0) {
    renderRows(initialItems);
  } else {
    loadDirectory(currentPath, "");
  }
  refreshStats();
  loadDrives();
  if (!isGuestRole && hostProUnlocked) {
    pollAudioStatus();
    pollHostStatus();
    pollPhoneStatus();
    pollBtStatus();
    pollNotifications();
    pollAdminStatus();
    pollDiagnostics();
  }
  if (!isGuestRole && hostProUnlocked) {
    window.setInterval(pollAudioStatus, 1500);
    window.setInterval(pollHostStatus, 3000);
  }
  window.setInterval(refreshStats, 5000);
  window.setInterval(updateSleepTimerDisplay, 1000);
  window.setInterval(function() {
    if (!isGuestRole && hostProUnlocked && activeTab === "overview") {
      pollAdminStatus();
    }
    if (activeTab === "files" || (!isGuestRole && hostProUnlocked && activeTab === "diagnostics")) {
      loadDrives();
    }
    if (!isGuestRole && hostProUnlocked && (activeTab === "phonebt" || btScanningCache)) {
      pollPhoneStatus();
      pollBtStatus();
    }
    if (!isGuestRole && hostProUnlocked && activeTab === "alerts") {
      pollNotifications();
    }
    if (!isGuestRole && hostProUnlocked && activeTab === "diagnostics") {
      pollDiagnostics();
    }
  }, 3000);
${ChessWebUiModule.JS}
${WhatsAppWebUiModule.JS}
})();
</script>
</body>
</html>
""".trimIndent()
  }

  private fun normalizePath(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed == "/") return "/"
    val withLead = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    return withLead.trimEnd('/').ifEmpty { "/" }
  }

  private fun escapeJs(value: String): String {
    return value
      .replace("\\", "\\\\")
      .replace("'", "\\'")
      .replace("\"", "\\\"")
      .replace("\r", "\\r")
      .replace("\n", "\\n")
  }

  private fun sanitizeJsonForScript(json: String): String {
    return json
      .replace("\\", "\\\\")
      .replace("'", "\\'")
      .replace("\r", "\\r")
      .replace("\n", "\\n")
      .replace("</", "<\\/")
  }

  private fun escapeHtml(value: String): String {
    return value
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&#39;")
  }
}
