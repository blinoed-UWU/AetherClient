package dev.aetherclient.launcher

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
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
        val outDir = Paths.get(
            "/home/mark/.gemini/antigravity/brain/51fe65d5-dd4b-477e-8b42-596c21c94be5/scratch/launcher_shots"
        )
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
                    width = 1140,
                    height = 750,
                    density = Density(1.5f)
                ) {
                    AetherLauncherApp(controller = controller)
                }
                try {
                    // Pump a few frames so async Compose resources (bundled Inter/Noto fonts & logo PNG) resolve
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
}
