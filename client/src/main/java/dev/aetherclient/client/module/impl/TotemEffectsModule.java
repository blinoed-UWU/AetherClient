package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;

import java.util.HashMap;
import java.util.Map;

/**
 * Tracks Totem of Undying pops on local player and nearby players, triggering visual rings and toast alerts.
 */
public final class TotemEffectsModule extends Module {
    public final BooleanSetting ringEffect = addSetting(new BooleanSetting("ring", "Золотая волна при срабатывании", true).withEn("Shockwave Ring"));
    public final BooleanSetting notifyToast = addSetting(new BooleanSetting("toast", "Уведомление (Pop Count)", true).withEn("Toast Notification"));
    public final ColorSetting color = addSetting(new ColorSetting("color", "Цвет эффекта", 0xFFFBBF24).withEn("Effect Color"));
    public final NumberSetting ringRadius = addSetting(new NumberSetting("radius", "Радиус волны", 2.2, 1.0, 4.0, 0.2).withEn("Ring Radius"));
    public final NumberSetting duration = addSetting(new NumberSetting("duration", "Длительность (с)", 1.2, 0.5, 2.5, 0.1).withEn("Duration (s)"));
    public final BooleanSetting trackOthers = addSetting(new BooleanSetting("track_others", "Отслеживать других игроков", true).withEn("Track Other Players"));

    private final Map<Integer, Integer> totemCounts = new HashMap<>();
    private final Map<String, Integer> popCounts = new HashMap<>();
    private final ListPending listPending = new ListPending();

    public static final class PopEvent {
        public final double x, y, z;
        public final int color;
        public final float radius;
        public final float duration;

        public PopEvent(double x, double y, double z, int color, float radius, float duration) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            this.radius = radius;
            this.duration = duration;
        }
    }

    private static final class ListPending {
        final java.util.ArrayDeque<PopEvent> queue = new java.util.ArrayDeque<>();
    }

    public TotemEffectsModule() {
        super("totem_effects", "Эффекты тотема", "Отслеживает срабатывание тотема бессмертия с золотой волной и счётчиком попов", Category.VISUAL);
        setEn("Totem Effects", "Tracks Totem of Undying pops with an expanding golden ring and pop counter");
    }

    public PopEvent pollPendingRing() {
        return listPending.queue.pollFirst();
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.world == null || mc.player == null) {
            totemCounts.clear();
            return;
        }
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p != mc.player && !trackOthers.isEnabled()) continue;
            int id = p.getId();
            int cur = countTotems(p);
            Integer prev = totemCounts.put(id, cur);
            if (prev != null && cur < prev && p.hurtTime > 0 && p.getAbsorptionAmount() > 0f) {
                String name = p.getName().getString();
                int pops = popCounts.getOrDefault(name, 0) + 1;
                popCounts.put(name, pops);
                if (ringEffect.isEnabled()) {
                    listPending.queue.addLast(new PopEvent(p.getX(), p.getY() + 0.1, p.getZ(),
                            color.getValue(), ringRadius.asFloat(), duration.asFloat()));
                }
                if (notifyToast.isEnabled()) {
                    ToastManager.get().push("Totem Pop", name + " (" + pops + "x)", color.getValue());
                }
            }
        }
    }

    private static int countTotems(PlayerEntity p) {
        int c = 0;
        if (p.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)) c += p.getMainHandStack().getCount();
        if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) c += p.getOffHandStack().getCount();
        return c;
    }
}
