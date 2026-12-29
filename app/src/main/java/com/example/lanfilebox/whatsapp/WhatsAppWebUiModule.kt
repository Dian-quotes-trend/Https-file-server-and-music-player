package com.example.lanfilebox.whatsapp

/**
 * Full-screen W-MD (WhatsApp Management Dashboard) UI module embedded into
 * LAN FileBox's Web UI.
 *
 * Visual Direction:
 * - Clean WhatsApp LIGHT theme: white cards, soft light-grey canvas (#f0f2f5),
 *   dark readable ink (#111b21), WhatsApp green accents (#00a884 / #008069 / #d9fdd3),
 *   rounded cards/controls, subtle borders and shadows.
 * - Bot-focused messaging experience: recognizable W-MD Bot identity, contact
 *   avatars with real connection indicator, clean incoming/outgoing bubbles,
 *   rounded pill composer with emoji picker, media attach, reply bar, and send.
 * - Mobile overlay side drawer: strictly `position: fixed` with backdrop,
 *   close button, independent scrolling, background interaction lock, and
 *   Android back / Escape / TV back key handling — never pushes or resizes
 *   the underlying conversation screen.
 *
 * Strictly uses CSS2 layouts + pure ES5 JavaScript (no flexbox, grid,
 * CSS custom properties, let/const, arrow functions, or template literals)
 * so it renders cleanly on legacy iPad 2 Safari as well as modern mobile,
 * tablet, desktop, and smart TV browsers.
 */
object WhatsAppWebUiModule {

