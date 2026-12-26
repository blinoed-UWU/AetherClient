package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;

import java.util.Locale;

/**
 * Automatically accepts incoming teleport requests via ChatHud.addMessage hook
 * (immune to 100-message chat cap) with strict word-boundary friend matching.
 */
public final class AutoTpAcceptModule extends Module {
    public final BooleanSetting onlyFriends = addSetting(
            new BooleanSetting("only_friends", "Только от друзей", true)
                    .<BooleanSetting>withEn("Only Friends")
                    .<BooleanSetting>withGroup("Фильтры", "Filters")
                    .<BooleanSetting>withDesc("Принимает запросы только от игроков из списка друзей", "Accepts teleport requests strictly from players on your Friends list")
    );
    public final NumberSetting delayMs = addSetting(
            new NumberSetting("delay", "Задержка принятия (мс)", 500.0, 0.0, 3000.0, 100.0)
                    .<NumberSetting>withEn("Accept Delay")
                    .<NumberSetting>withGroup("Поведение", "Behavior")
    );
    public final ModeSetting command = addSetting(
            new ModeSetting("command", "Команда", "/tpaccept", "/tpaccept", "/tpyes", "/call accept")
                    .<ModeSetting>withEn("Command")
                    .<ModeSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting notify = addSetting(
            new BooleanSetting("notify", "Уведомление в тост", true)
                    .<BooleanSetting>withEn("Show Toast")
                    .<BooleanSetting>withGroup("Оповещение", "Feedback")
    );
    public final BooleanSetting playSound = addSetting(
            new BooleanSetting("sound", "Звуковой эффект", true)
                    .<BooleanSetting>withEn("Play Sound")
                    .<BooleanSetting>withGroup("Оповещение", "Feedback")
    );

    private String lastAcceptedMsg = "";
    private long lastAcceptTime = 0L;

    public AutoTpAcceptModule() {
        super("auto_tp_accept", "Авто-телепорт (TpAccept)", "Автоматически принимает запросы на телепортацию от друзей с настраиваемой задержкой", Category.UTILITY);
        setEn("Auto TpAccept", "Automatically accepts teleport requests from friends with configurable delay");
    }

    public void onChatMessage(String rawMessage) {
        if (!isEnabled() || rawMessage == null || rawMessage.isEmpty()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.getNetworkHandler() == null) return;

        String lower = rawMessage.toLowerCase(Locale.ROOT);
        boolean isTpRequest = lower.contains("телепортироваться")
                || lower.contains("телепортаци")
                || lower.contains("teleport request")
                || lower.contains("has requested to teleport")
                || lower.contains("/tpaccept")
                || lower.contains("/tpyes");

        if (!isTpRequest) return;

        long now = System.currentTimeMillis();
        if (rawMessage.equals(lastAcceptedMsg) && (now - lastAcceptTime) < 2000L) {
            return;
        }

        if (onlyFriends.isEnabled()) {
            boolean isFromFriend = false;
            FriendsManager fm = FriendsManager.get();
            if (fm != null) {
                for (String friend : fm.getFriends()) {
                    if (friend != null && !friend.isBlank() && containsWholeWord(lower, friend.toLowerCase(Locale.ROOT))) {
                        isFromFriend = true;
                        break;
                    }
                }
            }
            if (!isFromFriend) return;
        }

        lastAcceptedMsg = rawMessage;
        lastAcceptTime = now;

        long delay = (long) delayMs.asFloat();
        String cmd = command.getValue();

        Thread t = new Thread(() -> {
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            mc.execute(() -> {
                if (!isEnabled()) return;
                if (mc.player != null && mc.getNetworkHandler() != null) {
                    String cleanCmd = cmd.startsWith("/") ? cmd.substring(1) : cmd;
                    mc.getNetworkHandler().sendChatCommand(cleanCmd);

                    if (playSound.isEnabled()) {
                        SoundEngine.get().playClick(mc, true, 0.8f);
                    }
                    if (notify.isEnabled()) {
                        ToastManager.get().push("TpAccept",
                                I18n.tr("Запрос принят (", "Accepted (") + cmd + ")", 0xFF10B981);
                    }
                }
            });
        }, "Aether-AutoTpAccept");
        t.setDaemon(true);
        t.start();
    }

    private static boolean containsWholeWord(String haystack, String needle) {
        int idx = haystack.indexOf(needle);
        while (idx >= 0) {
            boolean leftOk = idx == 0 || !isNameChar(haystack.charAt(idx - 1));
            int end = idx + needle.length();
            boolean rightOk = end >= haystack.length() || !isNameChar(haystack.charAt(end));
            if (leftOk && rightOk) return true;
            idx = haystack.indexOf(needle, idx + 1);
        }
        return false;
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
