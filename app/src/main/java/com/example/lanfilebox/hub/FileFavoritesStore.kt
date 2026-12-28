package com.example.lanfilebox.hub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists favorited (starred) file/folder paths and recently opened file paths
 * for the native Server Hub file manager.
 */
object FileFavoritesStore {
  private const val PREFS_NAME = "lan_filebox_file_favorites"
  private const val KEY_FAVORITES_JSON = "favorites_json"
  private const val KEY_RECENT_JSON = "recent_json"
  private const val MAX_RECENT = 40

  private fun scopedKey(driveId: String, relPath: String): String {
    val cleanDrive = driveId.ifBlank { "internal" }
    val cleanPath = relPath.trim().ifBlank { "/" }
    return "$cleanDrive::$cleanPath"
  }

  fun getFavorites(context: Context, driveId: String): Set<String> {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_FAVORITES_JSON, null) ?: return emptySet()
    val prefix = "${driveId.ifBlank { "internal" }}::"
    return runCatching {
      val arr = JSONArray(raw)
      buildSet {
        for (i in 0 until arr.length()) {
          val v = arr.optString(i)
          if (v.startsWith(prefix)) add(v.removePrefix(prefix))
        }
      }
    }.getOrDefault(emptySet())
  }

  fun toggleFavorite(context: Context, driveId: String, relPath: String): Set<String> {
    val all = readRawSet(context, KEY_FAVORITES_JSON).toMutableSet()
    val key = scopedKey(driveId, relPath)
    if (!all.add(key)) {
      all.remove(key)
    }
    writeRawSet(context, KEY_FAVORITES_JSON, all)
    return getFavorites(context, driveId)
  }

  fun recordRecent(context: Context, driveId: String, relPath: String, nowMs: Long = System.currentTimeMillis()): List<String> {
    val cleanDrive = driveId.ifBlank { "internal" }
    val cleanPath = relPath.trim().ifBlank { "/" }
    val key = scopedKey(cleanDrive, cleanPath)
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existing =
      runCatching {
        val arr = JSONArray(prefs.getString(KEY_RECENT_JSON, "[]"))
        buildList {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val k = obj.optString("key")
            if (k.isNotBlank() && k != key) add(k to obj.optLong("ts", 0L))
          }
        }
      }.getOrDefault(emptyList())
    val updated = (listOf(key to nowMs) + existing).take(MAX_RECENT)
    val outArr = JSONArray()
    updated.forEach { (k, ts) -> outArr.put(JSONObject().put("key", k).put("ts", ts)) }
    prefs.edit().putString(KEY_RECENT_JSON, outArr.toString()).apply()
    return getRecentPaths(context, cleanDrive)
  }

  fun getRecentPaths(context: Context, driveId: String): List<String> {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_RECENT_JSON, null) ?: return emptyList()
    val prefix = "${driveId.ifBlank { "internal" }}::"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val k = obj.optString("key")
          if (k.startsWith(prefix)) add(k.removePrefix(prefix))
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun readRawSet(context: Context, key: String): Set<String> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(key, null) ?: return emptySet()
    return runCatching {
      val arr = JSONArray(raw)
      buildSet {
        for (i in 0 until arr.length()) {
          val v = arr.optString(i).trim()
          if (v.isNotEmpty()) add(v)
        }
      }
    }.getOrDefault(emptySet())
  }

  private fun writeRawSet(context: Context, key: String, values: Set<String>) {
    val arr = JSONArray()
    values.forEach { arr.put(it) }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(key, arr.toString()).apply()
  }
}