  const val CSS: String = """
  /* Full-Screen W-MD WhatsApp Light Theme (Strict CSS2 for iPad 2, Mobile, Tablet, Desktop & TV) */
  #waFullscreenOverlay {
    display: none;
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 9500;
    background-color: #f0f2f5;
    color: #111b21;
    overflow: hidden;
    font-family: -apple-system, "Helvetica Neue", Helvetica, Arial, sans-serif;
    -webkit-text-size-adjust: 100%;
  }
  #waFullscreenOverlay *,
  #wmdMediaModal * {
    -webkit-box-sizing: border-box;
    -moz-box-sizing: border-box;
    box-sizing: border-box;
  }
  /* High-contrast TV & Keyboard focus rings */
  #waFullscreenOverlay button:focus,
  #waFullscreenOverlay a:focus,
  #waFullscreenOverlay input:focus,
  #waFullscreenOverlay [tabindex]:focus,
  #wmdMediaModal button:focus,
  #wmdMediaModal a:focus,
  .wmd-tv-focus {
    outline: 3px solid #00a884 !important;
    outline-offset: 1px;
    box-shadow: 0 0 0 3px rgba(0, 168, 132, 0.28);
  }
  /* Desktop/Tablet Light Shell */
  .wmd-shell {
    display: table;
    width: 100%;
    height: 100%;
    table-layout: fixed;
    border-collapse: collapse;
    background-color: #f0f2f5;
  }
  .wmd-sidebar {
    display: table-cell;
    width: 242px;
    vertical-align: top;
    background-color: #ffffff;
    color: #111b21;
    border-right: 1px solid #e2e7ec;
    padding: 16px 12px;
    overflow-y: auto;
    overflow-x: hidden;
  }
  .wmd-sidebar.wmd-collapsed {
    width: 68px;
    padding: 16px 8px;
  }
  .wmd-brand-tbl {
    display: table;
    width: 100%;
    margin-bottom: 16px;
    border-bottom: 1px solid #eef1f4;
    padding-bottom: 14px;
  }
  .wmd-brand-logo-cell {
    display: table-cell;
    width: 44px;
    vertical-align: middle;
  }
  .wmd-logo-box {
    display: inline-block;
    position: relative;
    width: 40px;
    height: 40px;
    line-height: 40px;
    text-align: center;
    background-color: #00a884;
    border-radius: 50%;
    color: #ffffff;
    font-weight: bold;
    font-size: 18px;
    box-shadow: 0 2px 6px rgba(0, 168, 132, 0.28);
  }
  .wmd-logo-dot {
    position: absolute;
    right: -1px;
    bottom: -1px;
    width: 11px;
    height: 11px;
    border-radius: 50%;
    background-color: #94a3b8;
    border: 2px solid #ffffff;
  }
  .wmd-brand-text {
    display: table-cell;
    vertical-align: middle;
    padding-left: 10px;
  }
  .wmd-brand-name {
    font-size: 16px;
    font-weight: bold;
    color: #111b21;
    line-height: 19px;
  }
  .wmd-brand-sub {
    font-size: 11px;
    color: #667781;
    line-height: 15px;
  }
  .wmd-collapsed .wmd-brand-text,
  .wmd-collapsed .wmd-nav-label,
  .wmd-collapsed .wmd-conn-text,
  .wmd-collapsed .wmd-exit-label,
  .wmd-collapsed .wmd-nav-badge,
  .wmd-collapsed .wmd-nav-section-lbl {
    display: none;
  }
  .wmd-nav-section-lbl {
    font-size: 10px;
    font-weight: bold;
    text-transform: uppercase;
    letter-spacing: 0.6px;
    color: #667781;
    padding: 8px 12px 6px 12px;
  }
  .wmd-nav-btn {
    display: block;
    position: relative;
    width: 100%;
    text-align: left;
    background-color: transparent;
    color: #3b4a54;
    border: 0;
    border-radius: 12px;
    padding: 11px 12px;
    margin-bottom: 4px;
    min-height: 44px;
    font-size: 14px;
    font-weight: bold;
    cursor: pointer;
    white-space: nowrap;
    overflow: hidden;
    -webkit-transition: background-color 0.15s ease, color 0.15s ease;
    transition: background-color 0.15s ease, color 0.15s ease;
  }
  .wmd-nav-btn:hover {
    background-color: #f0f2f5;
    color: #111b21;
  }
  .wmd-nav-btn.wmd-active {
    background-color: #d9fdd3;
    color: #008069;
  }
  .wmd-nav-ico {
    display: inline-block;
    width: 22px;
    text-align: center;
    margin-right: 9px;
    font-size: 15px;
    vertical-align: middle;
  }
  .wmd-nav-badge {
    position: absolute;
    right: 10px;
    top: 12px;
    display: none;
    min-width: 20px;
    height: 20px;
    line-height: 20px;
    text-align: center;
    padding: 0 6px;
    border-radius: 10px;
    background-color: #25d366;
    color: #ffffff;
    font-size: 11px;
    font-weight: bold;
  }
  .wmd-collapsed .wmd-nav-btn {
    text-align: center;
    padding: 11px 4px;
  }
  .wmd-collapsed .wmd-nav-ico {
    margin-right: 0;
  }
  .wmd-conn-card {
    background-color: #f7f8fa;
    border: 1px solid #e2e7ec;
    border-radius: 14px;
    padding: 11px 12px;
    margin-top: 16px;
  }
  .wmd-dot {
    display: inline-block;
    width: 9px;
    height: 9px;
    border-radius: 50%;
    background-color: #94a3b8;
    margin-right: 6px;
    vertical-align: middle;
  }
  .wmd-dot-on { background-color: #25d366; }
  .wmd-dot-warn { background-color: #f59e0b; }
  .wmd-dot-err { background-color: #ef4444; }
  .wmd-conn-title {
    font-size: 12px;
    font-weight: bold;
    color: #111b21;
  }
  .wmd-conn-sub {
    font-size: 11px;
    color: #667781;
    margin-top: 3px;
    word-break: break-word;
  }
  .wmd-exit-btn {
    display: block;
    width: 100%;
    margin-top: 10px;
    padding: 11px 12px;
    min-height: 44px;
    background-color: #f0f2f5;
    color: #111b21;
    border: 1px solid #d9dfe5;
    border-radius: 12px;
    font-size: 13px;
    font-weight: bold;
    cursor: pointer;
    text-align: center;
  }
  .wmd-exit-btn:hover {
    background-color: #e4e8ec;
  }
  .wmd-collapse-btn {
    display: block;
    width: 100%;
    margin-top: 6px;
    padding: 7px;
    min-height: 36px;
    background: transparent;
    border: 1px solid #e2e7ec;
    border-radius: 10px;
    color: #667781;
    font-size: 13px;
    cursor: pointer;
  }
  .wmd-collapse-btn:hover {
    background-color: #f0f2f5;
    color: #111b21;
  }

  /* Mobile Overlay Side Drawer (Strictly position: fixed — never pushes layout) */
  .wmd-drawer-backdrop {
    display: none;
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 9700;
    background-color: rgba(17, 27, 33, 0.45);
    touch-action: none;
  }
  .wmd-drawer {
    display: none;
    position: fixed;
    top: 0;
    left: 0;
    bottom: 0;
    width: 284px;
    max-width: 84%;
    z-index: 9750;
    background-color: #ffffff;
    color: #111b21;
    border-right: 1px solid #e2e7ec;
    box-shadow: 6px 0 28px rgba(17, 27, 33, 0.18);
    overflow-y: auto;
    overflow-x: hidden;
    -webkit-overflow-scrolling: touch;
    padding: 12px 12px 18px 12px;
    padding-top: 12px;
    padding-top: calc(12px + env(safe-area-inset-top));
    padding-bottom: 18px;
    padding-bottom: calc(18px + env(safe-area-inset-bottom));
  }
  #waFullscreenOverlay.wmd-drawer-open .wmd-drawer-backdrop {
    display: block;
    -webkit-animation: wmdFadeIn 0.16s ease-out;
    animation: wmdFadeIn 0.16s ease-out;
  }
  #waFullscreenOverlay.wmd-drawer-open .wmd-drawer {
    display: block;
    -webkit-animation: wmdDrawerSlideIn 0.18s ease-out;
    animation: wmdDrawerSlideIn 0.18s ease-out;
  }
  .wmd-drawer-head {
    display: table;
    width: 100%;
    table-layout: fixed;
    padding-bottom: 12px;
    margin-bottom: 10px;
    border-bottom: 1px solid #eef1f4;
  }
  .wmd-drawer-head-l {
    display: table-cell;
    vertical-align: middle;
  }
  .wmd-drawer-head-r {
    display: table-cell;
    width: 48px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-drawer-nav-btn {
    display: block;
    position: relative;
    width: 100%;
    text-align: left;
    background-color: transparent;
    color: #3b4a54;
    border: 0;
    border-radius: 12px;
    padding: 12px 14px;
    margin-bottom: 4px;
    min-height: 48px;
    font-size: 15px;
    font-weight: bold;
    cursor: pointer;
    white-space: nowrap;
    overflow: hidden;
  }
  .wmd-drawer-nav-btn:hover {
    background-color: #f0f2f5;
  }
  .wmd-drawer-nav-btn.wmd-active {
    background-color: #d9fdd3;
    color: #008069;
  }
  .wmd-drawer-divider {
    height: 1px;
    background-color: #eef1f4;
    margin: 12px 0;
  }

  /* Mobile Top & Bottom Chrome (Light Theme, Hidden on Desktop/Tablet) */
  .wmd-mob-topbar {
    display: none;
    height: auto;
    min-height: 56px;
    background-color: #ffffff;
    color: #111b21;
    border-bottom: 1px solid #e2e7ec;
    box-shadow: 0 1px 3px rgba(17, 27, 33, 0.05);
    padding: 0 8px;
    padding-top: 0px;
    padding-top: env(safe-area-inset-top);
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    z-index: 9520;
  }
  .wmd-mob-top-tbl {
    display: table;
    width: 100%;
    height: 56px;
    table-layout: fixed;
  }
  .wmd-mob-menu-cell {
    display: table-cell;
    width: 48px;
    vertical-align: middle;
  }
  .wmd-mob-top-l {
    display: table-cell;
    vertical-align: middle;
    white-space: nowrap;
    overflow: hidden;
    padding-left: 2px;
  }
  .wmd-mob-top-r {
    display: table-cell;
    width: 88px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-menu-btn {
    display: inline-block;
    width: 44px;
    height: 44px;
    line-height: 42px;
    text-align: center;
    padding: 0;
    border-radius: 12px;
    border: 1px solid transparent;
    background-color: transparent;
    color: #111b21;
    font-size: 20px;
    font-weight: bold;
    cursor: pointer;
    vertical-align: middle;
  }
  .wmd-menu-btn:hover {
    background-color: #f0f2f5;
  }
  .wmd-mob-exit-btn {
    display: inline-block;
    padding: 8px 10px;
    min-height: 36px;
    font-size: 12px;
    font-weight: bold;
    color: #111b21;
    background-color: #f0f2f5;
    border: 1px solid #d9dfe5;
    border-radius: 10px;
    cursor: pointer;
  }
  .wmd-mob-botnav {
    display: none;
    position: fixed;
    bottom: 0;
    left: 0;
    right: 0;
    height: auto;
    min-height: 58px;
    padding-bottom: 0px;
    padding-bottom: env(safe-area-inset-bottom);
    background-color: #ffffff;
    border-top: 1px solid #e2e7ec;
    box-shadow: 0 -1px 4px rgba(17, 27, 33, 0.05);
    z-index: 9520;
  }
  .wmd-mob-bot-tbl {
    display: table;
    width: 100%;
    height: 58px;
    table-layout: fixed;
    border-collapse: collapse;
  }
  .wmd-mob-nav-btn {
    display: table-cell;
    position: relative;
    vertical-align: middle;
    text-align: center;
    background-color: transparent;
    border: 0;
    color: #667781;
    font-size: 10px;
    font-weight: bold;
    padding: 4px 2px;
    min-height: 48px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    cursor: pointer;
    -webkit-transition: background-color 0.15s ease, color 0.15s ease;
    transition: background-color 0.15s ease, color 0.15s ease;
  }
  #wmdMobStatus {
    display: inline-block;
    max-width: 112px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    vertical-align: middle;
    color: #54656f;
    font-size: 12px;
  }
  .wmd-mob-nav-btn.wmd-active {
    color: #008069;
    background-color: #effdf0;
  }
  .wmd-mob-ico {
    display: block;
    font-size: 17px;
    line-height: 21px;
    margin-bottom: 2px;
  }
  .wmd-mob-badge {
    position: absolute;
    top: 4px;
    right: 12%;
    display: none;
    min-width: 16px;
    height: 16px;
    line-height: 16px;
    text-align: center;
    padding: 0 4px;
    border-radius: 8px;
    background-color: #25d366;
    color: #ffffff;
    font-size: 10px;
    font-weight: bold;
    pointer-events: none;
  }

  /* Main Content Area */
  .wmd-main {
    display: table-cell;
    vertical-align: top;
    background-color: #f0f2f5;
    color: #111b21;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    height: 100%;
  }
  .wmd-page {
    padding: 22px 24px;
    max-width: 1240px;
    margin: 0 auto;
  }
  .wmd-h1 {
    margin: 0 0 4px 0;
    font-size: 24px;
    font-weight: bold;
    color: #111b21;
  }
  .wmd-sub {
    margin: 0 0 18px 0;
    font-size: 13px;
    color: #54656f;
  }
  .wmd-runtime-banner {
    background-color: #fffbeb;
    border: 1px solid #fcd34d;
    color: #92400e;
    border-radius: 14px;
    padding: 13px 15px;
    margin-bottom: 14px;
    font-size: 13px;
  }
  .wmd-update-banner {
    background-color: #e7fce8;
    border: 1px solid #86efac;
    color: #0b4f3a;
    border-radius: 16px;
    padding: 15px;
    margin-bottom: 14px;
    font-size: 13px;
    box-shadow: 0 2px 8px rgba(0, 168, 132, 0.08);
  }
  .wmd-prog-track {
    width: 100%;
    height: 10px;
    background-color: #e2e7ec;
    border-radius: 6px;
    overflow: hidden;
    margin: 10px 0 8px 0;
  }
  .wmd-prog-fill {
    height: 10px;
    width: 0%;
    background-color: #00a884;
  }
  .wmd-step-tbl {
    width: 100%;
    border-collapse: collapse;
    margin-top: 8px;
  }
  .wmd-step-tbl td {
    padding: 6px 0;
    font-size: 12px;
    border-top: 1px solid #eef1f4;
  }
  .wmd-step-ok { color: #008069; font-weight: bold; text-align: right; }
  .wmd-step-act { color: #d97706; font-weight: bold; text-align: right; }
  .wmd-step-err { color: #dc2626; font-weight: bold; text-align: right; }
  .wmd-step-wait { color: #667781; text-align: right; }

  /* Polished Rounded KPI Cards */
  .wmd-kpi-grid {
    display: table;
    width: 100%;
    border-collapse: separate;
    border-spacing: 12px;
    margin: -12px -12px 6px -12px;
    table-layout: fixed;
  }
  .wmd-kpi-row { display: table-row; }
  .wmd-kpi-cell {
    display: table-cell;
    width: 50%;
    vertical-align: top;
    background-color: #ffffff;
    border: 1px solid #e2e7ec;
    border-radius: 16px;
    padding: 16px;
    cursor: pointer;
    box-shadow: 0 2px 8px rgba(17, 27, 33, 0.04);
    -webkit-transition: border-color 0.15s ease, box-shadow 0.15s ease;
    transition: border-color 0.15s ease, box-shadow 0.15s ease;
  }
  .wmd-kpi-cell:hover {
    border-color: #00a884;
    box-shadow: 0 4px 14px rgba(0, 168, 132, 0.10);
  }
  .wmd-kpi-tbl { display: table; width: 100%; }
  .wmd-kpi-left { display: table-cell; vertical-align: top; }
  .wmd-kpi-right {
    display: table-cell;
    width: 46px;
    vertical-align: top;
    text-align: right;
  }
  .wmd-kpi-label {
    font-size: 12px;
    color: #667781;
    margin-bottom: 5px;
  }
  .wmd-kpi-val {
    font-size: 27px;
    font-weight: bold;
    color: #111b21;
    line-height: 31px;
  }
  .wmd-kpi-foot {
    font-size: 12px;
    font-weight: bold;
    color: #008069;
    margin-top: 6px;
  }
  .wmd-kpi-foot-muted { color: #667781; font-weight: normal; }
  .wmd-chip-green, .wmd-chip-blue, .wmd-chip-amber {
    display: inline-block;
    width: 40px;
    height: 40px;
    line-height: 40px;
    text-align: center;
    border-radius: 12px;
    font-size: 18px;
  }
  .wmd-chip-green { background-color: #d9fdd3; color: #008069; }
  .wmd-chip-blue { background-color: #e0f2fe; color: #0284c7; }
  .wmd-chip-amber { background-color: #fef3c7; color: #b45309; }

  .wmd-card {
    background-color: #ffffff;
    border: 1px solid #e2e7ec;
    border-radius: 16px;
    padding: 16px;
    margin-bottom: 14px;
    box-shadow: 0 2px 8px rgba(17, 27, 33, 0.04);
  }
  .wmd-btn {
    display: inline-block;
    padding: 9px 15px;
    min-height: 40px;
    font-size: 13px;
    font-weight: bold;
    border-radius: 11px;
    border: 1px solid #d1d7db;
    background-color: #ffffff;
    color: #111b21;
    cursor: pointer;
    margin-right: 6px;
    margin-bottom: 6px;
    vertical-align: middle;
  }
  .wmd-btn:hover { background-color: #f0f2f5; }
  .wmd-btn:disabled { opacity: 0.55; cursor: default; }
  .wmd-btn-green {
    background-color: #00a884;
    border-color: #008f70;
    color: #ffffff;
  }
  .wmd-btn-green:hover { background-color: #008069; }
  .wmd-btn-danger {
    background-color: #ffffff;
    border-color: #fca5a5;
    color: #dc2626;
  }
  .wmd-btn-danger:hover { background-color: #fef2f2; }
  .wmd-input {
    width: 100%;
    min-height: 42px;
    padding: 9px 13px;
    border: 1px solid #d1d7db;
    border-radius: 12px;
    background-color: #ffffff;
    color: #111b21;
    font-size: 14px;
  }
  .wmd-row-form {
    display: table;
    width: 100%;
    table-layout: fixed;
  }
  .wmd-row-form-in {
    display: table-cell;
    vertical-align: middle;
  }
  .wmd-row-form-btn {
    display: table-cell;
    width: 156px;
    padding-left: 8px;
    vertical-align: middle;
  }

  /* Toast Notification Bar */
  .wmd-toast {
    display: none;
    position: fixed;
    left: 50%;
    bottom: 22px;
    margin-left: -170px;
    width: 340px;
    max-width: 92%;
    z-index: 9850;
    padding: 11px 16px;
    border-radius: 14px;
    font-size: 13px;
    font-weight: bold;
    text-align: center;
    background-color: #ffffff;
    color: #111b21;
    border: 1px solid #d1d7db;
    box-shadow: 0 8px 24px rgba(17, 27, 33, 0.16);
  }
  .wmd-toast-ok { background-color: #008069; border-color: #006c58; color: #ffffff; }
  .wmd-toast-err { background-color: #dc2626; border-color: #b91c1c; color: #ffffff; }

  /* Bot-Focused WhatsApp Messages Split Pane */
  #wmdPageMessages {
    height: 100%;
    overflow: hidden;
  }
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
    width: 326px;
    vertical-align: top;
    border-right: 1px solid #e2e7ec;
    background-color: #ffffff;
    overflow: hidden;
  }
  .wmd-chat-search-box {
    padding: 10px 12px 10px 12px;
    background-color: #ffffff;
    border-bottom: 1px solid #eef1f4;
  }
  .wmd-chat-head-tbl {
    display: table;
    width: 100%;
    table-layout: fixed;
    margin-bottom: 8px;
  }
  .wmd-chat-head-l {
    display: table-cell;
    vertical-align: middle;
    font-size: 18px;
    font-weight: bold;
    color: #111b21;
  }
  .wmd-chat-head-r {
    display: table-cell;
    width: 112px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-conn-pill {
    display: inline-block;
    padding: 3px 9px;
    border-radius: 12px;
    background-color: #f0f2f5;
    border: 1px solid #e2e7ec;
    color: #54656f;
    font-size: 11px;
    font-weight: bold;
    white-space: nowrap;
  }
  .wmd-conn-pill-on {
    background-color: #d9fdd3;
    border-color: #a9e5a0;
    color: #008069;
  }
  .wmd-chat-search-tbl {
    display: table;
    width: 100%;
    table-layout: fixed;
  }
  .wmd-chat-search-in { display: table-cell; vertical-align: middle; }
  .wmd-chat-search-in .wmd-input {
    background-color: #f0f2f5;
    border-color: transparent;
    border-radius: 20px;
    padding: 8px 14px;
    min-height: 38px;
  }
  .wmd-chat-search-act {
    display: table-cell;
    width: 44px;
    padding-left: 6px;
    vertical-align: middle;
  }
  .wmd-icon-btn {
    display: inline-block;
    width: 40px;
    height: 40px;
    line-height: 38px;
    text-align: center;
    padding: 0;
    border-radius: 50%;
    border: 1px solid transparent;
    background-color: transparent;
    color: #54656f;
    font-size: 17px;
    font-weight: bold;
    cursor: pointer;
    vertical-align: middle;
  }
  .wmd-icon-btn:hover { background-color: #f0f2f5; color: #111b21; }
  .wmd-chat-list-wrap {
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    background-color: #ffffff;
  }
  .wmd-chat-row {
    display: table;
    width: 100%;
    table-layout: fixed;
    padding: 12px 14px;
    border-bottom: 1px solid #f0f2f5;
    cursor: pointer;
    background-color: #ffffff;
    -webkit-transition: background-color 0.14s ease;
    transition: background-color 0.14s ease;
  }
  .wmd-chat-row:hover { background-color: #f5f6f6; }
  .wmd-chat-row.wmd-chat-active { background-color: #e9f9ec; }
  .wmd-avatar-cell {
    display: table-cell;
    width: 48px;
    vertical-align: middle;
  }
  .wmd-avatar-wrap {
    display: inline-block;
    position: relative;
    width: 42px;
    height: 42px;
    vertical-align: middle;
  }
  .wmd-avatar {
    display: inline-block;
    width: 42px;
    height: 42px;
    line-height: 42px;
    text-align: center;
    border-radius: 50%;
    background-color: #00a884;
    color: #ffffff;
    font-weight: bold;
    font-size: 14px;
  }
  .wmd-avatar-dot {
    display: none;
    position: absolute;
    right: 0;
    bottom: 0;
    width: 11px;
    height: 11px;
    border-radius: 50%;
    background-color: #25d366;
    border: 2px solid #ffffff;
  }
  .wmd-chat-meta {
    display: table-cell;
    vertical-align: middle;
    padding-left: 8px;
    overflow: hidden;
  }
  .wmd-chat-top { display: table; width: 100%; table-layout: fixed; }
  .wmd-chat-top-l {
    display: table-cell;
    vertical-align: middle;
    font-size: 15px;
    font-weight: bold;
    color: #111b21;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .wmd-chat-top-r {
    display: table-cell;
    width: 54px;
    vertical-align: middle;
    text-align: right;
    font-size: 11px;
    color: #667781;
  }
  .wmd-chat-bot { display: table; width: 100%; table-layout: fixed; margin-top: 3px; }
  .wmd-chat-bot-l {
    display: table-cell;
    vertical-align: middle;
    font-size: 13px;
    color: #667781;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .wmd-chat-bot-l-unread {
    color: #111b21;
    font-weight: bold;
  }
  .wmd-chat-bot-r {
    display: table-cell;
    width: 32px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-unread-badge {
    display: inline-block;
    min-width: 20px;
    height: 20px;
    line-height: 20px;
    text-align: center;
    padding: 0 6px;
    border-radius: 10px;
    background-color: #25d366;
    color: #ffffff;
    font-size: 11px;
    font-weight: bold;
  }

  /* Conversation Area */
  .wmd-thread-col {
    display: table-cell;
    position: relative;
    vertical-align: top;
    background-color: #efeae2;
    overflow: hidden;
  }
  .wmd-thread-head {
    display: table;
    width: 100%;
    table-layout: fixed;
    height: auto;
    min-height: 62px;
    padding: 8px 12px;
    background-color: #ffffff;
    border-bottom: 1px solid #e2e7ec;
    box-shadow: 0 1px 3px rgba(17, 27, 33, 0.05);
  }
  .wmd-thread-back-cell {
    display: none;
    width: 44px;
    vertical-align: middle;
    padding-right: 2px;
  }
  .wmd-thread-head-act {
    display: table-cell;
    width: 46px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-thread-menu-cell {
    display: none;
    width: 46px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-chat-name {
    font-size: 15px;
    font-weight: bold;
    color: #111b21;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .wmd-chat-sub {
    font-size: 12px;
    color: #54656f;
    margin-top: 2px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .wmd-thread-body {
    padding: 14px 18px;
    overflow: auto;
    -webkit-overflow-scrolling: touch;
    background-color: #efeae2;
  }
  .wmd-empty-bot-card {
    max-width: 340px;
    margin: 34px auto;
    padding: 22px 20px;
    background-color: #ffffff;
    border: 1px solid #e2dfd9;
    border-radius: 18px;
    text-align: center;
    box-shadow: 0 4px 14px rgba(17, 27, 33, 0.06);
  }
  .wmd-empty-bot-title {
    font-size: 16px;
    font-weight: bold;
    color: #111b21;
    margin-top: 10px;
  }
  .wmd-empty-bot-sub {
    font-size: 13px;
    color: #54656f;
    line-height: 19px;
    margin-top: 5px;
  }
  .wmd-date-sep {
    text-align: center;
    margin: 10px 0 12px 0;
  }
  .wmd-date-pill {
    display: inline-block;
    background-color: #ffffff;
    color: #54656f;
    border: 1px solid #e2dfd9;
    border-radius: 10px;
    padding: 4px 12px;
    font-size: 11px;
    font-weight: bold;
    box-shadow: 0 1px 2px rgba(17, 27, 33, 0.06);
  }
  .wmd-bubble-row {
    margin-bottom: 9px;
    clear: both;
    text-align: left;
  }
  .wmd-bubble-row-out {
    text-align: right;
  }
  .wmd-bubble {
    display: inline-block;
    max-width: 78%;
    min-width: 76px;
    text-align: left;
    padding: 8px 12px 7px 12px;
    font-size: 14px;
    line-height: 20px;
    overflow-wrap: break-word;
    word-wrap: break-word;
    word-break: break-word;
    box-shadow: 0 1px 2px rgba(17, 27, 33, 0.10);
    vertical-align: top;
  }
  .wmd-bubble-in {
    background-color: #ffffff;
    color: #111b21;
    border: 1px solid #e6e2dc;
    border-radius: 4px 14px 14px 14px;
  }
  .wmd-bubble-out {
    background-color: #d9fdd3;
    color: #111b21;
    border: 1px solid #bfe6b8;
    border-radius: 14px 4px 14px 14px;
  }
  .wmd-bubble-sticker {
    background-color: transparent !important;
    border: 0 !important;
    box-shadow: none !important;
    padding: 2px 4px !important;
  }
  .wmd-bubble-text {
    white-space: pre-wrap;
    color: #111b21;
    overflow-wrap: break-word;
    word-wrap: break-word;
    word-break: break-word;
  }
  .wmd-quote-box {
    border-left: 3px solid #00a884;
    background-color: rgba(17, 27, 33, 0.04);
    border-radius: 8px;
    padding: 5px 8px;
    margin-bottom: 6px;
    font-size: 12px;
    color: #54656f;
    cursor: pointer;
    max-width: 100%;
    overflow: hidden;
    overflow-wrap: break-word;
    word-wrap: break-word;
    word-break: break-word;
  }
  .wmd-quote-sender {
    font-size: 11px;
    font-weight: bold;
    color: #008069;
    margin-bottom: 1px;
  }
  .wmd-bubble-flash {
    border: 2px solid #00a884 !important;
  }
  .wmd-reply-bar {
    display: table;
    width: 100%;
    table-layout: fixed;
    background-color: #f7f8fa;
    border-top: 1px solid #e2e7ec;
    border-left: 4px solid #00a884;
    padding: 7px 12px;
  }
  .wmd-reply-bar-main {
    display: table-cell;
    vertical-align: middle;
    padding-right: 8px;
  }
  .wmd-reply-bar-title {
    font-size: 11px;
    font-weight: bold;
    color: #008069;
  }
  .wmd-reply-bar-text {
    font-size: 12px;
    color: #54656f;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .wmd-reply-bar-close {
    display: table-cell;
    width: 44px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-bubble-foot {
    text-align: right;
    font-size: 11px;
    line-height: 14px;
    color: #667781;
    margin-top: 4px;
    white-space: nowrap;
  }
  .wmd-tick { color: #667781; font-weight: bold; }
  .wmd-tick-read { color: #53bdeb; font-weight: bold; }
  .wmd-rx-row { margin-top: 3px; }
  .wmd-rx-pill {
    display: inline-block;
    background-color: #ffffff;
    border: 1px solid #d1d7db;
    border-radius: 12px;
    padding: 1px 7px;
    font-size: 12px;
    margin-right: 3px;
    color: #111b21;
    box-shadow: 0 1px 2px rgba(17, 27, 33, 0.08);
  }
  .wmd-msg-actions {
    margin-top: 3px;
    padding-top: 3px;
    border-top: 1px solid rgba(17, 27, 33, 0.06);
    text-align: left;
    white-space: nowrap;
  }
  .wmd-msg-act-btn {
    display: inline-block;
    background: transparent;
    border: 0;
    padding: 3px 6px;
    min-height: 28px;
    font-size: 11px;
    color: #54656f;
    cursor: pointer;
    border-radius: 6px;
  }
  .wmd-msg-act-btn:hover {
    background-color: rgba(17, 27, 33, 0.07);
    color: #111b21;
  }

  /* Emoji Popover (Light Card, Pure CSS2) */
  .wmd-emoji-picker {
    display: none;
    position: absolute;
    left: 10px;
    right: 10px;
    bottom: 68px;
    max-width: 340px;
    z-index: 9600;
    background-color: #ffffff;
    border: 1px solid #d9dfe5;
    border-radius: 16px;
    padding: 10px;
    box-shadow: 0 8px 24px rgba(17, 27, 33, 0.14);
  }
  .wmd-emoji-head {
    font-size: 11px;
    font-weight: bold;
    color: #667781;
    margin-bottom: 6px;
    padding-left: 4px;
  }
  .wmd-emoji-btn {
    display: inline-block;
    width: 38px;
    height: 38px;
    line-height: 38px;
    text-align: center;
    padding: 0;
    margin: 2px;
    border: 0;
    border-radius: 10px;
    background-color: transparent;
    font-size: 20px;
    cursor: pointer;
  }
  .wmd-emoji-btn:hover {
    background-color: #f0f2f5;
  }

  /* Rounded Pill Bottom Composer */
  .wmd-composer {
    display: table;
    width: 100%;
    table-layout: fixed;
    height: auto;
    min-height: 62px;
    background-color: #efeae2;
    padding: 6px 10px 8px 10px;
  }
  .wmd-composer-pill-cell {
    display: table-cell;
    vertical-align: middle;
    padding-right: 8px;
  }
  .wmd-composer-pill {
    display: table;
    width: 100%;
    table-layout: fixed;
    background-color: #ffffff;
    border: 1px solid #e2dfd9;
    border-radius: 26px;
    padding: 3px 6px;
    box-shadow: 0 1px 4px rgba(17, 27, 33, 0.08);
  }
  .wmd-composer-emoji {
    display: table-cell;
    width: 40px;
    vertical-align: middle;
  }
  .wmd-composer-attach {
    display: table-cell;
    width: 40px;
    vertical-align: middle;
  }
  .wmd-composer-in {
    display: table-cell;
    vertical-align: middle;
    padding: 0 4px;
  }
  .wmd-composer-in .wmd-input {
    border: 0;
    background-color: transparent;
    min-height: 38px;
    padding: 7px 6px;
    border-radius: 0;
    outline: none;
  }
  .wmd-composer-in .wmd-input:focus {
    outline: none !important;
    box-shadow: none !important;
  }
  .wmd-composer-btn {
    display: table-cell;
    width: 48px;
    vertical-align: middle;
    text-align: right;
  }
  .wmd-send-fab {
    display: inline-block;
    width: 46px;
    height: 46px;
    line-height: 44px;
    text-align: center;
    padding: 0;
    border: 0;
    border-radius: 50%;
    background-color: #00a884;
    color: #ffffff;
    font-size: 18px;
    font-weight: bold;
    cursor: pointer;
    box-shadow: 0 2px 6px rgba(0, 168, 132, 0.30);
    vertical-align: middle;
  }
  .wmd-send-fab:hover { background-color: #008069; }
  .wmd-send-fab:disabled { opacity: 0.55; cursor: default; }

  /* Media inside bubbles */
  .wmd-media-img {
    display: block;
    max-width: 260px;
    max-height: 240px;
    width: auto;
    height: auto;
    border-radius: 10px;
    margin-bottom: 5px;
    cursor: pointer;
    border: 1px solid rgba(17, 27, 33, 0.10);
    background-color: #f7f8fa;
  }
  .wmd-sticker-img {
    display: block;
    max-width: 148px;
    max-height: 148px;
    margin-bottom: 3px;
    cursor: pointer;
  }
  .wmd-media-audio {
    display: block;
    width: 240px;
    max-width: 100%;
    margin: 4px 0;
  }
  .wmd-media-video {
    display: block;
    max-width: 280px;
    max-height: 220px;
    width: 100%;
    border-radius: 10px;
    background-color: #000000;
    margin-bottom: 5px;
  }
  .wmd-doc-card {
    background-color: rgba(17, 27, 33, 0.04);
    border: 1px solid rgba(17, 27, 33, 0.08);
    border-radius: 10px;
    padding: 9px 11px;
    color: #111b21;
    font-size: 13px;
    margin-bottom: 4px;
    min-width: 180px;
    max-width: 100%;
    overflow-wrap: break-word;
    word-wrap: break-word;
    word-break: break-word;
  }
  .wmd-qr-img {
    display: inline-block;
    width: 224px;
    height: auto;
    max-width: 100%;
    background-color: #ffffff;
    padding: 12px;
    border: 1px solid #d9dfe5;
    border-radius: 14px;
    box-shadow: 0 2px 10px rgba(17, 27, 33, 0.06);
    image-rendering: pixelated;
  }
  .wmd-qr-retry-wrap { margin-top: 10px; }
  .wmd-chat-error {
    padding: 20px 14px;
    text-align: center;
    font-size: 13px;
    color: #dc2626;
  }
  .wmd-poll-opt {
    display: block;
    background-color: #ffffff;
    border: 1px solid #d9dfe5;
    border-radius: 8px;
    padding: 5px 9px;
    margin-top: 4px;
    font-size: 12px;
    color: #111b21;
  }
  .wmd-media-link {
    display: inline-block;
    font-size: 12px;
    font-weight: bold;
    color: #008069;
    text-decoration: none;
    margin-top: 3px;
    margin-right: 10px;
    cursor: pointer;
    background: transparent;
    border: 0;
    padding: 0;
  }
  .wmd-media-link:hover { text-decoration: underline; }

  /* Contacts Table */
  .wmd-table-scroll {
    width: 100%;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
  }
  .wmd-table {
    width: 100%;
    border-collapse: collapse;
    background-color: #ffffff;
  }
  .wmd-table th {
    text-align: left;
    font-size: 12px;
    color: #667781;
    padding: 11px 13px;
    border-bottom: 1px solid #e2e7ec;
    background-color: #f7f8fa;
    white-space: nowrap;
  }
  .wmd-table td {
    padding: 11px 13px;
    border-bottom: 1px solid #f0f2f5;
    font-size: 13px;
    color: #111b21;
    vertical-align: middle;
  }

  /* Settings Split Menu */
  .wmd-settings-tbl {
    display: table;
    width: 100%;
    border-collapse: separate;
    border-spacing: 14px;
    margin: -14px;
    table-layout: fixed;
  }
  .wmd-settings-nav {
    display: table-cell;
    width: 214px;
    vertical-align: top;
    background-color: #ffffff;
    border: 1px solid #e2e7ec;
    border-radius: 16px;
    padding: 8px 0;
    box-shadow: 0 2px 8px rgba(17, 27, 33, 0.04);
  }
  .wmd-set-btn {
    display: block;
    width: 100%;
    text-align: left;
    background-color: transparent;
    border: 0;
    border-left: 3px solid transparent;
    padding: 12px 15px;
    font-size: 14px;
    color: #54656f;
    cursor: pointer;
  }
  .wmd-set-btn.wmd-set-active {
    background-color: #e9f9ec;
    border-left: 3px solid #00a884;
    color: #008069;
    font-weight: bold;
  }
  .wmd-settings-body { display: table-cell; vertical-align: top; }
  .wmd-status-box {
    background-color: #f7f8fa;
    border: 1px solid #e2e7ec;
    border-radius: 14px;
    padding: 14px;
    margin-bottom: 12px;
  }
  .wmd-pair-code {
    display: inline-block;
    font-family: "Courier New", monospace;
    font-size: 24px;
    font-weight: bold;
    letter-spacing: 3px;
    background-color: #d9fdd3;
    color: #008069;
    padding: 10px 18px;
    border-radius: 12px;
    margin-top: 8px;
    max-width: 100%;
    word-break: break-all;
  }
  .wmd-pair-steps {
    display: table;
    width: 100%;
    table-layout: fixed;
    margin: 8px 0 12px 0;
  }
  .wmd-pair-step {
    display: table-cell;
    text-align: center;
    vertical-align: top;
    font-size: 11px;
    color: #667781;
  }
  .wmd-step-dot {
    display: inline-block;
    width: 28px;
    height: 28px;
    line-height: 28px;
    border-radius: 14px;
    background-color: #e2e7ec;
    color: #54656f;
    font-weight: bold;
    margin-bottom: 4px;
  }
  .wmd-step-dot-done { background-color: #00a884; color: #ffffff; }
  .wmd-step-dot-act {
    background-color: #d9fdd3;
    color: #008069;
    border: 1px solid #00a884;
  }

  /* Lightbox */
  .wmd-lightbox {
    display: none;
    position: fixed;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 9900;
    background-color: rgba(17, 27, 33, 0.94);
    text-align: center;
    padding: 16px;
    padding-top: 16px;
    padding-top: calc(16px + env(safe-area-inset-top));
    padding-bottom: 16px;
    padding-bottom: calc(16px + env(safe-area-inset-bottom));
    overflow: auto;
  }
  .wmd-lightbox img {
    max-width: 94%;
    max-height: 78%;
    margin-top: 16px;
    border-radius: 10px;
  }
  @-webkit-keyframes wmdSlideIn {
    from { opacity: 0.72; -webkit-transform: translateX(18px); }
    to { opacity: 1; -webkit-transform: translateX(0); }
  }
  @keyframes wmdSlideIn {
    from { opacity: 0.72; transform: translateX(18px); }
    to { opacity: 1; transform: translateX(0); }
  }
  @-webkit-keyframes wmdDrawerSlideIn {
    from { -webkit-transform: translateX(-100%); }
    to { -webkit-transform: translateX(0); }
  }
  @keyframes wmdDrawerSlideIn {
    from { transform: translateX(-100%); }
    to { transform: translateX(0); }
  }
  @-webkit-keyframes wmdFadeIn {
    from { opacity: 0; }
    to { opacity: 1; }
  }
  @keyframes wmdFadeIn {
    from { opacity: 0; }
    to { opacity: 1; }
  }
  .wmd-head-tbl { display: table; width: 100%; margin-bottom: 14px; }
  .wmd-head-l { display: table-cell; vertical-align: middle; }
  .wmd-head-r { display: table-cell; text-align: right; vertical-align: middle; }
  .wmd-saved-cell { width: 120px; padding-left: 10px; font-size: 13px; color: #3b4a54; }

  /* Tablet Refinements (769px - 1024px) */
  @media (min-width: 769px) and (max-width: 1024px) {
    .wmd-sidebar { width: 192px; }
    .wmd-chat-list-col { width: 268px; }
    .wmd-settings-nav { width: 180px; }
    .wmd-page { padding: 16px; }
  }

  /* Mobile Layout (<= 768px) — Overlay Side Drawer + Full-Screen Chat Experience */
  @media (max-width: 768px) {
    .wmd-sidebar { display: none; }
    .wmd-mob-topbar { display: block; }
    .wmd-mob-botnav { display: block; }
    .wmd-shell, .wmd-main {
      display: block;
      width: 100%;
      height: 100%;
    }
    .wmd-main {
      padding-top: 56px;
      padding-top: calc(56px + env(safe-area-inset-top));
      padding-bottom: 58px;
      padding-bottom: calc(58px + env(safe-area-inset-bottom));
      overflow-y: auto;
      overflow-x: hidden;
    }
    #waFullscreenOverlay.wmd-thread-active .wmd-mob-topbar,
    #waFullscreenOverlay.wmd-thread-active .wmd-mob-botnav {
      display: none;
    }
    #waFullscreenOverlay.wmd-thread-active .wmd-main {
      padding-top: 0px;
      padding-bottom: 0px;
      overflow: hidden;
    }
    #waFullscreenOverlay.wmd-thread-active .wmd-thread-head {
      padding-top: 6px;
      padding-top: calc(6px + env(safe-area-inset-top));
    }
    #waFullscreenOverlay.wmd-thread-active .wmd-composer {
      padding-bottom: 8px;
      padding-bottom: calc(8px + env(safe-area-inset-bottom));
    }
    #waFullscreenOverlay.wmd-thread-active .wmd-emoji-picker {
      bottom: 70px;
      bottom: calc(70px + env(safe-area-inset-bottom));
    }
    #waFullscreenOverlay.wmd-thread-active .wmd-toast {
      bottom: 74px;
      bottom: calc(74px + env(safe-area-inset-bottom));
    }
    .wmd-page { padding: 14px 12px 24px 12px; }
    .wmd-card { overflow-wrap: break-word; word-wrap: break-word; }
    #wmdEngineVersionMeta, #wmdDiagSummary, #wmdStorageInfo { overflow-wrap: break-word; word-wrap: break-word; word-break: break-word; }
    .wmd-lightbox img { max-height: 70%; }
    .wmd-h1 { font-size: 20px; }
    .wmd-sub { font-size: 12px; margin-bottom: 12px; }
    .wmd-kpi-grid {
      border-spacing: 8px;
      margin: -8px -8px 4px -8px;
    }
    .wmd-kpi-cell { padding: 13px; border-radius: 14px; }
    .wmd-kpi-val { font-size: 22px; line-height: 26px; }
    .wmd-chip-green, .wmd-chip-blue, .wmd-chip-amber {
      width: 34px; height: 34px; line-height: 34px; font-size: 15px;
    }
    .wmd-btn {
      padding: 10px 12px;
      min-height: 44px;
      font-size: 13px;
    }
    .wmd-input {
      font-size: 16px;
      min-height: 44px;
    }
    .wmd-icon-btn {
      width: 44px;
      height: 44px;
      line-height: 42px;
    }
    .wmd-composer-emoji, .wmd-composer-attach { width: 42px; }
    .wmd-composer-emoji .wmd-icon-btn,
    .wmd-composer-attach .wmd-icon-btn {
      width: 40px;
      height: 40px;
      line-height: 38px;
    }
    .wmd-composer-in .wmd-input { font-size: 16px; min-height: 40px; }
    .wmd-row-form, .wmd-row-form-in, .wmd-row-form-btn {
      display: block;
      width: 100%;
      padding-left: 0;
    }
    .wmd-row-form-btn { margin-top: 8px; }
    /* Mobile Chat List <-> Full-Screen Thread Toggle */
    #wmdPageMessages { overflow-x: hidden; }
    .wmd-msg-split,
    .wmd-chat-list-col,
    .wmd-thread-col {
      display: block;
      width: 100%;
      height: 100%;
      border-right: 0;
      overflow: hidden;
    }
    .wmd-thread-col { display: none; }
    #wmdPageMessages.wmd-mob-thread-open .wmd-chat-list-col { display: none; }
    #wmdPageMessages.wmd-mob-thread-open .wmd-thread-col {
      display: block;
      -webkit-animation: wmdSlideIn 0.16s ease-out;
      animation: wmdSlideIn 0.16s ease-out;
    }
    .wmd-chat-row { padding: 12px 12px; }
    .wmd-thread-head { padding: 6px 6px; }
    .wmd-thread-back-cell { display: table-cell; width: 44px; }
    .wmd-thread-head-act { width: 44px; }
    .wmd-thread-menu-cell { display: table-cell; width: 44px; }
    .wmd-thread-body { padding: 10px 10px; overflow-x: hidden; }
    .wmd-bubble { max-width: 86%; font-size: 14px; }
    .wmd-msg-actions { white-space: normal; }
    .wmd-msg-act-btn { min-height: 36px; padding: 6px 8px; font-size: 12px; }
    .wmd-media-link { padding: 6px 0; min-height: 32px; line-height: 20px; }
    .wmd-composer { padding: 6px 8px; }
    .wmd-composer-pill-cell { padding-right: 6px; }
    .wmd-composer-btn { width: 46px; }
    .wmd-send-fab { width: 44px; height: 44px; line-height: 42px; font-size: 17px; }
    .wmd-media-img { max-width: 100%; max-height: 240px; }
    .wmd-media-video { max-width: 100%; max-height: 220px; }
    .wmd-media-audio { width: 100%; max-width: 240px; }
    .wmd-doc-card { min-width: 0; max-width: 100%; }
    .wmd-table th, .wmd-table td { padding: 8px 8px; }
    /* Mobile Settings stacked with horizontal pill tabs */
    .wmd-settings-tbl, .wmd-settings-nav, .wmd-settings-body {
      display: block;
      width: 100%;
      margin: 0;
      border-spacing: 0;
    }
    .wmd-settings-nav {
      white-space: nowrap;
      overflow-x: auto;
      -webkit-overflow-scrolling: touch;
      padding: 6px;
      margin-bottom: 12px;
    }
    .wmd-set-btn {
      display: inline-block;
      width: auto;
      border-left: 0;
      border-bottom: 3px solid transparent;
      padding: 9px 12px;
      font-size: 13px;
    }
    .wmd-set-btn.wmd-set-active {
      border-left: 0;
      border-bottom: 3px solid #00a884;
      border-radius: 8px;
    }
    .wmd-head-tbl, .wmd-head-l, .wmd-head-r {
      display: block;
      width: 100%;
      text-align: left;
    }
    .wmd-head-r { margin-top: 8px; }
    .wmd-col-hide-mob { display: none; }
    .wmd-toast {
      bottom: 70px;
      bottom: calc(70px + env(safe-area-inset-bottom));
      left: 4%;
      margin-left: 0;
      width: 92%;
    }
  }
  /* Compact phones (<= 412px: Pixel, iPhone, Galaxy) */
  @media (max-width: 412px) {
    .wmd-bubble { max-width: 88%; padding: 8px 10px 6px 10px; }
    .wmd-mob-exit-btn { padding: 7px 8px; font-size: 11px; }
    .wmd-mob-top-r { width: 78px; }
  }
  /* Extra-narrow phones (<= 380px) */
  @media (max-width: 380px) {
    .wmd-kpi-grid, .wmd-kpi-row, .wmd-kpi-cell {
      display: block;
      width: 100%;
      margin: 0 0 8px 0;
      border-spacing: 0;
    }
    .wmd-saved-cell { width: 96px; font-size: 12px; padding-left: 6px; }
    .wmd-pair-code { font-size: 20px; letter-spacing: 2px; padding: 8px 10px; }
    .wmd-qr-img { width: 196px; padding: 10px; }
    .wmd-drawer { width: 264px; max-width: 86%; }
  }
  /* Very small phones (<= 360px / 320px) */
  @media (max-width: 360px) {
    .wmd-page { padding: 12px 10px 22px 10px; }
    .wmd-mob-topbar { padding: 0 4px; }
    .wmd-mob-menu-cell { width: 44px; }
    .wmd-mob-top-r { width: 66px; }
    .wmd-mob-exit-btn { padding: 6px 7px; font-size: 11px; }
    .wmd-mob-nav-btn { font-size: 9px; padding: 4px 1px; }
    .wmd-mob-ico { font-size: 15px; line-height: 18px; }
    #wmdMobStatus { max-width: 56px; font-size: 11px; }
    .wmd-thread-head { padding: 5px 4px; }
    .wmd-bubble { max-width: 90%; }
    .wmd-composer { padding: 5px 6px; }
    .wmd-composer-emoji, .wmd-composer-attach { width: 36px; }
    .wmd-composer-emoji .wmd-icon-btn,
    .wmd-composer-attach .wmd-icon-btn {
      width: 36px;
      height: 36px;
      line-height: 34px;
      font-size: 15px;
    }
    .wmd-send-fab { width: 42px; height: 42px; line-height: 40px; }
    .wmd-composer-btn { width: 44px; }
    .wmd-emoji-btn { width: 34px; height: 34px; line-height: 34px; font-size: 18px; }
  }
  /* Smart TV / Large Screen overscan-safe scaling (>= 1400px) */
  @media (min-width: 1400px) {
    .wmd-sidebar { width: 268px; padding: 22px 14px; }
    .wmd-nav-btn { font-size: 16px; padding: 14px 14px; }
    .wmd-page { padding: 28px 36px; max-width: 1600px; }
    .wmd-h1 { font-size: 30px; }
    .wmd-sub { font-size: 16px; }
    .wmd-btn { font-size: 15px; padding: 12px 18px; min-height: 46px; }
    .wmd-input { font-size: 16px; min-height: 46px; }
    .wmd-bubble { font-size: 16px; line-height: 23px; }
    .wmd-chat-list-col { width: 390px; }
    .wmd-chat-name { font-size: 17px; }
    .wmd-chat-top-l { font-size: 16px; }
    .wmd-chat-bot-l { font-size: 14px; }
  }
  """

