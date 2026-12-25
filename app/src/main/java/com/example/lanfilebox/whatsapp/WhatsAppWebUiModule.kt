package com.example.lanfilebox.whatsapp

/**
 * Full-screen W-MD (WhatsApp Management Dashboard) UI module embedded into
 * LAN FileBox's Web UI.
 *
 * Strictly uses CSS2 table layouts + pure ES5 JavaScript (no flexbox, grid,
 * CSS custom properties, let/const, arrow functions, or template literals)
 * so it renders cleanly on legacy iPad 2 Safari as well as modern browsers.
 *
 * Exact color scheme matching the supplied W-MD reference screenshots:
 * - Dark slate sidebar: #0F172A (border #1E293B, status card #1E293B)
 * - WhatsApp emerald green: #22C55E (hover/dark #16A34A, soft tint #DCFCE7 / #ECFDF5)
 * - Crisp light canvas: #F8FAFC (white cards #FFFFFF, border #E2E8F0)
 * - Charcoal ink: #0F172A (muted #64748B, sidebar muted #94A3B8)
 */
object WhatsAppWebUiModule {

  const val CSS: String = """
  /* Full-Screen W-MD WhatsApp Mode (Strict CSS2 Tables for iPad 2 Safari) */
  #waFullscreenOverlay {
    display: none;
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 9500;
    background-color: #f8fafc;
    color: #0f172a;
    overflow: hidden;
    font-family: -apple-system, "Helvetica Neue", Helvetica, Arial, sans-serif;
  }
  .wmd-shell {
    display: table;
    width: 100%;
    height: 100%;
    table-layout: fixed;
    border-collapse: collapse;
  }
  .wmd-sidebar {
    display: table-cell;
    width: 220px;
    vertical-align: top;
    background-color: #0f172a;
    color: #f1f5f9;
    border-right: 1px solid #1e293b;
    padding: 14px 10px;
  }
  .wmd-sidebar.wmd-collapsed {
    width: 62px;
    padding: 14px 6px;
  }
  .wmd-brand-tbl {
    display: table;
    width: 100%;
    margin-bottom: 18px;
    border-bottom: 1px solid #1e293b;
    padding-bottom: 12px;
  }
  .wmd-brand-logo-cell {
    display: table-cell;
    width: 44px;
    vertical-align: middle;
  }
  .wmd-logo-box {
    display: inline-block;
    width: 38px;
    height: 38px;
    line-height: 38px;
    text-align: center;
    background-color: #22c55e;
    border-radius: 10px;
    color: #ffffff;
    font-weight: bold;
    font-size: 18px;
  }
  .wmd-brand-text {
    display: table-cell;
    vertical-align: middle;
    padding-left: 8px;
  }
  .wmd-brand-name {
    font-size: 15px;
    font-weight: bold;
    color: #ffffff;
    line-height: 18px;
  }
  .wmd-brand-sub {
    font-size: 11px;
    color: #94a3b8;
    line-height: 14px;
  }
  .wmd-collapsed .wmd-brand-text,
  .wmd-collapsed .wmd-nav-label,
  .wmd-collapsed .wmd-conn-text,
  .wmd-collapsed .wmd-exit-label {
    display: none;
  }
  .wmd-nav-btn {
    display: block;
    width: 100%;
    text-align: left;
    background-color: transparent;
    color: #94a3b8;
    border: 0;
    border-radius: 10px;
    padding: 10px 12px;
    margin-bottom: 4px;
    font-size: 14px;
    font-weight: bold;
    cursor: pointer;
    white-space: nowrap;
    overflow: hidden;
  }
  .wmd-nav-btn:hover {
    background-color: #1e293b;
    color: #f8fafc;
  }
  .wmd-nav-btn.wmd-active {
    background-color: #22c55e;
    color: #ffffff;
  }
  .wmd-nav-ico {
    display: inline-block;
    width: 22px;
    text-align: center;
    margin-right: 8px;
    font-size: 14px;
  }
  .wmd-collapsed .wmd-nav-btn {
    text-align: center;
    padding: 10px 4px;
  }
  .wmd-collapsed .wmd-nav-ico {
    margin-right: 0;
  }
  .wmd-conn-card {
    background-color: #1e293b;
    border: 1px solid #334155;
    border-radius: 10px;
    padding: 10px;
    margin-top: 16px;
  }
  .wmd-dot {
    display: inline-block;
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background-color: #64748b;
    margin-right: 6px;
    vertical-align: middle;
  }
  .wmd-dot-on { background-color: #22c55e; }
  .wmd-dot-warn { background-color: #f59e0b; }
  .wmd-conn-title {
    font-size: 12px;
    font-weight: bold;
    color: #f8fafc;
  }
  .wmd-conn-sub {
    font-size: 11px;
    color: #94a3b8;
    margin-top: 2px;
    word-break: break-all;
  }
  .wmd-exit-btn {
    display: block;
    width: 100%;
    margin-top: 10px;
    padding: 9px 10px;
    background-color: #1e293b;
    color: #e2e8f0;
    border: 1px solid #334155;
    border-radius: 10px;
    font-size: 12px;
    font-weight: bold;
    cursor: pointer;
    text-align: center;
  }
  .wmd-exit-btn:hover {
    background-color: #334155;
  }
  .wmd-collapse-btn {
    display: block;
    width: 100%;
    margin-top: 6px;
    padding: 6px;
    background: transparent;
    border: 1px solid #1e293b;
    border-radius: 8px;
    color: #94a3b8;
    font-size: 12px;
    cursor: pointer;
  }
  .wmd-main {
    display: table-cell;
    vertical-align: top;
    background-color: #f8fafc;
    color: #0f172a;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    height: 100%;
  }
  .wmd-page {
    padding: 20px 22px;
  }
  .wmd-h1 {
    margin: 0 0 4px 0;
    font-size: 26px;
    font-weight: bold;
    color: #0f172a;
  }
  .wmd-sub {
    margin: 0 0 18px 0;
    font-size: 14px;
    color: #64748b;
  }
  .wmd-runtime-banner {
    background-color: #fffbeb;
    border: 1px solid #fcd34d;
    color: #92400e;
    border-radius: 12px;
    padding: 12px 14px;
    margin-bottom: 16px;
    font-size: 13px;
  }
  .wmd-update-banner {
    background-color: #f0fdf4;
    border: 1px solid #86efac;
    color: #14532d;
    border-radius: 12px;
    padding: 14px;
    margin-bottom: 16px;
    font-size: 13px;
  }
  .wmd-prog-track {
    width: 100%;
    height: 12px;
    background-color: #e2e8f0;
    border-radius: 6px;
    overflow: hidden;
    margin: 10px 0 8px 0;
  }
  .wmd-prog-fill {
    height: 12px;
    width: 0%;
    background-color: #22c55e;
  }
  .wmd-step-tbl {
    width: 100%;
    border-collapse: collapse;
    margin-top: 8px;
  }
  .wmd-step-tbl td {
    padding: 5px 0;
    font-size: 12px;
    border-top: 1px solid #f1f5f9;
  }
  .wmd-step-ok { color: #16a34a; font-weight: bold; text-align: right; }
  .wmd-step-act { color: #d97706; font-weight: bold; text-align: right; }
  .wmd-step-err { color: #dc2626; font-weight: bold; text-align: right; }
  .wmd-step-wait { color: #64748b; text-align: right; }
  .wmd-kpi-grid {
    display: table;
    width: 100%;
    border-collapse: separate;
    border-spacing: 12px;
    margin: -12px -12px 6px -12px;
  }
  .wmd-kpi-row {
    display: table-row;
  }
  .wmd-kpi-cell {
    display: table-cell;
    width: 50%;
    vertical-align: top;
    background-color: #ffffff;
    border: 1px solid #e2e8f0;
    border-radius: 14px;
    padding: 16px;
  }
  .wmd-kpi-tbl {
    display: table;
    width: 100%;
  }
  .wmd-kpi-left {
    display: table-cell;
    vertical-align: top;
  }
  .wmd-kpi-right {
    display: table-cell;
    width: 48px;
    vertical-align: top;
    text-align: right;
  }
  .wmd-kpi-label {
    font-size: 13px;
    color: #64748b;
    margin-bottom: 6px;
  }
  .wmd-kpi-val {
    font-size: 28px;
    font-weight: bold;
    color: #0f172a;
    line-height: 32px;
  }
  .wmd-kpi-foot {
    font-size: 12px;
    color: #16a34a;
    margin-top: 6px;
  }
  .wmd-kpi-foot-muted {
    color: #64748b;
  }
  .wmd-chip-green {
    display: inline-block;
    width: 40px;
    height: 40px;
    line-height: 40px;
    text-align: center;
    background-color: #dcfce7;
    color: #16a34a;
    border-radius: 10px;
    font-size: 18px;
  }
  .wmd-chip-blue {
    display: inline-block;
    width: 40px;
    height: 40px;
    line-height: 40px;
    text-align: center;
    background-color: #dbeafe;
    color: #2563eb;
    border-radius: 10px;
    font-size: 18px;
  }
  .wmd-chip-amber {
    display: inline-block;
    width: 40px;
    height: 40px;
    line-height: 40px;
    text-align: center;
    background-color: #fef3c7;
    color: #d97706;
    border-radius: 10px;
    font-size: 18px;
  }
  .wmd-card {
    background-color: #ffffff;
    border: 1px solid #e2e8f0;
    border-radius: 14px;
    padding: 16px;
    margin-bottom: 14px;
  }
  .wmd-btn {
    display: inline-block;
    padding: 9px 14px;
    font-size: 13px;
    font-weight: bold;
    border-radius: 9px;
    border: 1px solid #e2e8f0;
    background-color: #ffffff;
    color: #0f172a;
    cursor: pointer;
    margin-right: 6px;
    margin-bottom: 4px;
  }
  .wmd-btn-green {
    background-color: #22c55e;
    border-color: #16a34a;
    color: #ffffff;
  }
  .wmd-btn-green:hover {
    background-color: #16a34a;
  }
  .wmd-btn-danger {
    background-color: #ffffff;
    border-color: #fecaca;
    color: #dc2626;
  }
  .wmd-input {
    width: 100%;
    padding: 9px 11px;
    border: 1px solid #e2e8f0;
    border-radius: 10px;
    background-color: #f8fafc;
    color: #0f172a;
    font-size: 13px;
  }
  /* Messages Split Pane */
  .wmd-msg-split {
    display: table;
    width: 100%;
    height: 100%;
    table-layout: fixed;
    border-collapse: collapse;
    background-color: #ffffff;
  }
  .wmd-chat-list-col {
    display: table-cell;
    width: 300px;
    vertical-align: top;
    border-right: 1px solid #e2e8f0;
    background-color: #ffffff;
  }
  .wmd-chat-search-box {
    padding: 12px;
    border-bottom: 1px solid #e2e8f0;
  }
  .wmd-chat-row {
    display: table;
    width: 100%;
    padding: 12px;
    border-bottom: 1px solid #f1f5f9;
    cursor: pointer;
    background-color: #ffffff;
  }
  .wmd-chat-row:hover {
    background-color: #f8fafc;
  }
  .wmd-chat-row.wmd-chat-active {
    background-color: #ecfdf5;
  }
  .wmd-avatar-cell {
    display: table-cell;
    width: 44px;
    vertical-align: middle;
  }
  .wmd-avatar {
    display: inline-block;
    width: 38px;
    height: 38px;
    line-height: 38px;
    text-align: center;
    border-radius: 50%;
    background-color: #dcfce7;
    color: #15803d;
    font-weight: bold;
    font-size: 13px;
  }
  .wmd-chat-meta {
    display: table-cell;
    vertical-align: middle;
    padding-left: 8px;
  }
  .wmd-chat-name {
    font-size: 14px;
    font-weight: bold;
    color: #0f172a;
  }
  .wmd-chat-sub {
    font-size: 12px;
    color: #64748b;
    margin-top: 2px;
  }
  .wmd-thread-col {
    display: table-cell;
    vertical-align: top;
    background-color: #f8fafc;
  }
  .wmd-thread-head {
    display: table;
    width: 100%;
    padding: 12px 16px;
    background-color: #ffffff;
    border-bottom: 1px solid #e2e8f0;
  }
  .wmd-thread-body {
    padding: 16px;
    min-height: 320px;
    max-height: 520px;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
  }
  .wmd-bubble-row {
    margin-bottom: 10px;
    clear: both;
  }
  .wmd-bubble-row-out {
    text-align: right;
  }
  .wmd-bubble {
    display: inline-block;
    max-width: 72%;
    text-align: left;
    padding: 10px 14px;
    border-radius: 14px;
    font-size: 14px;
    line-height: 19px;
    word-wrap: break-word;
  }
  .wmd-bubble-out {
    background-color: #22c55e;
    color: #ffffff;
  }
  .wmd-bubble-in {
    background-color: #ffffff;
    color: #0f172a;
    border: 1px solid #e2e8f0;
  }
  .wmd-bubble-time {
    font-size: 11px;
    margin-top: 4px;
    opacity: 0.85;
  }
  .wmd-composer {
    display: table;
    width: 100%;
    background-color: #ffffff;
    border-top: 1px solid #e2e8f0;
    padding: 10px 12px;
  }
  .wmd-composer-in {
    display: table-cell;
    vertical-align: middle;
    padding-right: 8px;
  }
  .wmd-composer-btn {
    display: table-cell;
    width: 76px;
    vertical-align: middle;
  }
  /* Contacts Table */
  .wmd-table {
    width: 100%;
    border-collapse: collapse;
    background-color: #ffffff;
  }
  .wmd-table th {
    text-align: left;
    font-size: 12px;
    color: #64748b;
    padding: 10px 12px;
    border-bottom: 1px solid #e2e8f0;
    background-color: #f8fafc;
  }
  .wmd-table td {
    padding: 10px 12px;
    border-bottom: 1px solid #f1f5f9;
    font-size: 13px;
    color: #0f172a;
    vertical-align: middle;
  }
  /* Settings Split Menu with Green Left Accent Stripe */
  .wmd-settings-tbl {
    display: table;
    width: 100%;
    border-collapse: separate;
    border-spacing: 14px;
    margin: -14px;
  }
  .wmd-settings-nav {
    display: table-cell;
    width: 220px;
    vertical-align: top;
    background-color: #ffffff;
    border: 1px solid #e2e8f0;
    border-radius: 14px;
    padding: 6px 0;
  }
  .wmd-set-btn {
    display: block;
    width: 100%;
    text-align: left;
    background-color: transparent;
    border: 0;
    border-left: 3px solid transparent;
    padding: 11px 16px;
    font-size: 14px;
    color: #475569;
    cursor: pointer;
  }
  .wmd-set-btn.wmd-set-active {
    background-color: #f0fdf4;
    border-left: 3px solid #22c55e;
    color: #0f172a;
    font-weight: bold;
  }
  .wmd-settings-body {
    display: table-cell;
    vertical-align: top;
  }
  .wmd-status-box {
    background-color: #f8fafc;
    border: 1px solid #e2e8f0;
    border-radius: 12px;
    padding: 14px;
    margin-bottom: 12px;
  }
  .wmd-pair-code {
    display: inline-block;
    font-family: "Courier New", monospace;
    font-size: 24px;
    font-weight: bold;
    letter-spacing: 3px;
    background-color: #dcfce7;
    color: #15803d;
    padding: 10px 16px;
    border-radius: 10px;
    margin-top: 8px;
  }
  """

