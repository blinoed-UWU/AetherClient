package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

/**
 * Legitimate Toggle Sneak with tap-vs-hold detection and automatic safe release inside GUIs.
 */
public final class ToggleSneakModule extends Module {
    public final BooleanSetting toggleSneak = addSetting(
            new BooleanSetting("toggle_sneak", "Переключаемый присед", true)
                    .<BooleanSetting>withEn("Toggle Sneak")
                    .<BooleanSetting>withGroup("Управление", "Controls")
                    .<BooleanSetting>withDesc("Короткое нажатие Shift фиксирует присед; долгое — работает как удержание", "Short sneak tap toggles crouch; holding longer acts as normal hold-to-sneak")
    );
    public final NumberSetting holdThresholdMs = addSetting(
            new NumberSetting("hold_threshold_ms", "Порог удержания (мс)", 280.0, 120.0, 800.0, 20.0)
                    .<NumberSetting>withEn("Hold Threshold (ms)")
                    .<NumberSetting>withGroup("Управление", "Controls")
                    .visibleIf(toggleSneak::isEnabled)
    );
    public final BooleanSetting disableInGui = addSetting(
            new BooleanSetting("disable_in_gui", "Отпускать в меню / инвентаре", true)
                    .<BooleanSetting>withEn("Release In GUI")
                    .<BooleanSetting>withGroup("Безопасность GUI", "GUI Safety")
                    .<BooleanSetting>withDesc("Автоматически отпускает присед при открытии инвентаря или чата", "Automatically pauses sneak while any screen or inventory is open")
    );
    public final BooleanSetting persistAfterGui = addSetting(
            new BooleanSetting("persist_after_gui", "Восстанавливать после меню", true)
                    .<BooleanSetting>withEn("Restore After GUI")
                    .<BooleanSetting>withGroup("Безопасность GUI", "GUI Safety")
                    .visibleIf(disableInGui::isEnabled)
    );
    public final BooleanSetting showStateToast = addSetting(
            new BooleanSetting("show_state_toast", "Тост при переключении", false)
                    .<BooleanSetting>withEn("State Toast")
                    .<BooleanSetting>withGroup("Отображение", "Feedback")
    );

    private boolean sneakToggled = false;
    private boolean pausedByGui = false;
    private boolean physicalKeyDown = false;
    private long pressStartMs = 0L;

    public ToggleSneakModule() {
        super("toggle_sneak", "Авто-присед (ToggleSneak)", "Легитное переключение приседа коротким нажатием с безопасным отпусканием в инвентаре", Category.UTILITY);
        setEn("Toggle Sneak", "Legitimate tap-to-toggle sneak with automatic safe GUI release");
    }

    public boolean isSneakToggled() {
        return isEnabled() && sneakToggled && !pausedByGui;
    }

    public void onSneakKeyEvent(MinecraftClient mc, int action) {
        if (!isEnabled() || !toggleSneak.isEnabled() || mc == null || mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.getAbilities().flying) {
            sneakToggled = false;
            return;
        }

        long now = System.currentTimeMillis();
        if (action == GLFW.GLFW_PRESS && !physicalKeyDown) {
            physicalKeyDown = true;
            pressStartMs = now;
        } else if (action == GLFW.GLFW_RELEASE && physicalKeyDown) {
            physicalKeyDown = false;
            long heldMs = now - pressStartMs;
            if (heldMs <= Math.round(holdThresholdMs.getValue())) {
                sneakToggled = !sneakToggled;
                if (showStateToast.isEnabled()) {
                    ToastManager.get().push(
                            I18n.tr("Присед", "Toggle Sneak"),
                            sneakToggled ? I18n.tr("Зафиксирован", "Toggled ON") : I18n.tr("Снят", "Toggled OFF"),
                            sneakToggled ? 0xFF10B981 : 0xFF8E95A8,
                            1.8f
                    );
                }
            } else {
                sneakToggled = false;
            }
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || !toggleSneak.isEnabled() || mc == null || mc.player == null || mc.options == null) return;

        if (mc.player.getAbilities().flying) {
            if (sneakToggled) {
                sneakToggled = false;
                mc.options.sneakKey.setPressed(false);
            }
            return;
        }

        if (mc.currentScreen != null) {
            if (disableInGui.isEnabled() && sneakToggled) {
                pausedByGui = true;
                mc.options.sneakKey.setPressed(false);
            }
            return;
        }

        if (pausedByGui) {
            pausedByGui = false;
            if (!persistAfterGui.isEnabled()) {
                sneakToggled = false;
            }
        }

        if (sneakToggled) {
            mc.options.sneakKey.setPressed(true);
        }
    }

    @Override
    protected void onDisable() {
        sneakToggled = false;
        pausedByGui = false;
        physicalKeyDown = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.options != null && mc.options.sneakKey != null) {
            mc.options.sneakKey.setPressed(false);
        }
    }

    @Override
    public String getDisplaySuffix() {
        return isSneakToggled() ? I18n.tr("Присед", "Sneaking") : "";
    }
}