  const val HTML: String = """
  <!-- Full-Screen W-MD WhatsApp Light Theme Overlay (Mobile Drawer, Tablet, Desktop & TV) -->
  <div id="waFullscreenOverlay" role="dialog" aria-label="WhatsApp Web Interface">
    <!-- Mobile Top Bar (Light) -->
    <div class="wmd-mob-topbar">
      <div class="wmd-mob-top-tbl">
        <div class="wmd-mob-menu-cell">
          <button type="button" class="wmd-menu-btn" id="wmdMobMenuBtn" title="Open menu" aria-label="Open navigation menu">&#9776;</button>
        </div>
        <div class="wmd-mob-top-l">
          <span class="wmd-logo-box" style="width:32px;height:32px;line-height:32px;font-size:14px;margin-right:7px;vertical-align:middle;">&#9993;<span class="wmd-logo-dot" id="wmdMobBotDot"></span></span>
          <span style="font-size:15px;font-weight:bold;color:#111b21;vertical-align:middle;">W-MD Bot</span>
          <span class="wmd-dot" id="wmdMobDot" style="margin-left:7px;"></span>
          <span id="wmdMobStatus">Checking&#8230;</span>
        </div>
        <div class="wmd-mob-top-r">
          <button type="button" class="wmd-mob-exit-btn" id="wmdMobExitBtn" aria-label="Exit to LAN FileBox">&#8592; Exit</button>
        </div>
      </div>
    </div>

    <!-- Mobile Overlay Side Drawer Backdrop (z-index: 9700) -->
    <div class="wmd-drawer-backdrop" id="wmdDrawerBackdrop" aria-hidden="true"></div>

    <!-- Mobile Overlay Side Drawer (z-index: 9750, strictly position: fixed) -->
    <div class="wmd-drawer" id="wmdDrawer" role="dialog" aria-modal="true" aria-label="WhatsApp navigation menu">
      <div class="wmd-drawer-head">
        <div class="wmd-drawer-head-l">
          <div style="display:table;width:100%;">
            <div class="wmd-brand-logo-cell"><span class="wmd-logo-box">&#9993;<span class="wmd-logo-dot" id="wmdDrawerLogoDot"></span></span></div>
            <div class="wmd-brand-text">
              <div class="wmd-brand-name">W-MD Bot</div>
              <div class="wmd-brand-sub">WhatsApp Manager</div>
            </div>
          </div>
        </div>
        <div class="wmd-drawer-head-r">
          <button type="button" class="wmd-icon-btn" id="wmdDrawerCloseBtn" title="Close menu" aria-label="Close navigation menu">&#10005;</button>
        </div>
      </div>

      <div class="wmd-nav-section-lbl">Navigation</div>
      <button type="button" class="wmd-drawer-nav-btn" id="wmdDrawerNavDashboard"><span class="wmd-nav-ico">&#9638;</span>Dashboard</button>
      <button type="button" class="wmd-drawer-nav-btn" id="wmdDrawerNavPair"><span class="wmd-nav-ico">&#9635;</span>Pair / QR</button>
      <button type="button" class="wmd-drawer-nav-btn wmd-active" id="wmdDrawerNavMessages"><span class="wmd-nav-ico">&#9993;</span>Chats<span class="wmd-nav-badge" id="wmdDrawerUnreadBadge">0</span></button>
      <button type="button" class="wmd-drawer-nav-btn" id="wmdDrawerNavContacts"><span class="wmd-nav-ico">&#9787;</span>Contacts</button>
      <button type="button" class="wmd-drawer-nav-btn" id="wmdDrawerNavStatuses"><span class="wmd-nav-ico">&#9673;</span>Statuses</button>
      <button type="button" class="wmd-drawer-nav-btn" id="wmdDrawerNavSettings"><span class="wmd-nav-ico">&#9881;</span>Settings</button>

      <div class="wmd-drawer-divider"></div>
      <div class="wmd-nav-section-lbl">Connection status</div>
      <div class="wmd-conn-card" style="margin-top:4px;">
        <span class="wmd-dot" id="wmdDrawerConnDot"></span>
        <span class="wmd-conn-title" id="wmdDrawerConnTitle">Checking&#8230;</span>
        <div class="wmd-conn-sub" id="wmdDrawerConnSub">127.0.0.1 host engine</div>
      </div>

      <button type="button" class="wmd-exit-btn" id="wmdDrawerExitBtn" aria-label="Exit to LAN FileBox" style="margin-top:14px;">&#8592; Exit to LAN FileBox</button>
    </div>

    <div class="wmd-shell">
      <!-- Desktop / Tablet Light Sidebar -->
      <div class="wmd-sidebar" id="wmdSidebar">
        <div class="wmd-brand-tbl">
          <div class="wmd-brand-logo-cell"><span class="wmd-logo-box">&#9993;<span class="wmd-logo-dot" id="wmdLogoDot"></span></span></div>
          <div class="wmd-brand-text">
            <div class="wmd-brand-name">W-MD Bot</div>
            <div class="wmd-brand-sub">WhatsApp Manager</div>
          </div>
        </div>

        <div class="wmd-nav-section-lbl">Menu</div>
        <button type="button" class="wmd-nav-btn wmd-active" id="wmdNavDashboard"><span class="wmd-nav-ico">&#9638;</span><span class="wmd-nav-label">Dashboard</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavPair"><span class="wmd-nav-ico">&#9635;</span><span class="wmd-nav-label">Pair / QR</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavMessages"><span class="wmd-nav-ico">&#9993;</span><span class="wmd-nav-label">Chats</span><span class="wmd-nav-badge" id="wmdNavUnreadBadge">0</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavContacts"><span class="wmd-nav-ico">&#9787;</span><span class="wmd-nav-label">Contacts</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavStatuses"><span class="wmd-nav-ico">&#9673;</span><span class="wmd-nav-label">Statuses</span></button>
        <button type="button" class="wmd-nav-btn" id="wmdNavSettings"><span class="wmd-nav-ico">&#9881;</span><span class="wmd-nav-label">Settings</span></button>

        <div class="wmd-conn-card">
          <span class="wmd-dot" id="wmdConnDot"></span>
          <span class="wmd-conn-text">
            <span class="wmd-conn-title" id="wmdConnTitle">Checking&#8230;</span>
            <div class="wmd-conn-sub" id="wmdConnSub">127.0.0.1 host engine</div>
          </span>
        </div>

        <button type="button" class="wmd-exit-btn" id="wmdExitBtn" aria-label="Exit to LAN FileBox">&#8592; <span class="wmd-exit-label">Exit to LAN FileBox</span></button>
        <button type="button" class="wmd-collapse-btn" id="wmdCollapseBtn" title="Toggle sidebar" aria-label="Toggle sidebar">&lsaquo;</button>
      </div>

      <div class="wmd-main" id="wmdMainArea">
        <!-- W-MD: DASHBOARD -->
        <div id="wmdPageDashboard" class="wmd-page">
          <h1 class="wmd-h1">Dashboard</h1>
          <p class="wmd-sub">Local WhatsApp bot status, quick controls, and live activity.</p>

          <div id="wmdUpdateCard" class="wmd-update-banner" style="display:none;">
            <div style="font-weight:bold;font-size:14px;margin-bottom:4px;">UPDATE AVAILABLE</div>
            <div id="wmdUpdateText" style="margin-bottom:10px;"></div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdUpdateNowBtn">UPDATE NOW</button>
            <button type="button" class="wmd-btn" id="wmdUpdateLaterBtn">LATER</button>
          </div>

          <div id="wmdNotInstalledCard" class="wmd-card" style="display:none;">
            <div id="wmdNotInstalledTitle" style="font-size:16px;font-weight:bold;color:#111b21;margin-bottom:6px;">WHATSAPP ENGINE NOT INSTALLED</div>
            <div style="font-size:13px;color:#54656f;margin-bottom:10px;">Install the local WhatsApp runtime to enable WhatsApp connectivity on this device.</div>
            <div id="wmdDeviceMetaLine" style="font-size:12px;color:#54656f;font-family:monospace;margin-bottom:10px;"></div>
            <div id="wmdInstallErrorBox" class="wmd-runtime-banner" style="display:none;background-color:#fef2f2;border-color:#fca5a5;color:#991b1b;"></div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdInstallStartBtn">INSTALL &amp; START</button>
          </div>

          <div id="wmdProgressCard" class="wmd-card" style="display:none;">
            <table style="width:100%;"><tr>
              <td style="font-size:15px;font-weight:bold;color:#111b21;">WHATSAPP ENGINE SETUP</td>
              <td id="wmdProgPctLabel" style="text-align:right;font-family:monospace;font-weight:bold;color:#008069;">[ 0% ]</td>
            </tr></table>
            <div id="wmdProgOpLabel" style="font-size:13px;color:#54656f;margin-top:4px;">Preparing&#8230;</div>
            <div class="wmd-prog-track"><div class="wmd-prog-fill" id="wmdProgFill"></div></div>
            <div id="wmdProgBytesLabel" style="font-size:11px;color:#667781;font-family:monospace;"></div>
            <table class="wmd-step-tbl" id="wmdProgStepsTbl"></table>
            <div style="margin-top:10px;">
              <button type="button" class="wmd-btn wmd-btn-danger" id="wmdCancelSetupBtn">Cancel Setup</button>
            </div>
          </div>

          <div id="wmdRuntimeBannerDash" class="wmd-runtime-banner" style="display:none;"></div>

          <div class="wmd-kpi-grid">
            <div class="wmd-kpi-row">
              <div class="wmd-kpi-cell" tabindex="0" id="wmdKpiChatsCard">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Active Chats</div>
                    <div class="wmd-kpi-val" id="wmdKpiChats">0</div>
                    <div class="wmd-kpi-foot" id="wmdKpiChatsFoot">Open Chats</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-green">&#9993;</span></div>
                </div>
              </div>
              <div class="wmd-kpi-cell" tabindex="0" id="wmdKpiContactsCard">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Contacts</div>
                    <div class="wmd-kpi-val" id="wmdKpiContacts">0</div>
                    <div class="wmd-kpi-foot wmd-kpi-foot-muted" id="wmdKpiContactsSub">0 saved</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-blue">&#9787;</span></div>
                </div>
              </div>
            </div>
            <div class="wmd-kpi-row">
              <div class="wmd-kpi-cell" tabindex="0" id="wmdKpiStatusesCard">
                <div class="wmd-kpi-tbl">
                  <div class="wmd-kpi-left">
                    <div class="wmd-kpi-label">Statuses (24h)</div>
                    <div class="wmd-kpi-val" id="wmdKpiStatuses">0</div>
                    <div class="wmd-kpi-foot wmd-kpi-foot-muted">Auto-view OFF</div>
                  </div>
                  <div class="wmd-kpi-right"><span class="wmd-chip-amber">&#9719;</span></div>
                </div>
              </div>
              <div class="wmd-kpi-cell" tabindex="0" id="wmdKpiPairCard">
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
            <div style="font-size:15px;font-weight:bold;color:#111b21;margin-bottom:6px;">Engine Controls</div>
            <div id="wmdEngineVersionMeta" style="font-size:12px;color:#54656f;font-family:monospace;margin-bottom:10px;line-height:18px;"></div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdDashStartBtn">START WHATSAPP ENGINE</button>
            <button type="button" class="wmd-btn" id="wmdDashStopBtn">STOP ENGINE</button>
            <button type="button" class="wmd-btn" id="wmdDashRestartBtn">RESTART ENGINE</button>
            <button type="button" class="wmd-btn" id="wmdDashHealthBtn">HEALTH</button>
            <button type="button" class="wmd-btn" id="wmdDashPairBtn">Link Device</button>
            <button type="button" class="wmd-btn" id="wmdDashSyncBtn">Sync Contacts</button>
            <button type="button" class="wmd-btn" id="wmdDashRepairBtn">REPAIR</button>
            <button type="button" class="wmd-btn" id="wmdDashUpdatesBtn">CHECK UPDATES</button>
            <button type="button" class="wmd-btn" id="wmdDashRefreshBtn">Refresh</button>
          </div>

          <div class="wmd-card" id="wmdDiagBox" style="display:none;border-color:#fca5a5;background-color:#fef2f2;">
            <div id="wmdDiagTitle" style="font-size:14px;font-weight:bold;color:#991b1b;margin-bottom:6px;">WHATSAPP DIAGNOSTICS</div>
            <div id="wmdDiagSummary" style="font-size:13px;color:#111b21;margin-bottom:8px;"></div>
            <pre id="wmdDiagText" style="margin:0 0 10px 0;padding:10px;background-color:#ffffff;border:1px solid #e2e7ec;border-radius:10px;font-family:monospace;font-size:11px;white-space:pre-wrap;word-wrap:break-word;max-height:280px;overflow:auto;"></pre>
            <button type="button" class="wmd-btn" id="wmdCopyDiagBtn">COPY DIAGNOSTIC REPORT</button>
          </div>
        </div>

        <!-- W-MD: PAIR / QR -->
        <div id="wmdPagePair" class="wmd-page" style="display:none;">
          <h1 class="wmd-h1">Pair / QR</h1>
          <p class="wmd-sub">Link WhatsApp using an 8-digit pairing code or live QR scan. Status refreshes automatically.</p>
          <div class="wmd-card">
            <div style="font-size:15px;font-weight:bold;color:#111b21;margin-bottom:6px;">Linking Progress</div>
            <div class="wmd-pair-steps" id="wmdPairStepsBar">
              <div class="wmd-pair-step"><div class="wmd-step-dot" id="wmdPS1">1</div><div>Engine</div></div>
              <div class="wmd-pair-step"><div class="wmd-step-dot" id="wmdPS2">2</div><div>Connect</div></div>
              <div class="wmd-pair-step"><div class="wmd-step-dot" id="wmdPS3">3</div><div>Pair</div></div>
              <div class="wmd-pair-step"><div class="wmd-step-dot" id="wmdPS4">4</div><div>Linked</div></div>
            </div>
            <div id="wmdPairGuidance" class="wmd-status-box" style="margin-bottom:10px;font-size:13px;color:#3b4a54;">Checking engine status&#8230;</div>
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdPairStartBtn">Start Engine</button>
            <button type="button" class="wmd-btn" id="wmdPairRestartBtn">Restart Engine</button>
            <button type="button" class="wmd-btn" id="wmdPairRefreshBtn">Refresh Status</button>
          </div>
          <div class="wmd-card" id="wmdPairOptionsCard">
            <div style="font-size:15px;font-weight:bold;color:#111b21;margin-bottom:4px;">Option 1: 8-Digit Pairing Code</div>
            <div style="font-size:12px;color:#54656f;margin-bottom:8px;">Phone number with country code (digits only, e.g. 256754851585).</div>
            <div class="wmd-row-form">
              <div class="wmd-row-form-in"><input type="tel" id="wmdPairTabNumberInput" class="wmd-input" placeholder="e.g. 256754851585"></div>
              <div class="wmd-row-form-btn"><button type="button" class="wmd-btn wmd-btn-green" id="wmdPairTabCodeBtn" style="width:100%;margin:0;">Get Pairing Code</button></div>
            </div>
            <div id="wmdPairTabCodeBox" style="display:none;margin-top:8px;"></div>
            <div style="border-top:1px solid #eef1f4;margin:16px 0 12px 0;padding-top:12px;">
              <div style="font-size:15px;font-weight:bold;color:#111b21;margin-bottom:6px;">Option 2: Live QR Code</div>
              <button type="button" class="wmd-btn" id="wmdPairTabQrBtn">Show Live QR Code</button>
              <div id="wmdPairTabQrBox" class="wmd-status-box" style="display:none;margin-top:10px;"></div>
            </div>
          </div>
        </div>

        <!-- W-MD: CHATS (BOT-FOCUSED LIGHT WHATSAPP LAYOUT + MOBILE SWITCH) -->
        <div id="wmdPageMessages" style="display:none;">
          <div class="wmd-msg-split">
            <div class="wmd-chat-list-col" id="wmdChatListCol">
              <div class="wmd-chat-search-box" id="wmdChatSearchBox">
                <div class="wmd-chat-head-tbl">
                  <div class="wmd-chat-head-l">Chats</div>
                  <div class="wmd-chat-head-r"><span class="wmd-conn-pill" id="wmdChatsConnPill">Offline</span></div>
                </div>
                <div class="wmd-chat-search-tbl">
                  <div class="wmd-chat-search-in"><input type="text" id="wmdChatSearchInput" class="wmd-input" placeholder="Search chats..." aria-label="Search chats" enterkeyhint="search"></div>
                  <div class="wmd-chat-search-act"><button type="button" class="wmd-icon-btn" id="wmdChatsRefreshBtn" title="Refresh chats" aria-label="Refresh chats">&#8635;</button></div>
                </div>
              </div>
              <div id="wmdChatListWrap" class="wmd-chat-list-wrap">
                <div style="padding:24px 16px;font-size:13px;color:#667781;text-align:center;">No conversations loaded yet.</div>
              </div>
            </div>

            <div class="wmd-thread-col" id="wmdThreadCol">
              <div class="wmd-thread-head" id="wmdThreadHead">
                <div class="wmd-thread-back-cell"><button type="button" class="wmd-icon-btn" id="wmdChatBackBtn" title="Back to chats" aria-label="Back to chats">&#8592;</button></div>
                <div class="wmd-avatar-cell"><span class="wmd-avatar-wrap"><span class="wmd-avatar" id="wmdThreadAvatar">WA</span><span class="wmd-avatar-dot" id="wmdThreadOnlineDot"></span></span></div>
                <div class="wmd-chat-meta">
                  <div class="wmd-chat-name" id="wmdThreadName">W-MD Bot</div>
                  <div class="wmd-chat-sub" id="wmdThreadPhone">Select a conversation</div>
                </div>
                <div class="wmd-thread-head-act"><button type="button" class="wmd-icon-btn" id="wmdThreadRefreshBtn" title="Refresh messages" aria-label="Refresh messages">&#8635;</button></div>
                <div class="wmd-thread-menu-cell"><button type="button" class="wmd-icon-btn" id="wmdThreadMenuBtn" title="Open menu" aria-label="Open navigation menu">&#9776;</button></div>
              </div>

              <div class="wmd-thread-body" id="wmdThreadBody">
                <div class="wmd-empty-bot-card">
                  <span class="wmd-logo-box" style="width:52px;height:52px;line-height:52px;font-size:24px;">&#9993;</span>
                  <div class="wmd-empty-bot-title">W-MD Bot &middot; Local WhatsApp</div>
                  <div class="wmd-empty-bot-sub">Select a conversation to view message history, photos, voice notes, videos, and documents.</div>
                </div>
              </div>

              <!-- Emoji Popover -->
              <div class="wmd-emoji-picker" id="wmdEmojiPicker" role="dialog" aria-label="Emoji picker">
                <div class="wmd-emoji-head">Quick emoji</div>
                <div id="wmdEmojiGrid"></div>
              </div>

              <div id="wmdReplyBar" class="wmd-reply-bar" style="display:none;">
                <div class="wmd-reply-bar-main">
                  <div class="wmd-reply-bar-title" id="wmdReplyTitle">Replying</div>
                  <div class="wmd-reply-bar-text" id="wmdReplyText"></div>
                </div>
                <div class="wmd-reply-bar-close">
                  <button type="button" class="wmd-icon-btn" id="wmdReplyCancelBtn" title="Cancel reply" aria-label="Cancel reply">&#10005;</button>
                </div>
              </div>

              <div class="wmd-composer" id="wmdComposer">
                <div class="wmd-composer-pill-cell">
                  <div class="wmd-composer-pill">
                    <div class="wmd-composer-emoji">
                      <button type="button" class="wmd-icon-btn" id="wmdEmojiBtn" title="Insert emoji" aria-label="Insert emoji">&#9786;</button>
                    </div>
                    <div class="wmd-composer-attach">
                      <button type="button" class="wmd-icon-btn" id="wmdAttachImgBtn" title="Attach photo, video, audio, or document" aria-label="Attach media or document">&#128206;</button>
                      <input type="file" id="wmdImgFileInput" accept="image/*,video/*,audio/*,.pdf,.doc,.docx,.txt,.zip,*/*" style="display:none;">
                    </div>
                    <div class="wmd-composer-in">
                      <input type="text" id="wmdMsgInput" class="wmd-input" placeholder="Message..." aria-label="Type a message" enterkeyhint="send">
                    </div>
                  </div>
                </div>
                <div class="wmd-composer-btn">
                  <button type="button" class="wmd-send-fab" id="wmdSendMsgBtn" title="Send message" aria-label="Send message">&#10148;</button>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- W-MD: CONTACTS -->
        <div id="wmdPageContacts" class="wmd-page" style="display:none;">
          <div class="wmd-head-tbl">
            <div class="wmd-head-l">
              <h1 class="wmd-h1">Contacts</h1>
              <p class="wmd-sub" id="wmdContactsCountSub" style="margin-bottom:0;">Personal WhatsApp contacts (0 total)</p>
            </div>
            <div class="wmd-head-r">
              <button type="button" class="wmd-btn" id="wmdContactsSyncBtn">Sync Contacts</button>
              <button type="button" class="wmd-btn wmd-btn-green" id="wmdCheckNumBtn">New Chat / Check #</button>
            </div>
          </div>
          <div class="wmd-card" style="padding:12px;">
            <table style="width:100%;table-layout:fixed;">
              <tr>
                <td><input type="text" id="wmdContactSearchInput" class="wmd-input" placeholder="Search contacts..." aria-label="Search contacts" enterkeyhint="search"></td>
                <td class="wmd-saved-cell"><label style="cursor:pointer;"><input type="checkbox" id="wmdContactsSavedOnly"> Saved only</label></td>
              </tr>
            </table>
          </div>
          <div class="wmd-card" style="padding:0;overflow:hidden;">
            <div class="wmd-table-scroll">
              <table class="wmd-table">
                <thead>
                  <tr>
                    <th>Contact</th>
                    <th>Phone</th>
                    <th class="wmd-col-hide-mob">Status</th>
                    <th style="width:74px;">Action</th>
                  </tr>
                </thead>
                <tbody id="wmdContactsBody">
                  <tr><td colspan="4" style="text-align:center;color:#667781;padding:24px;">No contacts yet</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>

        <!-- W-MD: STATUSES -->
        <div id="wmdPageStatuses" class="wmd-page" style="display:none;">
          <h1 class="wmd-h1">Statuses</h1>
          <p class="wmd-sub">24-hour status updates (auto-view &amp; auto-download OFF by default).</p>
          <div class="wmd-card">
            <div style="font-size:14px;font-weight:bold;color:#111b21;margin-bottom:8px;">Publish Text Status</div>
            <input type="text" id="wmdStatusTextInput" class="wmd-input" placeholder="Write a status update..." aria-label="Write a status update" enterkeyhint="send" style="margin-bottom:8px;">
            <button type="button" class="wmd-btn wmd-btn-green" id="wmdPostStatusBtn">Post Status</button>
            <button type="button" class="wmd-btn" id="wmdRefreshStatusBtn">Refresh Feed</button>
          </div>
          <div id="wmdStatusesList">
            <div class="wmd-card" style="text-align:center;color:#667781;">No active statuses.</div>
          </div>
        </div>

        <!-- W-MD: SETTINGS -->
        <div id="wmdPageSettings" class="wmd-page" style="display:none;">
          <h1 class="wmd-h1">Settings</h1>
          <p class="wmd-sub">Connection, engine controls, privacy defaults, and storage.</p>
          <div class="wmd-settings-tbl">
            <div class="wmd-settings-nav">
              <button type="button" class="wmd-set-btn wmd-set-active" id="wmdSetNavConnection">Connection &amp; Pairing</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavEngine">Engine &amp; Recovery</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavPrivacy">Privacy &amp; Defaults</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavStorage">Storage</button>
              <button type="button" class="wmd-set-btn" id="wmdSetNavAbout">About</button>
            </div>
            <div class="wmd-settings-body">
              <div id="wmdSetPanelConnection" class="wmd-card">
                <div style="font-size:16px;font-weight:bold;color:#111b21;margin-bottom:10px;">Device Connection</div>
                <div class="wmd-status-box">
                  <div style="font-size:15px;font-weight:bold;color:#111b21;" id="wmdSetConnLabel">Not Connected</div>
                  <div style="font-size:13px;color:#54656f;margin-top:4px;" id="wmdSetConnDesc">Connect your WhatsApp to start messaging.</div>
                </div>
                <div style="margin-bottom:10px;">
                  <button type="button" class="wmd-btn wmd-btn-green" id="wmdSetStartBtn">Start Engine</button>
                  <button type="button" class="wmd-btn" id="wmdSetStopBtn">Stop Engine</button>
                  <button type="button" class="wmd-btn" id="wmdSetQrBtn">Fetch QR Code</button>
                  <button type="button" class="wmd-btn wmd-btn-danger" id="wmdSetLogoutBtn">Log Out</button>
                </div>
                <div id="wmdQrDisplayBox" class="wmd-status-box" style="display:none;"></div>
                <div style="border-top:1px solid #eef1f4;padding-top:12px;margin-top:8px;">
                  <div style="font-size:13px;font-weight:bold;color:#111b21;margin-bottom:4px;">Phone-Number Pairing Code</div>
                  <div style="font-size:12px;color:#54656f;margin-bottom:6px;">Wait until status says ready for link, then enter digits only with country code.</div>
                  <div class="wmd-row-form">
                    <div class="wmd-row-form-in"><input type="tel" id="wmdPairNumberInput" class="wmd-input" placeholder="e.g. 256754851585"></div>
                    <div class="wmd-row-form-btn"><button type="button" class="wmd-btn wmd-btn-green" id="wmdPairRequestBtn" style="width:100%;margin:0;">Get Code</button></div>
                  </div>
                  <div id="wmdPairCodeBox" style="display:none;"></div>
                </div>
              </div>

              <div id="wmdSetPanelEngine" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;color:#111b21;margin-bottom:8px;">Engine &amp; Recovery</div>
                <div style="font-size:13px;color:#54656f;margin-bottom:12px;">Control the embedded Node.js + Baileys engine, run deep diagnostics, repair files, or check for runtime updates.</div>
                <button type="button" class="wmd-btn wmd-btn-green" id="wmdSetEngStartBtn">Start Engine</button>
                <button type="button" class="wmd-btn" id="wmdSetEngStopBtn">Stop Engine</button>
                <button type="button" class="wmd-btn" id="wmdSetEngRestartBtn">Restart Engine</button>
                <button type="button" class="wmd-btn" id="wmdSetEngHealthBtn">Run Health Diagnostics</button>
                <button type="button" class="wmd-btn" id="wmdSetEngRepairBtn">Repair Installation</button>
                <button type="button" class="wmd-btn" id="wmdSetEngUpdatesBtn">Check Updates</button>
                <div id="wmdSetEngMeta" style="margin-top:12px;font-size:12px;color:#54656f;font-family:monospace;line-height:18px;"></div>
              </div>

              <div id="wmdSetPanelPrivacy" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;color:#111b21;margin-bottom:10px;">Privacy &amp; Toolkit Defaults</div>
                <table class="wmd-table">
                  <tr><td>Personal chats only (no groups/channels)</td><td><strong style="color:#008069;">Enabled</strong></td></tr>
                  <tr><td>Full history synchronization</td><td><strong style="color:#008069;">Enabled</strong></td></tr>
                  <tr><td>Auto-download incoming media</td><td><strong>Disabled (on-demand only)</strong></td></tr>
                  <tr><td>View-once auto-save</td><td><strong>Disabled</strong></td></tr>
                  <tr><td>Auto-view statuses</td><td><strong>Disabled</strong></td></tr>
                  <tr><td>Auto-download statuses</td><td><strong>Disabled</strong></td></tr>
                  <tr><td>Loopback-only binding (127.0.0.1)</td><td><strong style="color:#008069;">Enabled</strong></td></tr>
                </table>
              </div>

              <div id="wmdSetPanelStorage" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;color:#111b21;margin-bottom:10px;">Private Storage</div>
                <div style="font-size:13px;color:#54656f;line-height:22px;" id="wmdStorageInfo">Loading storage details&#8230;</div>
                <div style="margin-top:12px;padding-top:10px;border-top:1px solid #e9edef;">
                  <div style="font-size:14px;font-weight:bold;color:#111b21;margin-bottom:6px;">Live Sync Diagnostics</div>
                  <div style="font-size:12px;color:#54656f;line-height:20px;font-family:monospace;" id="wmdLiveDiagBox">Waiting for engine telemetry&#8230;</div>
                  <div style="margin-top:8px;">
                    <button type="button" class="wmd-btn" id="wmdReconnectSseBtn">Reconnect Live Stream</button>
                  </div>
                </div>
              </div>

              <div id="wmdSetPanelAbout" class="wmd-card" style="display:none;">
                <div style="font-size:16px;font-weight:bold;color:#111b21;margin-bottom:10px;">About W-MD Bot in LAN FileBox</div>
                <div style="font-size:13px;color:#54656f;line-height:22px;">
                  Powered locally by your embedded <strong>wa-toolkit</strong> engine (<code>@whiskeysockets/baileys@7.0.0-rc14</code>) on <code>127.0.0.1</code>.<br>
                  All API calls are proxied safely through the Android host with the Bearer key sealed in Android Keystore.<br>
                  Designed for mobile, tablet, desktop, and smart TV remote navigation.<br>
                  Created by <strong>Dian Sybex Tech</strong>.
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Mobile Fixed Bottom Navigation Bar (Light) -->
    <div class="wmd-mob-botnav" id="wmdMobBotNav">
      <div class="wmd-mob-bot-tbl">
        <button type="button" class="wmd-mob-nav-btn wmd-active" id="wmdMobNavDashboard"><span class="wmd-mob-ico">&#9638;</span>Home</button>
        <button type="button" class="wmd-mob-nav-btn" id="wmdMobNavPair"><span class="wmd-mob-ico">&#9635;</span>Pair</button>
        <button type="button" class="wmd-mob-nav-btn" id="wmdMobNavMessages"><span class="wmd-mob-ico">&#9993;</span>Chats<span class="wmd-mob-badge" id="wmdMobUnreadBadge">0</span></button>
        <button type="button" class="wmd-mob-nav-btn" id="wmdMobNavContacts"><span class="wmd-mob-ico">&#9787;</span>Contacts</button>
        <button type="button" class="wmd-mob-nav-btn" id="wmdMobNavStatuses"><span class="wmd-mob-ico">&#9673;</span>Status</button>
        <button type="button" class="wmd-mob-nav-btn" id="wmdMobNavSettings"><span class="wmd-mob-ico">&#9881;</span>Settings</button>
      </div>
    </div>

    <!-- Non-blocking Toast Banner -->
    <div id="wmdToast" class="wmd-toast" role="status" aria-live="polite"></div>
  </div>

  <!-- Lightbox Modal -->
  <div id="wmdMediaModal" class="wmd-lightbox" role="dialog" aria-label="Media preview">
    <div>
      <button type="button" class="wmd-btn" id="wmdLightboxCloseBtn" aria-label="Close media preview">Close</button>
      <a id="wmdLightboxDownload" class="wmd-btn wmd-btn-green" href="#" target="_blank" aria-label="Download media" style="text-decoration:none;line-height:20px;">Download</a>
    </div>
    <img id="wmdLightboxImg" src="" alt="Media preview">
    <div id="wmdLightboxCaption" style="color:#ffffff;font-size:14px;margin-top:10px;"></div>
  </div>
  """

