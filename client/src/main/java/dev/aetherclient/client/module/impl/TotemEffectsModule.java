package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Tracks Totem of Undying pops on local player (via showFloatingItem hook) and nearby players,
 * triggering independent shockwave rings with exact configured color and toast counters.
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
    private final Set<Integer> seenIdsScratch = new HashSet<>();
    private final ArrayDeque<PopEvent> queue = new ArrayDeque<>();
    private ClientWorld lastWorld;
    private long lastLocalHookPopMs = 0L;

    public static final class PopEvent {
        public final double x;
        public final double y;
        public final double z;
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

    public TotemEffectsModule() {
        super("totem_effects", "Эффекты тотема", "Отслеживает срабатывание тотема бессмертия с золотой волной и счётчиком попов", Category.PLAYER);
        setEn("Totem Effects", "Tracks Totem of Undying pops with an expanding golden ring and pop counter");
    }

    public PopEvent pollPendingRing() {
        return queue.pollFirst();
    }

    public void onLocalTotemPop(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        lastLocalHookPopMs = System.currentTimeMillis();
        triggerPop(mc.player);
    }

    private void triggerPop(PlayerEntity p) {
        String name = p.getName().getString();
        int pops = popCounts.getOrDefault(name, 0) + 1;
        popCounts.put(name, pops);
        if (ringEffect.isEnabled()) {
            queue.addLast(new PopEvent(p.getX(), p.getY() + 0.1, p.getZ(),
                    color.getValue(), ringRadius.asFloat(), duration.asFloat()));
        }
        if (notifyToast.isEnabled()) {
            ToastManager.get().push("Totem Pop", name + " (" + pops + "x)", color.getValue());
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.world == null || mc.player == null) {
            totemCounts.clear();
            popCounts.clear();
            lastWorld = null;
            return;
        }
        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            totemCounts.clear();
            popCounts.clear();
        }
        seenIdsScratch.clear();
        long now = System.currentTimeMillis();
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (!p.isAlive()) {
                popCounts.remove(p.getName().getString());
                continue;
            }
            if (p != mc.player && !trackOthers.isEnabled()) continue;
            int id = p.getId();
            seenIdsScratch.add(id);
            int cur = countTotems(p);
            Integer prev = totemCounts.put(id, cur);
            if (prev != null && cur < prev && p.hurtTime > 0 && p.getAbsorptionAmount() > 0f) {
                if (p == mc.player && now - lastLocalHookPopMs < 600L) {
                    continue; // Already triggered accurately by showFloatingItem hook
                }
                triggerPop(p);
            }
        }
        totemCounts.keySet().retainAll(seenIdsScratch);
    }

    private static int countTotems(PlayerEntity p) {
        int c = 0;
        if (p.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)) c++;
        if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) c++;
        return c;
    }
}
