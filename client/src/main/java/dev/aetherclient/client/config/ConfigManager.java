package dev.aetherclient.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.WaypointsModule;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.module.setting.Setting;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Syncs theme settings with AetherLauncher's loader_settings.json, atomically persists
 * in-game module states, favorites, settings, HUD positions, and waypoints, and provides
 * 5 curated presets with automatic pre-preset backup & undo (never touching user named configs).
 */
public final class ConfigManager {
    public enum PresetId {
        VANILLA_CLEAN(
                "vanilla_clean",
                "Vanilla+ Clean",
                "Vanilla+ Clean",
                "Минималистичный HUD, плавный зум, авто-спринт и базовый QoL",
                "Minimalist HUD, smooth zoom, toggle sprint, and clean QoL essentials",
                9
        ),
        COMPETITIVE_PVP(
                "pvp_121",
                "1.21 Competitive PvP",
                "1.21 Competitive PvP",
                "Target HUD, хит-звуки, кулдауны, прочность брони, NoRender и PvP-утилиты",
                "Target HUD, hit sounds, cooldowns, durability alerts, NoRender, and 1.21 PvP tools",
                18
        ),
        SMP_CRYSTAL(
                "smp_crystal",
                "SMP / Crystal Pro",
                "SMP / Crystal Pro",
                "Метки, границы чанков, превью шалкера, прогноз жемчуга, Hole ESP и AutoText",
                "Waypoints, chunk borders, shulker preview, pearl predict, Hole ESP, and AutoText",
                17
        ),
        CINEMATIC(
                "cinematic",
                "Cinematic Showcase",
                "Cinematic Showcase",
                "Кастомное небо, атмосфера, мировые частицы, шлейфы, плавная камера и косметика",
                "Custom sky, ambience, world particles, trails, smooth camera tweaks, and cosmetics",
                16
        ),
        FPS_BOOST(
                "fps_boost",
                "FPS Boost",
                "FPS Boost",
                "Лёгкий HUD, Eco FPS Reducer и чистый NoRender без тяжёлых эффектов",
                "Lightweight HUD, Eco FPS Reducer, and clean NoRender with zero heavy shaders",
                6
        );

        private final String id;
        private final String nameRu;
        private final String nameEn;
        private final String descRu;
        private final String descEn;
        private final int moduleCountHint;

        PresetId(String id, String nameRu, String nameEn, String descRu, String descEn, int moduleCountHint) {
            this.id = id;
            this.nameRu = nameRu;
            this.nameEn = nameEn;
            this.descRu = descRu;
            this.descEn = descEn;
            this.moduleCountHint = moduleCountHint;
        }

        public String getId() {
            return id;
        }

        public String getDisplayName() {
            return I18n.tr(nameRu, nameEn);
        }

        public String getDescription() {
            return I18n.tr(descRu, descEn);
        }

