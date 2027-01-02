package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.StorageVolumeType
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowseFilesTransferProgressTest {

  private lateinit var context: Context
  private lateinit var baseDir: File
  private lateinit var internalRoot: File
  private lateinit var usbRoot: File
  private lateinit var internalVol: StorageVolumeInfo
  private lateinit var usbVol: StorageVolumeInfo

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    baseDir = File(context.cacheDir, "transfer_progress_test_${System.nanoTime()}").apply { mkdirs() }
    internalRoot = File(baseDir, "internal").apply { mkdirs() }
    usbRoot = File(baseDir, "usb").apply { mkdirs() }

    internalVol =
      StorageVolumeInfo(
        id = "internal",
        label = "Internal Storage",
        type = StorageVolumeType.INTERNAL,
        rootDir = internalRoot,
        mountState = "mounted",
        isRemovable = false,
        writable = true,
        totalBytes = 10L * 1024 * 1024,
        freeBytes = 8L * 1024 * 1024,
        usedBytes = 2L * 1024 * 1024,
        usedPercent = 20,
      )
    usbVol =
      StorageVolumeInfo(
        id = "usb-test",
        label = "USB Drive",
        type = StorageVolumeType.USB_OTG,
        rootDir = usbRoot,
        mountState = "mounted",
        isRemovable = true,
        writable = true,
        totalBytes = 10L * 1024 * 1024,
        freeBytes = 8L * 1024 * 1024,
        usedBytes = 2L * 1024 * 1024,
        usedPercent = 20,
      )
  }

  @After
  fun tearDown() {
    baseDir.deleteRecursively()
  }

  @Test
  fun `copy emits percentage current file source and destination paths up to 100 percent`() {
    val srcDir = File(internalRoot, "media").apply { mkdirs() }
    val payload = ByteArray(96 * 1024) { (it % 251).toByte() }
    File(srcDir, "clip.bin").writeBytes(payload)
    val dstDir = File(usbRoot, "backup").apply { mkdirs() }

    val updates = mutableListOf<StorageOperations.TransferProgressUpdate>()
    val result =
      StorageOperations.transferTargetsDetailed(
        sourceRootDir = internalRoot,
        destRootDir = usbRoot,
        resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(internalVol, rel) },
        destDir = dstDir,
        paths = listOf("/media/clip.bin"),
        sourceDriveId = internalVol.id,
        destDriveId = usbVol.id,
        sourceLabel = internalVol.label,
        destLabel = usbVol.label,
        isCopy = true,
        onProgress = { updates.add(it) },
      )

    assertTrue(result.ok)
    assertEquals(1, result.succeededCount)
    assertEquals(0, result.failedCount)
    assertEquals(payload.size.toLong(), result.bytesTransferred)
    assertTrue(updates.isNotEmpty())
    assertTrue(updates.any { it.currentFileName == "clip.bin" })
    assertTrue(updates.any { it.currentSourcePath.contains("Internal Storage:/media/clip.bin") })
    assertTrue(updates.any { it.currentDestPath.contains("USB Drive:/backup/clip.bin") })
    assertEquals(100, updates.last().percent)
    assertTrue(File(srcDir, "clip.bin").exists())
    assertTrue(File(dstDir, "clip.bin").readBytes().contentEquals(payload))
  }

  @Test
  fun `detects identical vs different files and honors skip overwrite cancel`() {
    val sameBytes = "identical-content-123".toByteArray()
    val diffSrcBytes = "new-version-999".toByteArray()
    val diffDstBytes = "old-version-111".toByteArray()

    File(internalRoot, "same.txt").writeBytes(sameBytes)
    File(usbRoot, "same.txt").writeBytes(sameBytes)
    File(internalRoot, "diff.txt").writeBytes(diffSrcBytes)
    File(usbRoot, "diff.txt").writeBytes(diffDstBytes)

    // 1) Identical file -> SKIP preserves existing file and counts skippedCount
    val promptsSame = mutableListOf<StorageOperations.TransferConflictPrompt>()
    val skipRes =
      StorageOperations.transferTargetsDetailed(
        sourceRootDir = internalRoot,
        destRootDir = usbRoot,
        resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(internalVol, rel) },
        destDir = usbRoot,
        paths = listOf("/same.txt"),
        sourceDriveId = internalVol.id,
        destDriveId = usbVol.id,
        sourceLabel = internalVol.label,
        destLabel = usbVol.label,
        isCopy = false,
        resolveConflict = {
          promptsSame.add(it)
          StorageOperations.TransferConflictAction.SKIP
        },
      )
    assertTrue(skipRes.ok)
    assertEquals(1, promptsSame.size)
    assertTrue("Expected identical file flag to be true", promptsSame.first().isIdentical)
    assertEquals(1, skipRes.skippedCount)
    assertEquals(0, skipRes.succeededCount)
    assertTrue(File(internalRoot, "same.txt").exists())

    // 2) Different file -> OVERWRITE replaces destination and deletes source on Move
    val promptsDiff = mutableListOf<StorageOperations.TransferConflictPrompt>()
    val overwriteRes =
      StorageOperations.transferTargetsDetailed(
        sourceRootDir = internalRoot,
        destRootDir = usbRoot,
        resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(internalVol, rel) },
        destDir = usbRoot,
        paths = listOf("/diff.txt"),
        sourceDriveId = internalVol.id,
        destDriveId = usbVol.id,
        sourceLabel = internalVol.label,
        destLabel = usbVol.label,
        isCopy = false,
        resolveConflict = {
          promptsDiff.add(it)
          StorageOperations.TransferConflictAction.OVERWRITE
        },
      )
    assertTrue(overwriteRes.ok)
    assertEquals(1, promptsDiff.size)
    assertFalse("Expected different file content to mark isIdentical=false", promptsDiff.first().isIdentical)
    assertEquals(1, overwriteRes.succeededCount)
    assertEquals(1, overwriteRes.overwrittenCount)
    assertFalse(File(internalRoot, "diff.txt").exists())
    assertEquals("new-version-999", File(usbRoot, "diff.txt").readText())

    // 3) Conflict -> CANCEL stops transfer cleanly
    val cancelRes =
      StorageOperations.transferTargetsDetailed(
        sourceRootDir = internalRoot,
        destRootDir = usbRoot,
        resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(internalVol, rel) },
        destDir = usbRoot,
        paths = listOf("/same.txt"),
        sourceDriveId = internalVol.id,
        destDriveId = usbVol.id,
        sourceLabel = internalVol.label,
        destLabel = usbVol.label,
        isCopy = true,
        resolveConflict = { StorageOperations.TransferConflictAction.CANCEL },
      )
    assertFalse(cancelRes.ok)
    assertTrue(cancelRes.cancelled)
    assertTrue(cancelRes.summaryMessage.contains("cancelled", ignoreCase = true))
  }

  @Test
  fun `failure returns exact reason for missing item cycle and missing destination`() {
    val folder = File(internalRoot, "docs").apply { mkdirs() }
    File(folder, "a.txt").writeText("hello")

    // Cycle move + missing source in same batch
    val batchFail =
      SafDriveManager.transferTargetsDetailed(
        context = context,
        srcVol = internalVol,
        dstVol = internalVol,
        destDirRel = "/docs",
        paths = listOf("/docs", "/does_not_exist.txt"),
        isCopy = false,
      )
    assertFalse(batchFail.ok)
    assertEquals(2, batchFail.failedCount)
    assertTrue(batchFail.failures.any { it.name == "docs" && it.reason.contains("into itself", ignoreCase = true) })
    assertTrue(batchFail.failures.any { it.name == "does_not_exist.txt" && it.reason.contains("no longer exists", ignoreCase = true) })
    assertTrue(batchFail.summaryMessage.contains("failed", ignoreCase = true))

    // Non-existent destination folder
    val missingDst = File(usbRoot, "missing_folder")
    val dstFail =
      StorageOperations.transferTargetsDetailed(
        sourceRootDir = internalRoot,
        destRootDir = usbRoot,
        resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(internalVol, rel) },
        destDir = missingDst,
        paths = listOf("/docs/a.txt"),
        sourceDriveId = internalVol.id,
        destDriveId = usbVol.id,
        sourceLabel = internalVol.label,
        destLabel = usbVol.label,
        isCopy = true,
      )
    assertFalse(dstFail.ok)
    assertEquals(1, dstFail.failedCount)
    assertTrue(dstFail.failures.first().reason.contains("does not exist", ignoreCase = true))
  }
}
