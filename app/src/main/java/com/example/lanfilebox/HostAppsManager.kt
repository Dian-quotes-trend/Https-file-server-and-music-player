package com.example.lanfilebox

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class LaunchableAppInfo(
  val label: String,
  val packageName: String,
  val isSystem: Boolean,
)

object HostAppsManager {

  @Volatile private var testApps: List<LaunchableAppInfo>? = null
  @Volatile private var testLaunchHandler: ((packageName: String) -> Pair<Int, String>)? = null

  fun getInstalledAppsJson(
    context: Context,
    query: String = "",
    includeSystem: Boolean = true,
  ): String {
    val q = query.trim().lowercase(Locale.US)
    val allApps = testApps ?: queryLaunchableApps(context)
    val filtered =
      allApps
        .filter { app ->
          if (!includeSystem && app.isSystem) return@filter false
          if (q.isEmpty()) true
          else {
            app.label.lowercase(Locale.US).contains(q) ||
              app.packageName.lowercase(Locale.US).contains(q)
          }
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })

    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("total", allApps.size)
    obj.put("count", filtered.size)
    val arr = JSONArray()
    for (app in filtered) {
      val aObj = JSONObject()
      aObj.put("label", app.label)
      aObj.put("packageName", app.packageName)
      aObj.put("isSystem", app.isSystem)
      arr.put(aObj)
    }
    obj.put("apps", arr)
    return obj.toString()
  }

  fun launchApp(context: Context, rawPackageName: String): Pair<Int, String> {
    val pkg = rawPackageName.trim()
    if (pkg.isEmpty()) {
      return 400 to errorJson("Package name is required.")
    }

    val handler = testLaunchHandler
    if (handler != null) {
      return handler.invoke(pkg)
    }

    val knownTestApps = testApps
    if (knownTestApps != null) {
      val match = knownTestApps.firstOrNull { it.packageName == pkg }
        ?: return 404 to errorJson("App not found on host device.")
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("packageName", match.packageName)
      obj.put("label", match.label)
      obj.put("message", "Launched ${match.label}.")
      return 200 to obj.toString()
    }

    return runCatching {
      val pm = context.packageManager
      val launchIntent = pm.getLaunchIntentForPackage(pkg)
        ?: return 404 to errorJson("Launchable app not found: $pkg")
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      context.startActivity(launchIntent)
      val label =
        runCatching {
          val info = pm.getApplicationInfo(pkg, 0)
          pm.getApplicationLabel(info).toString().ifBlank { pkg }
        }.getOrDefault(pkg)
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("packageName", pkg)
      obj.put("label", label)
      obj.put("message", "Launched $label.")
      200 to obj.toString()
    }.getOrElse { ex ->
      500 to errorJson(ex.message ?: "Failed to launch app.")
    }
  }

  private fun queryLaunchableApps(context: Context): List<LaunchableAppInfo> {
    return runCatching {
      val pm = context.packageManager
      val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
      val resolved = pm.queryIntentActivities(intent, 0)
      val seen = HashSet<String>()
      val result = ArrayList<LaunchableAppInfo>(resolved.size)
      for (info in resolved) {
        val pkg = info.activityInfo?.packageName.orEmpty()
        if (pkg.isBlank() || !seen.add(pkg)) continue
        val label = info.loadLabel(pm).toString().ifBlank { pkg }
        val flags = info.activityInfo?.applicationInfo?.flags ?: 0
        val isSys = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
        result.add(LaunchableAppInfo(label = label, packageName = pkg, isSystem = isSys))
      }
      result
    }.getOrDefault(emptyList())
  }

  private fun errorJson(message: String): String {
    val obj = JSONObject()
    obj.put("ok", false)
    obj.put("error", message)
    return obj.toString()
  }

  fun setTestApps(apps: List<LaunchableAppInfo>) {
    testApps = apps
  }

  fun setTestLaunchHandler(handler: ((packageName: String) -> Pair<Int, String>)?) {
    testLaunchHandler = handler
  }

  fun resetForTest() {
    testApps = null
    testLaunchHandler = null
  }
}
