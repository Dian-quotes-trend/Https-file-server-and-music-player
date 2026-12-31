package com.example.lanfilebox.hub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

sealed interface LudoRestoreResult {
  data object Empty : LudoRestoreResult
  data class Restored(val state: LudoGameState) : LudoRestoreResult
  data class Corrupted(val reason: String) : LudoRestoreResult
}

/**
 * Local schema-versioned persistence for Ludo matches and independent sound preference.
 * Never persists transient animation or audio playback state.
 */
object LudoPersistence {
  private const val PREFS_NAME = "lan_filebox_ludo_prefs"
  private const val KEY_SAVED_STATE = "ludo_saved_state_json"
  private const val KEY_SOUND_ENABLED = "ludo_sound_enabled"
  private const val KEY_GAME_PACE = "ludo_game_pace"

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun isSoundEnabled(context: Context): Boolean =
    prefs(context).getBoolean(KEY_SOUND_ENABLED, true)

  fun setSoundEnabled(context: Context, enabled: Boolean) {
    prefs(context).edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
  }

  fun getPace(context: Context): LudoPace =
    LudoPace.fromId(prefs(context).getString(KEY_GAME_PACE, LudoPace.NORMAL.id))

  fun setPace(context: Context, pace: LudoPace) {
    prefs(context).edit().putString(KEY_GAME_PACE, pace.id).apply()
  }

  fun saveState(context: Context, state: LudoGameState) {
    // Normalize transient phases so restoration always resumes at a committed phase.
    val normalizedPhase =
      when (state.phase) {
        LudoPhase.ROLLING, LudoPhase.TURN_TRANSITION -> LudoPhase.WAITING_FOR_ROLL
        LudoPhase.MOVING_TOKEN -> LudoPhase.WAITING_FOR_ROLL
        LudoPhase.PAUSED ->
          if (state.resumePhase == LudoPhase.AWAITING_TOKEN_SELECTION && state.currentDie != null && state.legalTokenIds.isNotEmpty()) {
            LudoPhase.AWAITING_TOKEN_SELECTION
          } else {
            LudoPhase.WAITING_FOR_ROLL
          }
        else -> state.phase
      }
    val json = serializeState(state.copy(phase = normalizedPhase, resumePhase = normalizedPhase))
    prefs(context).edit().putString(KEY_SAVED_STATE, json).apply()
  }

  fun clearSavedState(context: Context) {
    prefs(context).edit().remove(KEY_SAVED_STATE).apply()
  }

  fun restoreState(context: Context): LudoRestoreResult {
    val raw = prefs(context).getString(KEY_SAVED_STATE, null) ?: return LudoRestoreResult.Empty
    if (raw.isBlank()) return LudoRestoreResult.Empty
    return deserializeAndValidate(raw)
  }

  internal fun serializeState(state: LudoGameState): String {
    val obj = JSONObject()
    obj.put("gameId", state.gameId)
    obj.put("rulesVersion", state.rulesVersion)
    obj.put("playerCount", state.playerCount)
    obj.put("activePlayerIndex", state.activePlayerIndex)
    obj.put("phase", state.phase.id)
    obj.put("resumePhase", state.resumePhase.id)
    if (state.currentDie != null) obj.put("currentDie", state.currentDie) else obj.put("currentDie", JSONObject.NULL)
    obj.put("consecutiveSixes", state.consecutiveSixes)
    obj.put("turnNumber", state.turnNumber)
    obj.put("lastMessage", state.lastMessage)
    obj.put("aiDifficulty", state.aiDifficulty.id)
    obj.put("soundEnabled", state.soundEnabled)
    obj.put("updatedAtMs", state.updatedAtMs)
    if (state.winner != null) obj.put("winner", state.winner.id) else obj.put("winner", JSONObject.NULL)
    if (state.handoverPendingFor != null) obj.put("handoverPendingFor", state.handoverPendingFor.id)
    else obj.put("handoverPendingFor", JSONObject.NULL)

    val playersArr = JSONArray()
    state.players.forEach { p ->
      playersArr.put(
        JSONObject()
          .put("color", p.color.id)
          .put("seatIndex", p.seatIndex)
          .put("name", p.name)
          .put("controller", p.controller.id)
      )
    }
    obj.put("players", playersArr)

    val tokensArr = JSONArray()
    state.tokens.forEach { t ->
      val tObj = JSONObject().put("id", t.id).put("owner", t.owner.id).put("slot", t.slot)
      when (val pos = t.position) {
        LudoPosition.Yard -> tObj.put("posType", "yard")
        is LudoPosition.Track -> tObj.put("posType", "track").put("posVal", pos.progress)
        is LudoPosition.HomeLane -> tObj.put("posType", "homeLane").put("posVal", pos.step)
        LudoPosition.Finished -> tObj.put("posType", "finished")
      }
      tokensArr.put(tObj)
    }
    obj.put("tokens", tokensArr)

    val legalArr = JSONArray()
    state.legalTokenIds.forEach { legalArr.put(it) }
    obj.put("legalTokenIds", legalArr)

    val rankArr = JSONArray()
    state.rankings.forEach { rankArr.put(it.id) }
    obj.put("rankings", rankArr)

    return obj.toString()
  }

