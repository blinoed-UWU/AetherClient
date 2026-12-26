package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * UnHook Module ("Выгрузка клиента").
 * Cleanly detaches AetherClient, restores exact vanilla window title via mc.updateWindowTitle(),
 * optionally clears local logs across all platforms, and requests safe JVM hook revert.
 */
public final class UnHookModule extends Module {
    public final BooleanSetting cleanChat = addSetting(
            new BooleanSetting("clean_chat", "Очистить чат при выгрузке", true)
                    .<BooleanSetting>withEn("Clear Chat on Unload")
                    .<BooleanSetting>withGroup("Очистка", "Cleanup")
    );
    public final BooleanSetting wipeLogs = addSetting(
            new BooleanSetting("wipe_logs", "Удалить временные логи", true)
                    .<BooleanSetting>withEn("Wipe Temporary Logs")
                    .<BooleanSetting>withGroup("Очистка", "Cleanup")
    );
    public final BooleanSetting restoreTitle = addSetting(
            new BooleanSetting("restore_title", "Восстановить заголовок окна", true)
                    .<BooleanSetting>withEn("Restore Window Title")
                    .<BooleanSetting>withGroup("Очистка", "Cleanup")
    );

    public UnHookModule() {
        super("unhook", "Выгрузка (UnHook)", "Полностью выгружает клиент из запущенной игры и возвращает ванильное состояние", Category.CLIENT);
        setEn("UnHook (Unload)", "Cleanly unloads the client from the running game and restores vanilla state");
        setEnabled(false);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (enabled) {
            triggerUnhook();
            super.setEnabled(false);
        }
    }

    public void triggerUnhook() {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (cleanChat.isEnabled() && mc != null && mc.inGameHud != null) {
            try {
                mc.inGameHud.getChatHud().clear(false);
            } catch (Throwable ignored) {
            }
        }

        if (wipeLogs.isEnabled()) {
            try {
                Path logsDir = new ConfigManager().getRootDir().toPath().resolve("logs");
                if (Files.isDirectory(logsDir)) {
                    try (var stream = Files.list(logsDir)) {
                        stream.forEach(f -> {
                            try {
                                Files.deleteIfExists(f);
                            } catch (Throwable ignored) {
                            }
                        });
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (restoreTitle.isEnabled() && mc != null) {
            try {
                mc.execute(mc::updateWindowTitle);
            } catch (Throwable ignored) {
            }
        }

        AetherClientMain.requestUnload();
    }
}
