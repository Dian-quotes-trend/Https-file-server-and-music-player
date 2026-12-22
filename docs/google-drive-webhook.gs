/**
 * Google Apps Script Web App webhook for LAN FileBox (Dian Sybex Tech).
 *
 * Stores opt-in anonymous device usage summaries and user-submitted bug reports
 * inside your own Google Drive folder — without putting any personal Drive
 * credentials or tokens inside the Android APK.
 *
 * Folder structure created automatically:
 *   LAN FileBox Telemetry & Reports/
 *     ├── LAN FileBox Analytics        (Google Sheet: "Telemetry" + "Bug Reports" tabs)
 *     └── Bug Reports/                 (Individual timestamped .txt report files)
 */

var CONFIG = {
  // Leave empty to auto-create/reuse a folder by name in My Drive,
  // OR paste a specific Google Drive folder ID here.
  FOLDER_ID: "",
  FOLDER_NAME: "LAN FileBox Telemetry & Reports",
  BUG_SUBFOLDER_NAME: "Bug Reports",
  SHEET_NAME: "LAN FileBox Analytics",
  MAX_PAYLOAD_BYTES: 32768
};

function doGet() {
  return jsonResponse({
    ok: true,
    service: "LAN FileBox Drive Webhook",
    developer: "Dian Sybex Tech",
    timestamp: new Date().toISOString()
  });
}

function doPost(e) {
  var lock = LockService.getScriptLock();
  try {
    lock.waitLock(10000);
  } catch (err) {
    return jsonResponse({ ok: false, error: "Server busy; retry shortly." });
  }

  try {
    var raw = (e && e.postData && e.postData.contents) ? String(e.postData.contents) : "";
    if (!raw) {
      return jsonResponse({ ok: false, error: "Empty request body." });
    }
    if (raw.length > CONFIG.MAX_PAYLOAD_BYTES) {
      return jsonResponse({ ok: false, error: "Payload too large." });
    }

    var payload = JSON.parse(raw);
    var type = String(payload.type || "").trim();
    var storage = ensureStorage_();

    if (type === "telemetry") {
      upsertTelemetryRow_(storage.telemetrySheet, payload);
      return jsonResponse({ ok: true, type: "telemetry" });
    }

    if (type === "bug_report") {
      var fileInfo = saveBugReportFile_(storage.bugFolder, payload);
      appendBugReportRow_(storage.bugSheet, payload, fileInfo.url);
      return jsonResponse({
        ok: true,
        type: "bug_report",
        reportId: String(payload.reportId || ""),
        fileUrl: fileInfo.url
      });
    }

    return jsonResponse({ ok: false, error: "Unknown payload type." });
  } catch (err) {
    return jsonResponse({
      ok: false,
      error: String(err && err.message ? err.message : err)
    });
  } finally {
    try { lock.releaseLock(); } catch (_) {}
  }
}

/**
 * Optional: run this manually once from the Apps Script editor
 * to pre-create the Drive folder and Google Sheet and grant permissions.
 */
function setupStorage() {
  var storage = ensureStorage_();
  Logger.log("Root folder: " + storage.rootFolder.getName() + " (" + storage.rootFolder.getUrl() + ")");
  Logger.log("Bug folder: " + storage.bugFolder.getName() + " (" + storage.bugFolder.getUrl() + ")");
  Logger.log("Sheet: " + storage.spreadsheet.getName() + " (" + storage.spreadsheet.getUrl() + ")");
}

function ensureStorage_() {
  var rootFolder;
  if (CONFIG.FOLDER_ID && CONFIG.FOLDER_ID.trim() !== "") {
    rootFolder = DriveApp.getFolderById(CONFIG.FOLDER_ID.trim());
  } else {
    var existing = DriveApp.getFoldersByName(CONFIG.FOLDER_NAME);
    rootFolder = existing.hasNext() ? existing.next() : DriveApp.createFolder(CONFIG.FOLDER_NAME);
  }

  var bugIter = rootFolder.getFoldersByName(CONFIG.BUG_SUBFOLDER_NAME);
  var bugFolder = bugIter.hasNext() ? bugIter.next() : rootFolder.createFolder(CONFIG.BUG_SUBFOLDER_NAME);

  var sheetIter = rootFolder.getFilesByName(CONFIG.SHEET_NAME);
  var spreadsheet;
  if (sheetIter.hasNext()) {
    spreadsheet = SpreadsheetApp.openById(sheetIter.next().getId());
  } else {
    spreadsheet = SpreadsheetApp.create(CONFIG.SHEET_NAME);
    var file = DriveApp.getFileById(spreadsheet.getId());
    rootFolder.addFile(file);
    try {
      DriveApp.getRootFolder().removeFile(file);
    } catch (_) {}
  }

  var telemetrySheet = ensureSheetWithHeader_(spreadsheet, "Telemetry", [
    "Install ID",
    "Device Name",
    "Manufacturer",
    "Country",
    "Locale",
    "Timezone",
    "App Version",
    "Android Version",
    "Total Opens",
    "Opens (7d)",
    "Active Days (7d)",
    "Server Starts",
    "Last Active",
    "Last Synced"
  ]);

  var bugSheet = ensureSheetWithHeader_(spreadsheet, "Bug Reports", [
    "Timestamp",
    "Report ID",
    "Category",
    "Source",
    "Device",
    "Country",
    "App Version",
    "Description",
    "File Link",
    "Install ID"
  ]);

  // Remove default empty "Sheet1" if created automatically.
  var defaultSheet = spreadsheet.getSheetByName("Sheet1");
  if (defaultSheet && spreadsheet.getSheets().length > 1) {
    spreadsheet.deleteSheet(defaultSheet);
  }

  return {
    rootFolder: rootFolder,
    bugFolder: bugFolder,
    spreadsheet: spreadsheet,
    telemetrySheet: telemetrySheet,
    bugSheet: bugSheet
  };
}

