package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;

import java.awt.Desktop;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Enhances Minecraft F2 screenshots with crisp toast confirmation, camera shutter sound,
 * non-blocking Linux X11/Wayland clipboard copy, and optional screenshots folder open.
 */
public final class ScreenshotProModule extends Module {
    public final BooleanSetting autoCopyClipboard = addSetting(
            new BooleanSetting("auto_copy", "Копировать в буфер", true)
                    .<BooleanSetting>withEn("Copy to Clipboard")
                    .<BooleanSetting>withGroup("Буфер обмена", "Clipboard")
    );
    public final ModeSetting copyMode = addSetting(
            new ModeSetting("copy_mode", "Что копировать", "Изображение",
                    "Изображение", "Путь к файлу", "Имя файла")
                    .withEnOptions("PNG Image", "File Path", "File Name")
                    .<ModeSetting>withEn("Copy Mode")
                    .<ModeSetting>withGroup("Буфер обмена", "Clipboard")
                    .visibleIf(autoCopyClipboard::isEnabled)
    );
    public final BooleanSetting toastNotify = addSetting(
            new BooleanSetting("toast", "Уведомление о снимке", true)
                    .<BooleanSetting>withEn("Toast Notification")
                    .<BooleanSetting>withGroup("Оповещение", "Feedback")
    );
    public final BooleanSetting toastPreview = addSetting(
            new BooleanSetting("toast_preview", "Показывать размер файла", true)
                    .<BooleanSetting>withEn("Show File Size")
                    .<BooleanSetting>withGroup("Оповещение", "Feedback")
                    .visibleIf(toastNotify::isEnabled)
    );
    public final BooleanSetting shutterSound = addSetting(
            new BooleanSetting("shutter", "Звук затвора", true)
                    .<BooleanSetting>withEn("Shutter Sound")
                    .<BooleanSetting>withGroup("Оповещение", "Feedback")
    );
    public final BooleanSetting cleanCapture = addSetting(
            new BooleanSetting("clean", "Скрывать оверлей на кадр", false)
                    .<BooleanSetting>withEn("Hide Overlay on Capture")
                    .<BooleanSetting>withGroup("Захват", "Capture")
    );
    public final BooleanSetting autoOpenFolder = addSetting(
            new BooleanSetting("auto_open_folder", "Открывать папку снимков", false)
                    .<BooleanSetting>withEn("Auto Open Folder")
                    .<BooleanSetting>withGroup("Захват", "Capture")
    );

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
            if (toastPreview.isEnabled() && latest != null) {
                try {
                    long kb = Math.max(1L, Files.size(latest) / 1024L);
                    label = label + " (" + kb + " KB)";
                } catch (Throwable ignored) {
                }
            }
            boolean copied = false;
            if (autoCopyClipboard.isEnabled() && latest != null) {
                copied = copyToClipboard(latest, copyMode.getValue());
            }
            if (autoOpenFolder.isEnabled() && screenshotsDir != null && Files.isDirectory(screenshotsDir)) {
                openFolderQuietly(screenshotsDir);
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
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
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

    private static boolean copyToClipboard(Path pngPath, String mode) {
        if ("Имя файла".equals(mode)) {
            return setTextClipboard(pngPath.getFileName().toString());
        }
        if ("Путь к файлу".equals(mode)) {
            return setTextClipboard(pngPath.toAbsolutePath().toString());
        }

        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("linux")) {
            String wayland = System.getenv("WAYLAND_DISPLAY");
            boolean isWayland = wayland != null && !wayland.isBlank();
            try {
                ProcessBuilder pb = isWayland
                        ? new ProcessBuilder("wl-copy", "--type", "image/png")
                        : new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-i", pngPath.toString());
                if (isWayland) {
                    pb.redirectInput(pngPath.toFile());
                } else {
                    File devNull = new File("/dev/null");
                    if (devNull.exists()) {
                        pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
                    }
                }
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.redirectError(ProcessBuilder.Redirect.DISCARD);
                Process proc = pb.start();
                // On X11, xclip stays alive serving the selection; if it hasn't failed within 180ms,
                // it successfully owns the PNG clipboard and must NOT be overwritten with a text path.
                boolean exited = proc.waitFor(180, TimeUnit.MILLISECONDS);
                if (!exited || proc.exitValue() == 0) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return setTextClipboard(pngPath.toAbsolutePath().toString());
    }

    private static boolean setTextClipboard(String text) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.keyboard != null) {
                mc.execute(() -> mc.keyboard.setClipboard(text));
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void openFolderQuietly(Path dir) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("linux")) {
                new ProcessBuilder("xdg-open", dir.toAbsolutePath().toString())
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
                return;
            }
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir.toFile());
            }
        } catch (Throwable ignored) {
        }
    }
}