        public int getModuleCountHint() {
            return moduleCountHint;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_DECOMPRESSED_BYTES = 512 * 1024;

    private final Path rootDir;
    private final Path loaderStateFile;
    private final Path clientConfigFile;
    private final Path waypointsFile;
    private final Path prePresetBackupFile;

    private long lastLoaderModified = -1L;
    private int syncedSeedArgb = 0xFF7C5CFF;
    private boolean syncedDarkMode = true;
    private String syncedLanguage = "RU";
    private String activeConfigName = "client";

    private JsonObject prePresetBackup;
    private List<String> cachedConfigList;
    private long cachedConfigListMs = 0L;

    public ConfigManager() {
        this(resolveRootDir());
    }

    public ConfigManager(Path rootDir) {
        this.rootDir = rootDir;
        this.loaderStateFile = rootDir.resolve("loader_settings.json");
        this.clientConfigFile = rootDir.resolve("configs").resolve("client.json");
        this.waypointsFile = rootDir.resolve("waypoints.json");
        this.prePresetBackupFile = rootDir.resolve("backups").resolve("pre_preset_backup.json");
    }

    public int getSyncedSeedArgb() {
        return syncedSeedArgb;
    }

    public boolean isSyncedDarkMode() {
        return syncedDarkMode;
    }

    public String getSyncedLanguage() {
        return syncedLanguage;
    }

    public String getActiveConfigName() {
        return activeConfigName;
    }

    public boolean hasPresetBackup() {
        return prePresetBackup != null || Files.exists(prePresetBackupFile);
    }

    public boolean applyPresetById(String presetId, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (presetId == null || presetId.isBlank()) return false;
        String norm = presetId.trim().toLowerCase(Locale.ROOT);
        for (PresetId p : PresetId.values()) {
            if (p.getId().equalsIgnoreCase(norm) || p.name().equalsIgnoreCase(norm)
                    || p.getDisplayName().toLowerCase(Locale.ROOT).contains(norm)) {
                return applyPreset(p, moduleManager, hudElements);
            }
        }
        return false;
    }

    /**
     * Captures a full backup of the user's current module/HUD state before applying a curated preset
     * (never deleting or altering any named user configs in configs/*.json).
     */
    public boolean applyPreset(PresetId preset, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (preset == null || moduleManager == null || hudElements == null) return false;

        // Automatic pre-preset backup
        prePresetBackup = buildConfigJson(moduleManager, hudElements);
        writeJsonAtomically(prePresetBackupFile, GSON.toJson(prePresetBackup));

        for (Module m : moduleManager.getModules()) {
            if (m != moduleManager.clickGui) {
                m.setEnabled(false);
            }
        }

        // Baseline safe interface modules
        moduleManager.hud.setEnabled(true);
        moduleManager.notifications.setEnabled(true);

        switch (preset) {
            case VANILLA_CLEAN -> {
                moduleManager.fullbright.setEnabled(true);
                moduleManager.zoom.setEnabled(true);
                moduleManager.autoSprint.setEnabled(true);
                moduleManager.toggleSneak.setEnabled(true);
                moduleManager.chatEnhancements.setEnabled(true);
                moduleManager.shulkerPreview.setEnabled(true);
                moduleManager.screenshotPro.setEnabled(true);
            }
            case COMPETITIVE_PVP -> {
                moduleManager.fullbright.setEnabled(true);
                moduleManager.zoom.setEnabled(true);
                moduleManager.autoSprint.setEnabled(true);
                moduleManager.toggleSneak.setEnabled(true);
                moduleManager.targetHud.setEnabled(true);
                moduleManager.crosshair.setEnabled(true);
                moduleManager.hitSound.setEnabled(true);
                moduleManager.hitColor.setEnabled(true);
                moduleManager.hitParticles.setEnabled(true);
                moduleManager.swingAnimation.setEnabled(true);
                moduleManager.noRender.setEnabled(true);
                moduleManager.antiBlind.setEnabled(true);
                moduleManager.dynamicFov.setEnabled(true);
                moduleManager.durabilityAlert.setEnabled(true);
                moduleManager.totemEffects.setEnabled(true);
                moduleManager.damageVignette.setEnabled(true);
            }
            case SMP_CRYSTAL -> {
                moduleManager.fullbright.setEnabled(true);
                moduleManager.zoom.setEnabled(true);
                moduleManager.autoSprint.setEnabled(true);
                moduleManager.waypoints.setEnabled(true);
                moduleManager.chunkBorders.setEnabled(true);
                moduleManager.shulkerPreview.setEnabled(true);
                moduleManager.pearlPredict.setEnabled(true);
                moduleManager.holeEsp.setEnabled(true);
                moduleManager.itemEsp.setEnabled(true);
                moduleManager.durabilityAlert.setEnabled(true);
                moduleManager.autoText.setEnabled(true);
                moduleManager.itemScroller.setEnabled(true);
                moduleManager.scoreboard.setEnabled(true);
                moduleManager.tabList.setEnabled(true);
                moduleManager.chatEnhancements.setEnabled(true);
            }
            case CINEMATIC -> {
                moduleManager.fullbright.setEnabled(true);
                moduleManager.zoom.setEnabled(true);
                moduleManager.freeLook.setEnabled(true);
                moduleManager.cameraTweaks.setEnabled(true);
                moduleManager.customSky.setEnabled(true);
                moduleManager.ambience.setEnabled(true);
                moduleManager.worldParticles.setEnabled(true);
                moduleManager.trails.setEnabled(true);
                moduleManager.jumpCircles.setEnabled(true);
                moduleManager.cosmetics.setEnabled(true);
                moduleManager.customHotbar.setEnabled(true);
                moduleManager.customBossbar.setEnabled(true);
                moduleManager.tabList.setEnabled(true);
                moduleManager.scoreboard.setEnabled(true);
            }
            case FPS_BOOST -> {
                moduleManager.fpsReducer.setEnabled(true);
                moduleManager.noRender.setEnabled(true);
                moduleManager.fullbright.setEnabled(true);
                moduleManager.autoSprint.setEnabled(true);
                moduleManager.hud.blurHud.setValue(false);
                moduleManager.clickGui.blurRadius.setValue(0.0);
            }
            default -> {
                return false;
            }
        }

        saveClientConfig(moduleManager, hudElements);
        return true;
    }

    /**
     * Restores the exact configuration snapshot captured before the last preset was applied.
     */
    public boolean undoLastPreset(ModuleManager moduleManager, List<HudElement> hudElements) {
        if (moduleManager == null || hudElements == null) return false;
        JsonObject snapshot = prePresetBackup;
        if (snapshot == null && Files.exists(prePresetBackupFile)) {
            try {
                String raw = Files.readString(prePresetBackupFile, StandardCharsets.UTF_8);
                snapshot = JsonParser.parseString(raw).getAsJsonObject();
            } catch (Exception ignored) {
                return false;
            }
        }
        if (snapshot == null) return false;
        boolean ok = applyConfigJson(snapshot, moduleManager, hudElements);
        if (ok) {
            prePresetBackup = null;
            try {
                Files.deleteIfExists(prePresetBackupFile);
            } catch (IOException ignored) {
            }
            saveClientConfig(moduleManager, hudElements);
        }
        return ok;
    }

    public boolean pollLoaderThemeIfChanged() {
        try {
            if (!Files.exists(loaderStateFile)) return false;
            long mod = Files.getLastModifiedTime(loaderStateFile).toMillis();
            if (mod == lastLoaderModified) return false;
            String json = Files.readString(loaderStateFile, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            boolean changed = false;
            if (obj.has("seedColorHex")) {
                int newSeed = (int) obj.get("seedColorHex").getAsLong();
                if (newSeed != syncedSeedArgb) {
                    syncedSeedArgb = newSeed;
                    changed = true;
                }
            }
            if (obj.has("darkMode")) {
                boolean newDark = obj.get("darkMode").getAsBoolean();
                if (newDark != syncedDarkMode) {
                    syncedDarkMode = newDark;
                    changed = true;
                }
            }
            if (obj.has("language")) {
                String newLang = obj.get("language").getAsString();
                if (newLang != null && !newLang.equalsIgnoreCase(syncedLanguage)) {
                    syncedLanguage = "EN".equalsIgnoreCase(newLang) ? "EN" : "RU";
                    changed = true;
                }
            }
            lastLoaderModified = mod;
            return changed;
        } catch (Exception ignored) {
            return false;
        }
    }

    public void loadClientConfig(ModuleManager moduleManager, List<HudElement> hudElements) {
        pollLoaderThemeIfChanged();
        loadConfigFromFile(clientConfigFile, moduleManager, hudElements);
        loadWaypoints(moduleManager.waypoints);
    }

    private static boolean isTransientModule(String id) {
        return "unhook".equals(id) || "freecam".equals(id);
    }

    public JsonObject buildConfigJson(ModuleManager moduleManager, List<HudElement> hudElements) {
        JsonObject root = new JsonObject();
        root.addProperty("activeConfig", activeConfigName);

        JsonObject modsObj = new JsonObject();
        for (Module module : moduleManager.getModules()) {
            JsonObject modJson = new JsonObject();
            boolean persistEnabled = !isTransientModule(module.getId()) && module.isEnabled();
            modJson.addProperty("enabled", persistEnabled);
            modJson.addProperty("expanded", module.expanded);
            modJson.addProperty("favorite", module.favorite);
            JsonObject settingsJson = new JsonObject();
            for (Setting<?> s : module.getSettings()) {
                switch (s) {
                    case BooleanSetting bs -> settingsJson.addProperty(bs.getId(), bs.isEnabled());
                    case NumberSetting ns -> settingsJson.addProperty(ns.getId(), ns.getValue());
                    case ModeSetting ms -> settingsJson.addProperty(ms.getId(), ms.getValue());
                    case ColorSetting cs -> settingsJson.addProperty(cs.getId(), cs.getValue());
                    case KeybindSetting ks -> settingsJson.addProperty(ks.getId(), ks.getValue());
                    default -> {
                    }
                }
            }
            modJson.add("settings", settingsJson);
            modsObj.add(module.getId(), modJson);
        }
        root.add("modules", modsObj);

        String customAlias = moduleManager.nameProtect.getCustomAlias();
        if (customAlias != null && !customAlias.isEmpty()) {
            root.addProperty("nameProtectCustomAlias", customAlias);
        }

        Map<Integer, String> customMacros = moduleManager.autoText.getCustomMacros();
        if (!customMacros.isEmpty()) {
            JsonObject macrosObj = new JsonObject();
            for (Map.Entry<Integer, String> entry : customMacros.entrySet()) {
                macrosObj.addProperty(String.valueOf(entry.getKey()), entry.getValue());
            }
            root.add("autoTextMacros", macrosObj);
        }

        Map<Integer, Item> customPreset = moduleManager.invArranger.getCustomPreset();
        if (customPreset != null && !customPreset.isEmpty()) {
            JsonObject presetObj = new JsonObject();
            for (Map.Entry<Integer, Item> entry : customPreset.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    presetObj.addProperty(String.valueOf(entry.getKey()), Registries.ITEM.getId(entry.getValue()).toString());
                }
            }
            root.add("invArrangerPreset", presetObj);
        }

        JsonObject hudObj = new JsonObject();
        for (HudElement element : hudElements) {
            JsonObject pos = new JsonObject();
            pos.addProperty("x", element.getNormX());
            pos.addProperty("y", element.getNormY());
            hudObj.add(element.getId(), pos);
        }
        root.add("hud", hudObj);
        return root;
    }

    public boolean applyConfigJson(JsonObject root, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (root == null) return false;
        try {
            if (root.has("activeConfig") && root.get("activeConfig").isJsonPrimitive()) {
                String cfg = root.get("activeConfig").getAsString();
                if (cfg != null && !cfg.isBlank()) {
                    activeConfigName = cfg;
                }
            }

            if (root.has("modules") && root.get("modules").isJsonObject()) {
                JsonObject modsObj = root.getAsJsonObject("modules");
                for (Module module : moduleManager.getModules()) {
                    try {
                        if (!modsObj.has(module.getId()) || !modsObj.get(module.getId()).isJsonObject()) continue;
                        JsonObject modJson = modsObj.getAsJsonObject(module.getId());
                        if (modJson.has("settings") && modJson.get("settings").isJsonObject()) {
                            JsonObject settingsJson = modJson.getAsJsonObject("settings");
                            for (Setting<?> setting : module.getSettings()) {
                                JsonElement el = settingsJson.get(setting.getId());
                                if (el == null || el.isJsonNull()) continue;
                                applySetting(setting, el);
                                if (setting instanceof BooleanSetting bs) {
                                    bs.animProgress = bs.isEnabled() ? 1f : 0f;
                                }
                            }
                        }
                        if (modJson.has("enabled") && !isTransientModule(module.getId())) {
                            module.setEnabled(modJson.get("enabled").getAsBoolean());
                            module.toggleAnim = module.isEnabled() ? 1f : 0f;
                        } else if (isTransientModule(module.getId())) {
                            module.setEnabled(false);
                            module.toggleAnim = 0f;
                        }
                        if (modJson.has("expanded") && modJson.get("expanded").isJsonPrimitive()) {
                            module.expanded = modJson.get("expanded").getAsBoolean();
                        }
                        if (modJson.has("favorite") && modJson.get("favorite").isJsonPrimitive()) {
                            module.favorite = modJson.get("favorite").getAsBoolean();
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            if (root.has("nameProtectCustomAlias") && root.get("nameProtectCustomAlias").isJsonPrimitive()) {
                moduleManager.nameProtect.setCustomAlias(root.get("nameProtectCustomAlias").getAsString());
            } else {
                moduleManager.nameProtect.setCustomAlias("");
            }

            if (root.has("autoTextMacros") && root.get("autoTextMacros").isJsonObject()) {
                Map<Integer, String> macros = new HashMap<>();
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("autoTextMacros").entrySet()) {
                    try {
                        int slot = Integer.parseInt(entry.getKey());
                        if (entry.getValue().isJsonPrimitive()) {
                            macros.put(slot, entry.getValue().getAsString());
                        }
                    } catch (Exception ignored) {
                    }
                }
                moduleManager.autoText.loadCustomMacros(macros);
            }

            if (root.has("invArrangerPreset") && root.get("invArrangerPreset").isJsonObject()) {
                JsonObject presetObj = root.getAsJsonObject("invArrangerPreset");
                Map<Integer, Item> loadedMap = new HashMap<>();
                for (Map.Entry<String, JsonElement> entry : presetObj.entrySet()) {
                    try {
                        int slot = Integer.parseInt(entry.getKey());
                        if (!entry.getValue().isJsonPrimitive()) continue;
                        Identifier id = Identifier.tryParse(entry.getValue().getAsString());
                        if (id != null) {
                            Item item = Registries.ITEM.get(id);
                            if (item != null && item != Items.AIR) {
                                loadedMap.put(slot, item);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (!loadedMap.isEmpty()) {
                    moduleManager.invArranger.setCustomPreset(loadedMap);
                }
            }

            if (root.has("hud") && root.get("hud").isJsonObject()) {
                JsonObject hudObj = root.getAsJsonObject("hud");
                for (HudElement element : hudElements) {
                    try {
                        if (!hudObj.has(element.getId()) || !hudObj.get(element.getId()).isJsonObject()) continue;
                        JsonObject pos = hudObj.getAsJsonObject(element.getId());
                        float nx = pos.has("x") ? pos.get("x").getAsFloat() : element.getNormX();
                        float ny = pos.has("y") ? pos.get("y").getAsFloat() : element.getNormY();
                        element.setNormPosition(nx, ny);
                    } catch (Exception ignored) {
                    }
                }
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public void saveWaypoints(WaypointsModule waypoints) {
        if (waypoints == null) return;
        JsonArray arr = new JsonArray();
        for (WaypointsModule.Waypoint wp : waypoints.getWaypoints()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", wp.name);
            obj.addProperty("x", wp.x);
            obj.addProperty("y", wp.y);
            obj.addProperty("z", wp.z);
            obj.addProperty("color", wp.color);
            obj.addProperty("dimension", wp.dimension);
            obj.addProperty("worldKey", wp.worldKey != null ? wp.worldKey : "global");
            obj.addProperty("visible", wp.visible);
            arr.add(obj);
        }
        writeJsonAtomically(waypointsFile, GSON.toJson(arr));
    }

    public void loadWaypoints(WaypointsModule waypoints) {
        if (waypoints == null || !Files.exists(waypointsFile)) return;
        try {
            String raw = Files.readString(waypointsFile, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonArray()) return;
            List<WaypointsModule.Waypoint> loaded = new ArrayList<>();
            for (JsonElement el : parsed.getAsJsonArray()) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String name = obj.has("name") ? obj.get("name").getAsString() : "Point";
                double x = obj.has("x") ? obj.get("x").getAsDouble() : 0.0;
                double y = obj.has("y") ? obj.get("y").getAsDouble() : 64.0;
                double z = obj.has("z") ? obj.get("z").getAsDouble() : 0.0;
                int color = obj.has("color") ? obj.get("color").getAsInt() : 0xFF38BDF8;
                String dim = obj.has("dimension") ? obj.get("dimension").getAsString() : "minecraft:overworld";
                String worldKey = obj.has("worldKey") ? obj.get("worldKey").getAsString() : "global";
                WaypointsModule.Waypoint wp = new WaypointsModule.Waypoint(name, x, y, z, color, dim, worldKey);
                if (obj.has("visible") && obj.get("visible").isJsonPrimitive()) {
                    wp.visible = obj.get("visible").getAsBoolean();
                }
                loaded.add(wp);
            }
            waypoints.loadAll(loaded);
        } catch (Exception ignored) {
            backupCorruptFile(waypointsFile);
        }
    }

    public String exportConfigCode(ModuleManager moduleManager, List<HudElement> hudElements) {
        JsonObject root = buildConfigJson(moduleManager, hudElements);
        String json = GSON.toJson(root);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
                gzos.write(json.getBytes(StandardCharsets.UTF_8));
            }
            return "aether://" + Base64.getUrlEncoder().withoutPadding().encodeToString(baos.toByteArray());
        } catch (Exception ignored) {
            return "aether://" + Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    public boolean importConfigCode(String rawCode, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (rawCode == null || rawCode.isBlank()) return false;
        String code = rawCode.trim();
        if (code.startsWith("aether://")) {
            code = code.substring("aether://".length());
        }
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(code);
            if (bytes.length > MAX_DECOMPRESSED_BYTES) return false;
            String json;
            try (GZIPInputStream gzis = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int read;
                int total = 0;
                while ((read = gzis.read(buf)) != -1) {
                    total += read;
                    if (total > MAX_DECOMPRESSED_BYTES) {
                        return false;
                    }
                    out.write(buf, 0, read);
                }
                json = out.toString(StandardCharsets.UTF_8);
            } catch (Exception notGzip) {
                json = new String(bytes, StandardCharsets.UTF_8);
            }
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            return applyConfigJson(root, moduleManager, hudElements);
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean loadConfigFromFile(Path targetFile, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (!Files.exists(targetFile)) return false;
        try {
            String raw = Files.readString(targetFile, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            return applyConfigJson(root, moduleManager, hudElements);
        } catch (Exception ignored) {
            backupCorruptFile(targetFile);
            return false;
        }
    }

    public void saveClientConfig(ModuleManager moduleManager, List<HudElement> hudElements) {
        saveConfigToFile(clientConfigFile, moduleManager, hudElements);
        invalidateConfigListCache();
    }

    public boolean saveConfigToFile(Path targetFile, ModuleManager moduleManager, List<HudElement> hudElements) {
        JsonObject root = buildConfigJson(moduleManager, hudElements);
        return writeJsonAtomically(targetFile, GSON.toJson(root));
    }

    private static boolean writeJsonAtomically(Path targetFile, String content) {
        Path tmp = targetFile.resolveSibling(targetFile.getFileName() + ".tmp");
        try {
            Path parent = targetFile.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, targetFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException ignored) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException expected) {
            }
            return false;
        }
    }

    private static void backupCorruptFile(Path file) {
        try {
            if (Files.exists(file)) {
                Path bak = file.resolveSibling(file.getFileName() + ".corrupt.bak");
                Files.copy(file, bak, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
        }
    }

    public void invalidateConfigListCache() {
        cachedConfigList = null;
        cachedConfigListMs = 0L;
    }

    public List<String> listAvailableConfigs() {
        long now = System.currentTimeMillis();
        if (cachedConfigList != null && (now - cachedConfigListMs) < 1000L) {
            return cachedConfigList;
        }
        List<String> list = new ArrayList<>();
        try {
            Path configsDir = rootDir.resolve("configs");
            if (Files.exists(configsDir)) {
                try (var stream = Files.list(configsDir)) {
                    stream.filter(p -> {
                        String n = p.getFileName().toString();
                        return n.endsWith(".json") && !n.endsWith(".tmp") && !n.endsWith(".bak");
                    }).forEach(p -> {
                        String name = p.getFileName().toString();
                        list.add(name.substring(0, name.length() - 5));
                    });
                }
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list);
        if (!list.contains("client")) {
            list.add(0, "client");
        }
        cachedConfigList = Collections.unmodifiableList(list);
        cachedConfigListMs = now;
        return cachedConfigList;
    }

    public boolean saveNamedConfig(String name, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (name == null || name.isBlank()) return false;
        String sanitized = name.trim().replaceAll("[^a-zA-Z0-9_\\-.]", "_");
        activeConfigName = sanitized;
        Path target = rootDir.resolve("configs").resolve(sanitized + ".json");
        boolean ok = saveConfigToFile(target, moduleManager, hudElements);
        invalidateConfigListCache();
        return ok;
    }

    public boolean loadNamedConfig(String name, ModuleManager moduleManager, List<HudElement> hudElements) {
        if (name == null || name.isBlank()) return false;
        String sanitized = name.trim().replaceAll("[^a-zA-Z0-9_\\-.]", "_");
        Path target = rootDir.resolve("configs").resolve(sanitized + ".json");
        if (loadConfigFromFile(target, moduleManager, hudElements)) {
            activeConfigName = sanitized;
            saveClientConfig(moduleManager, hudElements);
            return true;
        }
        return false;
    }

    public boolean deleteNamedConfig(String name) {
        if (name == null || name.isBlank() || name.equals("client")) return false;
        String sanitized = name.trim().replaceAll("[^a-zA-Z0-9_\\-.]", "_");
        Path target = rootDir.resolve("configs").resolve(sanitized + ".json");
        try {
            if (sanitized.equals(activeConfigName)) {
                activeConfigName = "client";
            }
            boolean deleted = Files.deleteIfExists(target);
            invalidateConfigListCache();
            return deleted;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void applySetting(Setting<?> setting, JsonElement el) {
        try {
            switch (setting) {
                case BooleanSetting bs -> bs.setValue(el.getAsBoolean());
                case NumberSetting ns -> ns.setValue(el.getAsDouble());
                case ModeSetting ms -> ms.setValue(el.getAsString());
                case ColorSetting cs -> cs.setValue(el.getAsInt());
                case KeybindSetting ks -> ks.setValue(el.getAsInt());
                default -> {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static Path resolveRootDir() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home", ".");
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            if (appData != null && !appData.isBlank()) {
                return Paths.get(appData, "AetherClient");
            }
            return Paths.get(home, "AppData", "Roaming", "AetherClient");
        }
        if (os.contains("mac")) {
            return Paths.get(home, "Library", "Application Support", "AetherClient");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        if (xdg != null && !xdg.isBlank()) {
            return Paths.get(xdg, "AetherClient");
        }
        return Paths.get(home, ".local", "share", "AetherClient");
    }

    public File getRootDir() {
        return rootDir.toFile();
    }
}
