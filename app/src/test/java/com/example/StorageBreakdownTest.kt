package com.example

import com.example.lanfilebox.StorageBreakdownAnalyzer
import com.example.lanfilebox.StorageFileCategory
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageBreakdownTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun classifyFileName_mapsAllSupportedTypesIntoFourBuckets() {
    assertEquals(StorageFileCategory.VIDEO, StorageBreakdownAnalyzer.classifyFileName("movie.mp4"))
    assertEquals(StorageFileCategory.VIDEO, StorageBreakdownAnalyzer.classifyFileName("clip.MKV"))
    assertEquals(StorageFileCategory.VIDEO, StorageBreakdownAnalyzer.classifyFileName("capture.avi"))

    assertEquals(StorageFileCategory.AUDIO, StorageBreakdownAnalyzer.classifyFileName("song.mp3"))
    assertEquals(StorageFileCategory.AUDIO, StorageBreakdownAnalyzer.classifyFileName("podcast.flac"))
    assertEquals(StorageFileCategory.AUDIO, StorageBreakdownAnalyzer.classifyFileName("voice.opus"))

    assertEquals(StorageFileCategory.DOCUMENTS, StorageBreakdownAnalyzer.classifyFileName("report.pdf"))
    assertEquals(StorageFileCategory.DOCUMENTS, StorageBreakdownAnalyzer.classifyFileName("sheet.xlsx"))
    assertEquals(StorageFileCategory.DOCUMENTS, StorageBreakdownAnalyzer.classifyFileName("notes.md"))
    assertEquals(StorageFileCategory.DOCUMENTS, StorageBreakdownAnalyzer.classifyFileName("book.epub"))

    assertEquals(StorageFileCategory.OTHER, StorageBreakdownAnalyzer.classifyFileName("photo.jpg"))
    assertEquals(StorageFileCategory.OTHER, StorageBreakdownAnalyzer.classifyFileName("bundle.zip"))
    assertEquals(StorageFileCategory.OTHER, StorageBreakdownAnalyzer.classifyFileName("app.apk"))
    assertEquals(StorageFileCategory.OTHER, StorageBreakdownAnalyzer.classifyFileName("data.bin"))
  }

  @Test
  fun analyze_aggregatesNestedFoldersCorrectly() {
    val root = tempFolder.newFolder("storage_root")
    val moviesDir = File(root, "Movies").apply { mkdirs() }
    val musicDir = File(root, "Music/Albums").apply { mkdirs() }
    val docsDir = File(root, "Documents").apply { mkdirs() }

    File(moviesDir, "demo.mp4").writeBytes(ByteArray(400))
    File(musicDir, "track1.mp3").writeBytes(ByteArray(150))
    File(musicDir, "track2.wav").writeBytes(ByteArray(50))
    File(docsDir, "manual.pdf").writeBytes(ByteArray(250))
    File(docsDir, "readme.txt").writeBytes(ByteArray(50))
    File(root, "backup.zip").writeBytes(ByteArray(100))

    val snapshot = StorageBreakdownAnalyzer.analyze(root, rootLabel = "Test Drive")

    assertEquals("Test Drive", snapshot.rootLabel)
    assertEquals(1000L, snapshot.totalScannedBytes)
    assertEquals(6, snapshot.totalFileCount)
    assertFalse(snapshot.truncated)

    val byCat = snapshot.categories.associateBy { it.category }
    assertEquals(400L, byCat[StorageFileCategory.VIDEO]?.bytes)
    assertEquals(1, byCat[StorageFileCategory.VIDEO]?.fileCount)
    assertEquals(40.0f, byCat[StorageFileCategory.VIDEO]?.percentOfScanned ?: 0f, 0.01f)

    assertEquals(200L, byCat[StorageFileCategory.AUDIO]?.bytes)
    assertEquals(2, byCat[StorageFileCategory.AUDIO]?.fileCount)
    assertEquals(20.0f, byCat[StorageFileCategory.AUDIO]?.percentOfScanned ?: 0f, 0.01f)

    assertEquals(300L, byCat[StorageFileCategory.DOCUMENTS]?.bytes)
    assertEquals(2, byCat[StorageFileCategory.DOCUMENTS]?.fileCount)
    assertEquals(30.0f, byCat[StorageFileCategory.DOCUMENTS]?.percentOfScanned ?: 0f, 0.01f)

    assertEquals(100L, byCat[StorageFileCategory.OTHER]?.bytes)
    assertEquals(1, byCat[StorageFileCategory.OTHER]?.fileCount)
    assertEquals(10.0f, byCat[StorageFileCategory.OTHER]?.percentOfScanned ?: 0f, 0.01f)
  }

  @Test
  fun analyze_emptyDirectoryReturnsZeroTotalsAcrossFourCategories() {
    val emptyRoot = tempFolder.newFolder("empty_root")
    val snapshot = StorageBreakdownAnalyzer.analyze(emptyRoot)

    assertEquals(0L, snapshot.totalScannedBytes)
    assertEquals(0, snapshot.totalFileCount)
    assertEquals(4, snapshot.categories.size)
    assertTrue(snapshot.categories.all { it.bytes == 0L && it.fileCount == 0 && it.percentOfScanned == 0f })
  }
}
