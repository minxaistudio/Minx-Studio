package com.minx.studio.engine

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class BuildMode(val label: String, val subtitle: String, val badge: String) {
    PLUGIN("Plugin Mode", "All-in-One 1.21+ / 1.26.x", "PLUGIN"),
    APP("App Mode", "Compose APK", "APP"),
    SCRIPT("Script Mode", "index.html / install.sh", "SCRIPT"),
    LAUNCHER("Launcher Mode", "Custom MC Launcher", "LAUNCHER")
}

enum class LogLevel {
    INFO, API, OK, WARN, ERR, BUILD
}

data class LogEntry(
    val id: String = UUID.randomUUID().toString(),
    val time: String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
    val level: LogLevel,
    val message: String
)

data class ProjectItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mode: BuildMode,
    val prompt: String,
    val modelUsed: String,
    val repoName: String = "",
    val repoUrl: String = "",
    val status: String = "Success", // Success, Error, Building
    val versionTarget: String = "All-in-One 1.21+ to 1.26.x",
    val platformTarget: String = "Paper / Spigot / Purpur",
    val scriptType: String = "index.html",
    val fullLog: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val filesJson: String = "[]" // JSON array of {path, content}
)

data class StudioSettings(
    val apiKey: String = "",
    val apiBaseUrl: String = "",
    val githubToken: String = "",
    val githubOwner: String = "",
    val selectedModel: String = "gemini-4-helium",
    val fetchedModels: List<String> = emptyList(),
    val autoFallback: Boolean = true,
    val timeoutMinutes: Int = 5,
    val themePresetId: String = "nebula_violet",
    val accentColorHex: String = "#EC4899",
    val liquidColorHex: String = "#C084FC",
    val animatedOrbs: Boolean = true,
    val customLogoUri: String = ""
)

class StudioPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("minx_studio_prefs", Context.MODE_PRIVATE)

    fun saveSettings(s: StudioSettings) {
        val modelsArr = JSONArray()
        s.fetchedModels.forEach { modelsArr.put(it) }

        prefs.edit()
            .putString("api_key", s.apiKey)
            .putString("api_base_url", s.apiBaseUrl)
            .putString("github_token", s.githubToken)
            .putString("github_owner", s.githubOwner)
            .putString("selected_model", s.selectedModel)
            .putString("fetched_models", modelsArr.toString())
            .putBoolean("auto_fallback", s.autoFallback)
            .putInt("timeout_minutes", s.timeoutMinutes.coerceIn(1, 60))
            .putString("theme_preset_id", s.themePresetId)
            .putString("accent_color_hex", s.accentColorHex)
            .putString("liquid_color_hex", s.liquidColorHex)
            .putBoolean("animated_orbs", s.animatedOrbs)
            .putString("custom_logo_uri", s.customLogoUri)
            .apply()
    }

    fun loadSettings(): StudioSettings {
        val modelsJson = prefs.getString("fetched_models", "[]") ?: "[]"
        val modelsList = mutableListOf<String>()
        try {
            val arr = JSONArray(modelsJson)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i)
                if (item.isNotBlank()) modelsList.add(item)
            }
        } catch (_: Exception) {
        }

        return StudioSettings(
            apiKey = prefs.getString("api_key", "") ?: "",
            apiBaseUrl = prefs.getString("api_base_url", "") ?: "",
            githubToken = prefs.getString("github_token", "") ?: "",
            githubOwner = prefs.getString("github_owner", "") ?: "",
            selectedModel = prefs.getString("selected_model", "gemini-4-helium") ?: "gemini-4-helium",
            fetchedModels = modelsList,
            autoFallback = prefs.getBoolean("auto_fallback", true),
            timeoutMinutes = prefs.getInt("timeout_minutes", 5),
            themePresetId = prefs.getString("theme_preset_id", "nebula_violet") ?: "nebula_violet",
            accentColorHex = prefs.getString("accent_color_hex", "#EC4899") ?: "#EC4899",
            liquidColorHex = prefs.getString("liquid_color_hex", "#C084FC") ?: "#C084FC",
            animatedOrbs = prefs.getBoolean("animated_orbs", true),
            customLogoUri = prefs.getString("custom_logo_uri", "") ?: ""
        )
    }

    fun saveProjects(projects: List<ProjectItem>) {
        val arr = JSONArray()
        projects.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("mode", p.mode.name)
                put("prompt", p.prompt)
                put("modelUsed", p.modelUsed)
                put("repoName", p.repoName)
                put("repoUrl", p.repoUrl)
                put("status", p.status)
                put("versionTarget", p.versionTarget)
                put("platformTarget", p.platformTarget)
                put("scriptType", p.scriptType)
                put("fullLog", p.fullLog)
                put("createdAt", p.createdAt)
                put("filesJson", p.filesJson)
            }
            arr.put(obj)
        }
        prefs.edit().putString("projects_list", arr.toString()).apply()
    }

    fun loadProjects(): List<ProjectItem> {
        val raw = prefs.getString("projects_list", "[]") ?: "[]"
        val list = mutableListOf<ProjectItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val modeName = obj.optString("mode", BuildMode.PLUGIN.name)
                val mode = try {
                    BuildMode.valueOf(modeName)
                } catch (_: Exception) {
                    BuildMode.PLUGIN
                }
                list.add(
                    ProjectItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.optString("name", "Untitled"),
                        mode = mode,
                        prompt = obj.optString("prompt", ""),
                        modelUsed = obj.optString("modelUsed", "gemini-4-helium"),
                        repoName = obj.optString("repoName", ""),
                        repoUrl = obj.optString("repoUrl", ""),
                        status = obj.optString("status", "Success"),
                        versionTarget = obj.optString("versionTarget", "All-in-One 1.21+ to 1.26.x"),
                        platformTarget = obj.optString("platformTarget", "Paper / Spigot / Purpur"),
                        scriptType = obj.optString("scriptType", "index.html"),
                        fullLog = obj.optString("fullLog", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        filesJson = obj.optString("filesJson", "[]")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }
}
