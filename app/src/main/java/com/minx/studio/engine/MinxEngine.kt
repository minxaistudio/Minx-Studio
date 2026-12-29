package com.minx.studio.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class GeneratedFile(val path: String, val content: String)

object MinxEngine {

    /**
     * Calls the AI model with customizable timeout (in minutes) and smart Auto-Fallback.
     * Uses the user's exact saved model order from Settings.
     * Automatically switches to the next model on HTTP 429, 503, 524, or timeout.
     */
    fun generateProjectWithFallback(
        settings: StudioSettings,
        mode: BuildMode,
        projectName: String,
        prompt: String,
        versionTarget: String,
        platformTarget: String,
        scriptType: String,
        existingRepoSummary: String = "",
        onLog: (LogLevel, String) -> Unit
    ): Result<Pair<String, List<GeneratedFile>>> {
        val cleanKey = settings.apiKey.trim()
        if (cleanKey.isBlank()) {
            return Result.failure(IllegalArgumentException("API Key missing! Add it in Settings."))
        }

        val candidates = if (settings.fetchedModels.isNotEmpty()) {
            val selected = settings.selectedModel
            val ordered = mutableListOf<String>()
            if (selected.isNotBlank() && settings.fetchedModels.contains(selected)) {
                ordered.add(selected)
            }
            settings.fetchedModels.forEach { if (!ordered.contains(it)) ordered.add(it) }
            if (settings.autoFallback) ordered else listOf(ordered.first())
        } else {
            listOf(settings.selectedModel.ifBlank { "gemini-4-helium" })
        }

        val timeoutMs = (settings.timeoutMinutes.coerceIn(1, 60)) * 60 * 1000
        val systemPrompt = buildSystemPrompt(
            mode = mode,
            projectName = projectName,
            versionTarget = versionTarget,
            platformTarget = platformTarget,
            scriptType = scriptType,
            existingRepoSummary = existingRepoSummary
        )

        var lastError: Exception = Exception("All models failed")
        for ((index, modelId) in candidates.withIndex()) {
            onLog(LogLevel.API, "Calling [$modelId] (Timeout:${settings.timeoutMinutes} min)...")
            val attempt = callModelApi(
                apiKey = cleanKey,
                customBaseUrl = settings.apiBaseUrl,
                modelId = modelId,
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                timeoutMs = timeoutMs
            )

            if (attempt.isSuccess) {
                val rawText = attempt.getOrThrow()
                val files = parseGeneratedFiles(rawText, mode, projectName, scriptType)
                if (files.isNotEmpty()) {
                    onLog(LogLevel.OK, "Generated ${files.size} file(s) using$modelId")
                    return Result.success(Pair(modelId, files))
                } else {
                    lastError = Exception("Model $modelId returned empty or invalid file format")
                    onLog(LogLevel.WARN, lastError.message ?: "Invalid output")
                }
            } else {
                val err = attempt.exceptionOrNull() ?: Exception("Unknown error")
                lastError = if (err is Exception) err else Exception(err.message)
                val msg = lastError.message ?: ""
                val isRetryable = msg.contains("429") || msg.contains("503") ||
                    msg.contains("524") || msg.contains("timeout", ignoreCase = true)

                if (settings.autoFallback && index < candidates.lastIndex && isRetryable) {
                    onLog(LogLevel.WARN, "[$modelId] hit limit/timeout ($msg). Switching to next model...")
                    continue
                } else {
                    onLog(LogLevel.ERR, "[$modelId] failed:$msg")
                    if (!settings.autoFallback) break
                }
            }
        }

        return Result.failure(lastError)
    }

    private fun buildSystemPrompt(
        mode: BuildMode,
        projectName: String,
        versionTarget: String,
        platformTarget: String,
        scriptType: String,
        existingRepoSummary: String
    ): String {
        val repoContext = if (existingRepoSummary.isNotBlank()) {
            "\nEXISTING REPOSITORY CONTEXT (Update/Improve this):\n$existingRepoSummary\n"
        } else ""

        val modeRules = when (mode) {
            BuildMode.PLUGIN -> """
                Generate a complete Minecraft Java Plugin/Mod project named "$projectName".
                Target Versions: $versionTarget
                Target Platforms: $platformTarget
                Include pom.xml (or build.gradle), plugin.yml / mods.toml, main class, and GitHub Actions workflow (.github/workflows/build.yml) that builds the .jar artifact.
            """.trimIndent()
            BuildMode.APP -> """
                Generate a complete Android Jetpack Compose app project named "$projectName".
                Include permanent auto-generated keystore signing in .github/workflows/build.yml,
                custom APK output name "$projectName.apk", settings.gradle.kts, build.gradle.kts, app/build.gradle.kts, AndroidManifest.xml, and MainActivity.kt.
            """.trimIndent()
            BuildMode.SCRIPT -> """
                Generate a complete, clean "$scriptType" project named "$projectName" (e.g., single-file index.html, install.sh, or Python/JS script).
                Ensure it is ready to run directly with zero placeholders.
            """.trimIndent()
            BuildMode.LAUNCHER -> """
                Generate a lightweight Android Minecraft Java Launcher module named "$projectName" with Compose UI,
                GitHub Actions APK workflow, auto-keystore signing, and custom APK name "$projectName.apk".
            """.trimIndent()
        }

        return """
            You are Minx Studio Code Engine. Output ONLY a valid JSON object matching this exact schema (no markdown fences, no commentary):
            {
              "files": [
                { "path": "relative/path/to/file.ext", "content": "full file content" }
              ]
            }
            $modeRules$repoContext
        """.trimIndent()
    }

