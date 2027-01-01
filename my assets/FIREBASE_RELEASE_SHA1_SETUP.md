# Adding Your Release Keystore SHA-1 to Firebase

Follow these steps so **Google Sign-In** (and App Check / Play Integrity) works in your GitHub Actions **Release APK** builds.

- **Firebase Project ID:** `gen-lang-client-0209710317`
- **Android Package Name:** `com.aistudio.lanfilebox.k7m4xp`
- **Debug SHA-1 (already registered):** `17:5B:69:B2:00:64:F1:B6:9C:A9:9C:50:8E:29:18:26:A5:F7:86:ED`

---

## 1. Get your release SHA-1 (and SHA-256)

Use whichever option is easiest:

### Option A — From GitHub Actions log (no keystore password needed)
1. Open your repository on GitHub → **Actions**.
2. Open your latest **Build Release APK** run.
3. Expand the **Verify release APK signature & native packaging** step.
4. Copy the **SHA-1** (and **SHA-256**) digest printed by `apksigner verify --verbose --print-certs`.

### Option B — From your local release APK
```bash
apksigner verify --print-certs app-release.apk
```

### Option C — From your `.jks` keystore file
```bash
keytool -list -v -keystore my-upload-key.jks -alias upload
```

---

## 2. Add the fingerprint in Firebase Console

1. Open [Firebase Console](https://console.firebase.google.com/) and select project **`gen-lang-client-0209710317`**.
2. Click the **gear icon** (top-left) → **Project settings** → **General** tab.
3. Scroll down to **Your apps** and select **`com.aistudio.lanfilebox.k7m4xp`**.
4. Under **SHA certificate fingerprints**, click **Add fingerprint**.
5. Paste the release **SHA-1** and click **Save**.
6. Repeat to add the release **SHA-256** as well (recommended for App Check, Passkeys, and Play Integrity).

---

## 3. Refresh `app/google-services.json` and rebuild

1. On the same Firebase **Project settings** page, click **Download `google-services.json`**.
2. Replace `app/google-services.json` in your repository with the freshly downloaded file.
3. Delete the temporary `my assets` folder once you've downloaded what you need.
4. Re-run **Build Release APK** on GitHub Actions.

---

## Optional: Google Play App Signing

If you later publish via Google Play with **Play App Signing** enabled, also copy the **App signing key certificate** SHA-1 (and SHA-256) from **Play Console → App integrity** and add them to the same Firebase app entry.

## Note on GitHub Release Builds

If **Build Release APK** fails before lint, double-check:
- Required GitHub Actions secrets exist under **Settings → Secrets and variables → Actions**:
  - `RELEASE_KEYSTORE_BASE64`
  - `RELEASE_STORE_PASSWORD`
  - `RELEASE_KEY_PASSWORD`
- `require_runtime` defaults to `true`, so a published `wa-runtime-*` GitHub Release with `intlMode=full-icu` must exist (or pass `require_runtime=false` when dispatching the workflow).
