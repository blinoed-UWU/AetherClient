package dev.aetherclient.launcher.core.profiles

import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.model.ClientProfileItem
import dev.aetherclient.launcher.core.model.ProfileTemplate
import dev.aetherclient.launcher.core.platform.LauncherPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class ProfilesSnapshot(
    val activeProfileName: String,
    val profiles: List<ClientProfileItem>,
    val friends: List<String>
)

data class FriendAddResult(
    val friends: List<String>,
    val added: List<String>,
    val errorMessage: String?
)

object ProfileRepository {
    private const val MAX_CONFIG_BYTES = 512 * 1024
    private val mcUsernameRegex = Regex("^[a-zA-Z0-9_]{3,16}$")
    private val dateFmt = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault())
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    /**
     * Exact mapping of AetherClient module IDs to their 6 categories for Profile Inspector metadata.
     */
    private val moduleCategoryMap: Map<String, String> = mapOf(
        // VISUAL
        "arrows" to "VISUAL",
        "block_overlay" to "VISUAL",
        "chams" to "VISUAL",
        "esp" to "VISUAL",
        "glint_customizer" to "VISUAL",
        "hitboxes" to "VISUAL",
        "hole_esp" to "VISUAL",
        "item_esp" to "VISUAL",
        "pearl_predict" to "VISUAL",
        "projectiles" to "VISUAL",
        "target_esp" to "VISUAL",
        "tracers" to "VISUAL",
        // HUD
        "chat_enhancements" to "HUD",
        "crosshair" to "HUD",
        "custom_bossbar" to "HUD",
        "custom_hotbar" to "HUD",
        "hud" to "HUD",
        "notifications" to "HUD",
        "saturation_overlay" to "HUD",
        "scoreboard" to "HUD",
        "scrollable_tooltips" to "HUD",
        "shulker_preview" to "HUD",
        "tablist" to "HUD",
        "targethud" to "HUD",
        "tnt_timer" to "HUD",
        // PLAYER
        "breadcrumbs" to "PLAYER",
        "china_hat" to "PLAYER",
        "cosmetics" to "PLAYER",
        "damage_vignette" to "PLAYER",
        "durability_alert" to "PLAYER",
        "hit_color" to "PLAYER",
        "hit_particles" to "PLAYER",
        "hit_sound" to "PLAYER",
        "hp_counter" to "PLAYER",
        "hp_focus" to "PLAYER",
        "jump_circles" to "PLAYER",
        "kill_effect" to "PLAYER",
        "swing_anim" to "PLAYER",
        "totem_effects" to "PLAYER",
        "trails" to "PLAYER",
        "viewmodel" to "PLAYER",
        // WORLD
        "ambience" to "WORLD",
        "aspect_ratio" to "WORLD",
        "camera_tweaks" to "WORLD",
        "chunk_borders" to "WORLD",
        "color_filter" to "WORLD",
        "custom_sky" to "WORLD",
        "dynamic_fov" to "WORLD",
        "free_look" to "WORLD",
        "freecam" to "WORLD",
        "fullbright" to "WORLD",
        "motion_blur" to "WORLD",
        "particles" to "WORLD",
        "time_changer" to "WORLD",
        "waypoints" to "WORLD",
        "weather" to "WORLD",
        "world_particles" to "WORLD",
        "zoom" to "WORLD",
        // UTILITY
        "auto_sprint" to "UTILITY",
        "auto_text" to "UTILITY",
        "auto_tool" to "UTILITY",
        "auto_tp_accept" to "UTILITY",
        "chest_stealer" to "UTILITY",
        "click_pearl" to "UTILITY",
        "fast_swap" to "UTILITY",
        "inv_arranger" to "UTILITY",
        "item_physics" to "UTILITY",
        "item_radius" to "UTILITY",
        "item_scroller" to "UTILITY",
        "mace_helper" to "UTILITY",
        "toggle_sneak" to "UTILITY",
        // CLIENT
        "antiblind" to "CLIENT",
        "clickgui" to "CLIENT",
        "discord_rpc" to "CLIENT",
        "fps_reducer" to "CLIENT",
        "name_protect" to "CLIENT",
        "no_render" to "CLIENT",
        "screenshot_pro" to "CLIENT",
        "sound_mixer" to "CLIENT",
        "unhook" to "CLIENT"
    )

    fun isValidMinecraftUsername(name: String): Boolean = mcUsernameRegex.matches(name.trim())

    /**
     * Cyrillic- and Unicode-safe profile name sanitizer that blocks path traversal and reserved names.
     */
    fun sanitizeProfileName(rawName: String): String {
        val trimmedRaw = rawName.trim()
        if (trimmedRaw.contains("..") || trimmedRaw.contains('/') || trimmedRaw.contains('\\')) {
            return ""
        }
        val cleaned = trimmedRaw
            .replace(Regex("""[:*?"<>|]"""), "")
            .replace(Regex("""\s+"""), "_")
            .replace(Regex("""[^\p{L}\p{N}_\-]"""), "")
            .replace(Regex("""_+"""), "_")
            .trim('_', '-', '.')
            .take(28)
        if (cleaned.isBlank() || cleaned.equals("client", ignoreCase = true)) {
            return ""
        }
        return cleaned
    }

    fun resolveUniqueProfileName(baseName: String, configsDir: Path): String {
        val safeBase = sanitizeProfileName(baseName).ifBlank { "profile" }
        val existingLower = listExistingProfileNames(configsDir).mapTo(mutableSetOf()) { it.lowercase() }
        if (safeBase.lowercase() !in existingLower) return safeBase
        var suffix = 2
        while (true) {
            val candidate = "${safeBase.take(24)}_$suffix"
            if (candidate.lowercase() !in existingLower) return candidate
            suffix++
        }
    }

    private fun listExistingProfileNames(configsDir: Path): List<String> {
        if (!Files.isDirectory(configsDir)) return emptyList()
        return runCatching {
            Files.list(configsDir).use { stream ->
                stream.filter { p ->
                    val n = p.fileName.toString()
                    Files.isRegularFile(p) && n.endsWith(".json") && !n.endsWith(".tmp") && !n.endsWith(".bak")
                }.map { it.fileName.toString().removeSuffix(".json") }.toList()
            }
        }.getOrDefault(emptyList())
    }

    fun loadAll(
        configsDir: Path = LauncherPaths.configsDir,
        friendsFile: Path = LauncherPaths.friendsFile
    ): ProfilesSnapshot {
        var activeName = "client"
        val clientFile = configsDir.resolve("client.json")
        if (Files.isRegularFile(clientFile)) {
            runCatching {
                val root = json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
                root["activeConfig"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    activeName = it
                }
            }
        }

        val loadedProfiles = mutableListOf<ClientProfileItem>()
        if (Files.isDirectory(configsDir)) {
            runCatching {
                Files.list(configsDir).use { stream ->
                    stream.filter { p ->
                        val n = p.fileName.toString()
                        Files.isRegularFile(p) && n.endsWith(".json") && !n.endsWith(".tmp") && !n.endsWith(".bak")
                    }.forEach { file ->
                        val name = file.fileName.toString().removeSuffix(".json")
                        val meta = inspectConfigFile(file)
                        val modLabel = runCatching {
                            dateFmt.format(Files.getLastModifiedTime(file).toInstant())
                        }.getOrDefault("—")
                        loadedProfiles.add(
                            ClientProfileItem(
                                name = name,
                                isActive = name.equals(activeName, ignoreCase = true),
                                enabledCount = meta.enabledCount,
                                modifiedLabel = modLabel,
                                categoryCounts = meta.categoryCounts,
                                favoritesCount = meta.favoritesCount,
                                hudCount = meta.hudCount
                            )
                        )
                    }
                }
            }
        }

        // If client.json points to a missing/deleted profile name, self-heal activeName to "client"
        if (loadedProfiles.none { it.name.equals(activeName, ignoreCase = true) }) {
            activeName = "client"
            for (i in loadedProfiles.indices) {
                loadedProfiles[i] = loadedProfiles[i].copy(isActive = loadedProfiles[i].name == "client")
            }
        }

        if (loadedProfiles.none { it.name == "client" }) {
            loadedProfiles.add(0, ClientProfileItem("client", activeName == "client", 0, "—"))
        }
        loadedProfiles.sortWith(compareByDescending<ClientProfileItem> { it.isActive }.thenBy { it.name.lowercase() })

        val loadedFriends = readFriendsFile(friendsFile)
        return ProfilesSnapshot(activeName, loadedProfiles.toList(), loadedFriends)
    }

    internal data class ProfileMetadata(
        val enabledCount: Int,
        val categoryCounts: Map<String, Int>,
        val favoritesCount: Int,
        val hudCount: Int
    )

    internal fun inspectConfigFile(file: Path): ProfileMetadata = runCatching {
        val root = json.parseToJsonElement(Files.readString(file, StandardCharsets.UTF_8)).jsonObject
        val mods = root["modules"]?.jsonObject
        var enabled = 0
        var favorites = 0
        val cats = LinkedHashMap<String, Int>()
        if (mods != null) {
            for ((modId, el) in mods) {
                val obj = el as? JsonObject ?: continue
                val isFav = obj["favorite"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["favorite"]?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true)
                    ?: false
                if (isFav) favorites++
                val isEnabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["enabled"]?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true)
                    ?: false
                if (isEnabled) {
                    enabled++
                    val cat = moduleCategoryMap[modId.lowercase()] ?: "OTHER"
                    cats[cat] = (cats[cat] ?: 0) + 1
                }
            }
        }
        val hudCount = root["hud"]?.jsonObject?.size ?: 0
        ProfileMetadata(enabled, cats, favorites, hudCount)
    }.getOrDefault(ProfileMetadata(0, emptyMap(), 0, 0))

    fun activateProfile(name: String, configsDir: Path = LauncherPaths.configsDir): Boolean = runCatching {
        val src = configsDir.resolve("$name.json")
        val clientFile = configsDir.resolve("client.json")
        if (!Files.isRegularFile(src)) return@runCatching false
        val root = json.parseToJsonElement(Files.readString(src, StandardCharsets.UTF_8)).jsonObject
        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(name)))
        FileIoUtils.writeStringAtomically(clientFile, json.encodeToString(JsonObject.serializer(), updated))
        true
    }.getOrDefault(false)

    fun createProfileFromCurrent(
        rawName: String,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<String> = runCatching {
        val base = sanitizeProfileName(rawName)
        require(base.isNotEmpty()) { "invalid_name" }
        val uniqueName = resolveUniqueProfileName(base, configsDir)
        Files.createDirectories(configsDir)
        val clientFile = configsDir.resolve("client.json")
        val content = if (Files.isRegularFile(clientFile)) {
            val root = json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
            val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(uniqueName)))
            json.encodeToString(JsonObject.serializer(), updated)
        } else {
            """{"activeConfig":"$uniqueName","modules":{},"hud":{}}"""
        }
        FileIoUtils.writeStringAtomically(configsDir.resolve("$uniqueName.json"), content)
        FileIoUtils.writeStringAtomically(clientFile, content)
        uniqueName
    }

    fun saveCurrentIntoProfile(
        targetName: String,
        configsDir: Path = LauncherPaths.configsDir
    ): Boolean = runCatching {
        if (targetName.isBlank()) return@runCatching false
        Files.createDirectories(configsDir)
        val clientFile = configsDir.resolve("client.json")
        val targetFile = configsDir.resolve("$targetName.json")
        val root = if (Files.isRegularFile(clientFile)) {
            json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
        } else {
            JsonObject(mapOf("modules" to JsonObject(emptyMap()), "hud" to JsonObject(emptyMap())))
        }
        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(targetName)))
        val serialized = json.encodeToString(JsonObject.serializer(), updated)
        FileIoUtils.writeStringAtomically(targetFile, serialized)
        if (targetName != "client") {
            FileIoUtils.writeStringAtomically(clientFile, serialized)
        }
        true
    }.getOrDefault(false)

    fun duplicateProfile(
        sourceName: String,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<String> = runCatching {
        val src = configsDir.resolve("$sourceName.json")
        require(Files.isRegularFile(src)) { "source_missing" }
        val newName = resolveUniqueProfileName("${sourceName}_copy", configsDir)
        val root = json.parseToJsonElement(Files.readString(src, StandardCharsets.UTF_8)).jsonObject
        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(newName)))
        FileIoUtils.writeStringAtomically(
            configsDir.resolve("$newName.json"),
            json.encodeToString(JsonObject.serializer(), updated)
        )
        newName
    }

    fun renameProfile(
        oldName: String,
        newRawName: String,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<String> = runCatching {
        require(oldName != "client") { "cannot_rename_default" }
        val newName = sanitizeProfileName(newRawName)
        require(newName.isNotEmpty()) { "invalid_name" }
        val src = configsDir.resolve("$oldName.json")
        require(Files.isRegularFile(src)) { "source_missing" }
        if (newName.equals(oldName, ignoreCase = true)) return@runCatching oldName
        val dst = configsDir.resolve("$newName.json")
        require(!Files.exists(dst)) { "name_exists" }

        val root = json.parseToJsonElement(Files.readString(src, StandardCharsets.UTF_8)).jsonObject
        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(newName)))
        val serialized = json.encodeToString(JsonObject.serializer(), updated)
        FileIoUtils.writeStringAtomically(dst, serialized)
        Files.deleteIfExists(src)

        // If renamed profile was active in client.json, update activeConfig cleanly
        val clientFile = configsDir.resolve("client.json")
        if (Files.isRegularFile(clientFile)) {
            runCatching {
                val clientRoot = json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
                val active = clientRoot["activeConfig"]?.jsonPrimitive?.contentOrNull
                if (active != null && active.equals(oldName, ignoreCase = true)) {
                    val patchedClient = JsonObject(clientRoot + ("activeConfig" to JsonPrimitive(newName)))
                    FileIoUtils.writeStringAtomically(
                        clientFile,
                        json.encodeToString(JsonObject.serializer(), patchedClient)
                    )
                }
            }
        }
        newName
    }

    /**
     * Deletes a named profile safely. If the deleted profile was currently active in `client.json`,
     * updates `client.json`'s `activeConfig` cleanly to `"client"` so state never points to a deleted file.
     */
    fun deleteProfile(name: String, configsDir: Path = LauncherPaths.configsDir): Boolean {
        if (name == "client") return false
        return runCatching {
            val target = configsDir.resolve("$name.json")
            val deleted = Files.deleteIfExists(target)
            val clientFile = configsDir.resolve("client.json")
            if (Files.isRegularFile(clientFile)) {
                runCatching {
                    val root = json.parseToJsonElement(Files.readString(clientFile, StandardCharsets.UTF_8)).jsonObject
                    val active = root["activeConfig"]?.jsonPrimitive?.contentOrNull
                    if (active != null && active.equals(name, ignoreCase = true)) {
                        val patched = JsonObject(root + ("activeConfig" to JsonPrimitive("client")))
                        FileIoUtils.writeStringAtomically(
                            clientFile,
                            json.encodeToString(JsonObject.serializer(), patched)
                        )
                    }
                }
            }
            deleted
        }.getOrDefault(false)
    }

    fun createFromTemplate(
        template: ProfileTemplate,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<String> = runCatching {
        Files.createDirectories(configsDir)
        val profileName = resolveUniqueProfileName(template.defaultName, configsDir)
        val enabledIds = when (template) {
            ProfileTemplate.PVP_121 -> listOf(
                "hud", "crosshair", "targethud", "notifications", "tnt_timer",
                "auto_sprint", "click_pearl", "fast_swap", "mace_helper",
                "hit_particles", "hit_sound", "hit_color", "totem_effects", "hp_focus",
                "fullbright", "no_render", "antiblind"
            )
            ProfileTemplate.CLEAN_SMP -> listOf(
                "hud", "notifications", "shulker_preview", "saturation_overlay", "chat_enhancements",
                "fullbright", "waypoints", "zoom",
                "auto_tool", "item_scroller", "screenshot_pro", "discord_rpc"
            )
            ProfileTemplate.CINEMATIC -> listOf(
                "custom_hotbar", "ambience", "custom_sky", "world_particles",
                "motion_blur", "zoom", "free_look", "time_changer", "weather",
                "item_physics", "screenshot_pro"
            )
        }

        val modulesMap = LinkedHashMap<String, JsonObject>()
        for (modId in moduleCategoryMap.keys) {
            val on = modId in enabledIds
            modulesMap[modId] = JsonObject(
                mapOf(
                    "enabled" to JsonPrimitive(on),
                    "expanded" to JsonPrimitive(false),
                    "favorite" to JsonPrimitive(on && (modId == "hud" || modId == "crosshair" || modId == "fullbright")),
                    "settings" to JsonObject(emptyMap())
                )
            )
        }
        val root = JsonObject(
            mapOf(
                "activeConfig" to JsonPrimitive(profileName),
                "modules" to JsonObject(modulesMap),
                "hud" to JsonObject(emptyMap())
            )
        )
        val serialized = json.encodeToString(JsonObject.serializer(), root)
        FileIoUtils.writeStringAtomically(configsDir.resolve("$profileName.json"), serialized)
        FileIoUtils.writeStringAtomically(configsDir.resolve("client.json"), serialized)
        profileName
    }

    fun exportProfileToCode(name: String, configsDir: Path = LauncherPaths.configsDir): String? = runCatching {
        val file = configsDir.resolve("$name.json")
        if (!Files.isRegularFile(file)) return@runCatching null
        val raw = Files.readString(file, StandardCharsets.UTF_8)
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(raw.toByteArray(StandardCharsets.UTF_8)) }
        "aether://" + Base64.getUrlEncoder().withoutPadding().encodeToString(baos.toByteArray())
    }.getOrNull()

    fun importProfileFromCode(
        codeText: String,
        rawName: String,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<String> = runCatching {
        val clip = codeText.trim()
        require(clip.isNotEmpty()) { "empty" }
        val encoded = if (clip.startsWith("aether://")) clip.removePrefix("aether://") else clip
        val bytes = Base64.getUrlDecoder().decode(encoded)
        require(bytes.size <= MAX_CONFIG_BYTES) { "too_large" }
        val jsonStr = runCatching {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { gzis ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val r = gzis.read(buf)
                    if (r == -1) break
                    total += r
                    if (total > MAX_CONFIG_BYTES) error("too_large")
                    out.write(buf, 0, r)
                }
                out.toString(StandardCharsets.UTF_8)
            }
        }.getOrElse { String(bytes, StandardCharsets.UTF_8) }

        val root = json.parseToJsonElement(jsonStr).jsonObject
        val base = sanitizeProfileName(rawName).ifBlank {
            val fromJson = root["activeConfig"]?.jsonPrimitive?.contentOrNull?.let { sanitizeProfileName(it) }.orEmpty()
            fromJson.ifBlank { "imported_${System.currentTimeMillis() % 10000}" }
        }
        val finalName = resolveUniqueProfileName(base, configsDir)
        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(finalName)))
        Files.createDirectories(configsDir)
        val serialized = json.encodeToString(JsonObject.serializer(), updated)
        FileIoUtils.writeStringAtomically(configsDir.resolve("$finalName.json"), serialized)
        FileIoUtils.writeStringAtomically(configsDir.resolve("client.json"), serialized)
        finalName
    }

    fun exportProfileToFile(
        name: String,
        destFile: Path,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<Path> = runCatching {
        val src = configsDir.resolve("$name.json")
        require(Files.isRegularFile(src)) { "source_missing" }
        val content = Files.readString(src, StandardCharsets.UTF_8)
        FileIoUtils.writeStringAtomically(destFile, content)
        destFile
    }

    fun importProfileFromFile(
        srcFile: Path,
        configsDir: Path = LauncherPaths.configsDir
    ): Result<String> = runCatching {
        require(Files.isRegularFile(srcFile)) { "file_missing" }
        val size = Files.size(srcFile)
        require(size in 2..MAX_CONFIG_BYTES.toLong()) { "invalid_size" }
        val raw = Files.readString(srcFile, StandardCharsets.UTF_8)
        val root = json.parseToJsonElement(raw).jsonObject
        val baseFromFile = sanitizeProfileName(srcFile.fileName.toString().removeSuffix(".json"))
        val base = baseFromFile.ifBlank { "imported_${System.currentTimeMillis() % 10000}" }
        val finalName = resolveUniqueProfileName(base, configsDir)
        val updated = JsonObject(root + ("activeConfig" to JsonPrimitive(finalName)))
        Files.createDirectories(configsDir)
        val serialized = json.encodeToString(JsonObject.serializer(), updated)
        FileIoUtils.writeStringAtomically(configsDir.resolve("$finalName.json"), serialized)
        FileIoUtils.writeStringAtomically(configsDir.resolve("client.json"), serialized)
        finalName
    }

    fun readFriendsFile(friendsFile: Path = LauncherPaths.friendsFile): List<String> = runCatching {
        if (!Files.isRegularFile(friendsFile)) return@runCatching emptyList()
        val arr = json.parseToJsonElement(Files.readString(friendsFile, StandardCharsets.UTF_8)) as? JsonArray
            ?: return@runCatching emptyList()
        arr.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinctBy { it.lowercase() }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }.getOrDefault(emptyList())

    fun addFriends(
        rawInput: String,
        friendsFile: Path = LauncherPaths.friendsFile,
        isEnglish: Boolean = false
    ): FriendAddResult {
        val tokens = rawInput.split(Regex("""[\s,;]+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val current = readFriendsFile(friendsFile).toMutableList()
        if (tokens.isEmpty()) {
            return FriendAddResult(
                friends = current,
                added = emptyList(),
                errorMessage = LauncherStrings.tr(isEnglish, "Введите ник игрока", "Enter a Minecraft username")
            )
        }

        val added = mutableListOf<String>()
        val invalid = mutableListOf<String>()
        val duplicates = mutableListOf<String>()
        for (token in tokens) {
            if (!isValidMinecraftUsername(token)) {
                invalid.add(token)
            } else if (current.any { it.equals(token, ignoreCase = true) }) {
                duplicates.add(token)
            } else {
                current.add(token)
                added.add(token)
            }
        }
        if (added.isNotEmpty()) {
            current.sortWith(String.CASE_INSENSITIVE_ORDER)
            writeFriendsFile(current, friendsFile)
        }
        val err = when {
            invalid.isNotEmpty() -> LauncherStrings.tr(
                isEnglish,
                "Неверный ник (3–16 символов: A-Z, 0-9, _): ${invalid.joinToString(", ")}",
                "Invalid username (3–16 chars: A-Z, 0-9, _): ${invalid.joinToString(", ")}"
            )
            added.isEmpty() && duplicates.isNotEmpty() -> LauncherStrings.tr(
                isEnglish,
                "Уже в списке друзей: ${duplicates.joinToString(", ")}",
                "Already in friends list: ${duplicates.joinToString(", ")}"
            )
            else -> null
        }
        return FriendAddResult(current.toList(), added, err)
    }

    fun removeFriend(name: String, friendsFile: Path = LauncherPaths.friendsFile): List<String> {
        val cur = readFriendsFile(friendsFile).filterNot { it.equals(name, ignoreCase = true) }
        writeFriendsFile(cur, friendsFile)
        return cur
    }

    private fun writeFriendsFile(list: List<String>, friendsFile: Path) {
        val arr = JsonArray(list.map { JsonPrimitive(it) })
        FileIoUtils.writeStringAtomically(friendsFile, json.encodeToString(JsonArray.serializer(), arr))
    }

    /**
     * Safely resets ONLY active `client.json` — strictly preserves all user named profiles!
     */
    fun resetActiveClientConfigOnly(
        configsDir: Path = LauncherPaths.configsDir,
        isEnglish: Boolean = false
    ): String {
        return runCatching {
            val activeFile = configsDir.resolve("client.json")
            runCatching { Files.deleteIfExists(activeFile) }
            LauncherStrings.tr(
                isEnglish,
                "Активный конфиг client.json сброшен (ваши сохранённые профили не затронуты).",
                "Active client.json reset to defaults (your named profiles were preserved)."
            )
        }.getOrElse { err ->
            LauncherStrings.tr(isEnglish, "Ошибка сброса: ${err.message}", "Reset failed: ${err.message}")
        }
    }
}
