package dev.aetherclient.launcher

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.aetherclient.launcher.core.model.ClientProfileItem
import dev.aetherclient.launcher.core.model.DiagnosticCheckItem
import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.model.LogEntry
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.core.model.JvmProcessInfo
import dev.aetherclient.launcher.core.model.PaletteStyleOption
import dev.aetherclient.launcher.core.update.UpdateInfo
import dev.aetherclient.launcher.ui.state.HomeActionMode
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.state.LoaderScreen
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertTrue

class LauncherUiSnapshotTest {
    @Test
    fun `renders all four launcher screens in dark and light themes cleanly`() {
        val outDir = Paths.get(System.getProperty("aether.snapshotDir", "build/reports/ui-snapshots"))
        Files.createDirectories(outDir)

        val screens = listOf(
            LoaderScreen.PLAY to "play",
            LoaderScreen.PROFILES to "profiles",
            LoaderScreen.DIAGNOSTICS to "diagnostics",
            LoaderScreen.SETTINGS to "settings"
        )

        for (dark in listOf(true, false)) {
            val themeName = if (dark) "dark" else "light"
            for ((screen, screenName) in screens) {
                val controller = LauncherController(autoStart = false)
                controller.seedPreviewStateForTest(screen = screen, darkMode = dark, language = "RU")
                val scene = ImageComposeScene(
                    width = 1230,
                    height = 795,
                    density = Density(1.5f)
                ) {
                    AetherLauncherApp(controller = controller)
                }
                try {
                    // Pump a few frames so async Compose resources (bundled Inter font & logo PNG) resolve
                    var img = scene.render(0L)
                    for (frame in 1..6) {
                        Thread.sleep(35L)
                        img = scene.render(frame * 16_000_000L)
                    }
                    val pngBytes = img.encodeToData(EncodedImageFormat.PNG)?.bytes
                    assertTrue(pngBytes != null && pngBytes.size > 5_000, "Rendered PNG too small for $screenName-$themeName")
                    val target = outDir.resolve("${screenName}_${themeName}.png")
                    Files.write(target, pngBytes)
                } finally {
                    scene.close()
                    controller.close()
                }
            }
        }
    }

    /**
     * Deterministic preview data helper kept strictly inside desktopTest (never bundled in production).
     */
    private fun LauncherController.seedPreviewStateForTest(
        screen: LoaderScreen,
        darkMode: Boolean,
        language: String = "RU"
    ) {
        settings = settings.copy(
            darkMode = darkMode,
            language = language,
            seedColorHex = 0xFF7C5CFF,
            paletteStyle = PaletteStyleOption.TONAL_SPOT
        )
        currentScreen = screen
        attachReady = true
        payloadExists = true
        payloadShaShort = "a4f91c2e8b03"
        payloadSizeLabel = "3.42 MB"
        instances = listOf(
            GameInstanceInfo(
                id = "PrismLauncher:fabric-1.21.11",
                name = "Optimization 1.21.11",
                launcherName = "PrismLauncher",
                launcherBinary = "/usr/bin/prismlauncher",
                instanceDirPath = "/home/user/.local/share/PrismLauncher/instances/fabric-1.21.11",
                mcVersion = "1.21.11",
                isFabric = true,
                isCompatible = true,
                folderName = "fabric-1.21.11",
                canDirectLaunch = true,
                detectedRamMb = 4096,
                modCount = 18,
                hasFabricApi = true,
                perfModBadges = listOf("Sodium", "Lithium", "Iris", "ImmediatelyFast"),
                gameDirPath = "/home/user/.local/share/PrismLauncher/instances/fabric-1.21.11/minecraft"
            ),
            GameInstanceInfo(
                id = "FreesmLauncher:vanilla-1.20.4",
                name = "Survival 1.20.4",
                launcherName = "FreesmLauncher",
                launcherBinary = "/usr/bin/freesmlauncher",
                instanceDirPath = "/home/user/.local/share/FreesmLauncher/instances/vanilla-1.20.4",
                mcVersion = "1.20.4",
                isFabric = false,
                isCompatible = false,
                folderName = "vanilla-1.20.4",
                canDirectLaunch = true,
                detectedRamMb = 2048,
                modCount = 0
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
            ClientProfileItem(
                name = "visuals_clean",
                isActive = true,
                enabledCount = 19,
                modifiedLabel = "16.12 15:40",
                categoryCounts = mapOf("VISUAL" to 6, "HUD" to 5, "PLAYER" to 4, "WORLD" to 4),
                favoritesCount = 5,
                hudCount = 8
            ),
            ClientProfileItem(
                name = "minimal_fps",
                isActive = false,
                enabledCount = 8,
                modifiedLabel = "15.12 21:12",
                categoryCounts = mapOf("HUD" to 4, "UTILITY" to 2, "CLIENT" to 2),
                favoritesCount = 2,
                hudCount = 4
            ),
            ClientProfileItem(
                name = "client",
                isActive = false,
                enabledCount = 14,
                modifiedLabel = "16.12 15:40",
                categoryCounts = mapOf("HUD" to 5, "VISUAL" to 4, "PLAYER" to 3, "WORLD" to 2),
                favoritesCount = 3,
                hudCount = 6
            )
        )
        friends = listOf("KairoMC", "LuminaDev", "VortexPlay")
        diagnosticChecks = listOf(
            DiagnosticCheckItem("Java Runtime", "Java Runtime", "Java 21.0.5 (Eclipse Adoptium)", "Java 21.0.5 (Eclipse Adoptium)", ok = true),
            DiagnosticCheckItem("Java Attach API (jdk.attach)", "Java Attach API (jdk.attach)", "Доступен для динамического инжекта", "Available for dynamic injection", ok = true),
            DiagnosticCheckItem("Агент aether-agent.jar", "Payload aether-agent.jar", "3.42 MB · SHA-256: a4f91c2e8b03", "3.42 MB · SHA-256: a4f91c2e8b03", ok = true),
            DiagnosticCheckItem("Сборки Fabric 1.21.11", "Fabric 1.21.11 Instances", "Совместимых: 1 из 2", "Compatible: 1 of 2", ok = true),
            DiagnosticCheckItem("Процессы Minecraft", "Minecraft Processes", "Обнаружено: 1 (PID 48210)", "Detected: 1 (PID 48210)", ok = true)
        )
        liveLogs = listOf(
            LogEntry("15:40:01", LogLevel.INFO, "MC", "Loading Minecraft 1.21.11 with Fabric Loader 0.19.5"),
            LogEntry("15:40:03", LogLevel.AETHER, "Aether", "AetherClient initialized (NanoVG Liquid Glass ready)")
        )
        updateInfo = UpdateInfo(
            version = "1.3.1",
            releaseNotes = "## What's New in v1.3.1\n- Zero-warning build & stability fixes\n- Smarter auto-clean & RAM/GC handling\n- Phantom-free templates & improved A11y",
            downloadUrl = "https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.jar",
            isAvailable = false,
            publishedAt = "2026-12-17",
            assetSizeBytes = 14_500_000L
        )
    }
}
