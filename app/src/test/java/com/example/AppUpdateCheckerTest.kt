package com.example

import com.example.lanfilebox.AppUpdateChecker
import com.example.lanfilebox.AppUpgradeManager
import com.example.lanfilebox.UpgradeCompatibilityStatus
import com.example.lanfilebox.whatsapp.WhatsAppArchiveVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppUpdateCheckerTest {
  private val repo = WhatsAppArchiveVerifier.REPO_SLUG

  @Test
  fun parseLatestAppRelease_skipsRuntimeDraftAndPrerelease_andPicksReleaseApk() {
    val json =
      """
      [
        {
          "tag_name": "wa-runtime-2.0.0",
          "draft": false,
          "prerelease": false,
          "html_url": "https://github.com/$repo/releases/tag/wa-runtime-2.0.0",
          "body": "WhatsApp runtime release",
          "assets": []
        },
        {
          "tag_name": "v5.0",
          "draft": true,
          "prerelease": false,
          "html_url": "https://github.com/$repo/releases/tag/v5.0",
          "body": "Draft release",
          "assets": []
        },
        {
          "tag_name": "v4.9-beta",
          "draft": false,
          "prerelease": true,
          "html_url": "https://github.com/$repo/releases/tag/v4.9-beta",
          "body": "Beta release",
          "assets": []
        },
        {
          "tag_name": "v4.8",
          "draft": false,
          "prerelease": false,
          "published_at": "2027-01-01T12:00:00Z",
          "html_url": "https://github.com/$repo/releases/tag/v4.8",
          "body": "versionCode: 13\nSHA-1: ${AppUpgradeManager.REGISTERED_RELEASE_SHA1}\nBug fixes and faster uploads.",
          "assets": [
            {
              "name": "app-debug.apk",
              "size": 1000000,
              "browser_download_url": "https://github.com/$repo/releases/download/v4.8/app-debug.apk"
            },
            {
              "name": "lan-filebox-release.apk",
              "size": 2500000,
              "browser_download_url": "https://github.com/$repo/releases/download/v4.8/lan-filebox-release.apk"
            }
          ]
        }
      ]
      """.trimIndent()

    val update =
      AppUpdateChecker.parseLatestAppRelease(
        jsonBody = json,
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    assertNotNull(update)
    assertEquals("v4.8", update?.tagName)
    assertEquals("4.8", update?.versionName)
    assertEquals(13, update?.versionCode)
    assertTrue(update?.isDirectApk == true)
    assertTrue(update?.downloadUrl?.endsWith("lan-filebox-release.apk") == true)
    assertEquals(2500000L, update?.apkSizeBytes)
    assertEquals(AppUpgradeManager.REGISTERED_RELEASE_SHA1, update?.signingSha1)
    assertEquals(UpgradeCompatibilityStatus.COMPATIBLE, update?.compatibility?.status)
    assertTrue(update?.releaseNotes?.contains("Bug fixes") == true)
  }

  @Test
  fun parseLatestAppRelease_flagsSignatureMismatchAndRejectsOlderOrUntrustedUrls() {
    val mismatchJson =
      """
      [
        {
          "tag_name": "app-v4.8-code-13",
          "draft": false,
          "prerelease": false,
          "html_url": "https://github.com/$repo/releases/tag/app-v4.8-code-13",
          "body": "SHA-1: ${AppUpgradeManager.REGISTERED_RELEASE_SHA1}",
          "assets": []
        }
      ]
      """.trimIndent()

    val mismatch =
      AppUpdateChecker.parseLatestAppRelease(
        jsonBody = mismatchJson,
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_DEBUG_SHA1,
      )
    assertNotNull(mismatch)
    assertEquals(false, mismatch?.isDirectApk)
    assertEquals(UpgradeCompatibilityStatus.SIGNATURE_MISMATCH, mismatch?.compatibility?.status)
    assertTrue(mismatch?.compatibility?.requiresUninstall == true)

    val olderJson =
      """
      [
        {
          "tag_name": "v4.7",
          "draft": false,
          "prerelease": false,
          "html_url": "https://github.com/$repo/releases/tag/v4.7",
          "body": "versionCode: 12",
          "assets": []
        }
      ]
      """.trimIndent()
    assertNull(
      AppUpdateChecker.parseLatestAppRelease(
        jsonBody = olderJson,
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    )

    val untrustedJson =
      """
      [
        {
          "tag_name": "v9.9",
          "draft": false,
          "prerelease": false,
          "html_url": "https://evil.example.com/fake.apk",
          "body": "versionCode: 99",
          "assets": []
        }
      ]
      """.trimIndent()
    assertNull(
      AppUpdateChecker.parseLatestAppRelease(
        jsonBody = untrustedJson,
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    )
  }

  @Test
  fun helperFunctions_parseSemverVersionCodeAndSha1() {
    assertTrue(AppUpdateChecker.compareSemver("4.7", "4.8") < 0)
    assertTrue(AppUpdateChecker.compareSemver("4.7.1", "4.7.10") < 0)
    assertEquals(0, AppUpdateChecker.compareSemver("4.7", "4.7.0"))
    assertTrue(AppUpdateChecker.compareSemver("5.0", "4.9.9") > 0)

    assertEquals("4.8.2", AppUpdateChecker.extractVersionName("v4.8.2"))
    assertEquals("4.8", AppUpdateChecker.extractVersionName("app-v4.8-code-13"))
    assertEquals(13, AppUpdateChecker.extractVersionCode("app-v4.8-code-13", ""))
    assertEquals(15, AppUpdateChecker.extractVersionCode("v4.9", "Release notes\nVersion Code: 15"))
    assertEquals(
      AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      AppUpdateChecker.extractSha1("SHA-1: 6cd6e69cb8b9aaf9bd08623e870df855242f27ef"),
    )
    assertFalse(AppUpdateChecker.isTrustedAppReleaseUrl("http://github.com/$repo/releases/tag/v4.8"))
  }

  @Test
  fun parseLatestAppRelease_handlesWorkflowZipAssetAndSha256Notes() {
    val shaZip = "a".repeat(64)
    val shaApk = "b".repeat(64)
    val workflowJson =
      """
      [
        {
          "tag_name": "lan-filebox-build-41",
          "draft": false,
          "prerelease": false,
          "published_at": "2027-01-02T09:15:00Z",
          "html_url": "https://github.com/$repo/releases/tag/lan-filebox-build-41",
          "body": "## LAN FileBox v4.9\n\n- **App version:** 4.9\n- **Version code:** 41\n- **Release asset:** LAN-FileBox.zip\n- **ZIP SHA-256:** $shaZip\n- **SHA-256 of APK inside ZIP:** $shaApk\n\nOne-tap verified release update.",
          "assets": [
            {
              "name": "LAN-FileBox.zip",
              "size": 14500000,
              "browser_download_url": "https://github.com/$repo/releases/download/lan-filebox-build-41/LAN-FileBox.zip"
            }
          ]
        }
      ]
      """.trimIndent()

    val update =
      AppUpdateChecker.parseLatestAppRelease(
        jsonBody = workflowJson,
        currentVersionCode = 12,
        currentVersionName = "4.7",
        currentSha1 = AppUpgradeManager.REGISTERED_RELEASE_SHA1,
      )
    assertNotNull(update)
    assertEquals("lan-filebox-build-41", update?.tagName)
    assertEquals("4.9", update?.versionName)
    assertEquals(41, update?.versionCode)
    assertTrue(update?.isDirectApk == true)
    assertTrue(update?.isZipBundle == true)
    assertEquals(shaZip, update?.zipSha256)
    assertEquals(shaApk, update?.apkSha256)
    assertEquals(UpgradeCompatibilityStatus.COMPATIBLE, update?.compatibility?.status)
  }
}
