package com.example.lanfilebox

/**
 * Self-contained dark-theme ES5 Chess UI module tailored for iPad 2 Safari (iOS 9.3.5)
 * as well as modern tablets and mobile browsers.
 *
 * Strict compatibility rules:
 * - JavaScript uses only ES5 (`var`, `function() {}`, `XMLHttpRequest`, string `+`).
 * - CSS uses HTML `<table>` / `display: table` / `inline-block` layout without CSS Grid or `--var`.
 */
object ChessWebUiModule {

  val CSS: String =
    """
  /* ===== Games Tab (Dark Theme ES5 Chess UI) ===== */
  .chess-layout-table {
    display: table;
    width: 100%;
    table-layout: fixed;
  }
  .chess-board-col {
    display: table-cell;
    width: 490px;
    vertical-align: top;
    padding-right: 14px;
  }
  .chess-side-col {
    display: table-cell;
    vertical-align: top;
  }
  .chess-head-row {
    display: table;
    width: 100%;
    margin-bottom: 10px;
  }
  .chess-head-left {
    display: table-cell;
    vertical-align: middle;
  }
  .chess-head-right {
    display: table-cell;
    vertical-align: middle;
    text-align: right;
  }
  .chess-opening-pill {
    display: inline-block;
    padding: 4px 10px;
    border-radius: 999px;
    background-color: #10253a;
    border: 1px solid #1e4b73;
    color: #7dd3fc;
    font-size: 12px;
    font-weight: bold;
    max-width: 100%;
  }
  .chess-status-banner {
    padding: 9px 12px;
    border-radius: 12px;
    background-color: #101926;
    border: 1px solid #263649;
    color: #e2e8f0;
    font-size: 13px;
    font-weight: bold;
    margin-bottom: 10px;
  }
  .chess-status-banner.is-check {
    background-color: #361318;
    border-color: #991b1b;
    color: #fecaca;
  }
  .chess-status-banner.is-mate {
    background-color: #0e3326;
    border-color: #15803d;
    color: #bbf7d0;
  }
  .chess-status-banner.is-draw {
    background-color: #292211;
    border-color: #92400e;
    color: #fde68a;
  }
  .chess-status-banner.is-thinking {
    background-color: #0f2940;
    border-color: #0284c7;
    color: #bae6fd;
  }
  .chess-cap-strip {
    background-color: #101824;
    border: 1px solid #233143;
    border-radius: 10px;
    padding: 6px 10px;
    margin-bottom: 8px;
    min-height: 28px;
    line-height: 20px;
  }
  .chess-cap-label {
    font-size: 11px;
    color: #94a3b8;
    font-weight: bold;
    margin-right: 6px;
  }
  .chess-cap-pieces {
    font-size: 17px;
    color: #e2e8f0;
    vertical-align: middle;
  }
  .chess-mat-badge {
    float: right;
    display: inline-block;
    padding: 1px 7px;
    border-radius: 999px;
    background-color: #163047;
    border: 1px solid #0284c7;
    color: #7dd3fc;
    font-size: 11px;
    font-weight: bold;
  }
  .chess-board-shell {
    background-color: #0f172a;
    border: 2px solid #2b3b50;
    border-radius: 14px;
    padding: 8px;
    margin-bottom: 8px;
    display: inline-block;
  }
  .chess-table {
    border-collapse: collapse;
    border-spacing: 0;
    table-layout: fixed;
    user-select: none;
    -webkit-user-select: none;
    -webkit-touch-callout: none;
  }
  .chess-rank-lbl {
    width: 18px;
    text-align: center;
    vertical-align: middle;
    font-size: 11px;
    font-weight: bold;
    color: #64748b;
    padding-right: 4px;
  }
  .chess-file-lbl {
    height: 18px;
    text-align: center;
    vertical-align: middle;
    font-size: 11px;
    font-weight: bold;
    color: #64748b;
    padding-top: 3px;
  }
  .chess-sq {
    width: 54px;
    height: 54px;
    padding: 0;
    margin: 0;
    text-align: center;
    vertical-align: middle;
    position: relative;
    cursor: pointer;
    border: 1px solid rgba(15, 23, 42, 0.25);
    -webkit-tap-highlight-color: rgba(2, 132, 199, 0.3);
  }
  .chess-sq-light {
    background-color: #3b4b63;
  }
  .chess-sq-dark {
    background-color: #1e293b;
  }
  .chess-sq-last-light {
    background-color: #5b633c;
  }
  .chess-sq-last-dark {
    background-color: #464e2b;
  }
  /* Classic Wood Theme */
  .theme-wood {
    background-color: #5c3a21;
    border-color: #7c5132;
  }
  .theme-wood .chess-rank-lbl,
  .theme-wood .chess-file-lbl {
    color: #f3e2c7;
  }
  .theme-wood .chess-sq-light {
    background-color: #f0d9b5;
  }
  .theme-wood .chess-sq-dark {
    background-color: #b58863;
  }
  .theme-wood .chess-sq-last-light {
    background-color: #cdd26a;
  }
  .theme-wood .chess-sq-last-dark {
    background-color: #aaa23a;
  }
  /* Tournament Green Theme */
  .theme-green {
    background-color: #2f4421;
    border-color: #4f6f36;
  }
  .theme-green .chess-rank-lbl,
  .theme-green .chess-file-lbl {
    color: #dce8cf;
  }
  .theme-green .chess-sq-light {
    background-color: #eeeed2;
  }
  .theme-green .chess-sq-dark {
    background-color: #769656;
  }
  .theme-green .chess-sq-last-light {
    background-color: #baca44;
  }
  .theme-green .chess-sq-last-dark {
    background-color: #8aa836;
  }
  /* Walnut Brown Theme */
  .theme-walnut {
    background-color: #422610;
    border-color: #6b4120;
  }
  .theme-walnut .chess-rank-lbl,
  .theme-walnut .chess-file-lbl {
    color: #ebd7be;
  }
  .theme-walnut .chess-sq-light {
    background-color: #e8d0aa;
  }
  .theme-walnut .chess-sq-dark {
    background-color: #8b5a2b;
  }
  .theme-walnut .chess-sq-last-light {
    background-color: #c7c85a;
  }
  .theme-walnut .chess-sq-last-dark {
    background-color: #968f2d;
  }
  /* Ocean Blue Theme */
  .theme-ocean {
    background-color: #253b4a;
    border-color: #4b6c80;
  }
  .theme-ocean .chess-rank-lbl,
  .theme-ocean .chess-file-lbl {
    color: #d6e4ec;
  }
  .theme-ocean .chess-sq-light {
    background-color: #dee3e6;
  }
  .theme-ocean .chess-sq-dark {
    background-color: #8ca2ad;
  }
  .theme-ocean .chess-sq-last-light {
    background-color: #b6d0e2;
  }
  .theme-ocean .chess-sq-last-dark {
    background-color: #6b93ad;
  }
  .chess-settings-card {
    background-color: #101824;
    border: 1px solid #2b3e55;
    border-radius: 12px;
    padding: 10px;
    margin-bottom: 10px;
  }
  .chess-setting-row {
    display: block;
    padding: 5px 0;
    font-size: 12px;
    color: #cbd5e1;
    cursor: pointer;
  }
  .chess-setting-row input {
    margin-right: 7px;
    vertical-align: middle;
  }
  .chess-sq-selected {
    background-color: #0284c7 !important;
    box-shadow: inset 0 0 0 2px #7dd3fc;
  }
  .chess-sq-check {
    background-color: #7f1d1d !important;
    box-shadow: inset 0 0 0 2px #f87171;
  }
  .chess-sq-hint {
    box-shadow: inset 0 0 0 3px #22c55e;
  }
  .chess-sq-target-cap {
    box-shadow: inset 0 0 0 3px #38bdf8;
  }
  .chess-piece {
    display: block;
    font-size: 36px;
    line-height: 52px;
    font-family: "Apple Symbols", "Segoe UI Symbol", "Noto Sans Symbols", "DejaVu Sans", sans-serif;
  }
  .chess-piece-w {
    color: #ffffff;
    text-shadow: 0 1px 3px rgba(0, 0, 0, 0.98), 0 0 2px rgba(0, 0, 0, 0.95);
  }
  .chess-piece-b {
    color: #111827;
    text-shadow: 0 0 2px rgba(248, 250, 252, 0.72), 0 1px 1px rgba(255, 255, 255, 0.4);
  }
  .chess-dot {
    display: inline-block;
    width: 14px;
    height: 14px;
    border-radius: 7px;
    background-color: rgba(56, 189, 248, 0.82);
    vertical-align: middle;
  }
  .chess-ctrl-group {
    margin-bottom: 10px;
  }
  .chess-ctrl-lbl {
    font-size: 11px;
    font-weight: bold;
    color: #94a3b8;
    text-transform: uppercase;
    letter-spacing: 0.4px;
    margin-bottom: 5px;
  }
  .chess-btn-row .btn {
    margin-right: 4px;
    margin-bottom: 5px;
  }
  .chess-btn-active {
    background-color: #0284c7 !important;
    border-color: #38bdf8 !important;
    color: #ffffff !important;
  }
  .chess-hint-box {
    background-color: #0f291e;
    border: 1px solid #15803d;
    border-radius: 10px;
    padding: 8px 10px;
    margin-bottom: 10px;
    font-size: 12px;
    color: #dcfce7;
    display: none;
  }
  .chess-moves-box {
    background-color: #101824;
    border: 1px solid #243244;
    border-radius: 12px;
    padding: 8px;
    max-height: 200px;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
  }
  .chess-moves-table {
    width: 100%;
    border-collapse: collapse;
    font-size: 12px;
  }
  .chess-moves-table td {
    padding: 4px 6px;
    border-bottom: 1px solid #1b2838;
    color: #cbd5e1;
  }
  .chess-move-num {
    width: 34px;
    color: #64748b !important;
    font-weight: bold;
  }
  .chess-move-cur {
    background-color: #16314a;
    color: #7dd3fc !important;
    font-weight: bold;
    border-radius: 4px;
  }
  .chess-promo-panel {
    max-width: 360px;
    margin: 90px auto 0 auto;
    background-color: #151e29;
    border: 1px solid #2d3f55;
    border-radius: 16px;
    padding: 16px;
    text-align: center;
  }
  .chess-promo-btn {
    display: inline-block;
    width: 66px;
    height: 66px;
    margin: 6px;
    border-radius: 12px;
    background-color: #1e293b;
    border: 1px solid #38bdf8;
    color: #f8fafc;
    font-size: 34px;
    line-height: 64px;
    cursor: pointer;
  }
  @media (max-width: 900px) {
    .chess-layout-table,
    .chess-board-col,
    .chess-side-col {
      display: block;
      width: 100%;
      padding-right: 0;
    }
    .chess-board-col {
      text-align: center;
      margin-bottom: 12px;
    }
  }
  @media (max-width: 520px) {
    .chess-sq {
      width: 38px;
      height: 38px;
    }
    .chess-piece {
      font-size: 26px;
      line-height: 36px;
    }
    .chess-dot {
      width: 10px;
      height: 10px;
      border-radius: 5px;
    }
    .chess-board-shell {
      padding: 5px;
    }
  }
  @media (max-width: 390px) {
    .chess-sq {
      width: 34px;
      height: 34px;
    }
    .chess-piece {
      font-size: 22px;
      line-height: 32px;
    }
    .chess-rank-lbl {
      width: 14px;
      font-size: 10px;
    }
  }
  .chess-err-box {
    background-color: #361318;
    border: 1px solid #991b1b;
    border-radius: 10px;
    padding: 8px 10px;
    margin-bottom: 10px;
    font-size: 12px;
    color: #fecaca;
    display: none;
  }
"""