  private const val JS_PART_1: String = """
  /* Full-Screen W-MD WhatsApp Controller (Strict ES5 for iPad 2, Mobile, Tablet, Desktop & TV) */
  var wmdActiveChatJid = "";
  var wmdActivePage = "dashboard";
  var wmdLastSeq = 0;
  var wmdPollTimer = null;
  var wmdPollInFlight = false;
  var wmdPollEpoch = 0;
  var wmdToastTimer = null;
  var wmdOpen = false;
  var wmdDrawerOpen = false;
  var wmdEmojiOpen = false;
  var wmdLastFocusedBeforeDrawer = null;
  var wmdBackStackDepth = 0;
  var wmdIgnorePop = false;
  var wmdChatsCache = [];
  var wmdChatsOffline = false;
  var wmdMessagesCache = {};
  var wmdHiddenNodes = [];
  var wmdLastEngineInfo = null;
  var wmdCurrentThreadLoadedJid = "";
  var wmdReplyTo = null;
  var wmdActiveChatTitle = "";
  var wmdIsConnected = false;

  function escapeAttr(str) {
    return escapeHtml(wmdText(str, "")).replace(/'/g, "&#39;");
  }

  /* Guarantee plain strings everywhere — never emit "[object Object]" */
  function wmdText(val, fallback) {
    var fb = (typeof fallback === "string") ? fallback : "";
    if (val === null || val === undefined) { return fb; }
    var t = typeof val;
    if (t === "string") {
      return (val === "[object Object]") ? fb : val;
    }
    if (t === "number" || t === "boolean") { return String(val); }
    if (t === "object") {
      if (typeof val.message === "string" && val.message) { return val.message; }
      if (typeof val.text === "string" && val.text) { return val.text; }
      if (typeof val.name === "string" && val.name) { return val.name; }
      if (typeof val.fileName === "string" && val.fileName) { return val.fileName; }
      if (typeof val.code === "string" && val.code) { return val.code; }
      return fb;
    }
    return fb;
  }

  function wmdToast(msg, kind) {
    var tEl = el("wmdToast");
    if (!tEl) { return; }
    var clean = wmdText(msg, "");
    if (!clean) { return; }
    tEl.innerHTML = escapeHtml(clean);
    tEl.className = "wmd-toast" + (kind === "ok" ? " wmd-toast-ok" : (kind === "err" ? " wmd-toast-err" : ""));
    tEl.style.display = "block";
    if (wmdToastTimer) { clearTimeout(wmdToastTimer); }
    wmdToastTimer = setTimeout(function() {
      if (el("wmdToast")) { el("wmdToast").style.display = "none"; }
    }, kind === "err" ? 4500 : 2800);
  }

  function wmdSafeErr(resp, code, fallback) {
    var out = extractErrorText(resp, fallback || ("Request failed (HTTP " + String(code || 0) + ")."));
    if (!out || out.indexOf("[object Object]") !== -1) {
      return fallback || ("Request failed (HTTP " + String(code || 0) + ").");
    }
    return out;
  }

  function wmdIsMobile() {
    var w = window.innerWidth || (document.documentElement ? document.documentElement.clientWidth : 1024);
    return w <= 768;
  }

  function wmdIsArray(v) {
    return Object.prototype.toString.call(v) === "[object Array]";
  }

  function wmdPushHistory(layer) {
    if (window.history && window.history.pushState) {
      try {
        window.history.pushState({ wmd: 1, layer: layer }, "");
        wmdBackStackDepth++;
      } catch (e) {}
    }
  }

  function wmdPopHistoryQuiet() {
    if (wmdBackStackDepth > 0 && window.history && window.history.back) {
      wmdBackStackDepth--;
      wmdIgnorePop = true;
      try { window.history.back(); } catch (e) { wmdIgnorePop = false; }
      setTimeout(function() { wmdIgnorePop = false; }, 120);
    }
  }

  function wmdSyncThreadActiveChrome() {
    var overlay = el("waFullscreenOverlay");
    if (!overlay) { return; }
    var p = el("wmdPageMessages");
    var threadOpen = p && p.className.indexOf("wmd-mob-thread-open") !== -1;
    var active = wmdOpen && wmdIsMobile() && wmdActivePage === "messages" && threadOpen;
    var cls = [];
    if (active) { cls.push("wmd-thread-active"); }
    if (wmdDrawerOpen && wmdOpen) { cls.push("wmd-drawer-open"); }
    overlay.className = cls.join(" ");
  }

  function wmdOpenDrawer() {
    if (!wmdOpen || wmdDrawerOpen) { return; }
    wmdCloseEmojiPicker();
    wmdLastFocusedBeforeDrawer = document.activeElement || null;
    wmdDrawerOpen = true;
    var main = el("wmdMainArea");
    if (main && main.setAttribute) { main.setAttribute("aria-hidden", "true"); }
    wmdSyncThreadActiveChrome();
    wmdPushHistory("drawer");
    var closeBtn = el("wmdDrawerCloseBtn");
    if (closeBtn && closeBtn.focus) {
      setTimeout(function() { try { closeBtn.focus(); } catch (e) {} }, 40);
    }
  }

  function wmdCloseDrawer(fromBack) {
    if (!wmdDrawerOpen) { return; }
    wmdDrawerOpen = false;
    var main = el("wmdMainArea");
    if (main && main.removeAttribute) { main.removeAttribute("aria-hidden"); }
    wmdSyncThreadActiveChrome();
    if (!fromBack) { wmdPopHistoryQuiet(); }
    if (wmdLastFocusedBeforeDrawer && wmdLastFocusedBeforeDrawer.focus) {
      try { wmdLastFocusedBeforeDrawer.focus(); } catch (e) {}
    }
    wmdLastFocusedBeforeDrawer = null;
  }

  function wmdCloseEmojiPicker() {
    wmdEmojiOpen = false;
    var ep = el("wmdEmojiPicker");
    if (ep) { ep.style.display = "none"; }
  }

  function wmdToggleEmojiPicker() {
    var ep = el("wmdEmojiPicker");
    if (!ep) { return; }
    if (wmdEmojiOpen) {
      wmdCloseEmojiPicker();
    } else {
      wmdEmojiOpen = true;
      ep.style.display = "block";
    }
  }

  function wmdInitEmojiPicker() {
    var grid = el("wmdEmojiGrid");
    if (!grid) { return; }
    var list = [
      "\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0A", "\uD83D\uDE0D", "\uD83D\uDE18", "\uD83D\uDE0E",
      "\uD83E\uDD14", "\uD83D\uDE22", "\uD83D\uDE2D", "\uD83D\uDE21", "\uD83D\uDE4F", "\uD83D\uDC4F",
      "\uD83D\uDC4D", "\uD83D\uDC4E", "\u2764\uFE0F", "\uD83D\uDD25", "\u2705", "\u2B50",
      "\uD83C\uDF89", "\uD83D\uDCAF", "\uD83D\uDE80", "\uD83D\uDCAC", "\uD83D\uDCF7", "\uD83C\uDFAC",
      "\uD83C\uDFB5", "\uD83D\uDCCE", "\uD83D\uDCC4", "\uD83D\uDCCD", "\u23F0", "\uD83D\uDCA1",
      "\u26A0\uFE0F", "\u274C", "\uD83D\uDC4B", "\uD83E\uDD1D", "\uD83E\uDD16", "\uD83D\uDCF1"
    ];
    var html = "";
    var i;
    for (i = 0; i < list.length; i++) {
      html += '<button type="button" class="wmd-emoji-btn" data-wa-emoji="' + escapeAttr(list[i]) + '">' + list[i] + '</button>';
    }
    grid.innerHTML = html;
    var btns = grid.getElementsByTagName("button");
    for (i = 0; i < btns.length; i++) {
      (function(btn) {
        btn.onclick = function() {
          var emo = btn.getAttribute("data-wa-emoji") || "";
          var inp = el("wmdMsgInput");
          if (!inp || !emo) { return; }
          var val = inp.value || "";
          if (typeof inp.selectionStart === "number" && typeof inp.selectionEnd === "number") {
            var s = inp.selectionStart;
            var e = inp.selectionEnd;
            inp.value = val.substring(0, s) + emo + val.substring(e);
            try { inp.selectionStart = inp.selectionEnd = s + emo.length; } catch (err) {}
          } else {
            inp.value = val + emo;
          }
          try { inp.focus(); } catch (err) {}
        };
      })(btns[i]);
    }
  }

  function wmdSetMobileThreadOpen(open, fromBack) {
    var p = el("wmdPageMessages");
    if (!p) { return; }
    var wasOpen = p.className.indexOf("wmd-mob-thread-open") !== -1;
    p.className = open ? "wmd-mob-thread-open" : "";
    if (!open) { wmdCloseEmojiPicker(); }
    if (open && !wasOpen && wmdIsMobile()) {
      wmdPushHistory("thread");
    } else if (!open && wasOpen && !fromBack && wmdIsMobile()) {
      wmdPopHistoryQuiet();
    }
    wmdSyncThreadActiveChrome();
    wmdResizeLayout();
    setTimeout(wmdResizeLayout, 0);
  }

  function wmdResizeLayout() {
    var vv = window.visualViewport || null;
    var vh = (vv && vv.height) ? Math.round(vv.height) : (window.innerHeight || (document.documentElement ? document.documentElement.clientHeight : 640));
    var vTop = (vv && typeof vv.offsetTop === "number") ? Math.round(vv.offsetTop) : 0;
    var mob = wmdIsMobile();
    if (!mob && wmdDrawerOpen) { wmdCloseDrawer(false); }
    wmdSyncThreadActiveChrome();
    var overlay = el("waFullscreenOverlay");
    if (overlay && wmdOpen) {
      if (vv && mob) {
        overlay.style.top = String(vTop) + "px";
        overlay.style.bottom = "auto";
        overlay.style.height = String(vh) + "px";
      } else {
        overlay.style.top = "0px";
        overlay.style.bottom = "0px";
        overlay.style.height = "";
      }
    }
    var threadActive = overlay && overlay.className.indexOf("wmd-thread-active") !== -1;
    var topBarEl = (document.getElementsByClassName && document.getElementsByClassName("wmd-mob-topbar")[0]) || null;
    var botNavEl = (document.getElementsByClassName && document.getElementsByClassName("wmd-mob-botnav")[0]) || null;
    var chromeTop = (mob && !threadActive) ? ((topBarEl && topBarEl.offsetHeight > 0) ? topBarEl.offsetHeight : 56) : 0;
    var chromeBot = (mob && !threadActive) ? ((botNavEl && botNavEl.offsetHeight > 0) ? botNavEl.offsetHeight : 58) : 0;
    var avail = vh - chromeTop - chromeBot;
    if (avail < 160) { avail = 160; }
    var pageMsg = el("wmdPageMessages");
    if (pageMsg) { pageMsg.style.height = String(avail) + "px"; }
    var chatWrap = el("wmdChatListWrap");
    if (chatWrap) {
      var searchBox = el("wmdChatSearchBox");
      var searchH = (searchBox && searchBox.offsetHeight > 0) ? searchBox.offsetHeight : 88;
      var chatH = avail - searchH;
      chatWrap.style.height = String(chatH > 120 ? chatH : 120) + "px";
    }
    var threadBody = el("wmdThreadBody");
    if (threadBody) {
      var wasNearBottom = (threadBody.scrollHeight - threadBody.scrollTop - threadBody.clientHeight) < 80;
      var headEl = el("wmdThreadHead");
      var replyEl = el("wmdReplyBar");
      var compEl = el("wmdComposer");
      var headH = (headEl && headEl.offsetHeight > 0) ? headEl.offsetHeight : 62;
      var replyH = (replyEl && replyEl.style.display !== "none" && replyEl.offsetHeight > 0) ? replyEl.offsetHeight : 0;
      var compH = (compEl && compEl.offsetHeight > 0) ? compEl.offsetHeight : 62;
      var bodyH = avail - headH - replyH - compH;
      threadBody.style.height = String(bodyH > 80 ? bodyH : 80) + "px";
      if (wasNearBottom && wmdActiveChatJid) {
        threadBody.scrollTop = threadBody.scrollHeight;
      }
    }
  }

  function wmdInitials(name) {
    var s = wmdText(name, "WA").replace(/^\s+|\s+$/g, "");
    if (!s) { return "WA"; }
    var parts = s.split(/\s+/);
    if (parts.length >= 2) {
      return (parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
    }
    return s.substring(0, 2).toUpperCase();
  }

  function wmdSafeCount(v) {
    if (typeof v === "number" && !isNaN(v) && v > 0) { return Math.floor(v); }
    var n = parseInt(wmdText(v, "0"), 10);
    return (!isNaN(n) && n > 0) ? n : 0;
  }

  function wmdUpdateUnreadBadges() {
    var total = 0;
    var i;
    for (i = 0; i < wmdChatsCache.length; i++) {
      total += wmdSafeCount(wmdChatsCache[i].unreadCount || wmdChatsCache[i].unread);
    }
    var label = total > 99 ? "99+" : String(total);
    var ids = ["wmdNavUnreadBadge", "wmdMobUnreadBadge", "wmdDrawerUnreadBadge"];
    for (i = 0; i < ids.length; i++) {
      var b = el(ids[i]);
      if (b) { b.innerHTML = label; b.style.display = total > 0 ? "inline-block" : "none"; }
    }
    var kf = el("wmdKpiChatsFoot");
    if (kf) { kf.innerHTML = total > 0 ? (label + " unread") : "Open Chats"; }
  }

  function wmdSetNav(page) {
    wmdActivePage = page;
    wmdCloseEmojiPicker();
    if (wmdDrawerOpen) { wmdCloseDrawer(false); }
    var pages = ["dashboard", "pair", "messages", "contacts", "statuses", "settings"];
    var ids = {
      dashboard: ["wmdPageDashboard", "wmdNavDashboard", "wmdMobNavDashboard", "wmdDrawerNavDashboard"],
      pair: ["wmdPagePair", "wmdNavPair", "wmdMobNavPair", "wmdDrawerNavPair"],
      messages: ["wmdPageMessages", "wmdNavMessages", "wmdMobNavMessages", "wmdDrawerNavMessages"],
      contacts: ["wmdPageContacts", "wmdNavContacts", "wmdMobNavContacts", "wmdDrawerNavContacts"],
      statuses: ["wmdPageStatuses", "wmdNavStatuses", "wmdMobNavStatuses", "wmdDrawerNavStatuses"],
      settings: ["wmdPageSettings", "wmdNavSettings", "wmdMobNavSettings", "wmdDrawerNavSettings"]
    };
    var i;
    for (i = 0; i < pages.length; i++) {
      var k = pages[i];
      var pEl = el(ids[k][0]);
      var bEl = el(ids[k][1]);
      var mEl = el(ids[k][2]);
      var dEl = el(ids[k][3]);
      if (pEl) { pEl.style.display = (k === page) ? "block" : "none"; }
      if (bEl) { bEl.className = (k === page) ? "wmd-nav-btn wmd-active" : "wmd-nav-btn"; }
      if (mEl) { mEl.className = (k === page) ? "wmd-mob-nav-btn wmd-active" : "wmd-mob-nav-btn"; }
      if (dEl) { dEl.className = (k === page) ? "wmd-drawer-nav-btn wmd-active" : "wmd-drawer-nav-btn"; }
    }
    var main = el("wmdMainArea");
    if (main) { main.scrollTop = 0; }
    wmdResizeLayout();
    if (page === "dashboard") { wmdLoadInfo(); }
    else if (page === "pair") { wmdLoadInfo(); }
    else if (page === "messages") {
      wmdLoadChats();
      if (wmdActiveChatJid) {
        var msgPage = el("wmdPageMessages");
        if (!wmdIsMobile() || (msgPage && msgPage.className.indexOf("wmd-mob-thread-open") !== -1)) {
          wmdLoadMessages(wmdActiveChatJid, !wmdIsMobile());
        }
      } else {
        wmdSetMobileThreadOpen(false, true);
      }
    }
    else if (page === "contacts") { wmdLoadContacts(); }
    else if (page === "statuses") { wmdLoadStatuses(); }
    else if (page === "settings") { wmdLoadInfo(); }
  }

  function wmdSetSettingsSub(sub) {
    var keys = ["connection", "engine", "privacy", "storage", "about"];
    var map = {
      connection: ["wmdSetPanelConnection", "wmdSetNavConnection"],
      engine: ["wmdSetPanelEngine", "wmdSetNavEngine"],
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
    wmdDrawerOpen = false;
    wmdCloseEmojiPicker();
    wmdBackStackDepth = 0;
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
      document.body.style.backgroundColor = "#f0f2f5";
      document.body.style.overflow = "hidden";
    }
    if (overlay) { overlay.style.display = "block"; }
    if (el("wmdPageMessages")) { el("wmdPageMessages").className = ""; }
    wmdInitEmojiPicker();
    wmdSetNav(wmdIsMobile() ? "messages" : "dashboard");
    wmdResizeLayout();
    wmdLoadInfo();
    if (!wmdPollTimer) {
      wmdPollTimer = setInterval(function() {
        if (wmdOpen) { wmdPollEvents(); }
      }, 3000);
    }
  }

  function wmdExitFullscreen() {
    wmdOpen = false;
    wmdPollEpoch = wmdPollEpoch + 1;
    wmdDrawerOpen = false;
    wmdCloseEmojiPicker();
    var main = el("wmdMainArea");
    if (main && main.removeAttribute) { main.removeAttribute("aria-hidden"); }
    var overlay = el("waFullscreenOverlay");
    if (overlay) {
      overlay.className = "";
      overlay.style.top = "0px";
      overlay.style.bottom = "0px";
      overlay.style.height = "";
      overlay.style.display = "none";
    }
    if (el("wmdMediaModal")) { el("wmdMediaModal").style.display = "none"; }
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
  """

