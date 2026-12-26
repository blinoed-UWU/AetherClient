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
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.HashMap;
import java.util.Map;

/**
 * Proactive audiovisual alerts when armor, Elytra, shield, or held tool drops below
 * the configured durability threshold, or when an offhand Totem of Undying depletes.
 */
public final class DurabilityAlertModule extends Module {
    public final NumberSetting thresholdPct = addSetting(
            new NumberSetting("threshold_pct", "Порог прочности (%)", 20.0, 5.0, 35.0, 1.0)
                    .<NumberSetting>withEn("Durability Threshold (%)")
                    .<NumberSetting>withGroup("Отслеживание", "Tracking")
                    .<NumberSetting>withDesc("Процент прочности, ниже которого срабатывает предупреждение", "Remaining durability percentage that triggers an alert")
    );
    public final BooleanSetting checkArmor = addSetting(
            new BooleanSetting("check_armor", "Проверять броню", true)
                    .<BooleanSetting>withEn("Check Armor")
                    .<BooleanSetting>withGroup("Отслеживание", "Tracking")
    );
    public final BooleanSetting checkElytra = addSetting(
            new BooleanSetting("check_elytra", "Проверять элитры", true)
                    .<BooleanSetting>withEn("Check Elytra")
                    .<BooleanSetting>withGroup("Отслеживание", "Tracking")
    );
    public final BooleanSetting checkTool = addSetting(
            new BooleanSetting("check_tool", "Проверять инструмент", true)
                    .<BooleanSetting>withEn("Check Held Tool")
                    .<BooleanSetting>withGroup("Отслеживание", "Tracking")
    );
    public final BooleanSetting checkShield = addSetting(
            new BooleanSetting("check_shield", "Проверять щит", true)
                    .<BooleanSetting>withEn("Check Shield")
                    .<BooleanSetting>withGroup("Отслеживание", "Tracking")
    );
    public final BooleanSetting totemEmptyWarn = addSetting(
            new BooleanSetting("totem_empty_warn", "Пустой тотем во 2-й руке", true)
                    .<BooleanSetting>withEn("Totem Depleted Warning")
                    .<BooleanSetting>withGroup("Отслеживание", "Tracking")
                    .<BooleanSetting>withDesc("Предупреждает сразу, если тотем пропал из левой руки", "Alerts immediately when your offhand Totem is consumed")
    );
    public final ModeSetting alertStyle = addSetting(
            new ModeSetting("alert_style", "Стиль оповещения", "Тост",
                    "Баннер", "Тост", "Виньетка")
                    .withEnOptions("Banner", "Toast", "Vignette Pulse")
                    .<ModeSetting>withEn("Alert Style")
                    .<ModeSetting>withGroup("Оповещение", "Alerting")
    );
    public final BooleanSetting sound = addSetting(
            new BooleanSetting("sound", "Звуковой сигнал", true)
                    .<BooleanSetting>withEn("Alert Sound")
                    .<BooleanSetting>withGroup("Оповещение", "Alerting")
    );
    public final NumberSetting soundVol = addSetting(
            new NumberSetting("sound_vol", "Громкость звука", 0.75, 0.1, 1.0, 0.05)
                    .<NumberSetting>withEn("Sound Volume")
                    .<NumberSetting>withGroup("Оповещение", "Alerting")
                    .visibleIf(sound::isEnabled)
    );
    public final NumberSetting repeatCooldown = addSetting(
            new NumberSetting("repeat_cooldown", "Интервал повтора (с)", 10.0, 3.0, 30.0, 1.0)
                    .<NumberSetting>withEn("Repeat Cooldown (s)")
                    .<NumberSetting>withGroup("Оповещение", "Alerting")
    );
    public final ColorSetting warnColor = addSetting(
            new ColorSetting("warn_color", "Цвет предупреждения", 0xFFF43F5E)
                    .<ColorSetting>withEn("Warning Color")
                    .<ColorSetting>withGroup("Оповещение", "Alerting")
    );

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private final Map<String, Long> lastAlertTimes = new HashMap<>();
    private boolean hadOffhandTotem = false;
    private String activeBannerText = "";
    private long activeAlertUntilMs = 0L;
    private long activeAlertStartMs = 0L;

    public DurabilityAlertModule() {
        super("durability_alert", "Контроль прочности", "Предупреждает о низкой прочности брони, элитр, щита, инструмента и потраченном тотеме", Category.PLAYER);
        setEn("Durability Alert", "Alerts when armor, Elytra, shield, or held tool is low, or when your offhand totem pops");
    }

    @Override
    protected void onDisable() {
        lastAlertTimes.clear();
        hadOffhandTotem = false;
        activeBannerText = "";
        activeAlertUntilMs = 0L;
    }

