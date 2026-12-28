package dev.aetherclient.launcher.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.aetherclient.launcher.core.bootstrap.LoaderBootstrapper
import dev.aetherclient.launcher.core.diagnostics.DiagnosticsService
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.inject.JvmInjector
import dev.aetherclient.launcher.core.io.ClipboardUtils
import dev.aetherclient.launcher.core.launch.InstanceManager
import dev.aetherclient.launcher.core.model.BootstrapState
import dev.aetherclient.launcher.core.model.ClientProfileItem
import dev.aetherclient.launcher.core.model.DiagnosticCheckItem
import dev.aetherclient.launcher.core.model.DiagnosticQuickFix
import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.model.InjectState
import dev.aetherclient.launcher.core.model.InstanceModItem
import dev.aetherclient.launcher.core.model.JvmProcessInfo
import dev.aetherclient.launcher.core.model.LaunchState
import dev.aetherclient.launcher.core.model.LoaderSettings
import dev.aetherclient.launcher.core.model.LogEntry
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.core.model.PostActionBehavior
import dev.aetherclient.launcher.core.model.ProfileTemplate
import dev.aetherclient.launcher.core.platform.LauncherPaths
import dev.aetherclient.launcher.core.platform.PlatformInfo
import dev.aetherclient.launcher.core.profiles.ProfileRepository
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
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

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
    companion object {
        private const val RADAR_ACTIVE_INTERVAL_MS = 1800L
        private const val RADAR_BACKGROUND_INTERVAL_MS = 10_000L
        private const val MAX_PRE_AGENT_PROBES = 5
        private const val LAUNCH_STARTED_TIMEOUT_MS = 30_000L
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        val msg = "${throwable::class.simpleName}: ${throwable.message ?: "unknown error"}"
        System.err.println("[AetherLauncher] Uncaught coroutine error: $msg")
        JvmInjector.recordEvent(LogLevel.ERROR, "Coroutine error: $msg", "Launcher")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + exceptionHandler)
    private var refreshJob: Job? = null
    private var radarJob: Job? = null
    private var bootstrapJob: Job? = null
    private var diagnosticsJob: Job? = null
    private var logsJob: Job? = null
    private var settingsSaveJob: Job? = null
    private var autoInjectDelayJob: Job? = null
    private var pendingAgentPathChanged = false
    private var pendingShowAllChanged = false
    private var pendingInstancesDirChanged = false
    private var lastInjectAttemptMs = 0L
    private var launchStartedAtMs = 0L
    private var launchStartedInstance: GameInstanceInfo? = null
    private var existingMcPidsAtLaunch: Set<String> = emptySet()
    private var autoInjectedPids = mutableSetOf<String>()
    private val preAgentSyncPids = mutableSetOf<String>()
    private val preAgentProbeCounts = mutableMapOf<String, Int>()
    private var userPickedMode = false
    @Volatile
    private var windowBackgrounded = false

    val hostTotalRamMb: Long = PlatformInfo.totalSystemMemoryMb()

    var settings by mutableStateOf(initialSettings)
        internal set

    var currentScreen by mutableStateOf(if (autoStart) LoaderScreen.BOOTSTRAP else LoaderScreen.PLAY)
        internal set

    var lastNavWasKeyboard by mutableStateOf(false)
        internal set

    var bootstrapState by mutableStateOf(
        BootstrapState(
            stepTitle = LauncherStrings.tr(initialSettings.language, "Запуск", "Starting"),
            stepDetail = LauncherStrings.tr(initialSettings.language, "Подготовка AetherLauncher...", "Preparing AetherLauncher..."),
            progress = 0.08f
        )
    )
        internal set

    var attachReady by mutableStateOf(false)
        internal set

    var payloadPath by mutableStateOf<Path>(LauncherPaths.payloadsDir.resolve("aether-agent.jar"))
        internal set

    var payloadExists by mutableStateOf(false)
        internal set

    var payloadShaShort by mutableStateOf("—")
        internal set

    var payloadSizeLabel by mutableStateOf("—")
        internal set

    var processes by mutableStateOf<List<JvmProcessInfo>>(emptyList())
        internal set

    var selectedPid by mutableStateOf<String?>(null)
        internal set

    var instances by mutableStateOf<List<GameInstanceInfo>>(emptyList())
        internal set

    var actionMode by mutableStateOf(HomeActionMode.LAUNCH)
        internal set

    var injectState by mutableStateOf<InjectState>(InjectState.Idle)
        internal set

    var launchState by mutableStateOf<LaunchState>(LaunchState.Idle)
        internal set

    var sessionStartedAtMs by mutableStateOf<Long?>(null)
        internal set

    var isRefreshing by mutableStateOf(false)
        internal set

    var instanceMods by mutableStateOf<List<InstanceModItem>>(emptyList())
        internal set

    var isLoadingMods by mutableStateOf(false)
        internal set

    var profiles by mutableStateOf<List<ClientProfileItem>>(emptyList())
        internal set

    var activeProfileName by mutableStateOf("client")
        internal set

    var friends by mutableStateOf<List<String>>(emptyList())
        internal set

    var profileBanner by mutableStateOf<String?>(null)
        internal set

    var friendBanner by mutableStateOf<String?>(null)
        internal set

    var diagnosticChecks by mutableStateOf<List<DiagnosticCheckItem>>(emptyList())
        internal set

    var diagnosticBanner by mutableStateOf<String?>(null)
        internal set

    var liveLogs by mutableStateOf<List<LogEntry>>(emptyList())
        internal set

    var logSourcePath by mutableStateOf<String?>(null)
        internal set

    var logHeuristicHintRu by mutableStateOf<String?>(null)
        internal set

    var logHeuristicHintEn by mutableStateOf<String?>(null)
        internal set

    var configResetBanner by mutableStateOf<String?>(null)
        internal set

    var updateInfo by mutableStateOf<UpdateInfo?>(null)
        internal set

    var hasUnreadUpdate by mutableStateOf(false)
        internal set

    var isCheckingUpdate by mutableStateOf(false)
        internal set

    var isDownloadingUpdate by mutableStateOf(false)
        internal set

    var updateProgress by mutableStateOf(0f)
        internal set

    var updateDownloadedBytes by mutableStateOf(0L)
        internal set

    var updateTotalBytes by mutableStateOf(-1L)
        internal set

    var updateBanner by mutableStateOf<String?>(null)
        internal set

    var traceCleanBanner by mutableStateOf<String?>(null)
        internal set

    var postActionRequest by mutableStateOf<PostActionBehavior?>(null)

    val isEnglish: Boolean
        get() = LauncherStrings.isEnglish(settings.language)

    val selectedProcess: JvmProcessInfo?
        get() = processes.firstOrNull { it.pid == selectedPid } ?: processes.firstOrNull()

    val selectedInstance: GameInstanceInfo?
        get() = instances.firstOrNull { it.id == settings.selectedInstanceId }
            ?: instances.firstOrNull { it.folderName == settings.selectedInstanceId }
            ?: instances.firstOrNull { it.isCompatible && it.canDirectLaunch }
            ?: instances.firstOrNull { it.isCompatible }
            ?: instances.firstOrNull()

    init {
        if (autoStart) {
            startBootstrap()
        }
    }

    fun startBootstrap() {
        bootstrapJob?.cancel()
        currentScreen = LoaderScreen.BOOTSTRAP
        val isEn = isEnglish
        bootstrapState = BootstrapState(
            stepTitle = LauncherStrings.tr(isEn, "Запуск", "Starting"),
            stepDetail = LauncherStrings.tr(isEn, "Подготовка AetherLauncher...", "Preparing AetherLauncher..."),
            progress = 0.08f
        )
        bootstrapJob = scope.launch {
            val outcome = runCatching {
                val res = LoaderBootstrapper.runBootstrap(settings.customAgentPath, isEn) { step ->
                    scope.launch { bootstrapState = step }
                }
                attachReady = res.attachReady
                payloadPath = res.payloadPath
                payloadExists = res.payloadExists
                payloadShaShort = res.payloadShaShort
                payloadSizeLabel = res.payloadSizeLabel
                instances = InstanceManager.discoverInstances(settings.customInstancesDir)
                refreshProcessesNow()
                refreshProfilesAndFriends()
                refreshDiagnostics()
            }
            outcome.fold(
                onSuccess = {
                    currentScreen = LoaderScreen.PLAY
                    startProcessRadar()
                    if (settings.autoCheckUpdates) {
                        checkForUpdates(silent = true)
                    }
                },
                onFailure = { err ->
                    val detail = err.message ?: LauncherStrings.tr(
                        isEn,
                        "Не удалось завершить подготовку",
                        "Could not complete initialization"
                    )
                    JvmInjector.recordEvent(LogLevel.ERROR, "Bootstrap error: $detail", "Bootstrap")
                    bootstrapState = BootstrapState(
                        stepTitle = LauncherStrings.tr(isEn, "Ошибка запуска", "Startup Error"),
                        stepDetail = detail,
                        progress = 1f,
                        errorMessage = detail
                    )
                }
            )
        }
    }

    fun continuePastBootstrapError() {
        currentScreen = LoaderScreen.PLAY
        startProcessRadar()
    }

    fun setWindowBackgrounded(backgrounded: Boolean) {
        windowBackgrounded = backgrounded
    }

    fun navigateTo(screen: LoaderScreen, fromKeyboard: Boolean = false) {
        lastNavWasKeyboard = fromKeyboard
        currentScreen = screen
        when (screen) {
            LoaderScreen.PLAY -> refreshProcessesNow()
            LoaderScreen.PROFILES -> refreshProfilesAndFriends()
            LoaderScreen.DIAGNOSTICS -> {
                refreshDiagnostics()
                refreshLogsNow()
            }
            LoaderScreen.SETTINGS -> {
                hasUnreadUpdate = false
            }
            else -> Unit
        }
    }

    private fun startProcessRadar() {
        radarJob?.cancel()
        radarJob = scope.launch {
            while (isActive) {
                val delayMs = if (windowBackgrounded && !settings.autoInject) {
                    RADAR_BACKGROUND_INTERVAL_MS
                } else {
                    RADAR_ACTIVE_INTERVAL_MS
                }
                delay(delayMs)
                val shouldPoll = !windowBackgrounded || settings.autoInject || launchState is LaunchState.Started
                if (shouldPoll && (currentScreen == LoaderScreen.PLAY || currentScreen == LoaderScreen.DIAGNOSTICS || settings.autoInject)) {
                    refreshProcessesNow()
                }
            }
        }
    }

    fun refreshProcessesNow() {
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            runCatching {
                val telemetry = withContext(Dispatchers.IO) {
                    LoaderBootstrapper.computePayloadTelemetry(settings.customAgentPath)
                }
                payloadPath = telemetry.path
                payloadExists = telemetry.exists
                payloadShaShort = telemetry.shaShort
                payloadSizeLabel = telemetry.sizeLabel

                val found = JvmInjector.scanProcesses(settings.showAllJvmProcesses)
                processes = found
                val livePids = found.mapTo(mutableSetOf()) { it.pid }
                autoInjectedPids.retainAll(livePids)
                preAgentSyncPids.retainAll(livePids)
                preAgentProbeCounts.keys.retainAll(livePids)

                if (instances.isEmpty()) {
                    instances = InstanceManager.discoverInstances(settings.customInstancesDir)
                }

                if (selectedPid == null || selectedPid !in livePids) {
                    selectedPid = found.firstOrNull()?.pid
                }

                // Resolve LaunchState.Started only when a NEW game process appears OR timeout elapses
                val curLaunch = launchState
                if (curLaunch is LaunchState.Started) {
                    val newMcRunning = found.any { it.isMinecraft && it.pid !in existingMcPidsAtLaunch }
                    val elapsed = System.currentTimeMillis() - launchStartedAtMs
                    if (newMcRunning || elapsed >= LAUNCH_STARTED_TIMEOUT_MS) {
                        val startedInst = launchStartedInstance
                        if (newMcRunning && settings.autoCleanAgentAfterLaunch && !curLaunch.vanillaOnly && startedInst != null) {
                            scope.launch { InstanceManager.cleanSingleInstance(startedInst) }
                        }
                        launchState = LaunchState.Idle
                        launchStartedInstance = null
                        existingMcPidsAtLaunch = emptySet()
                    }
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
                        sessionStartedAtMs = null
                    }
                } else if (
                    target != null &&
                    target.hasPreAgent &&
                    target.pid !in preAgentSyncPids &&
                    injectState == InjectState.Idle
                ) {
                    val probes = preAgentProbeCounts[target.pid] ?: 0
                    if (probes < MAX_PRE_AGENT_PROBES) {
                        preAgentProbeCounts[target.pid] = probes + 1
                        autoInjectedPids.add(target.pid)
                        if (JvmInjector.isClientActive(target.pid, forceProbe = true)) {
                            preAgentSyncPids.add(target.pid)
                            injectState = InjectState.Success(target.pid)
                            if (sessionStartedAtMs == null) {
                                sessionStartedAtMs = System.currentTimeMillis()
                            }
                        }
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
                    target.pid !in autoInjectedPids &&
                    autoInjectDelayJob?.isActive != true
                ) {
                    val delaySec = settings.autoInjectDelaySec.coerceIn(0, 10)
                    if (delaySec == 0) {
                        injectIntoSelected()
                    } else {
                        val scheduledPid = target.pid
                        autoInjectDelayJob = scope.launch {
                            delay(delaySec * 1000L)
                            if (settings.autoInject && selectedProcess?.pid == scheduledPid && injectState == InjectState.Idle) {
                                injectIntoSelected()
                            }
                        }
                    }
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
        if (isRefreshing) return
        isRefreshing = true
        scope.launch {
            try {
                runCatching {
                    instances = InstanceManager.discoverInstances(settings.customInstancesDir)
                }
                refreshProcessesNow()
                refreshProfilesAndFriends()
                refreshDiagnostics()
                if (currentScreen == LoaderScreen.DIAGNOSTICS) {
                    refreshLogsNow()
                }
                delay(320L)
            } finally {
                isRefreshing = false
            }
        }
    }

    fun selectProcess(pid: String) {
        selectedPid = pid
        JvmInjector.invalidatePidCache(pid)
        val current = injectState
        if (current is InjectState.Error || (current is InjectState.Success && current.pid != pid)) {
            injectState = InjectState.Idle
            sessionStartedAtMs = null
        }
    }

    fun triggerPrimaryHomeAction() {
        if (currentScreen != LoaderScreen.PLAY) return
        when (actionMode) {
            HomeActionMode.LAUNCH -> launchSelectedInstance(vanillaOnly = false)
            HomeActionMode.INJECT -> injectIntoSelected()
        }
    }

    fun launchSelectedInstance(vanillaOnly: Boolean = false) {
        val target = selectedInstance ?: run {
            launchState = LaunchState.Error(
                tr("Не найдено сборок Minecraft.", "No Minecraft instances found.")
            )
            return
        }
        if (!vanillaOnly && !target.isCompatible) {
            launchState = LaunchState.Error(
                tr("Профиль ${target.name} несовместим (нужен Fabric 1.21.11).", "Profile ${target.name} requires Fabric 1.21.11.")
            )
            return
        }
        if (!target.canDirectLaunch) {
            launchState = LaunchState.Error(
                tr(
                    "Запустите «${target.name}» в ${target.launcherName}, затем переключитесь на «Инжект в игру».",
                    "Start \"${target.name}\" in ${target.launcherName}, then switch to Inject Running."
                )
            )
            return
        }
        if (launchState is LaunchState.Launching || (launchState as? LaunchState.Started)?.instanceName == target.name) {
            return
        }

        launchState = LaunchState.Launching
        scope.launch {
            val result = if (vanillaOnly) {
                InstanceManager.launchInstanceVanilla(
                    instance = target,
                    ramAllocationMb = settings.ramAllocationMb,
                    gcPreset = settings.gcPreset,
                    isEnglish = isEnglish
                )
            } else {
                val telemetry = withContext(Dispatchers.IO) {
                    LoaderBootstrapper.computePayloadTelemetry(settings.customAgentPath)
                }
                payloadPath = telemetry.path
                payloadExists = telemetry.exists
                payloadShaShort = telemetry.shaShort
                payloadSizeLabel = telemetry.sizeLabel
                if (!telemetry.exists) {
                    launchState = LaunchState.Error(
                        tr("Файл агента aether-agent.jar не найден.", "aether-agent.jar payload was not found.")
                    )
                    return@launch
                }
                InstanceManager.launchInstanceWithAgent(
                    instance = target,
                    agentJar = telemetry.path,
                    ramAllocationMb = settings.ramAllocationMb,
                    gcPreset = settings.gcPreset,
                    isEnglish = isEnglish
                )
            }

            result.fold(
                onSuccess = {
                    existingMcPidsAtLaunch = processes.filter { it.isMinecraft }.map { it.pid }.toSet()
                    launchStartedAtMs = System.currentTimeMillis()
                    launchStartedInstance = target
                    launchState = LaunchState.Started(target.name, vanillaOnly)
                    dispatchPostAction()
                },
                onFailure = { err ->
                    launchState = LaunchState.Error(
                        err.message ?: tr("Не удалось запустить сборку.", "Failed to launch instance.")
                    )
                }
            )
        }
    }

    fun injectIntoSelected() {
        val target = selectedProcess ?: run {
            injectState = InjectState.Error(
                tr("Запущенный процесс Minecraft 1.21.11 не найден.", "No running Minecraft 1.21.11 process found.")
            )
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
            val telemetry = withContext(Dispatchers.IO) {
                LoaderBootstrapper.computePayloadTelemetry(settings.customAgentPath)
            }
            payloadPath = telemetry.path
            payloadExists = telemetry.exists
            payloadShaShort = telemetry.shaShort
            payloadSizeLabel = telemetry.sizeLabel
            if (!telemetry.exists) {
                injectState = InjectState.Error(
                    tr("Файл агента aether-agent.jar не найден.", "aether-agent.jar payload not found.")
                )
                return@launch
            }

            val result = JvmInjector.injectAgent(
                pid = target.pid,
                agentJar = telemetry.path,
                options = "mc=1.21.11;loader=fabric",
                isEnglish = isEnglish
            )
            result.fold(
                onSuccess = {
                    autoInjectedPids.add(target.pid)
                    injectState = InjectState.Success(target.pid)
                    sessionStartedAtMs = System.currentTimeMillis()
                    dispatchPostAction()
                },
                onFailure = { err ->
                    injectState = InjectState.Error(
                        err.message ?: tr("Ошибка подключения к JVM (Attach API).", "Failed to attach to JVM.")
                    )
                }
            )
        }
    }

    private fun dispatchPostAction() {
        val behavior = settings.effectivePostAction
        if (behavior == PostActionBehavior.KEEP_OPEN) return
        scope.launch {
            delay(800L)
            postActionRequest = behavior
        }
    }

    // -------------------------------------------------------------------------
    // Instance Mod Toggle Drawer & Folders
    // -------------------------------------------------------------------------

    fun loadModsForSelectedInstance() {
        val target = selectedInstance ?: run {
            instanceMods = emptyList()
            return
        }
        isLoadingMods = true
        scope.launch {
            try {
                instanceMods = InstanceManager.listInstanceMods(target)
            } finally {
                isLoadingMods = false
            }
        }
    }

    fun toggleInstanceMod(mod: InstanceModItem) {
        scope.launch {
            InstanceManager.toggleInstanceMod(mod).onSuccess { updated ->
                instanceMods = instanceMods.map { if (it.fullPath == mod.fullPath) updated else it }
                    .sortedWith(compareByDescending<InstanceModItem> { it.enabled }.thenBy { it.displayName.lowercase() })
                // Re-scan instance metadata so mod count & badges stay fresh
                instances = InstanceManager.discoverInstances(settings.customInstancesDir)
            }
        }
    }

    fun openInstanceFolder(inst: GameInstanceInfo) {
        scope.launch { PlatformInfo.openDirectory(Paths.get(inst.instanceDirPath)) }
    }

    fun openInstanceModsFolder(inst: GameInstanceInfo) {
        scope.launch {
            val base = if (inst.gameDirPath.isNotBlank()) Paths.get(inst.gameDirPath) else Paths.get(inst.instanceDirPath)
            PlatformInfo.openDirectory(base.resolve("mods"))
        }
    }

    fun openInstanceScreenshotsFolder(inst: GameInstanceInfo) {
        scope.launch {
            val base = if (inst.gameDirPath.isNotBlank()) Paths.get(inst.gameDirPath) else Paths.get(inst.instanceDirPath)
            PlatformInfo.openDirectory(base.resolve("screenshots"))
        }
    }

    fun openInstanceLatestLog(inst: GameInstanceInfo) {
        scope.launch {
            val base = if (inst.gameDirPath.isNotBlank()) Paths.get(inst.gameDirPath) else Paths.get(inst.instanceDirPath)
            val log = base.resolve("logs").resolve("latest.log")
            if (withContext(Dispatchers.IO) { Files.isRegularFile(log) }) {
                PlatformInfo.openFile(log)
            } else {
                PlatformInfo.openDirectory(base.resolve("logs"))
            }
        }
    }

    // -------------------------------------------------------------------------
    // Profiles & Friends Management
    // -------------------------------------------------------------------------

    fun refreshProfilesAndFriends() {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { ProfileRepository.loadAll() }
            activeProfileName = snap.activeProfileName
            profiles = snap.profiles
            friends = snap.friends
        }
    }

    fun activateProfile(name: String) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ProfileRepository.activateProfile(name) }
            profileBanner = if (ok) {
                tr("Активный профиль: $name", "Active profile: $name")
            } else {
                tr("Не удалось активировать профиль $name", "Could not activate profile $name")
            }
            refreshProfilesAndFriends()
        }
    }

    fun createProfileFromCurrent(rawName: String) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { ProfileRepository.createProfileFromCurrent(rawName) }
            res.fold(
                onSuccess = { name ->
                    profileBanner = tr("Профиль «$name» сохранён", "Profile \"$name\" saved")
                },
                onFailure = { err ->
                    profileBanner = if (err.message == "invalid_name") {
                        tr("Введите корректное имя профиля (не «client»)", "Enter a valid profile name (not \"client\")")
                    } else {
                        tr("Ошибка сохранения профиля", "Failed to save profile")
                    }
                }
            )
            refreshProfilesAndFriends()
        }
    }

    fun saveCurrentIntoProfile(name: String) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ProfileRepository.saveCurrentIntoProfile(name) }
            profileBanner = if (ok) {
                tr("Текущие настройки сохранены в «$name»", "Saved current config into \"$name\"")
            } else {
                tr("Не удалось обновить профиль «$name»", "Failed to save into \"$name\"")
            }
            refreshProfilesAndFriends()
        }
    }

    fun duplicateProfile(sourceName: String) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { ProfileRepository.duplicateProfile(sourceName) }
            res.fold(
                onSuccess = { copyName ->
                    profileBanner = tr("Создана копия «$copyName»", "Duplicated as \"$copyName\"")
                },
                onFailure = {
                    profileBanner = tr("Не удалось дублировать профиль", "Failed to duplicate profile")
                }
            )
            refreshProfilesAndFriends()
        }
    }

    fun renameProfile(oldName: String, newRawName: String) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { ProfileRepository.renameProfile(oldName, newRawName) }
            res.fold(
                onSuccess = { renamed ->
                    profileBanner = tr("Профиль переименован в «$renamed»", "Renamed profile to \"$renamed\"")
                },
                onFailure = { err ->
                    profileBanner = when (err.message) {
                        "name_exists" -> tr("Профиль с таким именем уже существует", "A profile with that name already exists")
                        "invalid_name" -> tr("Введите корректное новое имя профиля", "Enter a valid profile name")
                        else -> tr("Не удалось переименовать профиль", "Failed to rename profile")
                    }
                }
            )
            refreshProfilesAndFriends()
        }
    }

    fun deleteProfile(name: String) {
        if (name == "client") return
        scope.launch {
            withContext(Dispatchers.IO) { ProfileRepository.deleteProfile(name) }
            profileBanner = tr("Профиль «$name» удалён", "Profile \"$name\" deleted")
            refreshProfilesAndFriends()
        }
    }

    fun createProfileFromTemplate(template: ProfileTemplate) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { ProfileRepository.createFromTemplate(template) }
            res.fold(
                onSuccess = { name ->
                    profileBanner = tr("Шаблон «$name» создан и активирован", "Template \"$name\" created & activated")
                },
                onFailure = {
                    profileBanner = tr("Не удалось создать шаблон", "Failed to create template")
                }
            )
            refreshProfilesAndFriends()
        }
    }

    fun exportProfileToClipboard(name: String) {
        scope.launch {
            val code = withContext(Dispatchers.IO) { ProfileRepository.exportProfileToCode(name) }
            profileBanner = if (code != null && ClipboardUtils.copyText(code)) {
                tr("Код aether:// профиля «$name» скопирован", "Copied aether:// code for \"$name\"")
            } else {
                tr("Не удалось экспортировать профиль", "Failed to export profile")
            }
        }
    }

    fun importProfileFromClipboard(rawName: String) {
        scope.launch {
            val clip = withContext(Dispatchers.IO) { ClipboardUtils.readText().orEmpty() }
            val result = withContext(Dispatchers.IO) { ProfileRepository.importProfileFromCode(clip, rawName) }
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

    fun exportProfileToFile(name: String) {
        scope.launch {
            val dest = PlatformInfo.chooseFile(
                title = tr("Экспорт профиля $name", "Export Profile $name"),
                extensionDescription = "JSON Config (*.json)",
                extension = "json",
                initialDir = LauncherPaths.configsDir,
                saveMode = true,
                defaultFileName = "$name.json"
            ) ?: return@launch
            val res = withContext(Dispatchers.IO) { ProfileRepository.exportProfileToFile(name, dest) }
            res.fold(
                onSuccess = { saved ->
                    profileBanner = tr("Экспортировано в ${saved.fileName}", "Exported to ${saved.fileName}")
                },
                onFailure = {
                    profileBanner = tr("Ошибка экспорта в файл", "Failed to export profile file")
                }
            )
        }
    }

    fun importProfileFromFile() {
        scope.launch {
            val src = PlatformInfo.chooseFile(
                title = tr("Импорт профиля (.json)", "Import Profile (.json)"),
                extensionDescription = "JSON Config (*.json)",
                extension = "json",
                initialDir = LauncherPaths.configsDir,
                saveMode = false
            ) ?: return@launch
            val res = withContext(Dispatchers.IO) { ProfileRepository.importProfileFromFile(src) }
            res.fold(
                onSuccess = { name ->
                    profileBanner = tr("Импортирован профиль «$name»", "Imported profile \"$name\"")
                    refreshProfilesAndFriends()
                },
                onFailure = {
                    profileBanner = tr("Файл не является корректным JSON конфигом", "Selected file is not a valid JSON config")
                }
            )
        }
    }

    fun addFriend(rawName: String): Boolean {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return false
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                ProfileRepository.addFriends(trimmed, isEnglish = isEnglish)
            }
            friends = res.friends
            friendBanner = res.errorMessage
        }
        return true
    }

    fun removeFriend(name: String) {
        scope.launch {
            friends = withContext(Dispatchers.IO) { ProfileRepository.removeFriend(name) }
        }
    }

    fun dismissProfileBanner() {
        profileBanner = null
    }

    fun dismissFriendBanner() {
        friendBanner = null
    }

    // -------------------------------------------------------------------------
    // Diagnostics, Live Logs & Safe Maintenance
    // -------------------------------------------------------------------------

    fun refreshDiagnostics() {
        diagnosticsJob?.cancel()
        diagnosticsJob = scope.launch {
            val snap = withContext(Dispatchers.IO) {
                DiagnosticsService.runHealthChecks(settings.customAgentPath, instances, processes)
            }
            payloadPath = snap.telemetry.path
            payloadExists = snap.telemetry.exists
            payloadShaShort = snap.telemetry.shaShort
            payloadSizeLabel = snap.telemetry.sizeLabel
            diagnosticChecks = snap.checks
        }
    }

    fun refreshLogsNow() {
        logsJob?.cancel()
        logsJob = scope.launch {
            val snap = withContext(Dispatchers.IO) {
                DiagnosticsService.readLiveLogs(selectedInstance)
            }
            liveLogs = snap.entries
            logSourcePath = snap.sourcePath
            logHeuristicHintRu = snap.heuristicHintRu
            logHeuristicHintEn = snap.heuristicHintEn
        }
    }

    fun copyLogsToClipboard(entries: List<LogEntry>) {
        val text = entries.joinToString("\n") { "[${it.timestamp}] [${it.level.name}/${it.source}] ${it.message}" }
        diagnosticBanner = if (text.isNotBlank() && ClipboardUtils.copyText(text)) {
            tr("Логи скопированы в буфер обмена (${entries.size} строк)", "Copied ${entries.size} log lines to clipboard")
        } else {
            tr("Нет строк для копирования", "No log lines to copy")
        }
    }

    fun runDiagnosticQuickFix(fix: DiagnosticQuickFix) {
        when (fix) {
            DiagnosticQuickFix.REEXTRACT_AGENT -> {
                scope.launch {
                    val telemetry = withContext(Dispatchers.IO) {
                        LoaderBootstrapper.forceReextractEmbeddedAgent()
                    }
                    payloadPath = telemetry.path
                    payloadExists = telemetry.exists
                    payloadShaShort = telemetry.shaShort
                    payloadSizeLabel = telemetry.sizeLabel
                    diagnosticBanner = if (telemetry.exists) {
                        DiagnosticsService.formatQuickFixHelp(fix, isEnglish)
                    } else {
                        tr("Не удалось извлечь встроенный агент", "Failed to extract embedded agent")
                    }
                    refreshDiagnostics()
                }
            }
            DiagnosticQuickFix.LOCATE_INSTANCES -> {
                browseCustomInstancesDir()
            }
            DiagnosticQuickFix.JAVA_HELP -> {
                diagnosticBanner = DiagnosticsService.formatQuickFixHelp(fix, isEnglish)
            }
            DiagnosticQuickFix.OPEN_PAYLOADS -> {
                openPayloadsFolder()
            }
        }
    }

    fun copyDiagnosticReportToClipboard() {
        val report = DiagnosticsService.formatDiagnosticReport(
            attachReady = attachReady,
            payloadPath = payloadPath,
            payloadExists = payloadExists,
            payloadSizeLabel = payloadSizeLabel,
            payloadShaShort = payloadShaShort,
            instances = instances,
            processes = processes,
            recentLogs = liveLogs
        )
        diagnosticBanner = if (ClipboardUtils.copyText(report)) {
            tr("Отчёт скопирован в буфер обмена", "Diagnostic report copied to clipboard")
        } else {
            tr("Не удалось скопировать отчёт", "Could not access system clipboard")
        }
    }

    fun dismissDiagnosticBanner() {
        diagnosticBanner = null
    }

    /**
     * Safe Maintenance:
     * - [cleanTempAndFlags]: cleans temp caches, logs, cached payloads, and strips `-javaagent` from instance.cfg.
     * - [resetUiSettingsOnly]: resets ONLY `loader_settings.json` UI preferences.
     * Strictly NEVER deletes user named profiles (`configs/<name>.json`), `friends.json`, or `waypoints.json`!
     */
    fun runSafeMaintenance(cleanTempAndFlags: Boolean, resetUiSettingsOnly: Boolean) {
        if (!cleanTempAndFlags && !resetUiSettingsOnly) return
        scope.launch {
            runCatching {
                var cleanedInstances = 0
                if (cleanTempAndFlags) {
                    cleanedInstances = withContext(Dispatchers.IO) {
                        DiagnosticsService.cleanTempCachesAndAgentFlags(settings.customInstancesDir)
                    }
                }
                if (resetUiSettingsOnly) {
                    val fresh = withContext(Dispatchers.IO) {
                        DiagnosticsService.resetLauncherUiSettingsOnly()
                    }
                    settings = fresh
                }

                // Immediately recompute payload telemetry so sidebar & Play never show stale "Agent ready"
                val existsAfter = withContext(Dispatchers.IO) {
                    val currentTarget = if (settings.customAgentPath.isNotBlank()) {
                        runCatching { Paths.get(settings.customAgentPath.trim()) }.getOrNull()
                    } else {
                        LauncherPaths.payloadsDir.resolve("aether-agent.jar")
                    }
                    currentTarget != null && Files.isRegularFile(currentTarget)
                }
                if (cleanTempAndFlags && !existsAfter) {
                    payloadExists = false
                    payloadShaShort = "—"
                    payloadSizeLabel = "—"
                }

                traceCleanBanner = when {
                    cleanTempAndFlags && resetUiSettingsOnly -> tr(
                        "Временные кэши очищены (сборок: $cleanedInstances), UI-настройки сброшены. Ваши профили сохранены.",
                        "Temp caches cleaned ($cleanedInstances instances) and UI settings reset. Your profiles were preserved."
                    )
                    cleanTempAndFlags -> tr(
                        "Кэши, логи и -javaagent очищены (сборок: $cleanedInstances). Ваши профили сохранены.",
                        "Temp caches, logs, and -javaagent cleaned ($cleanedInstances instances). Profiles preserved."
                    )
                    else -> tr(
                        "UI-настройки лаунчера сброшены к значениям по умолчанию. Профили игры сохранены.",
                        "Launcher UI settings reset to defaults. All game profiles preserved."
                    )
                }
                refreshProfilesAndFriends()
                refreshDiagnostics()
                refreshLogsNow()
            }.onFailure { err ->
                traceCleanBanner = tr("Ошибка очистки: ${err.message}", "Cleanup failed: ${err.message}")
            }
        }
    }

    fun dismissTraceCleanBanner() {
        traceCleanBanner = null
    }

    // -------------------------------------------------------------------------
    // Settings, File Pickers, Updates & Safe Reset
    // -------------------------------------------------------------------------

    fun updateSettings(newSettings: LoaderSettings) {
        val prev = settings
        val synced = newSettings.copy(
            minimizeAfterInject = newSettings.postActionBehavior == PostActionBehavior.MINIMIZE
        )
        settings = synced

        if (prev.customAgentPath != synced.customAgentPath) pendingAgentPathChanged = true
        if (prev.showAllJvmProcesses != synced.showAllJvmProcesses) pendingShowAllChanged = true
        if (prev.customInstancesDir != synced.customInstancesDir) pendingInstancesDirChanged = true
        val channelChanged = prev.releaseChannel != synced.releaseChannel

        if (channelChanged) {
            updateInfo = null
            hasUnreadUpdate = false
        }

        settingsSaveJob?.cancel()
        settingsSaveJob = scope.launch {
            delay(280)
            val doAgent = pendingAgentPathChanged
            val doShowAll = pendingShowAllChanged
            val doInstances = pendingInstancesDirChanged
            pendingAgentPathChanged = false
            pendingShowAllChanged = false
            pendingInstancesDirChanged = false

            val telemetry = withContext(Dispatchers.IO) {
                runCatching { LauncherStateStore.save(settings) }
                if (doAgent) LoaderBootstrapper.computePayloadTelemetry(settings.customAgentPath) else null
            }
            if (telemetry != null) {
                payloadPath = telemetry.path
                payloadExists = telemetry.exists
                payloadShaShort = telemetry.shaShort
                payloadSizeLabel = telemetry.sizeLabel
            }
            if (doShowAll) {
                refreshProcessesNow()
            }
            if (doInstances) {
                instances = InstanceManager.discoverInstances(settings.customInstancesDir)
                refreshDiagnostics()
            }
        }
    }

    fun browseCustomAgentPath() {
        scope.launch {
            val picked = PlatformInfo.chooseFile(
                title = tr("Выберите aether-agent.jar", "Select aether-agent.jar"),
                extensionDescription = "Java Archive (*.jar)",
                extension = "jar",
                initialDir = LauncherPaths.payloadsDir,
                saveMode = false
            ) ?: return@launch
            updateSettings(settings.copy(customAgentPath = picked.toString()))
        }
    }

    fun browseCustomInstancesDir() {
        scope.launch {
            val initial = settings.customInstancesDir.trim().takeIf { it.isNotEmpty() }
                ?.let { runCatching { Paths.get(it) }.getOrNull() }
            val picked = PlatformInfo.chooseDirectory(
                title = tr("Выберите папку сборок", "Select Instances Directory"),
                initialDir = initial
            ) ?: return@launch
            updateSettings(settings.copy(customInstancesDir = picked.toString()))
            diagnosticBanner = tr(
                "Добавлена папка сборок: ${picked.fileName}",
                "Custom instances folder set: ${picked.fileName}"
            )
        }
    }

    fun openPayloadsFolder() {
        scope.launch { PlatformInfo.openDirectory(LauncherPaths.payloadsDir) }
    }

    fun openConfigsFolder() {
        scope.launch { PlatformInfo.openDirectory(LauncherPaths.configsDir) }
    }

    fun openRootFolder() {
        scope.launch { PlatformInfo.openDirectory(LauncherPaths.rootDir) }
    }

    /**
     * Safely resets ONLY active `client.json` — never wipes user's personal named profiles!
     */
    fun resetClientConfig() {
        scope.launch {
            val banner = withContext(Dispatchers.IO) {
                resetClientConfigBlocking()
            }
            configResetBanner = banner
            refreshProfilesAndFriends()
        }
    }

    internal fun resetClientConfigBlocking(configsDir: Path = LauncherPaths.configsDir): String =
        ProfileRepository.resetActiveClientConfigOnly(configsDir, isEnglish)

    fun dismissConfigResetBanner() {
        configResetBanner = null
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        scope.launch {
            UpdateManager.checkUpdate(
                channel = settings.releaseChannel,
                isEnglish = isEnglish
            ).fold(
                onSuccess = { info ->
                    updateInfo = info
                    isCheckingUpdate = false
                    if (info.isAvailable) {
                        hasUnreadUpdate = currentScreen != LoaderScreen.SETTINGS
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

    fun markUpdateRead() {
        hasUnreadUpdate = false
    }

    fun downloadAndApplyUpdate() {
        val info = updateInfo ?: return
        if (isDownloadingUpdate) return
        isDownloadingUpdate = true
        updateProgress = 0f
        updateDownloadedBytes = 0L
        updateTotalBytes = info.assetSizeBytes
        scope.launch {
            UpdateManager.downloadUpdate(
                downloadUrl = info.downloadUrl,
                isEnglish = isEnglish
            ) { prog, downloaded, total ->
                scope.launch {
                    updateProgress = prog
                    updateDownloadedBytes = downloaded
                    updateTotalBytes = total
                }
            }.fold(
                onSuccess = { downloadedPath ->
                    isDownloadingUpdate = false
                    updateBanner = tr(
                        "Обновление v${info.version} сохранено: $downloadedPath. Перезапустите AppImage/лаунчер для применения.",
                        "Update v${info.version} saved to $downloadedPath. Restart launcher/AppImage to apply."
                    )
                },
                onFailure = { err ->
                    isDownloadingUpdate = false
                    updateBanner = tr("Ошибка скачивания: ${err.message}", "Download failed: ${err.message}")
                }
            )
        }
    }

    fun openUpdateReleasePage() {
        val url = updateInfo?.htmlUrl?.takeIf { it.isNotBlank() } ?: UpdateManager.RELEASES_PAGE_URL
        scope.launch { PlatformInfo.openUrl(url) }
    }

    fun dismissUpdateBanner() {
        updateBanner = null
    }

    fun dismissAllBanners(): Boolean {
        val hadAny = profileBanner != null ||
            friendBanner != null ||
            diagnosticBanner != null ||
            configResetBanner != null ||
            updateBanner != null ||
            traceCleanBanner != null ||
            launchState is LaunchState.Error ||
            injectState is InjectState.Error
        profileBanner = null
        friendBanner = null
        diagnosticBanner = null
        configResetBanner = null
        updateBanner = null
        traceCleanBanner = null
        if (launchState is LaunchState.Error) launchState = LaunchState.Idle
        if (injectState is InjectState.Error) injectState = InjectState.Idle
        return hadAny
    }

    fun close() {
        val hadPendingSave = settingsSaveJob?.isActive == true
        settingsSaveJob?.cancel()
        autoInjectDelayJob?.cancel()
        if (hadPendingSave) {
            runCatching { LauncherStateStore.save(settings) }
        }
        scope.cancel()
    }

    private fun tr(ru: String, en: String): String = LauncherStrings.tr(isEnglish, ru, en)
}
