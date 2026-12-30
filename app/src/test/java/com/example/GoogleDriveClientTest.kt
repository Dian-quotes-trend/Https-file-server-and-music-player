package com.example

import com.example.lanfilebox.cloud.DriveFileEntry
import com.example.lanfilebox.cloud.GoogleDriveClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleDriveClientTest {

  @Test
  fun validDriveIdsAndPathsRejectTraversalAndInjection() {
    assertTrue(GoogleDriveClient.isValidDriveId("root"))
    assertTrue(GoogleDriveClient.isValidDriveId("1A2b_3C-4d.5E"))
    assertFalse(GoogleDriveClient.isValidDriveId(""))
    assertFalse(GoogleDriveClient.isValidDriveId("../etc/passwd"))
    assertFalse(GoogleDriveClient.isValidDriveId("abc/def"))
    assertFalse(GoogleDriveClient.isValidDriveId("abc' or '1'='1"))
    assertFalse(GoogleDriveClient.isValidDriveId("id with space"))

    assertEquals("1AbC_23", GoogleDriveClient.driveIdFromPath("/gdrive/1AbC_23"))
    assertNull(GoogleDriveClient.driveIdFromPath("/local/1AbC_23"))
    assertNull(GoogleDriveClient.driveIdFromPath("/gdrive/../secret"))
    assertNull(GoogleDriveClient.driveIdFromPath("/gdrive/"))
  }

  @Test
  fun escapeDriveQueryLiteralEscapesBackslashesAndQuotes() {
    val escaped = GoogleDriveClient.escapeDriveQueryLiteral("Bob's \\Report")
    assertEquals("Bob\\'s \\\\Report", escaped)
  }

  @Test
  fun exportSpecAndEffectiveDownloadNameMapWorkspaceDocs() {
    val doc =
      DriveFileEntry(
        id = "doc1",
        name = "Project Plan",
        mimeType = "application/vnd.google-apps.document",
        isFolder = false,
        sizeBytes = 0L,
        modifiedTimeIso = "",
        modifiedDisplay = "",
      )
    assertEquals("application/pdf", GoogleDriveClient.exportSpecForMime(doc.mimeType)?.mimeType)
    assertEquals("Project Plan.pdf", doc.effectiveDownloadName())

    val sheetWithExt =
      DriveFileEntry(
        id = "sheet1",
        name = "Budget.xlsx",
        mimeType = "application/vnd.google-apps.spreadsheet",
        isFolder = false,
        sizeBytes = 0L,
        modifiedTimeIso = "",
        modifiedDisplay = "",
      )
    assertEquals("Budget.xlsx", sheetWithExt.effectiveDownloadName())

    val slides =
      DriveFileEntry(
        id = "slide1",
        name = "Demo Deck",
        mimeType = "application/vnd.google-apps.presentation",
        isFolder = false,
        sizeBytes = 0L,
        modifiedTimeIso = "",
        modifiedDisplay = "",
      )
    assertEquals("Demo Deck.pdf", slides.effectiveDownloadName())

    val drawing =
      DriveFileEntry(
        id = "draw1",
        name = "Diagram",
        mimeType = "application/vnd.google-apps.drawing",
        isFolder = false,
        sizeBytes = 0L,
        modifiedTimeIso = "",
        modifiedDisplay = "",
      )
    assertEquals("Diagram.png", drawing.effectiveDownloadName())
  }

  @Test
  fun parseFilesListJsonParsesEntriesSkipsInvalidIdsAndMapsToStorageEntry() {
    val json =
      """
      {
        "nextPageToken": "page_2",
        "files": [
          {
            "id": "folder_1",
            "name": "Backups",
            "mimeType": "application/vnd.google-apps.folder",
            "modifiedTime": "2026-05-01T14:20:30.123Z",
            "parents": ["root"]
          },
          {
            "id": "file_2",
            "name": "photo.jpg",
            "mimeType": "image/jpeg",
            "size": "4096",
            "modifiedTime": "2026-05-02T08:05:00Z",
            "parents": ["folder_1"],
            "webViewLink": "https://drive.google.com/file/d/file_2/view"
          },
          {
            "id": "bad/id",
            "name": "ShouldSkip",
            "mimeType": "text/plain"
          }
        ]
      }
      """.trimIndent()

    val (entries, nextToken) = GoogleDriveClient.parseFilesListJson(json)
    assertEquals("page_2", nextToken)
    assertEquals(2, entries.size)

    val folder = entries[0]
    assertTrue(folder.isFolder)
    assertEquals("Backups", folder.name)
    assertEquals(listOf("root"), folder.parents)
    assertEquals("2026-05-01 14:20", folder.modifiedDisplay)
    val storageFolder = folder.toStorageFileEntry()
    assertTrue(storageFolder.isDirectory)
    assertEquals("/gdrive/folder_1", storageFolder.path)
    assertEquals("folder", storageFolder.kind)

    val file = entries[1]
    assertFalse(file.isFolder)
    assertEquals(4096L, file.sizeBytes)
    val storageFile = file.toStorageFileEntry()
    assertFalse(storageFile.isDirectory)
    assertEquals("/gdrive/file_2", storageFile.path)
    assertEquals("image", storageFile.kind)
    assertEquals(4096L, storageFile.size)
  }
}
