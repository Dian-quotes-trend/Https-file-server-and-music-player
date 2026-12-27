package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.ChessWebUiModule
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.hub.ChessGameManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject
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
class ChessApiTest {

  private lateinit var context: Context
  private lateinit var tempRoot: File
  private lateinit var chessManager: ChessGameManager
  private lateinit var engine: FileServerEngine
  private var port: Int = 0

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempRoot = File(context.cacheDir, "chess_api_test_${System.nanoTime()}").apply { mkdirs() }
    chessManager = ChessGameManager()
    port = ServerSocket(0).use { it.localPort }
    engine =
      FileServerEngine(
        rootDir = tempRoot,
        port = port,
        onRootHtml = {
          WebUiTemplate.buildHtml(
            currentPath = "/",
            batteryPercent = 90,
            isCharging = false,
            usedText = "1 GB",
            totalText = "10 GB",
            freeText = "9 GB",
            usedPercent = 10,
            initialItemsJson = "[]",
          )
        },
        onListJson = { _, _ -> """{"path":"/","items":[]}""" },
        onStatsJson = { """{"ok":true}""" },
        onDeletePost = { _ -> 400 to """{"ok":false}""" },
        onUploadPost = { _, _, _, _ -> 400 to """{"ok":false}""" },
        chessManager = chessManager,
      )
    engine.start()
  }

  @After
  fun tearDown() {
    engine.stop()
    tempRoot.deleteRecursively()
  }

  private fun request(method: String, path: String, body: String? = null): Pair<Int, String> {
    val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
    conn.requestMethod = method
    conn.connectTimeout = 5000
    conn.readTimeout = 8000
    if (body != null) {
      conn.doOutput = true
      conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
      conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
    }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val text =
      stream?.use {
        val buf = ByteArrayOutputStream()
        it.copyTo(buf)
        String(buf.toByteArray(), StandardCharsets.UTF_8)
      }.orEmpty()
    conn.disconnect()
    return code to text
  }

  @Test
  fun chessApi_supportsNewMoveAiHintUndoAndValidation() {
    val (getCode, getBody) = request("GET", "/api/games/chess")
    assertEquals(200, getCode)
    val initialJson = JSONObject(getBody)
    assertEquals("w", initialJson.getString("turn"))
    assertEquals("playing", initialJson.getString("status"))
    assertTrue(initialJson.getJSONObject("legalMoves").has("e2"))

    val (newCode, newBody) =
      request("POST", "/api/games/chess/new", "mode=ai&playerColor=w&difficulty=medium")
    assertEquals(200, newCode)
    assertEquals("medium", JSONObject(newBody).getString("difficulty"))

    val (moveCode, moveBody) =
      request("POST", "/api/games/chess/move", "from=e2&to=e4")
    assertEquals(200, moveCode)
    val afterE4 = JSONObject(moveBody)
    assertEquals("b", afterE4.getString("turn"))
    assertEquals("e4", afterE4.getJSONArray("moveHistorySan").getString(0))
    assertTrue(afterE4.getString("openingName").contains("King's Pawn"))

    // Reject illegal move
    val (badCode, _) = request("POST", "/api/games/chess/move", "from=e7&to=e1")
    assertTrue(badCode in 400..499)

    // AI reply
    val (aiCode, aiBody) = request("POST", "/api/games/chess/ai-move", "")
    assertEquals(200, aiCode)
    val afterAi = JSONObject(aiBody)
    assertEquals("w", afterAi.getString("turn"))
    assertFalse("AI response must report thinking=false once committed", afterAi.getBoolean("thinking"))
    assertEquals(2, afterAi.getJSONArray("moveHistorySan").length())

    // Player can continue playing second move (g1 -> f3) -> AI replies -> Player third move (d2 -> d4)
    val (m3Code, m3Body) = request("POST", "/api/games/chess/move", "from=g1&to=f3")
    assertEquals(200, m3Code)
    assertEquals("b", JSONObject(m3Body).getString("turn"))
    val (ai2Code, ai2Body) = request("POST", "/api/games/chess/ai-move", "")
    assertEquals(200, ai2Code)
    val afterAi2 = JSONObject(ai2Body)
    assertEquals("w", afterAi2.getString("turn"))
    assertFalse(afterAi2.getBoolean("thinking"))
    assertEquals(4, afterAi2.getJSONArray("moveHistorySan").length())

    val (m5Code, m5Body) = request("POST", "/api/games/chess/move", "from=d2&to=d4")
    assertEquals(200, m5Code)
    assertEquals(5, JSONObject(m5Body).getJSONArray("moveHistorySan").length())

    // Hint does not advance turn
    val (hintCode, hintBody) = request("POST", "/api/games/chess/hint", "")
    assertEquals(200, hintCode)
    val hintJson = JSONObject(hintBody)
    assertEquals("b", hintJson.getString("turn"))
    val hintObj = hintJson.getJSONObject("hint")
    assertTrue(hintObj.getString("from").length == 2)
    assertTrue(hintObj.getString("reason").isNotBlank())

    // Undo rewinds cleanly
    val (undoCode, undoBody) = request("POST", "/api/games/chess/undo", "")
    assertEquals(200, undoCode)
    val afterUndo = JSONObject(undoBody)
    assertEquals("w", afterUndo.getString("turn"))
    assertEquals(4, afterUndo.getJSONArray("moveHistorySan").length())
  }

  @Test
  fun webUiTemplateAndChessModule_stayStrictlyEs5CompatibleForIpad2() {
    val js = ChessWebUiModule.JS
    val css = ChessWebUiModule.CSS

    // No ES6 declarations, arrow functions, template literals, or fetch
    assertFalse("Must not contain ES6 'let'", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("Must not contain ES6 'const'", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("Must not contain arrow functions", js.contains("=>"))
    assertFalse("Must not contain template literals", js.contains("`"))
    assertFalse("Must not contain fetch()", js.contains("fetch("))
    assertFalse("Must not contain CSS Grid", Regex("display\\s*:\\s*grid", RegexOption.IGNORE_CASE).containsMatchIn(css))
    assertFalse("Must not contain CSS custom properties", css.contains("var(--"))

    val (_, html) = request("GET", "/")
    assertTrue(html.contains("id=\"tabGamesBtn\""))
    assertTrue(html.contains("id=\"tabGamesPanel\""))
    assertTrue(html.contains("id=\"chessPromoModal\""))
    assertTrue(html.contains("id=\"chessDiffGrandmasterBtn\""))
    assertTrue(html.contains("id=\"chessSettingsBtn\""))
    assertTrue(html.contains("id=\"chessSettingsPanel\""))
    assertTrue(html.contains("id=\"chessThemeWoodBtn\""))
    assertTrue(html.contains("/api/games/chess/move"))
    assertTrue(html.contains("/api/games/chess/settings"))
  }

  @Test
  fun chessApi_supportsGrandmasterDifficultyAndSettingsUpdates() {
    val (newCode, newBody) =
      request("POST", "/api/games/chess/new", "mode=ai&playerColor=w&difficulty=grandmaster&useBook=1&humanStyle=1")
    assertEquals(200, newCode)
    val newJson = JSONObject(newBody)
    assertEquals("grandmaster", newJson.getString("difficulty"))
    assertTrue(newJson.getBoolean("useBook"))
    assertTrue(newJson.getBoolean("humanStyle"))

    val (setCode, setBody) =
      request("POST", "/api/games/chess/settings", "difficulty=hard&useBook=0&humanStyle=0")
    assertEquals(200, setCode)
    val setJson = JSONObject(setBody)
    assertEquals("hard", setJson.getString("difficulty"))
    assertFalse(setJson.getBoolean("useBook"))
    assertFalse(setJson.getBoolean("humanStyle"))
  }

  @Test
  fun chessApi_validatesFenPromotionRandomColorResignAndDraw() {
    val (badFenCode, _) =
      request("POST", "/api/games/chess/new", "mode=ai&playerColor=w&fen=not-a-valid-fen")
    assertEquals(400, badFenCode)

    val (randCode, randBody) =
      request("POST", "/api/games/chess/new", "mode=ai&playerColor=random&difficulty=easy")
    assertEquals(200, randCode)
    val randColor = JSONObject(randBody).getString("playerColor")
    assertTrue("Expected w or b, got $randColor", randColor == "w" || randColor == "b")

    val (promoSetupCode, _) =
      request("POST", "/api/games/chess/new", "mode=pass&fen=4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
    assertEquals(200, promoSetupCode)
    val (badPromoCode, _) =
      request("POST", "/api/games/chess/move", "from=a7&to=a8&promotion=x")
    assertEquals(400, badPromoCode)

    // Draw agreed works in Pass & Play
    val (drawPassCode, drawPassBody) = request("POST", "/api/games/chess/draw", "")
    assertEquals(200, drawPassCode)
    assertEquals("draw", JSONObject(drawPassBody).getString("status"))

    // Draw agreement is rejected in AI mode
    val (aiNewCode, _) =
      request("POST", "/api/games/chess/new", "mode=ai&playerColor=w&difficulty=easy")
    assertEquals(200, aiNewCode)
    val (drawAiCode, _) = request("POST", "/api/games/chess/draw", "")
    assertEquals(400, drawAiCode)

    // Resign ends game and blocks further moves
    val (resignCode, resignBody) = request("POST", "/api/games/chess/resign", "")
    assertEquals(200, resignCode)
    val resignedJson = JSONObject(resignBody)
    assertTrue(resignedJson.getBoolean("resigned"))
    assertEquals("checkmate", resignedJson.getString("status"))
    assertEquals("b", resignedJson.getString("winner"))
    assertEquals("White resigned", resignedJson.getString("drawReason"))
    val (moveAfterResignCode, _) = request("POST", "/api/games/chess/move", "from=e2&to=e4")
    assertTrue(moveAfterResignCode in 400..499)

    val (_, html) = request("GET", "/")
    assertTrue(html.contains("id=\"chessErrorBox\""))
    assertTrue(html.contains("id=\"chessColorRandomBtn\""))
    assertTrue(html.contains("id=\"chessResignBtn\""))
    assertTrue(html.contains("id=\"chessDrawBtn\""))
  }
}