  val HTML: String =
    """
    <div id="tabGamesPanel" style="display:none;">
      <div class="sec-heading">Games &bull; Chess</div>
      <div class="sec-sub">Full-rule chess powered by the Android engine for smooth iPad 2 Safari &amp; LAN play.</div>
      <div class="card">
        <div class="chess-head-row">
          <div class="chess-head-left">
            <span class="chess-opening-pill" id="chessOpeningName">Starting Position</span>
          </div>
          <div class="chess-head-right">
            <span class="player-badge" id="chessTurnBadge">WHITE</span>
          </div>
        </div>

        <div class="chess-layout-table">
          <div class="chess-board-col">
            <div class="chess-cap-strip" id="chessTopCapStrip">
              <span class="chess-cap-label" id="chessTopCapLabel">Black</span>
              <span class="chess-cap-pieces" id="chessTopCapPieces">&mdash;</span>
              <span class="chess-mat-badge" id="chessTopMatBadge" style="display:none;"></span>
            </div>

            <div class="chess-board-shell" id="chessBoardShell">
              <table class="chess-table" id="chessBoardTable" role="grid" aria-label="Chess board">
                <tbody id="chessBoardBody"></tbody>
              </table>
            </div>

            <div class="chess-cap-strip" id="chessBotCapStrip">
              <span class="chess-cap-label" id="chessBotCapLabel">White</span>
              <span class="chess-cap-pieces" id="chessBotCapPieces">&mdash;</span>
              <span class="chess-mat-badge" id="chessBotMatBadge" style="display:none;"></span>
            </div>
          </div>

          <div class="chess-side-col">
            <div class="chess-status-banner" id="chessStatusBanner">White to move</div>

            <div class="chess-ctrl-group">
              <div class="chess-ctrl-lbl">Game Mode</div>
              <div class="chess-btn-row">
                <button type="button" class="btn btn-sm btn-slate" id="chessModeAiBtn">vs AI</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessModePassBtn">Pass &amp; Play</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessModeLanBtn">LAN</button>
              </div>
            </div>

            <div class="chess-ctrl-group" id="chessAiOptionsBox">
              <div class="chess-ctrl-lbl">Difficulty</div>
              <div class="chess-btn-row">
                <button type="button" class="btn btn-sm btn-slate" id="chessDiffBeginnerBtn">Beginner</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessDiffEasyBtn">Easy</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessDiffMediumBtn">Medium</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessDiffHardBtn">Hard</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessDiffGrandmasterBtn">Grandmaster</button>
              </div>
              <div class="chess-ctrl-lbl" style="margin-top:6px;">Target Strength (est., unverified): <span id="chessTargetEloLabel">~1200</span></div>
              <div class="chess-btn-row">
                <button type="button" class="btn btn-sm btn-slate" id="chessEloDownBtn">-50</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessEloUpBtn">+50</button>
              </div>
              <div class="chess-ctrl-lbl" style="margin-top:6px;">Play As</div>
              <div class="chess-btn-row">
                <button type="button" class="btn btn-sm btn-slate" id="chessColorWhiteBtn">White</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessColorBlackBtn">Black</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessColorRandomBtn">Random</button>
              </div>
            </div>

            <div class="chess-ctrl-group">
              <div class="chess-ctrl-lbl">Actions</div>
              <div class="chess-btn-row">
                <button type="button" class="btn btn-sm btn-blue" id="chessNewGameBtn">New Game</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessUndoBtn">Undo</button>
                <button type="button" class="btn btn-sm btn-green" id="chessHintBtn">Hint</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessResignBtn">Resign</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessDrawBtn" style="display:none;">Draw</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessFlipBtn">Flip Board</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessSettingsBtn">Settings</button>
              </div>
            </div>
            <div class="chess-err-box" id="chessErrorBox">
              <span id="chessErrorText"></span>
              <button type="button" class="btn btn-sm btn-slate" id="chessRetryBtn" style="margin-left:8px;">Retry</button>
            </div>

            <div class="chess-settings-card" id="chessSettingsPanel" style="display:none;">
              <div class="chess-ctrl-lbl">Board Theme</div>
              <div class="chess-btn-row" style="margin-bottom:8px;">
                <button type="button" class="btn btn-sm btn-slate" id="chessThemeSlateBtn">Midnight (Default)</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessThemeWoodBtn">Classic Wood</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessThemeGreenBtn">Green</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessThemeWalnutBtn">Walnut</button>
                <button type="button" class="btn btn-sm btn-slate" id="chessThemeOceanBtn">Ocean</button>
              </div>
              <div class="chess-ctrl-lbl">Board &amp; AI Preferences</div>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetCoords" checked="checked" />Show coordinates (1&ndash;8 &amp; a&ndash;h)</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetLegal" checked="checked" />Show legal move dots</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetLastMove" checked="checked" />Highlight last move &amp; check</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetBook" checked="checked" />Use opening book repertoire</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetHuman" checked="checked" />Human-like AI variety (non-robotic)</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetPace" checked="checked" />Natural AI thinking pace</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetAutoQueen" />Auto-promote pawns to Queen</label>
              <label class="chess-setting-row"><input type="checkbox" id="chessSetAutoFlip" checked="checked" />Auto-flip board when playing Black</label>
            </div>

            <div class="chess-hint-box" id="chessHintBox"></div>

            <div class="chess-ctrl-lbl">Move History</div>
            <div class="chess-moves-box" id="chessMovesScroll">
              <table class="chess-moves-table">
                <tbody id="chessMovesBody">
                  <tr><td colspan="3" style="color:#64748b;">No moves played yet.</td></tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </div>
"""

