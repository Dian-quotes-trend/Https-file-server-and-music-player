package com.example.lanfilebox

object WebUiTemplate {
  fun buildHtml(
    currentPath: String = "/",
    batteryPercent: Int = -1,
    isCharging: Boolean = false,
    usedText: String = "0 B",
    totalText: String = "0 B",
    freeText: String = "0 B",
    usedPercent: Int = 0,
    initialItemsJson: String = "[]",
  ): String {
    val safePath = escapeJs(normalizePath(currentPath))
    val safeItemsJson = sanitizeJsonForScript(initialItemsJson)
    val batteryLabel =
      if (batteryPercent >= 0) {
        "$batteryPercent%${if (isCharging) " (Charging)" else ""}"
      } else {
        "N/A"
      }
    val clampedPct = usedPercent.coerceIn(0, 100)
    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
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
    background-color: #0f141b;
    color: #e6edf5;
    font-family: -apple-system, "Helvetica Neue", Helvetica, Arial, sans-serif;
    font-size: 14px;
    line-height: 1.45;
    -webkit-font-smoothing: antialiased;
  }
  a {
    color: #38bdf8;
    text-decoration: none;
  }
  /* Top Command Header */
  .topbar {
    background-color: #141c27;
    background-image: -webkit-linear-gradient(top, #182230 0%, #111822 100%);
    background-image: linear-gradient(to bottom, #182230 0%, #111822 100%);
    border-bottom: 1px solid #263447;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.35);
    padding: 14px 16px;
  }
  .topbar-inner {
    max-width: 1080px;
    margin: 0 auto;
  }
  .topbar-table {
    display: table;
    width: 100%;
    table-layout: auto;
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
    width: 36px;
    height: 36px;
    vertical-align: middle;
    margin-right: 10px;
    background-color: #0d1622;
    border: 1px solid #2a415d;
    border-radius: 8px;
    padding: 5px;
    box-shadow: inset 0 1px 0 rgba(125, 211, 252, 0.14);
  }
  .brand-text-group {
    display: inline-block;
    vertical-align: middle;
  }
  .brand-title {
    font-size: 19px;
    font-weight: bold;
    color: #f8fafc;
    letter-spacing: -0.2px;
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
    letter-spacing: 0.2px;
    padding: 2px 8px;
    border-radius: 12px;
    margin-left: 8px;
    vertical-align: middle;
  }
  .brand-sub {
    display: block;
    font-size: 12px;
    color: #8ea3bc;
    margin-top: 2px;
    word-break: break-all;
  }
  .stats-row {
    line-height: 1.9;
  }
  .stat-chip {
    display: inline-block;
    background-color: #0f1620;
    border: 1px solid #29384d;
    color: #dbe6f2;
    font-size: 12px;
    padding: 4px 10px;
    border-radius: 6px;
    margin-left: 6px;
    margin-bottom: 4px;
    vertical-align: middle;
  }
  .bar-track {
    display: inline-block;
    width: 84px;
    height: 8px;
    background-color: #243245;
    border-radius: 4px;
    overflow: hidden;
    vertical-align: middle;
    margin-left: 7px;
  }
  .bar-fill {
    display: block;
    height: 8px;
    background-color: #22c55e;
    background-image: -webkit-linear-gradient(left, #16a34a 0%, #38bdf8 100%);
    background-image: linear-gradient(to right, #16a34a 0%, #38bdf8 100%);
  }
  /* Main Container */
  .wrap {
    max-width: 1080px;
    margin: 16px auto 0 auto;
    padding: 0 14px 36px 14px;
  }
  .card {
    background-color: #151e29;
    border: 1px solid #253345;
    border-radius: 9px;
    padding: 14px 16px;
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
  /* Buttons */
  .btn {
    display: inline-block;
    background-color: #0284c7;
    background-image: -webkit-linear-gradient(top, #0ea5e9 0%, #0284c7 100%);
    background-image: linear-gradient(to bottom, #0ea5e9 0%, #0284c7 100%);
    color: #ffffff;
    border: 1px solid #0369a1;
    border-radius: 6px;
    padding: 8px 13px;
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
    padding: 6px 10px;
    font-size: 12px;
  }
  .btn-slate {
    background-color: #243142;
    background-image: -webkit-linear-gradient(top, #2d3c50 0%, #222e3e 100%);
    background-image: linear-gradient(to bottom, #2d3c50 0%, #222e3e 100%);
    border-color: #36475e;
    color: #e2e8f0;
  }
  .btn-slate:hover {
    background-color: #2d3d52;
  }
  .btn-slate:active {
    background-color: #1b2533;
    background-image: none;
  }
  .btn-green {
    background-color: #16a34a;
    background-image: -webkit-linear-gradient(top, #22c55e 0%, #15803d 100%);
    background-image: linear-gradient(to bottom, #22c55e 0%, #15803d 100%);
    border-color: #166534;
    color: #ffffff;
  }
  .btn-green:hover {
    background-color: #15803d;
  }
  .btn-green:active {
    background-color: #14532d;
    background-image: none;
  }
  .btn-amber {
    background-color: #d97706;
    background-image: -webkit-linear-gradient(top, #f59e0b 0%, #b45309 100%);
    background-image: linear-gradient(to bottom, #f59e0b 0%, #b45309 100%);
    border-color: #92400e;
    color: #ffffff;
  }
  .btn-amber:active {
    background-color: #78350f;
    background-image: none;
  }
  .btn-red {
    background-color: #dc2626;
    background-image: -webkit-linear-gradient(top, #ef4444 0%, #b91c1c 100%);
    background-image: linear-gradient(to bottom, #ef4444 0%, #b91c1c 100%);
    border-color: #991b1b;
    color: #ffffff;
  }
  .btn-red:hover {
    background-color: #b91c1c;
  }
  .btn-red:active {
    background-color: #7f1d1d;
    background-image: none;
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
    border-radius: 9px;
    padding: 14px 16px;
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
    letter-spacing: 0.5px;
    padding: 2px 8px;
    border-radius: 10px;
    margin-left: 8px;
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
    border-radius: 6px;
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
    padding: 4px 8px;
    font-size: 12px;
  }
  .player-well {
    background-color: #0d131c;
    border: 1px solid #223044;
    border-radius: 7px;
    padding: 11px 13px;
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
    border-radius: 7px;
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
    padding: 12px;
    color: #778ca6;
    font-size: 12px;
    text-align: center;
  }
  /* Host Utilities Deck */
  .util-card {
    background-color: #141d28;
    border: 1px solid #28384d;
    border-radius: 9px;
    padding: 12px 16px;
    margin-bottom: 14px;
    box-shadow: 0 3px 12px rgba(0, 0, 0, 0.24);
  }
  .util-body {
    margin-top: 10px;
  }
  .util-well {
    background-color: #0e141d;
    border: 1px solid #223044;
    border-radius: 7px;
    padding: 10px 12px;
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
    border-radius: 6px;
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
    border-radius: 6px;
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
    padding: 2px 8px;
    border-radius: 4px;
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
    padding: 2px 8px;
    border-radius: 4px;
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
    border-radius: 6px;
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
    border-radius: 7px;
    padding: 10px 11px;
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
    padding: 6px 9px;
    background-color: #101824;
    border: 1px solid #223044;
    border-radius: 5px;
    font-size: 12px;
    color: #93c5fd;
    min-height: 29px;
  }
  /* File Explorer Table */
  .table-card {
    padding: 0;
    overflow: hidden;
  }
  .explorer-head {
    padding: 11px 15px;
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
    padding: 2px 8px;
    border-radius: 10px;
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
    color: #8fa3bc;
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
  /* Type Badges */
  .type-pill {
    display: inline-block;
    font-size: 10px;
    font-weight: bold;
    letter-spacing: 0.4px;
    padding: 2px 6px;
    border-radius: 4px;
    margin-right: 8px;
    border: 1px solid #334155;
    background-color: #1e293b;
    color: #94a3b8;
    vertical-align: middle;
  }
  .type-up {
    background-color: #1a2636;
    border-color: #365070;
    color: #93c5fd;
  }
  .type-dir {
    background-color: #152b42;
    border-color: #25517a;
    color: #38bdf8;
  }
  .type-aud {
    background-color: #123825;
    border-color: #1f6e45;
    color: #4ade80;
  }
  .type-vid {
    background-color: #2e1b46;
    border-color: #5b338c;
    color: #c084fc;
  }
  .type-img {
    background-color: #3b2412;
    border-color: #78471e;
    color: #fbbf24;
  }
  .type-pdf {
    background-color: #3d1820;
    border-color: #7f2939;
    color: #fb7185;
  }
  .type-doc {
    background-color: #162c3d;
    border-color: #2b597a;
    color: #7dd3fc;
  }
  .meta-cell {
    color: #8ea3bc;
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
    color: #7c90a8;
    padding: 28px 16px;
    font-size: 14px;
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
    border-radius: 7px;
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
  /* Grid Gallery Layout (iPad 2 Safari safe inline-block cards, no CSS Grid) */
  .grid-wrap {
    display: none;
    padding: 14px 12px 6px 12px;
    font-size: 0;
  }
  .grid-card {
    display: inline-block;
    width: 23.5%;
    margin: 0 0.75% 12px 0.75%;
    vertical-align: top;
    background-color: #101722;
    border: 1px solid #263549;
    border-radius: 9px;
    overflow: hidden;
    font-size: 13px;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.25);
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
    border-radius: 4px;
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
    padding: 4px 7px;
    font-size: 11px;
    margin-right: 4px;
    margin-bottom: 4px;
  }
  /* System Telemetry & Live Request Log */
  .tele-grid-row {
    font-size: 0;
    margin: 0 -5px;
  }
  .tele-box {
    display: inline-block;
    width: 23.8%;
    margin: 0 0.6% 8px 0.6%;
    vertical-align: top;
    background-color: #0e141d;
    border: 1px solid #223044;
    border-radius: 7px;
    padding: 9px 11px;
    font-size: 12px;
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
    border-radius: 6px;
    padding: 8px 10px;
    max-height: 150px;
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
    margin-top: 6px;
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
    border-radius: 10px;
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
    border-radius: 7px;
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
    border-radius: 5px;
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
    border-radius: 6px;
    text-align: left;
    line-height: 1.9;
  }
  .sub-picker {
    display: none;
    margin-bottom: 10px;
    padding: 9px 11px;
    background-color: #0b111a;
    border: 1px solid #2b3e56;
    border-radius: 6px;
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
  .modal-stage pre.viewer-text {
    text-align: left;
    margin: 0;
    padding: 12px;
    color: #e2e8f0;
    background-color: #0e141c;
    border-radius: 5px;
    font-family: "Courier New", Courier, monospace;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-wrap: break-word;
    max-height: 70vh;
    overflow: auto;
  }
  .modal-stage iframe.viewer-frame {
    width: 100%;
    height: 70vh;
    border: none;
    border-radius: 4px;
    background-color: #ffffff;
  }
  /* Responsive stacking for smaller screens & portrait tablets */
  @media (max-width: 780px) {
    .topbar-table, .topbar-left, .topbar-right,
    .player-head-table, .player-head-left, .player-head-right,
    .explorer-head-table, .explorer-head-left, .explorer-head-right,
    .split-grid, .split-col-main, .split-col-side,
    .util-col-left, .util-col-right {
      display: block;
      width: 100%;
      text-align: left;
      padding-left: 0;
      padding-right: 0;
    }
    .topbar-right, .explorer-head-right {
      margin-top: 10px;
    }
    .stat-chip {
      margin-left: 0;
      margin-right: 6px;
    }
    .player-head-right {
      margin-top: 8px;
    }
    .split-col-main, .util-col-left {
      margin-bottom: 12px;
    }
    .act-cell {
      white-space: normal;
      text-align: left;
    }
    .data-table th.act-cell {
      text-align: left;
    }
    .tele-box {
      width: 48.5%;
    }
    .grid-card {
      width: 48.2%;
    }
    .sub-sz-sm { font-size: 12px; }
    .sub-sz-md { font-size: 15px; }
    .sub-sz-lg { font-size: 19px; }
  }
  @media (max-width: 480px) {
    .tele-box {
      width: 98.8%;
    }
    .grid-card {
      width: 98.5%;
    }
  }
</style>
</head>
<body>
  <div class="topbar">
    <div class="topbar-inner">
      <div class="topbar-table">
        <div class="topbar-left">
          <div class="brand-lockup">
            <span class="brand-logo" aria-hidden="true">
              <svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                <rect x="2" y="4" width="20" height="16" rx="3" stroke="#38bdf8" stroke-width="2" fill="#102033"/>
                <path d="M2 9H22" stroke="#38bdf8" stroke-width="1.8"/>
                <circle cx="6.5" cy="6.5" r="1.1" fill="#22c55e"/>
                <circle cx="10.2" cy="6.5" r="1.1" fill="#38bdf8"/>
                <path d="M7 14H17M7 17H13" stroke="#bae6fd" stroke-width="1.8" stroke-linecap="round"/>
              </svg>
            </span>
            <span class="brand-text-group">
              <span class="brand-title">LAN FileBox</span>
              <span class="brand-credit">Created by diansybextech</span>
              <span class="brand-sub" id="hostLocationLabel">Folder: $safePath</span>
            </span>
          </div>
        </div>
        <div class="topbar-right">
          <div class="stats-row">
            <span class="stat-chip" id="batteryChip">Battery: ${escapeHtml(batteryLabel)}</span>
            <span class="stat-chip" id="ramHeaderChip">RAM: --</span>
            <span class="stat-chip" id="wifiHeaderChip">Wi-Fi: --</span>
            <span class="stat-chip" id="storageChip">
              Storage: ${escapeHtml(usedText)} / ${escapeHtml(totalText)} (${escapeHtml(freeText)} free)
              <span class="bar-track"><span class="bar-fill" id="storageBarFill" style="width:${clampedPct}%;"></span></span>
            </span>
            <button type="button" class="btn btn-sm btn-slate" id="telemetryToggleBtn">Telemetry</button>
            <button type="button" class="btn btn-sm btn-slate" id="refreshStatsBtn">Refresh Stats</button>
          </div>
        </div>
      </div>
    </div>
  </div>

  <div class="wrap">
    <!-- Expandable Host System Telemetry & Live Request Log -->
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

    <!-- Host Device Audio Remote (Home Screen Play Music, Shuffle, Repeat & Queue) -->
    <div class="player-card" id="hostAudioCard">
      <div class="player-head-table">
        <div class="player-head-left">
          <span class="card-title">Host Audio Player</span>
          <span class="player-badge" id="audioStateBadge">IDLE</span>
          <span class="section-hint" id="audioQueueLabel"></span>
        </div>
        <div class="player-head-right">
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
      </div>

      <div class="queue-drawer" id="audioQueueDrawer">
        <div class="queue-empty">Loading queue...</div>
      </div>
    </div>

    <!-- Host Utilities, Volumes, Ringer, Alert & Camera Snapshot Deck -->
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
              <button type="button" class="btn btn-sm btn-slate" id="screenAwakeBtn">Screen Awake: OFF</button>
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
              <div class="util-note" id="ringerNoteLabel">Adjust individual audio streams or host ringer mode.</div>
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
          </div>

          <div class="util-col-right">
            <div class="util-well">
              <div class="util-label">Shared Wi-Fi Clipboard Sync</div>
              <textarea id="clipboardInput" class="txt-input" rows="2" placeholder="Paste or pull clipboard text between iPad and host..."></textarea>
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

    <!-- Navigation & Upload Control Split -->
    <div class="split-grid">
      <div class="split-col-main">
        <div class="card">
          <div class="section-head">
            <span class="card-title">Browse, Create &amp; Search</span>
            <span class="section-hint">Navigate folders, create directories, or search</span>
          </div>
          <div class="crumbs" id="breadcrumbBar"></div>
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
          <table class="form-table">
            <tr>
              <td>
                <input type="text" id="newFolderInput" class="txt-input" placeholder="New folder name in current directory...">
              </td>
              <td class="act-cell" style="padding-left:6px;">
                <button type="button" class="btn btn-green" id="newFolderBtn">New Folder</button>
              </td>
            </tr>
          </table>
        </div>
      </div>

      <div class="split-col-side">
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

    <!-- Files & Folders Table + Grid Gallery -->
    <div class="card table-card">
      <div class="explorer-head">
        <div class="explorer-head-table">
          <div class="explorer-head-left">
            <span class="card-title">Files &amp; Folders</span>
            <span class="count-pill" id="itemCountBadge">0 items</span>
            <span class="section-hint">Tap folder to open &bull; Tap audio to play on host</span>
          </div>
          <div class="explorer-head-right">
            <button type="button" class="btn btn-sm btn-active" id="viewListBtn">List</button>
            <button type="button" class="btn btn-sm btn-slate" id="viewGridBtn">Grid</button>
            <a class="btn btn-sm btn-slate" id="downloadCurrentZipBtn" href="/download-zip?path=%2F">Download Folder ZIP</a>
          </div>
        </div>
      </div>
      <div class="table-scroll" id="fileTableWrap">
        <table class="data-table">
          <thead>
            <tr>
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

    <div class="footer-brand">LAN FileBox &bull; Created by diansybextech</div>
  </div>

  <!-- Viewer Modal (Video with Subtitles & Maximize, Image, Text/PDF) with Download & Delete -->
  <div class="modal-bg" id="viewerModal">
    <div class="modal-panel" id="viewerModalPanel">
      <div class="modal-top">
        <div class="modal-title" id="viewerTitle">Viewer</div>
        <div class="modal-toolbar">
          <button type="button" class="btn btn-sm btn-slate" id="addSubtitleBtn" style="display:none;">Add Subtitle</button>
          <button type="button" class="btn btn-sm btn-slate" id="viewerMaxBtn" style="display:none;">Maximize</button>
          <button type="button" class="btn btn-sm btn-slate" id="toggleZoomBtn" style="display:none;">Toggle Fit / Full</button>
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
<script>
(function() {
  /* Strict ES5 only: var, function(){}, XMLHttpRequest */
  var currentPath = "$safePath";
  var currentQuery = "";
  var activeViewerPath = "";
  var activeViewerName = "";
  var queueDrawerOpen = false;
  var lastRenderedTrackPath = "";
  var snapFlashOn = false;
  var lastSnapPath = "";
  var lastSnapName = "";
  var hostToolsOpen = true;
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
    el("statusLine").innerHTML = escapeHtml(msg || "Ready.");
  }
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
    if (ext === "mp4" || ext === "m4v" || ext === "mov" || ext === "mkv" || ext === "webm" || ext === "3gp") {
      return "video";
    }
    if (ext === "mp3" || ext === "m4a" || ext === "aac" || ext === "wav" ||
        ext === "ogg" || ext === "flac" || ext === "opus") {
      return "audio";
    }
    if (ext === "jpg" || ext === "jpeg" || ext === "png" || ext === "gif" || ext === "bmp" || ext === "webp") {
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
  function thumbUrl(filePath) {
    return "/thumb?path=" + encodeURIComponent(filePath);
  }
  function streamUrl(filePath) {
    return "/stream?path=" + encodeURIComponent(filePath);
  }
  function previewUrl(filePath) {
    return "/preview?path=" + encodeURIComponent(filePath);
  }
  function downloadUrl(filePath) {
    return "/download?path=" + encodeURIComponent(filePath);
  }
  function zipUrl(dirPath) {
    return "/download-zip?path=" + encodeURIComponent(dirPath);
  }
  function bindThumbImages(container) {
    if (!container) { return; }
    var imgs = container.getElementsByTagName("img");
    var i;
    function wireOne(imgEl) {
      imgEl.onload = function() {
        imgEl.style.display = "block";
        if (imgEl.previousSibling && imgEl.previousSibling.style) {
          imgEl.previousSibling.style.display = "none";
        }
      };
      imgEl.onerror = function() {
        imgEl.style.display = "none";
        if (imgEl.previousSibling && imgEl.previousSibling.style) {
          imgEl.previousSibling.style.display = "block";
        }
      };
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
    var html = '<a href="#" class="crumb-link" data-nav="/">Root</a>';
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
    el("hostLocationLabel").innerHTML = "Folder: " + escapeHtml(clean);
    el("downloadCurrentZipBtn").setAttribute("href", zipUrl(clean));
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
  }
  function renderListItems(items) {
    var tbody = el("fileListBody");
    var html = "";
    var i, item, name, itemPath, isDir, sizeLabel, modLabel, kind, showThumb, openLabel, actions, thumbCell;
    if (currentPath && currentPath !== "/" && !currentQuery) {
      var slashIdx = currentPath.lastIndexOf("/");
      var parentPath = slashIdx > 0 ? currentPath.substring(0, slashIdx) : "/";
      html += '<tr>';
      html += '<td><div class="name-cell-wrap"><div class="name-thumb-cell"><div class="thumb-box-sm"><span class="thumb-svg-sm">' + getFileSvgHtml("up", 22) + '</span></div></div><div class="name-text-cell"><a href="#" class="dir-link" data-nav="' + escapeHtml(parentPath) + '">.. (Parent Folder)</a></div></div></td>';
      html += '<td class="meta-cell">-</td>';
      html += '<td class="meta-cell">-</td>';
      html += '<td class="act-cell">-</td>';
      html += '</tr>';
    }
    if (!items || items.length === 0) {
      html += '<tr><td colspan="4" class="empty-cell">No files or folders found in this view.</td></tr>';
      tbody.innerHTML = html;
      return;
    }
    for (i = 0; i < items.length; i++) {
      item = items[i];
      name = item.name || "";
      itemPath = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + name);
      isDir = !!item.isDirectory;
      sizeLabel = isDir ? "Folder" : formatBytes(item.size);
      modLabel = item.modified || "-";
      kind = isDir ? "folder" : getMediaKind(name, item.kind);
      showThumb = !isDir && (item.hasThumb || kind === "image" || kind === "video" || kind === "audio");
      thumbCell = '<div class="thumb-box-sm"><span class="thumb-svg-sm">' + getFileSvgHtml(kind, 22) + '</span>';
      if (showThumb) {
        thumbCell += '<img class="thumb-img-sm" src="' + escapeHtml(thumbUrl(itemPath)) + '" alt="">';
      }
      thumbCell += '</div>';
      actions = "";
      if (isDir) {
        actions += '<a class="btn btn-sm btn-slate" href="' + escapeHtml(zipUrl(itemPath)) + '">ZIP</a>';
      } else {
        if (kind === "audio") {
          actions += '<button type="button" class="btn btn-sm btn-green" data-host-play="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Play on Host</button>';
        } else if (kind === "video" || kind === "image" || kind === "pdf" || kind === "text") {
          openLabel = (kind === "video") ? "Play" : "View";
          actions += '<button type="button" class="btn btn-sm btn-green" data-open="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">' + openLabel + '</button>';
        }
        actions += '<a class="btn btn-sm" href="' + escapeHtml(downloadUrl(itemPath)) + '">Download</a>';
      }
      actions += '<button type="button" class="btn btn-sm btn-slate" data-rename="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Rename</button>';
      actions += '<button type="button" class="btn btn-sm btn-red" data-del="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Delete</button>';
      html += '<tr>';
      if (isDir) {
        html += '<td><div class="name-cell-wrap"><div class="name-thumb-cell">' + thumbCell + '</div><div class="name-text-cell"><a href="#" class="dir-link" data-nav="' + escapeHtml(itemPath) + '">' + escapeHtml(name) + '</a></div></div></td>';
      } else {
        html += '<td><div class="name-cell-wrap"><div class="name-thumb-cell">' + thumbCell + '</div><div class="name-text-cell"><span class="file-name-text">' + escapeHtml(name) + '</span></div></div></td>';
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
    var i, item, name, itemPath, isDir, sizeLabel, kind, showThumb, openLabel, actions, mediaAttr, mediaInner, titleHtml;
    if (currentPath && currentPath !== "/" && !currentQuery) {
      var slashIdx = currentPath.lastIndexOf("/");
      var parentPath = slashIdx > 0 ? currentPath.substring(0, slashIdx) : "/";
      html += '<div class="grid-card">';
      html += '<div class="grid-media" data-nav="' + escapeHtml(parentPath) + '"><span class="grid-svg-box">' + getFileSvgHtml("up", 52) + '</span><span class="grid-kind-tag">UP</span></div>';
      html += '<div class="grid-body"><div class="grid-title"><a href="#" data-nav="' + escapeHtml(parentPath) + '">.. (Parent Folder)</a></div><div class="grid-meta">Go Back</div></div>';
      html += '</div>';
    }
    if (!items || items.length === 0) {
      html += '<div class="empty-cell">No files or folders found in this view.</div>';
      grid.innerHTML = html;
      return;
    }
    for (i = 0; i < items.length; i++) {
      item = items[i];
      name = item.name || "";
      itemPath = item.path || ((currentPath === "/" ? "" : currentPath) + "/" + name);
      isDir = !!item.isDirectory;
      sizeLabel = isDir ? "Folder" : formatBytes(item.size);
      kind = isDir ? "folder" : getMediaKind(name, item.kind);
      showThumb = !isDir && (item.hasThumb || kind === "image" || kind === "video" || kind === "audio");
      mediaAttr = "";
      if (isDir) {
        mediaAttr = ' data-nav="' + escapeHtml(itemPath) + '"';
      } else if (kind === "audio") {
        mediaAttr = ' data-host-play="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '"';
      } else if (kind === "video" || kind === "image" || kind === "pdf" || kind === "text") {
        mediaAttr = ' data-open="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '"';
      }
      mediaInner = '<span class="grid-svg-box">' + getFileSvgHtml(kind, 52) + '</span>';
      if (showThumb) {
        mediaInner += '<img class="grid-thumb-img" src="' + escapeHtml(thumbUrl(itemPath)) + '" alt="">';
      }
      mediaInner += '<span class="grid-kind-tag">' + getKindTagText(kind, isDir) + '</span>';
      actions = "";
      if (isDir) {
        actions += '<a class="btn btn-sm btn-slate" href="' + escapeHtml(zipUrl(itemPath)) + '">ZIP</a>';
        titleHtml = '<a href="#" data-nav="' + escapeHtml(itemPath) + '">' + escapeHtml(name) + '</a>';
      } else {
        if (kind === "audio") {
          actions += '<button type="button" class="btn btn-sm btn-green" data-host-play="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Play</button>';
        } else if (kind === "video" || kind === "image" || kind === "pdf" || kind === "text") {
          openLabel = (kind === "video") ? "Play" : "View";
          actions += '<button type="button" class="btn btn-sm btn-green" data-open="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">' + openLabel + '</button>';
        }
        actions += '<a class="btn btn-sm" href="' + escapeHtml(downloadUrl(itemPath)) + '">DL</a>';
        titleHtml = escapeHtml(name);
      }
      actions += '<button type="button" class="btn btn-sm btn-slate" data-rename="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Ren</button>';
      actions += '<button type="button" class="btn btn-sm btn-red" data-del="1" data-path="' + escapeHtml(itemPath) + '" data-name="' + escapeHtml(name) + '">Del</button>';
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
    try {
      if (respText) {
        var parsed = JSON.parse(respText);
        if (parsed && parsed.error) {
          return parsed.error;
        }
      }
    } catch (e) {}
    return fallback;
  }
  function loadDirectory(path, query) {
    currentPath = path || "/";
    currentQuery = query || "";
    renderBreadcrumbs(currentPath);
    var url = "/api/list?path=" + encodeURIComponent(currentPath);
    if (currentQuery) {
      url += "&q=" + encodeURIComponent(currentQuery);
    }
    xhrRequest("GET", url, null, null, function(text) {
      try {
        var parsed = JSON.parse(text);
        if (parsed.path) {
          currentPath = parsed.path;
          renderBreadcrumbs(currentPath);
        }
        renderRows(parsed.items || []);
      } catch (e) {
        setStatus("Error reading directory list.");
      }
    }, function(code, respText) {
      setStatus(extractErrorText(respText, "Directory load failed (HTTP " + code + ")."));
    });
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
    xhrRequest("GET", "/api/stats", null, null, function(text) {
      try {
        var s = JSON.parse(text);
        var bat = (s.batteryPercent !== undefined && s.batteryPercent >= 0) ? (s.batteryPercent + "%") : "N/A";
        var chg = s.isCharging ? " (Charging)" : "";
        el("batteryChip").innerHTML = "Battery: " + escapeHtml(bat + chg);
        var pct = s.usedPercent !== undefined ? s.usedPercent : 0;
        if (pct < 0) { pct = 0; }
        if (pct > 100) { pct = 100; }
        el("storageChip").innerHTML =
          "Storage: " + escapeHtml(formatBytes(s.usedBytes) + " / " + formatBytes(s.totalBytes) + " (" + formatBytes(s.freeBytes) + " free)") +
          '<span class="bar-track"><span class="bar-fill" style="width:' + pct + '%;"></span></span>';
        if (s.ramTotalBytes) {
          el("ramHeaderChip").innerHTML = "RAM: " + escapeHtml((s.ramUsedPercent || 0) + "%");
          el("teleRamVal").innerHTML = escapeHtml(formatBytes(s.ramUsedBytes) + " / " + formatBytes(s.ramTotalBytes));
          el("teleRamSub").innerHTML = escapeHtml((s.ramUsedPercent || 0) + "% used • " + formatBytes(s.ramAvailBytes) + " free");
          el("ramBarFill").style.width = (s.ramUsedPercent || 0) + "%";
        }
        el("wifiHeaderChip").innerHTML = s.wifiConnected ? ("Wi-Fi: " + (s.wifiLinkMbps ? (s.wifiLinkMbps + " Mbps") : "OK")) : "Wi-Fi: Off";
        var tempLabel = (s.batteryTempC && s.batteryTempC > 0) ? (Number(s.batteryTempC).toFixed(1) + " C") : "-- C";
        var voltLabel = (s.batteryVoltageMv && s.batteryVoltageMv > 0) ? ((s.batteryVoltageMv / 1000).toFixed(2) + "V") : "-- V";
        el("teleBatVal").innerHTML = escapeHtml(bat + chg);
        el("teleBatSub").innerHTML = escapeHtml(tempLabel + " • " + voltLabel + " • " + (s.batteryHealth || "Normal"));
        var therm = (s.thermalStatus || "Nominal").toUpperCase();
        var tBadge = el("thermalBadge");
        tBadge.innerHTML = escapeHtml(therm);
        tBadge.className = (therm === "HOT" || therm === "CRITICAL" || therm === "EMERGENCY") ? "player-badge alerting" : ((therm === "MODERATE" || therm === "WARM") ? "player-badge paused" : "player-badge playing");
        el("teleWifiVal").innerHTML = escapeHtml(s.wifiConnected ? ((s.wifiSignalDbm > -120 ? (s.wifiSignalDbm + " dBm") : "Connected")) : "Offline") + '<span class="wifi-bars">' + renderWifiBarsHtml(s.wifiSignalLevel || 0) + '</span>';
        el("teleWifiSub").innerHTML = escapeHtml((s.wifiSummary || "Wi-Fi") + " • Device Up: " + (s.deviceUptimeLabel || "--"));
        el("serverUptimeHint").innerHTML = "Server uptime: " + escapeHtml(s.serverUptimeLabel || "--");
        el("thumbCacheHint").innerHTML = "Thumb cache: " + escapeHtml((s.thumbCacheFiles || 0) + " items (" + formatBytes(s.thumbCacheBytes || 0) + ")");
        el("teleTrafficVal").innerHTML = escapeHtml(formatBytes(s.bytesServed || 0));
        el("teleTrafficSub").innerHTML = escapeHtml((s.requestsHandled || 0) + " requests served");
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
    var body = "path=" + encodeURIComponent(currentPath) + "&name=" + encodeURIComponent(folderName);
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
    var body = "path=" + encodeURIComponent(filePath) + "&newName=" + encodeURIComponent(nextName);
    xhrRequest("POST", "/api/rename", body, "application/x-www-form-urlencoded", function() {
      setStatus('Renamed "' + oldName + '" to "' + nextName + '".');
      loadDirectory(currentPath, currentQuery);
    }, function(code, respText) {
      setStatus(extractErrorText(respText, "Rename failed (HTTP " + code + ")."));
    });
  }
  function stopMediaPlayback() {
    var stage = el("viewerStage");
    var videos = stage.getElementsByTagName("video");
    var audios = stage.getElementsByTagName("audio");
    var i;
    for (i = 0; i < videos.length; i++) {
      try {
        videos[i].pause();
        videos[i].src = "";
      } catch (e) {}
    }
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
    var st = s.state || "stopped";
    var badge = el("audioStateBadge");
    if (st === "playing") {
      badge.className = "player-badge playing";
      badge.innerHTML = "PLAYING";
      el("audioToggleBtn").innerHTML = "Pause";
    } else if (st === "paused") {
      badge.className = "player-badge paused";
      badge.innerHTML = "PAUSED";
      el("audioToggleBtn").innerHTML = "Play";
    } else {
      badge.className = "player-badge";
      badge.innerHTML = "IDLE";
      el("audioToggleBtn").innerHTML = "Play";
    }
    var track = s.trackName ? s.trackName : "No audio playing on host device";
    el("audioTrackName").innerHTML = escapeHtml(track);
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
    } else if (h.torchOn) {
      torchBtn.innerHTML = "Flashlight: ON";
      torchBtn.className = "btn btn-sm btn-amber";
    } else {
      torchBtn.innerHTML = "Flashlight: OFF";
      torchBtn.className = "btn btn-sm btn-slate";
    }
    var ringBtn = el("ringBtn");
    if (h.ringing) {
      ringBtn.innerHTML = "Stop Ring";
      ringBtn.className = "btn btn-sm btn-red";
    } else {
      ringBtn.innerHTML = "Ring Host";
      ringBtn.className = "btn btn-sm btn-amber";
    }
    if (h.clipboardNote) {
      el("clipboardNoteLabel").innerHTML = escapeHtml(h.clipboardNote);
    }
    var scrBtn = el("screenAwakeBtn");
    if (scrBtn) {
      scrBtn.innerHTML = h.keepScreenAwake ? "Screen Awake: ON" : "Screen Awake: OFF";
      scrBtn.className = h.keepScreenAwake ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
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
    xhrRequest("GET", "/api/subtitles?path=" + encodeURIComponent(videoPath), null, null, function(text) {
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

  function wireVideoSubtitleEvents() {
    var vid = el("activeVideoEl");
    if (vid) {
      vid.ontimeupdate = updateSubtitleOverlay;
      vid.onseeked = updateSubtitleOverlay;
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
    var body = "path=" + encodeURIComponent(filePath) + "&dir=" + encodeURIComponent(currentPath);
    sendAudioCommand("play", body, "Playing on host");
  }
  function openViewer(filePath, fileName) {
    var kind = getMediaKind(fileName);
    if (kind === "audio") {
      playHostTrack(filePath, fileName);
      return;
    }
    var stage = el("viewerStage");
    var zoomBtn = el("toggleZoomBtn");
    var addSubBtn = el("addSubtitleBtn");
    var maxBtn = el("viewerMaxBtn");
    activeViewerPath = filePath;
    activeViewerName = fileName;
    stopMediaPlayback();
    resetSubtitleState();
    viewerMaximized = false;
    applyViewerMaximizeState();
    zoomBtn.style.display = "none";
    addSubBtn.style.display = "none";
    maxBtn.style.display = "none";
    el("viewerTitle").innerHTML = escapeHtml(fileName);
    el("viewerDownloadBtn").setAttribute("href", downloadUrl(filePath));
    if (kind === "video") {
      addSubBtn.style.display = "inline-block";
      maxBtn.style.display = "inline-block";
      stage.innerHTML =
        '<div class="now-playing">Streaming Video: ' + escapeHtml(fileName) + '</div>' +
        '<div class="video-stage-wrap">' +
          '<video id="activeVideoEl" class="viewer-video" controls="controls" playsinline="playsinline" webkit-playsinline="webkit-playsinline" preload="metadata" src="' + escapeHtml(streamUrl(filePath)) + '"></video>' +
          '<div class="sub-overlay" id="subOverlay"><span class="sub-cue-pill sub-sz-' + subSize + '" id="subCueText"></span></div>' +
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
      if (vid && vid.play) {
        try { vid.play(); } catch (e) {}
      }
    } else if (kind === "image") {
      zoomBtn.style.display = "inline-block";
      zoomBtn.innerHTML = "Full Size";
      stage.innerHTML = '<img id="activeImgEl" class="viewer-img" src="' + escapeHtml(previewUrl(filePath)) + '" alt="' + escapeHtml(fileName) + '">';
    } else if (kind === "pdf") {
      stage.innerHTML = '<iframe class="viewer-frame" src="' + escapeHtml(previewUrl(filePath)) + '"></iframe>';
    } else {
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
    stopMediaPlayback();
    resetSubtitleState();
    viewerMaximized = false;
    applyViewerMaximizeState();
    el("addSubtitleBtn").style.display = "none";
    el("viewerMaxBtn").style.display = "none";
    activeViewerPath = "";
    activeViewerName = "";
    el("viewerModal").style.display = "none";
    el("viewerStage").innerHTML = "";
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
    var body = "path=" + encodeURIComponent(filePath);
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
  function handleUpload(evt) {
    if (evt && evt.preventDefault) {
      evt.preventDefault();
    }
    var fileInput = el("fileInput");
    if (!fileInput.files || fileInput.files.length === 0) {
      setStatus("Select one or more files first.");
      return false;
    }
    var formData = new FormData();
    formData.append("path", currentPath);
    var i;
    for (i = 0; i < fileInput.files.length; i++) {
      formData.append("file", fileInput.files[i]);
    }
    var uploadUrl = "/api/upload?path=" + encodeURIComponent(currentPath);
    var xhr = new XMLHttpRequest();
    xhr.open("POST", uploadUrl, true);
    el("uploadProgBox").style.display = "block";
    el("uploadProgFill").style.width = "0%";
    setStatus("Uploading...");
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
          fileInput.value = "";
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
    el("telemetryToggleBtn").className = telemetryOpen ? "btn btn-sm btn-active" : "btn btn-sm btn-slate";
    if (telemetryOpen) {
      refreshStats();
    }
  };
  el("screenAwakeBtn").onclick = function() {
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
    loadDirectory(currentPath, "");
  };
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
  el("uploadForm").onsubmit = handleUpload;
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
      if (node.getAttribute) {
        var subPath = node.getAttribute("data-sub-path");
        if (subPath) {
          var subName = node.getAttribute("data-sub-name") || subPath;
          loadHostSubtitleFile(subPath, subName);
          subPickerOpen = false;
          el("subtitlePickerBox").style.display = "none";
          el("addSubtitleBtn").className = "btn btn-sm btn-slate";
          return;
        }
        var navTarget = node.getAttribute("data-nav");
        if (navTarget) {
          if (e.preventDefault) { e.preventDefault(); }
          loadDirectory(navTarget, "");
          return;
        }
        var qIdx = node.getAttribute("data-queue-idx");
        if (qIdx !== null && qIdx !== undefined && qIdx !== "") {
          sendAudioCommand("select", "index=" + encodeURIComponent(qIdx), "Switched track");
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
        if (node.getAttribute("data-rename") === "1") {
          performRename(node.getAttribute("data-path"), node.getAttribute("data-name"));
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
  renderBreadcrumbs(currentPath);
  if (initialItems && initialItems.length > 0) {
    renderRows(initialItems);
  } else {
    loadDirectory(currentPath, "");
  }
  refreshStats();
  pollAudioStatus();
  pollHostStatus();
  window.setInterval(pollAudioStatus, 1500);
  window.setInterval(pollHostStatus, 3000);
  window.setInterval(refreshStats, 5000);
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