  private const val JS_PART_2: String = """
  /* Smart helper for engine POST actions with honest toast feedback */
  function wmdEngineAction(btnEl, url, okMsg, failMsg, bodyJson, onAfter) {
    if (btnEl) { btnEl.disabled = true; }
    xhrRequest("POST", url, bodyJson || "{}", "application/json", function(text) {
      if (btnEl) { btnEl.disabled = false; }
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      if (d && d.ok === false) {
        wmdToast(wmdText(d.message, failMsg), "err");
      } else {
        wmdToast(wmdText(d && d.message, okMsg), "ok");
      }
      if (onAfter) { onAfter(d); }
      wmdLoadInfo();
    }, function(code, resp) {
      if (btnEl) { btnEl.disabled = false; }
      wmdToast(wmdSafeErr(resp, code, failMsg), "err");
      wmdLoadInfo();
    });
  }

  function wmdSyncConnBadges(dotCls, titleTxt, subTxt, mobLbl, connected) {
    wmdIsConnected = !!connected;
    var dotIds = ["wmdConnDot", "wmdMobDot", "wmdDrawerConnDot"];
    var i;
    for (i = 0; i < dotIds.length; i++) {
      if (el(dotIds[i])) { el(dotIds[i]).className = dotCls; }
    }
    var dotColor = connected ? "#25d366" : (dotCls.indexOf("warn") !== -1 ? "#f59e0b" : (dotCls.indexOf("err") !== -1 ? "#ef4444" : "#94a3b8"));
    var logoDots = ["wmdLogoDot", "wmdMobBotDot", "wmdDrawerLogoDot"];
    for (i = 0; i < logoDots.length; i++) {
      if (el(logoDots[i])) { el(logoDots[i]).style.backgroundColor = dotColor; }
    }
    if (el("wmdConnTitle")) { el("wmdConnTitle").innerHTML = escapeHtml(titleTxt); }
    if (el("wmdConnSub")) { el("wmdConnSub").innerHTML = escapeHtml(subTxt); }
    if (el("wmdDrawerConnTitle")) { el("wmdDrawerConnTitle").innerHTML = escapeHtml(titleTxt); }
    if (el("wmdDrawerConnSub")) { el("wmdDrawerConnSub").innerHTML = escapeHtml(subTxt); }
    if (el("wmdMobStatus")) { el("wmdMobStatus").innerHTML = escapeHtml(mobLbl); }
    var pill = el("wmdChatsConnPill");
    if (pill) {
      pill.innerHTML = escapeHtml(connected ? "Connected" : (dotCls.indexOf("warn") !== -1 ? "Pairing" : "Offline"));
      pill.className = connected ? "wmd-conn-pill wmd-conn-pill-on" : "wmd-conn-pill";
    }
    var thDot = el("wmdThreadOnlineDot");
    if (thDot) { thDot.style.display = (connected && wmdActiveChatJid) ? "block" : "none"; }
  }

  function wmdLoadInfo() {
    xhrRequest("GET", "/api/wa/engine/info", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      if (!d) { return; }
      wmdLastEngineInfo = d;
      var banner = el("wmdRuntimeBannerDash");
      var connLabel = el("wmdSetConnLabel");
      var connDesc = el("wmdSetConnDesc");

      if (!d.runtimeAvailable) {
        wmdSyncConnBadges("wmd-dot wmd-dot-warn", "Runtime Missing", "NDK libnode.so required", "Setup Req.", false);
        if (banner) {
          banner.style.display = "block";
          banner.innerHTML = "<strong>Embedded Node.js runtime not bundled yet:</strong> " + escapeHtml(wmdText(d.runtimeMessage, "See setup docs."));
        }
        if (connLabel) { connLabel.innerHTML = "Runtime Not Bundled"; }
        if (connDesc) { connDesc.innerHTML = escapeHtml(wmdText(d.runtimeMessage, "")); }
      } else if (d.connectionState === "open") {
        var ph = wmdText(d.phoneNumber, "Active session");
        wmdSyncConnBadges("wmd-dot wmd-dot-on", "Connected", ph, wmdText(d.phoneNumber, "Connected"), true);
        if (banner) { banner.style.display = "none"; }
        if (connLabel) { connLabel.innerHTML = "Connected"; }
        if (connDesc) { connDesc.innerHTML = "Linked as " + escapeHtml(wmdText(d.phoneNumber, "personal device")); }
      } else if (d.connectionState === "qr") {
        wmdSyncConnBadges("wmd-dot wmd-dot-warn", "Ready to Pair", "QR / 8-digit code ready", "Pair ready", false);
        if (banner) { banner.style.display = "none"; }
        if (connLabel) { connLabel.innerHTML = "Ready to Pair"; }
        if (connDesc) { connDesc.innerHTML = "Enter phone number or scan QR code to link."; }
      } else {
        var dCls = (d.engineState === "error") ? "wmd-dot wmd-dot-err" : "wmd-dot";
        wmdSyncConnBadges(dCls, wmdText(d.engineState, "Stopped"), wmdText(d.connectionState, "Not linked"), wmdText(d.connectionState || d.engineState, "Stopped"), false);
        if (banner) { banner.style.display = "none"; }
        if (connLabel) { connLabel.innerHTML = "Not Connected"; }
        if (connDesc) { connDesc.innerHTML = "Start the engine and pair via 8-digit code or QR."; }
      }

      if (el("wmdKpiChats")) { el("wmdKpiChats").innerHTML = String(d.chatsTotal || 0); }
      if (el("wmdKpiContacts")) { el("wmdKpiContacts").innerHTML = String(d.contactsTotal || 0); }
      if (el("wmdKpiContactsSub")) { el("wmdKpiContactsSub").innerHTML = String(d.contactsSaved || 0) + " saved"; }
      if (el("wmdKpiStatuses")) { el("wmdKpiStatuses").innerHTML = String(d.statusesTotal || 0); }
      if (el("wmdKpiEngine")) { el("wmdKpiEngine").innerHTML = escapeHtml(d.runtimeAvailable ? wmdText(d.engineState, "idle") : "Setup Req."); }
      if (el("wmdKpiPhone")) { el("wmdKpiPhone").innerHTML = escapeHtml(wmdText(d.phoneNumber, "Not linked")); }
      if (el("wmdStorageInfo")) {
        el("wmdStorageInfo").innerHTML =
          "<strong>Private folder:</strong> <code>files/whatsapp/</code> (blocked from LAN FileBox &amp; Auto Backup)<br>" +
          "<strong>Loopback port:</strong> <code>127.0.0.1:" + String(d.loopbackPort || 38411) + "</code><br>" +
          "<strong>Disk usage:</strong> " + formatBytes(d.privateStorageBytes || 0) + "<br>" +
          "<strong>Message limit per chat:</strong> 300";
      }
      if (el("wmdLiveDiagBox")) {
        var sd = d.syncDiag || {};
        var nowMs = new Date().getTime();
        var pingAge = d.sseLastPingMs ? (Math.max(0, Math.round((nowMs - d.sseLastPingMs) / 1000)) + "s ago") : "never";
        var wsAge = sd.lastWsFrameAt ? (Math.max(0, Math.round((nowMs - sd.lastWsFrameAt) / 1000)) + "s ago") : "never";
        var evAge = sd.lastBaileysEventAt ? (Math.max(0, Math.round((nowMs - sd.lastBaileysEventAt) / 1000)) + "s ago") : "never";
        var seqText = String(d.sseOldestSeq || 0) + ".." + String(d.sseLatestSeq || 0);
        var pendNotif = (sd.receivedPendingNotifications === true) ? "true" : ((sd.receivedPendingNotifications === false) ? "false" : "unknown");
        el("wmdLiveDiagBox").innerHTML =
          "SSE: " + (d.sseConnected ? "LIVE" : "STALLED") + " (reconnects: " + String(d.sseReconnectCount || 0) + ", ping: " + escapeHtml(pingAge) + ", seq: " + escapeHtml(seqText) + ")<br>" +
          "WS frames: " + String(sd.wsFramesSeen || 0) + " (" + escapeHtml(wsAge) + ") | Baileys events: " + String(sd.baileysEventsSeen || 0) + " (" + escapeHtml(evAge) + ")<br>" +
          "Upserts: " + String(sd.upsertsSeen || 0) + " (batches: " + String(sd.upsertBatchesSeen || 0) + "/" + String(sd.upsertBatchesProcessed || 0) + ", queue: " + String(sd.pendingUpsertBatches || 0) + ", lag: " + String(sd.lastUpsertQueueLagMs || 0) + "ms)<br>" +
          "Stubs: " + String(sd.stubEventsSeen || 0) + " | Silent append: " + String(sd.appendWindowDropped || 0) + " | History syncs: " + String(sd.historySyncCount || 0) + " | Pending notif: " + escapeHtml(pendNotif) + "<br>" +
          "Messages stored/emitted/skipped: " + String(sd.messagesStored || 0) + "/" + String(sd.messagesEmitted || 0) + "/" + String(sd.messagesSkipped || 0) + (sd.lastMessageSkipReason ? (" (" + escapeHtml(String(sd.lastMessageSkipReason)) + ")") : "") + "<br>" +
          "Statuses seen/stored/skipped: " + String(sd.statusesSeen || 0) + "/" + String(sd.statusesStored || 0) + "/" + String(sd.statusesSkipped || 0) + (sd.lastStatusSkipReason ? (" (" + escapeHtml(String(sd.lastStatusSkipReason)) + ")") : "");
      }

      /* Render Self-Installing Engine Manager State */
      var em = d.engineManager || null;
      var notInstCard = el("wmdNotInstalledCard");
      var progCard = el("wmdProgressCard");
      var updCard = el("wmdUpdateCard");
      if (em) {
        var st = wmdText(em.state, "NOT_INSTALLED");
        var isProv = (st === "CHECKING_DEVICE" || st === "DOWNLOADING_RUNTIME" || st === "DOWNLOADING_DEPENDENCIES" || st === "VERIFYING_DOWNLOADS" || st === "INSTALLING" || st === "VERIFYING_INSTALLATION");
        var isMissing = (st === "NOT_INSTALLED" || st === "RUNTIME_MISSING" || (st === "INSTALLATION_FAILED" && !d.runtimeAvailable));
        if (updCard) {
          if (em.updateAvailable && !isProv) {
            updCard.style.display = "block";
            if (el("wmdUpdateText")) {
              el("wmdUpdateText").innerHTML = "Current: " + escapeHtml(wmdText(em.installedVersion, "none")) + " &rarr; New: <strong>" + escapeHtml(wmdText(em.updateVersion, "")) + "</strong> (Node " + escapeHtml(wmdText(em.updateNodeVersion, "20+")) + ")";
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
            if (el("wmdProgOpLabel")) { el("wmdProgOpLabel").innerHTML = escapeHtml(wmdText(em.currentOperation, "Installing…")); }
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
              if (sObj.status === "DONE") { sCls = "wmd-step-ok"; sTxt = wmdText(sObj.detail, "Done"); }
              else if (sObj.status === "ACTIVE") { sCls = "wmd-step-act"; sTxt = wmdText(sObj.detail, "Working…"); }
              else if (sObj.status === "FAILED") { sCls = "wmd-step-err"; sTxt = wmdText(sObj.detail, "Failed"); }
              sHtml += '<tr><td>' + escapeHtml(wmdText(sObj.label, "")) + '</td><td class="' + sCls + '">' + escapeHtml(sTxt) + '</td></tr>';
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
            el("wmdDeviceMetaLine").innerHTML = "ABI: " + escapeHtml(wmdText(em.deviceAbi, "unknown")) + (em.abiSupported ? " (supported)" : " (unsupported)") + " | Free: " + formatBytes(em.freeStorageBytes || 0);
          }
          var errBox = el("wmdInstallErrorBox");
          if (errBox) {
            if (em.errorMessage) {
              errBox.style.display = "block";
              errBox.innerHTML = "<strong>" + escapeHtml(wmdText(em.errorCode, "ERROR")) + ":</strong> " + escapeHtml(wmdText(em.errorMessage, ""));
            } else {
              errBox.style.display = "none";
            }
          }
        }
        if (el("wmdEngineVersionMeta")) {
          var metaText =
            "Node: " + escapeHtml(wmdText(em.nodeVersion, "—")) +
            " | Toolkit: " + escapeHtml(wmdText(em.toolkitVersion, "1.0.0")) +
            " | API: " + (em.lastHealthApiResponsive || em.lastHealthOk ? "OK" : "Unchecked") +
            " | Baileys: " + escapeHtml(wmdText(d.connectionState, "unknown")) +
            " | Pair: " + escapeHtml(wmdText(d.pairingState, "not_ready")) +
            " | Reconnects: " + String(d.reconnectAttempt || 0) +
            (em.uptimeMs > 0 ? (" | Uptime: " + String(Math.floor(em.uptimeMs / 1000)) + "s") : "");
          if (d.lastError && d.connectionState !== "open") {
            metaText += "<br><span style=\"color:#dc2626;\">Last error: " + escapeHtml(wmdText(d.lastError, "")) + "</span>";
          }
          el("wmdEngineVersionMeta").innerHTML = metaText;
        }
        if (em.runtimeWxNotice && banner) {
          banner.style.display = "block";
          banner.innerHTML = escapeHtml(wmdText(em.runtimeWxNotice, ""));
        }
      }
      wmdRenderPairSteps(d);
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
      box.style.backgroundColor = "#e7fce8";
      if (titleEl) { titleEl.style.color = "#008069"; titleEl.innerHTML = "WHATSAPP HEALTH DIAGNOSTICS — OK"; }
    } else if (degraded) {
      box.style.borderColor = "#fcd34d";
      box.style.backgroundColor = "#fffbeb";
      if (titleEl) { titleEl.style.color = "#92400e"; titleEl.innerHTML = "BAILEYS NOT READY (LOCAL API HEALTHY)"; }
    } else {
      box.style.borderColor = "#fca5a5";
      box.style.backgroundColor = "#fef2f2";
      if (titleEl) { titleEl.style.color = "#991b1b"; titleEl.innerHTML = "WHATSAPP DIAGNOSTICS — OFFLINE"; }
    }
    var detail = wmdText(healthObj && healthObj.detail, "Could not load diagnostic report.");
    if (sumEl) { sumEl.innerHTML = escapeHtml(detail); }
    var report = wmdText(healthObj && healthObj.diagnosticReport, "");
    if (!report && infoObj) {
      report =
        "engineState: " + wmdText(infoObj.engineState, "") + "\n" +
        "connectionState: " + wmdText(infoObj.connectionState, "") + "\n" +
        "pairingState: " + wmdText(infoObj.pairingState, "") + "\n" +
        "reconnectAttempt: " + String(infoObj.reconnectAttempt || 0) + "\n" +
        "lastError: " + wmdText(infoObj.lastError, "");
    }
    if (textEl) { textEl.innerHTML = escapeHtml(report); }
    if (box.scrollIntoView) { try { box.scrollIntoView(false); } catch (e) {} }
  }

  var wmdAvatarPalette = ["#00a884", "#0284c7", "#5e35b1", "#d81b60", "#ea580c", "#00897b", "#3949ab", "#6d4c41"];

  function wmdAvatarColor(name) {
    var s = wmdText(name, "WA");
    var h = 0;
    var i;
    for (i = 0; i < s.length; i++) {
      h = ((h << 5) - h) + s.charCodeAt(i);
      h = h & h;
    }
    if (h < 0) { h = -h; }
    return wmdAvatarPalette[h % wmdAvatarPalette.length];
  }

  function wmdFormatTime(ts) {
    if (!ts || ts <= 0) { return ""; }
    var ms = ts > 10000000000 ? ts : ts * 1000;
    var d = new Date(ms);
    var hh = d.getHours();
    var mm = d.getMinutes();
    return (hh < 10 ? "0" : "") + String(hh) + ":" + (mm < 10 ? "0" : "") + String(mm);
  }

  function wmdDateKey(ts) {
    if (!ts || ts <= 0) { return ""; }
    var ms = ts > 10000000000 ? ts : ts * 1000;
    var d = new Date(ms);
    return String(d.getFullYear()) + "-" + String(d.getMonth() + 1) + "-" + String(d.getDate());
  }

  function wmdDateLabel(ts) {
    if (!ts || ts <= 0) { return ""; }
    var ms = ts > 10000000000 ? ts : ts * 1000;
    var d = new Date(ms);
    var now = new Date();
    var todayKey = String(now.getFullYear()) + "-" + String(now.getMonth() + 1) + "-" + String(now.getDate());
    var yest = new Date(now.getTime() - 86400000);
    var yestKey = String(yest.getFullYear()) + "-" + String(yest.getMonth() + 1) + "-" + String(yest.getDate());
    var k = String(d.getFullYear()) + "-" + String(d.getMonth() + 1) + "-" + String(d.getDate());
    if (k === todayKey) { return "Today"; }
    if (k === yestKey) { return "Yesterday"; }
    var months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
    return months[d.getMonth()] + " " + String(d.getDate()) + (d.getFullYear() !== now.getFullYear() ? (", " + String(d.getFullYear())) : "");
  }

  function wmdFormatDuration(sec) {
    if (!sec || sec <= 0) { return "0:00"; }
    var m = Math.floor(sec / 60);
    var s = Math.floor(sec % 60);
    return String(m) + ":" + (s < 10 ? "0" : "") + String(s);
  }

  function wmdMediaUrl(pathOrUrl, forceDownload) {
    var rel = wmdText(pathOrUrl, "");
    if (!rel) { return ""; }
    if (rel.indexOf("/v1/media/") === 0) {
      rel = rel.substring(10);
    } else if (rel.indexOf("/api/wa/media/") === 0) {
      rel = rel.substring(14);
    }
    while (rel.charAt(0) === "/") { rel = rel.substring(1); }
    if (!rel) { return ""; }
    var parts = rel.split("/");
    var enc = [];
    var i;
    for (i = 0; i < parts.length; i++) {
      var seg = parts[i];
      try { seg = decodeURIComponent(seg.replace(/\+/g, "%2B")); } catch (e) {}
      enc.push(encodeURIComponent(seg));
    }
    return "/api/wa/media/" + enc.join("/") + (forceDownload ? "?download=1" : "");
  }

  function wmdPreviewText(lastMsg, fallbackPhone) {
    if (!lastMsg) { return wmdText(fallbackPhone, ""); }
    if (lastMsg.deleted) { return "This message was deleted"; }
    var t = wmdText(lastMsg.type, "text");
    var txt = wmdText(lastMsg.text, "");
    var lbl = "";
    if (t === "image") { lbl = "Photo"; }
    else if (t === "video") { lbl = "Video"; }
    else if (t === "gif") { lbl = "GIF"; }
    else if (t === "voice") { lbl = "Voice message"; }
    else if (t === "audio") { lbl = "Audio"; }
    else if (t === "video_note") { lbl = "Video note"; }
    else if (t === "sticker") { lbl = "Sticker"; }
    else if (t === "document") { lbl = "Document"; }
    else if (t === "location") { lbl = "Location"; }
    else if (t === "contact") { lbl = "Contact"; }
    else if (t === "poll") { lbl = "Poll"; }
    var pre = (lastMsg.fromMe ? "You: " : "") + (lastMsg.viewOnce ? "View once · " : "");
    if (lbl && txt && t !== "document") { return pre + lbl + ": " + txt; }
    if (lbl && txt && t === "document") { return pre + txt; }
    if (lbl) { return pre + lbl; }
    return pre + (txt || wmdText(fallbackPhone, ""));
  }

  function wmdRenderPairSteps(d) {
    if (!d) { return; }
    var engRun = (d.engineState === "running");
    var engStart = (d.engineState === "starting");
    var isOpen = (d.connectionState === "open");
    var isQr = (d.connectionState === "qr");
    var pairIssued = !!d.pairingCodeIssued;
    var isConn = engRun && (d.connectionState === "connecting" || d.connectionState === "idle");

    function setDot(id, done, act, num) {
      var node = el(id);
      if (!node) { return; }
      node.className = "wmd-step-dot" + (done ? " wmd-step-dot-done" : (act ? " wmd-step-dot-act" : ""));
      node.innerHTML = done ? "&#10003;" : num;
    }
    setDot("wmdPS1", engRun || isOpen, engStart, "1");
    setDot("wmdPS2", isQr || isOpen || pairIssued, isConn, "2");
    setDot("wmdPS3", isOpen, isQr || pairIssued, "3");
    setDot("wmdPS4", isOpen, false, "4");

    var guide = el("wmdPairGuidance");
    if (guide) {
      if (!d.runtimeAvailable) { guide.innerHTML = "Runtime is missing. Install the WhatsApp engine from Dashboard first."; }
      else if (d.engineState === "stopped") { guide.innerHTML = "Tap Start Engine below to prepare pairing. Status updates automatically."; }
      else if (engStart) { guide.innerHTML = "Starting embedded Node.js engine&#8230; please wait a few seconds."; }
      else if (isConn) { guide.innerHTML = "Connecting to WhatsApp servers&#8230; waiting for QR or pairing readiness."; }
      else if (isOpen) { guide.innerHTML = "<strong style=\"color:#008069;\">Connected!</strong> Linked as " + escapeHtml(wmdText(d.phoneNumber, "your WhatsApp account")) + "."; }
      else if (pairIssued) { guide.innerHTML = "Enter the 8-digit pairing code in WhatsApp &rarr; Linked Devices &rarr; Link with phone number instead."; }
      else if (isQr) { guide.innerHTML = "<strong style=\"color:#008069;\">Ready to pair!</strong> Enter your phone number for an 8-digit code or scan the live QR code below."; }
      else { guide.innerHTML = "State: " + escapeHtml(wmdText(d.connectionState, "unknown")) + (d.lastError ? " — " + escapeHtml(wmdText(d.lastError, "")) : ""); }
    }
    var engMeta = el("wmdSetEngMeta");
    if (engMeta) {
      engMeta.innerHTML = "Engine: " + escapeHtml(wmdText(d.engineState, "stopped")) + " | Baileys: " + escapeHtml(wmdText(d.connectionState, "idle")) + " | Pair: " + escapeHtml(wmdText(d.pairingState, "not_ready")) + " | Reconnects: " + String(d.reconnectAttempt || 0);
    }
    if (isQr && el("wmdPagePair") && el("wmdPagePair").style.display === "block") {
      var tabBox = el("wmdPairTabQrBox");
      if (tabBox && !tabBox.getAttribute("data-qr-loaded")) {
        tabBox.setAttribute("data-qr-loaded", "1");
        wmdFetchQrInto("wmdPairTabQrBox");
      }
    }
    if (isOpen) {
      wmdClearQrBox("");
      var tb = el("wmdPairTabQrBox");
      if (tb) { tb.removeAttribute("data-qr-loaded"); tb.style.display = "none"; tb.innerHTML = ""; }
      var cb = el("wmdPairTabCodeBox");
      if (cb) { cb.style.display = "none"; cb.innerHTML = ""; }
    }
  }

  function wmdClearQrBox(notice) {
    var ids = ["wmdQrDisplayBox", "wmdPairTabQrBox"];
    var i, box;
    for (i = 0; i < ids.length; i++) {
      box = el(ids[i]);
      if (!box) { continue; }
      if (box.removeAttribute) { box.removeAttribute("data-qr-loaded"); }
      if (notice) {
        box.style.display = "block";
        box.innerHTML = '<div style="font-size:13px;color:#54656f;">' + escapeHtml(wmdText(notice, "")) + '</div>';
      } else {
        box.style.display = "none";
        box.innerHTML = "";
      }
    }
  }

  function wmdRenderQrRetry(box, targetId, msg, isErr) {
    if (box.removeAttribute) { box.removeAttribute("data-qr-loaded"); }
    var col = isErr ? "#dc2626" : "#54656f";
    box.innerHTML =
      '<div style="text-align:center;">' +
        '<div style="font-size:13px;color:' + col + ';">' + escapeHtml(wmdText(msg, "QR code unavailable.")) + '</div>' +
        '<div class="wmd-qr-retry-wrap"><button type="button" class="wmd-btn" data-wa-qr-retry="' + escapeAttr(targetId) + '">Retry QR</button></div>' +
      '</div>';
    var btns = box.getElementsByTagName("button");
    var i;
    for (i = 0; i < btns.length; i++) {
      if (btns[i].getAttribute && btns[i].getAttribute("data-wa-qr-retry")) {
        btns[i].onclick = function() { wmdFetchQrInto(targetId); };
      }
    }
  }

  function wmdFetchQrInto(targetId) {
    var box = el(targetId);
    if (!box) { return; }
    box.style.display = "block";
    if (box.removeAttribute) { box.removeAttribute("data-qr-loaded"); }
    box.innerHTML = '<div style="text-align:center;font-size:13px;color:#54656f;padding:8px 0;">Loading live QR code&#8230;</div>';
    xhrRequest("GET", "/api/wa/qr", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      if (d && typeof d.dataUrl === "string" && d.dataUrl.indexOf("data:image/") === 0) {
        if (box.setAttribute) { box.setAttribute("data-qr-loaded", "1"); }
        box.innerHTML =
          '<div style="text-align:center;">' +
            '<div style="margin-bottom:8px;font-weight:bold;color:#111b21;">Scan with WhatsApp &rarr; Linked Devices</div>' +
            '<img src="' + escapeAttr(d.dataUrl) + '" alt="WhatsApp QR code" class="wmd-qr-img">' +
            '<div style="margin-top:8px;font-size:12px;color:#667781;">QR refreshes periodically. Tap Retry QR if it expires.</div>' +
            '<div class="wmd-qr-retry-wrap"><button type="button" class="wmd-btn" data-wa-qr-retry="' + escapeAttr(targetId) + '">Refresh QR</button></div>' +
          '</div>';
        var btns = box.getElementsByTagName("button");
        var i;
        for (i = 0; i < btns.length; i++) {
          if (btns[i].getAttribute && btns[i].getAttribute("data-wa-qr-retry")) {
            btns[i].onclick = function() { wmdFetchQrInto(targetId); };
          }
        }
      } else if (d && typeof d.qr === "string" && d.qr) {
        wmdRenderQrRetry(box, targetId, "QR image is unavailable right now. Use the 8-digit pairing code or retry.", false);
      } else {
        wmdRenderQrRetry(box, targetId, "No valid QR code is waiting right now. Wait a moment and retry.", true);
      }
    }, function(code, resp) {
      var msg = wmdSafeErr(resp, code, code === 404 ? "No QR code is waiting yet or it expired. Tap Retry QR to try again." : ("No QR available (HTTP " + code + ")."));
      wmdRenderQrRetry(box, targetId, msg, true);
    });
  }

  function wmdFetchQr() {
    wmdFetchQrInto("wmdQrDisplayBox");
  }

  function wmdRequestPairingCodeInto(inputId, boxId) {
    var rawNum = el(inputId) ? wmdText(el(inputId).value, "") : "";
    var num = rawNum.replace(/[^\d]/g, "");
    var box = el(boxId);
    if (!box) { return; }
    if (num.length < 7) {
      box.style.display = "block";
      box.innerHTML = '<div style="margin-top:6px;color:#dc2626;font-size:13px;">Enter a full phone number including country code (digits only).</div>';
      wmdToast("Enter a valid phone number with country code.", "err");
      return;
    }
    box.style.display = "block";
    box.innerHTML = '<div style="font-size:13px;color:#54656f;">Requesting 8-digit pairing code&#8230;</div>';
    xhrRequest("POST", "/api/wa/pair", JSON.stringify({ number: num }), "application/json", function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var rawCode = (d && typeof d.code === "string" && d.code) ? d.code : (d ? d.pairingCode : "");
      var codeVal = wmdText(rawCode, "REQUESTED");
      var pretty = (codeVal.length === 8) ? (codeVal.substring(0, 4) + "-" + codeVal.substring(4)) : codeVal;
      box.innerHTML =
        '<div class="wmd-pair-code">' + escapeHtml(pretty) + '</div>' +
        '<div style="font-size:12px;color:#54656f;margin-top:6px;">Enter this code on your phone in WhatsApp &rarr; Linked Devices &rarr; Link with phone number instead.</div>';
      wmdToast("Pairing code ready: " + pretty, "ok");
      wmdLoadInfo();
    }, function(code, resp) {
      var msg = wmdSafeErr(resp, code, "Pairing failed (HTTP " + code + ").");
      box.innerHTML = '<div style="margin-top:8px;color:#dc2626;font-size:13px;">' + escapeHtml(msg) + '</div>';
      wmdToast(msg, "err");
    });
  }

  function wmdPollEvents() {
    if (wmdPollInFlight) { return; }
    wmdPollInFlight = true;
    var reqEpoch = wmdPollEpoch;
    var reqSinceSeq = wmdLastSeq;
    var bust = String(new Date().getTime());
    xhrRequest("GET", "/api/wa/events?since=" + String(reqSinceSeq) + "&_t=" + bust, null, null, function(text) {
      wmdPollInFlight = false;
      if (reqEpoch !== wmdPollEpoch || !wmdOpen) { return; }
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      if (!d || !wmdIsArray(d.events)) { return; }
      var reloadMsgs = false;
      var reloadChats = false;
      var reloadStatuses = false;
      var hasGap = (d.gap === true);
      if (!hasGap && typeof d.oldestSeq === "number" && reqSinceSeq > 0 && reqSinceSeq < d.oldestSeq - 1) {
        hasGap = true;
      }
      if (hasGap) {
        // Android event ring buffer overflowed since our last cursor; force a full refresh.
        reloadChats = true;
        reloadMsgs = true;
        reloadStatuses = true;
      }
      if (typeof d.latestSeq === "number") {
        if (d.latestSeq < wmdLastSeq) {
          // Host app or server restarted and reset the in-memory sequence counter.
          wmdLastSeq = 0;
          reloadChats = true;
          reloadMsgs = true;
          reloadStatuses = true;
        } else if (d.latestSeq > wmdLastSeq) {
          wmdLastSeq = d.latestSeq;
        }
      }
      var i, ev;
      if (d.events.length > 0) {
        for (i = 0; i < d.events.length; i++) {
          ev = d.events[i] && d.events[i].event ? wmdText(d.events[i].event, "") : "";
          if (ev === "open" || ev === "sse-reconnected") {
            if (ev === "open") {
              wmdClearQrBox("");
              wmdToast("WhatsApp connected!", "ok");
            }
            reloadChats = true;
            reloadMsgs = true;
            reloadStatuses = true;
          } else if (ev === "qr") {
            if (el("wmdPairTabQrBox") && el("wmdPairTabQrBox").style.display === "block" && wmdActivePage === "pair") {
              wmdFetchQrInto("wmdPairTabQrBox");
            }
            if (el("wmdQrDisplayBox") && el("wmdQrDisplayBox").style.display === "block" && wmdActivePage === "settings") {
              wmdFetchQrInto("wmdQrDisplayBox");
            }
          } else if (ev === "close") {
            wmdClearQrBox("Connection closed — tap Show QR Code when ready again.");
          } else if (ev === "logged-out") {
            wmdClearQrBox("Session logged out — recovering for a fresh QR code.");
          } else if (ev === "message" || ev === "message-edited" || ev === "message-deleted" || ev === "message-status" || ev === "reaction") {
            reloadChats = true;
            reloadMsgs = true;
          } else if (ev === "history" || ev === "contacts-synced") {
            reloadChats = true;
          } else if (ev === "status" || ev === "status-deleted") {
            reloadStatuses = true;
          }
        }
        wmdLoadInfo();
        if (reloadChats) { wmdLoadChats(); }
        if (reloadMsgs && wmdActiveChatJid && wmdActivePage === "messages") { wmdLoadMessages(wmdActiveChatJid, false); }
        if (reloadStatuses && wmdActivePage === "statuses") { wmdLoadStatuses(); }
      } else if (reloadChats || reloadMsgs || reloadStatuses) {
        wmdLoadInfo();
        if (reloadChats) { wmdLoadChats(); }
        if (reloadMsgs && wmdActiveChatJid && wmdActivePage === "messages") { wmdLoadMessages(wmdActiveChatJid, false); }
        if (reloadStatuses && wmdActivePage === "statuses") { wmdLoadStatuses(); }
      } else {
        var needsInfo = (wmdActivePage === "pair");
        if (wmdActivePage === "dashboard" && wmdLastEngineInfo) {
          var es = wmdLastEngineInfo.engineState;
          var ems = (wmdLastEngineInfo.engineManager && wmdLastEngineInfo.engineManager.state) ? wmdLastEngineInfo.engineManager.state : "";
          if (es === "starting" || wmdLastEngineInfo.connectionState === "connecting" || ems === "DOWNLOADING_RUNTIME" || ems === "DOWNLOADING_DEPENDENCIES" || ems === "INSTALLING" || ems === "CHECKING_DEVICE" || ems === "VERIFYING_DOWNLOADS" || ems === "VERIFYING_INSTALLATION") {
            needsInfo = true;
          }
        }
        if (needsInfo) { wmdLoadInfo(); }
      }
    }, function() {
      // Clear in-flight guard on failure while keeping wmdLastSeq unchanged to retry next tick.
      wmdPollInFlight = false;
    });
  }

  function wmdOpenLightbox(src, caption, dlHref) {
    var modal = el("wmdMediaModal");
    if (!modal || !src) { return; }
    if (el("wmdLightboxImg")) { el("wmdLightboxImg").src = src; }
    if (el("wmdLightboxCaption")) { el("wmdLightboxCaption").innerHTML = escapeHtml(wmdText(caption, "")); }
    if (el("wmdLightboxDownload")) { el("wmdLightboxDownload").href = dlHref || src; }
    modal.style.display = "block";
    wmdPushHistory("lightbox");
    if (el("wmdLightboxCloseBtn") && el("wmdLightboxCloseBtn").focus) {
      try { el("wmdLightboxCloseBtn").focus(); } catch (e) {}
    }
  }

  function wmdCloseLightbox(fromBack) {
    var modal = el("wmdMediaModal");
    if (!modal || modal.style.display !== "block") { return; }
    modal.style.display = "none";
    if (!fromBack) { wmdPopHistoryQuiet(); }
  }

  function wmdSelectChat(jid, nm, ph) {
    wmdActiveChatJid = jid;
    wmdActiveChatTitle = wmdText(nm, jid);
    wmdClearReply();
    wmdCloseEmojiPicker();
    if (el("wmdThreadAvatar")) {
      el("wmdThreadAvatar").innerHTML = escapeHtml(wmdInitials(nm));
      el("wmdThreadAvatar").style.backgroundColor = wmdAvatarColor(nm);
      el("wmdThreadAvatar").style.color = "#ffffff";
    }
    if (el("wmdThreadOnlineDot")) {
      el("wmdThreadOnlineDot").style.display = wmdIsConnected ? "block" : "none";
    }
    if (el("wmdThreadName")) { el("wmdThreadName").innerHTML = escapeHtml(wmdText(nm, jid)); }
    if (el("wmdThreadPhone")) {
      el("wmdThreadPhone").innerHTML = escapeHtml(wmdText(ph, jid) + (wmdIsConnected ? " · session active" : ""));
    }
    if (wmdIsMobile()) { wmdSetMobileThreadOpen(true, false); }
    wmdRenderChats(el("wmdChatSearchInput") ? el("wmdChatSearchInput").value : "");
    wmdLoadMessages(jid, true);
    xhrRequest("POST", "/api/wa/chats/" + encodeURIComponent(jid) + "/read", "{}", "application/json", function() {
      var i;
      for (i = 0; i < wmdChatsCache.length; i++) {
        if (wmdChatsCache[i].id === jid) { wmdChatsCache[i].unread = 0; wmdChatsCache[i].unreadCount = 0; }
      }
      wmdUpdateUnreadBadges();
      wmdRenderChats(el("wmdChatSearchInput") ? el("wmdChatSearchInput").value : "");
    }, function() {});
  }

  function wmdRenderChats(filter) {
    var wrap = el("wmdChatListWrap");
    if (!wrap) { return; }
    var q = wmdText(filter, "").toLowerCase();
    var html = "";
    var i;
    var count = 0;
    for (i = 0; i < wmdChatsCache.length; i++) {
      var c = wmdChatsCache[i];
      if (!c || !c.id) { continue; }
      var contact = (c.contact && typeof c.contact === "object") ? c.contact : {};
      var name = wmdText(contact.name, wmdText(c.name, c.id));
      var phone = wmdText(contact.phone, "");
      var preview = wmdPreviewText(c.lastMessage, phone);
      if (q && name.toLowerCase().indexOf(q) === -1 && phone.toLowerCase().indexOf(q) === -1 && preview.toLowerCase().indexOf(q) === -1) { continue; }
      count++;
      var unread = wmdSafeCount(c.unreadCount || c.unread);
      var ts = (c.lastMessage && c.lastMessage.timestamp) ? c.lastMessage.timestamp : (c.lastMessageAt || 0);
      var avColor = wmdAvatarColor(name);
      var activeCls = (c.id === wmdActiveChatJid) ? "wmd-chat-row wmd-chat-active" : "wmd-chat-row";
      html += '<div class="' + activeCls + '" tabindex="0" role="button" data-wa-chat="' + escapeAttr(c.id) + '" data-wa-name="' + escapeAttr(name) + '" data-wa-phone="' + escapeAttr(phone) + '">';
      html += '<div class="wmd-avatar-cell"><span class="wmd-avatar" style="background-color:' + avColor + ';color:#ffffff;">' + escapeHtml(wmdInitials(name)) + '</span></div>';
      html += '<div class="wmd-chat-meta">';
      html += '<div class="wmd-chat-top"><div class="wmd-chat-top-l">' + escapeHtml(name) + '</div><div class="wmd-chat-top-r">' + escapeHtml(wmdFormatTime(ts)) + '</div></div>';
      html += '<div class="wmd-chat-bot"><div class="wmd-chat-bot-l' + (unread > 0 ? " wmd-chat-bot-l-unread" : "") + '">' + escapeHtml(preview) + '</div>';
      html += '<div class="wmd-chat-bot-r">' + (unread > 0 ? ('<span class="wmd-unread-badge">' + String(unread > 99 ? "99+" : unread) + '</span>') : '') + '</div></div>';
      html += '</div></div>';
    }
    var offlineBanner = wmdChatsOffline ? '<div style="padding:7px 12px;margin:6px 8px;background:#fff7e6;border:1px solid #f0d399;border-radius:6px;font-size:12px;color:#7a4f01;">Offline cache &mdash; showing last synced chats.</div>' : '';
    wrap.innerHTML = offlineBanner + (count > 0 ? html : '<div style="padding:26px 16px;font-size:13px;color:#667781;text-align:center;">No conversations available yet.</div>');
    var rows = wrap.getElementsByTagName("div");
    for (i = 0; i < rows.length; i++) {
      var jidAttr = rows[i].getAttribute("data-wa-chat");
      if (jidAttr) {
        (function(rowEl, jid, nm, ph) {
          rowEl.onclick = function() { wmdSelectChat(jid, nm, ph); };
          rowEl.onkeydown = function(e) {
            var ev = e || window.event;
            if (ev && (ev.keyCode === 13 || ev.keyCode === 32)) {
              if (ev.preventDefault) { ev.preventDefault(); }
              wmdSelectChat(jid, nm, ph);
            }
          };
        })(rows[i], jidAttr, rows[i].getAttribute("data-wa-name") || jidAttr, rows[i].getAttribute("data-wa-phone") || "");
      }
    }
  }
  """

