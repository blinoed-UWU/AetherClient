package dev.aetherclient.client;

import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.WaypointsModule;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Bilingual (RU/EN) local dot-command handler extracted from AetherClientMain.
 * Supports .help, .friend, .wp, .toggle, .bind, .config, .preset, .macro, .nick, .invsave, and .panic.
 */
public final class DotCommandHandler {
    private final ModuleManager moduleManager;
    private final ConfigManager configManager;
    private final List<HudElement> hudElements;
    private final Runnable onPanicRequest;

    public DotCommandHandler(
            ModuleManager moduleManager,
            ConfigManager configManager,
            List<HudElement> hudElements,
            Runnable onPanicRequest
    ) {
        this.moduleManager = moduleManager;
        this.configManager = configManager;
        this.hudElements = hudElements;
        this.onPanicRequest = onPanicRequest;
    }

    public boolean execute(MinecraftClient mc, String text) {
        if (mc == null || text == null || text.isBlank()) return false;
        String[] parts = text.trim().split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        switch (cmd) {
            case ".help" -> {
                sendLocalMsg(mc, I18n.tr(
                        "§bAether §7Команды: §f.friend §7| §f.wp §7| §f.toggle <mod> §7| §f.bind <mod> <key|none> "
                                + "§7| §f.config <save|load|list> §7| §f.preset <id|undo> §7| §f.macro §7| §f.nick <имя|reset> §7| §f.invsave §7| §f.panic",
                        "§bAether §7Commands: §f.friend §7| §f.wp §7| §f.toggle <mod> §7| §f.bind <mod> <key|none> "
                                + "§7| §f.config <save|load|list> §7| §f.preset <id|undo> §7| §f.macro §7| §f.nick <name|reset> §7| §f.invsave §7| §f.panic"
                ));
                return true;
            }
            case ".panic" -> {
                onPanicRequest.run();
                return true;
            }
            case ".friend", ".f" -> {
                handleFriendCommand(mc, parts);
                return true;
            }
            case ".wp", ".waypoint" -> {
                handleWaypointCommand(mc, parts);
                return true;
            }
            case ".toggle", ".t" -> {
                if (parts.length < 2) {
                    sendLocalMsg(mc, I18n.tr(
                            "§7Использование: §f.toggle <id или имя>",
                            "§7Usage: §f.toggle <module id or name>"
                    ));
                    return true;
                }
                Module m = findModuleByQuery(parts[1]);
                if (m == null) {
                    sendLocalMsg(mc, I18n.tr("§cМодуль не найден: §f", "§cModule not found: §f") + parts[1]);
                } else {
                    m.toggle();
                    configManager.saveClientConfig(moduleManager, hudElements);
                    sendLocalMsg(mc, "§f" + m.getName() + " §7-> " + (m.isEnabled() ? "§aON" : "§cOFF"));
                }
                return true;
            }
            case ".bind" -> {
                if (parts.length < 3) {
                    sendLocalMsg(mc, I18n.tr(
                            "§7Использование: §f.bind <модуль> <клавиша|none>",
                            "§7Usage: §f.bind <module> <key|none>"
                    ));
                    return true;
                }
                Module m = findModuleByQuery(parts[1]);
                if (m == null) {
                    sendLocalMsg(mc, I18n.tr("§cМодуль не найден: §f", "§cModule not found: §f") + parts[1]);
                } else {
                    int code = parseKeyName(parts[2]);
                    if (code == GLFW.GLFW_KEY_UNKNOWN && !parts[2].equalsIgnoreCase("none") && !parts[2].equalsIgnoreCase("off")) {
                        sendLocalMsg(mc, I18n.tr("§cНеизвестная клавиша: §f", "§cUnknown key: §f") + parts[2]);
                        return true;
                    }
                    m.getKeybind().setValue(code);
                    configManager.saveClientConfig(moduleManager, hudElements);
                    sendLocalMsg(mc, "§f" + m.getName() + I18n.tr(" §7бинд -> §b", " §7bind -> §b") + m.getKeybind().getKeyLabel());
                }
                return true;
            }
            case ".config", ".cfg" -> {
                handleConfigCommand(mc, parts);
                return true;
            }
            case ".preset" -> {
                handlePresetCommand(mc, parts);
                return true;
            }
            case ".macro" -> {
                handleMacroCommand(mc, text.trim(), parts);
                return true;
            }
            case ".nick" -> {
                handleNickCommand(mc, parts);
                return true;
            }
            case ".invsave" -> {
                moduleManager.invArranger.saveCurrentLayout();
                configManager.saveClientConfig(moduleManager, hudElements);
                sendLocalMsg(mc, I18n.tr(
                        "§aТекущая раскладка хотбара сохранена для Inventory Arranger.",
                        "§aSaved current hotbar layout for Inventory Arranger."
                ));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void handleConfigCommand(MinecraftClient mc, String[] parts) {
        if (parts.length == 1 || parts[1].equalsIgnoreCase("list")) {
            sendLocalMsg(mc, I18n.tr("§7Конфиги: §f", "§7Configs: §f")
                    + String.join(", ", configManager.listAvailableConfigs()));
        } else if (parts.length >= 3 && parts[1].equalsIgnoreCase("save")) {
            boolean ok = configManager.saveNamedConfig(parts[2], moduleManager, hudElements);
            sendLocalMsg(mc, ok
                    ? I18n.tr("§aКонфиг сохранён: §f", "§aConfig saved: §f") + parts[2]
                    : I18n.tr("§cОшибка сохранения.", "§cFailed to save config."));
        } else if (parts.length >= 3 && parts[1].equalsIgnoreCase("load")) {
            boolean ok = configManager.loadNamedConfig(parts[2], moduleManager, hudElements);
            sendLocalMsg(mc, ok
                    ? I18n.tr("§aКонфиг загружен: §f", "§aConfig loaded: §f") + parts[2]
                    : I18n.tr("§cКонфиг не найден: §f", "§cConfig not found: §f") + parts[2]);
        } else {
            sendLocalMsg(mc, I18n.tr(
                    "§7Использование: §f.config list §7| §f.config save <имя> §7| §f.config load <имя>",
                    "§7Usage: §f.config list §7| §f.config save <name> §7| §f.config load <name>"
            ));
        }
    }

    private void handlePresetCommand(MinecraftClient mc, String[] parts) {
        if (parts.length < 2 || parts[1].equalsIgnoreCase("list")) {
            StringBuilder sb = new StringBuilder(I18n.tr("§7Пресеты: ", "§7Presets: "));
            ConfigManager.PresetId[] presets = ConfigManager.PresetId.values();
            for (int i = 0; i < presets.length; i++) {
                if (i > 0) sb.append("§7, ");
                sb.append("§b").append(presets[i].getId()).append(" §7(").append(presets[i].getDisplayName()).append(")");
            }
            sendLocalMsg(mc, sb.toString());
            return;
        }
        if (parts[1].equalsIgnoreCase("undo")) {
            boolean ok = configManager.undoLastPreset(moduleManager, hudElements);
            sendLocalMsg(mc, ok
                    ? I18n.tr("§aПредыдущая конфигурация восстановлена.", "§aPrevious configuration restored.")
                    : I18n.tr("§eНет резервной копии до пресета.", "§eNo pre-preset backup available."));
            return;
        }
        boolean ok = configManager.applyPresetById(parts[1], moduleManager, hudElements);
        sendLocalMsg(mc, ok
                ? I18n.tr("§aПресет применён: §f", "§aPreset applied: §f") + parts[1]
                : I18n.tr("§cПресет не найден. Список: §f.preset list", "§cPreset not found. List: §f.preset list"));
    }

    private void handleMacroCommand(MinecraftClient mc, String rawText, String[] parts) {
        if (parts.length == 1 || parts[1].equalsIgnoreCase("list")) {
            StringBuilder sb = new StringBuilder(I18n.tr("§7Макросы AutoText: ", "§7AutoText Macros: "));
            for (int slot = 1; slot <= 4; slot++) {
                if (slot > 1) sb.append(" §7| ");
                String val = moduleManager.autoText.getMacroText(slot);
                sb.append("§b#").append(slot).append("§7: §f").append(val.isEmpty() ? "-" : val);
            }
            sendLocalMsg(mc, sb.toString());
            return;
        }
        if (parts.length >= 4 && parts[1].equalsIgnoreCase("set")) {
            int slot;
            try {
                slot = Integer.parseInt(parts[2]);
            } catch (NumberFormatException ignored) {
                sendLocalMsg(mc, I18n.tr("§cНомер слота должен быть от 1 до 4.", "§cSlot must be 1..4."));
                return;
            }
            if (slot < 1 || slot > 4) {
                sendLocalMsg(mc, I18n.tr("§cНомер слота должен быть от 1 до 4.", "§cSlot must be 1..4."));
                return;
            }
            String prefix = parts[0] + " " + parts[1] + " " + parts[2];
            int idx = rawText.toLowerCase(Locale.ROOT).indexOf(parts[2].toLowerCase(Locale.ROOT), parts[0].length() + parts[1].length());
            String macroText = idx >= 0
                    ? rawText.substring(idx + parts[2].length()).trim()
                    : rawText.substring(Math.min(rawText.length(), prefix.length())).trim();
            if (macroText.isEmpty()) {
                sendLocalMsg(mc, I18n.tr("§cТекст макроса не может быть пустым.", "§cMacro text cannot be empty."));
                return;
            }
            moduleManager.autoText.setCustomMacro(slot, macroText);
            configManager.saveClientConfig(moduleManager, hudElements);
            sendLocalMsg(mc, I18n.tr("§aМакрос #" + slot + " задан: §f", "§aMacro #" + slot + " set: §f") + macroText);
            return;
        }
        if (parts.length >= 3 && parts[1].equalsIgnoreCase("clear")) {
            try {
                int slot = Integer.parseInt(parts[2]);
                if (slot >= 1 && slot <= 4) {
                    switch (slot) {
                        case 1 -> moduleManager.autoText.macro1Cmd.resetToDefault();
                        case 2 -> moduleManager.autoText.macro2Cmd.resetToDefault();
                        case 3 -> moduleManager.autoText.macro3Cmd.resetToDefault();
                        default -> moduleManager.autoText.macro4Cmd.resetToDefault();
                    }
                    configManager.saveClientConfig(moduleManager, hudElements);
                    sendLocalMsg(mc, I18n.tr("§7Макрос #" + slot + " сброшен.", "§7Macro #" + slot + " reset."));
                    return;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        sendLocalMsg(mc, I18n.tr(
                "§7Использование: §f.macro list §7| §f.macro set <1-4> <текст> §7| §f.macro clear <1-4>",
                "§7Usage: §f.macro list §7| §f.macro set <1-4> <text> §7| §f.macro clear <1-4>"
        ));
    }

    private void handleNickCommand(MinecraftClient mc, String[] parts) {
        if (parts.length < 2) {
            sendLocalMsg(mc, I18n.tr(
                    "§7Текущий псевдоним: §b" + moduleManager.nameProtect.getEffectiveAlias()
                            + " §7| Использование: §f.nick <имя|reset>",
                    "§7Current alias: §b" + moduleManager.nameProtect.getEffectiveAlias()
                            + " §7| Usage: §f.nick <name|reset>"
            ));
            return;
        }
        if (parts[1].equalsIgnoreCase("reset") || parts[1].equalsIgnoreCase("clear")) {
            moduleManager.nameProtect.setCustomAlias("");
            configManager.saveClientConfig(moduleManager, hudElements);
            sendLocalMsg(mc, I18n.tr(
                    "§7Псевдоним сброшен на стандартный: §b",
                    "§7Custom alias reset to default: §b"
            ) + moduleManager.nameProtect.getEffectiveAlias());
            return;
        }
        String alias = parts[1].trim();
        if (alias.length() > 24) {
            alias = alias.substring(0, 24);
        }
        moduleManager.nameProtect.setCustomAlias(alias);
        if (!moduleManager.nameProtect.isEnabled()) {
            moduleManager.nameProtect.setEnabled(true);
        }
        configManager.saveClientConfig(moduleManager, hudElements);
        sendLocalMsg(mc, I18n.tr("§aПсевдоним установлен: §b", "§aName Protect alias set: §b") + alias);
    }

    private void handleFriendCommand(MinecraftClient mc, String[] parts) {
        FriendsManager fm = FriendsManager.get();
        if (fm == null) return;
        if (parts.length == 1 || (parts.length == 2 && parts[1].equalsIgnoreCase("list"))) {
            Set<String> friends = fm.getFriends();
            sendLocalMsg(mc, friends.isEmpty()
                    ? I18n.tr("§7Список друзей пуст.", "§7Friends list is empty.")
                    : I18n.tr("§7Друзья: §a", "§7Friends: §a") + String.join(", ", friends));
        } else if (parts.length >= 2 && parts[1].equalsIgnoreCase("clear")) {
            fm.clear();
            sendLocalMsg(mc, I18n.tr("§7Список друзей очищен.", "§7Friends list cleared."));
            ToastManager.get().push(I18n.tr("Друзья", "Friends"), I18n.tr("Список очищен", "List cleared"), 0xFFF43F5E);
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("add") || parts[1].equals("+"))) {
            String name = parts[2];
            boolean added = fm.addFriend(name);
            sendLocalMsg(mc, added
                    ? "§a" + name + I18n.tr(" §7добавлен в друзья.", " §7added to friends.")
                    : "§e" + name + I18n.tr(" §7уже в друзьях.", " §7is already a friend."));
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("remove") || parts[1].equalsIgnoreCase("del") || parts[1].equals("-"))) {
            String name = parts[2];
            boolean removed = fm.removeFriend(name);
            sendLocalMsg(mc, removed
                    ? "§c" + name + I18n.tr(" §7удалён из друзей.", " §7removed from friends.")
                    : "§e" + name + I18n.tr(" §7не найден.", " §7not found."));
        } else {
            sendLocalMsg(mc, I18n.tr(
                    "§7Использование: §f.friend add <ник> §7| §f.friend del <ник> §7| §f.friend list §7| §f.friend clear",
                    "§7Usage: §f.friend add <name> §7| §f.friend del <name> §7| §f.friend list §7| §f.friend clear"
            ));
        }
    }

    private void handleWaypointCommand(MinecraftClient mc, String[] parts) {
        if (mc.player == null || mc.world == null) return;
        if (parts.length == 1 || parts[1].equalsIgnoreCase("list")) {
            var wps = moduleManager.waypoints.getWaypoints();
            if (wps.isEmpty()) {
                sendLocalMsg(mc, I18n.tr(
                        "§7Меток пока нет. Добавьте через §f.wp add <имя>",
                        "§7No waypoints yet. Add one via §f.wp add <name>"
                ));
            } else {
                StringBuilder sb = new StringBuilder(I18n.tr("§7Метки: ", "§7Waypoints: "));
                for (int i = 0; i < wps.size(); i++) {
                    var wp = wps.get(i);
                    if (i > 0) sb.append("§7, ");
                    sb.append("§b").append(wp.name).append(" §7(")
                            .append((int) wp.x).append(",").append((int) wp.y).append(",").append((int) wp.z).append(")");
                }
                sendLocalMsg(mc, sb.toString());
            }
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("add") || parts[1].equals("+"))) {
            String name = parts[2];
            String dim = mc.world.getRegistryKey().getValue().toString();
            String worldKey = WaypointsModule.resolveCurrentWorldKey(mc);
            moduleManager.waypoints.addWaypoint(name, mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    moduleManager.waypoints.color.getValue(), dim, worldKey);
            if (!moduleManager.waypoints.isEnabled()) {
                moduleManager.waypoints.setEnabled(true);
            }
            sendLocalMsg(mc, I18n.tr("§aМетка добавлена: §f", "§aWaypoint added: §f") + name);
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("del") || parts[1].equalsIgnoreCase("remove") || parts[1].equals("-"))) {
            boolean ok = moduleManager.waypoints.removeWaypoint(parts[2]);
            sendLocalMsg(mc, ok
                    ? I18n.tr("§cМетка удалена: §f", "§cWaypoint removed: §f") + parts[2]
                    : I18n.tr("§eМетка не найдена: §f", "§eWaypoint not found: §f") + parts[2]);
        } else if (parts.length >= 2 && parts[1].equalsIgnoreCase("clear")) {
            moduleManager.waypoints.clearWaypoints();
            sendLocalMsg(mc, I18n.tr("§7Все метки удалены.", "§7All waypoints cleared."));
        } else {
            sendLocalMsg(mc, I18n.tr(
                    "§7Использование: §f.wp add <имя> §7| §f.wp del <имя> §7| §f.wp list §7| §f.wp clear",
                    "§7Usage: §f.wp add <name> §7| §f.wp del <name> §7| §f.wp list §7| §f.wp clear"
            ));
        }
    }

    private Module findModuleByQuery(String query) {
        if (query == null || query.isBlank()) return null;
        Module exact = moduleManager.getById(query);
        if (exact != null) return exact;
        String q = query.toLowerCase(Locale.ROOT);
        for (Module m : moduleManager.getModules()) {
            if (m.getName().toLowerCase(Locale.ROOT).contains(q) || m.getId().toLowerCase(Locale.ROOT).contains(q)) {
                return m;
            }
        }
        return null;
    }

    public static int parseKeyName(String raw) {
        if (raw == null || raw.equalsIgnoreCase("none") || raw.equalsIgnoreCase("off")) {
            return GLFW.GLFW_KEY_UNKNOWN;
        }
        String u = raw.trim().toUpperCase(Locale.ROOT);
        if (u.length() == 1) {
            char ch = u.charAt(0);
            if (ch >= 'A' && ch <= 'Z') {
                return GLFW.GLFW_KEY_A + (ch - 'A');
            }
            if (ch >= '0' && ch <= '9') {
                return GLFW.GLFW_KEY_0 + (ch - '0');
            }
        }
        if (u.startsWith("F") && u.length() >= 2 && u.length() <= 3) {
            try {
                int fNum = Integer.parseInt(u.substring(1));
                if (fNum >= 1 && fNum <= 12) {
                    return GLFW.GLFW_KEY_F1 + (fNum - 1);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return switch (u) {
            case "RSHIFT" -> GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "LSHIFT", "SHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "LALT", "ALT" -> GLFW.GLFW_KEY_LEFT_ALT;
            case "RALT" -> GLFW.GLFW_KEY_RIGHT_ALT;
            case "LCTRL", "CTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "RCTRL" -> GLFW.GLFW_KEY_RIGHT_CONTROL;
            case "SPACE" -> GLFW.GLFW_KEY_SPACE;
            case "TAB" -> GLFW.GLFW_KEY_TAB;
            case "ENTER", "RETURN" -> GLFW.GLFW_KEY_ENTER;
            case "BACKSPACE", "BKSP" -> GLFW.GLFW_KEY_BACKSPACE;
            case "CAPS", "CAPSLOCK" -> GLFW.GLFW_KEY_CAPS_LOCK;
            case "INS", "INSERT" -> GLFW.GLFW_KEY_INSERT;
            case "DEL", "DELETE" -> GLFW.GLFW_KEY_DELETE;
            case "HOME" -> GLFW.GLFW_KEY_HOME;
            case "END" -> GLFW.GLFW_KEY_END;
            case "PGUP", "PAGEUP" -> GLFW.GLFW_KEY_PAGE_UP;
            case "PGDN", "PAGEDOWN" -> GLFW.GLFW_KEY_PAGE_DOWN;
            case "UP" -> GLFW.GLFW_KEY_UP;
            case "DOWN" -> GLFW.GLFW_KEY_DOWN;
            case "LEFT" -> GLFW.GLFW_KEY_LEFT;
            case "RIGHT" -> GLFW.GLFW_KEY_RIGHT;
            case "M1", "LMB" -> -100;
            case "M2", "RMB" -> -101;
            case "M3", "MMB" -> -102;
            case "M4" -> -103;
            case "M5" -> -104;
            default -> GLFW.GLFW_KEY_UNKNOWN;
        };
    }

    private static void sendLocalMsg(MinecraftClient mc, String msg) {
        if (mc.inGameHud != null && mc.inGameHud.getChatHud() != null) {
            mc.inGameHud.getChatHud().addMessage(Text.literal("§7[§bAether§7] " + msg));
        }
    }
}
