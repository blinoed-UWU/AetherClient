package dev.aetherclient.launcher

import androidx.compose.ui.graphics.Color
import dev.aetherclient.launcher.core.bootstrap.LoaderBootstrapper
import dev.aetherclient.launcher.core.diagnostics.DiagnosticsService
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.inject.JvmInjector
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.launch.InstanceManager
import dev.aetherclient.launcher.core.model.GcPreset
import dev.aetherclient.launcher.core.model.LoaderSettings
import dev.aetherclient.launcher.core.model.LogEntry
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.core.model.PaletteStyleOption
import dev.aetherclient.launcher.core.model.PostActionBehavior
import dev.aetherclient.launcher.core.model.ProfileTemplate
import dev.aetherclient.launcher.core.model.ReleaseChannel
import dev.aetherclient.launcher.core.profiles.ProfileRepository
import dev.aetherclient.launcher.core.storage.LauncherStateStore
import dev.aetherclient.launcher.core.update.UpdateManager
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.theme.adaptiveOnAccent
import dev.aetherclient.launcher.ui.theme.formatHexColor
import dev.aetherclient.launcher.ui.theme.parseHexColor
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LauncherCoreTest {
    @Test
    fun `settings serialization roundtrip preserves theme and injector flags`() {
        val settings = LoaderSettings(
            darkMode = false,
            seedColorHex = 0xFF10B981,
            paletteStyle = PaletteStyleOption.VIBRANT,
            autoInject = true,
            minimizeAfterInject = true,
            showAllJvmProcesses = false,
            customAgentPath = "/tmp/custom-agent.jar",
            selectedInstanceId = "PrismLauncher:optimization 1.21.11",
            postActionBehavior = PostActionBehavior.HIDE_TO_TRAY,
            releaseChannel = ReleaseChannel.BETA,
            autoCheckUpdates = false,
            autoInjectDelaySec = 3,
            reducedMotion = true,
            customInstancesDir = "/opt/my-instances",
            autoCleanAgentAfterLaunch = true,
            gcPreset = GcPreset.GEN_ZGC,
            ramAllocationMb = 6144,
            windowWidthDp = 900f,
            windowHeightDp = 600f
        )
        val encoded = LauncherStateStore.json.encodeToString(settings)
        val decoded = LauncherStateStore.json.decodeFromString<LoaderSettings>(encoded)
        assertEquals(settings, decoded)
    }

    @Test
    fun `legacy loader_settings json deserializes safely with new defaults`() {
        val legacyJson = """{"darkMode":true,"seedColorHex":4286340351,"language":"EN","minimizeAfterInject":true}"""
        val decoded = LauncherStateStore.json.decodeFromString<LoaderSettings>(legacyJson)
        assertEquals("EN", decoded.language)
        assertEquals(PostActionBehavior.MINIMIZE, decoded.effectivePostAction)
        assertEquals(ReleaseChannel.STABLE, decoded.releaseChannel)
        assertTrue(decoded.autoCheckUpdates)
        assertEquals(GcPreset.PRESERVE, decoded.gcPreset)
    }

    @Test
    fun `jdk attach api is available in runtime`() {
        assertTrue(JvmInjector.isAttachAvailable())
    }

    @Test
    fun `resolvePayloadPath respects custom agent path`() {
        val tempFile = Files.createTempFile("my-aether-agent-", ".jar")
        try {
            val resolved = LoaderBootstrapper.resolvePayloadPath(tempFile.toString())
            assertEquals(tempFile, resolved)
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }

    @Test
    fun `detects Minecraft Fabric wrapped by PrismLauncher or FreesmLauncher EntryPoint`() {
        val info = JvmInjector.classifyProcess(
            pid = "65884",
            rawDisplay = "org.prismlauncher.EntryPoint -Djava.library.path=/home/mark/.local/share/FreesmLauncher/instances/optimization 1.21.11/natives",
            cmdline = "/path/java -cp /libraries/net/fabricmc/fabric-loader/0.19.5/fabric-loader-0.19.5.jar:/libraries/com/mojang/minecraft/1.21.11/minecraft-1.21.11-client.jar org.prismlauncher.EntryPoint"
        )
        assertTrue(info != null && info.isMinecraft)
        assertTrue(info.isCompatible12111)
        assertEquals("1.21.11", info.mcVersion)
        assertEquals("Minecraft • Fabric", info.title)
        assertEquals("PID 65884 • optimization 1.21.11", info.subtitle)
    }

    @Test
    fun `classifyProcess flags non-1_21_11 Minecraft JVM as incompatible`() {
        val oldVer = JvmInjector.classifyProcess(
            pid = "65900",
            rawDisplay = "net.fabricmc.loader.impl.launch.knot.KnotClient",
            cmdline = "/usr/bin/java -cp /libraries/net/fabricmc/fabric-loader/0.16.0/fabric-loader.jar net.fabricmc.loader.impl.launch.knot.KnotClient --version 1.20.4"
        )
        assertTrue(oldVer != null && oldVer.isMinecraft)
        assertEquals("1.20.4", oldVer.mcVersion)
        assertFalse(oldVer.isCompatible12111)
    }

    @Test
    fun `patchInstanceCfgForAgent adds OverrideJavaArgs and preserves existing flags`() {
        val original = """
            [General]
            InstanceType=OneSix
            OverrideJavaArgs=false
            JvmArgs=-Xmx4G -XX:+UseG1GC -javaagent:/old/aether-agent.jar
            name=optimization 1.21.11
        """.trimIndent() + "\n"

        val patched = InstanceManager.patchInstanceCfgForAgent(
            original,
            Paths.get("/home/mark/.aether-client/payloads/aether-agent.jar")
        )

        assertTrue(patched.contains("OverrideJavaArgs=true"))
        assertFalse(patched.contains("/old/aether-agent.jar"))
        assertTrue(
            patched.contains(
                "JvmArgs=-javaagent:/home/mark/.aether-client/payloads/aether-agent.jar -Xmx4G -XX:+UseG1GC"
            )
        )
    }

    @Test
    fun `single-quoted javaagent with spaces survives repeated patching and cleans OverrideJavaArgs when empty`() {
        val dir = Files.createTempDirectory("aether spaced dir")
        try {
            val agent = dir.resolve("aether-agent.jar")
            val original = "[General]\nOverrideJavaArgs=false\n"
            val pass1 = InstanceManager.patchInstanceCfgForAgent(original, agent)
            val pass2 = InstanceManager.patchInstanceCfgForAgent(pass1, agent)
            assertEquals(pass1, pass2)

            val cleaned = InstanceManager.removeAgentFromInstanceCfg(pass2)
            assertFalse(cleaned.contains("aether-agent.jar"))
            assertTrue(cleaned.contains("OverrideJavaArgs=false"), "Empty JvmArgs must reset OverrideJavaArgs=false")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `removeAgentFromInstanceCfg keeps OverrideJavaArgs=true when user JVM flags remain`() {
        val cfg = """
            [General]
            OverrideJavaArgs=true
            JvmArgs=-javaagent:/home/mark/aether-agent.jar -Xmx4G -XX:+UseG1GC
        """.trimIndent() + "\n"
        val cleaned = InstanceManager.removeAgentFromInstanceCfg(cfg)
        assertFalse(cleaned.contains("aether-agent.jar"))
        assertTrue(cleaned.contains("OverrideJavaArgs=true"))
        assertTrue(cleaned.contains("JvmArgs=-Xmx4G -XX:+UseG1GC"))
    }

    @Test
    fun `patchInstanceCfgForAgent applies RAM allocation and Java 21 GenZGC preset cleanly`() {
        val cfg = """
            [General]
            OverrideJavaArgs=true
            JvmArgs=-Xmx2G -XX:+UseG1GC -Dcustom.prop=1
        """.trimIndent() + "\n"
        val patched = InstanceManager.patchInstanceCfgForAgent(
            cfgText = cfg,
            agentJar = Paths.get("/opt/aether-agent.jar"),
            ramAllocationMb = 6144,
            gcPreset = GcPreset.GEN_ZGC
        )
        assertTrue(patched.contains("OverrideMemory=true"))
        assertTrue(patched.contains("MaxMemAlloc=6144"))
        assertFalse(patched.contains("-Xmx2G"))
        assertFalse(patched.contains("-XX:+UseG1GC"))
        assertTrue(patched.contains("-XX:+UseZGC -XX:+ZGenerational"))
        assertTrue(patched.contains("-Dcustom.prop=1"))
    }

    @Test
    fun `parseInstanceDir creates unique launcher-scoped IDs and inspects mods and RAM`() {
        val dir = Files.createTempDirectory("aether-inst-test")
        try {
            Files.writeString(dir.resolve("instance.cfg"), "[General]\nname=My Fabric 1.21.11\nOverrideMemory=true\nMaxMemAlloc=4096\n")
            Files.writeString(
                dir.resolve("mmc-pack.json"),
                """{"components":[{"uid":"net.minecraft","version":"1.21.11"},{"uid":"net.fabricmc.fabric-loader","version":"0.19.5"}]}"""
            )
            val modsDir = dir.resolve("minecraft").resolve("mods")
            Files.createDirectories(modsDir)
            Files.writeString(modsDir.resolve("fabric-api-0.115.jar"), "stub")
            Files.writeString(modsDir.resolve("sodium-fabric-0.6.jar"), "stub")
            Files.writeString(modsDir.resolve("lithium-fabric-0.14.jar"), "stub")

            val prism = InstanceManager.parseInstanceDir(dir, "PrismLauncher", "/usr/bin/prismlauncher")
            val freesm = InstanceManager.parseInstanceDir(dir, "FreesmLauncher", "/usr/bin/freesmlauncher")
            assertNotNull(prism)
            assertNotNull(freesm)
            assertNotEquals(prism.id, freesm.id, "Prism and Freesm instances with same folder name must have unique IDs")
            assertEquals("My Fabric 1.21.11", prism.name)
            assertEquals("1.21.11", prism.mcVersion)
            assertTrue(prism.isFabric && prism.isCompatible)
            assertEquals(4096, prism.detectedRamMb)
            assertEquals(3, prism.modCount)
            assertTrue(prism.hasFabricApi)
            assertTrue("Sodium" in prism.perfModBadges && "Lithium" in prism.perfModBadges)

            // Test Mod Toggle Drawer (.jar <-> .jar.disabled)
            runBlocking {
                val mods = InstanceManager.listInstanceMods(prism)
                assertEquals(3, mods.size)
                val sodium = mods.first { it.fileName.startsWith("sodium") }
                assertTrue(sodium.enabled)
                val disabled = InstanceManager.toggleInstanceMod(sodium).getOrThrow()
                assertFalse(disabled.enabled)
                assertTrue(disabled.fileName.endsWith(".jar.disabled"))
                val reEnabled = InstanceManager.toggleInstanceMod(disabled).getOrThrow()
                assertTrue(reEnabled.enabled)
                assertTrue(reEnabled.fileName.endsWith(".jar"))
            }
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `parseModrinthProfileDir discovers Fabric 1_21_11 profile with memory and mods`() {
        val dir = Files.createTempDirectory("aether-modrinth-test")
        try {
            Files.writeString(
                dir.resolve("profile.json"),
                """{"name":"PvP Pack","game_version":"1.21.11","loader":"fabric","memory":{"maximum":5120}}"""
            )
            val mods = dir.resolve("mods")
            Files.createDirectories(mods)
            Files.writeString(mods.resolve("iris-fabric-1.8.jar"), "stub")
            Files.writeString(mods.resolve("fabric-api-1.21.11.jar"), "stub")

            val parsed = InstanceManager.parseModrinthProfileDir(dir)
            assertNotNull(parsed)
            assertEquals("Modrinth App", parsed.launcherName)
            assertEquals("PvP Pack", parsed.name)
            assertTrue(parsed.isCompatible)
            assertEquals(5120, parsed.detectedRamMb)
            assertEquals(2, parsed.modCount)
            assertTrue("Iris" in parsed.perfModBadges)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `classifyProcess detects hasPreAgent only when aether javaagent is present`() {
        val withPreAgent = JvmInjector.classifyProcess(
            pid = "77701",
            rawDisplay = "org.prismlauncher.EntryPoint",
            cmdline = "/usr/lib/jvm/java-21/bin/java -javaagent:/home/mark/.aether-client/payloads/aether-agent.jar -cp /libraries/net/fabricmc/fabric-loader/0.19.5/fabric-loader-0.19.5.jar org.prismlauncher.EntryPoint"
        )
        assertTrue(withPreAgent != null && withPreAgent.isMinecraft)
        assertTrue(withPreAgent.hasPreAgent)

        val withoutPreAgent = JvmInjector.classifyProcess(
            pid = "77702",
            rawDisplay = "org.prismlauncher.EntryPoint",
            cmdline = "/usr/lib/jvm/java-21/bin/java -javaagent:/opt/other-profiler.jar -cp /libraries/net/fabricmc/fabric-loader/0.19.5/fabric-loader-0.19.5.jar org.prismlauncher.EntryPoint"
        )
        assertTrue(withoutPreAgent != null && withoutPreAgent.isMinecraft)
        assertFalse(withoutPreAgent.hasPreAgent)
    }

    @Test
    fun `patchInstanceCfgForAgent and stripExistingAetherAgent handle spaces and unrelated agents`() {
        val dir = Files.createTempDirectory("aether path with spaces")
        try {
            val agentWithSpaces = dir.resolve("aether-agent.jar")
            val original = """
                [General]
                OverrideJavaArgs=false
                JvmArgs="-javaagent:/old dir/aether-agent.jar" -javaagent:"/other dir/custom-aether.jar" -javaagent:/opt/keep-me.jar -Xmx6G
            """.trimIndent() + "\n"

            val patched = InstanceManager.patchInstanceCfgForAgent(original, agentWithSpaces)
            val expectedFlag = "\"-javaagent:${agentWithSpaces.toAbsolutePath().normalize()}\""

            assertTrue(patched.contains("OverrideJavaArgs=true"))
            assertFalse(patched.contains("/old dir/aether-agent.jar"))
            assertFalse(patched.contains("/other dir/custom-aether.jar"))
            assertTrue(patched.contains("-javaagent:/opt/keep-me.jar"))
            assertTrue(patched.contains("-Xmx6G"))
            assertTrue(patched.contains("JvmArgs=$expectedFlag -javaagent:/opt/keep-me.jar -Xmx6G"))
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `resolvePayloadPath ignores syntactically invalid custom path without throwing`() {
        val fallback = LoaderBootstrapper.resolvePayloadPath("/tmp/bad\u0000path/aether-agent.jar")
        assertTrue(fallback.fileName.toString() == "aether-agent.jar")
    }

    @Test
    fun `updateManager version is aligned to 1_3_1 and filters prereleases by channel`() {
        assertEquals("1.3.1", UpdateManager.CURRENT_VERSION)
        assertTrue(UpdateManager.isNewerVersion("1.3.1", "1.3.1-beta.1"))
        assertTrue(UpdateManager.isNewerVersion("v1.3.1-beta.2", "1.3.1-beta.1"))
        assertTrue(UpdateManager.isNewerVersion("1.4.0-alpha.1", "1.3.1"))
        assertFalse(UpdateManager.isNewerVersion("1.3.1-beta.1", "1.3.1"))
        assertFalse(UpdateManager.isNewerVersion("1.3.1", "1.3.1"))
        assertFalse(UpdateManager.isNewerVersion("1.3.0", "1.3.1"))

        val longNotes = "Line 1: Major update\nLine 2: " + "Detailed changelog bullet ".repeat(12)
        val releasesJson = """
            [
              {"tag_name":"v1.5.0-draft","draft":true,"prerelease":false,"body":"draft"},
              {"tag_name":"v1.4.0-beta.1","draft":false,"prerelease":true,"body":"Beta notes","published_at":"2026-12-17T10:00:00Z","assets":[{"name":"AetherLauncher.jar","size":12500000,"browser_download_url":"https://example.com/beta.jar"}]},
              {"tag_name":"v1.3.5","draft":false,"prerelease":false,"body":"${longNotes.replace("\n", "\\n")}","published_at":"2026-12-16T10:00:00Z","assets":[{"name":"AetherLauncher.jar","size":14500000,"browser_download_url":"https://example.com/stable.jar"}]}
            ]
        """.trimIndent()

        val stable = UpdateManager.parseGithubReleasesJson(releasesJson, ReleaseChannel.STABLE, "1.3.1", isEnglish = true)
        assertNotNull(stable)
        assertEquals("1.3.5", stable.version)
        assertFalse(stable.isPrerelease)
        assertTrue(stable.isAvailable)
        assertTrue(stable.releaseNotes.length > 200, "Full releaseNotes must not be truncated to 140 chars")
        assertEquals(14_500_000L, stable.assetSizeBytes)
        assertEquals("2026-12-16", stable.publishedAt)

        val beta = UpdateManager.parseGithubReleasesJson(releasesJson, ReleaseChannel.BETA, "1.3.1", isEnglish = true)
        assertNotNull(beta)
        assertEquals("1.4.0-beta.1", beta.version)
        assertTrue(beta.isPrerelease)
        assertTrue(beta.isAvailable)
    }

    @Test
    fun `templates contain no phantom modules and ram cfg strips conflicting xmx`() {
        val dir = Files.createTempDirectory("aether-v131-checks")
        try {
            val name = ProfileRepository.createFromTemplate(ProfileTemplate.PVP_121, dir).getOrThrow()
            val text = Files.readString(dir.resolve("$name.json"))
            assertFalse(text.contains("glint_customizer"), "Phantom module glint_customizer must not appear")
            assertFalse(text.contains("scrollable_tooltips"), "Phantom module scrollable_tooltips must not appear")
            assertFalse(text.contains("sound_mixer"), "Phantom module sound_mixer must not appear")

            val cfg = "[General]\nJvmArgs=\"-Xmx2G -Dfoo=bar\"\n"
            val updated = InstanceManager.applyRamAndGcToCfg(cfg, 6144, GcPreset.G1GC)
            assertTrue(updated.contains("MaxMemAlloc=6144"))
            assertFalse(updated.contains("-Xmx2G"), "Conflicting -Xmx must be stripped when MaxMemAlloc is applied")
            assertTrue(updated.contains("-Dfoo=bar"))
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `validateJarFile rejects captive portal HTML and small files and accepts valid PK zip jar`() {
        val dir = Files.createTempDirectory("aether-jar-verify")
        try {
            val htmlFile = dir.resolve("captive.jar")
            Files.write(htmlFile, ("<html>Login</html>" + " ".repeat(1_100_000)).toByteArray())
            assertFalse(FileIoUtils.validateJarFile(htmlFile), "HTML response must fail PK magic check")

            val smallZip = dir.resolve("tiny.jar")
            Files.write(smallZip, byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x01))
            assertFalse(FileIoUtils.validateJarFile(smallZip), "Tiny file < 1MB must be rejected")

            val validJar = dir.resolve("valid.jar")
            val validBytes = ByteArray(1_100_000)
            validBytes[0] = 0x50
            validBytes[1] = 0x4B
            validBytes[2] = 0x03
            validBytes[3] = 0x04
            Files.write(validJar, validBytes)
            assertTrue(FileIoUtils.validateJarFile(validJar), "Valid >1MB PK jar must pass")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `profile repository handles Cyrillic names, collisions, active delete, rename, templates and friends validation`() {
        val dir = Files.createTempDirectory("aether-profiles-test")
        try {
            val cfgDir = dir.resolve("configs")
            val friendsFile = dir.resolve("friends.json")

            // Cyrillic name is preserved cleanly (not mangled to "___")
            assertEquals("Мой_ПвП", ProfileRepository.sanitizeProfileName("  Мой ПвП!  "))
            assertEquals("", ProfileRepository.sanitizeProfileName("client"))
            assertEquals("", ProfileRepository.sanitizeProfileName("../../etc"))

            // Starter template creation + Inspector metadata
            val pvpName = ProfileRepository.createFromTemplate(ProfileTemplate.PVP_121, cfgDir).getOrThrow()
            assertEquals("pvp_1_21", pvpName)
            val snap1 = ProfileRepository.loadAll(cfgDir, friendsFile)
            assertEquals(pvpName, snap1.activeProfileName)
            val pvpItem = snap1.profiles.first { it.name == pvpName }
            assertTrue(pvpItem.isActive)
            assertTrue(pvpItem.enabledCount >= 10)
            assertTrue(pvpItem.categoryCounts.containsKey("HUD"))

            // Collision-safe create never silently overwrites
            val created2 = ProfileRepository.createProfileFromCurrent(pvpName, cfgDir).getOrThrow()
            assertEquals("pvp_1_21_2", created2)

            // Duplicate + Rename active profile updates client.json
            val dupName = ProfileRepository.duplicateProfile(pvpName, cfgDir).getOrThrow()
            assertTrue(dupName.startsWith("pvp_1_21_copy"))
            val renamed = ProfileRepository.renameProfile(created2, "Кристалл_1_21", cfgDir).getOrThrow()
            assertEquals("Кристалл_1_21", renamed)
            assertEquals("Кристалл_1_21", ProfileRepository.loadAll(cfgDir, friendsFile).activeProfileName)

            // Deleting currently active profile cleanly updates client.json activeConfig -> "client"
            assertTrue(ProfileRepository.deleteProfile("Кристалл_1_21", cfgDir))
            val afterDelete = ProfileRepository.loadAll(cfgDir, friendsFile)
            assertEquals("client", afterDelete.activeProfileName)
            assertTrue(afterDelete.profiles.first { it.name == "client" }.isActive)

            // Export / Import .json file roundtrip
            val exportTarget = dir.resolve("exported_pvp.json")
            ProfileRepository.exportProfileToFile(pvpName, exportTarget, cfgDir).getOrThrow()
            val importedName = ProfileRepository.importProfileFromFile(exportTarget, cfgDir).getOrThrow()
            assertEquals("exported_pvp", importedName)

            // Friends MC username validation [a-zA-Z0-9_]{3,16}
            assertTrue(ProfileRepository.isValidMinecraftUsername("Kairo_123"))
            assertFalse(ProfileRepository.isValidMinecraftUsername("ab"))
            assertFalse(ProfileRepository.isValidMinecraftUsername("TooLongUsername123"))
            assertFalse(ProfileRepository.isValidMinecraftUsername("Bad-Name!"))

            val addOk = ProfileRepository.addFriends("KairoMC, LuminaDev", friendsFile, isEnglish = true)
            assertNull(addOk.errorMessage)
            assertEquals(listOf("KairoMC", "LuminaDev"), addOk.friends)
            val addDup = ProfileRepository.addFriends("kairomc", friendsFile, isEnglish = true)
            assertNotNull(addDup.errorMessage)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `safe maintenance preserves named configs, friends and waypoints`() = runBlocking {
        val dir = Files.createTempDirectory("aether-safe-maint-test")
        try {
            val cfgDir = dir.resolve("configs")
            val logsDir = dir.resolve("logs")
            val payloadsDir = dir.resolve("payloads")
            val tmpDir = dir.resolve("tmp")
            val stateFile = dir.resolve("loader_settings.json")
            val friendsFile = dir.resolve("friends.json")
            val waypointsFile = dir.resolve("waypoints.json")
            Files.createDirectories(cfgDir)
            Files.createDirectories(logsDir)
            Files.createDirectories(payloadsDir)
            Files.createDirectories(tmpDir)

            val namedProfile = cfgDir.resolve("my_personal.json")
            Files.writeString(namedProfile, """{"modules":{"hud":{"enabled":true}}}""")
            Files.writeString(friendsFile, """["KairoMC"]""")
            Files.writeString(waypointsFile, """[]""")
            Files.writeString(logsDir.resolve("debug.log"), "temp log")
            Files.writeString(payloadsDir.resolve("aether-agent.jar"), "cached payload")
            Files.writeString(tmpDir.resolve("aether-temp.tmp"), "temp")
            LauncherStateStore.save(LoaderSettings(darkMode = false, language = "EN"), stateFile)

            DiagnosticsService.cleanTempCachesAndAgentFlags(
                customInstancesDir = "",
                logsDir = logsDir,
                payloadsDir = payloadsDir,
                tmpDir = tmpDir,
                cleanInstances = false
            )
            val resetUi = DiagnosticsService.resetLauncherUiSettingsOnly(stateFile)

            assertFalse(Files.exists(logsDir.resolve("debug.log")))
            assertFalse(Files.exists(payloadsDir.resolve("aether-agent.jar")))
            assertFalse(Files.exists(tmpDir.resolve("aether-temp.tmp")))
            assertEquals("RU", resetUi.language)
            assertTrue(resetUi.darkMode)
            // User personal data MUST remain 100% intact
            assertTrue(Files.exists(namedProfile), "Personal named configs must NEVER be deleted")
            assertTrue(Files.exists(friendsFile), "friends.json must NEVER be deleted")
            assertTrue(Files.exists(waypointsFile), "waypoints.json must NEVER be deleted")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `resetClientConfig only deletes client_json and preserves named user profiles`() {
        val dir = Files.createTempDirectory("aether-cfg-reset-test")
        try {
            val active = dir.resolve("client.json")
            val personal = dir.resolve("my_pvp_setup.json")
            Files.writeString(active, """{"modules":{}}""")
            Files.writeString(personal, """{"modules":{"esp":{"enabled":true}}}""")

            val controller = LauncherController(autoStart = false)
            try {
                controller.resetClientConfigBlocking(dir)
            } finally {
                controller.close()
            }

            assertFalse(Files.exists(active), "client.json must be deleted on reset")
            assertTrue(Files.exists(personal), "User's named profile must NEVER be deleted on reset")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `i18n pluralization, log heuristics, and hex color helpers work accurately`() {
        assertEquals("1 модуль", LauncherStrings.formatModulesCount(1, isEn = false))
        assertEquals("2 модуля", LauncherStrings.formatModulesCount(2, isEn = false))
        assertEquals("5 модулей", LauncherStrings.formatModulesCount(5, isEn = false))
        assertEquals("11 модулей", LauncherStrings.formatModulesCount(11, isEn = false))
        assertEquals("21 модуль", LauncherStrings.formatModulesCount(21, isEn = false))
        assertEquals("1 module", LauncherStrings.formatModulesCount(1, isEn = true))
        assertEquals("2 modules", LauncherStrings.formatModulesCount(2, isEn = true))

        val errLine = DiagnosticsService.parseLogLine("[12:04:11] [main/ERROR]: java.lang.OutOfMemoryError: Java heap space", "MC")
        assertEquals(LogLevel.ERROR, errLine.level)
        val (hintRu, hintEn) = DiagnosticsService.analyzeLogHeuristics(listOf(errLine))
        assertNotNull(hintRu)
        assertNotNull(hintEn)

        assertEquals(0xFF7C5CFFL, parseHexColor("#7c5cff"))
        assertEquals("#7C5CFF", formatHexColor(0xFF7C5CFFL))
        assertNull(parseHexColor("not-a-hex"))
        assertEquals(Color(0xFF0E1016), adaptiveOnAccent(Color(0xFFF59E0B)), "Solar Amber needs dark foreground for WCAG contrast")
        assertEquals(Color.White, adaptiveOnAccent(Color(0xFF7C5CFF)), "Aether Iris uses white foreground")
    }
}