    private fun callModelApi(
        apiKey: String,
        customBaseUrl: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        timeoutMs: Int
    ): Result<String> {
        val isGemini = customBaseUrl.isBlank() &&
            (apiKey.startsWith("AIza") || modelId.contains("gemini", ignoreCase = true))

        return try {
            if (isGemini || customBaseUrl.contains("generativelanguage.googleapis.com")) {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 20000
                    readTimeout = timeoutMs
                    doOutput = true
                }
                val payload = JSONObject().apply {
                    put("systemInstruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                    })
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                    }))
                }
                conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
                    return Result.failure(Exception("HTTP $code:$err"))
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val text = JSONObject(body)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text") ?: ""
                Result.success(text)
            } else {
                val baseUrl = customBaseUrl.ifBlank { "https://openrouter.ai/api/v1" }.trimEnd('/')
                val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 20000
                    readTimeout = timeoutMs
                    doOutput = true
                }
                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
                val payload = JSONObject().apply {
                    put("model", modelId)
                    put("messages", messages)
                }
                conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
                    return Result.failure(Exception("HTTP $code:$err"))
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val text = JSONObject(body)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content") ?: ""
                Result.success(text)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseGeneratedFiles(
        rawText: String,
        mode: BuildMode,
        projectName: String,
        scriptType: String
    ): List<GeneratedFile> {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val files = mutableListOf<GeneratedFile>()
        try {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start != -1 && end > start) {
                val json = JSONObject(cleaned.substring(start, end + 1))
                val arr = json.optJSONArray("files")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val path = obj.optString("path").trim()
                        val content = obj.optString("content")
                        if (path.isNotBlank()) files.add(GeneratedFile(path, content))
                    }
                }
            }
        } catch (_: Exception) {
        }
        // Fallback: save raw output as single file if JSON parsing fails
        if (files.isEmpty() && rawText.isNotBlank()) {
            val fallbackName = when (mode) {
                BuildMode.SCRIPT -> scriptType.ifBlank { "index.html" }
                else -> "${projectName.replace(" ", "_")}_output.txt"
            }
            files.add(GeneratedFile(fallbackName, rawText))
        }
        return files
    }

    /**
     * Fetches the file tree summary of an existing GitHub repo for the Repo Analyzer / Update flow.
     */
    fun fetchGitHubRepoSummary(token: String, owner: String, repo: String): Result<String> {
        return try {
            val url = "[https://api.github.com/repos/$owner/$repo/git/trees/HEAD?recursive=1](https://api.github.com/repos/$owner/$repo/git/trees/HEAD?recursive=1)"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 15000
            }
            if (conn.responseCode !in 200..299) {
                return Result.failure(Exception("GitHub HTTP ${conn.responseCode}"))
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val tree = JSONObject(body).optJSONArray("tree") ?: return Result.success("Empty repo")
            val paths = mutableListOf<String>()
            for (i in 0 until tree.length().coerceAtMost(80)) {
                val p = tree.getJSONObject(i).optString("path")
                if (p.isNotBlank()) paths.add(p)
            }
            Result.success(paths.joinToString("\n"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Verifies a GitHub Personal Access Token and returns the username.
     */
    fun verifyGitHubToken(token: String): Result<String> {
        return try {
            val conn = (URL("[https://api.github.com/user](https://api.github.com/user)").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 15000
                readTimeout = 15000
            }
            if (conn.responseCode !in 200..299) {
                return Result.failure(Exception("Invalid PAT (HTTP ${conn.responseCode})"))
            }
            val login = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optString("login")
            Result.success(login)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pushes generated files to a GitHub repository.
     */
    fun pushFilesToGitHub(
        token: String,
        owner: String,
        repo: String,
        files: List<GeneratedFile>,
        onLog: (LogLevel, String) -> Unit
    ): Result<String> {
        return try {
            val cleanToken = token.trim()
            val cleanOwner = owner.trim()
            val cleanRepo = repo.trim().replace(" ", "-")
            for (file in files) {
                val encoded = Base64.getEncoder().encodeToString(file.content.toByteArray(Charsets.UTF_8))
                val apiUrl = "[https://api.github.com/repos/$cleanOwner/$cleanRepo/contents/$](https://api.github.com/repos/$cleanOwner/$cleanRepo/contents/$){file.path}"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    setRequestProperty("Authorization", "Bearer $cleanToken")
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                val payload = JSONObject().apply {
                    put("message", "Minx Studio build: ${file.path}")
                    put("content", encoded)
                }
                conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
                if (conn.responseCode in 200..299) {
                    onLog(LogLevel.OK, "Pushed ${file.path}")
                } else {
                    onLog(LogLevel.WARN, "Skipped ${file.path} (HTTP ${conn.responseCode})")
                }
            }
            Result.success("[https://github.com/$cleanOwner/$cleanRepo](https://github.com/$cleanOwner/$cleanRepo)")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Creates a downloadable .ZIP file from a project's filesJson inside the app's Downloads/cache folder.
     */
    fun exportProjectZip(context: Context, project: ProjectItem): Result<File> {
        return try {
            val safeName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val outDir = context.getExternalFilesDir(null) ?: context.cacheDir
            val zipFile = File(outDir, "$safeName.zip")
            val arr = JSONArray(project.filesJson)
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val path = obj.optString("path").ifBlank { "file_$i.txt" }
                    val content = obj.optString("content")
                    zos.putNextEntry(ZipEntry(path))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }
            Result.success(zipFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun filesToJson(files: List<GeneratedFile>): String {
        val arr = JSONArray()
        files.forEach {
            arr.put(JSONObject().put("path", it.path).put("content", it.content))
        }
        return arr.toString()
    }
}
