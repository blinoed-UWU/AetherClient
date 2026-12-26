package dev.aetherclient.launcher.core.io

import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

object FileIoUtils {
    const val MIN_VALID_JAR_BYTES: Long = 1_048_576L // 1 MB

    fun writeStringAtomically(target: Path, content: String) {
        target.parent?.let { Files.createDirectories(it) }
        val tmp = target.resolveSibling("${target.fileName}.tmp")
        Files.writeString(tmp, content, StandardCharsets.UTF_8)
        try {
            runCatching {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            }.getOrElse {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmp) }
            throw t
        }
    }

    fun deleteChildrenRecursively(dir: Path) {
        if (!Files.exists(dir)) return
        runCatching {
            Files.walk(dir).use { walk ->
                walk.sorted(Comparator.reverseOrder()).forEach { p ->
                    if (p != dir) runCatching { Files.deleteIfExists(p) }
                }
            }
        }
    }

    fun deletePathRecursively(path: Path) {
        if (!Files.exists(path)) return
        runCatching {
            if (Files.isDirectory(path)) {
                Files.walk(path).use { walk ->
                    walk.sorted(Comparator.reverseOrder()).forEach { p ->
                        runCatching { Files.deleteIfExists(p) }
                    }
                }
            } else {
                Files.deleteIfExists(path)
            }
        }
    }

    /**
     * Verifies a downloaded JAR/ZIP archive has valid ZIP local-file-header magic bytes
     * (`PK\x03\x04`) and meets the minimum byte size threshold so captive-portal HTML or
     * truncated downloads cannot overwrite AetherLauncher.jar.
     */
    fun validateJarFile(path: Path, minBytes: Long = MIN_VALID_JAR_BYTES): Boolean {
        if (!Files.isRegularFile(path)) return false
        val size = runCatching { Files.size(path) }.getOrDefault(0L)
        if (size < minBytes) return false
        return runCatching {
            val header = ByteArray(4)
            Files.newInputStream(path).use { input ->
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "—"
        return when {
            bytes >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}

object ClipboardUtils {
    fun copyText(text: String): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)

    fun readText(): String? = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
}
