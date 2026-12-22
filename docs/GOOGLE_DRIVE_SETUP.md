# Connecting LAN FileBox Telemetry & Bug Reports to Your Google Drive

LAN FileBox sends opt-in anonymous device statistics and user-submitted bug reports to a **Google Apps Script Web App** running under your Google account. This keeps your personal Google Drive completely private — no OAuth secrets or tokens are ever bundled into the APK.

## 1. Create the Apps Script Project
1. Go to [script.google.com](https://script.google.com) while signed into your Google account (`kakumba19@gmail.com`).
2. Click **New project** and name it **LAN FileBox Drive Webhook**.
3. Replace the default code in `Code.gs` with the full contents of [`docs/google-drive-webhook.gs`](./google-drive-webhook.gs).
4. *(Optional)* If you want to target a specific existing Google Drive folder, paste its ID into `CONFIG.FOLDER_ID`. Otherwise leave it blank and the script will automatically create **LAN FileBox Telemetry & Reports** in your Drive.

## 2. Initialize Folder & Sheet Permissions
1. In the toolbar, select **`setupStorage`** from the function dropdown and click **Run**.
2. Approve the Google Drive & Google Sheets authorization prompt for your account.
3. Open **My Drive → LAN FileBox Telemetry & Reports** to confirm the **`LAN FileBox Analytics`** Google Sheet (`Telemetry` and `Bug Reports` tabs) and the **`Bug Reports`** subfolder were created.

## 3. Deploy as a Web App
1. Click **Deploy → New deployment**.
2. Choose type: **Web app**.
3. Set:
   - **Execute as:** `Me`
   - **Who has access:** `Anyone`
4. Click **Deploy** and copy the **`https://script.google.com/macros/s/.../exec`** URL.

## 4. Connect the Android Build
Set the public environment variable `REPORT_WEBHOOK_URL` to your deployed Web App URL when building your release APK:

```bash
export REPORT_WEBHOOK_URL="https://script.google.com/macros/s/YOUR_ID/exec"
./gradlew assembleRelease
```

In GitHub Actions or AI Studio, add `REPORT_WEBHOOK_URL` as a repository/environment variable for the build step.

### Privacy Notes
- Telemetry is **strictly opt-in (OFF by default)** in **Settings → About**.
- No GPS/location permission is used — country comes only from the device's language/locale settings.
- Crash traces automatically redact storage paths (`/storage/...`, `/mnt/...`, `/data/user/...`) and sensitive keys (`token`, `pin`, `password`, `secret`, `authorization`, `cookie`).
- If `REPORT_WEBHOOK_URL` is empty or the user is offline, the app reports that status honestly and provides one-tap **Email** and **WhatsApp** fallbacks.