  const val HTML: String = """
  <!-- Full-Screen W-MD WhatsApp Overlay (Hides normal LAN FileBox UI completely) -->
  <div id="waFullscreenOverlay">
    <div class="wmd-shell">
      <div class="wmd-sidebar" id="wmdSidebar">
        <div class="wmd-brand-tbl">
          <div class="wmd-brand-logo-cell"><span class="wmd-logo-box">&#9993;</span></div>
          <div class="wmd-brand-text">
            <div class="wmd-brand-name">W-MD</div>
            <div class="wmd-brand-sub">Management Dashboard</div>
          </div>
        </div>

        <button type="button" class="wmd-nav-btn wmd-active" id="wmdNavDashboard"><span class="wmd-nav-ico">&#9638;</span><span class="wmd-nav-label">Dashboard</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavMessages"><span class="wmd-nav-ico">&#9993;</span><span class="wmd-nav-label">Messages</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavContacts"><span class="wmd-nav-ico">&#9787;</span><span class="wmd-nav-label">Contacts</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavStatuses"><span class="wmd-nav-ico">&#9673;</span><span class="wmd-nav-label">Statuses</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavSettings"><span class="wmd-nav-ico">&#9881;</span><span class="wmd-nav-label">Settings</span></button>

        <div class="wmd-conn-card">
          <span class="wmd-dot" id="wmdConnDot"></span>
          <span class="wmd-conn-text">
            <span class="wmd-conn-title" id="wmdConnTitle">Checking…</span>
            <div class="wmd-conn-sub" id="wmdConnSub">127.0.0.1 host engine</div>
          </span>
        </div>

        <button type="button" class="wmd-exit-btn" id="wmdExitBtn">&#8592; <span class="wmd-exit-label">Exit to LAN FileBox</span></button>
        <button type="button" class="wmd-collapse-btn" id="wmdCollapseBtn" title="Toggle sidebar">&rsaquo;</button>
      </div>

      <div class="wmd-main">
        <!-- W-MD: DASHBOARD -->
        <div id="wmdPageDashboard" class="wmd-page">
          <h1 class="wmd-h1">Dashboard</h1>
          <p class="wmd-sub">Welcome back! Here's an overview of your local WhatsApp activity.</p>
          <div id="wmdUpdateCard" class="wmd-update-banner" style="display:none;">
            <div style="font-weight:bold;font-size:14px;margin-bottom:4px;">UPDATE AVAILABLE</div>
            <div id="wmdUpdateText" style="margin-bottom:10px;"></div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdUpdateNowBtn">UPDATE NOW</button>
            <button type="button" class="wmd-btn" id="wmdUpdateLaterBtn">LATER</button>
          </div>

          <div id="wmdNotInstalledCard" class="wmd-card" style="display:none;">
            <div id="wmdNotInstalledTitle" style="font-size:16px;font-weight:bold;color:#0f172a;margin-bottom:6px;">WHATSAPP ENGINE NOT INSTALLED</div>
            <div style="font-size:13px;color:#64748b;margin-bottom:10px;">Install the local WhatsApp runtime to enable WhatsApp connectivity on this device.</div>
            <div id="wmdDeviceMetaLine" style="font-size:12px;color:#475569;font-family:monospace;margin-bottom:10px;"></div>
            <div id="wmdInstallErrorBox" class="wmd-runtime-banner" style="display:none;background-color:#fef2f2;border-color:#fca5a5;color:#991b1b;"></div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdInstallStartBtn">INSTALL &amp; START</button>
          </div>

          <div id="wmdProgressCard" class="wmd-card" style="display:none;">
            <table style="width:100%;"><tr>
              <td style="font-size:15px;font-weight:bold;">WHATSAPP ENGINE SETUP</td>
              <td id="wmdProgPctLabel" style="text-align:right;font-family:monospace;font-weight:bold;color:#16a34a;">[ 0% ]</td>
            </tr></table>
            <div id="wmdProgOpLabel" style="font-size:13px;color:#64748b;margin-top:4px;">Preparing…</div>
            <div class="wmd-prog-track"><div class="wmd-prog-fill" id="wmdProgFill"></div></div>
            <div id="wmdProgBytesLabel" style="font-size:11px;color:#64748b;font-family:monospace;"></div>
            <table class="wmd-step-tbl" id="wmdProgStepsTbl"></table>
            <div style="margin-top:10px;">
              <button type="button" class="wmd-btn wmd-btn-danger" id="wmdCancelSetupBtn">Cancel Setup</button>
            </div>
          </div>

          <div id="wmdRuntimeBannerDash" class="wmd-runtime-banner" style="display:none;"></div>

          <div class="wmd-kpi-grid">
            <div class="wmd-kpi-row">
              <div class="wmd-kpi-cell">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Active Chats</div>
                    <div class="wmd-kpi-val" id="wmdKpiChats">0</div>
                    <div class="wmd-kpi-foot">Personal chats only</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-green">&#9993;</span></div>
                </div>
              </div>
              <div class="wmd-kpi-cell">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Total Contacts</div>
                    <div class="wmd-kpi-val" id="wmdKpiContacts">0</div>
                    <div class="wmd-kpi-foot wmd-kpi-foot-muted" id="wmdKpiContactsSub">0 saved in address book</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-blue">&#9787;</span></div>
                </div>
              </div>
            </div>
            <div class="wmd-kpi-row">
              <div class="wmd-kpi-cell">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Statuses (24h)</div>
                    <div class="wmd-kpi-val" id="wmdKpiStatuses">0</div>
                    <div class="wmd-kpi-foot wmd-kpi-foot-muted">Auto-view OFF</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-amber">&#9719;</span></div>
                </div>
              </div>
              <div class="wmd-kpi-cell">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Engine Status</div>
                    <div class="wmd-kpi-val" id="wmdKpiEngine" style="font-size:20px;">Idle</div>
                    <div class="wmd-kpi-foot wmd-kpi-foot-muted" id="wmdKpiPhone">Not linked</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-green">&#9673;</span></div>
                </div>
              </div>
            </div>
          </div>

          <div class="wmd-card" id="wmdQuickActionsCard">
            <div style="font-size:15px;font-weight:bold;margin-bottom:8px;">Engine Console &amp; Quick Actions</div>
            <div id="wmdEngineVersionMeta" style="font-size:12px;color:#64748b;font-family:monospace;margin-bottom:10px;"></div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdDashStartBtn">START WHATSAPP ENGINE</button>
            <button type="button" class="wmd-btn" id="wmdDashStopBtn">STOP ENGINE</button>
            <button type="button" class="wmd-btn" id="wmdDashRestartBtn">RESTART ENGINE</button>
            <button type="button" class="wmd-btn" id="wmdDashHealthBtn">HEALTH</button>
            <button type="button" class="wmd-btn" id="wmdDashRepairBtn">REPAIR</button>
            <button type="button" class="wmd-btn" id="wmdDashUpdatesBtn">CHECK UPDATES</button>
            <button type="button" class="wmd-btn" id="wmdDashPairBtn">Link Device</button>
            <button type="button" class="wmd-btn" id="wmdDashSyncBtn">Sync Contacts</button>
            <button type="button" class="wmd-btn" id="wmdDashRefreshBtn">Refresh</button>
          </div>

          <div class="wmd-card" id="wmdDiagBox" style="display:none;border-color:#fca5a5;background-color:#fef2f2;">
            <div id="wmdDiagTitle" style="font-size:14px;font-weight:bold;color:#991b1b;margin-bottom:6px;">WHATSAPP DIAGNOSTICS</div>
            <div id="wmdDiagSummary" style="font-size:13px;color:#0f172a;margin-bottom:8px;"></div>
            <pre id="wmdDiagText" style="margin:0 0 10px 0;padding:10px;background-color:#ffffff;border:1px solid #e2e8f0;border-radius:8px;font-family:monospace;font-size:11px;white-space:pre-wrap;word-wrap:break-word;max-height:280px;overflow:auto;"></pre>
            <button type="button" class="wmd-btn" id="wmdCopyDiagBtn">COPY DIAGNOSTIC REPORT</button>
          </div>
        </div>

        <!-- W-MD: MESSAGES (SPLIT PANE) -->
        <div id="wmdPageMessages" style="display:none;height:100%;">
          <div class="wmd-msg-split">
            <div class="wmd-chat-list-col">
              <div class="wmd-chat-search-box">
                <input type="text" id="wmdChatSearchInput" class="wmd-input" placeholder="Search contacts...">
              </div>
              <div id="wmdChatListWrap" style="max-height:600px;overflow:auto;-webkit-overflow-scrolling:touch;">
                <div style="padding:18px;font-size:13px;color:#64748b;text-align:center;">No conversations loaded yet.</div>
              </div>
            </div>
            <div class="wmd-thread-col">
              <div class="wmd-thread-head">
                <div class="wmd-avatar-cell"><span class="wmd-avatar" id="wmdThreadAvatar">WA</span></div>
                <div class="wmd-chat-meta">
                  <div class="wmd-chat-name" id="wmdThreadName">Select a conversation</div>
                  <div class="wmd-chat-sub" id="wmdThreadPhone">Personal chats only</div>
                </div>
              </div>
              <div class="wmd-thread-body" id="wmdThreadBody">
                <div style="text-align:center;color:#64748b;font-size:13px;padding:30px;">Select a contact on the left to view real message history from the host engine.</div>
              </div>
              <div class="wmd-composer">
                <div class="wmd-composer-in">
                  <input type="text" id="wmdMsgInput" class="wmd-input" placeholder="Type a message...">
                </div>
                <div class="wmd-composer-btn">
                  <button type="button" class="wmd-btn wmd-btn-green" id="wmdSendMsgBtn" style="width:100%;margin:0;">Send</button>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- W-MD: CONTACTS -->
        <div id="wmdPageContacts" class="wmd-page" style="display:none;">
          <table style="width:100%;margin-bottom:14px;">
            <tr>
              <td>
                <h1 class="wmd-h1">Contacts</h1>
                <p class="wmd-sub" id="wmdContactsCountSub" style="margin-bottom:0;">Personal WhatsApp contacts (0 total)</p>
              </td>
              <td style="text-align:right;vertical-align:top;">
                <button type="button" class="wmd-btn" id="wmdContactsSyncBtn">Sync Contacts</button>
                <button type="button" class="wmd-btn wmd-btn-green" id="wmdCheckNumBtn">Check Number</button>
              </td>
            </tr>
          </table>
          <div class="wmd-card" style="padding:12px;">
            <table style="width:100%;">
              <tr>
                <td><input type="text" id="wmdContactSearchInput" class="wmd-input" placeholder="Search contacts..."></td>
                <td style="width:130px;padding-left:10px;font-size:13px;color:#334155;">
                  <label><input type="checkbox" id="wmdContactsSavedOnly"> Saved only</label>
                </td>
              </tr>
            </table>
          </div>
          <div class="wmd-card" style="padding:0;overflow:hidden;">
            <table class="wmd-table">
              <thead>
                <tr>
                  <th>Contact</th>
                  <th>Phone</th>
                  <th>Status</th>
                  <th style="width:100px;">Action</th>
                </tr>
              </thead>
              <tbody id="wmdContactsBody">
                <tr><td colspan="4" style="text-align:center;color:#64748b;padding:24px;">No contacts yet</td></tr>
              </tbody>
            </table>
          </div>
        </div>

        <!-- W-MD: STATUSES -->
        <div id="wmdPageStatuses" class="wmd-page" style="display:none;">
          <h1 class="wmd-h1">Statuses</h1>
          <p class="wmd-sub">Personal 24-hour status updates (auto-view &amp; auto-download OFF by default).</p>
          <div class="wmd-card">
            <div style="font-size:14px;font-weight:bold;margin-bottom:8px;">Publish Text Status</div>
            <input type="text" id="wmdStatusTextInput" class="wmd-input" placeholder="Good morning..." style="margin-bottom:8px;">
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdPostStatusBtn">Post Status</button>
            <button type="button" class="wmd-btn" id="wmdRefreshStatusBtn">Refresh Feed</button>
          </div>
          <div id="wmdStatusesList">
            <div class="wmd-card" style="text-align:center;color:#64748b;">No active statuses.</div>
          </div>
        </div>

        <!-- W-MD: SETTINGS -->
        <div id="wmdPageSettings" class="wmd-page" style="display:none;">
          <h1 class="wmd-h1">Settings</h1>
          <p class="wmd-sub">Manage your local WhatsApp connection and preferences</p>
          <div class="wmd-settings-tbl">
            <div class="wmd-settings-nav">
              <button type="button" class="wmd-set-btn wmd-set-active" id="wmdSetNavConnection">Connection</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavPrivacy">Privacy</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavStorage">Storage</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavAbout">About</button>
            </div>
            <div class="wmd-settings-body">
              <div id="wmdSetPanelConnection" class="wmd-card">
                <div style="font-size:16px;font-weight:bold;margin-bottom:12px;">Device Connection</div>
                <div class="wmd-status-box">
                  <div style="font-size:15px;font-weight:bold;color:#0f172a;" id="wmdSetConnLabel">Not Connected</div>
                  <div style="font-size:13px;color:#64748b;margin-top:4px;" id="wmdSetConnDesc">Connect your WhatsApp to start messaging.</div>
                </div>
                <div style="margin-bottom:12px;">
                  <button type="button" class="wmd-btn wmd-btn-green" id="wmdSetStartBtn">Start Engine</button>
                  <button type="button" class="wmd-btn" id="wmdSetStopBtn">Stop Engine</button>
                  <button type="button" class="wmd-btn" id="wmdSetQrBtn">Fetch QR Code</button>
                  <button type="button" class="wmd-btn wmd-btn-danger" id="wmdSetLogoutBtn">Log Out</button>
                </div>
                <div id="wmdQrDisplayBox" class="wmd-status-box" style="display:none;"></div>
                <div style="border-top:1px solid #e2e8f0;padding-top:12px;margin-top:8px;">
                  <div style="font-size:13px;font-weight:bold;margin-bottom:4px;">Phone-Number Pairing Code</div>
                  <div style="font-size:12px;color:#64748b;margin-bottom:6px;">Wait a few seconds after starting the engine until status says Waiting for QR/link before tapping Get Code.</div>
                  <table style="width:100%;">
                    <tr>
                      <td><input type="text" id="wmdPairNumberInput" class="wmd-input" placeholder="e.g. 256754851585"></td>
                      <td style="width:140px;padding-left:8px;"><button type="button" class="wmd-btn wmd-btn-green" id="wmdPairRequestBtn" style="width:100%;margin:0;">Get Code</button></td>
                    </tr>
                  </table>
                  <div id="wmdPairCodeBox" style="display:none;"></div>
                </div>
              </div>

              <div id="wmdSetPanelPrivacy" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;margin-bottom:10px;">Privacy &amp; Toolkit Defaults</div>
                <table class="wmd-table">
                  <tr><td>Personal chats only (ignore groups/channels/broadcasts)</td><td><strong style="color:#16a34a;">Enabled</strong></td></tr>
                  <tr><td>Full history synchronization</td><td><strong style="color:#16a34a;">Enabled</strong></td></tr>
                  <tr><td>Auto-download incoming media</td><td><strong style="color:#16a34a;">Enabled</strong></td></tr>
                  <tr><td>View-once auto-save</td><td><strong>Disabled</strong></td></tr>
                  <tr><td>Auto-view statuses</td><td><strong>Disabled</strong></td></tr>
                  <tr><td>Auto-download statuses</td><td><strong>Disabled</strong></td></tr>
                </table>
              </div>

              <div id="wmdSetPanelStorage" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;margin-bottom:10px;">Private Storage</div>
                <div style="font-size:13px;color:#475569;line-height:20px;" id="wmdStorageInfo">Loading storage details…</div>
              </div>

              <div id="wmdSetPanelAbout" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;margin-bottom:10px;">About W-MD in LAN FileBox</div>
                <div style="font-size:13px;color:#475569;line-height:20px;">
                  Powered locally by your embedded <strong>wa-toolkit</strong> engine (<code>@whiskeysockets/baileys@7.0.0-rc14</code>) on <code>127.0.0.1</code>.<br>
                  All API calls are proxied safely through the Android host with the Bearer key sealed in Android Keystore.<br>
                  Created by <strong>Dian Sybex Tech</strong>.
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
  """