    public String getActiveBannerText() {
        return hasActiveAlert() ? activeBannerText : "";
    }

    public boolean hasActiveAlert() {
        return isEnabled() && System.currentTimeMillis() < activeAlertUntilMs && !activeBannerText.isEmpty();
    }

    public boolean hasActiveBanner() {
        return hasActiveAlert() && "Баннер".equals(alertStyle.getValue());
    }

    public boolean hasActiveVignette() {
        return hasActiveAlert() && "Виньетка".equals(alertStyle.getValue());
    }

    public float getActiveAlertAlpha() {
        if (!hasActiveAlert()) return 0f;
        long now = System.currentTimeMillis();
        long total = Math.max(1L, activeAlertUntilMs - activeAlertStartMs);
        long rem = Math.max(0L, activeAlertUntilMs - now);
        float progress = rem / (float) total;
        return Math.max(0f, Math.min(1f, progress * 1.4f));
    }

    public int getActiveAlertColor() {
        return warnColor.getValue();
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        long now = System.currentTimeMillis();
        long cooldownMs = Math.round(repeatCooldown.getValue() * 1000.0);
        double threshold = thresholdPct.getValue();

        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getEquippedStack(slot);
            if (stack.isEmpty() || !stack.isDamageable() || stack.getMaxDamage() <= 0) continue;
            boolean isElytra = stack.isOf(Items.ELYTRA);
            if (isElytra && !checkElytra.isEnabled()) continue;
            if (!isElytra && !checkArmor.isEnabled()) continue;
            checkDurability(mc, "slot:" + slot.getName(), stack, threshold, now, cooldownMs);
        }

        if (checkTool.isEnabled()) {
            ItemStack main = mc.player.getMainHandStack();
            if (!main.isEmpty() && main.isDamageable() && main.getMaxDamage() > 0 && !main.isOf(Items.SHIELD)) {
                checkDurability(mc, "mainhand:" + main.getItem().getTranslationKey(), main, threshold, now, cooldownMs);
            }
        }

        if (checkShield.isEnabled()) {
            ItemStack off = mc.player.getOffHandStack();
            ItemStack main = mc.player.getMainHandStack();
            if (off.isOf(Items.SHIELD) && off.isDamageable() && off.getMaxDamage() > 0) {
                checkDurability(mc, "shield:off", off, threshold, now, cooldownMs);
            } else if (main.isOf(Items.SHIELD) && main.isDamageable() && main.getMaxDamage() > 0) {
                checkDurability(mc, "shield:main", main, threshold, now, cooldownMs);
            }
        }

        if (totemEmptyWarn.isEnabled()) {
            boolean hasTotemNow = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
            if (hadOffhandTotem && !hasTotemNow) {
                triggerAlert(
                        mc,
                        "totem:empty",
                        I18n.tr("Тотем израсходован!", "Totem Depleted!"),
                        I18n.tr("Во второй руке нет тотема", "No totem left in offhand"),
                        now,
                        Math.min(cooldownMs, 3500L)
                );
            }
            hadOffhandTotem = hasTotemNow;
        } else {
            hadOffhandTotem = false;
        }
    }

    private void checkDurability(
            MinecraftClient mc,
            String key,
            ItemStack stack,
            double threshold,
            long now,
            long cooldownMs
    ) {
        int max = stack.getMaxDamage();
        int rem = Math.max(0, max - stack.getDamage());
        double pct = (rem * 100.0) / max;
        if (pct > threshold) return;

        String itemName = stack.getName().getString();
        int pctInt = Math.max(0, (int) Math.round(pct));
        String title = I18n.tr("Низкая прочность", "Low Durability");
        String detail = itemName + " (" + pctInt + "% · " + rem + "/" + max + ")";
        triggerAlert(mc, key, title, detail, now, cooldownMs);
    }

    private void triggerAlert(
            MinecraftClient mc,
            String key,
            String title,
            String detail,
            long now,
            long cooldownMs
    ) {
        Long last = lastAlertTimes.get(key);
        if (last != null && (now - last) < cooldownMs) {
            return;
        }
        lastAlertTimes.put(key, now);

        activeBannerText = title + " — " + detail;
        activeAlertStartMs = now;
        activeAlertUntilMs = now + 3500L;

        if ("Тост".equals(alertStyle.getValue())) {
            ToastManager.get().push(title, detail, warnColor.getValue(), 3.6f);
        }
        if (sound.isEnabled()) {
            SoundEngine.get().playHeartbeat(mc, soundVol.asFloat());
        }
    }

    @Override
    public String getDisplaySuffix() {
        return Math.round(thresholdPct.getValue()) + "%";
    }
}
