package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Legitimate hotkey chat macros (/hub, /spawn, /home, /p warp, or custom via .macro)
 * plus configurable end-of-match AutoGG powered by ChatReceiveHook.
 */
public final class AutoTextModule extends Module {
    private static final String[] MACRO_PRESETS = {
            "/hub", "/spawn", "/home", "/p warp", "/lobby", "/requeue", "Пользовательский"
    };
    private static final String[] MACRO_PRESETS_EN = {
            "/hub", "/spawn", "/home", "/p warp", "/lobby", "/requeue", "Custom"
    };

    public final BooleanSetting autoGg = addSetting(
            new BooleanSetting("autogg", "Авто-GG в конце матча", true)
                    .<BooleanSetting>withEn("AutoGG")
                    .<BooleanSetting>withGroup("AutoGG", "AutoGG")
                    .<BooleanSetting>withDesc("Автоматически пишет GG в чат при завершении мини-игры", "Automatically sends GG when a minigame match ends")
    );
    public final NumberSetting autoGgDelayMs = addSetting(
            new NumberSetting("autogg_delay_ms", "Задержка AutoGG (мс)", 600.0, 100.0, 3000.0, 100.0)
                    .<NumberSetting>withEn("AutoGG Delay (ms)")
                    .<NumberSetting>withGroup("AutoGG", "AutoGG")
                    .visibleIf(autoGg::isEnabled)
    );
    public final ModeSetting autoGgPhrase = addSetting(
            new ModeSetting("autogg_phrase", "Фраза AutoGG", "gg", "gg", "GG", "wp", "Good Game")
                    .<ModeSetting>withEn("AutoGG Phrase")
                    .<ModeSetting>withGroup("AutoGG", "AutoGG")
                    .visibleIf(autoGg::isEnabled)
    );
    public final NumberSetting autoGgCooldown = addSetting(
            new NumberSetting("autogg_cooldown", "Кулдаун AutoGG (с)", 10.0, 3.0, 60.0, 1.0)
                    .<NumberSetting>withEn("AutoGG Cooldown (s)")
                    .<NumberSetting>withGroup("AutoGG", "AutoGG")
                    .visibleIf(autoGg::isEnabled)
    );

