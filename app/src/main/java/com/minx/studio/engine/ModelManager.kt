package com.minx.studio.engine

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object ModelManager {

    /**
     * Fetches ALL available models dynamically from whatever API key the user provides.
     * No hardcoded model names or forced filtering—every model returned by the key is shown.
     * Users can reorder (Move Up / Move Down / Set as First) or delete models from Settings.
     */
    fun fetchAllModelsForKey(apiKey: String, customBaseUrl: String = ""): Result<List<String>> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return Result.failure(IllegalArgumentException("API Key is empty"))
        }

        val isGeminiKey = customBaseUrl.isBlank() &&
            (cleanKey.startsWith("AIza") || cleanKey.contains("gemini", ignoreCase = true))

        return try {
            val models = if (isGeminiKey || customBaseUrl.contains("generativelanguage.googleapis.com")) {
                fetchGeminiModels(cleanKey)
            } else {
                val baseUrl = customBaseUrl.ifBlank { "https://openrouter.ai/api/v1" }.trimEnd('/')
                fetchOpenAiCompatibleModels(baseUrl, cleanKey)
            }

            if (models.isEmpty()) {
                Result.failure(Exception("No models returned for this API key"))
            } else {
                Result.success(models.distinct())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchGeminiModels(apiKey: String): List<String> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
        }

        if (conn.responseCode !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP ${conn.responseCode}"
            throw Exception("API Error (${conn.responseCode}): $err")
        }

        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val arr = json.optJSONArray("models") ?: return emptyList()

        val result = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val methods = obj.optJSONArray("supportedGenerationMethods")
            var supportsGenerate = false
            if (methods != null) {
                for (m in 0 until methods.length()) {
                    if (methods.optString(m) == "generateContent") {
                        supportsGenerate = true
                        break
                    }
                }
            }
            if (!supportsGenerate) continue

            val rawName = obj.optString("name").removePrefix("models/").trim()
            if (rawName.isNotBlank()) {
                result.add(rawName)
            }
        }
        return result
    }

    private fun fetchOpenAiCompatibleModels(baseUrl: String, apiKey: String): List<String> {
        val url = if (baseUrl.endsWith("/models")) baseUrl else "$baseUrl/models"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 15000
            readTimeout = 15000
        }

        if (conn.responseCode !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP ${conn.responseCode}"
            throw Exception("API Error (${conn.responseCode}): $err")
        }

        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val data = json.optJSONArray("data") ?: return emptyList()

        val result = mutableListOf<String>()
        for (i in 0 until data.length()) {
            val obj = data.getJSONObject(i)
            val id = obj.optString("id").trim()
            if (id.isNotBlank()) {
                result.add(id)
            }
        }
        return result
    }

    fun getDisplayName(modelId: String): String {
        return modelId
            .substringAfterLast("/")
            .replace(":free", " (Free)")
            .replace("-", " ")
            .split(" ")
            .joinToString(" ") { word ->
                if (word.isEmpty()) word
                else word.replaceFirstChar { it.uppercase() }
            }
    }
}