  const val JS: String = """
  /* Full-Screen W-MD WhatsApp Controller (Strict ES5 for iPad 2 Safari) */
  var wmdActiveChatJid = "";
  var wmdLastSeq = 0;
  var wmdPollTimer = null;
  var wmdOpen = false;
  var wmdChatsCache = [];
  var wmdHiddenNodes = [];

  function escapeAttr(str) {
    return escapeHtml(str).replace(/'/g, "&#39;");
  }

  function wmdInitials(name) {
    var s = String(name || "WA").replace(/^\s+|\s+$/g, "");
    if (!s) { return "WA"; }
    var parts = s.split(/\s+/);
    if (parts.length >= 2) {
      return (parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
    }
    return s.substring(0, 2).toUpperCase();
  }

  function wmdSetNav(page) {
    var pages = ["dashboard", "messages", "contacts", "statuses", "settings"];
    var ids = {
      dashboard: ["wmdPageDashboard", "wmdNavDashboard"],
      messages: ["wmdPageMessages", "wmdNavMessages"],
      contacts: ["wmdPageContacts", "wmdNavContacts"],
      statuses: ["wmdPageStatuses", "wmdNavStatuses"],
      settings: ["wmdPageSettings", "wmdNavSettings"]
    };
    var i;
    for (i = 0; i < pages.length; i++) {
      var k = pages[i];
      var pEl = el(ids[k][0]);
      var bEl = el(ids[k][1]);
      if (pEl) { pEl.style.display = (k === page) ? "block" : "none"; }
      if (bEl) { bEl.className = (k === page) ? "wmd-nav-btn wmd-active" : "wmd-nav-btn"; }
    }
    if (page === "dashboard") { wmdLoadInfo(); }
    else if (page === "messages") { wmdLoadChats(); }
    else if (page === "contacts") { wmdLoadContacts(); }
    else if (page === "statuses") { wmdLoadStatuses(); }
    else if (page === "settings") { wmdLoadInfo(); }
  }

  function wmdSetSettingsSub(sub) {
    var keys = ["connection", "privacy", "storage", "about"];
    var map = {
      connection: ["wmdSetPanelConnection", "wmdSetNavConnection"],
      privacy: ["wmdSetPanelPrivacy", "wmdSetNavPrivacy"],
      storage: ["wmdSetPanelStorage", "wmdSetNavStorage"],
      about: ["wmdSetPanelAbout", "wmdSetNavAbout"]
    };
    var i;
    for (i = 0; i < keys.length; i++) {
      var k = keys[i];
      if (el(map[k][0])) { el(map[k][0]).style.display = (k === sub) ? "block" : "none"; }
      if (el(map[k][1])) { el(map[k][1]).className = (k === sub) ? "wmd-set-btn wmd-set-active" : "wmd-set-btn"; }
    }
  }

  function wmdCollectHostNodes() {
    var nodes = [];
    var selectors = ["topbar", "nav-shell", "wrap"];
    var ids = ["viewerModal", "moveModal", "miniPlayerBar"];
    var i, j, list, node;
    for (i = 0; i < selectors.length; i++) {
      if (document.getElementsByClassName) {
        list = document.getElementsByClassName(selectors[i]);
        for (j = 0; j < list.length; j++) { nodes.push(list[j]); }
      }
    }
    for (i = 0; i < ids.length; i++) {
      node = el(ids[i]);
      if (node) { nodes.push(node); }
    }
    return nodes;
  }

  function wmdOpenFullscreen() {
    wmdOpen = true;
    var overlay = el("waFullscreenOverlay");
    wmdHiddenNodes = [];
    var nodes = wmdCollectHostNodes();
    var i;
    for (i = 0; i < nodes.length; i++) {
      wmdHiddenNodes.push({ el: nodes[i], prevDisplay: nodes[i].style.display || "" });
      nodes[i].style.display = "none";
    }
    if (document.body) {
      wmdHiddenNodes.push({ bodyBg: document.body.style.backgroundColor || "", bodyOverflow: document.body.style.overflow || "", isBody: true });
      document.body.style.backgroundColor = "#f8fafc";
      document.body.style.overflow = "hidden";
    }
    if (overlay) { overlay.style.display = "block"; }
    wmdSetNav("dashboard");
    if (!wmdPollTimer) {
      wmdPollTimer = setInterval(function() {
        if (wmdOpen) { wmdPollEvents(); }
      }, 4000);
    }
  }

  function wmdExitFullscreen() {
    wmdOpen = false;
    var overlay = el("waFullscreenOverlay");
    if (overlay) { overlay.style.display = "none"; }
    var i, item;
    for (i = 0; i < wmdHiddenNodes.length; i++) {
      item = wmdHiddenNodes[i];
      if (item.isBody && document.body) {
        document.body.style.backgroundColor = item.bodyBg;
        document.body.style.overflow = item.bodyOverflow;
      } else if (item.el) {
        item.el.style.display = item.prevDisplay;
      }
    }
    wmdHiddenNodes = [];
    if (wmdPollTimer) { clearInterval(wmdPollTimer); wmdPollTimer = null; }
  }

  function wmdLoadInfo() {
    xhrRequest("GET", "/api/wa/engine/info", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      if (!d) { return; }
      var dot = el("wmdConnDot");
      var title = el("wmdConnTitle");
      var sub = el("wmdConnSub");
      var banner = el("wmdRuntimeBannerDash");
      var connLabel = el("wmdSetConnLabel");
      var connDesc = el("wmdSetConnDesc");

      if (!d.runtimeAvailable) {
        if (dot) { dot.className = "wmd-dot wmd-dot-warn"; }
        if (title) { title.innerHTML = "Runtime Missing"; }
        if (sub) { sub.innerHTML = "NDK libnode.so required"; }
        if (banner) {
          banner.style.display = "block";
          banner.innerHTML = "<strong>Embedded Node.js runtime not bundled yet:</strong> " + escapeHtml(d.runtimeMessage || "See docs/WHATSAPP_RUNTIME_SETUP.md.");
        }
        if (connLabel) { connLabel.innerHTML = "Runtime Not Bundled"; }
        if (connDesc) { connDesc.innerHTML = escapeHtml(d.runtimeMessage || ""); }
      } else if (d.connectionState === "open") {
        if (dot) { dot.className = "wmd-dot wmd-dot-on"; }
        if (title) { title.innerHTML = "Connected"; }
        if (sub) { sub.innerHTML = escapeHtml(d.phoneNumber || "Active session"); }
        if (banner) { banner.style.display = "none"; }
        if (connLabel) { connLabel.innerHTML = "Connected"; }
        if (connDesc) { connDesc.innerHTML = "Linked as " + escapeHtml(d.phoneNumber || "personal device"); }
      } else {
        if (dot) { dot.className = "wmd-dot"; }
        if (title) { title.innerHTML = escapeHtml(d.engineState || "Stopped"); }
        if (sub) { sub.innerHTML = escapeHtml(d.connectionState || "Not linked"); }
        if (banner) { banner.style.display = "none"; }
        if (connLabel) { connLabel.innerHTML = "Not Connected"; }
        if (connDesc) { connDesc.innerHTML = "Start the host engine and scan QR or enter pairing code."; }
      }

      if (el("wmdKpiChats")) { el("wmdKpiChats").innerHTML = String(d.chatsTotal || 0); }
      if (el("wmdKpiContacts")) { el("wmdKpiContacts").innerHTML = String(d.contactsTotal || 0); }
      if (el("wmdKpiContactsSub")) { el("wmdKpiContactsSub").innerHTML = String(d.contactsSaved || 0) + " saved in address book"; }
      if (el("wmdKpiStatuses")) { el("wmdKpiStatuses").innerHTML = String(d.statusesTotal || 0); }
      if (el("wmdKpiEngine")) { el("wmdKpiEngine").innerHTML = escapeHtml(d.runtimeAvailable ? (d.engineState || "idle") : "Setup Req."); }
      if (el("wmdKpiPhone")) { el("wmdKpiPhone").innerHTML = escapeHtml(d.phoneNumber || "Not linked"); }
      if (el("wmdStorageInfo")) {
        el("wmdStorageInfo").innerHTML =
          "<strong>Private folder:</strong> <code>files/whatsapp/</code> (blocked from LAN FileBox &amp; Auto Backup)<br>" +
          "<strong>Loopback port:</strong> <code>127.0.0.1:" + String(d.loopbackPort || 38411) + "</code><br>" +
          "<strong>Disk usage:</strong> " + formatBytes(d.privateStorageBytes || 0) + "<br>" +
          "<strong>Message limit per chat:</strong> 300";
      }

      /* Render Self-Installing Engine Manager State */
      var em = d.engineManager || null;
      var notInstCard = el("wmdNotInstalledCard");
      var progCard = el("wmdProgressCard");
      var updCard = el("wmdUpdateCard");
      if (em) {
        var st = em.state || "NOT_INSTALLED";
        var isProv = (st === "CHECKING_DEVICE" || st === "DOWNLOADING_RUNTIME" || st === "DOWNLOADING_DEPENDENCIES" || st === "VERIFYING_DOWNLOADS" || st === "INSTALLING" || st === "VERIFYING_INSTALLATION");
        var isMissing = (st === "NOT_INSTALLED" || st === "RUNTIME_MISSING" || (st === "INSTALLATION_FAILED" && !d.runtimeAvailable));
        if (updCard) {
          if (em.updateAvailable && !isProv) {
            updCard.style.display = "block";
            if (el("wmdUpdateText")) {
              el("wmdUpdateText").innerHTML = "Current: " + escapeHtml(em.installedVersion || "none") + " &rarr; New: <strong>" + escapeHtml(em.updateVersion || "") + "</strong> (Node " + escapeHtml(em.updateNodeVersion || "20+") + ")";
            }
          } else {
            updCard.style.display = "none";
          }
        }
        if (progCard) {
          progCard.style.display = isProv ? "block" : "none";
          if (isProv) {
            var pct = em.progressPercent || 0;
            if (el("wmdProgPctLabel")) { el("wmdProgPctLabel").innerHTML = "[ " + String(pct) + "% ]"; }
            if (el("wmdProgOpLabel")) { el("wmdProgOpLabel").innerHTML = escapeHtml(em.currentOperation || "Installing…"); }
            if (el("wmdProgFill")) { el("wmdProgFill").style.width = String(pct) + "%"; }
            if (el("wmdProgBytesLabel")) {
              el("wmdProgBytesLabel").innerHTML = (em.totalBytes > 0) ? (formatBytes(em.downloadedBytes || 0) + " / " + formatBytes(em.totalBytes)) : "";
            }
            var stepsArr = em.steps || [];
            var sHtml = "";
            var si;
            for (si = 0; si < stepsArr.length; si++) {
              var sObj = stepsArr[si];
              var sCls = "wmd-step-wait";
              var sTxt = "Waiting…";
              if (sObj.status === "DONE") { sCls = "wmd-step-ok"; sTxt = sObj.detail || "Done"; }
              else if (sObj.status === "ACTIVE") { sCls = "wmd-step-act"; sTxt = sObj.detail || "Working…"; }
              else if (sObj.status === "FAILED") { sCls = "wmd-step-err"; sTxt = sObj.detail || "Failed"; }
              sHtml += '<tr><td>' + escapeHtml(sObj.label || "") + '</td><td class="' + sCls + '">' + escapeHtml(sTxt) + '</td></tr>';
            }
            if (el("wmdProgStepsTbl")) { el("wmdProgStepsTbl").innerHTML = sHtml; }
          }
        }
        if (notInstCard) {
          notInstCard.style.display = (isMissing && !isProv) ? "block" : "none";
          if (el("wmdNotInstalledTitle")) {
            el("wmdNotInstalledTitle").innerHTML = (st === "INSTALLATION_FAILED") ? "INSTALLATION FAILED" : "WHATSAPP ENGINE NOT INSTALLED";
          }
          if (el("wmdInstallStartBtn")) {
            el("wmdInstallStartBtn").innerHTML = (st === "INSTALLATION_FAILED") ? "RETRY INSTALLATION" : "INSTALL &amp; START";
          }
          if (el("wmdDeviceMetaLine")) {
            el("wmdDeviceMetaLine").innerHTML = "ABI: " + escapeHtml(em.deviceAbi || "unknown") + (em.abiSupported ? " (supported)" : " (unsupported)") + " | Free: " + formatBytes(em.freeStorageBytes || 0);
          }
          var errBox = el("wmdInstallErrorBox");
          if (errBox) {
            if (em.errorMessage) {
              errBox.style.display = "block";
              errBox.innerHTML = "<strong>" + escapeHtml(em.errorCode || "ERROR") + ":</strong> " + escapeHtml(em.errorMessage);
            } else {
              errBox.style.display = "none";
            }
          }
        }
        if (el("wmdEngineVersionMeta")) {
          var metaText =
            "Node: " + escapeHtml(em.nodeVersion || "—") +
            " | Toolkit: " + escapeHtml(em.toolkitVersion || "1.0.0") +
            " | API: " + (em.lastHealthApiResponsive ? "OK" : (em.lastHealthOk ? "OK" : "Unchecked")) +
            " | Baileys: " + escapeHtml(d.connectionState || "unknown") +
            " | Pair: " + escapeHtml(d.pairingState || "not_ready") +
            " | Reconnects: " + String(d.reconnectAttempt || 0) +
            (em.uptimeMs > 0 ? (" | Uptime: " + String(Math.floor(em.uptimeMs / 1000)) + "s") : "");
          if (d.lastError && d.connectionState !== "open") {
            metaText += "<br><span style=\"color:#dc2626;\">Last error: " + escapeHtml(d.lastError) + "</span>";
          }
          el("wmdEngineVersionMeta").innerHTML = metaText;
        }
        if (em.runtimeWxNotice && banner) {
          banner.style.display = "block";
          banner.innerHTML = escapeHtml(em.runtimeWxNotice);
        }
      }
    }, function() {});
  }

  function wmdRenderDiagnostics(healthObj, infoObj) {
    var box = el("wmdDiagBox");
    var titleEl = el("wmdDiagTitle");
    var sumEl = el("wmdDiagSummary");
    var textEl = el("wmdDiagText");
    if (!box) { return; }
    var ok = healthObj && healthObj.ok && healthObj.baileysHealthy;
    var degraded = healthObj && healthObj.apiResponsive && !healthObj.baileysHealthy;
    box.style.display = "block";
    if (ok) {
      box.style.borderColor = "#86efac";
      box.style.backgroundColor = "#f0fdf4";
      if (titleEl) { titleEl.style.color = "#15803d"; titleEl.innerHTML = "WHATSAPP HEALTH DIAGNOSTICS — OK"; }
    } else if (degraded) {
      box.style.borderColor = "#fcd34d";
      box.style.backgroundColor = "#fffbeb";
      if (titleEl) { titleEl.style.color = "#92400e"; titleEl.innerHTML = "BAILEYS NOT READY (LOCAL API HEALTHY)"; }
    } else {
      box.style.borderColor = "#fca5a5";
      box.style.backgroundColor = "#fef2f2";
      if (titleEl) { titleEl.style.color = "#991b1b"; titleEl.innerHTML = "WHATSAPP DIAGNOSTICS — OFFLINE"; }
    }
    var detail = (healthObj && healthObj.detail) ? healthObj.detail : "Could not load diagnostic report.";
    if (sumEl) { sumEl.innerHTML = escapeHtml(detail); }
    var report = (healthObj && healthObj.diagnosticReport) ? String(healthObj.diagnosticReport) : "";
    if (!report && infoObj) {
      report =
        "engineState: " + String(infoObj.engineState || "") + "\n" +
        "connectionState: " + String(infoObj.connectionState || "") + "\n" +
        "pairingState: " + String(infoObj.pairingState || "") + "\n" +
        "reconnectAttempt: " + String(infoObj.reconnectAttempt || 0) + "\n" +
        "lastError: " + String(infoObj.lastError || "");
    }
    if (textEl) {
      textEl.innerHTML = escapeHtml(report);
    }
  }

  function wmdPollEvents() {
    xhrRequest("GET", "/api/wa/events?since=" + String(wmdLastSeq), null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      if (!d || !d.events) { return; }
      if (d.latestSeq && d.latestSeq > wmdLastSeq) { wmdLastSeq = d.latestSeq; }
      if (d.events.length > 0) {
        wmdLoadInfo();
        if (wmdActiveChatJid) { wmdLoadMessages(wmdActiveChatJid); }
      }
    }, function() {});
  }

  function wmdRenderChats(filter) {
    var wrap = el("wmdChatListWrap");
    if (!wrap) { return; }
    var q = String(filter || "").toLowerCase();
    var html = "";
    var i;
    var count = 0;
    for (i = 0; i < wmdChatsCache.length; i++) {
      var c = wmdChatsCache[i];
      var contact = c.contact || {};
      var name = contact.name || c.name || c.id || "";
      var phone = contact.phone || "";
      if (q && name.toLowerCase().indexOf(q) === -1 && phone.toLowerCase().indexOf(q) === -1) { continue; }
      count++;
      var activeCls = (c.id === wmdActiveChatJid) ? "wmd-chat-row wmd-chat-active" : "wmd-chat-row";
      html += '<div class="' + activeCls + '" data-wa-chat="' + escapeAttr(c.id) + '" data-wa-name="' + escapeAttr(name) + '" data-wa-phone="' + escapeAttr(phone) + '">';
      html += '<div class="wmd-avatar-cell"><span class="wmd-avatar">' + escapeHtml(wmdInitials(name)) + '</span></div>';
      html += '<div class="wmd-chat-meta"><div class="wmd-chat-name">' + escapeHtml(name) + '</div><div class="wmd-chat-sub">' + escapeHtml(phone || (c.lastMessage && c.lastMessage.text) || "") + '</div></div>';
      html += '</div>';
    }
    wrap.innerHTML = count > 0 ? html : '<div style="padding:18px;font-size:13px;color:#64748b;text-align:center;">No conversations available yet.</div>';
    var rows = wrap.getElementsByTagName("div");
    for (i = 0; i < rows.length; i++) {
      var jidAttr = rows[i].getAttribute("data-wa-chat");
      if (jidAttr) {
        (function(rowEl, jid, nm, ph) {
          rowEl.onclick = function() {
            wmdActiveChatJid = jid;
            if (el("wmdThreadAvatar")) { el("wmdThreadAvatar").innerHTML = escapeHtml(wmdInitials(nm)); }
            if (el("wmdThreadName")) { el("wmdThreadName").innerHTML = escapeHtml(nm); }
            if (el("wmdThreadPhone")) { el("wmdThreadPhone").innerHTML = escapeHtml(ph || jid); }
            wmdRenderChats(el("wmdChatSearchInput") ? el("wmdChatSearchInput").value : "");
            wmdLoadMessages(jid);
          };
        })(rows[i], jidAttr, rows[i].getAttribute("data-wa-name") || jidAttr, rows[i].getAttribute("data-wa-phone") || "");
      }
    }
  }

  function wmdLoadChats() {
    xhrRequest("GET", "/api/wa/chats?limit=100", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      wmdChatsCache = (d && d.chats) ? d.chats : [];
      wmdRenderChats(el("wmdChatSearchInput") ? el("wmdChatSearchInput").value : "");
    }, function() {
      wmdChatsCache = [];
      wmdRenderChats("");
    });
  }

  function wmdLoadMessages(jid) {
    var bodyEl = el("wmdThreadBody");
    if (!bodyEl) { return; }
    xhrRequest("GET", "/api/wa/chats/" + encodeURIComponent(jid) + "/messages?limit=50", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var list = (d && d.messages) ? d.messages : [];
      if (!list.length) {
        bodyEl.innerHTML = '<div style="text-align:center;color:#64748b;font-size:13px;padding:30px;">No messages yet.</div>';
        return;
      }
      var html = "";
      var i;
      for (i = 0; i < list.length; i++) {
        var m = list[i];
        var outCls = m.fromMe ? "wmd-bubble-row wmd-bubble-row-out" : "wmd-bubble-row";
        var bCls = m.fromMe ? "wmd-bubble wmd-bubble-out" : "wmd-bubble wmd-bubble-in";
        var label = m.text || ("[" + (m.type || "media") + "]");
        if (m.viewOnce) { label = "[View once] " + label; }
        var tick = m.fromMe ? " &#10003;" : "";
        html += '<div class="' + outCls + '"><div class="' + bCls + '">' + escapeHtml(label);
        html += '<div class="wmd-bubble-time">' + escapeHtml(m.status || "") + tick + '</div></div></div>';
      }
      bodyEl.innerHTML = html;
      bodyEl.scrollTop = bodyEl.scrollHeight;
    }, function() {
      bodyEl.innerHTML = '<div style="text-align:center;color:#dc2626;font-size:13px;padding:24px;">Engine offline or unavailable.</div>';
    });
  }

  function wmdLoadContacts() {
    var tbody = el("wmdContactsBody");
    var q = el("wmdContactSearchInput") ? encodeURIComponent(el("wmdContactSearchInput").value || "") : "";
    var saved = (el("wmdContactsSavedOnly") && el("wmdContactsSavedOnly").checked) ? "&saved=true" : "";
    xhrRequest("GET", "/api/wa/contacts?search=" + q + saved + "&limit=100", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var list = (d && d.contacts) ? d.contacts : [];
      if (el("wmdContactsCountSub")) {
        el("wmdContactsCountSub").innerHTML = "Personal WhatsApp contacts (" + String((d && d.total) || list.length) + " total)";
      }
      if (!tbody) { return; }
      if (!list.length) {
        tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:#64748b;padding:24px;">No contacts yet</td></tr>';
        return;
      }
      var html = "";
      var i;
      for (i = 0; i < list.length; i++) {
        var c = list[i];
        html += '<tr><td><span class="wmd-avatar" style="width:30px;height:30px;line-height:30px;font-size:11px;margin-right:8px;">' + escapeHtml(wmdInitials(c.name || c.jid)) + '</span>' + escapeHtml(c.name || c.jid) + '</td>';
        html += '<td>' + escapeHtml(c.phone || "") + '</td>';
        html += '<td>' + (c.saved ? "Saved" : "Push name") + '</td>';
        html += '<td><button type="button" class="wmd-btn wmd-btn-green" style="padding:5px 10px;font-size:12px;" data-wa-msg-jid="' + escapeAttr(c.jid) + '" data-wa-msg-name="' + escapeAttr(c.name || c.jid) + '">Message</button></td></tr>';
      }
      tbody.innerHTML = html;
      var btns = tbody.getElementsByTagName("button");
      for (i = 0; i < btns.length; i++) {
        var msgJid = btns[i].getAttribute("data-wa-msg-jid");
        if (msgJid) {
          (function(btnEl, jid, nm) {
            btnEl.onclick = function() {
              wmdActiveChatJid = jid;
              wmdSetNav("messages");
              if (el("wmdThreadAvatar")) { el("wmdThreadAvatar").innerHTML = escapeHtml(wmdInitials(nm)); }
              if (el("wmdThreadName")) { el("wmdThreadName").innerHTML = escapeHtml(nm); }
              if (el("wmdThreadPhone")) { el("wmdThreadPhone").innerHTML = escapeHtml(jid); }
              wmdLoadMessages(jid);
            };
          })(btns[i], msgJid, btns[i].getAttribute("data-wa-msg-name") || msgJid);
        }
      }
    }, function() {
      if (tbody) { tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:#64748b;padding:24px;">Engine offline or runtime not bundled yet.</td></tr>'; }
    });
  }

  function wmdLoadStatuses() {
    var wrap = el("wmdStatusesList");
    if (!wrap) { return; }
    xhrRequest("GET", "/api/wa/statuses", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var list = (d && d.statuses) ? d.statuses : [];
      if (!list.length) {
        wrap.innerHTML = '<div class="wmd-card" style="text-align:center;color:#64748b;">No active statuses in the last 24 hours.</div>';
        return;
      }
      var html = "";
      var i;
      for (i = 0; i < list.length; i++) {
        var s = list[i];
        html += '<div class="wmd-card"><strong>' + escapeHtml(s.fromMe ? "My Status" : (s.fromName || s.posterName || s.poster || "Contact")) + '</strong><div style="margin-top:6px;font-size:14px;color:#334155;">' + escapeHtml(s.text || ("[" + (s.type || "media") + "]")) + '</div></div>';
      }
      wrap.innerHTML = html;
    }, function() {
      wrap.innerHTML = '<div class="wmd-card" style="text-align:center;color:#64748b;">Engine offline or runtime not bundled yet.</div>';
    });
  }

  /* Bind W-MD Buttons */
  if (el("tabWhatsAppBtn")) { el("tabWhatsAppBtn").onclick = function() { wmdOpenFullscreen(); }; }
  if (el("wmdExitBtn")) { el("wmdExitBtn").onclick = function() { wmdExitFullscreen(); }; }
  if (el("wmdCollapseBtn")) {
    el("wmdCollapseBtn").onclick = function() {
      var sb = el("wmdSidebar");
      if (!sb) { return; }
      sb.className = (sb.className.indexOf("wmd-collapsed") === -1) ? "wmd-sidebar wmd-collapsed" : "wmd-sidebar";
    };
  }
  if (el("wmdNavDashboard")) { el("wmdNavDashboard").onclick = function() { wmdSetNav("dashboard"); }; }
  if (el("wmdNavMessages")) { el("wmdNavMessages").onclick = function() { wmdSetNav("messages"); }; }
  if (el("wmdNavContacts")) { el("wmdNavContacts").onclick = function() { wmdSetNav("contacts"); }; }
  if (el("wmdNavStatuses")) { el("wmdNavStatuses").onclick = function() { wmdSetNav("statuses"); }; }
  if (el("wmdNavSettings")) { el("wmdNavSettings").onclick = function() { wmdSetNav("settings"); }; }
  if (el("wmdSetNavConnection")) { el("wmdSetNavConnection").onclick = function() { wmdSetSettingsSub("connection"); }; }
  if (el("wmdSetNavPrivacy")) { el("wmdSetNavPrivacy").onclick = function() { wmdSetSettingsSub("privacy"); }; }
  if (el("wmdSetNavStorage")) { el("wmdSetNavStorage").onclick = function() { wmdSetSettingsSub("storage"); }; }
  if (el("wmdSetNavAbout")) { el("wmdSetNavAbout").onclick = function() { wmdSetSettingsSub("about"); }; }
  if (el("wmdDashPairBtn")) { el("wmdDashPairBtn").onclick = function() { wmdSetNav("settings"); wmdSetSettingsSub("connection"); }; }
  if (el("wmdDashRefreshBtn")) { el("wmdDashRefreshBtn").onclick = function() { wmdLoadInfo(); }; }
  if (el("wmdDashStartBtn")) { el("wmdDashStartBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/start", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdDashStopBtn")) { el("wmdDashStopBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/stop", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdDashRestartBtn")) { el("wmdDashRestartBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/restart", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdDashHealthBtn")) {
    el("wmdDashHealthBtn").onclick = function() {
      xhrRequest("GET", "/api/wa/engine/info", null, null, function(infoText) {
        var infoObj = null;
        try { infoObj = JSON.parse(infoText); } catch (e) {}
        xhrRequest("GET", "/api/wa/engine/health", null, null, function(t) {
          var hObj = null;
          try { hObj = JSON.parse(t); } catch (e) {}
          wmdRenderDiagnostics(hObj, infoObj);
          wmdLoadInfo();
        }, function(c, t) {
          var hObj = null;
          try { hObj = JSON.parse(t); } catch (e) {}
          wmdRenderDiagnostics(hObj || { ok: false, detail: extractErrorText(t, "Health check failed (HTTP " + c + ").") }, infoObj);
          wmdLoadInfo();
        });
      }, function() {
        xhrRequest("GET", "/api/wa/engine/health", null, null, function(t) {
          var hObj = null;
          try { hObj = JSON.parse(t); } catch (e) {}
          wmdRenderDiagnostics(hObj, null);
          wmdLoadInfo();
        }, function(c, t) {
          var hObj = null;
          try { hObj = JSON.parse(t); } catch (e) {}
          wmdRenderDiagnostics(hObj || { ok: false, detail: extractErrorText(t, "Health check failed (HTTP " + c + ").") }, null);
          wmdLoadInfo();
        });
      });
    };
  }
  if (el("wmdCopyDiagBtn")) {
    el("wmdCopyDiagBtn").onclick = function() {
      var textEl = el("wmdDiagText");
      var report = textEl ? (textEl.textContent || textEl.innerText || "") : "";
      if (!report) { return; }
      if (navigator && navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(report);
        if (window.alert) { window.alert("Diagnostic report copied."); }
      } else {
        var ta = document.createElement("textarea");
        ta.value = report;
        document.body.appendChild(ta);
        ta.select();
        try { document.execCommand("copy"); } catch (e) {}
        document.body.removeChild(ta);
        if (window.alert) { window.alert("Diagnostic report copied."); }
      }
    };
  }
  if (el("wmdDashRepairBtn")) { el("wmdDashRepairBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/repair", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdDashUpdatesBtn")) { el("wmdDashUpdatesBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/check-updates", "{}", "application/json", function() { wmdLoadInfo(); }, function(c, t) { if (window.alert) { window.alert(extractErrorText(t, "Update check failed (HTTP " + c + ").")); } }); }; }
  if (el("wmdInstallStartBtn")) { el("wmdInstallStartBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/install", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdCancelSetupBtn")) { el("wmdCancelSetupBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/cancel", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdUpdateNowBtn")) { el("wmdUpdateNowBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/update", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdUpdateLaterBtn")) { el("wmdUpdateLaterBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/update/dismiss", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdSetStartBtn")) { el("wmdSetStartBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/start", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdSetStopBtn")) { el("wmdSetStopBtn").onclick = function() { xhrRequest("POST", "/api/wa/engine/stop", "{}", "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); }); }; }
  if (el("wmdSetQrBtn")) {
    el("wmdSetQrBtn").onclick = function() {
      xhrRequest("GET", "/api/wa/qr", null, null, function(text) {
        var box = el("wmdQrDisplayBox");
        if (!box) { return; }
        var d = null;
        try { d = JSON.parse(text); } catch (e) {}
        box.style.display = "block";
        if (d && d.dataUrl && String(d.dataUrl).indexOf("data:image/") === 0) {
          box.innerHTML = '<div style="margin-bottom:8px;font-weight:bold;">Scan with WhatsApp &rarr; Linked Devices</div><img src="' + escapeAttr(d.dataUrl) + '" alt="WhatsApp QR" style="width:220px;height:220px;background:#fff;padding:8px;border:1px solid #e2e8f0;border-radius:10px;">';
        } else if (d && d.qr) {
          box.innerHTML = '<strong>QR Payload ready:</strong> Scan with WhatsApp &rarr; Linked Devices.<div style="margin-top:8px;font-family:monospace;font-size:11px;word-break:break-all;color:#475569;">' + escapeHtml(d.qr) + '</div>';
        } else {
          box.innerHTML = "<strong>QR Payload ready:</strong> Scan with WhatsApp &rarr; Linked Devices.";
        }
      }, function(code, resp) {
        var box = el("wmdQrDisplayBox");
        if (!box) { return; }
        box.style.display = "block";
        box.innerHTML = escapeHtml(extractErrorText(resp, "No QR available (HTTP " + code + ")."));
      });
    };
  }
  if (el("wmdPairRequestBtn")) {
    el("wmdPairRequestBtn").onclick = function() {
      var num = el("wmdPairNumberInput") ? el("wmdPairNumberInput").value : "";
      var box = el("wmdPairCodeBox");
      xhrRequest("POST", "/api/wa/pair", JSON.stringify({ number: num }), "application/json", function(text) {
        var d = null;
        try { d = JSON.parse(text); } catch (e) {}
        if (box) {
          box.style.display = "block";
          box.innerHTML = '<span class="wmd-pair-code">' + escapeHtml((d && (d.code || d.pairingCode)) || "REQUESTED") + '</span>';
        }
      }, function(code, resp) {
        if (box) {
          box.style.display = "block";
          box.innerHTML = '<div style="margin-top:8px;color:#dc2626;font-size:13px;">' + escapeHtml(extractErrorText(resp, "Pairing failed (HTTP " + code + ").")) + '</div>';
        }
      });
    };
  }
  if (el("wmdSetLogoutBtn")) {
    el("wmdSetLogoutBtn").onclick = function() {
      xhrRequest("POST", "/api/wa/logout", '{"confirm":true}', "application/json", function() { wmdLoadInfo(); }, function() { wmdLoadInfo(); });
    };
  }
  if (el("wmdChatSearchInput")) {
    el("wmdChatSearchInput").onkeyup = function() { wmdRenderChats(el("wmdChatSearchInput").value); };
  }
  if (el("wmdSendMsgBtn")) {
    el("wmdSendMsgBtn").onclick = function() {
      var inp = el("wmdMsgInput");
      var txt = inp ? (inp.value || "").replace(/^\s+|\s+$/g, "") : "";
      if (!wmdActiveChatJid || !txt) { return; }
      xhrRequest("POST", "/api/wa/messages", JSON.stringify({ to: wmdActiveChatJid, type: "text", text: txt }), "application/json", function() {
        if (inp) { inp.value = ""; }
        wmdLoadMessages(wmdActiveChatJid);
      }, function() {});
    };
  }
  if (el("wmdContactsSyncBtn")) { el("wmdContactsSyncBtn").onclick = function() { xhrRequest("POST", "/api/wa/contacts/sync", "{}", "application/json", function() { wmdLoadContacts(); }, function() {}); }; }
  if (el("wmdDashSyncBtn")) { el("wmdDashSyncBtn").onclick = function() { xhrRequest("POST", "/api/wa/contacts/sync", "{}", "application/json", function() { wmdLoadInfo(); }, function() {}); }; }
  if (el("wmdCheckNumBtn")) {
    el("wmdCheckNumBtn").onclick = function() {
      var raw = window.prompt ? window.prompt("Enter phone number with country code (e.g. 256754851585):", "") : "";
      if (!raw) { return; }
      xhrRequest("POST", "/api/wa/contacts/check", JSON.stringify({ numbers: [raw] }), "application/json", function(text) {
        var d = null;
        try { d = JSON.parse(text); } catch (e) {}
        var item = (d && d.results && d.results[0]) ? d.results[0] : d;
        if (item && item.exists && item.jid) {
          wmdActiveChatJid = item.jid;
          wmdSetNav("messages");
          if (el("wmdThreadAvatar")) { el("wmdThreadAvatar").innerHTML = escapeHtml(wmdInitials(item.name || raw)); }
          if (el("wmdThreadName")) { el("wmdThreadName").innerHTML = escapeHtml(item.name || raw); }
          if (el("wmdThreadPhone")) { el("wmdThreadPhone").innerHTML = escapeHtml(item.jid); }
          wmdLoadMessages(item.jid);
        } else if (window.alert) {
          window.alert("Number not found on WhatsApp.");
        }
      }, function(code, resp) {
        if (window.alert) {
          window.alert(extractErrorText(resp, "Check failed (HTTP " + code + ")."));
        }
      });
    };
  }
  if (el("wmdContactSearchInput")) { el("wmdContactSearchInput").onkeyup = function() { wmdLoadContacts(); }; }
  if (el("wmdContactsSavedOnly")) { el("wmdContactsSavedOnly").onchange = function() { wmdLoadContacts(); }; }
  if (el("wmdPostStatusBtn")) {
    el("wmdPostStatusBtn").onclick = function() {
      var inp = el("wmdStatusTextInput");
      var txt = inp ? (inp.value || "").replace(/^\s+|\s+$/g, "") : "";
      if (!txt) { return; }
      xhrRequest("POST", "/api/wa/statuses", JSON.stringify({ type: "text", text: txt, backgroundColor: "#1B8755" }), "application/json", function() {
        if (inp) { inp.value = ""; }
        wmdLoadStatuses();
      }, function() {});
    };
  }
  if (el("wmdRefreshStatusBtn")) { el("wmdRefreshStatusBtn").onclick = function() { wmdLoadStatuses(); }; }
  """
}
