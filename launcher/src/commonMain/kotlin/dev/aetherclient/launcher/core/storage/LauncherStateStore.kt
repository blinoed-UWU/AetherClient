package dev.aetherclient.launcher.core.storage

import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.model.LoaderSettings
import dev.aetherclient.launcher.core.platform.LauncherPaths
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

object LauncherStateStore {
    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(stateFile: Path = LauncherPaths.stateFile): LoaderSettings {
        if (!Files.exists(stateFile)) {
            val initial = LoaderSettings()
            runCatching { save(initial, stateFile) }
            return initial
        }
        return runCatching {
            json.decodeFromString<LoaderSettings>(Files.readString(stateFile))
        }.getOrElse {
            LoaderSettings()
        }
    }

    @Synchronized
    fun save(settings: LoaderSettings, stateFile: Path = LauncherPaths.stateFile) {
        FileIoUtils.writeStringAtomically(stateFile, json.encodeToString(settings))
    }
}
