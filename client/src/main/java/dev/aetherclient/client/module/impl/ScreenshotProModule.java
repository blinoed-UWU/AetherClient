package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;

/**
 * Enhances Minecraft F2 screenshots with crisp toast confirmation, camera shutter sound,
 * and automatic clipboard copy of the newest PNG image or path.
 */
public final class ScreenshotProModule extends Module {
    public final BooleanSetting autoCopyClipboard = addSetting(new BooleanSetting("auto_copy", "Копировать в буфер", true).withEn("Copy to Clipboard"));
    public final BooleanSetting toastNotify = addSetting(new BooleanSetting("toast", "Уведомление о снимке", true).withEn("Toast Notification"));
    public final BooleanSetting shutterSound = addSetting(new BooleanSetting("shutter", "Звук затвора", true).withEn("Shutter Sound"));
    public final BooleanSetting cleanCapture = addSetting(new BooleanSetting("clean", "Скрывать оверлей на кадр", false).withEn("Hide Overlay on Capture"));

    private long suppressOverlayUntilMs = 0L;

    public ScreenshotProModule() {
        super("screenshot_pro", "Скриншоты+", "Уведомление, звук затвора и копирование снимка F2 в буфер обмена", Category.CLIENT);
        setEn("Screenshot+", "F2 screenshot toast confirmation, shutter audio, and clipboard helper");
    }

    public boolean shouldSuppressOverlayNow() {
        return isEnabled() && cleanCapture.isEnabled() && System.currentTimeMillis() < suppressOverlayUntilMs;
    }

    public void onScreenshotKeyPressed(MinecraftClient mc) {
        if (!isEnabled() || mc == null) return;
        if (cleanCapture.isEnabled()) {
            suppressOverlayUntilMs = System.currentTimeMillis() + 180L;
        }
        if (shutterSound.isEnabled()) {
            SoundEngine.get().playClick(mc, true, 0.55f);
        }
        Path screenshotsDir = mc.runDirectory != null ? mc.runDirectory.toPath().resolve("screenshots") : null;
        CompletableFuture.runAsync(() -> {
            try {
                Thread.sleep(320L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return;
            }
            Path latest = findLatestScreenshot(screenshotsDir);
            String label = latest != null ? latest.getFileName().toString() : "screenshot.png";
            boolean copied = false;
            if (autoCopyClipboard.isEnabled() && latest != null) {
                copied = copyImageOrPathToClipboard(latest);
            }
            if (toastNotify.isEnabled()) {
                String msg = copied
                        ? I18n.tr("Скопировано: ", "Copied: ") + label
                        : I18n.tr("Сохранено: ", "Saved: ") + label;
                ToastManager.get().push(I18n.tr("Скриншот", "Screenshot"), msg, 0xFF38BDF8);
            }
        });
    }

    private static Path findLatestScreenshot(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return null;
        try (var stream = Files.list(dir)) {
            return stream
                    .filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
                    .max(Comparator.comparingLong(p -> {
                        try {
                            return Files.getLastModifiedTime(p).toMillis();
                        } catch (Exception ignored) {
                            return 0L;
                        }
                    }))
                    .orElse(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean copyImageOrPathToClipboard(Path pngPath) {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("linux")) {
            try {
                String wayland = System.getenv("WAYLAND_DISPLAY");
                ProcessBuilder pb = (wayland != null && !wayland.isBlank())
                        ? new ProcessBuilder("wl-copy", "--type", "image/png")
                        : new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-i", pngPath.toString());
                if (wayland != null && !wayland.isBlank()) {
                    pb.redirectInput(pngPath.toFile());
                }
                Process proc = pb.start();
                if (proc.waitFor(2, java.util.concurrent.TimeUnit.SECONDS) && proc.exitValue() == 0) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.keyboard != null) {
                mc.execute(() -> mc.keyboard.setClipboard(pngPath.toAbsolutePath().toString()));
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
}
