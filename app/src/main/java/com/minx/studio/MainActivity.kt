package com.minx.studio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minx.studio.engine.BuildMode
import com.minx.studio.engine.LogEntry
import com.minx.studio.engine.LogLevel
import com.minx.studio.engine.MinxEngine
import com.minx.studio.engine.ModelManager
import com.minx.studio.engine.ProjectItem
import com.minx.studio.engine.StudioPrefs
import com.minx.studio.engine.StudioSettings
import com.minx.studio.ui.StudioThemes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MinxStudioApp()
        }
    }
}

@Composable
fun MinxStudioApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { StudioPrefs(context) }

    var settings by remember { mutableStateOf(prefs.loadSettings()) }
    val projects = remember {
        mutableStateListOf<ProjectItem>().apply { addAll(prefs.loadProjects()) }
    }
    val logs = remember {
        mutableStateListOf(
            LogEntry(level = LogLevel.INFO, message = "Minx Studio initialized."),
            LogEntry(level = LogLevel.INFO, message = "Dynamic Model Discovery & Auto-Fallback ready.")
        )
    }

    var showSplash by remember { mutableStateOf(true) }
    var currentTab by remember { mutableIntStateOf(0) } // 0=Build, 1=Projects, 2=Logs, 3=Settings

    // Build tab state (shared so Projects -> Update can autofill directly)
    var selectedMode by remember { mutableStateOf(BuildMode.PLUGIN) }
    var projectName by remember { mutableStateOf("") }
    var repoName by remember { mutableStateOf("") }
    var promptText by remember { mutableStateOf("") }
    var versionTarget by remember { mutableStateOf("All-in-One 1.21+ to 1.26.x") }
    var platformTarget by remember { mutableStateOf("Paper / Spigot / Purpur") }
    var scriptType by remember { mutableStateOf("index.html") }
    var isBuilding by remember { mutableStateOf(false) }

    // Log dialog for Project 3-dot menu
    var logDialogProject by remember { mutableStateOf<ProjectItem?>(null) }

    val theme = StudioThemes.byId(settings.themePresetId)
    val accentColor = StudioThemes.parseHexColor(settings.accentColorHex, Color(0xFFEC4899))
    val liquidColor = StudioThemes.parseHexColor(settings.liquidColorHex, Color(0xFFC084FC))

    fun addLog(level: LogLevel, message: String) {
        logs.add(0, LogEntry(level = level, message = message))
        if (logs.size > 300) logs.removeAt(logs.lastIndex)
    }

    LaunchedEffect(showSplash) {
        if (showSplash) {
            delay(2100)
            showSplash = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(theme.bgTop, theme.bgBottom))
            )
    ) {
        AnimatedVisibility(
            visible = !showSplash,
            enter = fadeIn(tween(450)),
            exit = fadeOut(tween(300))
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(
                        containerColor = theme.bgBottom.copy(alpha = 0.94f),
                        tonalElevation = 0.dp
                    ) {
                        val navItems = listOf(
                            Triple(0, "Build", Icons.Default.Build),
                            Triple(1, "Projects", Icons.Default.Folder),
                            Triple(2, "Logs", Icons.Default.Terminal),
                            Triple(3, "Settings", Icons.Default.Settings)
                        )
                        navItems.forEach { (idx, label, icon) ->
                            NavigationBarItem(
                                selected = currentTab == idx,
                                onClick = { currentTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = accentColor,
                                    selectedTextColor = accentColor,
                                    unselectedIconColor = Color.Gray,
                                    unselectedTextColor = Color.Gray,
                                    indicatorColor = accentColor.copy(alpha = 0.16f)
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        0 -> BuildScreen(
                            settings = settings,
                            themeCardBg = theme.cardBg,
                            themeBorder = theme.cardBorder,
                            accentColor = accentColor,
                            liquidColor = liquidColor,
                            selectedMode = selectedMode,
                            onModeChange = { selectedMode = it },
                            projectName = projectName,
                            onProjectNameChange = { projectName = it },
                            repoName = repoName,
                            onRepoNameChange = { repoName = it },
                            promptText = promptText,
                            onPromptChange = { promptText = it },
                            versionTarget = versionTarget,
                            onVersionChange = { versionTarget = it },
                            platformTarget = platformTarget,
                            onPlatformChange = { platformTarget = it },
                            scriptType = scriptType,
                            onScriptTypeChange = { scriptType = it },
                            isBuilding = isBuilding,
                            onStartBuild = {
                                if (projectName.isBlank() || promptText.isBlank()) {
                                    Toast.makeText(context, "Enter Project Name & Prompt", Toast.LENGTH_SHORT).show()
                                    return@BuildScreen
                                }
                                if (settings.apiKey.isBlank()) {
                                    Toast.makeText(context, "Add your API Key in Settings first", Toast.LENGTH_SHORT).show()
                                    currentTab = 3
                                    return@BuildScreen
                                }

                                isBuilding = true
                                val currentLogBuffer = StringBuilder()
                                fun record(level: LogLevel, msg: String) {
                                    addLog(level, msg)
                                    val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                                    currentLogBuffer.append("[$ts] [$level] $msg\n")
                                }

                                scope.launch {
                                    record(LogLevel.BUILD, "Starting ${selectedMode.label} build for '$projectName'...")
                                    var repoSummary = ""
                                    if (repoName.isNotBlank() && settings.githubOwner.isNotBlank()) {
                                        record(LogLevel.INFO, "Analyzing repo ${settings.githubOwner}/$repoName...")
                                        val summaryRes = withContext(Dispatchers.IO) {
                                            MinxEngine.fetchGitHubRepoSummary(
                                                settings.githubToken,
                                                settings.githubOwner,
                                                repoName.trim()
                                            )
                                        }
                                        if (summaryRes.isSuccess) {
                                            repoSummary = summaryRes.getOrDefault("")
                                            record(LogLevel.OK, "Repo context loaded.")
                                        }
                                    }

                                    val buildResult = withContext(Dispatchers.IO) {
                                        MinxEngine.generateProjectWithFallback(
                                            settings = settings,
                                            mode = selectedMode,
                                            projectName = projectName.trim(),
                                            prompt = promptText.trim(),
                                            versionTarget = versionTarget,
                                            platformTarget = platformTarget,
                                            scriptType = scriptType,
                                            existingRepoSummary = repoSummary,
                                            onLog = { lvl, msg -> record(lvl, msg) }
                                        )
                                    }

                                    if (buildResult.isSuccess) {
                                        val (usedModel, files) = buildResult.getOrThrow()
                                        var pushedUrl = ""
                                        if (settings.githubToken.isNotBlank() &&
                                            settings.githubOwner.isNotBlank() &&
                                            repoName.isNotBlank()
                                        ) {
                                            record(LogLevel.INFO, "Pushing ${files.size} file(s) to GitHub...")
                                            val pushRes = withContext(Dispatchers.IO) {
                                                MinxEngine.pushFilesToGitHub(
                                                    token = settings.githubToken,
                                                    owner = settings.githubOwner,
                                                    repo = repoName.trim(),
                                                    files = files,
                                                    onLog = { lvl, msg -> record(lvl, msg) }
                                                )
                                            }
                                            if (pushRes.isSuccess) {
                                                pushedUrl = pushRes.getOrDefault("")
                                                record(LogLevel.OK, "Pushed to $pushedUrl")
                                            }
                                        }

                                        val newProject = ProjectItem(
                                            name = projectName.trim(),
                                            mode = selectedMode,
                                            prompt = promptText.trim(),
                                            modelUsed = usedModel,
                                            repoName = repoName.trim(),
                                            repoUrl = pushedUrl,
                                            status = "Success",
                                            versionTarget = versionTarget,
                                            platformTarget = platformTarget,
                                            scriptType = scriptType,
                                            fullLog = currentLogBuffer.toString(),
                                            filesJson = MinxEngine.filesToJson(files)
                                        )
                                        projects.add(0, newProject)
                                        prefs.saveProjects(projects)
                                        record(LogLevel.OK, "Project '$projectName' saved to Projects tab.")
                                        Toast.makeText(context, "Build Success!", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val errMsg = buildResult.exceptionOrNull()?.message ?: "Build failed"
                                        record(LogLevel.ERR, errMsg)
                                        val failedProject = ProjectItem(
                                            name = projectName.trim(),
                                            mode = selectedMode,
                                            prompt = promptText.trim(),
                                            modelUsed = settings.selectedModel,
                                            repoName = repoName.trim(),
                                            status = "Error",
                                            versionTarget = versionTarget,
                                            platformTarget = platformTarget,
                                            scriptType = scriptType,
                                            fullLog = currentLogBuffer.toString()
                                        )
                                        projects.add(0, failedProject)
                                        prefs.saveProjects(projects)
                                        Toast.makeText(context, "Build Error: $errMsg", Toast.LENGTH_LONG).show()
                                    }
                                    isBuilding = false
                                }
                            }
                        )

                        1 -> ProjectsScreen(
                            projects = projects,
                            themeCardBg = theme.cardBg,
                            themeBorder = theme.cardBorder,
                            accentColor = accentColor,
                            onViewLog = { logDialogProject = it },
                            onDownloadZip = { proj ->
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        MinxEngine.exportProjectZip(context, proj)
                                    }
                                    if (res.isSuccess) {
                                        val file = res.getOrThrow()
                                        addLog(LogLevel.OK, "ZIP saved: ${file.absolutePath}")
                                        Toast.makeText(context, "ZIP saved: ${file.name}", Toast.LENGTH_LONG).show()
                                    } else {
                                        Toast.makeText(context, "ZIP failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onUpdateProject = { proj ->
                                selectedMode = proj.mode
                                projectName = proj.name
                                repoName = proj.repoName
                                promptText = proj.prompt
                                versionTarget = proj.versionTarget
                                platformTarget = proj.platformTarget
                                scriptType = proj.scriptType
                                currentTab = 0
                                addLog(LogLevel.INFO, "Loaded '${proj.name}' into Build tab for update.")
                                Toast.makeText(context, "Autofilled for Update!", Toast.LENGTH_SHORT).show()
                            },
                            onDeleteProject = { proj ->
                                projects.remove(proj)
                                prefs.saveProjects(projects)
                                Toast.makeText(context, "Project deleted", Toast.LENGTH_SHORT).show()
                            }
                        )

                        2 -> LogsScreen(
                            logs = logs,
                            themeCardBg = theme.cardBg,
                            themeBorder = theme.cardBorder,
                            accentColor = accentColor,
                            onClear = { logs.clear() },
                            onCopyAll = {
                                val text = logs.reversed().joinToString("\n") { "[${it.time}] [${it.level}] ${it.message}" }
                                copyToClipboard(context, "Minx Studio Logs", text)
                                Toast.makeText(context, "All logs copied", Toast.LENGTH_SHORT).show()
                            }
                        )

                        3 -> SettingsScreen(
                            settings = settings,
                            themeCardBg = theme.cardBg,
                            themeBorder = theme.cardBorder,
                            accentColor = accentColor,
                            liquidColor = liquidColor,
                            onUpdateSettings = { updated ->
                                settings = updated
                                prefs.saveSettings(updated)
                            },
                            onLog = { lvl, msg -> addLog(lvl, msg) },
                            onReplaySplash = { showSplash = true }
                        )
                    }
                }
            }
        }

        // Opening Logo / Custom Photo Splash Screen
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(500))
        ) {
            SplashScreen(
                customLogoUri = settings.customLogoUri,
                accentColor = accentColor,
                liquidColor = liquidColor,
                bgTop = theme.bgTop,
                bgBottom = theme.bgBottom
            )
        }

        // Project Log Viewer Dialog
        logDialogProject?.let { proj ->
            AlertDialog(
                onDismissRequest = { logDialogProject = null },
                containerColor = theme.bgTop,
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD1D5DB),
                title = { Text("${proj.name} - Build Log", fontWeight = FontWeight.Bold) },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = proj.fullLog.ifBlank { "No log recorded." },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF86EFAC)
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        copyToClipboard(context, "${proj.name} Log", proj.fullLog)
                        Toast.makeText(context, "Log copied!", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Copy Log", color = accentColor)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { logDialogProject = null }) {
                        Text("Close", color = Color.LightGray)
                    }
                }
            )
        }
    }
}

