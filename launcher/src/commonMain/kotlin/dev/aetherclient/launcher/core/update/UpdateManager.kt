package dev.aetherclient.launcher.core.update

import dev.aetherclient.launcher.core.platform.LauncherPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    val isAvailable: Boolean
)

object UpdateManager {
    const val CURRENT_VERSION = "1.2.0"
    private const val GITHUB_RELEASES_API = "https://api.github.com/repos/blinoed-UWU/AetherClient/releases?per_page=5"
    private const val VERSION_JSON_FALLBACK = "https://raw.githubusercontent.com/blinoed-UWU/AetherClient/main/version.json"
    private const val DEFAULT_DOWNLOAD_URL = "https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.jar"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkUpdate(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val fromGithub = runCatching { fetchLatestFromGithubApi() }.getOrNull()
            if (fromGithub != null) {
                return@runCatching fromGithub
            }
            fetchFromVersionJson()
        }
    }

    private fun fetchLatestFromGithubApi(): UpdateInfo? {
        val conn = URI.create(GITHUB_RELEASES_API).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = 7000
        conn.readTimeout = 7000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "AetherLauncher/$CURRENT_VERSION")
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = json.parseToJsonElement(body) as? JsonArray ?: return null
            val latestObj = arr.firstOrNull { el ->
                val obj = el as? JsonObject ?: return@firstOrNull false
                val draft = obj["draft"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
                !draft
            }?.jsonObject ?: return null

            val rawTag = latestObj["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
            val version = rawTag.trimStart('v', 'V')
            val notes = latestObj["body"]?.jsonPrimitive?.contentOrNull
                ?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(140)
                ?: "Новая версия AetherClient"

            var jarUrl: String? = null
            val assets = latestObj["assets"] as? JsonArray
            if (assets != null) {
                for (assetEl in assets) {
                    val asset = assetEl.jsonObject
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (name.equals("AetherLauncher.jar", ignoreCase = true)) {
                        jarUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                        break
                    }
                }
            }
            val downloadUrl = jarUrl ?: DEFAULT_DOWNLOAD_URL
            return UpdateInfo(
                version = version,
                releaseNotes = notes,
                downloadUrl = downloadUrl,
                isAvailable = isNewerVersion(version, CURRENT_VERSION)
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromVersionJson(): UpdateInfo {
        val conn = URI.create(VERSION_JSON_FALLBACK).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "AetherLauncher/$CURRENT_VERSION")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Update check failed with HTTP $code")
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = json.parseToJsonElement(raw).jsonObject
            val remoteVer = obj["version"]?.jsonPrimitive?.contentOrNull?.trimStart('v', 'V') ?: CURRENT_VERSION
            val notes = obj["releaseNotes"]?.jsonPrimitive?.contentOrNull ?: "Новая версия AetherClient"
            val downloadUrl = obj["launcherJar"]?.jsonPrimitive?.contentOrNull ?: DEFAULT_DOWNLOAD_URL
            return UpdateInfo(
                version = remoteVer,
                releaseNotes = notes,
                downloadUrl = downloadUrl,
                isAvailable = isNewerVersion(remoteVer, CURRENT_VERSION)
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadUpdate(downloadUrl: String, onProgress: (Float) -> Unit = {}): Result<Path> =
        withContext(Dispatchers.IO) {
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
                        error("Update download failed with HTTP $code")
                    }
                    val totalBytes = http.contentLengthLong
                    val lastProgressEmit = AtomicLong(0L)
                    http.inputStream.use { input ->
                        Files.newOutputStream(tempJar).use { output ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            var totalRead = 0L
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                totalRead += bytesRead
                                if (totalBytes > 0) {
                                    val now = System.nanoTime()
                                    val prev = lastProgressEmit.get()
                                    if (now - prev > 50_000_000L && lastProgressEmit.compareAndSet(prev, now)) {
                                        onProgress((totalRead.toFloat() / totalBytes).coerceIn(0f, 1f))
                                    }
                                }
                            }
                            onProgress(1f)
                        }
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
     * `1.2.0 > 1.2.0-beta.2 > 1.2.0-beta.1 > 1.1.9`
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