  internal fun deserializeAndValidate(rawJson: String): LudoRestoreResult {
    return runCatching {
      val obj = JSONObject(rawJson)
      val version = obj.optInt("rulesVersion", -1)
      if (version != LudoGameState.RULES_VERSION) {
        return LudoRestoreResult.Corrupted("Saved game uses an unsupported rules version ($version).")
      }
      val gameId = obj.optString("gameId", "").trim()
      if (gameId.isEmpty()) return LudoRestoreResult.Corrupted("Saved game ID is missing.")
      val playerCount = obj.optInt("playerCount", -1)
      if (playerCount !in 2..4) return LudoRestoreResult.Corrupted("Invalid player count ($playerCount).")
      val phase = LudoPhase.fromId(obj.optString("phase", ""))
        ?: return LudoRestoreResult.Corrupted("Invalid saved game phase.")
      val resumePhase = LudoPhase.fromId(obj.optString("resumePhase", "")) ?: phase
      val difficulty = LudoDifficulty.fromId(obj.optString("aiDifficulty", "normal")) ?: LudoDifficulty.NORMAL
      val currentDie = if (obj.isNull("currentDie")) null else obj.optInt("currentDie", -1).takeIf { it in 1..6 }
      if (!obj.isNull("currentDie") && currentDie == null) {
        return LudoRestoreResult.Corrupted("Invalid saved die value.")
      }
      val winner =
        if (obj.isNull("winner")) null
        else LudoColor.fromId(obj.optString("winner", "")) ?: return LudoRestoreResult.Corrupted("Invalid saved winner.")
      val handover =
        if (obj.isNull("handoverPendingFor")) null
        else LudoColor.fromId(obj.optString("handoverPendingFor", ""))

      val playersArr = obj.optJSONArray("players") ?: return LudoRestoreResult.Corrupted("Saved players missing.")
      val players = mutableListOf<LudoPlayer>()
      for (i in 0 until playersArr.length()) {
        val pObj = playersArr.getJSONObject(i)
        val color = LudoColor.fromId(pObj.optString("color")) ?: return LudoRestoreResult.Corrupted("Invalid player color.")
        val controller = LudoControllerType.fromId(pObj.optString("controller"))
          ?: return LudoRestoreResult.Corrupted("Invalid player controller type.")
        val name = pObj.optString("name", "Player ${i + 1}").trim().take(18).ifBlank { "Player ${i + 1}" }
        players += LudoPlayer(color = color, seatIndex = pObj.optInt("seatIndex", i), name = name, controller = controller)
      }

      val tokensArr = obj.optJSONArray("tokens") ?: return LudoRestoreResult.Corrupted("Saved tokens missing.")
      val tokens = mutableListOf<LudoToken>()
      for (i in 0 until tokensArr.length()) {
        val tObj = tokensArr.getJSONObject(i)
        val id = tObj.optString("id", "").trim()
        val owner = LudoColor.fromId(tObj.optString("owner")) ?: return LudoRestoreResult.Corrupted("Invalid token owner.")
        val slot = tObj.optInt("slot", -1)
        val pos =
          when (tObj.optString("posType", "")) {
            "yard" -> LudoPosition.Yard
            "track" -> LudoPosition.Track(tObj.optInt("posVal", -1))
            "homeLane" -> LudoPosition.HomeLane(tObj.optInt("posVal", -1))
            "finished" -> LudoPosition.Finished
            else -> return LudoRestoreResult.Corrupted("Invalid token position type.")
          }
        tokens += LudoToken(id = id, owner = owner, slot = slot, position = pos)
      }

      val legalArr = obj.optJSONArray("legalTokenIds") ?: JSONArray()
      val legalIds = buildList {
        for (i in 0 until legalArr.length()) {
          val id = legalArr.optString(i, "").trim()
          if (id.isNotEmpty()) add(id)
        }
      }

      val rankArr = obj.optJSONArray("rankings") ?: JSONArray()
      val rankings = buildList {
        for (i in 0 until rankArr.length()) {
          LudoColor.fromId(rankArr.optString(i))?.let { add(it) }
        }
      }

      val restored =
        LudoGameState(
          gameId = gameId,
          rulesVersion = version,
          playerCount = playerCount,
          players = players,
          activePlayerIndex = obj.optInt("activePlayerIndex", 0),
          tokens = tokens,
          phase = phase,
          resumePhase = resumePhase,
          currentDie = currentDie,
          consecutiveSixes = obj.optInt("consecutiveSixes", 0).coerceIn(0, 2),
          turnNumber = obj.optInt("turnNumber", 1).coerceAtLeast(1),
          legalTokenIds = legalIds,
          lastMessage = obj.optString("lastMessage", "Game restored."),
          winner = winner,
          rankings = rankings,
          aiDifficulty = difficulty,
          handoverPendingFor = handover,
          soundEnabled = obj.optBoolean("soundEnabled", true),
          updatedAtMs = obj.optLong("updatedAtMs", 0L),
        )
      if (!LudoEngine.isValidRestoredState(restored)) {
        LudoRestoreResult.Corrupted("Saved game failed integrity validation.")
      } else {
        LudoRestoreResult.Restored(restored)
      }
    }.getOrElse { err ->
      LudoRestoreResult.Corrupted(err.message ?: "Saved game data is unreadable.")
    }
  }
}
