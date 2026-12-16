package dev.aetherclient.launcher.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.aetherclient.launcher.core.bootstrap.LoaderBootstrapper
import dev.aetherclient.launcher.core.inject.JvmInjector
import dev.aetherclient.launcher.core.launch.InstanceManager
import dev.aetherclient.launcher.core.model.BootstrapState
import dev.aetherclient.launcher.core.model.ClientProfileItem
import dev.aetherclient.launcher.core.model.DiagnosticCheckItem
import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.model.InjectState
import dev.aetherclient.launcher.core.model.JvmProcessInfo
import dev.aetherclient.launcher.core.model.LaunchState
import dev.aetherclient.launcher.core.model.LoaderSettings
import dev.aetherclient.launcher.core.platform.HashUtils
import dev.aetherclient.launcher.core.platform.LauncherPaths
import dev.aetherclient.launcher.core.platform.OsType
import dev.aetherclient.launcher.core.platform.PlatformInfo
import dev.aetherclient.launcher.core.storage.LauncherStateStore
import dev.aetherclient.launcher.core.update.UpdateInfo
import dev.aetherclient.launcher.core.update.UpdateManager
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class LoaderScreen {
    BOOTSTRAP,
    PLAY,
    PROFILES,
    DIAGNOSTICS,
    SETTINGS
}

enum class HomeActionMode {
    LAUNCH,
    INJECT
}

