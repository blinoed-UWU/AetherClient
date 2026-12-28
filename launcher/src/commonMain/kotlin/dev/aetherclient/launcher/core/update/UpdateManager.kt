package dev.aetherclient.launcher.core.update

import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.model.ReleaseChannel
import dev.aetherclient.launcher.core.platform.LauncherPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonArray
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicLong

data class UpdateInfo(
    val version: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val isAvailable: Boolean,
    val htmlUrl: String = "https://github.com/blinoed-UWU/AetherClient/releases",
    val publishedAt: String = "",
    val assetSizeBytes: Long = -1L,
    val isPrerelease: Boolean = false
)

object UpdateManager {
    const val CURRENT_VERSION = "1.3.1"
    private const val GITHUB_RELEASES_API = "https://api.github.com/repos/blinoed-UWU/AetherClient/releases?per_page=10"
    private const val VERSION_JSON_FALLBACK = "https://raw.githubusercontent.com/blinoed-UWU/AetherClient/main/version.json"
    private const val DEFAULT_DOWNLOAD_URL = "https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.jar"
    const val RELEASES_PAGE_URL = "https://github.com/blinoed-UWU/AetherClient/releases"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkUpdate(
        channel: ReleaseChannel = ReleaseChannel.STABLE,
        isEnglish: Boolean = false
    ): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val fromGithub = runCatching { fetchLatestFromGithubApi(channel, isEnglish) }.getOrNull()
            if (fromGithub != null) {
                return@runCatching fromGithub
            }
            fetchFromVersionJson(channel, isEnglish)
        }
    }

    private fun fetchLatestFromGithubApi(channel: ReleaseChannel, isEnglish: Boolean): UpdateInfo? {
        val conn = URI.create(GITHUB_RELEASES_API).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = 7000
        conn.readTimeout = 7000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "AetherLauncher/$CURRENT_VERSION")
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseGithubReleasesJson(body, channel, CURRENT_VERSION, isEnglish)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseGithubReleasesJson(
        body: String,
        channel: ReleaseChannel,
        currentVersion: String = CURRENT_VERSION,
        isEnglish: Boolean = false
    ): UpdateInfo? {
        val arr = json.parseToJsonElement(body) as? JsonArray ?: return null
        val latestObj = arr.firstOrNull { el ->
            val obj = el as? JsonObject ?: return@firstOrNull false
            val draft = obj["draft"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            if (draft) return@firstOrNull false
            val prerelease = obj["prerelease"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            val rawTag = obj["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty().trimStart('v', 'V')
            val tagHasPre = rawTag.contains('-')
            if (channel == ReleaseChannel.STABLE && (prerelease || tagHasPre)) {
                return@firstOrNull false
            }
            true
        }?.jsonObject ?: return null

        val rawTag = latestObj["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val version = rawTag.trimStart('v', 'V')
        val isPre = (latestObj["prerelease"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false) ||
            version.contains('-')
        val notes = latestObj["body"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            ?: LauncherStrings.tr(isEnglish, "Новая версия AetherClient v$version", "New AetherClient release v$version")
        val htmlUrl = latestObj["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: RELEASES_PAGE_URL
        val publishedAt = latestObj["published_at"]?.jsonPrimitive?.contentOrNull?.substringBefore('T').orEmpty()

        var jarUrl: String? = null
        var assetSize = -1L
        val assets = latestObj["assets"] as? JsonArray
        if (assets != null) {
            for (assetEl in assets) {
                val asset = assetEl.jsonObject
                val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (name.equals("AetherLauncher.jar", ignoreCase = true)) {
                    jarUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                    assetSize = asset["size"]?.jsonPrimitive?.longOrNull ?: -1L
                    break
                }
            }
        }
        val downloadUrl = jarUrl ?: DEFAULT_DOWNLOAD_URL
        return UpdateInfo(
            version = version,
            releaseNotes = notes,
            downloadUrl = downloadUrl,
            isAvailable = isNewerVersion(version, currentVersion),
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            assetSizeBytes = assetSize,
            isPrerelease = isPre
        )
    }

    private fun fetchFromVersionJson(channel: ReleaseChannel, isEnglish: Boolean): UpdateInfo {
        val conn = URI.create(VERSION_JSON_FALLBACK).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "AetherLauncher/$CURRENT_VERSION")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error(
                    LauncherStrings.tr(
                        isEnglish,
                        "Ошибка проверки обновлений (HTTP $code)",
                        "Update check failed (HTTP $code)"
                    )
                )
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = json.parseToJsonElement(raw).jsonObject
            val remoteVer = obj["version"]?.jsonPrimitive?.contentOrNull?.trimStart('v', 'V') ?: CURRENT_VERSION
            val isPre = remoteVer.contains('-')
            val notes = obj["releaseNotes"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                ?: LauncherStrings.tr(isEnglish, "Новая версия AetherClient v$remoteVer", "New AetherClient release v$remoteVer")
            val downloadUrl = obj["launcherJar"]?.jsonPrimitive?.contentOrNull ?: DEFAULT_DOWNLOAD_URL
            val allow = channel == ReleaseChannel.BETA || !isPre
            return UpdateInfo(
                version = remoteVer,
                releaseNotes = notes,
                downloadUrl = downloadUrl,
                isAvailable = allow && isNewerVersion(remoteVer, CURRENT_VERSION),
                htmlUrl = RELEASES_PAGE_URL,
                isPrerelease = isPre
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadUpdate(
        downloadUrl: String,
        isEnglish: Boolean = false,
        onProgress: (progress: Float, downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ): Result<Path> = withContext(Dispatchers.IO) {
        runCatching {
            val targetDir = LauncherPaths.localAppDataDir
            Files.createDirectories(targetDir)
            val targetJar = targetDir.resolve("AetherLauncher.jar")
            val tempJar = targetDir.resolve("AetherLauncher.jar.tmp")

            val http = URI.create(downloadUrl).toURL().openConnection() as HttpURLConnection
            http.connectTimeout = 8000
            http.readTimeout = 15000
            http.instanceFollowRedirects = true
            http.setRequestProperty("User-Agent", "AetherLauncher/$CURRENT_VERSION")
            try {
                val code = http.responseCode
                if (code !in 200..299) {
                    error(
                        LauncherStrings.tr(
                            isEnglish,
                            "Ошибка загрузки обновления (HTTP $code)",
                            "Update download failed (HTTP $code)"
                        )
                    )
                }
                val totalBytes = http.contentLengthLong
                val lastProgressEmit = AtomicLong(0L)
                var totalRead = 0L
                http.inputStream.use { input ->
                    Files.newOutputStream(tempJar).use { output ->
                        val buffer = ByteArray(8192)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead
                            if (totalBytes > 0) {
                                val now = System.nanoTime()
                                val prev = lastProgressEmit.get()
                                if (now - prev > 50_000_000L && lastProgressEmit.compareAndSet(prev, now)) {
                                    onProgress((totalRead.toFloat() / totalBytes).coerceIn(0f, 1f), totalRead, totalBytes)
                                }
                            }
                        }
                        onProgress(1f, totalRead, totalBytes.coerceAtLeast(totalRead))
                    }
                }

                // Verify ZIP/JAR magic bytes (PK\x03\x04) and size > 1 MB before replacing AetherLauncher.jar
                if (!FileIoUtils.validateJarFile(tempJar)) {
                    error(
                        LauncherStrings.tr(
                            isEnglish,
                            "Загруженный файл повреждён или не является корректным JAR (>1 MB, сигнатура PK).",
                            "Downloaded file failed integrity check (must be a valid JAR > 1 MB with PK header)."
                        )
                    )
                }

                try {
                    Files.move(tempJar, targetJar, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {
                    Files.move(tempJar, targetJar, StandardCopyOption.REPLACE_EXISTING)
                }
                targetJar
            } catch (t: Throwable) {
                runCatching { Files.deleteIfExists(tempJar) }
                throw t
            } finally {
                http.disconnect()
            }
        }
    }

    /**
     * SemVer comparison with pre-release precedence:
     * `1.3.0 > 1.3.0-beta.2 > 1.3.0-beta.1 > 1.2.9`
     */
    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rClean = remote.trim().trimStart('v', 'V')
        val cClean = current.trim().trimStart('v', 'V')
        if (rClean.equals(cClean, ignoreCase = true)) return false

        val rMain = rClean.substringBefore('-')
        val cMain = cClean.substringBefore('-')
        val rPre = rClean.substringAfter('-', "")
        val cPre = cClean.substringAfter('-', "")

        val rParts = rMain.split('.').map { it.toIntOrNull() ?: 0 }
        val cParts = cMain.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }

        // Same numeric major.minor.patch: stable release > any pre-release
        if (rPre.isEmpty() && cPre.isNotEmpty()) return true
        if (rPre.isNotEmpty() && cPre.isEmpty()) return false
        if (rPre.isEmpty() && cPre.isEmpty()) return false

        val rPreParts = rPre.split('.')
        val cPreParts = cPre.split('.')
        val preLen = maxOf(rPreParts.size, cPreParts.size)
        for (i in 0 until preLen) {
            val rp = rPreParts.getOrNull(i) ?: return false
            val cp = cPreParts.getOrNull(i) ?: return true
            val rn = rp.toIntOrNull()
            val cn = cp.toIntOrNull()
            val cmp = if (rn != null && cn != null) rn.compareTo(cn) else rp.compareTo(cp, ignoreCase = true)
            if (cmp != 0) return cmp > 0
        }
        return false
    }
}