function ensureSheetWithHeader_(spreadsheet, name, headers) {
  var sheet = spreadsheet.getSheetByName(name);
  if (!sheet) {
    sheet = spreadsheet.insertSheet(name);
  }
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(headers);
    sheet.getRange(1, 1, 1, headers.length).setFontWeight("bold");
  }
  return sheet;
}

function upsertTelemetryRow_(sheet, p) {
  var installId = clean_(p.installId, 80);
  if (!installId) {
    throw new Error("Missing installId.");
  }

  var rowValues = [
    installId,
    clean_(p.deviceName || p.deviceModel, 120),
    clean_(p.deviceManufacturer, 80),
    clean_(p.countryName, 80) + " (" + clean_(p.countryCode, 10) + ")",
    clean_(p.locale, 40),
    clean_(p.timezone, 60),
    clean_(p.appVersion, 30) + " (" + clean_(p.versionCode, 20) + ")",
    clean_(p.androidVersion, 30) + " (API " + clean_(p.apiLevel, 10) + ")",
    Number(p.totalOpens || 0),
    Number(p.opensLast7Days || 0),
    Number(p.activeDaysLast7Days || 0),
    Number(p.serverStarts || 0),
    clean_(p.lastActiveDate, 30),
    clean_(p.timestampIso, 40) || new Date().toISOString()
  ];

  var lastRow = sheet.getLastRow();
  if (lastRow > 1) {
    var ids = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
    for (var i = 0; i < ids.length; i++) {
      if (String(ids[i][0]) === installId) {
        sheet.getRange(i + 2, 1, 1, rowValues.length).setValues([rowValues]);
        return;
      }
    }
  }
  sheet.appendRow(rowValues);
}

function saveBugReportFile_(bugFolder, p) {
  var reportId = clean_(p.reportId, 24) || Utilities.getUuid().slice(0, 8);
  var category = clean_(p.category, 60) || "Other";
  var stamp = Utilities.formatDate(new Date(), "UTC", "yyyyMMdd_HHmmss");
  var safeCat = category.replace(/[^a-zA-Z0-9_-]+/g, "_");
  var fileName = "LANFileBox_" + stamp + "_" + safeCat + "_" + reportId + ".txt";

  var lines = [
    "LAN FileBox Bug Report",
    "======================",
    "Report ID: " + reportId,
    "Timestamp: " + (clean_(p.timestampIso, 40) || new Date().toISOString()),
    "Category: " + category,
    "Source: " + clean_(p.source, 30),
    "App Version: " + clean_(p.appVersion, 30) + " (build " + clean_(p.versionCode, 20) + ")",
    "Install ID: " + clean_(p.installId, 80),
    "",
    "Description:",
    clean_(p.description, 2500)
  ];

  var snap = p.deviceSnapshot;
  if (snap && typeof snap === "object") {
    lines.push("");
    lines.push("Device Summary (Non-GPS):");
    lines.push("- Device: " + clean_(snap.deviceName, 120));
    lines.push("- Android: " + clean_(snap.androidVersion, 30) + " (API " + clean_(snap.apiLevel, 10) + ")");
    lines.push("- Country/Locale: " + clean_(snap.countryName, 80) + " (" + clean_(snap.countryCode, 10) + ") / " + clean_(snap.locale, 40));
    lines.push("- Timezone: " + clean_(snap.timezone, 60));
    lines.push("- Total Opens: " + Number(snap.totalOpens || 0) + " (7d: " + Number(snap.opensLast7Days || 0) + ", active days 7d: " + Number(snap.activeDaysLast7Days || 0) + ")");
    lines.push("- Server Starts: " + Number(snap.serverStarts || 0));
  }

  if (p.crashTrace) {
    lines.push("");
    lines.push("Sanitized Crash Trace:");
    lines.push(clean_(p.crashTrace, 3500));
  }

  var file = bugFolder.createFile(fileName, lines.join("\n"), MimeType.PLAIN_TEXT);
  return { name: fileName, url: file.getUrl() };
}

function appendBugReportRow_(sheet, p, fileUrl) {
  var snap = (p.deviceSnapshot && typeof p.deviceSnapshot === "object") ? p.deviceSnapshot : {};
  sheet.appendRow([
    clean_(p.timestampIso, 40) || new Date().toISOString(),
    clean_(p.reportId, 24),
    clean_(p.category, 60),
    clean_(p.source, 30),
    clean_(snap.deviceName, 120),
    snap.countryName ? (clean_(snap.countryName, 80) + " (" + clean_(snap.countryCode, 10) + ")") : "",
    clean_(p.appVersion, 30),
    clean_(p.description, 2000),
    fileUrl,
    clean_(p.installId, 80)
  ]);
}

function clean_(value, maxLen) {
  if (value === null || value === undefined) return "";
  var s = String(value);
  return s.length > maxLen ? s.slice(0, maxLen) : s;
}

function jsonResponse(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