  private const val JS_PART_3: String = """
  function wmdExtractVcardPhone(vcard) {
    var s = wmdText(vcard, "");
    var m = /TEL[^:]*:([^\r\n]+)/i.exec(s);
    return m && m[1] ? m[1].replace(/^\s+|\s+$/g, "") : "";
  }

  function wmdRenderMediaHtml(m, chatJid) {
    var t = wmdText(m && m.type, "text");
    var med = (m && m.media && typeof m.media === "object") ? m.media : {};
    var rel = wmdText(med.url, "") || wmdText(med.path, "");
    var src = wmdMediaUrl(rel, false);
    var dl = wmdMediaUrl(rel, true);
    var html = "";
    var i;
    if (t === "image" || t === "sticker") {
      if (src) {
        var cls = (t === "sticker") ? "wmd-sticker-img" : "wmd-media-img";
        html += '<img class="' + cls + '" src="' + escapeAttr(src) + '" alt="' + escapeAttr(t) + '" data-wa-lightbox="' + escapeAttr(src) + '" data-wa-dl="' + escapeAttr(dl) + '" data-wa-cap="' + escapeAttr(wmdText(m.text, "")) + '">';
        if (t === "image") {
          html += '<a class="wmd-media-link" href="' + escapeAttr(dl) + '" target="_blank">Download photo</a>';
        }
      } else {
        html += '<div class="wmd-doc-card"><strong>' + (t === "sticker" ? "Sticker" : "Photo") + '</strong>';
        if (med.size) { html += ' <span style="color:#667781;">(' + escapeHtml(formatBytes(med.size)) + ')</span>'; }
        html += '<br><button type="button" class="wmd-btn" style="margin-top:6px;padding:5px 10px;min-height:32px;font-size:12px;" data-wa-dl-msg="' + escapeAttr(m.id) + '" data-wa-dl-chat="' + escapeAttr(chatJid) + '">Download ' + escapeHtml(t) + '</button></div>';
      }
    } else if (t === "voice" || t === "audio") {
      if (src) {
        var aTitle = (t === "voice") ? "Voice message" : wmdText(med.fileName, "Audio");
        html += '<div style="font-size:12px;font-weight:bold;color:#111b21;margin-bottom:2px;">' + escapeHtml(aTitle) + (med.seconds ? (' &middot; ' + escapeHtml(wmdFormatDuration(med.seconds))) : '') + '</div>';
        html += '<audio class="wmd-media-audio" controls preload="metadata" src="' + escapeAttr(src) + '"></audio>';
        html += '<a class="wmd-media-link" href="' + escapeAttr(dl) + '" target="_blank">Download audio</a>';
      } else {
        html += '<div class="wmd-doc-card"><strong>' + (t === "voice" ? "Voice message" : wmdText(med.fileName, "Audio")) + '</strong>';
        if (med.seconds) { html += ' <span style="color:#667781;">(' + escapeHtml(wmdFormatDuration(med.seconds)) + ')</span>'; }
        html += '<br><button type="button" class="wmd-btn" style="margin-top:6px;padding:5px 10px;min-height:32px;font-size:12px;" data-wa-dl-msg="' + escapeAttr(m.id) + '" data-wa-dl-chat="' + escapeAttr(chatJid) + '">Download ' + (t === "voice" ? "voice note" : "audio") + '</button></div>';
      }
    } else if (t === "video" || t === "gif" || t === "video_note") {
      if (src) {
        html += '<video class="wmd-media-video" controls playsinline preload="metadata" src="' + escapeAttr(src) + '"></video>';
        html += '<a class="wmd-media-link" href="' + escapeAttr(dl) + '" target="_blank">Download ' + (t === "gif" ? "GIF" : "video") + (med.seconds ? (' (' + escapeHtml(wmdFormatDuration(med.seconds)) + ')') : '') + '</a>';
      } else {
        html += '<div class="wmd-doc-card"><strong>' + (t === "gif" ? "GIF" : (t === "video_note" ? "Video note" : "Video")) + '</strong>';
        if (med.seconds) { html += ' <span style="color:#667781;">(' + escapeHtml(wmdFormatDuration(med.seconds)) + ')</span>'; }
        html += '<br><button type="button" class="wmd-btn" style="margin-top:6px;padding:5px 10px;min-height:32px;font-size:12px;" data-wa-dl-msg="' + escapeAttr(m.id) + '" data-wa-dl-chat="' + escapeAttr(chatJid) + '">Download ' + escapeHtml(t) + '</button></div>';
      }
    } else if (t === "document") {
      var docName = wmdText(med.fileName, wmdText(m.text, "Document"));
      html += '<div class="wmd-doc-card"><strong>&#128196; ' + escapeHtml(docName) + '</strong>';
      if (med.size) { html += ' <span style="color:#667781;">(' + escapeHtml(formatBytes(med.size)) + ')</span>'; }
      if (med.mimetype) { html += '<div style="font-size:11px;color:#667781;">' + escapeHtml(wmdText(med.mimetype, "")) + '</div>'; }
      if (dl) {
        html += '<a class="wmd-media-link" href="' + escapeAttr(dl) + '" target="_blank">Download file</a>';
      } else {
        html += '<button type="button" class="wmd-btn" style="margin-top:6px;padding:5px 10px;min-height:32px;font-size:12px;" data-wa-dl-msg="' + escapeAttr(m.id) + '" data-wa-dl-chat="' + escapeAttr(chatJid) + '">Fetch document</button>';
      }
      html += '</div>';
    } else if (t === "location" && m.location && typeof m.location === "object") {
      var locName = wmdText(m.location.name, "Shared Location");
      var locAddr = wmdText(m.location.address, "");
      var lat = m.location.latitude;
      var lng = m.location.longitude;
      var coords = (lat !== undefined && lng !== undefined && lat !== null && lng !== null) ? (String(lat) + ", " + String(lng)) : "";
      html += '<div class="wmd-doc-card"><strong>&#128205; ' + escapeHtml(locName) + '</strong>';
      if (locAddr || coords) { html += '<div style="font-size:12px;color:#54656f;margin-top:2px;">' + escapeHtml(locAddr || coords) + '</div>'; }
      if (coords) {
        html += '<a class="wmd-media-link" href="https://maps.google.com/?q=' + encodeURIComponent(coords) + '" target="_blank">Open map</a>';
      }
      html += '</div>';
    } else if (t === "contact" && m.contacts && m.contacts.length) {
      html += '<div class="wmd-doc-card"><strong>&#128100; Contact</strong>';
      for (i = 0; i < m.contacts.length; i++) {
        var cc = m.contacts[i] || {};
        var cNm = wmdText(cc.name, "Shared contact");
        var cPh = wmdExtractVcardPhone(cc.vcard);
        html += '<div style="margin-top:3px;">' + escapeHtml(cNm) + (cPh ? (' <span style="color:#667781;">(' + escapeHtml(cPh) + ')</span>') : '') + '</div>';
      }
      html += '</div>';
    } else if (t === "poll") {
      html += '<div class="wmd-doc-card"><strong>&#128202; ' + escapeHtml(wmdText(m.text, "Poll")) + '</strong>';
      if (m.options && m.options.length) {
        for (i = 0; i < m.options.length; i++) {
          html += '<span class="wmd-poll-opt">' + escapeHtml(wmdText(m.options[i], "Option")) + '</span>';
        }
      }
      html += '</div>';
    }
    return html;
  }

  function wmdLoadChats() {
    xhrRequest("GET", "/api/wa/chats?limit=100&_t=" + String(new Date().getTime()), null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      wmdChatsCache = (d && wmdIsArray(d.chats)) ? d.chats : [];
      wmdChatsOffline = !!(d && d.offline);
      wmdUpdateUnreadBadges();
      wmdRenderChats(el("wmdChatSearchInput") ? el("wmdChatSearchInput").value : "");
    }, function(code, resp) {
      wmdChatsCache = [];
      wmdChatsOffline = false;
      wmdUpdateUnreadBadges();
      var wrap = el("wmdChatListWrap");
      if (!wrap) { return; }
      var msg = wmdSafeErr(resp, code, "Unable to load conversations.");
      wrap.innerHTML =
        '<div class="wmd-chat-error">' +
          '<div>' + escapeHtml(msg) + '</div>' +
          '<div style="margin-top:10px;"><button type="button" class="wmd-btn" id="wmdChatsRetryBtn">Retry</button></div>' +
        '</div>';
      if (el("wmdChatsRetryBtn")) {
        el("wmdChatsRetryBtn").onclick = function() { wmdLoadChats(); };
      }
    });
  }

  function wmdBindThreadInteractive(bodyEl, jid) {
    var i;
    var imgs = bodyEl.getElementsByTagName("img");
    for (i = 0; i < imgs.length; i++) {
      (function(im) {
        if (im.getAttribute("data-wa-lightbox")) {
          im.onclick = function() {
            wmdOpenLightbox(im.getAttribute("data-wa-lightbox"), im.getAttribute("data-wa-cap") || "", im.getAttribute("data-wa-dl") || "");
          };
        }
        im.onerror = function() {
          var note = document.createElement("div");
          note.className = "wmd-doc-card";
          note.innerHTML = 'Preview could not load. <a class="wmd-media-link" href="' + escapeAttr(im.getAttribute("data-wa-dl") || im.src) + '" target="_blank">Open file</a>';
          if (im.parentNode) { im.parentNode.replaceChild(note, im); }
        };
      })(imgs[i]);
    }
    var btns = bodyEl.getElementsByTagName("button");
    for (i = 0; i < btns.length; i++) {
      var dlId = btns[i].getAttribute("data-wa-dl-msg");
      if (dlId) {
        (function(btn, mid, cjid) {
          btn.onclick = function() {
            btn.disabled = true;
            btn.innerHTML = "Downloading&#8230;";
            xhrRequest("POST", "/api/wa/messages/" + encodeURIComponent(mid) + "/download", JSON.stringify({ chat: cjid }), "application/json", function() {
              wmdToast("Media downloaded.", "ok");
              wmdLoadMessages(cjid, false);
            }, function(code, resp) {
              btn.disabled = false;
              btn.innerHTML = "Retry download";
              wmdToast(wmdSafeErr(resp, code, "Download failed (HTTP " + code + ")."), "err");
            });
          };
        })(btns[i], dlId, btns[i].getAttribute("data-wa-dl-chat") || jid);
      }
      var rxId = btns[i].getAttribute("data-wa-rx-msg");
      if (rxId) {
        (function(btn, mid, emo) {
          btn.onclick = function() {
            xhrRequest("POST", "/api/wa/messages/" + encodeURIComponent(mid) + "/react", JSON.stringify({ chat: jid, emoji: emo }), "application/json", function() {
              wmdLoadMessages(jid, false);
            }, function(code, resp) {
              wmdToast(wmdSafeErr(resp, code, "Reaction failed."), "err");
            });
          };
        })(btns[i], rxId, btns[i].getAttribute("data-wa-rx-emoji") || "");
      }
      var editId = btns[i].getAttribute("data-wa-edit-msg");
      if (editId) {
        (function(btn, mid, oldTxt) {
          btn.onclick = function() {
            var next = window.prompt ? window.prompt("Edit message:", oldTxt) : null;
            if (next === null || next === undefined) { return; }
            xhrRequest("POST", "/api/wa/messages/" + encodeURIComponent(mid) + "/edit", JSON.stringify({ chat: jid, text: next }), "application/json", function() {
              wmdToast("Message updated.", "ok");
              wmdLoadMessages(jid, false);
            }, function(code, resp) {
              wmdToast(wmdSafeErr(resp, code, "Edit failed."), "err");
            });
          };
        })(btns[i], editId, btns[i].getAttribute("data-wa-edit-text") || "");
      }
      var repId = btns[i].getAttribute("data-wa-reply-msg");
      if (repId) {
        (function(btn, mid) {
          btn.onclick = function() {
            wmdSetReply(mid);
          };
        })(btns[i], repId);
      }
      var delId = btns[i].getAttribute("data-wa-del-msg");
      if (delId) {
        (function(btn, mid) {
          btn.onclick = function() {
            if (window.confirm && !window.confirm("Delete this message for everyone?")) { return; }
            xhrRequest("DELETE", "/api/wa/messages/" + encodeURIComponent(mid) + "?chat=" + encodeURIComponent(jid), null, null, function() {
              wmdToast("Message deleted.", "ok");
              wmdLoadMessages(jid, false);
              wmdLoadChats();
            }, function(code, resp) {
              wmdToast(wmdSafeErr(resp, code, "Delete failed."), "err");
            });
          };
        })(btns[i], delId);
      }
    }
    var qBoxes = bodyEl.getElementsByTagName("div");
    for (i = 0; i < qBoxes.length; i++) {
      var jumpId = qBoxes[i].getAttribute("data-wa-jump-msg");
      if (jumpId) {
        (function(box, tid) {
          box.onclick = function() {
            var targetEl = document.getElementById("wmd-msg-" + tid);
            if (targetEl && targetEl.scrollIntoView) {
              targetEl.scrollIntoView(true);
              var baseCls = targetEl.className.replace(/\s*wmd-bubble-flash\b/g, "");
              targetEl.className = baseCls + " wmd-bubble-flash";
              setTimeout(function() { targetEl.className = baseCls; }, 1200);
            } else {
              wmdToast("Original message is older than loaded history.", "");
            }
          };
        })(qBoxes[i], jumpId);
      }
    }
  }

  function wmdLoadMessages(jid, forceScroll) {
    var bodyEl = el("wmdThreadBody");
    if (!bodyEl || !jid) { return; }
    var nearBottom = forceScroll || (wmdCurrentThreadLoadedJid !== jid) || (bodyEl.scrollHeight - bodyEl.scrollTop - bodyEl.clientHeight < 120);
    xhrRequest("GET", "/api/wa/chats/" + encodeURIComponent(jid) + "/messages?limit=80&_t=" + String(new Date().getTime()), null, null, function(text) {
      if (wmdActiveChatJid !== jid) { return; }
      wmdCurrentThreadLoadedJid = jid;
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var list = (d && wmdIsArray(d.messages)) ? d.messages : [];
      var msgMap = {};
      var i, r;
      for (i = 0; i < list.length; i++) {
        if (list[i] && list[i].id) { msgMap[list[i].id] = list[i]; }
      }
      wmdMessagesCache = msgMap;
      var offlineMsgBanner = (d && d.offline) ? '<div style="padding:7px 12px;margin:0 0 10px 0;background:#fff7e6;border:1px solid #f0d399;border-radius:6px;font-size:12px;color:#7a4f01;text-align:center;">Offline cache &mdash; showing last synced messages.</div>' : '';
      if (!list.length) {
        bodyEl.innerHTML = offlineMsgBanner + '<div class="wmd-empty-bot-card"><div class="wmd-empty-bot-title">No messages yet</div><div class="wmd-empty-bot-sub">Send a message below to start this conversation.</div></div>';
        return;
      }
      var html = offlineMsgBanner;
      var lastDateKey = "";
      var shownCount = 0;
      for (i = 0; i < list.length; i++) {
        var m = list[i];
        if (!m) { continue; }
        var mt = wmdText(m.type, "text");
        if (mt === "protocol" || mt === "reaction") { continue; }
        shownCount++;
        var dk = wmdDateKey(m.timestamp);
        if (dk && dk !== lastDateKey) {
          lastDateKey = dk;
          html += '<div class="wmd-date-sep"><span class="wmd-date-pill">' + escapeHtml(wmdDateLabel(m.timestamp)) + '</span></div>';
        }
        var isStickerOnly = (mt === "sticker" && !m.deleted && !m.text);
        var outCls = m.fromMe ? "wmd-bubble-row wmd-bubble-row-out" : "wmd-bubble-row";
        var bCls = m.fromMe ? "wmd-bubble wmd-bubble-out" : "wmd-bubble wmd-bubble-in";
        if (isStickerOnly) { bCls += " wmd-bubble-sticker"; }
        html += '<div class="' + outCls + '"><div class="' + bCls + '" id="wmd-msg-' + escapeAttr(m.id) + '">';
        if (m.quoted && m.quoted.id && !m.deleted) {
          var qMsg = msgMap[m.quoted.id];
          var qSender = "Original message";
          if (qMsg) {
            qSender = qMsg.fromMe ? "You" : wmdText(qMsg.fromName, wmdActiveChatTitle || "Message");
          } else if (m.quoted.from) {
            qSender = wmdText(m.quoted.from, "").split("@")[0] || "Message";
          }
          var qPreview = qMsg ? wmdPreviewText(qMsg, "") : "Original message";
          html += '<div class="wmd-quote-box" data-wa-jump-msg="' + escapeAttr(m.quoted.id) + '"><div class="wmd-quote-sender">' + escapeHtml(qSender) + '</div>' + escapeHtml(qPreview || "Original message") + '</div>';
        }
        if (m.viewOnce && !m.deleted) {
          html += '<div style="font-size:11px;font-weight:bold;color:#008069;margin-bottom:3px;">&#9312; View once</div>';
        }
        var msgTxt = wmdText(m.text, "");
        if (m.deleted) {
          html += '<div style="font-style:italic;color:#667781;">This message was deleted</div>';
        } else {
          html += wmdRenderMediaHtml(m, jid);
          if (msgTxt && mt !== "poll" && mt !== "document") {
            html += '<div class="wmd-bubble-text">' + escapeHtml(msgTxt) + '</div>';
          } else if (mt === "text" || mt === "unknown") {
            html += '<div class="wmd-bubble-text">' + escapeHtml(msgTxt || "Unsupported message") + '</div>';
          }
        }
        var st = wmdText(m.status, "").toLowerCase();
        var tickHtml = "";
        if (m.fromMe) {
          if (st === "read" || st === "played") {
            tickHtml = ' <span class="wmd-tick-read">&#10003;&#10003;</span>';
          } else if (st === "delivered") {
            tickHtml = ' <span class="wmd-tick">&#10003;&#10003;</span>';
          } else {
            tickHtml = ' <span class="wmd-tick">&#10003;</span>';
          }
        }
        html += '<div class="wmd-bubble-foot">' + (m.edited && !m.deleted ? "edited &middot; " : "") + escapeHtml(wmdFormatTime(m.timestamp)) + tickHtml + '</div>';
        if (!m.deleted) {
          html += '<div class="wmd-msg-actions">';
          html += '<button type="button" class="wmd-msg-act-btn" data-wa-reply-msg="' + escapeAttr(m.id) + '">Reply</button>';
          html += '<button type="button" class="wmd-msg-act-btn" data-wa-rx-msg="' + escapeAttr(m.id) + '" data-wa-rx-emoji="&#128077;" title="React thumbs up">&#128077;</button>';
          html += '<button type="button" class="wmd-msg-act-btn" data-wa-rx-msg="' + escapeAttr(m.id) + '" data-wa-rx-emoji="&#10084;&#65039;" title="React heart">&#10084;&#65039;</button>';
          if (m.fromMe && mt === "text") {
            html += '<button type="button" class="wmd-msg-act-btn" data-wa-edit-msg="' + escapeAttr(m.id) + '" data-wa-edit-text="' + escapeAttr(msgTxt) + '">Edit</button>';
          }
          if (m.fromMe) {
            html += '<button type="button" class="wmd-msg-act-btn" data-wa-del-msg="' + escapeAttr(m.id) + '">Delete</button>';
          }
          html += '</div>';
        }
        html += '</div>';
        if (m.reactions && m.reactions.length) {
          html += '<div class="wmd-rx-row">';
          for (r = 0; r < m.reactions.length; r++) {
            var emo = wmdText(m.reactions[r] && m.reactions[r].emoji, "");
            if (emo) { html += '<span class="wmd-rx-pill">' + escapeHtml(emo) + '</span>'; }
          }
          html += '</div>';
        }
        html += '</div>';
      }
      bodyEl.innerHTML = shownCount > 0 ? html : '<div class="wmd-empty-bot-card"><div class="wmd-empty-bot-title">No displayable messages</div><div class="wmd-empty-bot-sub">New messages will appear here automatically.</div></div>';
      if (nearBottom) { bodyEl.scrollTop = bodyEl.scrollHeight; }
      wmdBindThreadInteractive(bodyEl, jid);
    }, function(code, resp) {
      bodyEl.innerHTML =
        '<div class="wmd-chat-error">' +
          '<div>' + escapeHtml(wmdSafeErr(resp, code, "Engine offline or unavailable.")) + '</div>' +
          '<div style="margin-top:10px;"><button type="button" class="wmd-btn" id="wmdThreadRetryBtn">Retry</button></div>' +
        '</div>';
      if (el("wmdThreadRetryBtn")) {
        el("wmdThreadRetryBtn").onclick = function() { wmdLoadMessages(jid, true); };
      }
    });
  }

  function wmdLoadContacts() {
    var tbody = el("wmdContactsBody");
    var q = el("wmdContactSearchInput") ? encodeURIComponent(el("wmdContactSearchInput").value || "") : "";
    var saved = (el("wmdContactsSavedOnly") && el("wmdContactsSavedOnly").checked) ? "&saved=true" : "";
    xhrRequest("GET", "/api/wa/contacts?search=" + q + saved + "&limit=100", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var list = (d && wmdIsArray(d.contacts)) ? d.contacts : [];
      if (el("wmdContactsCountSub")) {
        el("wmdContactsCountSub").innerHTML = "Personal WhatsApp contacts (" + String((d && d.total) || list.length) + " total)";
      }
      if (!tbody) { return; }
      if (!list.length) {
        tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:#667781;padding:24px;">No contacts yet</td></tr>';
        return;
      }
      var html = "";
      var i;
      for (i = 0; i < list.length; i++) {
        var c = list[i] || {};
        var nm = wmdText(c.name, wmdText(c.jid, "Contact"));
        var ph = wmdText(c.phone, "");
        html += '<tr><td><span class="wmd-avatar" style="width:32px;height:32px;line-height:32px;font-size:11px;margin-right:8px;background-color:' + wmdAvatarColor(nm) + ';color:#ffffff;">' + escapeHtml(wmdInitials(nm)) + '</span>' + escapeHtml(nm) + '</td>';
        html += '<td>' + escapeHtml(ph) + '</td>';
        html += '<td class="wmd-col-hide-mob">' + (c.saved ? "Saved" : "Push name") + '</td>';
        html += '<td><button type="button" class="wmd-btn wmd-btn-green" style="padding:6px 10px;min-height:36px;font-size:12px;margin:0;" data-wa-msg-jid="' + escapeAttr(c.jid) + '" data-wa-msg-name="' + escapeAttr(nm) + '" data-wa-msg-phone="' + escapeAttr(ph) + '">Chat</button></td></tr>';
      }
      tbody.innerHTML = html;
      var btns = tbody.getElementsByTagName("button");
      for (i = 0; i < btns.length; i++) {
        var msgJid = btns[i].getAttribute("data-wa-msg-jid");
        if (msgJid) {
          (function(btnEl, jid, nm, ph) {
            btnEl.onclick = function() {
              wmdSetNav("messages");
              wmdSelectChat(jid, nm, ph);
            };
          })(btns[i], msgJid, btns[i].getAttribute("data-wa-msg-name") || msgJid, btns[i].getAttribute("data-wa-msg-phone") || "");
        }
      }
    }, function(code, resp) {
      if (tbody) {
        tbody.innerHTML =
          '<tr><td colspan="4" class="wmd-chat-error">' +
            '<div>' + escapeHtml(wmdSafeErr(resp, code, "Engine offline or unavailable.")) + '</div>' +
            '<div style="margin-top:10px;"><button type="button" class="wmd-btn" id="wmdContactsRetryBtn">Retry</button></div>' +
          '</td></tr>';
        if (el("wmdContactsRetryBtn")) {
          el("wmdContactsRetryBtn").onclick = function() { wmdLoadContacts(); };
        }
      }
    });
  }

  function wmdLoadStatuses() {
    var wrap = el("wmdStatusesList");
    if (!wrap) { return; }
    xhrRequest("GET", "/api/wa/statuses", null, null, function(text) {
      var d = null;
      try { d = JSON.parse(text); } catch (e) {}
      var list = (d && wmdIsArray(d.statuses)) ? d.statuses : [];
      if (!list.length) {
        wrap.innerHTML = '<div class="wmd-card" style="text-align:center;color:#667781;">No active statuses in the last 24 hours.</div>';
        return;
      }
      var html = "";
      if (d && d.offline) {
        html += '<div class="wmd-card" style="padding:8px 12px;margin-bottom:8px;background:#fff7e6;border:1px solid #f0d399;font-size:12px;color:#7a4f01;">Offline cache &mdash; showing last synced statuses.</div>';
      }
      var i, g, j;
      var groupMap = {};
      var groupKeys = [];
      for (i = 0; i < list.length; i++) {
        var rawItem = list[i] || {};
        var rPoster = wmdText(rawItem.poster, wmdText(rawItem.from, ""));
        var rPhone = wmdText(rawItem.posterPhone, "");
        if (!rPhone && rPoster && rPoster.indexOf("@s.whatsapp.net") > 0) {
          rPhone = rPoster.split("@")[0].replace(/[^0-9]/g, "");
        }
        var rName = wmdText(rawItem.fromName, wmdText(rawItem.posterName, ""));
        if (rName === "null") { rName = ""; }
        var dispName;
        if (rawItem.fromMe) { dispName = "My Status"; }
        else if (rName && rName.indexOf("@lid") < 0) { dispName = rName; }
        else if (rPhone) { dispName = "+" + rPhone; }
        else if (rName) { dispName = rName; }
        else if (rPoster) { dispName = rPoster; }
        else { dispName = "Unknown Contact"; }
        var gKey = rawItem.fromMe ? "__me__" : (rPhone ? ("pn:" + rPhone) : ("jid:" + rPoster.toLowerCase()));
        if (!groupMap[gKey]) {
          groupMap[gKey] = { key: gKey, name: dispName, phone: rPhone, isMine: !!rawItem.fromMe, latest: 0, items: [] };
          groupKeys.push(gKey);
        }
        var grpObj = groupMap[gKey];
        if (!grpObj.isMine && dispName.indexOf("@lid") < 0 && grpObj.name.indexOf("@lid") >= 0) { grpObj.name = dispName; }
        if (!grpObj.phone && rPhone) { grpObj.phone = rPhone; }
        var itemTs = Number(rawItem.timestamp) || 0;
        if (itemTs > grpObj.latest) { grpObj.latest = itemTs; }
        grpObj.items.push({ s: rawItem, rawPoster: rPoster, phoneStr: rPhone, poster: dispName });
      }
      groupKeys.sort(function(a, b) {
        var ga = groupMap[a];
        var gb = groupMap[b];
        if (ga.isMine !== gb.isMine) { return ga.isMine ? -1 : 1; }
        return gb.latest - ga.latest;
      });
      for (g = 0; g < groupKeys.length; g++) {
        var grp = groupMap[groupKeys[g]];
        var ringBorder = grp.isMine ? "#d9dfe5" : "#00a884";
        var countLabel = String(grp.items.length) + (grp.items.length === 1 ? " update" : " updates");
        html += '<div class="wmd-card" style="padding:10px 12px;margin-bottom:10px;border:1px solid ' + ringBorder + ';">';
        html += '<div role="button" tabindex="0" data-wa-st-grp="wmdStGrpBody_' + String(g) + '" style="cursor:pointer;">';
        html += '<table style="width:100%;border-collapse:collapse;"><tr>';
        html += '<td style="width:44px;vertical-align:middle;"><span class="wmd-avatar" style="background-color:' + (grp.isMine ? "#54656f" : wmdAvatarColor(grp.name)) + ';color:#ffffff;border:2px solid ' + ringBorder + ';">' + escapeHtml(grp.isMine ? "ME" : wmdInitials(grp.name)) + '</span></td>';
        html += '<td style="vertical-align:middle;padding-left:8px;"><div><strong>' + escapeHtml(grp.name) + '</strong>';
        if (!grp.isMine && grp.phone && grp.name.indexOf(grp.phone) < 0) {
          html += ' <span style="font-size:11px;color:#54656f;font-family:monospace;">(+' + escapeHtml(grp.phone) + ')</span>';
        }
        html += '</div><div style="font-size:11px;color:#667781;">' + escapeHtml(countLabel) + ' &middot; ' + escapeHtml(wmdFormatTime(grp.latest)) + '</div></td>';
        html += '<td style="width:68px;text-align:right;vertical-align:middle;"><span style="font-size:11px;font-weight:bold;color:#008069;">View</span></td>';
        html += '</tr></table></div>';
        html += '<div id="wmdStGrpBody_' + String(g) + '" style="display:none;margin-top:10px;padding-top:10px;border-top:1px solid #e9edef;">';
        for (j = 0; j < grp.items.length; j++) {
          var entry = grp.items[j];
          var s = entry.s;
          var rawPoster = entry.rawPoster;
          var med = (s.media && typeof s.media === "object") ? s.media : {};
          var rel = wmdText(med.url, "") || wmdText(med.path, "");
          var src = wmdMediaUrl(rel, false);
          var dl = wmdMediaUrl(rel, true);
          var stType = wmdText(s.type, "text");
          var stText = wmdText(s.text, "");
          var stSize = med.size ? Number(med.size) : 0;
          var sizeTxt = "";
          if (stSize >= 1048576) { sizeTxt = (Math.round((stSize / 1048576) * 10) / 10) + " MB"; }
          else if (stSize > 0) { sizeTxt = Math.max(1, Math.round(stSize / 1024)) + " KB"; }
          var isMedia = (stType === "image" || stType === "video" || stType === "audio" || stType === "voice" || stType === "gif" || stType === "sticker" || stType === "document" || stType === "video_note");
          html += '<div style="padding:8px 0;' + (j > 0 ? 'border-top:1px dashed #e9edef;' : '') + '">';
          html += '<div style="font-size:11px;color:#667781;">Update ' + String(j + 1) + ' of ' + String(grp.items.length) + ' &middot; ' + escapeHtml(wmdFormatTime(s.timestamp)) + '</div>';
          if (isMedia) {
            var badgeText = stType.replace("_", " ").toUpperCase();
            if (sizeTxt) { badgeText += " &middot; " + escapeHtml(sizeTxt); }
            if (src) { badgeText += " &middot; Saved"; }
            html += '<div style="margin-top:6px;"><span style="display:inline-block;padding:2px 7px;border-radius:6px;background:#f0f2f5;border:1px solid #d9dfe5;font-size:11px;color:#54656f;">' + badgeText + '</span></div>';
          }
          if (src && (stType === "image" || stType === "sticker")) {
            html += '<div style="margin-top:8px;"><img class="wmd-media-img" src="' + escapeAttr(src) + '" alt="Status image" data-wa-lightbox="' + escapeAttr(src) + '" data-wa-dl="' + escapeAttr(dl) + '" data-wa-cap="' + escapeAttr(stText) + '"></div>';
          } else if (src && (stType === "video" || stType === "gif" || stType === "video_note")) {
            html += '<div style="margin-top:8px;"><video class="wmd-media-video" controls playsinline preload="metadata" src="' + escapeAttr(src) + '"></video></div>';
          } else if (src && (stType === "audio" || stType === "voice")) {
            html += '<div style="margin-top:8px;"><audio class="wmd-media-audio" controls preload="metadata" src="' + escapeAttr(src) + '"></audio></div>';
          } else if (src && stType === "document") {
            html += '<div style="margin-top:8px;"><span style="font-size:13px;color:#3b4a54;">' + escapeHtml(wmdText(med.fileName, "Document")) + '</span></div>';
          } else if (!src && isMedia) {
            html += '<div style="margin-top:8px;"><button type="button" class="wmd-btn" data-wa-st-dl="' + escapeAttr(s.id) + '" data-wa-st-poster="' + escapeAttr(rawPoster) + '">Fetch ' + escapeHtml(stType.replace("_", " ")) + (sizeTxt ? ' (' + escapeHtml(sizeTxt) + ')' : '') + '</button></div>';
          }
          if (stText) {
            html += '<div style="margin-top:6px;font-size:14px;color:#3b4a54;">' + escapeHtml(stText) + '</div>';
          }
          html += '<div style="margin-top:8px;">';
          if (dl) { html += '<a class="wmd-media-link" href="' + escapeAttr(dl) + '" target="_blank">Download</a>'; }
          if (!s.fromMe) {
            html += '<button type="button" class="wmd-btn" style="padding:4px 10px;min-height:32px;font-size:12px;" data-wa-st-view="' + escapeAttr(s.id) + '" data-wa-st-poster="' + escapeAttr(rawPoster) + '">Mark Viewed</button>';
          } else {
            html += '<button type="button" class="wmd-btn wmd-btn-danger" style="padding:4px 10px;min-height:32px;font-size:12px;" data-wa-st-del="' + escapeAttr(s.id) + '">Delete</button>';
          }
          html += '</div></div>';
        }
        html += '</div></div>';
      }
      wrap.innerHTML = html;
      var divs = wrap.getElementsByTagName("div");
      for (i = 0; i < divs.length; i++) {
        var tid = divs[i].getAttribute("data-wa-st-grp");
        if (tid) {
          (function(hdr, targetId) {
            hdr.onclick = function() {
              var body = el(targetId);
              if (body) { body.style.display = (body.style.display === "none") ? "block" : "none"; }
            };
          })(divs[i], tid);
        }
      }
      var imgs = wrap.getElementsByTagName("img");
      for (i = 0; i < imgs.length; i++) {
        (function(im) {
          if (im.getAttribute("data-wa-lightbox")) {
            im.onclick = function() {
              wmdOpenLightbox(im.getAttribute("data-wa-lightbox"), im.getAttribute("data-wa-cap") || "", im.getAttribute("data-wa-dl") || "");
            };
          }
          im.onerror = function() {
            var ph = document.createElement("div");
            ph.style.cssText = "padding:10px;background:#f0f2f5;border:1px solid #d9dfe5;border-radius:10px;font-size:12px;color:#54656f;";
            ph.innerHTML = "Preview unavailable";
            if (im.parentNode) { im.parentNode.replaceChild(ph, im); }
          };
        })(imgs[i]);
      }
      var btns = wrap.getElementsByTagName("button");
      for (i = 0; i < btns.length; i++) {
        var dlSid = btns[i].getAttribute("data-wa-st-dl");
        if (dlSid) {
          (function(btn, sid, poster) {
            btn.onclick = function() {
              btn.disabled = true;
              btn.innerHTML = "Fetching&#8230;";
              xhrRequest("POST", "/api/wa/statuses/" + encodeURIComponent(sid) + "/download", JSON.stringify({ poster: poster }), "application/json", function() {
                wmdToast("Status media downloaded.", "ok");
                wmdLoadStatuses();
              }, function(c, r) {
                btn.disabled = false;
                btn.innerHTML = "Retry fetch";
                wmdToast(wmdSafeErr(r, c, "Status download failed."), "err");
              });
            };
          })(btns[i], dlSid, btns[i].getAttribute("data-wa-st-poster") || "");
        }
        var viewSid = btns[i].getAttribute("data-wa-st-view");
        if (viewSid) {
          (function(btn, sid, poster) {
            btn.onclick = function() {
              xhrRequest("POST", "/api/wa/statuses/" + encodeURIComponent(sid) + "/view", JSON.stringify({ poster: poster }), "application/json", function() {
                wmdToast("Marked as viewed.", "ok");
              }, function(c, r) {
                wmdToast(wmdSafeErr(r, c, "Could not mark viewed."), "err");
              });
            };
          })(btns[i], viewSid, btns[i].getAttribute("data-wa-st-poster") || "");
        }
        var delSid = btns[i].getAttribute("data-wa-st-del");
        if (delSid) {
          (function(btn, sid) {
            btn.onclick = function() {
              if (window.confirm && !window.confirm("Delete this status?")) { return; }
              xhrRequest("DELETE", "/api/wa/statuses/" + encodeURIComponent(sid), null, null, function() {
                wmdToast("Status deleted.", "ok");
                wmdLoadStatuses();
              }, function(c, r) {
                wmdToast(wmdSafeErr(r, c, "Could not delete status."), "err");
              });
            };
          })(btns[i], delSid);
        }
      }
    }, function(code, resp) {
      wrap.innerHTML =
        '<div class="wmd-card wmd-chat-error">' +
          '<div>' + escapeHtml(wmdSafeErr(resp, code, "Engine offline or unavailable.")) + '</div>' +
          '<div style="margin-top:10px;"><button type="button" class="wmd-btn" id="wmdStatusesRetryBtn">Retry</button></div>' +
        '</div>';
      if (el("wmdStatusesRetryBtn")) {
        el("wmdStatusesRetryBtn").onclick = function() { wmdLoadStatuses(); };
      }
    });
  }

  function wmdClearReply() {
    wmdReplyTo = null;
    if (el("wmdReplyBar")) { el("wmdReplyBar").style.display = "none"; }
    if (el("wmdMsgInput")) { el("wmdMsgInput").placeholder = "Message..."; }
    wmdResizeLayout();
  }

  function wmdSetReply(msgId) {
    var msg = wmdMessagesCache ? wmdMessagesCache[msgId] : null;
    if (!msg) { return; }
    var sender = msg.fromMe ? "You" : wmdText(msg.fromName, wmdActiveChatTitle || "Message");
    var preview = wmdPreviewText(msg, "Message");
    wmdReplyTo = { id: msg.id, sender: sender, preview: preview };
    if (el("wmdReplyTitle")) { el("wmdReplyTitle").innerHTML = "Replying to " + escapeHtml(sender); }
    if (el("wmdReplyText")) { el("wmdReplyText").innerHTML = escapeHtml(preview); }
    if (el("wmdReplyBar")) { el("wmdReplyBar").style.display = "table"; }
    if (el("wmdMsgInput")) {
      el("wmdMsgInput").placeholder = "Type a reply...";
      try { el("wmdMsgInput").focus(); } catch (e) {}
    }
    wmdResizeLayout();
    setTimeout(wmdResizeLayout, 0);
  }

  function wmdInferMediaType(file) {
    var mime = (file && file.type) ? String(file.type).toLowerCase() : "";
    var name = (file && file.name) ? String(file.name).toLowerCase() : "";
    if (mime.indexOf("image/") === 0 && mime !== "image/webp") { return "image"; }
    if (mime.indexOf("video/") === 0) { return "video"; }
    if (mime.indexOf("audio/") === 0) { return "audio"; }
    if (/\.(jpg|jpeg|png|gif)$/i.test(name)) { return "image"; }
    if (/\.(mp4|3gp|mov)$/i.test(name)) { return "video"; }
    if (/\.(mp3|m4a|aac|ogg|opus|amr)$/i.test(name)) { return "audio"; }
    return "document";
  }

  function wmdSendActiveText() {
    var inp = el("wmdMsgInput");
    var txt = inp ? wmdText(inp.value, "").replace(/^\s+|\s+$/g, "") : "";
    if (!wmdActiveChatJid) { wmdToast("Select a conversation first.", "err"); return; }
    if (!txt) { return; }
    wmdCloseEmojiPicker();
    var btn = el("wmdSendMsgBtn");
    if (btn) { btn.disabled = true; }
    var payload = { to: wmdActiveChatJid, type: "text", text: txt };
    if (wmdReplyTo && wmdReplyTo.id) { payload.quoted = wmdReplyTo.id; }
    xhrRequest("POST", "/api/wa/messages", JSON.stringify(payload), "application/json", function() {
      if (btn) { btn.disabled = false; }
      if (inp) { inp.value = ""; }
      wmdClearReply();
      wmdLoadMessages(wmdActiveChatJid, true);
      wmdLoadChats();
    }, function(code, resp) {
      if (btn) { btn.disabled = false; }
      wmdToast(wmdSafeErr(resp, code, "Failed to send message (HTTP " + code + ")."), "err");
    });
  }

  function wmdSendSelectedMedia(file) {
    if (!file) { return; }
    if (!wmdActiveChatJid) { wmdToast("Select a chat before sending a file.", "err"); return; }
    if (file.size && file.size > 20 * 1024 * 1024) { wmdToast("File is larger than 20 MB.", "err"); return; }
    if (!window.FileReader) { wmdToast("File upload is not supported in this browser.", "err"); return; }
    wmdCloseEmojiPicker();
    var mType = wmdInferMediaType(file);
    var defaultMime = (mType === "image") ? "image/jpeg" : ((mType === "video") ? "video/mp4" : ((mType === "audio") ? "audio/mpeg" : "application/octet-stream"));
    var fName = file.name || ((mType === "image") ? "photo.jpg" : ((mType === "video") ? "video.mp4" : ((mType === "audio") ? "audio.mp3" : "document")));
    var reader = new FileReader();
    reader.onload = function(evt) {
      var dataUrl = evt && evt.target ? evt.target.result : "";
      if (!dataUrl || typeof dataUrl !== "string") { wmdToast("Could not read selected file.", "err"); return; }
      var cap = el("wmdMsgInput") ? wmdText(el("wmdMsgInput").value, "").replace(/^\s+|\s+$/g, "") : "";
      var payload = {
        to: wmdActiveChatJid,
        type: mType,
        fileName: fName,
        media: { dataUrl: dataUrl, mimetype: file.type || defaultMime, fileName: fName }
      };
      if (cap) { payload.caption = cap; }
      if (wmdReplyTo && wmdReplyTo.id) { payload.quoted = wmdReplyTo.id; }
      wmdToast("Sending " + mType + "…", "");
      xhrRequest("POST", "/api/wa/messages", JSON.stringify(payload), "application/json", function() {
        if (el("wmdMsgInput")) { el("wmdMsgInput").value = ""; }
        wmdClearReply();
        wmdToast("Sent " + mType + ".", "ok");
        wmdLoadMessages(wmdActiveChatJid, true);
        wmdLoadChats();
      }, function(code, resp) {
        wmdToast(wmdSafeErr(resp, code, "Failed to send " + mType + "."), "err");
      });
    };
    reader.onerror = function() { wmdToast("Could not read selected file.", "err"); };
    reader.readAsDataURL(file);
  }

  function wmdSendSelectedImage(file) { wmdSendSelectedMedia(file); }

  /* Unified Back Navigation (Drawer -> Emoji -> Lightbox -> Thread -> Home -> Exit) */
  function wmdHandleBackPress(fromPop) {
    if (!wmdOpen) { return false; }
    if (wmdDrawerOpen) { wmdCloseDrawer(fromPop); return true; }
    if (wmdEmojiOpen) { wmdCloseEmojiPicker(); return true; }
    var modal = el("wmdMediaModal");
    if (modal && modal.style.display === "block") { wmdCloseLightbox(fromPop); return true; }
    var pageMsg = el("wmdPageMessages");
    if (wmdIsMobile() && wmdActivePage === "messages" && pageMsg && pageMsg.className.indexOf("wmd-mob-thread-open") !== -1) {
      wmdSetMobileThreadOpen(false, fromPop);
      return true;
    }
    var home = wmdIsMobile() ? "messages" : "dashboard";
    if (wmdActivePage !== home) { wmdSetNav(home); return true; }
    wmdExitFullscreen();
    return true;
  }

  /* TV Remote / D-Pad / Keyboard Navigation */
  function wmdGetFocusables() {
    var root = wmdDrawerOpen ? el("wmdDrawer") : el("waFullscreenOverlay");
    if (!root) { return []; }
    var all = root.getElementsByTagName("*");
    var out = [];
    var i, node, tag, tab;
    for (i = 0; i < all.length; i++) {
      node = all[i];
      tag = (node.tagName || "").toUpperCase();
      tab = node.getAttribute ? node.getAttribute("tabindex") : null;
      if (tag === "BUTTON" || tag === "A" || tag === "INPUT" || (tab !== null && tab !== "-1")) {
        if (node.disabled) { continue; }
        if (node.offsetWidth > 0 && node.offsetHeight > 0) {
          out.push(node);
        }
      }
    }
    return out;
  }

  function wmdMoveFocus(delta) {
    var list = wmdGetFocusables();
    if (!list.length) { return; }
    var active = document.activeElement;
    var idx = -1;
    var i;
    for (i = 0; i < list.length; i++) {
      if (list[i] === active) { idx = i; break; }
    }
    var next = (idx < 0) ? 0 : (idx + delta);
    if (next < 0) { next = list.length - 1; }
    if (next >= list.length) { next = 0; }
    if (list[next] && list[next].focus) {
      try { list[next].focus(); } catch (e) {}
    }
  }

  function wmdHandleKeyDown(e) {
    if (!wmdOpen) { return; }
    var ev = e || window.event;
    if (!ev) { return; }
    var kc = ev.keyCode;
    var target = ev.target || ev.srcElement;
    var tag = target && target.tagName ? target.tagName.toUpperCase() : "";
    var isInput = (tag === "INPUT" || tag === "TEXTAREA");
    /* Escape or Smart TV Back keys (461 WebOS, 10009 Tizen) */
    if (kc === 27 || kc === 461 || kc === 10009) {
      if (ev.preventDefault) { ev.preventDefault(); }
      wmdHandleBackPress(false);
      return;
    }
    if (isInput) { return; }
    if (kc === 40 || kc === 39) {
      if (ev.preventDefault) { ev.preventDefault(); }
      wmdMoveFocus(1);
    } else if (kc === 38 || kc === 37) {
      if (ev.preventDefault) { ev.preventDefault(); }
      wmdMoveFocus(-1);
    }
  }

  function wmdRunHealthCheck() {
    wmdToast("Running diagnostics…", "");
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
        wmdRenderDiagnostics(hObj || { ok: false, detail: wmdSafeErr(t, c, "Health check failed (HTTP " + c + ").") }, infoObj);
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
        wmdRenderDiagnostics(hObj || { ok: false, detail: wmdSafeErr(t, c, "Health check failed (HTTP " + c + ").") }, null);
        wmdLoadInfo();
      });
    });
  }

  /* Bind W-MD Buttons, Overlay Drawer & Responsive Listeners */
  if (window.addEventListener) {
    window.addEventListener("resize", function() { if (wmdOpen) { wmdResizeLayout(); } }, false);
    window.addEventListener("orientationchange", function() {
      if (wmdOpen) { setTimeout(wmdResizeLayout, 120); }
    }, false);
    window.addEventListener("keydown", wmdHandleKeyDown, false);
    window.addEventListener("popstate", function() {
      if (!wmdOpen || wmdIgnorePop) { return; }
      if (wmdBackStackDepth > 0) { wmdBackStackDepth--; }
      wmdHandleBackPress(true);
    }, false);
  }
  if (window.visualViewport && window.visualViewport.addEventListener) {
    window.visualViewport.addEventListener("resize", function() { if (wmdOpen) { wmdResizeLayout(); } }, false);
    window.visualViewport.addEventListener("scroll", function() { if (wmdOpen) { wmdResizeLayout(); } }, false);
  }
  if (el("tabWhatsAppBtn")) { el("tabWhatsAppBtn").onclick = function() { wmdOpenFullscreen(); }; }
  if (el("wmdExitBtn")) { el("wmdExitBtn").onclick = function() { wmdExitFullscreen(); }; }
  if (el("wmdMobExitBtn")) { el("wmdMobExitBtn").onclick = function() { wmdExitFullscreen(); }; }
  if (el("wmdDrawerExitBtn")) { el("wmdDrawerExitBtn").onclick = function() { wmdCloseDrawer(true); wmdExitFullscreen(); }; }
  if (el("wmdMobMenuBtn")) { el("wmdMobMenuBtn").onclick = function() { wmdOpenDrawer(); }; }
  if (el("wmdThreadMenuBtn")) { el("wmdThreadMenuBtn").onclick = function() { wmdOpenDrawer(); }; }
  if (el("wmdDrawerCloseBtn")) { el("wmdDrawerCloseBtn").onclick = function() { wmdCloseDrawer(false); }; }
  if (el("wmdDrawerBackdrop")) {
    el("wmdDrawerBackdrop").onclick = function() { wmdCloseDrawer(false); };
    if (el("wmdDrawerBackdrop").addEventListener) {
      el("wmdDrawerBackdrop").addEventListener("touchmove", function(e) {
        if (e && e.preventDefault) { e.preventDefault(); }
      }, false);
    }
  }
  if (el("wmdLightboxCloseBtn")) { el("wmdLightboxCloseBtn").onclick = function() { wmdCloseLightbox(false); }; }
  if (el("wmdMediaModal")) {
    el("wmdMediaModal").onclick = function(e) {
      var ev = e || window.event;
      var t = ev ? (ev.target || ev.srcElement) : null;
      if (t === el("wmdMediaModal")) { wmdCloseLightbox(false); }
    };
  }
  if (el("wmdEmojiBtn")) {
    el("wmdEmojiBtn").onclick = function(e) {
      var ev = e || window.event;
      if (ev && ev.stopPropagation) { ev.stopPropagation(); }
      wmdToggleEmojiPicker();
    };
  }
  if (el("wmdThreadBody")) {
    el("wmdThreadBody").onclick = function() { if (wmdEmojiOpen) { wmdCloseEmojiPicker(); } };
  }
  if (el("wmdCollapseBtn")) {
    el("wmdCollapseBtn").onclick = function() {
      var sb = el("wmdSidebar");
      if (!sb) { return; }
      sb.className = (sb.className.indexOf("wmd-collapsed") === -1) ? "wmd-sidebar wmd-collapsed" : "wmd-sidebar";
    };
  }
  function wmdBindNavGroup(page, desktopId, mobId, drawerId) {
    if (el(desktopId)) { el(desktopId).onclick = function() { wmdSetNav(page); }; }
    if (el(mobId)) { el(mobId).onclick = function() { wmdSetNav(page); }; }
    if (el(drawerId)) { el(drawerId).onclick = function() { wmdSetNav(page); }; }
  }
  wmdBindNavGroup("dashboard", "wmdNavDashboard", "wmdMobNavDashboard", "wmdDrawerNavDashboard");
  wmdBindNavGroup("pair", "wmdNavPair", "wmdMobNavPair", "wmdDrawerNavPair");
  wmdBindNavGroup("messages", "wmdNavMessages", "wmdMobNavMessages", "wmdDrawerNavMessages");
  wmdBindNavGroup("contacts", "wmdNavContacts", "wmdMobNavContacts", "wmdDrawerNavContacts");
  wmdBindNavGroup("statuses", "wmdNavStatuses", "wmdMobNavStatuses", "wmdDrawerNavStatuses");
  wmdBindNavGroup("settings", "wmdNavSettings", "wmdMobNavSettings", "wmdDrawerNavSettings");

  function wmdBindKpi(id, page) {
    var node = el(id);
    if (!node) { return; }
    node.onclick = function() { wmdSetNav(page); };
    node.onkeydown = function(e) {
      var ev = e || window.event;
      var kc = ev ? ev.keyCode : 0;
      if (kc === 13 || kc === 32) {
        if (ev.preventDefault) { ev.preventDefault(); }
        wmdSetNav(page);
      }
    };
  }
  wmdBindKpi("wmdKpiChatsCard", "messages");
  wmdBindKpi("wmdKpiContactsCard", "contacts");
  wmdBindKpi("wmdKpiStatusesCard", "statuses");
  wmdBindKpi("wmdKpiPairCard", "pair");
  if (el("wmdSetNavConnection")) { el("wmdSetNavConnection").onclick = function() { wmdSetSettingsSub("connection"); }; }
  if (el("wmdSetNavEngine")) { el("wmdSetNavEngine").onclick = function() { wmdSetSettingsSub("engine"); }; }
  if (el("wmdSetNavPrivacy")) { el("wmdSetNavPrivacy").onclick = function() { wmdSetSettingsSub("privacy"); }; }
  if (el("wmdSetNavStorage")) { el("wmdSetNavStorage").onclick = function() { wmdSetSettingsSub("storage"); }; }
  if (el("wmdSetNavAbout")) { el("wmdSetNavAbout").onclick = function() { wmdSetSettingsSub("about"); }; }
  if (el("wmdDashPairBtn")) { el("wmdDashPairBtn").onclick = function() { wmdSetNav("pair"); }; }
  if (el("wmdDashRefreshBtn")) { el("wmdDashRefreshBtn").onclick = function() { wmdLoadInfo(); wmdToast("Status refreshed.", "ok"); }; }
  if (el("wmdDashStartBtn")) { el("wmdDashStartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/start", "Starting WhatsApp engine…", "Failed to start engine."); }; }
  if (el("wmdDashStopBtn")) { el("wmdDashStopBtn").onclick = function() { wmdClearQrBox(""); wmdEngineAction(this, "/api/wa/engine/stop", "Engine stopped.", "Failed to stop engine."); }; }
  if (el("wmdDashRestartBtn")) { el("wmdDashRestartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/restart", "Restarting engine…", "Failed to restart engine."); }; }
  if (el("wmdDashRepairBtn")) { el("wmdDashRepairBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/repair", "Repair started.", "Repair failed."); }; }
  if (el("wmdDashUpdatesBtn")) { el("wmdDashUpdatesBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/check-updates", "Checked for updates.", "Update check failed."); }; }
  if (el("wmdDashHealthBtn")) { el("wmdDashHealthBtn").onclick = function() { wmdRunHealthCheck(); }; }
  if (el("wmdPairStartBtn")) { el("wmdPairStartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/start", "Starting WhatsApp engine…", "Failed to start engine."); }; }
  if (el("wmdPairRestartBtn")) { el("wmdPairRestartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/restart", "Restarting engine…", "Failed to restart engine."); }; }
  if (el("wmdPairRefreshBtn")) { el("wmdPairRefreshBtn").onclick = function() { wmdLoadInfo(); wmdToast("Pairing status refreshed.", "ok"); }; }
  if (el("wmdPairTabQrBtn")) { el("wmdPairTabQrBtn").onclick = function() { wmdFetchQrInto("wmdPairTabQrBox"); }; }
  if (el("wmdPairTabCodeBtn")) { el("wmdPairTabCodeBtn").onclick = function() { wmdRequestPairingCodeInto("wmdPairTabNumberInput", "wmdPairTabCodeBox"); }; }
  if (el("wmdPairTabNumberInput")) {
    el("wmdPairTabNumberInput").onkeydown = function(e) {
      var ev = e || window.event;
      if (ev && ev.keyCode === 13) {
        if (ev.preventDefault) { ev.preventDefault(); }
        wmdRequestPairingCodeInto("wmdPairTabNumberInput", "wmdPairTabCodeBox");
      }
    };
  }
  if (el("wmdSetEngStartBtn")) { el("wmdSetEngStartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/start", "Starting WhatsApp engine…", "Failed to start engine."); }; }
  if (el("wmdSetEngStopBtn")) { el("wmdSetEngStopBtn").onclick = function() { wmdClearQrBox(""); wmdEngineAction(this, "/api/wa/engine/stop", "Engine stopped.", "Failed to stop engine."); }; }
  if (el("wmdSetEngRestartBtn")) { el("wmdSetEngRestartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/restart", "Restarting engine…", "Failed to restart engine."); }; }
  if (el("wmdSetEngHealthBtn")) { el("wmdSetEngHealthBtn").onclick = function() { wmdSetNav("dashboard"); wmdRunHealthCheck(); }; }
  if (el("wmdSetEngRepairBtn")) { el("wmdSetEngRepairBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/repair", "Repair started.", "Repair failed."); }; }
  if (el("wmdSetEngUpdatesBtn")) { el("wmdSetEngUpdatesBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/check-updates", "Checked for updates.", "Update check failed."); }; }
  if (el("wmdInstallStartBtn")) { el("wmdInstallStartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/install", "Setup started.", "Could not start installation."); }; }
  if (el("wmdCancelSetupBtn")) { el("wmdCancelSetupBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/cancel", "Setup cancelled.", "Cancel failed."); }; }
  if (el("wmdUpdateNowBtn")) { el("wmdUpdateNowBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/update", "Update started.", "Could not start update."); }; }
  if (el("wmdUpdateLaterBtn")) { el("wmdUpdateLaterBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/update/dismiss", "Update dismissed.", "Could not dismiss update."); }; }
  if (el("wmdSetStartBtn")) { el("wmdSetStartBtn").onclick = function() { wmdEngineAction(this, "/api/wa/engine/start", "Starting WhatsApp engine…", "Failed to start engine."); }; }
  if (el("wmdSetStopBtn")) { el("wmdSetStopBtn").onclick = function() { wmdClearQrBox(""); wmdEngineAction(this, "/api/wa/engine/stop", "Engine stopped.", "Failed to stop engine."); }; }
  if (el("wmdSetQrBtn")) { el("wmdSetQrBtn").onclick = function() { wmdFetchQr(); }; }
  if (el("wmdPairRequestBtn")) { el("wmdPairRequestBtn").onclick = function() { wmdRequestPairingCodeInto("wmdPairNumberInput", "wmdPairCodeBox"); }; }
  if (el("wmdPairNumberInput")) {
    el("wmdPairNumberInput").onkeydown = function(e) {
      var ev = e || window.event;
      if (ev && ev.keyCode === 13) {
        if (ev.preventDefault) { ev.preventDefault(); }
        wmdRequestPairingCodeInto("wmdPairNumberInput", "wmdPairCodeBox");
      }
    };
  }
  if (el("wmdSetLogoutBtn")) {
    el("wmdSetLogoutBtn").onclick = function() {
      if (window.confirm && !window.confirm("Log out of WhatsApp and wipe the local session?")) { return; }
      wmdClearQrBox("");
      wmdEngineAction(this, "/api/wa/logout", "Logged out of WhatsApp.", "Log out failed.", '{"confirm":true}', function() {
        wmdActiveChatJid = "";
        wmdChatsCache = [];
        wmdChatsOffline = false;
        wmdUpdateUnreadBadges();
      });
    };
  }
  if (el("wmdCopyDiagBtn")) {
    el("wmdCopyDiagBtn").onclick = function() {
      var textEl = el("wmdDiagText");
      var report = textEl ? (textEl.textContent || textEl.innerText || "") : "";
      if (!report) { wmdToast("No diagnostic report to copy.", "err"); return; }
      if (navigator && navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(report);
        wmdToast("Diagnostic report copied.", "ok");
      } else {
        var ta = document.createElement("textarea");
        ta.value = report;
        document.body.appendChild(ta);
        ta.select();
        try { document.execCommand("copy"); } catch (e) {}
        document.body.removeChild(ta);
        wmdToast("Diagnostic report copied.", "ok");
      }
    };
  }
  if (el("wmdChatBackBtn")) { el("wmdChatBackBtn").onclick = function() { wmdSetMobileThreadOpen(false, false); }; }
  if (el("wmdChatsRefreshBtn")) { el("wmdChatsRefreshBtn").onclick = function() { wmdLoadChats(); wmdToast("Chats refreshed.", "ok"); }; }
  if (el("wmdThreadRefreshBtn")) { el("wmdThreadRefreshBtn").onclick = function() { if (wmdActiveChatJid) { wmdLoadMessages(wmdActiveChatJid, false); } }; }
  if (el("wmdChatSearchInput")) { el("wmdChatSearchInput").onkeyup = function() { wmdRenderChats(el("wmdChatSearchInput").value); }; }
  if (el("wmdReplyCancelBtn")) { el("wmdReplyCancelBtn").onclick = function() { wmdClearReply(); wmdResizeLayout(); }; }
  if (el("wmdSendMsgBtn")) { el("wmdSendMsgBtn").onclick = function() { wmdSendActiveText(); }; }
  if (el("wmdAttachImgBtn")) {
    el("wmdAttachImgBtn").onclick = function() {
      if (!wmdActiveChatJid) { wmdToast("Select a chat first.", "err"); return; }
      if (el("wmdImgFileInput")) { el("wmdImgFileInput").value = ""; el("wmdImgFileInput").click(); }
    };
  }
  if (el("wmdImgFileInput")) {
    el("wmdImgFileInput").onchange = function() {
      if (this.files && this.files[0]) { wmdSendSelectedMedia(this.files[0]); }
    };
  }
  if (el("wmdMsgInput")) {
    el("wmdMsgInput").onkeydown = function(e) {
      var ev = e || window.event;
      if (ev && ev.keyCode === 13) {
        if (ev.preventDefault) { ev.preventDefault(); }
        wmdSendActiveText();
      }
    };
  }
  if (el("wmdContactsSyncBtn")) { el("wmdContactsSyncBtn").onclick = function() { wmdEngineAction(this, "/api/wa/contacts/sync", "Contacts synced.", "Contact sync failed.", "{}", function() { wmdLoadContacts(); }); }; }
  if (el("wmdDashSyncBtn")) { el("wmdDashSyncBtn").onclick = function() { wmdEngineAction(this, "/api/wa/contacts/sync", "Contacts synced.", "Contact sync failed."); }; }
  if (el("wmdCheckNumBtn")) {
    el("wmdCheckNumBtn").onclick = function() {
      var raw = window.prompt ? window.prompt("Enter phone number with country code (e.g. 256754851585):", "") : "";
      if (!raw) { return; }
      var clean = raw.replace(/[^\d]/g, "");
      if (clean.length < 7) { wmdToast("Enter a valid phone number with country code.", "err"); return; }
      xhrRequest("POST", "/api/wa/contacts/check", JSON.stringify({ numbers: [clean] }), "application/json", function(text) {
        var d = null;
        try { d = JSON.parse(text); } catch (e) {}
        var item = (d && d.results && d.results[0]) ? d.results[0] : d;
        if (item && item.exists && item.jid) {
          wmdSetNav("messages");
          wmdSelectChat(item.jid, wmdText(item.name, "+" + clean), clean);
        } else {
          wmdToast("Number not found on WhatsApp.", "err");
        }
      }, function(code, resp) {
        wmdToast(wmdSafeErr(resp, code, "Check failed (HTTP " + code + ")."), "err");
      });
    };
  }
  if (el("wmdContactSearchInput")) { el("wmdContactSearchInput").onkeyup = function() { wmdLoadContacts(); }; }
  if (el("wmdContactsSavedOnly")) { el("wmdContactsSavedOnly").onchange = function() { wmdLoadContacts(); }; }
  function wmdSubmitStatus() {
    var inp = el("wmdStatusTextInput");
    var txt = inp ? wmdText(inp.value, "").replace(/^\s+|\s+$/g, "") : "";
    if (!txt) { wmdToast("Type a status message first.", "err"); return; }
    wmdEngineAction(el("wmdPostStatusBtn"), "/api/wa/statuses", "Status posted!", "Failed to post status.", JSON.stringify({ type: "text", text: txt, backgroundColor: "#1B8755" }), function() {
      if (inp) { inp.value = ""; }
      wmdLoadStatuses();
    });
  }
  if (el("wmdPostStatusBtn")) { el("wmdPostStatusBtn").onclick = function() { wmdSubmitStatus(); }; }
  if (el("wmdStatusTextInput")) {
    el("wmdStatusTextInput").onkeydown = function(e) {
      var ev = e || window.event;
      if (ev && ev.keyCode === 13) {
        if (ev.preventDefault) { ev.preventDefault(); }
        wmdSubmitStatus();
      }
    };
  }
  if (el("wmdRefreshStatusBtn")) { el("wmdRefreshStatusBtn").onclick = function() { wmdLoadStatuses(); wmdToast("Statuses refreshed.", "ok"); }; }
  if (el("wmdReconnectSseBtn")) {
    el("wmdReconnectSseBtn").onclick = function() {
      wmdEngineAction(this, "/api/wa/engine/sse-reconnect", "Live stream reconnecting.", "Reconnect failed.", "{}", function() {
        wmdLoadChats();
        wmdLoadStatuses();
        if (wmdActiveChatJid && wmdActivePage === "messages") { wmdLoadMessages(wmdActiveChatJid, false); }
      });
    };
  }
  try {
    var waPath = (window.location.pathname || "").toLowerCase();
    var waSearch = (window.location.search || "").toLowerCase();
    var waHash = (window.location.hash || "").toLowerCase();
    if (waPath === "/whatsapp" || waSearch.indexOf("tab=whatsapp") !== -1 || waHash === "#whatsapp") {
      wmdOpenFullscreen();
    }
  } catch (e) {}
  """

  val JS: String = JS_PART_1 + JS_PART_2 + JS_PART_3
}
