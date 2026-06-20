package com.marshall.focuslauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class TimedApp(
    val packageName: String,
    val label: String,
    val limitSeconds: Int,
    var usedSeconds: Int = 0,
    var blocked: Boolean = false
)

data class EmergencyApp(
    val packageName: String,
    val label: String
)

/**
 * Persists configuration + the live session.
 *
 * Config (set once in Setup):
 *   - timedConfig: the candidate timed apps with their limits (e.g. Insta 5, YT 5, Photos 5)
 *   - emergency:   always-allowed apps (WhatsApp, Camera, GPay...)
 *
 * Session (chosen on slide 1 after each unlock):
 *   - sessionActive: are we mid-session?
 *   - the chosen subset lives in 'timed' with live usedSeconds/blocked
 */
object Store {
    private const val PREFS = "focuslauncher"
    private const val K_TIMED_CFG = "timed_cfg"   // configured candidates
    private const val K_TIMED = "timed"           // chosen for this session
    private const val K_EMERG = "emergency"
    private const val K_SESSION = "session_active"

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---- configured candidate timed apps ----
    fun loadTimedConfig(c: Context): MutableList<TimedApp> = readTimed(c, K_TIMED_CFG)
    fun saveTimedConfig(c: Context, list: List<TimedApp>) = writeTimed(c, K_TIMED_CFG, list)

    // ---- chosen-for-session timed apps (with live counters) ----
    fun loadSessionTimed(c: Context): MutableList<TimedApp> = readTimed(c, K_TIMED)
    fun saveSessionTimed(c: Context, list: List<TimedApp>) = writeTimed(c, K_TIMED, list)

    // ---- emergency apps ----
    fun loadEmergency(c: Context): MutableList<EmergencyApp> {
        val arr = JSONArray(p(c).getString(K_EMERG, "[]") ?: "[]")
        val out = mutableListOf<EmergencyApp>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(EmergencyApp(o.getString("pkg"), o.getString("label")))
        }
        return out
    }
    fun saveEmergency(c: Context, list: List<EmergencyApp>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("pkg", it.packageName).put("label", it.label)) }
        p(c).edit().putString(K_EMERG, arr.toString()).apply()
    }

    // ---- session flag ----
    fun isSessionActive(c: Context) = p(c).getBoolean(K_SESSION, false)
    fun setSessionActive(c: Context, on: Boolean) =
        p(c).edit().putBoolean(K_SESSION, on).apply()

    /** Begin a session from chosen packages: copy limits from config, reset counters. */
    fun startSession(c: Context, chosenPkgs: List<String>) {
        val cfg = loadTimedConfig(c).associateBy { it.packageName }
        val chosen = chosenPkgs.mapNotNull { cfg[it] }
            .map { it.copy(usedSeconds = 0, blocked = false) }
        saveSessionTimed(c, chosen)
        setSessionActive(c, true)
    }

    fun endSession(c: Context) {
        saveSessionTimed(c, emptyList())
        setSessionActive(c, false)
    }

    private fun readTimed(c: Context, key: String): MutableList<TimedApp> {
        val arr = JSONArray(p(c).getString(key, "[]") ?: "[]")
        val out = mutableListOf<TimedApp>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(TimedApp(
                o.getString("pkg"), o.getString("label"), o.getInt("limit"),
                o.optInt("used", 0), o.optBoolean("blocked", false)
            ))
        }
        return out
    }
    private fun writeTimed(c: Context, key: String, list: List<TimedApp>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("pkg", it.packageName).put("label", it.label)
                .put("limit", it.limitSeconds).put("used", it.usedSeconds)
                .put("blocked", it.blocked))
        }
        p(c).edit().putString(key, arr.toString()).apply()
    }

    // ---- wallpaper ----
    private const val K_WALLPAPER = "wallpaper_path"

    /** Returns the saved wallpaper file path, or null to use the default gradient. */
    fun getWallpaperPath(c: Context): String? = p(c).getString(K_WALLPAPER, null)

    fun setWallpaperPath(c: Context, path: String?) {
        p(c).edit().putString(K_WALLPAPER, path).apply()
    }

    // ---- live debug status (written by MonitorService each cycle) ----
    private const val K_DEBUG = "debug_status"
    fun setDebug(c: Context, s: String) = p(c).edit().putString(K_DEBUG, s).apply()
    fun getDebug(c: Context): String = p(c).getString(K_DEBUG, "service not started") ?: ""
}