class LauncherController(
    autoStart: Boolean = true,
    initialSettings: LoaderSettings = LauncherStateStore.load()
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
    private val dateFmt = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault())

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + exceptionHandler)
    private var refreshJob: Job? = null
    private var radarJob: Job? = null
    private var lastInjectAttemptMs = 0L
    private var autoInjectedPids = mutableSetOf<String>()
    private val preAgentSyncPids = mutableSetOf<String>()
    private var userPickedMode = false

    var settings by mutableStateOf(initialSettings)
        private set

    var currentScreen by mutableStateOf(if (autoStart) LoaderScreen.BOOTSTRAP else LoaderScreen.PLAY)
        private set

    var bootstrapState by mutableStateOf(BootstrapState("Запуск", "Подготовка AetherLauncher...", 0.08f))
        private set

    var attachReady by mutableStateOf(false)
        private set

    var payloadPath by mutableStateOf<Path>(LauncherPaths.payloadsDir.resolve("aether-agent.jar"))
        private set

    var payloadExists by mutableStateOf(false)
        private set

    var payloadShaShort by mutableStateOf("—")
        private set

    var payloadSizeLabel by mutableStateOf("—")
        private set

    var processes by mutableStateOf<List<JvmProcessInfo>>(emptyList())
        private set

    var selectedPid by mutableStateOf<String?>(null)
        private set

    var instances by mutableStateOf<List<GameInstanceInfo>>(emptyList())
        private set

    var actionMode by mutableStateOf(HomeActionMode.LAUNCH)
        private set

    var injectState by mutableStateOf<InjectState>(InjectState.Idle)
        private set

    var launchState by mutableStateOf<LaunchState>(LaunchState.Idle)
        private set

    var profiles by mutableStateOf<List<ClientProfileItem>>(emptyList())
        private set

    var activeProfileName by mutableStateOf("client")
        private set

    var friends by mutableStateOf<List<String>>(emptyList())
        private set

    var profileBanner by mutableStateOf<String?>(null)
        private set

    var diagnosticChecks by mutableStateOf<List<DiagnosticCheckItem>>(emptyList())
        private set

    var diagnosticBanner by mutableStateOf<String?>(null)
        private set

    var configResetBanner by mutableStateOf<String?>(null)
        private set

    var updateInfo by mutableStateOf<UpdateInfo?>(null)
        private set

    var isCheckingUpdate by mutableStateOf(false)
        private set

    var isDownloadingUpdate by mutableStateOf(false)
        private set

    var updateProgress by mutableStateOf(0f)
        private set

    var updateBanner by mutableStateOf<String?>(null)
        private set

    var traceCleanBanner by mutableStateOf<String?>(null)
        private set

    var minimizeRequested by mutableStateOf(false)

    val selectedProcess: JvmProcessInfo?
        get() = processes.firstOrNull { it.pid == selectedPid } ?: processes.firstOrNull()

    val selectedInstance: GameInstanceInfo?
        get() = instances.firstOrNull { it.id == settings.selectedInstanceId }
            ?: instances.firstOrNull { it.isCompatible }
            ?: instances.firstOrNull()

    init {
        if (autoStart) {
            startBootstrap()
        }
    }

    fun startBootstrap() {
        currentScreen = LoaderScreen.BOOTSTRAP
        scope.launch {
            runCatching {
                val res = LoaderBootstrapper.runBootstrap(settings.customAgentPath) { step ->
                    scope.launch { bootstrapState = step }
                }
                attachReady = res.attachReady
                payloadPath = res.payloadPath
                payloadExists = res.payloadExists
                instances = InstanceManager.discoverInstances()
                refreshProcessesNow()
                refreshProfilesAndFriends()
                refreshDiagnostics()
            }.onFailure { err ->
                bootstrapState = BootstrapState(
                    "Ошибка",
                    err.message ?: "Не удалось завершить подготовку",
                    1f
                )
            }
            currentScreen = LoaderScreen.PLAY
            startProcessRadar()
        }
    }

    fun navigateTo(screen: LoaderScreen) {
        currentScreen = screen
        when (screen) {
            LoaderScreen.PLAY -> refreshProcessesNow()
            LoaderScreen.PROFILES -> refreshProfilesAndFriends()
            LoaderScreen.DIAGNOSTICS -> refreshDiagnostics()
            else -> Unit
        }
    }

    fun openSettings() {
        navigateTo(LoaderScreen.SETTINGS)
    }

    fun backToHome() {
        navigateTo(LoaderScreen.PLAY)
    }

    private fun startProcessRadar() {
        radarJob?.cancel()
        radarJob = scope.launch {
            while (isActive) {
                delay(1800)
                if (currentScreen == LoaderScreen.PLAY || currentScreen == LoaderScreen.DIAGNOSTICS) {
                    refreshProcessesNow()
                }
            }
        }
    }

    fun refreshProcessesNow() {
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            runCatching {
                val (resolvedPayload, exists) = withContext(Dispatchers.IO) {
                    val p = LoaderBootstrapper.resolvePayloadPath(settings.customAgentPath)
                    p to Files.isRegularFile(p)
                }
                payloadPath = resolvedPayload
                payloadExists = exists
                val found = JvmInjector.scanProcesses(settings.showAllJvmProcesses)
                processes = found
                val livePids = found.mapTo(mutableSetOf()) { it.pid }
                autoInjectedPids.retainAll(livePids)
                preAgentSyncPids.retainAll(livePids)

                if (instances.isEmpty()) {
                    instances = InstanceManager.discoverInstances()
                }

                if (selectedPid == null || selectedPid !in livePids) {
                    selectedPid = found.firstOrNull()?.pid
                }

                if (!userPickedMode) {
                    actionMode = if (found.isNotEmpty() || instances.isEmpty()) {
                        HomeActionMode.INJECT
                    } else {
                        HomeActionMode.LAUNCH
                    }
                }

                val target = selectedProcess
                val currentInject = injectState
                if (currentInject is InjectState.Success) {
                    val stillActive = JvmInjector.isClientActive(currentInject.pid)
                    if (!stillActive) {
                        injectState = InjectState.Idle
                    }
                } else if (
                    target != null &&
                    target.hasPreAgent &&
                    target.pid !in preAgentSyncPids &&
                    injectState == InjectState.Idle
                ) {
                    autoInjectedPids.add(target.pid)
                    if (JvmInjector.isClientActive(target.pid, forceProbe = true)) {
                        preAgentSyncPids.add(target.pid)
                        injectState = InjectState.Success(target.pid)
                    }
                }

                if (
                    settings.autoInject &&
                    target != null &&
                    target.isMinecraft &&
                    target.isCompatible12111 &&
                    !target.hasPreAgent &&
                    payloadExists &&
                    injectState == InjectState.Idle &&
                    target.pid !in autoInjectedPids
                ) {
                    injectIntoSelected()
                }
            }
        }
    }

    fun setHomeActionMode(mode: HomeActionMode) {
        userPickedMode = true
        actionMode = mode
        if (mode == HomeActionMode.LAUNCH && launchState is LaunchState.Error) {
            launchState = LaunchState.Idle
        }
        if (mode == HomeActionMode.INJECT && injectState is InjectState.Error) {
            injectState = InjectState.Idle
        }
    }

    fun selectInstance(instanceId: String) {
        updateSettings(settings.copy(selectedInstanceId = instanceId))
        if (launchState is LaunchState.Error || launchState is LaunchState.Started) {
            launchState = LaunchState.Idle
        }
    }

    fun refreshEverythingNow() {
        scope.launch {
            runCatching {
                instances = InstanceManager.discoverInstances()
            }
            refreshProcessesNow()
            refreshProfilesAndFriends()
            refreshDiagnostics()
        }
    }

    fun selectProcess(pid: String) {
        selectedPid = pid
        JvmInjector.invalidatePidCache(pid)
        val current = injectState
        if (current is InjectState.Error || (current is InjectState.Success && current.pid != pid)) {
            injectState = InjectState.Idle
        }
    }

    fun launchSelectedInstance() {
        val target = selectedInstance ?: run {
            launchState = LaunchState.Error(
                tr("Не найдено сборок Freesm / Prism / MultiMC.", "No Freesm / Prism / MultiMC instances found.")
            )
            return
        }
        if (!target.isCompatible) {
            launchState = LaunchState.Error(
                tr("Профиль ${target.name} несовместим (нужен Fabric 1.21.11).", "Profile ${target.name} requires Fabric 1.21.11.")
            )
            return
        }
        if (launchState is LaunchState.Launching || (launchState as? LaunchState.Started)?.instanceName == target.name) {
            return
        }

        launchState = LaunchState.Launching
        scope.launch {
            val (resolved, exists) = withContext(Dispatchers.IO) {
                val p = LoaderBootstrapper.resolvePayloadPath(settings.customAgentPath)
                p to Files.isRegularFile(p)
            }
            payloadPath = resolved
            payloadExists = exists
            if (!exists) {
                launchState = LaunchState.Error(
                    tr("Файл агента aether-agent.jar не найден.", "aether-agent.jar payload was not found.")
                )
                return@launch
            }

            val result = InstanceManager.launchInstanceWithAgent(target, resolved)
            result.fold(
                onSuccess = {
                    launchState = LaunchState.Started(target.name)
                    if (settings.minimizeAfterInject) {
                        delay(900)
                        minimizeRequested = true
                    }
                    delay(3500)
                    launchState = LaunchState.Idle
                },
                onFailure = { err ->
                    launchState = LaunchState.Error(err.message ?: tr("Не удалось запустить сборку.", "Failed to launch instance."))
                }
            )
        }
    }

    fun injectIntoSelected() {
        val target = selectedProcess ?: run {
            injectState = InjectState.Error(tr("Запущенный процесс Minecraft 1.21.11 не найден.", "No running Minecraft 1.21.11 process found."))
            return
        }
        if (injectState is InjectState.Injecting || (injectState as? InjectState.Success)?.pid == target.pid) {
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastInjectAttemptMs < 800L) return
        lastInjectAttemptMs = now

        injectState = InjectState.Injecting
        scope.launch {
            val (resolved, exists) = withContext(Dispatchers.IO) {
                val p = LoaderBootstrapper.resolvePayloadPath(settings.customAgentPath)
                p to Files.isRegularFile(p)
            }
            payloadPath = resolved
            payloadExists = exists
            if (!exists) {
                injectState = InjectState.Error(tr("Файл агента aether-agent.jar не найден.", "aether-agent.jar payload not found."))
                return@launch
            }

            val result = JvmInjector.injectAgent(
                pid = target.pid,
                agentJar = resolved,
                options = "mc=1.21.11;loader=fabric"
            )
            result.fold(
                onSuccess = {
                    autoInjectedPids.add(target.pid)
                    injectState = InjectState.Success(target.pid)
                    if (settings.minimizeAfterInject) {
                        delay(700)
                        minimizeRequested = true
                    }
                },
                onFailure = { err ->
                    injectState = InjectState.Error(err.message ?: tr("Ошибка подключения к JVM (Attach API).", "Failed to attach to JVM."))
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Profiles & Friends Management
    // -------------------------------------------------------------------------

    fun refreshProfilesAndFriends() {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val cfgDir = LauncherPaths.configsDir
                var activeName = "client"
                val clientFile = cfgDir.resolve("client.json")
                if (Files.isRegularFile(clientFile)) {
                    runCatching {
                        val root = json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
                        root["activeConfig"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                            activeName = it
                        }
                    }
                }

                val loadedProfiles = mutableListOf<ClientProfileItem>()
                if (Files.isDirectory(cfgDir)) {
                    runCatching {
                        Files.list(cfgDir).use { stream ->
                            stream.filter { p ->
                                val n = p.fileName.toString()
                                Files.isRegularFile(p) && n.endsWith(".json") && !n.endsWith(".tmp") && !n.endsWith(".bak")
                            }.forEach { file ->
                                val name = file.fileName.toString().removeSuffix(".json")
                                val enabled = countEnabledModulesInConfig(file)
                                val modLabel = runCatching {
                                    dateFmt.format(Files.getLastModifiedTime(file).toInstant())
                                }.getOrDefault("—")
                                loadedProfiles.add(
                                    ClientProfileItem(
                                        name = name,
                                        isActive = name.equals(activeName, ignoreCase = true),
                                        enabledCount = enabled,
                                        modifiedLabel = modLabel
                                    )
                                )
                            }
                        }
                    }
                }
                if (loadedProfiles.none { it.name == "client" }) {
                    loadedProfiles.add(0, ClientProfileItem("client", activeName == "client", 0, "—"))
                }
                loadedProfiles.sortWith(compareByDescending<ClientProfileItem> { it.isActive }.thenBy { it.name.lowercase() })

                val loadedFriends = readFriendsFile()
                Triple(activeName, loadedProfiles.toList(), loadedFriends)
            }
            activeProfileName = result.first
            profiles = result.second
            friends = result.third
        }
    }

    fun activateProfile(name: String) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val cfgDir = LauncherPaths.configsDir
                    val src = cfgDir.resolve("$name.json")
                    val clientFile = cfgDir.resolve("client.json")
                    if (!Files.isRegularFile(src)) return@runCatching false
                    val root = json.parseToJsonElement(Files.readString(src, StandardCharsets.UTF_8)).jsonObject
                    val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(name)))
                    writeStringAtomically(clientFile, json.encodeToString(JsonObject.serializer(), updated))
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                profileBanner = tr("Активный профиль: $name", "Active profile: $name")
                refreshProfilesAndFriends()
            } else {
                profileBanner = tr("Не удалось активировать профиль $name", "Could not activate profile $name")
            }
        }
    }

    fun createProfileFromCurrent(rawName: String) {
        val sanitized = rawName.trim().replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
        if (sanitized.isBlank() || sanitized == "client") {
            profileBanner = tr("Введите корректное имя профиля", "Enter a valid profile name")
            return
        }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val cfgDir = LauncherPaths.configsDir
                    Files.createDirectories(cfgDir)
                    val clientFile = cfgDir.resolve("client.json")
                    val content = if (Files.isRegularFile(clientFile)) {
                        val root = json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
                        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(sanitized)))
                        json.encodeToString(JsonObject.serializer(), updated)
                    } else {
                        """{"activeConfig":"$sanitized","modules":{},"hud":{}}"""
                    }
                    writeStringAtomically(cfgDir.resolve("$sanitized.json"), content)
                    writeStringAtomically(clientFile, content)
                    true
                }.getOrDefault(false)
            }
            profileBanner = if (ok) {
                tr("Профиль «$sanitized» сохранён", "Profile \"$sanitized\" saved")
            } else {
                tr("Ошибка сохранения профиля", "Failed to save profile")
            }
            refreshProfilesAndFriends()
        }
    }

    fun deleteProfile(name: String) {
        if (name == "client") return
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { Files.deleteIfExists(LauncherPaths.configsDir.resolve("$name.json")) }
            }
            profileBanner = tr("Профиль «$name» удалён", "Profile \"$name\" deleted")
            refreshProfilesAndFriends()
        }
    }

    fun exportProfileToClipboard(name: String) {
        scope.launch {
            val code = withContext(Dispatchers.IO) {
                runCatching {
                    val file = LauncherPaths.configsDir.resolve("$name.json")
                    if (!Files.isRegularFile(file)) return@runCatching null
                    val raw = Files.readString(file, StandardCharsets.UTF_8)
                    val baos = ByteArrayOutputStream()
                    GZIPOutputStream(baos).use { it.write(raw.toByteArray(StandardCharsets.UTF_8)) }
                    "aether://" + Base64.getUrlEncoder().withoutPadding().encodeToString(baos.toByteArray())
                }.getOrNull()
            }
            if (code != null && copyToClipboard(code)) {
                profileBanner = tr("Код aether:// профиля «$name» скопирован", "Copied aether:// code for \"$name\"")
            } else {
                profileBanner = tr("Не удалось экспортировать профиль", "Failed to export profile")
            }
        }
    }

    fun importProfileFromClipboard(rawName: String) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val clip = readFromClipboard()?.trim() ?: error("empty")
                    val encoded = if (clip.startsWith("aether://")) clip.removePrefix("aether://") else clip
                    val bytes = Base64.getUrlDecoder().decode(encoded)
                    if (bytes.size > 512 * 1024) error("too large")
                    val jsonStr = runCatching {
                        GZIPInputStream(ByteArrayInputStream(bytes)).use { gzis ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(4096)
                            var total = 0
                            while (true) {
                                val r = gzis.read(buf)
                                if (r == -1) break
                                total += r
                                if (total > 512 * 1024) error("too large")
                                out.write(buf, 0, r)
                            }
                            out.toString(StandardCharsets.UTF_8)
                        }
                    }.getOrElse { String(bytes, StandardCharsets.UTF_8) }

                    val root = json.parseToJsonElement(jsonStr).jsonObject
                    val sanitized = rawName.trim().replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
                        .ifBlank { "imported_${System.currentTimeMillis() % 10000}" }
                    val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(sanitized)))
                    val cfgDir = LauncherPaths.configsDir
                    Files.createDirectories(cfgDir)
                    val serialized = json.encodeToString(JsonObject.serializer(), updated)
                    writeStringAtomically(cfgDir.resolve("$sanitized.json"), serialized)
                    writeStringAtomically(cfgDir.resolve("client.json"), serialized)
                    sanitized
                }
            }
            result.fold(
                onSuccess = { name ->
                    profileBanner = tr("Импортирован профиль «$name»", "Imported profile \"$name\"")
                    refreshProfilesAndFriends()
                },
                onFailure = {
                    profileBanner = tr("В буфере нет корректного кода aether://", "Clipboard does not contain a valid aether:// code")
                }
            )
        }
    }

    fun addFriend(rawName: String) {
        val name = rawName.trim()
        if (name.isBlank()) return
        scope.launch {
            val updated = withContext(Dispatchers.IO) {
                val cur = readFriendsFile().toMutableList()
                if (cur.none { it.equals(name, ignoreCase = true) }) {
                    cur.add(name)
                    cur.sortWith(String.CASE_INSENSITIVE_ORDER)
                    writeFriendsFile(cur)
                }
                cur.toList()
            }
            friends = updated
        }
    }

    fun removeFriend(name: String) {
        scope.launch {
            val updated = withContext(Dispatchers.IO) {
                val cur = readFriendsFile().filterNot { it.equals(name, ignoreCase = true) }
                writeFriendsFile(cur)
                cur
            }
            friends = updated
        }
    }

    fun dismissProfileBanner() {
        profileBanner = null
    }

    // -------------------------------------------------------------------------
    // Diagnostics
    // -------------------------------------------------------------------------

    fun refreshDiagnostics() {
        scope.launch {
            val data = withContext(Dispatchers.IO) {
                val javaVer = System.getProperty("java.version", "?")
                val javaVendor = System.getProperty("java.vendor", "")
                val javaOk = javaVer.substringBefore('.').toIntOrNull()?.let { it >= 21 } ?: true
                val attach = JvmInjector.isAttachAvailable()
                val resolved = LoaderBootstrapper.resolvePayloadPath(settings.customAgentPath)
                val exists = Files.isRegularFile(resolved)
                val sha = if (exists) runCatching { HashUtils.sha256(resolved).take(12) }.getOrDefault("?") else "—"
                val sizeMb = if (exists) {
                    val bytes = runCatching { Files.size(resolved) }.getOrDefault(0L)
                    String.format(java.util.Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0))
                } else "—"

                val compatInstances = instances.count { it.isCompatible }
                val runningMc = processes.count { it.isMinecraft }

                val checks = listOf(
                    DiagnosticCheckItem(
                        titleRu = "Java Runtime",
                        titleEn = "Java Runtime",
                        detailRu = "Java $javaVer ($javaVendor)",
                        detailEn = "Java $javaVer ($javaVendor)",
                        ok = javaOk
                    ),
                    DiagnosticCheckItem(
                        titleRu = "Java Attach API (jdk.attach)",
                        titleEn = "Java Attach API (jdk.attach)",
                        detailRu = if (attach) "Доступен для динамического инжекта" else "Недоступен в текущей JVM",
                        detailEn = if (attach) "Available for dynamic injection" else "Unavailable in current JVM",
                        ok = attach
                    ),
                    DiagnosticCheckItem(
                        titleRu = "Агент aether-agent.jar",
                        titleEn = "Payload aether-agent.jar",
                        detailRu = if (exists) "$sizeMb · SHA-256: $sha" else "Не найден в payloads/",
                        detailEn = if (exists) "$sizeMb · SHA-256: $sha" else "Not found in payloads/",
                        ok = exists
                    ),
                    DiagnosticCheckItem(
                        titleRu = "Сборки Fabric 1.21.11",
                        titleEn = "Fabric 1.21.11 Instances",
                        detailRu = "Совместимых: $compatInstances из ${instances.size}",
                        detailEn = "Compatible: $compatInstances of ${instances.size}",
                        ok = compatInstances > 0,
                        warning = compatInstances == 0
                    ),
                    DiagnosticCheckItem(
                        titleRu = "Процессы Minecraft",
                        titleEn = "Minecraft Processes",
                        detailRu = if (runningMc > 0) "Обнаружено: $runningMc" else "Игра сейчас не запущена",
                        detailEn = if (runningMc > 0) "Detected: $runningMc" else "Game is not running",
                        ok = runningMc > 0,
                        warning = runningMc == 0
                    )
                )
                Triple(sha, sizeMb, checks)
            }
            payloadShaShort = data.first
            payloadSizeLabel = data.second
            diagnosticChecks = data.third
        }
    }

    fun copyDiagnosticReportToClipboard() {
        val report = buildString {
            appendLine("=== AetherLauncher Diagnostic Report ===")
            appendLine("Version: v${UpdateManager.CURRENT_VERSION}")
            appendLine("OS: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
            appendLine("Java: ${System.getProperty("java.version")} (${System.getProperty("java.vendor")})")
            appendLine("Attach API: $attachReady")
            appendLine("Payload: $payloadPath (exists=$payloadExists, size=$payloadSizeLabel, sha256=$payloadShaShort)")
            appendLine("Instances: ${instances.size} (compatible=${instances.count { it.isCompatible }})")
            appendLine("Processes: ${processes.size} (minecraft=${processes.count { it.isMinecraft }})")
            appendLine("RootDir: ${LauncherPaths.rootDir}")
        }
        diagnosticBanner = if (copyToClipboard(report)) {
            tr("Отчёт скопирован в буфер обмена", "Diagnostic report copied to clipboard")
        } else {
            tr("Не удалось скопировать отчёт", "Could not access system clipboard")
        }
    }

    fun dismissDiagnosticBanner() {
        diagnosticBanner = null
    }

    // -------------------------------------------------------------------------
    // Settings, Reset, Updates & Trace Cleaner
    // -------------------------------------------------------------------------

    private var settingsSaveJob: Job? = null

    fun updateSettings(newSettings: LoaderSettings) {
        settings = newSettings
        settingsSaveJob?.cancel()
        settingsSaveJob = scope.launch {
            delay(350)
            val (resolvedPath, exists) = withContext(Dispatchers.IO) {
                runCatching { LauncherStateStore.save(settings) }
                val p = LoaderBootstrapper.resolvePayloadPath(newSettings.customAgentPath)
                p to Files.isRegularFile(p)
            }
            payloadPath = resolvedPath
            payloadExists = exists
        }
    }

    fun openPayloadsFolder() {
        PlatformInfo.openDirectory(LauncherPaths.payloadsDir)
    }

    fun openConfigsFolder() {
        PlatformInfo.openDirectory(LauncherPaths.configsDir)
    }

    fun openRootFolder() {
        PlatformInfo.openDirectory(LauncherPaths.rootDir)
    }

    /**
     * Safely resets ONLY active `client.json` — never wipes user's personal named profiles!
     */
    fun resetClientConfig() {
        scope.launch {
            val banner = withContext(Dispatchers.IO) { resetClientConfigBlocking() }
            configResetBanner = banner
            refreshProfilesAndFriends()
        }
    }

    internal fun resetClientConfigBlocking(configsDir: Path = LauncherPaths.configsDir): String {
        return runCatching {
            val activeFile = configsDir.resolve("client.json")
            runCatching { Files.deleteIfExists(activeFile) }
            tr(
                "Активный конфиг client.json сброшен (ваши сохранённые профили не затронуты).",
                "Active client.json reset to defaults (your named profiles were preserved)."
            )
        }.getOrElse { err ->
            tr("Ошибка сброса: ${err.message}", "Reset failed: ${err.message}")
        }
    }

    fun dismissConfigResetBanner() {
        configResetBanner = null
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        scope.launch {
            UpdateManager.checkUpdate().fold(
                onSuccess = { info ->
                    updateInfo = info
                    isCheckingUpdate = false
                    if (info.isAvailable) {
                        updateBanner = tr(
                            "Доступно обновление v${info.version}",
                            "Update available: v${info.version}"
                        )
                    } else if (!silent) {
                        updateBanner = tr(
                            "Установлена актуальная версия v${UpdateManager.CURRENT_VERSION}",
                            "You are on the latest version (v${UpdateManager.CURRENT_VERSION})"
                        )
                    }
                },
                onFailure = { err ->
                    isCheckingUpdate = false
                    if (!silent) {
                        updateBanner = tr("Ошибка проверки: ${err.message}", "Update check failed: ${err.message}")
                    }
                }
            )
        }
    }

    fun downloadAndApplyUpdate() {
        val info = updateInfo ?: return
        if (isDownloadingUpdate) return
        isDownloadingUpdate = true
        updateProgress = 0f
        scope.launch {
            UpdateManager.downloadUpdate(info.downloadUrl) { prog ->
                scope.launch { updateProgress = prog }
            }.fold(
                onSuccess = {
                    isDownloadingUpdate = false
                    updateBanner = tr(
                        "Обновление v${info.version} загружено! Перезапустите лаунчер.",
                        "Update v${info.version} downloaded! Restart launcher to apply."
                    )
                },
                onFailure = { err ->
                    isDownloadingUpdate = false
                    updateBanner = tr("Ошибка скачивания: ${err.message}", "Download failed: ${err.message}")
                }
            )
        }
    }

    fun dismissUpdateBanner() {
        updateBanner = null
    }

    fun cleanTraces(cleanLogsAndCaches: Boolean = true, wipeConfigs: Boolean = false, selfDestruct: Boolean = false) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (cleanLogsAndCaches) {
                        deleteChildrenRecursively(LauncherPaths.logsDir)
                        deleteChildrenRecursively(LauncherPaths.payloadsDir)
                        LoaderBootstrapper.resetExtractedState()
                        InstanceManager.cleanAllPatchedInstances()

                        val tmpDir = Paths.get(System.getProperty("java.io.tmpdir", "/tmp"))
                        if (Files.exists(tmpDir)) {
                            runCatching {
                                Files.list(tmpDir).use { stream ->
                                    stream.filter { it.fileName.toString().startsWith("aether", ignoreCase = true) }
                                        .forEach { deletePathRecursively(it) }
                                }
                            }
                        }
                    }

                    if (wipeConfigs) {
                        deleteChildrenRecursively(LauncherPaths.configsDir)
                        runCatching { Files.deleteIfExists(LauncherPaths.stateFile) }
                    }

                    if (selfDestruct) {
                        val codeSource = LauncherController::class.java.protectionDomain?.codeSource?.location
                            ?.toURI()?.let { Paths.get(it) }
                        val cacheDir = LauncherPaths.rootDir.toString()
                        if (PlatformInfo.os == OsType.WINDOWS) {
                            val exePath = codeSource?.toString().orEmpty()
                            ProcessBuilder("cmd.exe", "/c", "timeout /t 1 /nobreak >nul & del /f /q \"$exePath\" & rmdir /s /q \"$cacheDir\"").start()
                        } else {
                            val path = codeSource?.toString().orEmpty()
                            ProcessBuilder("sh", "-c", "sleep 1; rm -f \"$1\"; rm -rf \"$2\"", "aether-clean", path, cacheDir).start()
                        }
                        System.exit(0)
                    }
                }

                traceCleanBanner = tr(
                    "Кэши, временные файлы и аргументы запуска очищены.",
                    "Temporary caches, logs, and launch flags cleaned."
                )
                refreshDiagnostics()
            }.onFailure { err ->
                traceCleanBanner = tr("Ошибка очистки: ${err.message}", "Cleanup failed: ${err.message}")
            }
        }
    }

    fun dismissTraceCleanBanner() {
        traceCleanBanner = null
    }

    fun close() {
        val hadPendingSave = settingsSaveJob?.isActive == true
        settingsSaveJob?.cancel()
        if (hadPendingSave) {
            runCatching { LauncherStateStore.save(settings) }
        }
        scope.cancel()
    }

    /**
     * Deterministic preview data helper for headless Compose UI snapshot tests.
     */
    internal fun seedPreviewStateForTest(
        screen: LoaderScreen,
        darkMode: Boolean,
        language: String = "RU"
    ) {
        settings = settings.copy(
            darkMode = darkMode,
            language = language,
            seedColorHex = 0xFF7C5CFF,
            paletteStyle = dev.aetherclient.launcher.core.model.PaletteStyleOption.TONAL_SPOT
        )
        currentScreen = screen
        attachReady = true
        payloadExists = true
        payloadShaShort = "a4f91c2e8b03"
        payloadSizeLabel = "3.42 MB"
        instances = listOf(
            GameInstanceInfo(
                id = "fabric-1.21.11",
                name = "Optimization 1.21.11",
                launcherName = "PrismLauncher",
                launcherBinary = "/usr/bin/prismlauncher",
                instanceDirPath = "/home/user/.local/share/PrismLauncher/instances/fabric-1.21.11",
                mcVersion = "1.21.11",
                isFabric = true,
                isCompatible = true
            ),
            GameInstanceInfo(
                id = "vanilla-1.20.4",
                name = "Survival 1.20.4",
                launcherName = "FreesmLauncher",
                launcherBinary = "/usr/bin/freesmlauncher",
                instanceDirPath = "/home/user/.local/share/FreesmLauncher/instances/vanilla-1.20.4",
                mcVersion = "1.20.4",
                isFabric = false,
                isCompatible = false
            )
        )
        processes = listOf(
            JvmProcessInfo(
                pid = "48210",
                displayName = "net.fabricmc.loader.impl.launch.knot.KnotClient",
                title = "Minecraft • Fabric",
                subtitle = "PID 48210 • Optimization 1.21.11",
                isMinecraft = true,
                hasPreAgent = false,
                mcVersion = "1.21.11",
                isCompatible12111 = true
            )
        )
        selectedPid = "48210"
        actionMode = HomeActionMode.LAUNCH
        activeProfileName = "visuals_clean"
        profiles = listOf(
            ClientProfileItem("visuals_clean", isActive = true, enabledCount = 19, modifiedLabel = "16.12 15:40"),
            ClientProfileItem("minimal_fps", isActive = false, enabledCount = 8, modifiedLabel = "15.12 21:12"),
            ClientProfileItem("client", isActive = false, enabledCount = 14, modifiedLabel = "16.12 15:40")
        )
        friends = listOf("KairoMC", "LuminaDev", "VortexPlay")
        diagnosticChecks = listOf(
            DiagnosticCheckItem("Java Runtime", "Java Runtime", "Java 21.0.5 (Eclipse Adoptium)", "Java 21.0.5 (Eclipse Adoptium)", ok = true),
            DiagnosticCheckItem("Java Attach API (jdk.attach)", "Java Attach API (jdk.attach)", "Доступен для динамического инжекта", "Available for dynamic injection", ok = true),
            DiagnosticCheckItem("Агент aether-agent.jar", "Payload aether-agent.jar", "3.42 MB · SHA-256: a4f91c2e8b03", "3.42 MB · SHA-256: a4f91c2e8b03", ok = true),
            DiagnosticCheckItem("Сборки Fabric 1.21.11", "Fabric 1.21.11 Instances", "Совместимых: 1 из 2", "Compatible: 1 of 2", ok = true),
            DiagnosticCheckItem("Процессы Minecraft", "Minecraft Processes", "Обнаружено: 1 (PID 48210)", "Detected: 1 (PID 48210)", ok = true)
        )
    }

    private fun tr(ru: String, en: String): String =
        if (settings.language.equals("EN", ignoreCase = true)) en else ru

    private fun countEnabledModulesInConfig(file: Path): Int = runCatching {
        val root = json.parseToJsonElement(Files.readString(file, StandardCharsets.UTF_8)).jsonObject
        val mods = root["modules"]?.jsonObject ?: return@runCatching 0
        mods.values.count { el ->
            el.jsonObject["enabled"]?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true) == true
        }
    }.getOrDefault(0)

    private fun readFriendsFile(): List<String> = runCatching {
        val f = LauncherPaths.rootDir.resolve("friends.json")
        if (!Files.isRegularFile(f)) return@runCatching emptyList()
        val arr = json.parseToJsonElement(Files.readString(f, StandardCharsets.UTF_8)) as? JsonArray ?: return@runCatching emptyList()
        arr.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinctBy { it.lowercase() }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }.getOrDefault(emptyList())

    private fun writeFriendsFile(list: List<String>) {
        val f = LauncherPaths.rootDir.resolve("friends.json")
        val arr = JsonArray(list.map { JsonPrimitive(it) })
        writeStringAtomically(f, json.encodeToString(JsonArray.serializer(), arr))
    }

    private fun writeStringAtomically(target: Path, content: String) {
        target.parent?.let { Files.createDirectories(it) }
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        Files.writeString(tmp, content, StandardCharsets.UTF_8)
        runCatching {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }.getOrElse {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun deleteChildrenRecursively(dir: Path) {
        if (!Files.exists(dir)) return
        runCatching {
            Files.walk(dir).use { walk ->
                walk.sorted(Comparator.reverseOrder()).forEach { p ->
                    if (p != dir) runCatching { Files.deleteIfExists(p) }
                }
            }
        }
    }

    private fun deletePathRecursively(path: Path) {
        if (!Files.exists(path)) return
        runCatching {
            if (Files.isDirectory(path)) {
                Files.walk(path).use { walk ->
                    walk.sorted(Comparator.reverseOrder()).forEach { p -> runCatching { Files.deleteIfExists(p) } }
                }
            } else {
                Files.deleteIfExists(path)
            }
        }
    }

    private fun copyToClipboard(text: String): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)

    private fun readFromClipboard(): String? = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
}