  val PROMO_MODAL_HTML: String =
    """
  <div class="modal-bg" id="chessPromoModal" style="display:none;">
    <div class="chess-promo-panel">
      <div style="font-size:16px;font-weight:bold;color:#f8fafc;margin-bottom:6px;">Promote Pawn</div>
      <div style="font-size:12px;color:#94a3b8;margin-bottom:10px;">Choose a piece to promote to</div>
      <div id="chessPromoChoices">
        <button type="button" class="chess-promo-btn" data-chess-promo="q" title="Queen">&#9813;</button>
        <button type="button" class="chess-promo-btn" data-chess-promo="r" title="Rook">&#9814;</button>
        <button type="button" class="chess-promo-btn" data-chess-promo="b" title="Bishop">&#9815;</button>
        <button type="button" class="chess-promo-btn" data-chess-promo="n" title="Knight">&#9816;</button>
      </div>
      <div style="margin-top:10px;">
        <button type="button" class="btn btn-sm btn-slate" id="chessPromoCancelBtn">Cancel</button>
      </div>
    </div>
  </div>
"""

  val JS: String =
    """
  /* ===== Games Tab: ES5 Chess UI Client ===== */
  var chessState = null;
  var chessSelectedSq = null;
  var chessLegalTargets = {};
  var chessFlipped = false;
  var chessBusy = false;
  var chessAiPending = false;
  var chessAiTimerId = null;
  var chessLoadedOnce = false;
  var chessLastRenderedSig = "";
  var chessPendingPromo = null;
  var chessLanPollTimer = null;
  var chessReqGen = 0;
  var chessPrefs = {
    theme: "slate",
    showCoords: true,
    showLegal: true,
    highlightLast: true,
    useBook: true,
    humanStyle: true,
    thinkingPace: true,
    autoQueen: false,
    autoFlip: true,
    targetElo: 1200
  };

  function chessClampElo(val) {
    var n = parseInt(val, 10);
    if (isNaN(n)) { return 1200; }
    if (n < 300) { return 300; }
    if (n > 2400) { return 2400; }
    return Math.round(n / 50) * 50;
  }

  function chessDefaultEloForDiff(diff) {
    if (diff === "beginner") { return 400; }
    if (diff === "easy") { return 700; }
    if (diff === "medium") { return 1200; }
    if (diff === "hard") { return 1700; }
    if (diff === "grandmaster") { return 2300; }
    return 1200;
  }

  function chessBandForElo(elo) {
    if (elo <= 550) { return "beginner"; }
    if (elo <= 950) { return "easy"; }
    if (elo <= 1450) { return "medium"; }
    if (elo <= 1950) { return "hard"; }
    return "grandmaster";
  }

  function chessLoadPrefs() {
    try {
      var raw = window.localStorage ? window.localStorage.getItem("lanbox_chess_prefs") : null;
      if (raw) {
        var obj = JSON.parse(raw);
        if (obj) {
          if (obj.theme) { chessPrefs.theme = String(obj.theme); }
          if (typeof obj.showCoords === "boolean") { chessPrefs.showCoords = obj.showCoords; }
          if (typeof obj.showLegal === "boolean") { chessPrefs.showLegal = obj.showLegal; }
          if (typeof obj.highlightLast === "boolean") { chessPrefs.highlightLast = obj.highlightLast; }
          if (typeof obj.useBook === "boolean") { chessPrefs.useBook = obj.useBook; }
          if (typeof obj.humanStyle === "boolean") { chessPrefs.humanStyle = obj.humanStyle; }
          if (typeof obj.thinkingPace === "boolean") { chessPrefs.thinkingPace = obj.thinkingPace; }
          if (typeof obj.autoQueen === "boolean") { chessPrefs.autoQueen = obj.autoQueen; }
          if (typeof obj.autoFlip === "boolean") { chessPrefs.autoFlip = obj.autoFlip; }
          if (typeof obj.targetElo === "number") { chessPrefs.targetElo = chessClampElo(obj.targetElo); }
        }
      }
    } catch (e) {}
  }

  function chessSavePrefs() {
    try {
      if (window.localStorage) {
        window.localStorage.setItem("lanbox_chess_prefs", JSON.stringify(chessPrefs));
      }
    } catch (e) {}
  }

  function chessSyncThemeUi() {
    var shell = el("chessBoardShell");
    if (shell) {
      var t = chessPrefs.theme || "slate";
      shell.className = "chess-board-shell" + (t !== "slate" ? (" theme-" + t) : "");
    }
    chessSetBtnActive("chessThemeSlateBtn", chessPrefs.theme === "slate");
    chessSetBtnActive("chessThemeWoodBtn", chessPrefs.theme === "wood");
    chessSetBtnActive("chessThemeGreenBtn", chessPrefs.theme === "green");
    chessSetBtnActive("chessThemeWalnutBtn", chessPrefs.theme === "walnut");
    chessSetBtnActive("chessThemeOceanBtn", chessPrefs.theme === "ocean");

    if (el("chessSetCoords")) { el("chessSetCoords").checked = !!chessPrefs.showCoords; }
    if (el("chessSetLegal")) { el("chessSetLegal").checked = !!chessPrefs.showLegal; }
    if (el("chessSetLastMove")) { el("chessSetLastMove").checked = !!chessPrefs.highlightLast; }
    if (el("chessSetBook")) { el("chessSetBook").checked = !!chessPrefs.useBook; }
    if (el("chessSetHuman")) { el("chessSetHuman").checked = !!chessPrefs.humanStyle; }
    if (el("chessSetPace")) { el("chessSetPace").checked = !!chessPrefs.thinkingPace; }
    if (el("chessSetAutoQueen")) { el("chessSetAutoQueen").checked = !!chessPrefs.autoQueen; }
    if (el("chessSetAutoFlip")) { el("chessSetAutoFlip").checked = !!chessPrefs.autoFlip; }
  }

  var CHESS_PIECE_GLYPHS = {
    "K": "\u2654", "Q": "\u2655", "R": "\u2656", "B": "\u2657", "N": "\u2658", "P": "\u2659",
    "k": "\u265A", "q": "\u265B", "r": "\u265C", "b": "\u265D", "n": "\u265E", "p": "\u265F"
  };
  var CHESS_SOLID_GLYPHS = {
    "K": "\u265A", "Q": "\u265B", "R": "\u265C", "B": "\u265D", "N": "\u265E", "P": "\u265F",
    "k": "\u265A", "q": "\u265B", "r": "\u265C", "b": "\u265D", "n": "\u265E", "p": "\u265F"
  };

  function chessFormatCapList(arr) {
    if (!arr || !arr.length) { return "&mdash;"; }
    var out = [];
    for (var i = 0; i < arr.length; i++) {
      var ch = arr[i];
      out.push(CHESS_PIECE_GLYPHS[ch] || ch);
    }
    return out.join(" ");
  }

  function chessCoordName(row, col) {
    var files = "abcdefgh";
    return files.charAt(col) + String(8 - row);
  }

  function chessIsTerminal(data) {
    if (!data) { return false; }
    return data.status === "checkmate" || data.status === "stalemate" || data.status === "draw";
  }

  function chessSetBtnActive(btnId, isActive) {
    var b = el(btnId);
    if (!b) { return; }
    b.className = isActive ? "btn btn-sm btn-slate chess-btn-active" : "btn btn-sm btn-slate";
  }

  function chessSyncControls(data) {
    if (!data) { return; }
    chessSetBtnActive("chessModeAiBtn", data.mode === "ai");
    chessSetBtnActive("chessModePassBtn", data.mode === "pass");
    chessSetBtnActive("chessModeLanBtn", data.mode === "lan");

    var aiOpts = el("chessAiOptionsBox");
    if (aiOpts) {
      aiOpts.style.display = (data.mode === "ai") ? "block" : "none";
    }
    chessSetBtnActive("chessDiffBeginnerBtn", data.difficulty === "beginner");
    chessSetBtnActive("chessDiffEasyBtn", data.difficulty === "easy");
    chessSetBtnActive("chessDiffMediumBtn", data.difficulty === "medium");
    chessSetBtnActive("chessDiffHardBtn", data.difficulty === "hard");
    chessSetBtnActive("chessDiffGrandmasterBtn", data.difficulty === "grandmaster");
    var eloVal = (typeof data.targetElo === "number") ? chessClampElo(data.targetElo) : chessDefaultEloForDiff(data.difficulty);
    chessPrefs.targetElo = eloVal;
    var eloLbl = el("chessTargetEloLabel");
    if (eloLbl) {
      eloLbl.innerHTML = "~" + eloVal + " (" + escapeHtml(data.targetEloBand || data.difficulty || "medium") + ")";
    }
    chessSetBtnActive("chessColorWhiteBtn", data.playerColor === "w");
    chessSetBtnActive("chessColorBlackBtn", data.playerColor === "b");
    chessSyncThemeUi();

    var undoBtn = el("chessUndoBtn");
    if (undoBtn) {
      undoBtn.disabled = !data.canUndo || chessBusy || chessAiPending;
    }
    var hintBtn = el("chessHintBtn");
    if (hintBtn) {
      hintBtn.disabled = chessIsTerminal(data) || chessBusy || chessAiPending;
    }
    var resignBtn = el("chessResignBtn");
    if (resignBtn) {
      resignBtn.disabled = chessIsTerminal(data) || chessBusy || chessAiPending;
    }
    var drawBtn = el("chessDrawBtn");
    if (drawBtn) {
      drawBtn.style.display = (data.mode === "ai") ? "none" : "inline-block";
      drawBtn.disabled = chessIsTerminal(data) || chessBusy || chessAiPending;
    }
  }

  function chessShowError(msg) {
    var box = el("chessErrorBox");
    var txt = el("chessErrorText");
    if (box && txt) {
      txt.innerHTML = escapeHtml(msg || "Connection error. Please retry.");
      box.style.display = "block";
    }
  }

  function chessClearError() {
    var box = el("chessErrorBox");
    if (box) { box.style.display = "none"; }
  }

  function chessParseErrMsg(resp, fallback) {
    try {
      var o = JSON.parse(resp);
      if (o && o.error) { return String(o.error); }
    } catch (e) {}
    return fallback;
  }

  function chessConfirmDiscardIfActive() {
    if (chessState && !chessIsTerminal(chessState) && chessState.moveHistorySan && chessState.moveHistorySan.length > 0) {
      if (window.confirm) {
        return window.confirm("Discard the active chess game and start a new one?");
      }
    }
    return true;
  }

  function chessRenderStatus(data) {
    if (!data) { return; }
    var openEl = el("chessOpeningName");
    if (openEl) {
      openEl.innerHTML = escapeHtml(data.openingName || "Starting Position");
    }
    var badgeEl = el("chessTurnBadge");
    if (badgeEl) {
      badgeEl.innerHTML = (data.turn === "w") ? "WHITE" : "BLACK";
      badgeEl.className = (data.turn === "w") ? "player-badge playing" : "player-badge";
    }
    var banner = el("chessStatusBanner");
    if (!banner) { return; }
    var msg = "";
    var cls = "chess-status-banner";
    var turnName = (data.turn === "w") ? "White" : "Black";
    if (data.status === "checkmate") {
      var winName = (data.winner === "w") ? "White" : "Black";
      msg = "Checkmate! " + winName + " wins.";
      cls += " is-mate";
    } else if (data.status === "stalemate") {
      msg = "Stalemate \u2014 Draw.";
      cls += " is-draw";
    } else if (data.status === "draw") {
      msg = "Draw" + (data.drawReason ? (" (" + data.drawReason + ")") : ".");
      cls += " is-draw";
    } else if (chessAiPending || (data.thinking && data.mode === "ai" && data.turn !== data.playerColor)) {
      msg = "Engine (" + (data.difficulty || "medium") + ") is thinking...";
      cls += " is-thinking";
    } else if (data.status === "check") {
      msg = "Check! " + turnName + " to move.";
      cls += " is-check";
    } else if (data.mode === "ai" && data.turn !== data.playerColor) {
      msg = turnName + " (AI) to move...";
    } else if (data.mode === "lan") {
      msg = "LAN Shared Board \u2022 " + turnName + " to move";
    } else {
      msg = turnName + " to move";
    }
    banner.className = cls;
    banner.innerHTML = escapeHtml(msg);
  }

  function chessRenderCaptures(data) {
    if (!data) { return; }
    var bal = typeof data.materialBalance === "number" ? data.materialBalance : 0;
    var topIsWhite = chessFlipped;
    var topLabel = topIsWhite ? "White" : "Black";
    var botLabel = topIsWhite ? "Black" : "White";
    var topCaps = topIsWhite ? data.capturedByWhite : data.capturedByBlack;
    var botCaps = topIsWhite ? data.capturedByBlack : data.capturedByWhite;
    var topAdv = topIsWhite ? bal : -bal;
    var botAdv = -topAdv;

    if (el("chessTopCapLabel")) { el("chessTopCapLabel").innerHTML = topLabel; }
    if (el("chessBotCapLabel")) { el("chessBotCapLabel").innerHTML = botLabel; }
    if (el("chessTopCapPieces")) { el("chessTopCapPieces").innerHTML = chessFormatCapList(topCaps); }
    if (el("chessBotCapPieces")) { el("chessBotCapPieces").innerHTML = chessFormatCapList(botCaps); }

    var topBadge = el("chessTopMatBadge");
    if (topBadge) {
      if (topAdv > 0) {
        topBadge.style.display = "inline-block";
        topBadge.innerHTML = "+" + topAdv;
      } else {
        topBadge.style.display = "none";
      }
    }
    var botBadge = el("chessBotMatBadge");
    if (botBadge) {
      if (botAdv > 0) {
        botBadge.style.display = "inline-block";
        botBadge.innerHTML = "+" + botAdv;
      } else {
        botBadge.style.display = "none";
      }
    }
  }

  function chessRenderMoves(data) {
    var tbody = el("chessMovesBody");
    if (!tbody) { return; }
    var hist = (data && data.moveHistorySan) ? data.moveHistorySan : [];
    if (!hist.length) {
      tbody.innerHTML = '<tr><td colspan="3" style="color:#64748b;">No moves played yet.</td></tr>';
      return;
    }
    var html = "";
    var lastIdx = hist.length - 1;
    for (var i = 0; i < hist.length; i += 2) {
      var moveNum = Math.floor(i / 2) + 1;
      var wSan = hist[i] || "";
      var bSan = (i + 1 < hist.length) ? hist[i + 1] : "";
      var wCls = (i === lastIdx) ? ' class="chess-move-cur"' : "";
      var bCls = ((i + 1) === lastIdx) ? ' class="chess-move-cur"' : "";
      html += "<tr>";
      html += '<td class="chess-move-num">' + moveNum + ".</td>";
      html += "<td" + wCls + ">" + escapeHtml(wSan) + "</td>";
      html += "<td" + bCls + ">" + escapeHtml(bSan) + "</td>";
      html += "</tr>";
    }
    tbody.innerHTML = html;
    var scrollEl = el("chessMovesScroll");
    if (scrollEl) {
      scrollEl.scrollTop = scrollEl.scrollHeight;
    }
  }

  function chessRenderHint(data) {
    var box = el("chessHintBox");
    if (!box) { return; }
    if (data && data.hint && data.hint.san) {
      box.style.display = "block";
      box.innerHTML = "<strong>Hint: " + escapeHtml(data.hint.san) + "</strong> (" +
        escapeHtml(data.hint.from) + "&rarr;" + escapeHtml(data.hint.to) + ") &mdash; " +
        escapeHtml(data.hint.reason || "Recommended move");
    } else {
      box.style.display = "none";
      box.innerHTML = "";
    }
  }

  function chessRenderBoard(data) {
    if (!data || !data.rows) { return; }
    var tbody = el("chessBoardBody");
    if (!tbody) { return; }
    var lmFrom = (chessPrefs.highlightLast && data.lastMove) ? data.lastMove.from : "";
    var lmTo = (chessPrefs.highlightLast && data.lastMove) ? data.lastMove.to : "";
    var chkSq = (chessPrefs.highlightLast && data.checkSquare) ? data.checkSquare : "";
    var hintFrom = (data.hint && data.hint.from) ? data.hint.from : "";
    var hintTo = (data.hint && data.hint.to) ? data.hint.to : "";
    var useSolidGlyph = (chessPrefs.theme && chessPrefs.theme !== "slate");

    var html = "";
    for (var dr = 0; dr < 8; dr++) {
      var r = chessFlipped ? (7 - dr) : dr;
      var rankNum = 8 - r;
      var rowStr = data.rows[r] || "........";
      html += "<tr>";
      if (chessPrefs.showCoords) {
        html += '<td class="chess-rank-lbl">' + rankNum + "</td>";
      }
      for (var dc = 0; dc < 8; dc++) {
        var c = chessFlipped ? (7 - dc) : dc;
        var sq = chessCoordName(r, c);
        var ch = rowStr.charAt(c);
        var hasPiece = (ch && ch !== ".");
        var isLight = ((r + c) % 2 === 0);
        var isSelected = (chessSelectedSq === sq);
        var isTarget = (chessPrefs.showLegal && !!chessLegalTargets[sq]);
        var isLast = (sq === lmFrom || sq === lmTo);
        var isCheck = (chkSq === sq);
        var isHint = (sq === hintFrom || sq === hintTo);

        var cls = "chess-sq";
        if (isLast) {
          cls += isLight ? " chess-sq-last-light" : " chess-sq-last-dark";
        } else {
          cls += isLight ? " chess-sq-light" : " chess-sq-dark";
        }
        if (isSelected) { cls += " chess-sq-selected"; }
        if (isCheck) { cls += " chess-sq-check"; }
        if (isHint) { cls += " chess-sq-hint"; }
        if (isTarget && hasPiece) { cls += " chess-sq-target-cap"; }

        var inner = "";
        if (hasPiece) {
          var isWhitePiece = (ch >= "A" && ch <= "Z");
          var pCls = isWhitePiece ? "chess-piece chess-piece-w" : "chess-piece chess-piece-b";
          var glyph = useSolidGlyph ? (CHESS_SOLID_GLYPHS[ch] || "") : (CHESS_PIECE_GLYPHS[ch] || "");
          inner = '<span class="' + pCls + '">' + glyph + "</span>";
        } else if (isTarget) {
          inner = '<span class="chess-dot"></span>';
        }
        html += '<td class="' + cls + '" data-chess-sq="' + sq + '" onclick="">' + inner + "</td>";
      }
      html += "</tr>";
    }
    if (chessPrefs.showCoords) {
      html += "<tr><td></td>";
      var files = "abcdefgh";
      for (var fc = 0; fc < 8; fc++) {
        var realCol = chessFlipped ? (7 - fc) : fc;
        html += '<td class="chess-file-lbl">' + files.charAt(realCol) + "</td>";
      }
      html += "</tr>";
    }
    tbody.innerHTML = html;
  }

  function chessApplyState(data, forceBoardRedraw) {
    if (!data) { return; }
    chessState = data;
    chessLoadedOnce = true;

    // Reset selection if selected square has no valid moves anymore
    if (chessSelectedSq) {
      var list = (data.legalMoves && data.legalMoves[chessSelectedSq]) ? data.legalMoves[chessSelectedSq] : null;
      if (!list || !list.length) {
        chessSelectedSq = null;
        chessLegalTargets = {};
      }
    }

    var sig = String(data.version || 0) + "|" + (chessFlipped ? "F" : "N") + "|" +
      (chessSelectedSq || "") + "|" + (data.hint ? data.hint.san : "") + "|" + (chessAiPending ? "T" : "I");
    if (forceBoardRedraw || sig !== chessLastRenderedSig) {
      chessLastRenderedSig = sig;
      chessSyncControls(data);
      chessRenderStatus(data);
      chessRenderCaptures(data);
      chessRenderMoves(data);
      chessRenderHint(data);
      chessRenderBoard(data);
    }

    // Trigger AI move automatically when it's AI's turn
    if (
      data.mode === "ai" &&
      data.turn !== data.playerColor &&
      !chessIsTerminal(data) &&
      !chessAiPending &&
      !data.thinking
    ) {
      chessRequestAiMove(data.version);
    }
  }

  function chessFetchState(forceRedraw) {
    var myGen = chessReqGen;
    xhrRequest("GET", "/api/games/chess?_t=" + String(new Date().getTime()), null, null, function(text) {
      if (myGen !== chessReqGen) { return; }
      try {
        var parsed = JSON.parse(text);
        if (parsed && parsed.ok !== false) {
          chessClearError();
          chessApplyState(parsed, !!forceRedraw);
        }
      } catch (e) {
        chessShowError("Received an invalid response from the chess server.");
      }
    }, function(code, resp) {
      if (myGen !== chessReqGen) { return; }
      chessShowError(chessParseErrMsg(resp, "Unable to reach chess server (HTTP " + code + ")."));
    });
  }

  function chessSampleRangeMs(minMs, maxMs) {
    return minMs + Math.floor(Math.random() * (maxMs - minMs + 1));
  }

  function chessEstimateThinkTargetMs(state, serverResp) {
    if (!chessPrefs.thinkingPace) {
      return 0;
    }
    if (serverResp && typeof serverResp.aiTargetThinkMs === "number" && serverResp.aiTargetThinkMs > 0) {
      return serverResp.aiTargetThinkMs;
    }
    var legalCount = 0;
    if (state && state.legalMoves) {
      for (var k in state.legalMoves) {
        if (state.legalMoves.hasOwnProperty(k) && state.legalMoves[k]) {
          legalCount += state.legalMoves[k].length;
        }
      }
    }
    if (legalCount <= 1) { return chessSampleRangeMs(500, 1000); }
    if (serverResp && serverResp.isBook) { return chessSampleRangeMs(800, 1400); }
    if (state && state.inCheck) { return chessSampleRangeMs(1500, 3000); }
    return chessSampleRangeMs(1000, 2000);
  }

  function chessRequestAiMove(expectedVersion) {
    if (chessAiPending) { return; }
    if (chessAiTimerId) {
      window.clearTimeout(chessAiTimerId);
      chessAiTimerId = null;
    }
    var myGen = chessReqGen;
    var reqSnapshot = chessState;
    var reqStartMs = new Date().getTime();
    chessAiPending = true;
    chessClearError();
    if (chessState) {
      chessRenderStatus(chessState);
      chessSyncControls(chessState);
    }
    var body = "version=" + encodeURIComponent(String(expectedVersion || "")) +
      "&targetElo=" + encodeURIComponent(String(chessClampElo(chessPrefs.targetElo))) +
      "&useBook=" + (chessPrefs.useBook ? "1" : "0") +
      "&humanStyle=" + (chessPrefs.humanStyle ? "1" : "0");
    xhrRequest("POST", "/api/games/chess/ai-move", body,
      "application/x-www-form-urlencoded", function(text) {
        if (myGen !== chessReqGen) { return; }
        var parsed = null;
        try { parsed = JSON.parse(text); } catch (e) {}
        if (!parsed || !parsed.ok) {
          chessAiPending = false;
          chessFetchState(true);
          return;
        }
        if (parsed.stale) {
          chessAiPending = false;
          chessApplyState(parsed, true);
          return;
        }
        var elapsedMs = new Date().getTime() - reqStartMs;
        var targetMs = chessEstimateThinkTargetMs(reqSnapshot, parsed);
        var remainMs = targetMs - elapsedMs;
        if (remainMs < 0) { remainMs = 0; }
        if (remainMs > 30) {
          chessAiTimerId = window.setTimeout(function() {
            chessAiTimerId = null;
            if (myGen !== chessReqGen) { return; }
            chessAiPending = false;
            chessClearError();
            chessSelectedSq = null;
            chessLegalTargets = {};
            chessApplyState(parsed, true);
          }, remainMs);
        } else {
          chessAiPending = false;
          chessClearError();
          chessSelectedSq = null;
          chessLegalTargets = {};
          chessApplyState(parsed, true);
        }
      }, function(code, resp) {
        if (myGen !== chessReqGen) { return; }
        chessAiPending = false;
        chessShowError(chessParseErrMsg(resp, "AI move failed (HTTP " + code + ")."));
        chessFetchState(true);
      });
  }

  function chessNewGame(mode, playerColor, difficulty, explicitElo) {
    chessReqGen += 1;
    var myGen = chessReqGen;
    if (chessAiTimerId) {
      window.clearTimeout(chessAiTimerId);
      chessAiTimerId = null;
    }
    chessBusy = true;
    chessAiPending = false;
    chessSelectedSq = null;
    chessLegalTargets = {};
    chessPendingPromo = null;
    chessClearError();
    if (el("chessPromoModal")) { el("chessPromoModal").style.display = "none"; }

    var params = [];
    if (mode) { params.push("mode=" + encodeURIComponent(mode)); }
    if (playerColor) {
      params.push("playerColor=" + encodeURIComponent(playerColor));
      if (playerColor === "b") { chessFlipped = !!chessPrefs.autoFlip; }
      else if (playerColor === "w") { chessFlipped = false; }
    }
    if (typeof explicitElo === "number") {
      var clamped = chessClampElo(explicitElo);
      chessPrefs.targetElo = clamped;
      chessSavePrefs();
      params.push("targetElo=" + encodeURIComponent(String(clamped)));
      params.push("difficulty=" + encodeURIComponent(chessBandForElo(clamped)));
    } else if (difficulty) {
      var mappedElo = chessDefaultEloForDiff(difficulty);
      chessPrefs.targetElo = mappedElo;
      chessSavePrefs();
      params.push("difficulty=" + encodeURIComponent(difficulty));
      params.push("targetElo=" + encodeURIComponent(String(mappedElo)));
    }
    params.push("useBook=" + (chessPrefs.useBook ? "1" : "0"));
    params.push("humanStyle=" + (chessPrefs.humanStyle ? "1" : "0"));

    xhrRequest("POST", "/api/games/chess/new", params.join("&"), "application/x-www-form-urlencoded", function(text) {
      if (myGen !== chessReqGen) { return; }
      chessBusy = false;
      chessAiPending = false;
      try {
        var parsed = JSON.parse(text);
        if (parsed && parsed.ok) {
          if (playerColor === "random" && chessPrefs.autoFlip) {
            chessFlipped = (parsed.playerColor === "b");
          }
          chessApplyState(parsed, true);
          return;
        }
        chessShowError(chessParseErrMsg(text, "Could not start new game."));
      } catch (e) {
        chessShowError("Could not parse new game response.");
      }
    }, function(code, resp) {
      if (myGen !== chessReqGen) { return; }
      chessBusy = false;
      chessShowError(chessParseErrMsg(resp, "Failed to start new game (HTTP " + code + ")."));
    });
  }

  function chessSubmitMove(fromSq, toSq, promoCode) {
    if (chessBusy || chessAiPending) { return; }
    var myGen = chessReqGen;
    chessBusy = true;
    chessClearError();
    var body = "from=" + encodeURIComponent(fromSq) + "&to=" + encodeURIComponent(toSq);
    if (promoCode) {
      body += "&promotion=" + encodeURIComponent(promoCode);
    }
    xhrRequest("POST", "/api/games/chess/move", body, "application/x-www-form-urlencoded", function(text) {
      if (myGen !== chessReqGen) { return; }
      chessBusy = false;
      chessSelectedSq = null;
      chessLegalTargets = {};
      try {
        var parsed = JSON.parse(text);
        if (parsed && parsed.ok) {
          chessApplyState(parsed, true);
          return;
        }
        chessShowError(chessParseErrMsg(text, "Move rejected by server."));
      } catch (e) {}
      chessFetchState(true);
    }, function(code, resp) {
      if (myGen !== chessReqGen) { return; }
      chessBusy = false;
      chessShowError(chessParseErrMsg(resp, "Move failed (HTTP " + code + ")."));
      chessFetchState(true);
    });
  }

  function chessOpenPromoPicker(fromSq, toSq) {
    chessPendingPromo = { from: fromSq, to: toSq };
    var isWhite = chessState ? (chessState.turn === "w") : true;
    var modal = el("chessPromoModal");
    var box = el("chessPromoChoices");
    if (box) {
      var btns = box.getElementsByTagName("button");
      var glyphsW = { "q": "\u2655", "r": "\u2656", "b": "\u2657", "n": "\u2658" };
      var glyphsB = { "q": "\u265B", "r": "\u265C", "b": "\u265D", "n": "\u265E" };
      for (var i = 0; i < btns.length; i++) {
        var p = btns[i].getAttribute("data-chess-promo");
        if (p) {
          btns[i].innerHTML = isWhite ? glyphsW[p] : glyphsB[p];
        }
      }
    }
    if (modal) { modal.style.display = "block"; }
  }

  function chessHandleSquareClick(sq) {
    if (!chessState || chessBusy || chessAiPending || chessIsTerminal(chessState)) { return; }
    if (chessState.mode === "ai" && chessState.turn !== chessState.playerColor) { return; }

    if (chessSelectedSq && chessLegalTargets[sq]) {
      var targetMoves = chessLegalTargets[sq];
      if (targetMoves.length > 1 || (targetMoves[0] && targetMoves[0].promo)) {
        if (chessPrefs.autoQueen) {
          chessSubmitMove(chessSelectedSq, sq, "q");
        } else {
          chessOpenPromoPicker(chessSelectedSq, sq);
        }
      } else {
        chessSubmitMove(chessSelectedSq, sq, null);
      }
      return;
    }

    var movesForSq = (chessState.legalMoves && chessState.legalMoves[sq]) ? chessState.legalMoves[sq] : null;
    if (movesForSq && movesForSq.length > 0) {
      if (chessSelectedSq === sq) {
        chessSelectedSq = null;
        chessLegalTargets = {};
      } else {
        chessSelectedSq = sq;
        chessLegalTargets = {};
        for (var i = 0; i < movesForSq.length; i++) {
          var m = movesForSq[i];
          if (!chessLegalTargets[m.to]) { chessLegalTargets[m.to] = []; }
          chessLegalTargets[m.to].push(m);
        }
      }
      chessRenderBoard(chessState);
    } else if (chessSelectedSq) {
      chessSelectedSq = null;
      chessLegalTargets = {};
      chessRenderBoard(chessState);
    }
  }

  function chessStartLanPolling() {
    if (chessLanPollTimer) { return; }
    chessLanPollTimer = window.setInterval(function() {
      if (activeTab === "games" && chessState && chessState.mode === "lan" && !chessBusy && !chessAiPending) {
        chessFetchState(false);
      }
    }, 2000);
  }

  function initChessTab() {
    var boardTable = el("chessBoardTable");
    if (boardTable) {
      boardTable.onclick = function(ev) {
        var e = ev || window.event;
        var target = e.target || e.srcElement;
        while (target && target !== boardTable) {
          if (target.getAttribute) {
            var sq = target.getAttribute("data-chess-sq");
            if (sq) {
              chessHandleSquareClick(sq);
              return;
            }
          }
          target = target.parentNode;
        }
      };
    }

    var promoBox = el("chessPromoChoices");
    if (promoBox) {
      promoBox.onclick = function(ev) {
        var e = ev || window.event;
        var target = e.target || e.srcElement;
        while (target && target !== promoBox) {
          if (target.getAttribute) {
            var promo = target.getAttribute("data-chess-promo");
            if (promo && chessPendingPromo) {
              var pending = chessPendingPromo;
              chessPendingPromo = null;
              if (el("chessPromoModal")) { el("chessPromoModal").style.display = "none"; }
              chessSubmitMove(pending.from, pending.to, promo);
              return;
            }
          }
          target = target.parentNode;
        }
      };
    }

    if (el("chessPromoCancelBtn")) {
      el("chessPromoCancelBtn").onclick = function() {
        chessPendingPromo = null;
        if (el("chessPromoModal")) { el("chessPromoModal").style.display = "none"; }
      };
    }

    if (el("chessModeAiBtn")) {
      el("chessModeAiBtn").onclick = function() {
        if (!chessConfirmDiscardIfActive()) { return; }
        var col = chessState ? chessState.playerColor : "w";
        var diff = chessState ? chessState.difficulty : "medium";
        chessNewGame("ai", col, diff);
      };
    }
    if (el("chessModePassBtn")) {
      el("chessModePassBtn").onclick = function() {
        if (!chessConfirmDiscardIfActive()) { return; }
        chessNewGame("pass", "w", null);
      };
    }
    if (el("chessModeLanBtn")) {
      el("chessModeLanBtn").onclick = function() {
        if (!chessConfirmDiscardIfActive()) { return; }
        chessNewGame("lan", "w", null);
      };
    }
    if (el("chessDiffBeginnerBtn")) {
      el("chessDiffBeginnerBtn").onclick = function() {
        var col = chessState ? chessState.playerColor : "w";
        chessNewGame("ai", col, "beginner");
      };
    }
    if (el("chessDiffEasyBtn")) {
      el("chessDiffEasyBtn").onclick = function() {
        var col = chessState ? chessState.playerColor : "w";
        chessNewGame("ai", col, "easy");
      };
    }
    if (el("chessDiffMediumBtn")) {
      el("chessDiffMediumBtn").onclick = function() {
        var col = chessState ? chessState.playerColor : "w";
        chessNewGame("ai", col, "medium");
      };
    }
    if (el("chessDiffHardBtn")) {
      el("chessDiffHardBtn").onclick = function() {
        var col = chessState ? chessState.playerColor : "w";
        chessNewGame("ai", col, "hard");
      };
    }
    if (el("chessDiffGrandmasterBtn")) {
      el("chessDiffGrandmasterBtn").onclick = function() {
        var col = chessState ? chessState.playerColor : "w";
        chessNewGame("ai", col, "grandmaster");
      };
    }
    function chessAdjustTargetElo(delta) {
      var curElo = (chessState && typeof chessState.targetElo === "number") ? chessState.targetElo : chessPrefs.targetElo;
      var nextElo = chessClampElo(curElo + delta);
      chessPrefs.targetElo = nextElo;
      chessSavePrefs();
      var band = chessBandForElo(nextElo);
      var lbl = el("chessTargetEloLabel");
      if (lbl) { lbl.innerHTML = "~" + nextElo + " (" + band + ")"; }
      var sBody = "targetElo=" + encodeURIComponent(String(nextElo)) + "&difficulty=" + encodeURIComponent(band);
      xhrRequest("POST", "/api/games/chess/settings", sBody, "application/x-www-form-urlencoded", function(text) {
        try {
          var parsed = JSON.parse(text);
          if (parsed && parsed.ok) { chessApplyState(parsed, true); }
        } catch (e) {}
      }, function() {});
    }
    if (el("chessEloDownBtn")) {
      el("chessEloDownBtn").onclick = function() { chessAdjustTargetElo(-50); };
    }
    if (el("chessEloUpBtn")) {
      el("chessEloUpBtn").onclick = function() { chessAdjustTargetElo(50); };
    }
    if (el("chessColorWhiteBtn")) {
      el("chessColorWhiteBtn").onclick = function() {
        var diff = chessState ? chessState.difficulty : "medium";
        chessNewGame("ai", "w", diff);
      };
    }
    if (el("chessColorBlackBtn")) {
      el("chessColorBlackBtn").onclick = function() {
        var diff = chessState ? chessState.difficulty : "medium";
        chessNewGame("ai", "b", diff);
      };
    }
    if (el("chessColorRandomBtn")) {
      el("chessColorRandomBtn").onclick = function() {
        if (!chessConfirmDiscardIfActive()) { return; }
        var diff = chessState ? chessState.difficulty : "medium";
        chessNewGame("ai", "random", diff);
      };
    }
    if (el("chessNewGameBtn")) {
      el("chessNewGameBtn").onclick = function() {
        if (!chessConfirmDiscardIfActive()) { return; }
        var m = chessState ? chessState.mode : "ai";
        var col = chessState ? chessState.playerColor : "w";
        var diff = chessState ? chessState.difficulty : "medium";
        chessNewGame(m, col, diff);
      };
    }
    if (el("chessResignBtn")) {
      el("chessResignBtn").onclick = function() {
        if (chessBusy || chessAiPending || !chessState || chessIsTerminal(chessState)) { return; }
        if (window.confirm && !window.confirm("Resign the current game?")) { return; }
        chessReqGen += 1;
        var myGen = chessReqGen;
        chessBusy = true;
        xhrRequest("POST", "/api/games/chess/resign", "", "application/x-www-form-urlencoded", function(text) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          try {
            var parsed = JSON.parse(text);
            if (parsed && parsed.ok) { chessApplyState(parsed, true); return; }
          } catch (e) {}
          chessFetchState(true);
        }, function(code, resp) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          chessShowError(chessParseErrMsg(resp, "Resign failed (HTTP " + code + ")."));
        });
      };
    }
    if (el("chessDrawBtn")) {
      el("chessDrawBtn").onclick = function() {
        if (chessBusy || chessAiPending || !chessState || chessIsTerminal(chessState)) { return; }
        if (window.confirm && !window.confirm("Agree to a draw?")) { return; }
        chessReqGen += 1;
        var myGen = chessReqGen;
        chessBusy = true;
        xhrRequest("POST", "/api/games/chess/draw", "", "application/x-www-form-urlencoded", function(text) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          try {
            var parsed = JSON.parse(text);
            if (parsed && parsed.ok) { chessApplyState(parsed, true); return; }
          } catch (e) {}
          chessFetchState(true);
        }, function(code, resp) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          chessShowError(chessParseErrMsg(resp, "Draw request failed (HTTP " + code + ")."));
        });
      };
    }
    if (el("chessRetryBtn")) {
      el("chessRetryBtn").onclick = function() {
        chessClearError();
        chessFetchState(true);
      };
    }
    if (el("chessUndoBtn")) {
      el("chessUndoBtn").onclick = function() {
        if (chessBusy || chessAiPending) { return; }
        if (chessAiTimerId) {
          window.clearTimeout(chessAiTimerId);
          chessAiTimerId = null;
        }
        chessReqGen += 1;
        var myGen = chessReqGen;
        chessBusy = true;
        xhrRequest("POST", "/api/games/chess/undo", "", "application/x-www-form-urlencoded", function(text) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          chessSelectedSq = null;
          chessLegalTargets = {};
          try {
            var parsed = JSON.parse(text);
            if (parsed && parsed.ok) {
              chessApplyState(parsed, true);
              return;
            }
          } catch (e) {}
          chessFetchState(true);
        }, function(code, resp) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          chessShowError(chessParseErrMsg(resp, "Undo failed (HTTP " + code + ")."));
        });
      };
    }
    if (el("chessHintBtn")) {
      el("chessHintBtn").onclick = function() {
        if (chessBusy || chessAiPending) { return; }
        chessReqGen += 1;
        var myGen = chessReqGen;
        chessBusy = true;
        xhrRequest("POST", "/api/games/chess/hint", "", "application/x-www-form-urlencoded", function(text) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          try {
            var parsed = JSON.parse(text);
            if (parsed && parsed.ok) {
              chessApplyState(parsed, true);
            }
          } catch (e) {}
        }, function(code, resp) {
          if (myGen !== chessReqGen) { return; }
          chessBusy = false;
          chessShowError(chessParseErrMsg(resp, "Hint request failed (HTTP " + code + ")."));
        });
      };
    }
    if (el("chessFlipBtn")) {
      el("chessFlipBtn").onclick = function() {
        chessFlipped = !chessFlipped;
        if (chessState) {
          chessApplyState(chessState, true);
        }
      };
    }
    if (el("chessSettingsBtn")) {
      el("chessSettingsBtn").onclick = function() {
        var panel = el("chessSettingsPanel");
        if (panel) {
          panel.style.display = (panel.style.display === "none") ? "block" : "none";
        }
      };
    }
    function bindThemeBtn(btnId, themeId) {
      var b = el(btnId);
      if (b) {
        b.onclick = function() {
          chessPrefs.theme = themeId;
          chessSavePrefs();
          chessSyncThemeUi();
          if (chessState) { chessRenderBoard(chessState); }
        };
      }
    }
    bindThemeBtn("chessThemeSlateBtn", "slate");
    bindThemeBtn("chessThemeWoodBtn", "wood");
    bindThemeBtn("chessThemeGreenBtn", "green");
    bindThemeBtn("chessThemeWalnutBtn", "walnut");
    bindThemeBtn("chessThemeOceanBtn", "ocean");

    function bindCheckPref(boxId, key, pushServer) {
      var cb = el(boxId);
      if (cb) {
        cb.onchange = function() {
          chessPrefs[key] = !!cb.checked;
          chessSavePrefs();
          if (pushServer) {
            var sBody = "useBook=" + (chessPrefs.useBook ? "1" : "0") + "&humanStyle=" + (chessPrefs.humanStyle ? "1" : "0");
            xhrRequest("POST", "/api/games/chess/settings", sBody, "application/x-www-form-urlencoded", function() {}, function() {});
          }
          if (chessState) { chessRenderBoard(chessState); }
        };
      }
    }
    bindCheckPref("chessSetCoords", "showCoords", false);
    bindCheckPref("chessSetLegal", "showLegal", false);
    bindCheckPref("chessSetLastMove", "highlightLast", false);
    bindCheckPref("chessSetBook", "useBook", true);
    bindCheckPref("chessSetHuman", "humanStyle", true);
    bindCheckPref("chessSetPace", "thinkingPace", false);
    bindCheckPref("chessSetAutoQueen", "autoQueen", false);
    bindCheckPref("chessSetAutoFlip", "autoFlip", false);

    chessLoadPrefs();
    chessSyncThemeUi();
    chessStartLanPolling();
  }
  initChessTab();
"""
}
