package com.example.lanfilebox.hub

import android.content.Context
import org.json.JSONArray

/**
 * Persists user-pinned Server Hub cards and custom card order.
 */
object HubLayoutPrefs {
  private const val PREFS_NAME = "lan_filebox_hub_layout"
  private const val KEY_PINNED_IDS = "pinned_card_ids"
  private const val KEY_ORDER_IDS = "ordered_card_ids"

  const val CARD_BROWSE_FILES = "browse_files"
  const val CARD_WIFI_DIRECT = "wifi_direct"
  const val CARD_WHATSAPP = "whatsapp"
  const val CARD_ALERTS = "alerts"
  const val CARD_ASSISTANT = "assistant"
  const val CARD_QUICK_CONTROLS = "quick_controls"
  const val CARD_PHONE = "phone"
  const val CARD_PLAY_MUSIC = "play_music"
  const val CARD_TOGGLE_SERVER = "toggle_server"
  const val CARD_AUDIO_CONTROLS = "audio_controls"
  const val CARD_PLAY_CHESS = "play_chess"
  const val CARD_PLAY_LUDO = "play_ludo"
  const val CARD_WEB_BROWSER = "web_browser"
  const val CARD_OPEN_WEB_UI = "open_web_ui"

  val DEFAULT_ORDER: List<String> =
    listOf(
      CARD_BROWSE_FILES,
      CARD_WIFI_DIRECT,
      CARD_WHATSAPP,
      CARD_ALERTS,
      CARD_ASSISTANT,
      CARD_QUICK_CONTROLS,
      CARD_PHONE,
      CARD_PLAY_MUSIC,
      CARD_TOGGLE_SERVER,
      CARD_AUDIO_CONTROLS,
      CARD_PLAY_CHESS,
      CARD_PLAY_LUDO,
      CARD_OPEN_WEB_UI,
      CARD_WEB_BROWSER,
    )

  val DEFAULT_PINNED: Set<String> =
    setOf(CARD_BROWSE_FILES, CARD_WIFI_DIRECT, CARD_WHATSAPP, CARD_ALERTS, CARD_ASSISTANT, CARD_QUICK_CONTROLS)

  fun getPinnedIds(context: Context): Set<String> {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_PINNED_IDS, null) ?: return DEFAULT_PINNED
    return runCatching {
      val arr = JSONArray(raw)
      buildSet {
        for (i in 0 until arr.length()) {
          val id = arr.optString(i).trim()
          if (id in DEFAULT_ORDER) add(id)
        }
      }
    }.getOrDefault(DEFAULT_PINNED)
  }

  fun togglePinned(context: Context, cardId: String): Set<String> {
    if (cardId !in DEFAULT_ORDER) return getPinnedIds(context)
    val next = getPinnedIds(context).toMutableSet()
    if (!next.add(cardId)) {
      next.remove(cardId)
    }
    saveJsonArray(context, KEY_PINNED_IDS, next.toList())
    return next
  }

  fun getOrderedIds(context: Context): List<String> {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_ORDER_IDS, null) ?: return DEFAULT_ORDER
    val saved =
      runCatching {
        val arr = JSONArray(raw)
        buildList {
          for (i in 0 until arr.length()) {
            val id = arr.optString(i).trim()
            if (id in DEFAULT_ORDER && id !in this) add(id)
          }
        }
      }.getOrDefault(emptyList())
    return saved + DEFAULT_ORDER.filterNot { it in saved }
  }

  fun moveCard(context: Context, cardId: String, delta: Int): List<String> {
    val list = getOrderedIds(context).toMutableList()
    val idx = list.indexOf(cardId)
    if (idx < 0) return list
    val target = (idx + delta).coerceIn(0, list.lastIndex)
    if (target == idx) return list
    val moved = list.removeAt(idx)
    list.add(target, moved)
    saveJsonArray(context, KEY_ORDER_IDS, list)
    return list
  }

  fun reset(context: Context): Pair<Set<String>, List<String>> {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_PINNED_IDS)
      .remove(KEY_ORDER_IDS)
      .apply()
    return DEFAULT_PINNED to DEFAULT_ORDER
  }

  private fun saveJsonArray(context: Context, key: String, items: List<String>) {
    val arr = JSONArray()
    items.forEach { arr.put(it) }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(key, arr.toString())
      .apply()
  }
}
