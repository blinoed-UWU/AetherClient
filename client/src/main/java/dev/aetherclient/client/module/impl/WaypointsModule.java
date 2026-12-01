package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D Waypoints with automatic death point tracking, vertical beams, and distance badges.
 */
public final class WaypointsModule extends Module {
    public static final class Waypoint {
        public final String name;
        public final double x, y, z;
        public final int color;
        public final String dimension;

        public Waypoint(String name, double x, double y, double z, int color, String dimension) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            this.dimension = dimension;
        }
    }

    public final BooleanSetting autoDeathWaypoint = addSetting(new BooleanSetting("auto_death", "Авто-метка смерти", true).withEn("Auto Death Waypoint"));
    public final BooleanSetting showBeam = addSetting(new BooleanSetting("beam", "Световой луч", true).withEn("Vertical Beam"));
    public final BooleanSetting showDistance = addSetting(new BooleanSetting("distance", "Показывать дистанцию", true).withEn("Show Distance"));
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль маркера", "Ромб", "Ромб", "Кольцо", "Маяк").withEn("Marker Style")
    );
    public final ColorSetting color = addSetting(new ColorSetting("color", "Цвет меток", 0xFF38BDF8).withEn("Waypoint Color"));
    public final ColorSetting deathColor = addSetting(new ColorSetting("death_color", "Цвет метки смерти", 0xFFF43F5E).withEn("Death Color"));
    public final NumberSetting maxDistance = addSetting(new NumberSetting("max_dist", "Макс. дистанция", 500.0, 32.0, 2000.0, 16.0).withEn("Max Distance"));
    public final NumberSetting scale = addSetting(new NumberSetting("scale", "Масштаб", 1.0, 0.6, 2.0, 0.1).withEn("Scale"));

    private final List<Waypoint> waypoints = new ArrayList<>();
    private boolean wasAlive = true;

    public WaypointsModule() {
        super("waypoints", "Метки (Waypoints)", "3D путевые метки с авто-сохранением точки смерти, лучом и дистанцией", Category.VISUAL);
        setEn("Waypoints", "3D world waypoints with automatic death marker, vertical beam, and distance");
    }

    public List<Waypoint> getWaypoints() {
        return waypoints;
    }

    public void addWaypoint(String name, double x, double y, double z, int col, String dim) {
        waypoints.removeIf(w -> w.name.equals(name));
        waypoints.add(new Waypoint(name, x, y, z, col, dim));
    }

    public void clearWaypoints() {
        waypoints.clear();
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) {
            wasAlive = true;
            return;
        }
        boolean alive = mc.player.isAlive() && !mc.player.isDead();
        if (wasAlive && !alive && autoDeathWaypoint.isEnabled()) {
            String dim = mc.world.getRegistryKey().getValue().toString();
            addWaypoint("Death", mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(), deathColor.getValue(), dim);
        }
        wasAlive = alive;
    }
}