    public final KeybindSetting macro1Key = addSetting(
            new KeybindSetting("macro1_key", "Макрос 1 — клавиша", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Macro 1 Key")
                    .<KeybindSetting>withGroup("Макросы", "Chat Macros")
    );
    public final ModeSetting macro1Cmd = addSetting(
            new ModeSetting("macro1_cmd", "Макрос 1 — команда", "/hub", MACRO_PRESETS)
                    .withEnOptions(MACRO_PRESETS_EN)
                    .<ModeSetting>withEn("Macro 1 Command")
                    .<ModeSetting>withGroup("Макросы", "Chat Macros")
                    .<ModeSetting>withDesc("Выберите команду или задайте свою через .macro set 1 <текст>", "Pick a preset command or set custom text via .macro set 1 <text>")
    );
    public final KeybindSetting macro2Key = addSetting(
            new KeybindSetting("macro2_key", "Макрос 2 — клавиша", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Macro 2 Key")
                    .<KeybindSetting>withGroup("Макросы", "Chat Macros")
    );
    public final ModeSetting macro2Cmd = addSetting(
            new ModeSetting("macro2_cmd", "Макрос 2 — команда", "/spawn", MACRO_PRESETS)
                    .withEnOptions(MACRO_PRESETS_EN)
                    .<ModeSetting>withEn("Macro 2 Command")
                    .<ModeSetting>withGroup("Макросы", "Chat Macros")
    );
    public final KeybindSetting macro3Key = addSetting(
            new KeybindSetting("macro3_key", "Макрос 3 — клавиша", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Macro 3 Key")
                    .<KeybindSetting>withGroup("Макросы", "Chat Macros")
    );
    public final ModeSetting macro3Cmd = addSetting(
            new ModeSetting("macro3_cmd", "Макрос 3 — команда", "/home", MACRO_PRESETS)
                    .withEnOptions(MACRO_PRESETS_EN)
                    .<ModeSetting>withEn("Macro 3 Command")
                    .<ModeSetting>withGroup("Макросы", "Chat Macros")
    );
    public final KeybindSetting macro4Key = addSetting(
            new KeybindSetting("macro4_key", "Макрос 4 — клавиша", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Macro 4 Key")
                    .<KeybindSetting>withGroup("Макросы", "Chat Macros")
    );
    public final ModeSetting macro4Cmd = addSetting(
            new ModeSetting("macro4_cmd", "Макрос 4 — команда", "/p warp", MACRO_PRESETS)
                    .withEnOptions(MACRO_PRESETS_EN)
                    .<ModeSetting>withEn("Macro 4 Command")
                    .<ModeSetting>withGroup("Макросы", "Chat Macros")
    );
    public final BooleanSetting confirmToast = addSetting(
            new BooleanSetting("confirm_toast", "Уведомление при отправке", true)
                    .<BooleanSetting>withEn("Confirmation Toast")
                    .<BooleanSetting>withGroup("Макросы", "Chat Macros")
    );

    private final String[] customMacros = {"", "", "", ""};
    private long lastAutoGgMs = 0L;
    private long lastMacroMs = 0L;

    public AutoTextModule() {
        super("auto_text", "Авто-текст и AutoGG", "Быстрые клавиши для команд чата (.macro set 1-4) и автоматический AutoGG в конце матча", Category.UTILITY);
        setEn("AutoText & AutoGG", "Hotkey chat macros (.macro set 1-4) and automatic end-of-match AutoGG");
    }

    public boolean setCustomMacro(int slot1To4, String text) {
        if (slot1To4 < 1 || slot1To4 > 4 || text == null || text.isBlank()) return false;
        customMacros[slot1To4 - 1] = text.trim();
        getMacroSetting(slot1To4).setValue("Пользовательский");
        return true;
    }

    public String getMacroText(int slot1To4) {
        if (slot1To4 < 1 || slot1To4 > 4) return "";
        String modeVal = getMacroSetting(slot1To4).getValue();
        if ("Пользовательский".equals(modeVal)) {
            return customMacros[slot1To4 - 1];
        }
        return modeVal;
    }

    public Map<Integer, String> getCustomMacros() {
        Map<Integer, String> map = new HashMap<>();
        for (int i = 0; i < customMacros.length; i++) {
            if (customMacros[i] != null && !customMacros[i].isBlank()) {
                map.put(i + 1, customMacros[i]);
            }
        }
        return Collections.unmodifiableMap(map);
    }

    public void loadCustomMacros(Map<Integer, String> loaded) {
        for (int i = 0; i < customMacros.length; i++) {
            customMacros[i] = "";
        }
        if (loaded == null) return;
        for (Map.Entry<Integer, String> e : loaded.entrySet()) {
            int idx = e.getKey() - 1;
            if (idx >= 0 && idx < customMacros.length && e.getValue() != null) {
                customMacros[idx] = e.getValue().trim();
            }
        }
    }

    private ModeSetting getMacroSetting(int slot1To4) {
        return switch (slot1To4) {
            case 1 -> macro1Cmd;
            case 2 -> macro2Cmd;
            case 3 -> macro3Cmd;
            default -> macro4Cmd;
        };
    }

    public boolean onKey(MinecraftClient mc, int key, int action) {
        if (!isEnabled() || action != GLFW.GLFW_PRESS || mc == null || mc.currentScreen != null) {
            return false;
        }
        if (key == GLFW.GLFW_KEY_UNKNOWN) return false;
        int matchedSlot = -1;
        if (matchesKey(macro1Key, key)) matchedSlot = 1;
        else if (matchesKey(macro2Key, key)) matchedSlot = 2;
        else if (matchesKey(macro3Key, key)) matchedSlot = 3;
        else if (matchesKey(macro4Key, key)) matchedSlot = 4;

        if (matchedSlot == -1) return false;
        long now = System.currentTimeMillis();
        if (now - lastMacroMs < 400L) return true;
        String text = getMacroText(matchedSlot);
        if (text == null || text.isBlank()) return false;

        lastMacroMs = now;
        dispatchChatOrCommand(mc, text);
        if (confirmToast.isEnabled()) {
            ToastManager.get().push(I18n.tr("Макрос #" + matchedSlot, "Macro #" + matchedSlot), text, 0xFF38BDF8, 2.0f);
        }
        return true;
    }

    private static boolean matchesKey(KeybindSetting setting, int key) {
        Integer v = setting.getValue();
        return v != null && v != GLFW.GLFW_KEY_UNKNOWN && v == key;
    }

    public void onIncomingChat(MinecraftClient mc, String rawMessage) {
        if (!isEnabled() || !autoGg.isEnabled() || mc == null || rawMessage == null || rawMessage.isBlank()) {
            return;
        }
        String trimmed = rawMessage.trim();
        // Avoid triggering on regular player chat messages
        if (trimmed.startsWith("<") || trimmed.contains(": ")) return;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        boolean matchEnd = lower.contains("victory!")
                || lower.contains("game over")
                || lower.contains("1st killer")
                || lower.contains("won the game")
                || lower.contains("reward summary")
                || lower.contains("победа!")
                || lower.contains("игра окончена")
                || lower.contains("матч окончен");
        if (!matchEnd) return;

        long now = System.currentTimeMillis();
        long cdMs = Math.round(autoGgCooldown.getValue() * 1000.0);
        if (now - lastAutoGgMs < cdMs) return;
        lastAutoGgMs = now;

        long delay = Math.round(autoGgDelayMs.getValue());
        String phrase = autoGgPhrase.getValue();
        Thread t = new Thread(() -> {
            if (delay > 0L) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            mc.execute(() -> {
                if (isEnabled() && autoGg.isEnabled()) {
                    dispatchChatOrCommand(mc, phrase);
                }
            });
        }, "Aether-AutoGG");
        t.setDaemon(true);
        t.start();
    }

    private static void dispatchChatOrCommand(MinecraftClient mc, String text) {
        if (mc == null || mc.player == null || mc.getNetworkHandler() == null) return;
        String clean = text.trim();
        if (clean.isEmpty()) return;
        if (clean.startsWith("/")) {
            mc.getNetworkHandler().sendChatCommand(clean.substring(1));
        } else {
            mc.getNetworkHandler().sendChatMessage(clean);
        }
    }
}
