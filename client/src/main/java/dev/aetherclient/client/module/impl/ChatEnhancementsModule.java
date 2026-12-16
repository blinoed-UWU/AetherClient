package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Chat quality-of-life enhancements: mention alerts, anti-spam duplicate tracking,
 * timestamp metadata, and streamer name-masking awareness.
 */
public final class ChatEnhancementsModule extends Module {
    public final BooleanSetting timestamps = addSetting(new BooleanSetting("timestamps", "Отметки времени", true).withEn("Timestamps"));
    public final ModeSetting timeFormat = addSetting(
            new ModeSetting("time_fmt", "Формат времени", "HH:mm", "HH:mm", "HH:mm:ss")
                    .<ModeSetting>withEn("Time Format").visibleIf(timestamps::isEnabled)
    );
    public final BooleanSetting antiSpam = addSetting(new BooleanSetting("anti_spam", "Защита от дубликатов", true).withEn("Duplicate Guard"));
    public final BooleanSetting mentionPing = addSetting(new BooleanSetting("mention_ping", "Звук при упоминании ника", true).withEn("Mention Alert"));
    public final ColorSetting timestampColor = addSetting(new ColorSetting("ts_color", "Цвет времени", 0xFF94A3B8).withEn("Timestamp Color"));

    private static final DateTimeFormatter FMT_SHORT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FMT_FULL = DateTimeFormatter.ofPattern("HH:mm:ss");

    private String lastMessage = "";
    private int repeatCount = 1;
    private long lastMentionToastMs = 0L;

    public ChatEnhancementsModule() {
        super("chat_enhancements", "Улучшение чата", "Уведомления при упоминании ника, анти-спам отслеживание и метки времени чата", Category.HUD);
        setEn("Chat Plus", "Chat mention alerts, duplicate spam tracking, and customizable timestamps");
    }

    public String currentTimestampPrefix() {
        DateTimeFormatter fmt = "HH:mm:ss".equals(timeFormat.getValue()) ? FMT_FULL : FMT_SHORT;
        return "[" + LocalTime.now().format(fmt) + "] ";
    }

    public int getRepeatCount() {
        return repeatCount;
    }

    public void onIncomingChat(MinecraftClient mc, String rawText, NameProtectModule nameProtect) {
        if (!isEnabled() || rawText == null || rawText.isBlank()) return;
        String trimmed = rawText.trim();
        if (antiSpam.isEnabled()) {
            if (trimmed.equals(lastMessage)) {
                repeatCount++;
            } else {
                lastMessage = trimmed;
                repeatCount = 1;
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
                                ? nameProtect.mask(trimmed)
                                : trimmed;
                        if (preview.length() > 48) {
                            preview = preview.substring(0, 48) + "...";
                        }
                        ToastManager.get().push(I18n.tr("Упоминание в чате", "Chat Mention"), preview, timestampColor.getValue());
                    }
                }
            }
        }
    }
}
