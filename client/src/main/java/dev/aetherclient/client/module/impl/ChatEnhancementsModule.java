package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Chat quality-of-life enhancements: mention alerts, anti-spam duplicate tracking,
 * timestamp metadata, Liquid Glass chat background toggle, and streamer name-masking awareness.
 */
public final class ChatEnhancementsModule extends Module {
    public record ChatRecord(String timestampPrefix, String rawText, int repeatCount) {}

    public final BooleanSetting timestamps = addSetting(
            new BooleanSetting("timestamps", "Отметки времени", true)
                    .<BooleanSetting>withEn("Timestamps")
                    .<BooleanSetting>withGroup("Форматирование", "Formatting")
    );
    public final ModeSetting timeFormat = addSetting(
            new ModeSetting("time_fmt", "Формат времени", "HH:mm", "HH:mm", "HH:mm:ss")
                    .<ModeSetting>withEn("Time Format")
                    .<ModeSetting>withGroup("Форматирование", "Formatting")
                    .visibleIf(timestamps::isEnabled)
    );
    public final ColorSetting timestampColor = addSetting(
            new ColorSetting("ts_color", "Цвет времени", 0xFF94A3B8)
                    .<ColorSetting>withEn("Timestamp Color")
                    .<ColorSetting>withGroup("Форматирование", "Formatting")
                    .visibleIf(timestamps::isEnabled)
    );
    public final BooleanSetting antiSpam = addSetting(
            new BooleanSetting("anti_spam", "Защита от дубликатов", true)
                    .<BooleanSetting>withEn("Duplicate Guard")
                    .<BooleanSetting>withGroup("Фильтры и сигналы", "Filters & Alerts")
                    .<BooleanSetting>withDesc("Сворачивает повторяющиеся сообщения и считает повторы", "Tracks consecutive duplicate messages with a repeat counter")
    );
    public final BooleanSetting mentionPing = addSetting(
            new BooleanSetting("mention_ping", "Звук при упоминании ника", true)
                    .<BooleanSetting>withEn("Mention Alert")
                    .<BooleanSetting>withGroup("Фильтры и сигналы", "Filters & Alerts")
    );
    public final BooleanSetting glassChatBg = addSetting(
            new BooleanSetting("glass_chat_bg", "Стеклянный фон чата", false)
                    .<BooleanSetting>withEn("Glass Chat Background")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting copyOnClick = addSetting(
            new BooleanSetting("copy_on_click", "Копировать сообщение кликом", true)
                    .<BooleanSetting>withEn("Copy Message on Click")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting chatHeightScale = addSetting(
            new NumberSetting("chat_height_scale", "Масштаб высоты чата", 1.0, 0.6, 1.5, 0.05)
                    .<NumberSetting>withEn("Chat Height Scale")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );

    private static final DateTimeFormatter FMT_SHORT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FMT_FULL = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_TRACKED_ENTRIES = 64;

    private final Deque<ChatRecord> recentRecords = new ArrayDeque<>();
    private String lastMessage = "";
    private int repeatCount = 1;
    private long lastMentionToastMs = 0L;

    public ChatEnhancementsModule() {
        super("chat_enhancements", "Улучшение чата", "Уведомления при упоминании ника, анти-спам отслеживание, стеклянный фон и метки времени чата", Category.HUD);
        setEn("Chat Plus", "Chat mention alerts, duplicate spam tracking, glass background, and customizable timestamps");
    }

    public String currentTimestampPrefix() {
        DateTimeFormatter fmt = "HH:mm:ss".equals(timeFormat.getValue()) ? FMT_FULL : FMT_SHORT;
        return "[" + LocalTime.now().format(fmt) + "] ";
    }

    public String getLastMessage() {
        return lastMessage;
    }

    public int getRepeatCount() {
        return repeatCount;
    }

    public synchronized List<ChatRecord> getRecentRecords() {
        return new ArrayList<>(recentRecords);
    }

    public String formatWithMetadata(String rawText) {
        if (rawText == null) return "";
        String prefix = timestamps.isEnabled() ? currentTimestampPrefix() : "";
        String suffix = (antiSpam.isEnabled() && repeatCount > 1 && rawText.trim().equals(lastMessage))
                ? " [x" + repeatCount + "]"
                : "";
        return prefix + rawText + suffix;
    }

    @Override
    protected void onDisable() {
        synchronized (this) {
            recentRecords.clear();
        }
        lastMessage = "";
        repeatCount = 1;
    }

    public void onIncomingChat(MinecraftClient mc, String rawText, NameProtectModule nameProtect) {
        if (!isEnabled() || rawText == null || rawText.isBlank()) return;
        String trimmed = rawText.trim();
        String tsPrefix = timestamps.isEnabled() ? currentTimestampPrefix() : "";

        synchronized (this) {
            if (antiSpam.isEnabled() && trimmed.equals(lastMessage)) {
                repeatCount++;
                if (!recentRecords.isEmpty()) {
                    recentRecords.removeLast();
                }
                recentRecords.addLast(new ChatRecord(tsPrefix, trimmed, repeatCount));
            } else {
                lastMessage = trimmed;
                repeatCount = 1;
                recentRecords.addLast(new ChatRecord(tsPrefix, trimmed, 1));
                while (recentRecords.size() > MAX_TRACKED_ENTRIES) {
                    recentRecords.removeFirst();
                }
            }
        }

        if (mentionPing.isEnabled() && mc != null && mc.player != null) {
            String myName = mc.player.getName().getString();
            if (myName != null && myName.length() >= 3) {
                String lower = trimmed.toLowerCase(Locale.ROOT);
                String target = myName.toLowerCase(Locale.ROOT);
                if (lower.contains(target) && !lower.startsWith("<" + target + ">")) {
                    long now = System.currentTimeMillis();
                    if (now - lastMentionToastMs > 2500L) {
                        lastMentionToastMs = now;
                        SoundEngine.get().playClick(mc, true, 0.55f);
                        String preview = (nameProtect != null && nameProtect.isEnabled() && nameProtect.maskInChat.isEnabled())
                                ? nameProtect.filterText(trimmed, myName)
                                : trimmed;
                        if (timestamps.isEnabled()) {
                            preview = tsPrefix + preview;
                        }
                        if (preview.length() > 54) {
                            preview = preview.substring(0, 54) + "...";
                        }
                        ToastManager.get().push(I18n.tr("Упоминание в чате", "Chat Mention"), preview, timestampColor.getValue());
                    }
                }
            }
        }
    }
}
