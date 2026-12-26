package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Live system Now Playing HUD widget backed by a zero-render-thread-I/O background daemon poller
 * (Linux MPRIS {@code playerctl}, macOS {@code osascript}, Windows PowerShell SMTC).
 * Renders a Liquid Glass pill with animated equalizer bars, smooth marquee scrolling, and progress bar.
 */
public final class MediaPlayerHud extends HudElement {
    private enum HostOs {
        LINUX,
        MAC,
        WINDOWS,
        OTHER
    }

    private record MediaSnapshot(
            boolean hasTrack,
            boolean playing,
            String title,
            String artist,
            long positionMs,
            long durationMs,
            long sampledAtMs
    ) {
        static final MediaSnapshot EMPTY = new MediaSnapshot(false, false, "", "", 0L, 0L, 0L);
    }

    private static final HostOs HOST_OS = detectOs();
    private static final String WIN_PS_SCRIPT =
            "$ErrorActionPreference='SilentlyContinue';"
                    + "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]|Out-Null;"
                    + "$m=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync().GetAwaiter().GetResult();"
                    + "$s=$m.GetCurrentSession();if(!$s){exit 0};"
                    + "$i=$s.GetPlaybackInfo().PlaybackStatus;"
                    + "$p=$s.TryGetMediaPropertiesAsync().GetAwaiter().GetResult();"
                    + "$t=$s.GetTimelineProperties();"
                    + "Write-Output \"$i`t$($p.Title)`t$($p.Artist)`t$([long]$t.Position.TotalMilliseconds)`t$([long]$t.EndTime.TotalMilliseconds)\"";
    private static final String MAC_OSA_SCRIPT =
            "if application \"Spotify\" is running then\n"
                    + "  tell application \"Spotify\"\n"
                    + "    set st to player state as string\n"
                    + "    if st is \"playing\" or st is \"paused\" then\n"
                    + "      return st & \"\t\" & (name of current track) & \"\t\" & (artist of current track) & \"\t\" & ((round (player position * 1000)) as string) & \"\t\" & ((duration of current track) as string)\n"
                    + "    end if\n"
                    + "  end tell\n"
                    + "end if\n"
                    + "if application \"Music\" is running then\n"
                    + "  tell application \"Music\"\n"
                    + "    set st to player state as string\n"
                    + "    if st is \"playing\" or st is \"paused\" then\n"
                    + "      return st & \"\t\" & (name of current track) & \"\t\" & (artist of current track) & \"\t\" & ((round (player position * 1000)) as string) & \"\t\" & ((round ((duration of current track) * 1000)) as string)\n"
                    + "    end if\n"
                    + "  end tell\n"
                    + "end if\n"
                    + "return \"\"";

    private final HudModule hudModule;
    private volatile ScheduledExecutorService poller;
    private volatile boolean isShutdown = false;
    private volatile MediaSnapshot liveSnapshot = MediaSnapshot.EMPTY;
    private volatile long binaryRetryAfterMs = 0L;

    // Render-thread animation & fade-out state
    private MediaSnapshot cachedDisplay = MediaSnapshot.EMPTY;
    private float eqTimeSec = 0f;
    private float marqueeTimeSec = 0f;
    private String lastMarqueeKey = "";
    private float smoothProgress = 0f;

    public MediaPlayerHud(HudModule hudModule) {
        super("media_player", "Медиа-плеер", 0.988f, 0.250f);
        setTitleEn("Media Player");
        this.hudModule = hudModule;
        this.width = 186f;
        this.height = 42f;
    }

