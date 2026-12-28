package dev.aetherclient.client.notify;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.impl.NotificationsModule;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import org.lwjgl.nanovg.NanoVG;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe stack of minimalist glass toast notifications with smooth enter/exit transitions
 * and a decaying lifetime progress bar.
 */
public final class ToastManager {
    private static final ToastManager INSTANCE = new ToastManager();

    public static ToastManager get() {
        return INSTANCE;
    }

    private static final class Toast {
        final String title;
        final String subtitle;
        final int accentArgb;
        final float maxAge;
        float age;
        float enterAnim;

        Toast(String title, String subtitle, int accentArgb, float maxAge) {
            this.title = title;
            this.subtitle = subtitle;
            this.accentArgb = accentArgb;
            this.maxAge = maxAge;
        }
    }

    private final List<Toast> toasts = new CopyOnWriteArrayList<>();
    private float globalTime = 0f;

    private ToastManager() {}

    public void push(String title, String subtitle, int accentArgb) {
        push(title, subtitle, accentArgb, 3.0f);
    }

    public void push(String title, String subtitle, int accentArgb, float maxAgeSec) {
        synchronized (toasts) {
            toasts.add(new Toast(title, subtitle, accentArgb, Math.max(1f, maxAgeSec)));
            while (toasts.size() > 8) {
                try {
                    toasts.remove(0);
                } catch (IndexOutOfBoundsException ignored) {
                    break;
                }
            }
        }
    }

    public void pushModuleToggle(Module module) {
        pushModuleToggle(module, null);
    }

    public void pushModuleToggle(Module module, NotificationsModule settings) {
        boolean on = module.isEnabled();
        float maxAge = settings != null ? settings.duration.asFloat() : 2.8f;
        push(
                module.getName(),
                on ? I18n.tr("Включено", "Enabled") : I18n.tr("Выключено", "Disabled"),
                on ? 0 : 0xFF8E95A8,
                maxAge
        );
    }

    public boolean hasActive() {
        return !toasts.isEmpty();
    }

    public static boolean isTopPosition(String position) {
        if (position == null) return true;
        String lower = position.toLowerCase(Locale.ROOT);
        return lower.contains("верх") || lower.contains("top");
    }

    public static boolean isRightPosition(String position) {
        if (position == null) return true;
        String lower = position.toLowerCase(Locale.ROOT);
        return lower.contains("прав") || lower.contains("right");
    }

    public void clear() {
        toasts.clear();
    }

    public void render(
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt,
            NotificationsModule settings
    ) {
        if (toasts.isEmpty()) {
            return;
        }
        globalTime += dt;
        long vg = engine.handle();

        for (Toast t : toasts) {
            t.age += dt;
            t.enterAnim = Math.min(1f, t.enterAnim + dt * 5.8f);
            if (t.age >= t.maxAge && t.enterAnim >= 1f) {
                toasts.remove(t);
            }
        }
        if (toasts.isEmpty()) {
            return;
        }

        int maxVisible = (int) Math.max(1, Math.min(8, settings.maxToasts.asFloat()));
        int total = toasts.size();
        int startIdx = Math.max(0, total - maxVisible);
        int shown = total - startIdx;

        float cardW = Math.min(232f, Math.max(176f, screenW * 0.22f));
        float cardH = 42f;
        float gap = 6f;
        float margin = 12f;

        boolean top = isTopPosition(settings.position.getValue());
        boolean right = isRightPosition(settings.position.getValue());

        float totalH = shown * (cardH + gap) - gap;
        float originX = right ? screenW - margin - cardW : margin;
        float originY = top ? margin : screenH - margin - totalH;

        int themeAccent = palette.resolvePalette(
                settings.palette.getValue(),
                settings.accentColor.getValue(),
                globalTime,
                settings.colorSpeed.asFloat()
        );

        int idx = 0;
        for (int i = startIdx; i < total; i++) {
            Toast t = toasts.get(i);
            float ease = 1f - (1f - t.enterAnim) * (1f - t.enterAnim);
            float slideX = (1f - ease) * (right ? 18f : -18f);
            float tx = originX + slideX;
            float ty = originY + idx * (cardH + gap);

            float cardAlpha = Math.max(0f, Math.min(1f, ease));
            if (t.age > t.maxAge - 0.35f) {
                cardAlpha = Math.max(0f, (t.maxAge - t.age) / 0.35f);
            }
            int barCol = t.accentArgb == 0 ? themeAccent : t.accentArgb;

            NanoVG.nvgSave(vg);
            NanoVG.nvgGlobalAlpha(vg, cardAlpha);
            Render2D.drawHudGlass(engine, tx, ty, cardW, cardH, 9f, screenW, screenH, palette, settings.opacity.asFloat());
            Render2D.drawRoundedRect(vg, tx + 2f, ty + 7f, 2.5f, cardH - 14f, 1.25f, barCol);

            Render2D.pushScissor(vg, tx + 10f, ty + 2f, cardW - 18f, cardH - 6f);
            Render2D.drawTextBold(vg, t.title, tx + 12f, ty + 14f, 10.0f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.drawText(vg, t.subtitle, tx + 12f, ty + 28f, 9.0f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            // Subtle lifetime progress hairline
            float rem = Math.max(0f, Math.min(1f, 1f - t.age / t.maxAge));
            Render2D.drawRoundedRect(vg, tx + 8f, ty + cardH - 3.5f, (cardW - 16f) * rem, 1.6f, 0.8f,
                    AetherPalette.withAlpha(barCol, 175));
            NanoVG.nvgRestore(vg);

            idx++;
        }
    }
}
