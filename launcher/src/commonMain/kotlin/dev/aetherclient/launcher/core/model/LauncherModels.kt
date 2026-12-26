package dev.aetherclient.launcher.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PaletteStyleOption(val title: String) {
    TONAL_SPOT("Tonal"),
    VIBRANT("Vibrant"),
    EXPRESSIVE("Expressive"),
    NEUTRAL("Neutral")
}

@Serializable
enum class PostActionBehavior {
    KEEP_OPEN,
    MINIMIZE,
    HIDE_TO_TRAY,
    CLOSE
}

@Serializable
enum class ReleaseChannel {
    STABLE,
    BETA
}

@Serializable
enum class GcPreset {
    PRESERVE,
    G1GC,
    GEN_ZGC
}

@Serializable
data class LoaderSettings(
    val darkMode: Boolean = true,
    val seedColorHex: Long = 0xFF7C5CFF,
    val paletteStyle: PaletteStyleOption = PaletteStyleOption.TONAL_SPOT,
    val language: String = "RU",
    val autoInject: Boolean = false,
    val minimizeAfterInject: Boolean = false,
    val showAllJvmProcesses: Boolean = false,
    val customAgentPath: String = "",
    val selectedInstanceId: String = "",
    val postActionBehavior: PostActionBehavior = PostActionBehavior.KEEP_OPEN,
    val releaseChannel: ReleaseChannel = ReleaseChannel.STABLE,
    val autoCheckUpdates: Boolean = true,
    val autoInjectDelaySec: Int = 0,
    val reducedMotion: Boolean = false,
    val customInstancesDir: String = "",
    val autoCleanAgentAfterLaunch: Boolean = false,
    val gcPreset: GcPreset = GcPreset.PRESERVE,
    val ramAllocationMb: Int = 0,
    val windowWidthDp: Float = 820f,
    val windowHeightDp: Float = 530f
) {
    val effectivePostAction: PostActionBehavior
        get() = if (postActionBehavior == PostActionBehavior.KEEP_OPEN && minimizeAfterInject) {
            PostActionBehavior.MINIMIZE
        } else {
            postActionBehavior
        }
}

data class JvmProcessInfo(
    val pid: String,
    val displayName: String,
    val title: String,
    val subtitle: String,
    val isMinecraft: Boolean,
    val hasPreAgent: Boolean = false,
    val mcVersion: String = "",
    val isCompatible12111: Boolean = true
)

data class GameInstanceInfo(
    val id: String,
    val name: String,
    val launcherName: String,
    val launcherBinary: String,
    val instanceDirPath: String,
    val mcVersion: String,
    val isFabric: Boolean,
    val isCompatible: Boolean,
    val launcherCommand: List<String> = if (launcherBinary.isNotBlank()) listOf(launcherBinary) else emptyList(),
    val folderName: String = id.substringAfter(':', id),
    val canDirectLaunch: Boolean = launcherCommand.isNotEmpty(),
    val detectedRamMb: Int? = null,
    val modCount: Int = 0,
    val hasFabricApi: Boolean = false,
    val perfModBadges: List<String> = emptyList(),
    val gameDirPath: String = ""
)

data class InstanceModItem(
    val fileName: String,
    val displayName: String,
    val enabled: Boolean,
    val sizeKb: Long,
    val fullPath: String
)

data class ClientProfileItem(
    val name: String,
    val isActive: Boolean,
    val enabledCount: Int,
    val modifiedLabel: String,
    val categoryCounts: Map<String, Int> = emptyMap(),
    val favoritesCount: Int = 0,
    val hudCount: Int = 0
)

enum class ProfileTemplate(val defaultName: String) {
    PVP_121("pvp_1_21"),
    CLEAN_SMP("clean_smp"),
    CINEMATIC("cinematic")
}

enum class DiagnosticQuickFix {
    REEXTRACT_AGENT,
    LOCATE_INSTANCES,
    JAVA_HELP,
    OPEN_PAYLOADS
}

data class DiagnosticCheckItem(
    val titleRu: String,
    val titleEn: String,
    val detailRu: String,
    val detailEn: String,
    val ok: Boolean,
    val warning: Boolean = false,
    val quickFix: DiagnosticQuickFix? = null
)

enum class LogLevel {
    INFO,
    WARN,
    ERROR,
    AETHER
}

data class LogEntry(
    val timestamp: String,
    val level: LogLevel,
    val source: String,
    val message: String
)

data class BootstrapState(
    val stepTitle: String,
    val stepDetail: String,
    val progress: Float,
    val errorMessage: String? = null
)

sealed interface InjectState {
    data object Idle : InjectState
    data object Injecting : InjectState
    data class Success(val pid: String) : InjectState
    data class Error(val message: String) : InjectState
}

sealed interface LaunchState {
    data object Idle : LaunchState
    data object Launching : LaunchState
    data class Started(val instanceName: String, val vanillaOnly: Boolean = false) : LaunchState
    data class Error(val message: String) : LaunchState
}