    private void ensurePollerStarted() {
        if (isShutdown || poller != null || !shouldPollNow()) {
            return;
        }
        synchronized (this) {
            if (isShutdown || poller != null) {
                return;
            }
            ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "Aether-MediaPoller");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            });
            exec.scheduleWithFixedDelay(this::pollSystemMediaSafe, 100L, 1500L, TimeUnit.MILLISECONDS);
            this.poller = exec;
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        ensurePollerStarted();
    }

    private static HostOs detectOs() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("linux")) return HostOs.LINUX;
        if (os.contains("mac") || os.contains("darwin")) return HostOs.MAC;
        if (os.contains("win")) return HostOs.WINDOWS;
        return HostOs.OTHER;
    }

    private boolean shouldPollNow() {
        if (isShutdown || !hudModule.isEnabled()) {
            return false;
        }
        return hudModule.showMediaPlayer.isEnabled()
                || (hudModule.dynamicIsland.isEnabled() && hudModule.islandShowMedia.isEnabled());
    }

    private void pollSystemMediaSafe() {
        if (!shouldPollNow()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < binaryRetryAfterMs) {
            return;
        }
        String[] cmd = switch (HOST_OS) {
            case LINUX -> new String[]{
                    "playerctl", "metadata", "--format",
                    "{{status}}\t{{title}}\t{{artist}}\t{{position}}\t{{mpris:length}}"
            };
            case MAC -> new String[]{"osascript", "-e", MAC_OSA_SCRIPT};
            case WINDOWS -> new String[]{
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-Command", WIN_PS_SCRIPT
            };
            default -> null;
        };
        if (cmd == null) {
            return;
        }

        Process proc = null;
        try {
            proc = new ProcessBuilder(cmd)
                    .redirectErrorStream(false)
                    .start();
            proc.getOutputStream().close();
            boolean finished = proc.waitFor(1000L, TimeUnit.MILLISECONDS);
            if (!finished) {
                proc.destroyForcibly();
                return;
            }
            if (proc.exitValue() != 0) {
                liveSnapshot = MediaSnapshot.EMPTY;
                return;
            }
            String line;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                line = reader.readLine();
            }
            if (line == null || line.isBlank()) {
                liveSnapshot = MediaSnapshot.EMPTY;
                return;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length < 2) {
                liveSnapshot = MediaSnapshot.EMPTY;
                return;
            }
            String statusRaw = parts[0].trim().toLowerCase(Locale.ROOT);
            boolean playing = statusRaw.contains("playing");
            boolean paused = statusRaw.contains("paused");
            String title = parts[1].trim();
            String artist = parts.length >= 3 ? parts[2].trim() : "";
            if (title.isEmpty() && (!playing && !paused)) {
                liveSnapshot = MediaSnapshot.EMPTY;
                return;
            }
            long rawPos = parts.length >= 4 ? parseLongSafe(parts[3]) : 0L;
            long rawDur = parts.length >= 5 ? parseLongSafe(parts[4]) : 0L;
            long posMs = HOST_OS == HostOs.LINUX ? (rawPos / 1000L) : rawPos;
            long durMs = HOST_OS == HostOs.LINUX ? (rawDur / 1000L) : rawDur;
            liveSnapshot = new MediaSnapshot(
                    !title.isEmpty(),
                    playing && !title.isEmpty(),
                    title,
                    artist,
                    Math.max(0L, posMs),
                    Math.max(0L, durMs),
                    System.currentTimeMillis()
            );
        } catch (java.io.IOException missingBin) {
            // Host binary (e.g. playerctl) is absent; back off for 25s to avoid process fork overhead
            binaryRetryAfterMs = System.currentTimeMillis() + 25_000L;
            liveSnapshot = MediaSnapshot.EMPTY;
        } catch (Throwable ignored) {
            liveSnapshot = MediaSnapshot.EMPTY;
        } finally {
            if (proc != null && proc.isAlive()) {
                proc.destroyForcibly();
            }
        }
    }

    private static long parseLongSafe(String raw) {
        if (raw == null || raw.isBlank()) return 0L;
        try {
            int dot = raw.indexOf('.');
            String clean = dot >= 0 ? raw.substring(0, dot).trim() : raw.trim();
            return Long.parseLong(clean);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public boolean isPlaying() {
        ensurePollerStarted();
        return liveSnapshot.playing();
    }

    public String getTrackTitle() {
        return liveSnapshot.title();
    }

    public String getTrackArtist() {
        return liveSnapshot.artist();
    }

    public float getProgress01() {
        return computeInterpolatedProgress(liveSnapshot);
    }

    private static float computeInterpolatedProgress(MediaSnapshot snap) {
        if (snap == null || snap.durationMs() <= 0L) {
            return 0f;
        }
        long pos = snap.positionMs();
        if (snap.playing() && snap.sampledAtMs() > 0L) {
            long elapsed = Math.max(0L, System.currentTimeMillis() - snap.sampledAtMs());
            pos = Math.min(snap.durationMs(), pos + elapsed);
        }
        return Math.max(0f, Math.min(1f, pos / (float) snap.durationMs()));
    }

    public void shutdown() {
        isShutdown = true;
        ScheduledExecutorService exec = poller;
        if (exec != null) {
            try {
                exec.shutdownNow();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.showMediaPlayer.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.showMediaPlayer.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleMediaPlayer;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        ensurePollerStarted();
        MediaSnapshot snap = liveSnapshot;
        if (!snap.hasTrack()) {
            return false;
        }
        return !hudModule.mediaHideWhenPaused.isEnabled() || snap.playing();
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        ensurePollerStarted();
        this.elementScale = hudModule.scaleMediaPlayer.asFloat();
        this.width = 186f;
        this.height = hudModule.mediaShowProgress.isEnabled() ? 42f : 35f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        this.width = 186f;
        boolean showProgress = hudModule.mediaShowProgress.isEnabled();
        boolean showEq = hudModule.mediaShowEqualizer.isEnabled();
        this.height = showProgress ? 42f : 35f;

        MediaSnapshot snap = liveSnapshot;
        boolean liveVisible = snap.hasTrack() && (!hudModule.mediaHideWhenPaused.isEnabled() || snap.playing());
        MediaSnapshot display;
        if (liveVisible) {
            display = snap;
            cachedDisplay = snap;
        } else if (editMode) {
            display = snap.hasTrack()
                    ? snap
                    : new MediaSnapshot(true, true, "Midnight Echo", "Aether Synth", 78_000L, 195_000L, 0L);
        } else if (cachedDisplay.hasTrack() && enterAnim > 0.002f) {
            display = cachedDisplay;
            if (enterAnim <= 0.01f) {
                cachedDisplay = MediaSnapshot.EMPTY;
            }
        } else {
            cachedDisplay = MediaSnapshot.EMPTY;
            return;
        }

        eqTimeSec += dt;
        String trackKey = display.title() + "|" + display.artist();
        if (!trackKey.equals(lastMarqueeKey)) {
            lastMarqueeKey = trackKey;
            marqueeTimeSec = 0f;
        } else {
            marqueeTimeSec += dt;
        }

        float targetProg = computeInterpolatedProgress(display);
        smoothProgress += (targetProg - smoothProgress) * Math.min(1f, dt * 10f);

        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 10f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        // Left album/EQ badge
        float badgeSize = 23f;
        float badgeX = x + 7f;
        float badgeY = y + 6f;
        Render2D.drawRoundedGradient(vg, badgeX, badgeY, badgeSize, badgeSize, 6.5f,
                AetherPalette.withAlpha(palette.primary, 48),
                AetherPalette.withAlpha(palette.tertiary, 36), true);
        Render2D.drawRoundedOutline(vg, badgeX, badgeY, badgeSize, badgeSize, 6.5f, 0.8f,
                AetherPalette.withAlpha(palette.primary, 115));

        if (showEq) {
            Render2D.drawEqualizerBars(vg, badgeX + 4.5f, badgeY + 5.5f, badgeSize - 9f, badgeSize - 11f,
                    4, eqTimeSec, display.playing(), palette.primary, palette.tertiary);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.MUSIC, badgeX + badgeSize * 0.5f, badgeY + badgeSize * 0.5f,
                    12.5f, palette.primary);
        }

        float textX = badgeX + badgeSize + 7.5f;
        float maxTextW = width - (textX - x) - 9f;

        // Title with smooth marquee scrolling when wider than container
        String title = display.title().isEmpty() ? I18n.tr("Нет трека", "No Track") : display.title();
        drawMarqueeText(vg, title, true, textX, y + 12.5f, maxTextW, 9.8f, palette.onSurface, marqueeTimeSec);

        // Artist / Paused subtitle
        String sub = display.artist().isEmpty()
                ? (display.playing() ? I18n.tr("Воспроизведение", "Now Playing") : I18n.tr("Пауза", "Paused"))
                : (display.playing() ? display.artist() : display.artist() + " · " + I18n.tr("Пауза", "Paused"));
        drawMarqueeText(vg, sub, false, textX, y + 23.5f, maxTextW, 8.4f, palette.onSurfaceVariant, marqueeTimeSec * 0.85f);

        if (showProgress) {
            float barX = x + 8f;
            float barY = y + height - 6.5f;
            float barW = width - 16f;
            Render2D.drawRoundedRect(vg, barX, barY, barW, 2.4f, 1.2f, AetherPalette.withAlpha(palette.onSurface, 26));
            float fillRatio = display.durationMs() > 0L ? smoothProgress : (display.playing() ? 0.35f : 0f);
            if (fillRatio > 0.005f) {
                Render2D.drawRoundedGradient(vg, barX, barY, Math.max(2.4f, barW * fillRatio), 2.4f, 1.2f,
                        palette.primary, palette.tertiary, false);
            }
        }
    }

    private static void drawMarqueeText(
            long vg, String text, boolean bold,
            float x, float y, float maxW, float fontSize, int color, float timeSec
    ) {
        float measured = bold ? Render2D.measureTextBold(vg, text, fontSize) : Render2D.measureText(vg, text, fontSize);
        Render2D.pushScissor(vg, x, y - fontSize * 0.7f, maxW, fontSize * 1.45f);
        float drawX = x;
        if (measured > maxW + 2f) {
            float overflow = measured - maxW + 10f;
            float travelDuration = Math.max(2.0f, overflow / 24f);
            float hold = 1.1f;
            float cycle = (travelDuration + hold) * 2f;
            float t = timeSec % cycle;
            float offset;
            if (t < hold) {
                offset = 0f;
            } else if (t < hold + travelDuration) {
                offset = ((t - hold) / travelDuration) * overflow;
            } else if (t < hold * 2f + travelDuration) {
                offset = overflow;
            } else {
                offset = (1f - (t - (hold * 2f + travelDuration)) / travelDuration) * overflow;
            }
            drawX = x - offset;
        }
        if (bold) {
            Render2D.drawTextBold(vg, text, drawX, y, fontSize, color, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        } else {
            Render2D.drawText(vg, text, drawX, y, fontSize, color, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        }
        Render2D.popScissor(vg);
    }
}
