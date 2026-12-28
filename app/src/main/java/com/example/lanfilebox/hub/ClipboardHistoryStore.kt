package com.example.lanfilebox.hub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ClipboardSnippet(
  val text: String,
  val savedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Lightweight local history of recent clipboard snippets (capped at 20, deduplicated).
 */
object ClipboardHistoryStore {
  private const val PREFS_NAME = "lan_filebox_clipboard_history"
  private const val KEY_SNIPPETS_JSON = "snippets_json"
  const val MAX_SNIPPETS = 20

  fun getHistory(context: Context): List<ClipboardSnippet> {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_SNIPPETS_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val text = obj.optString("text", "")
          if (text.isBlank()) continue
          add(ClipboardSnippet(text = text, savedAtMs = obj.optLong("savedAtMs", 0L)))
        }
      }
    }.getOrDefault(emptyList())
  }

  fun record(context: Context, text: String, nowMs: Long = System.currentTimeMillis()): List<ClipboardSnippet> {
    val clean = text.trim()
    if (clean.isEmpty()) return getHistory(context)
    val capped = clean.take(4_000)
    val next =
      buildList {
        add(ClipboardSnippet(text = capped, savedAtMs = nowMs))
        getHistory(context).forEach { existing ->
          if (existing.text != capped && size < MAX_SNIPPETS) {
            add(existing)
          }
        }
      }
    save(context, next)
    return next
  }

  fun remove(context: Context, text: String): List<ClipboardSnippet> {
    val next = getHistory(context).filterNot { it.text == text }
    save(context, next)
    return next
  }

  fun clear(context: Context) {
    save(context, emptyList())
  }

  private fun save(context: Context, list: List<ClipboardSnippet>) {
    val arr = JSONArray()
    list.take(MAX_SNIPPETS).forEach { item ->
      arr.put(JSONObject().put("text", item.text).put("savedAtMs", item.savedAtMs))
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SNIPPETS_JSON, arr.toString())
      .apply()
  }
}