@Composable
fun SplashScreen(
    customLogoUri: String,
    accentColor: Color,
    liquidColor: Color,
    bgTop: Color,
    bgBottom: Color
) {
    val context = LocalContext.current
    val transition = rememberInfiniteTransition(label = "splash")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val bitmap = remember(customLogoUri) {
        if (customLogoUri.isBlank()) null
        else try {
            val uri = Uri.parse(customLogoUri)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        } catch (_: Exception) {
            null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(accentColor.copy(alpha = 0.35f), Color.Transparent)
                        )
                    )
                    .border(2.5.dp, liquidColor.copy(alpha = glowAlpha), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Minx Studio Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(122.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(122.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(accentColor, liquidColor))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MS",
                            fontSize = 44.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "Minx Studio",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "AI Code • Plugin • APK Builder",
                fontSize = 13.sp,
                color = liquidColor.copy(alpha = 0.9f),
                modifier = Modifier.alpha(glowAlpha)
            )
        }
    }
}

@Composable
fun BuildScreen(
    settings: StudioSettings,
    themeCardBg: Color,
    themeBorder: Color,
    accentColor: Color,
    liquidColor: Color,
    selectedMode: BuildMode,
    onModeChange: (BuildMode) -> Unit,
    projectName: String,
    onProjectNameChange: (String) -> Unit,
    repoName: String,
    onRepoNameChange: (String) -> Unit,
    promptText: String,
    onPromptChange: (String) -> Unit,
    versionTarget: String,
    onVersionChange: (String) -> Unit,
    platformTarget: String,
    onPlatformChange: (String) -> Unit,
    scriptType: String,
    onScriptTypeChange: (String) -> Unit,
    isBuilding: Boolean,
    onStartBuild: () -> Unit
) {
    val activeModelDisplay = if (settings.fetchedModels.isNotEmpty()) {
        ModelManager.getDisplayName(settings.selectedModel)
    } else {
        "No models fetched (Add Key in Settings)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Minx Studio",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Text(
            text = "Active Model: $activeModelDisplay • Timeout: ${settings.timeoutMinutes}m • Fallback: ${if (settings.autoFallback) "ON" else "OFF"}",
            fontSize = 11.sp,
            color = liquidColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Build Mode Selector
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BuildMode.entries) { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onModeChange(mode) },
                    label = { Text(mode.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.25f),
                        selectedLabelColor = Color.White,
                        labelColor = Color.LightGray
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        GlassCard(bg = themeCardBg, border = themeBorder) {
            OutlinedTextField(
                value = projectName,
                onValueChange = onProjectNameChange,
                label = { Text("Project Name") },
                placeholder = { Text("e.g. MinxClaimSystem") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = minxTextFieldColors(accentColor)
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = repoName,
                onValueChange = onRepoNameChange,
                label = { Text("GitHub Repo Name (optional for Auto-Push)") },
                placeholder = { Text("e.g. MinxClaimSystem") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = minxTextFieldColors(accentColor)
            )

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedMode) {
                BuildMode.PLUGIN -> {
                    OutlinedTextField(
                        value = versionTarget,
                        onValueChange = onVersionChange,
                        label = { Text("Minecraft Versions") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = minxTextFieldColors(accentColor)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = platformTarget,
                        onValueChange = onPlatformChange,
                        label = { Text("Platform (Paper / Spigot / Purpur / Fabric)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = minxTextFieldColors(accentColor)
                    )
                }
                BuildMode.SCRIPT -> {
                    OutlinedTextField(
                        value = scriptType,
                        onValueChange = onScriptTypeChange,
                        label = { Text("Script File Type") },
                        placeholder = { Text("index.html / install.sh / script.py") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = minxTextFieldColors(accentColor)
                    )
                }
                else -> {}
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = promptText,
                onValueChange = onPromptChange,
                label = { Text("Describe what to build or update") },
                placeholder = { Text("Write features, commands, UI style...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                colors = minxTextFieldColors(accentColor)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onStartBuild,
                enabled = !isBuilding,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                if (isBuilding) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Building with Auto-Fallback...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate & Build", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
fun ProjectsScreen(
    projects: List<ProjectItem>,
    themeCardBg: Color,
    themeBorder: Color,
    accentColor: Color,
    onViewLog: (ProjectItem) -> Unit,
    onDownloadZip: (ProjectItem) -> Unit,
    onUpdateProject: (ProjectItem) -> Unit,
    onDeleteProject: (ProjectItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Projects (${projects.size})",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (projects.isEmpty()) {
            GlassCard(bg = themeCardBg, border = themeBorder) {
                Text(
                    text = "No projects yet. Build something from the Build tab!",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(projects, key = { it.id }) { proj ->
                    var menuExpanded by remember { mutableStateOf(false) }

                    GlassCard(bg = themeCardBg, border = themeBorder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = proj.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "${proj.mode.badge} • ${proj.status} • ${proj.modelUsed}",
                                    color = if (proj.status == "Success") Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (proj.repoName.isNotBlank()) {
                                    Text(
                                        text = "Repo: ${proj.repoName}",
                                        color = Color.LightGray,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("View / Copy Log") },
                                        leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onViewLog(proj)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Download .ZIP") },
                                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onDownloadZip(proj)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Update Project") },
                                        leadingIcon = { Icon(Icons.Default.Update, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onUpdateProject(proj)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = Color(0xFFF87171)) },
                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFF87171)) },
                                        onClick = {
                                            menuExpanded = false
                                            onDeleteProject(proj)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogsScreen(
    logs: List<LogEntry>,
    themeCardBg: Color,
    themeBorder: Color,
    accentColor: Color,
    onClear: () -> Unit,
    onCopyAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Live Console", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Row {
                IconButton(onClick = onCopyAll) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = accentColor)
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear", tint = Color.LightGray)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        GlassCard(bg = themeCardBg, border = themeBorder, modifier = Modifier.fillMaxSize()) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(logs, key = { it.id }) { entry ->
                    val color = when (entry.level) {
                        LogLevel.OK -> Color(0xFF4ADE80)
                        LogLevel.ERR -> Color(0xFFF87171)
                        LogLevel.WARN -> Color(0xFFFACC15)
                        LogLevel.API -> Color(0xFF38BDF8)
                        LogLevel.BUILD -> Color(0xFFC084FC)
                        LogLevel.INFO -> Color(0xFFD1D5DB)
                    }
                    Text(
                        text = "[${entry.time}] [${entry.level}] ${entry.message}",
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    themeCardBg: Color,
    themeBorder: Color,
    accentColor: Color,
    liquidColor: Color,
    onUpdateSettings: (StudioSettings) -> Unit,
    onLog: (LogLevel, String) -> Unit,
    onReplaySplash: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var apiBaseUrl by remember(settings.apiBaseUrl) { mutableStateOf(settings.apiBaseUrl) }
    var ghToken by remember(settings.githubToken) { mutableStateOf(settings.githubToken) }
    var ghOwner by remember(settings.githubOwner) { mutableStateOf(settings.githubOwner) }
    var isFetchingModels by remember { mutableStateOf(false) }

    // Local editable copy of the model order list (for Move Up / Move Down / Set #1 / Delete + Save Order)
    val editableModels = remember(settings.fetchedModels) {
        mutableStateListOf<String>().apply { addAll(settings.fetchedModels) }
    }

    // Photo picker for custom opening logo
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            onUpdateSettings(settings.copy(customLogoUri = uri.toString()))
            Toast.makeText(context, "Opening logo photo saved!", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)

        // 1. Opening Logo Photo Card
        GlassCard(bg = themeCardBg, border = themeBorder) {
            Text("Opening App Logo / Photo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (settings.customLogoUri.isBlank()) "Using default animated MS logo" else "Custom photo active",
                color = Color.LightGray,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { logoPicker.launch(arrayOf("image/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose Photo")
                }
                OutlinedButton(onClick = onReplaySplash) {
                    Text("Preview", color = liquidColor)
                }
            }
            if (settings.customLogoUri.isNotBlank()) {
                TextButton(onClick = {
                    onUpdateSettings(settings.copy(customLogoUri = ""))
                    Toast.makeText(context, "Reset to default logo", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Remove Custom Photo", color = Color(0xFFF87171), fontSize = 12.sp)
                }
            }
        }

        // 2. API Key & Dynamic Model Fetch Card
        GlassCard(bg = themeCardBg, border = themeBorder) {
            Text("API Key & Dynamic Models", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key (Gemini / OpenRouter / Custom)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = minxTextFieldColors(accentColor)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = apiBaseUrl,
                onValueChange = { apiBaseUrl = it },
                label = { Text("Custom Base URL (optional)") },
                placeholder = { Text("Leave blank for Gemini / OpenRouter") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = minxTextFieldColors(accentColor)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    isFetchingModels = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            ModelManager.fetchAllModelsForKey(apiKey, apiBaseUrl)
                        }
                        if (res.isSuccess) {
                            val fetched = res.getOrThrow()
                            editableModels.clear()
                            editableModels.addAll(fetched)
                            val updated = settings.copy(
                                apiKey = apiKey.trim(),
                                apiBaseUrl = apiBaseUrl.trim(),
                                fetchedModels = fetched,
                                selectedModel = fetched.firstOrNull() ?: ""
                            )
                            onUpdateSettings(updated)
                            onLog(LogLevel.OK, "Fetched ${fetched.size} models from API key.")
                            Toast.makeText(context, "Loaded ${fetched.size} models!", Toast.LENGTH_SHORT).show()
                        } else {
                            val err = res.exceptionOrNull()?.message ?: "Failed"
                            onLog(LogLevel.ERR, "Fetch models failed: $err")
                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        }
                        isFetchingModels = false
                    }
                },
                enabled = !isFetchingModels,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                if (isFetchingModels) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Fetching Models...")
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Key & Fetch All Models")
                }
            }
        }

        // 3. Reorderable Models List with 3-Dot Menu (Move Up, Move Down, Set #1, Delete)
        GlassCard(bg = themeCardBg, border = themeBorder) {
            Text(
                text = "Model Priority Order (${editableModels.size})",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                text = "Tap the 3-dot (⋮) menu to Move Up, Move Down, Set #1, or Delete any model.",
                color = Color.LightGray,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (editableModels.isEmpty()) {
                Text(
                    text = "No models yet. Add your API Key above and tap 'Save Key & Fetch All Models'.",
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            } else {
                editableModels.forEachIndexed { index, modelId ->
                    var menuOpen by remember(modelId, index) { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (index == 0) accentColor.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.05f)
                            )
                            .border(
                                1.dp,
                                if (index == 0) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${index + 1}",
                            color = if (index == 0) accentColor else liquidColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.width(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ModelManager.getDisplayName(modelId),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = modelId,
                                color = Color.Gray,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Model options", tint = Color.White)
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                if (index > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Move Up") },
                                        leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            val item = editableModels.removeAt(index)
                                            editableModels.add(index - 1, item)
                                        }
                                    )
                                }
                                if (index < editableModels.lastIndex) {
                                    DropdownMenuItem(
                                        text = { Text("Move Down") },
                                        leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            val item = editableModels.removeAt(index)
                                            editableModels.add(index + 1, item)
                                        }
                                    )
                                }
                                if (index > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Set as First (#1)") },
                                        leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = accentColor) },
                                        onClick = {
                                            menuOpen = false
                                            val item = editableModels.removeAt(index)
                                            editableModels.add(0, item)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete / Remove", color = Color(0xFFF87171)) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFF87171))
                                    },
                                    onClick = {
                                        menuOpen = false
                                        editableModels.removeAt(index)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val savedList = editableModels.toList()
                        onUpdateSettings(
                            settings.copy(
                                fetchedModels = savedList,
                                selectedModel = savedList.firstOrNull() ?: ""
                            )
                        )
                        Toast.makeText(context, "Model order saved!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text("Save Order", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Auto-Fallback & Timeout Card
        GlassCard(bg = themeCardBg, border = themeBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart Auto-Fallback", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Auto-switch on 429 / 503 / 524 / timeout", color = Color.LightGray, fontSize = 11.sp)
                }
                Switch(
                    checked = settings.autoFallback,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoFallback = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accentColor)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Request Timeout: ${settings.timeoutMinutes} minute(s)",
                color = Color.White,
                fontSize = 13.sp
            )
            Slider(
                value = settings.timeoutMinutes.toFloat(),
                onValueChange = { onUpdateSettings(settings.copy(timeoutMinutes = it.toInt())) },
                valueRange = 1f..20f,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        // 5. GitHub Settings Card
        GlassCard(bg = themeCardBg, border = themeBorder) {
            Text("GitHub Auto-Push", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = ghToken,
                onValueChange = { ghToken = it },
                label = { Text("GitHub Personal Access Token") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = minxTextFieldColors(accentColor)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = ghOwner,
                onValueChange = { ghOwner = it },
                label = { Text("GitHub Username / Owner") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = minxTextFieldColors(accentColor)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    scope.launch {
                        if (ghToken.isBlank()) {
                            onUpdateSettings(settings.copy(githubToken = "", githubOwner = ghOwner.trim()))
                            Toast.makeText(context, "GitHub cleared", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        val res = withContext(Dispatchers.IO) { MinxEngine.verifyGitHubToken(ghToken) }
                        if (res.isSuccess) {
                            val login = res.getOrThrow()
                            ghOwner = login
                            onUpdateSettings(settings.copy(githubToken = ghToken.trim(), githubOwner = login))
                            Toast.makeText(context, "Connected as $login", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Invalid token", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text("Verify & Save GitHub")
            }
        }

        // 6. Theme Presets Card
        GlassCard(bg = themeCardBg, border = themeBorder) {
            Text("Theme Presets", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StudioThemes.presets) { preset ->
                    FilterChip(
                        selected = settings.themePresetId == preset.id,
                        onClick = {
                            onUpdateSettings(
                                settings.copy(
                                    themePresetId = preset.id,
                                    accentColorHex = preset.accentHex,
                                    liquidColorHex = preset.liquidHex
                                )
                            )
                        },
                        label = { Text(preset.name, fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}

@Composable
fun GlassCard(
    bg: Color,
    border: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, border, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = bg
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun minxTextFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = accent,
    unfocusedLabelColor = Color.LightGray,
    cursorColor = accent
)

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cb.setPrimaryClip(ClipData.newPlainText(label, text))
}
