package dev.aetherclient.launcher.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.lang.management.ManagementFactory
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

enum class OsType {
    WINDOWS,
    MACOS,
    LINUX
}

object PlatformInfo {
    val os: OsType by lazy {
        val name = System.getProperty("os.name").lowercase()
        when {
            name.contains("win") -> OsType.WINDOWS
            name.contains("mac") || name.contains("darwin") -> OsType.MACOS
            else -> OsType.LINUX
        }
    }

    suspend fun openDirectory(path: Path) = withContext(Dispatchers.IO) {
        openDirectoryBlocking(path)
    }

    fun openDirectoryBlocking(path: Path) {
        runCatching {
            Files.createDirectories(path)
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(path.toFile())
                return
            }
            when (os) {
                OsType.LINUX -> ProcessBuilder("xdg-open", path.toAbsolutePath().toString()).start()
                OsType.MACOS -> ProcessBuilder("open", path.toAbsolutePath().toString()).start()
                OsType.WINDOWS -> ProcessBuilder("explorer", path.toAbsolutePath().toString()).start()
            }
        }
    }

    suspend fun openFile(path: Path) = withContext(Dispatchers.IO) {
        runCatching {
            if (!Files.exists(path)) return@runCatching
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(path.toFile())
                return@runCatching
            }
            when (os) {
                OsType.LINUX -> ProcessBuilder("xdg-open", path.toAbsolutePath().toString()).start()
                OsType.MACOS -> ProcessBuilder("open", path.toAbsolutePath().toString()).start()
                OsType.WINDOWS -> ProcessBuilder("cmd.exe", "/c", "start", "", path.toAbsolutePath().toString()).start()
            }
        }
    }

    suspend fun openUrl(url: String) = withContext(Dispatchers.IO) {
        runCatching {
            val uri = URI.create(url)
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
                return@runCatching
            }
            when (os) {
                OsType.LINUX -> ProcessBuilder("xdg-open", url).start()
                OsType.MACOS -> ProcessBuilder("open", url).start()
                OsType.WINDOWS -> ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
            }
        }
    }

    /**
     * Reads total physical host RAM in megabytes (used to calibrate the Play RAM slider safe zone).
     */
    fun totalSystemMemoryMb(): Long {
        return runCatching {
            val bean = ManagementFactory.getOperatingSystemMXBean()
            val method = bean.javaClass.getMethod("getTotalMemorySize")
            method.isAccessible = true
            val bytes = (method.invoke(bean) as? Long) ?: 0L
            if (bytes > 0L) bytes / (1024L * 1024L) else 8192L
        }.getOrElse {
            runCatching {
                val bean = ManagementFactory.getOperatingSystemMXBean()
                val method = bean.javaClass.getMethod("getTotalPhysicalMemorySize")
                method.isAccessible = true
                val bytes = (method.invoke(bean) as? Long) ?: 0L
                if (bytes > 0L) bytes / (1024L * 1024L) else 8192L
            }.getOrDefault(8192L)
        }
    }

    suspend fun chooseFile(
        title: String,
        extensionDescription: String,
        extension: String,
        initialDir: Path? = null,
        saveMode: Boolean = false,
        defaultFileName: String? = null
    ): Path? = withContext(Dispatchers.IO) {
        var selected: File? = null
        runCatching {
            val task = Runnable {
                val chooser = JFileChooser(initialDir?.takeIf { Files.isDirectory(it) }?.toFile())
                chooser.dialogTitle = title
                chooser.fileSelectionMode = JFileChooser.FILES_ONLY
                chooser.fileFilter = FileNameExtensionFilter(extensionDescription, extension)
                if (saveMode && !defaultFileName.isNullOrBlank()) {
                    chooser.selectedFile = File(chooser.currentDirectory, defaultFileName)
                }
                val result = if (saveMode) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)
                if (result == JFileChooser.APPROVE_OPTION) {
                    var file = chooser.selectedFile
                    if (saveMode && !file.name.endsWith(".$extension", ignoreCase = true)) {
                        file = File(file.parentFile, "${file.name}.$extension")
                    }
                    selected = file
                }
            }
            if (SwingUtilities.isEventDispatchThread()) {
                task.run()
            } else {
                SwingUtilities.invokeAndWait(task)
            }
        }
        selected?.toPath()?.toAbsolutePath()?.normalize()
    }

    suspend fun chooseDirectory(title: String, initialDir: Path? = null): Path? = withContext(Dispatchers.IO) {
        var selected: File? = null
        runCatching {
            val task = Runnable {
                val chooser = JFileChooser(initialDir?.takeIf { Files.isDirectory(it) }?.toFile())
                chooser.dialogTitle = title
                chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                chooser.isAcceptAllFileFilterUsed = false
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    selected = chooser.selectedFile
                }
            }
            if (SwingUtilities.isEventDispatchThread()) {
                task.run()
            } else {
                SwingUtilities.invokeAndWait(task)
            }
        }
        selected?.toPath()?.toAbsolutePath()?.normalize()
    }
}

object LauncherPaths {
    val rootDir: Path by lazy {
        val home = System.getProperty("user.home")
        when (PlatformInfo.os) {
            OsType.WINDOWS -> {
                val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                if (appData != null) Paths.get(appData, "AetherClient")
                else Paths.get(home, "AppData", "Roaming", "AetherClient")
            }
            OsType.MACOS -> Paths.get(home, "Library", "Application Support", "AetherClient")
            OsType.LINUX -> {
                val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                if (xdg != null) Paths.get(xdg, "AetherClient")
                else Paths.get(home, ".local", "share", "AetherClient")
            }
        }
    }

    val stateFile: Path get() = rootDir.resolve("loader_settings.json")
    val payloadsDir: Path get() = rootDir.resolve("payloads")
    val configsDir: Path get() = rootDir.resolve("configs")
    val logsDir: Path get() = rootDir.resolve("logs")
    val friendsFile: Path get() = rootDir.resolve("friends.json")

    val localAppDataDir: Path by lazy {
        val home = System.getProperty("user.home")
        when (PlatformInfo.os) {
            OsType.WINDOWS -> {
                val local = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                if (local != null) Paths.get(local, "AetherClient")
                else Paths.get(home, "AppData", "Local", "AetherClient")
            }
            else -> rootDir
        }
    }
}

object HashUtils {
    fun sha256(path: Path): String = digest(path, "SHA-256")

    private fun digest(path: Path, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        Files.newInputStream(path).use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
