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
import java.util.Locale;

/**
 * 3D Waypoints with persistent storage, multi-death history, Nether<->Overworld 8:1
 * coordinate conversion, vertical beams, and distance badges.
 */
public final class WaypointsModule extends Module {
    public static final class Waypoint {
        public final String name;
        public final double x;
        public final double y;
        public final double z;
        public final int color;
        public final String dimension;
        public final String worldKey;
        public boolean visible = true;

        public Waypoint(String name, double x, double y, double z, int color, String dimension) {
            this(name, x, y, z, color, dimension, "global");
        }

        public Waypoint(String name, double x, double y, double z, int color, String dimension, String worldKey) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            this.dimension = dimension == null ? "minecraft:overworld" : dimension;
            this.worldKey = (worldKey == null || worldKey.isBlank()) ? "global" : worldKey;
        }
    }

    public final BooleanSetting autoDeathWaypoint = addSetting(
            new BooleanSetting("auto_death", "Авто-метка смерти", true)
                    .<BooleanSetting>withEn("Auto Death Waypoint")
                    .<BooleanSetting>withGroup("Смерти и миры", "Deaths & Worlds")
    );
    public final NumberSetting maxDeathPoints = addSetting(
            new NumberSetting("max_deaths", "История смертей", 3.0, 1.0, 5.0, 1.0)
                    .<NumberSetting>withEn("Death History Limit")
                    .<NumberSetting>withGroup("Смерти и миры", "Deaths & Worlds")
                    .visibleIf(autoDeathWaypoint::isEnabled)
    );
    public final BooleanSetting netherConversion = addSetting(
            new BooleanSetting("nether_conv", "Перевод Незер <-> Мир (8:1)", true)
                    .<BooleanSetting>withEn("Nether 8:1 Conversion")
                    .<BooleanSetting>withGroup("Смерти и миры", "Deaths & Worlds")
    );
    public final BooleanSetting showBeam = addSetting(
            new BooleanSetting("beam", "Световой луч", true)
                    .<BooleanSetting>withEn("Vertical Beam")
                    .<BooleanSetting>withGroup("Отображение", "Visuals")
    );
    public final BooleanSetting showDistance = addSetting(
            new BooleanSetting("distance", "Показывать дистанцию", true)
                    .<BooleanSetting>withEn("Show Distance")
                    .<BooleanSetting>withGroup("Отображение", "Visuals")
    );
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль маркера", "Ромб", "Ромб", "Кольцо", "Маяк")
                    .withEnOptions("Diamond", "Ring", "Beacon")
                    .<ModeSetting>withEn("Marker Style")
                    .<ModeSetting>withGroup("Отображение", "Visuals")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет меток", 0xFF38BDF8)
                    .<ColorSetting>withEn("Waypoint Color")
                    .<ColorSetting>withGroup("Цвета и масштаб", "Colors & Scale")
    );
    public final ColorSetting deathColor = addSetting(
            new ColorSetting("death_color", "Цвет метки смерти", 0xFFF43F5E)
                    .<ColorSetting>withEn("Death Color")
                    .<ColorSetting>withGroup("Цвета и масштаб", "Colors & Scale")
    );
    public final NumberSetting maxDistance = addSetting(
            new NumberSetting("max_dist", "Макс. дистанция", 500.0, 32.0, 2000.0, 16.0)
                    .<NumberSetting>withEn("Max Distance")
                    .<NumberSetting>withGroup("Цвета и масштаб", "Colors & Scale")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб", 1.0, 0.6, 2.0, 0.1)
                    .<NumberSetting>withEn("Scale")
                    .<NumberSetting>withGroup("Цвета и масштаб", "Colors & Scale")
    );

    private final List<Waypoint> waypoints = new ArrayList<>();
    private boolean wasAlive = true;
    private Runnable onChangeCallback;

    public WaypointsModule() {
        super("waypoints", "Метки (Waypoints)", "3D путевые метки с сохранением, историей смертей, 8:1 переводом Незера и лучом", Category.WORLD);
        setEn("Waypoints", "Persistent 3D world waypoints with death history, Nether 8:1 scaling, and beams");
    }

    public void setOnChangeCallback(Runnable cb) {
        this.onChangeCallback = cb;
    }

    public List<Waypoint> getWaypoints() {
        return waypoints;
    }

    public static String resolveCurrentWorldKey(MinecraftClient mc) {
        if (mc == null) return "global";
        try {
            if (mc.getCurrentServerEntry() != null && mc.getCurrentServerEntry().address != null) {
                return "srv:" + mc.getCurrentServerEntry().address.toLowerCase(Locale.ROOT);
            }
            if (mc.isIntegratedServerRunning() && mc.getServer() != null) {
                return "sp:" + mc.getServer().getSaveProperties().getLevelName();
            }
        } catch (Throwable ignored) {
        }
        return "global";
    }

    public void addWaypoint(String name, double x, double y, double z, int col, String dim) {
        addWaypoint(name, x, y, z, col, dim, resolveCurrentWorldKey(MinecraftClient.getInstance()));
    }

    public void addWaypoint(String name, double x, double y, double z, int col, String dim, String worldKey) {
        String key = (worldKey == null || worldKey.isBlank()) ? "global" : worldKey;
        waypoints.removeIf(w -> w.name.equalsIgnoreCase(name) && w.worldKey.equals(key));
        waypoints.add(new Waypoint(name, x, y, z, col, dim, key));
        notifyChanged();
    }

    public boolean removeWaypoint(String name) {
        boolean removed = waypoints.removeIf(w -> w.name.equalsIgnoreCase(name));
        if (removed) notifyChanged();
        return removed;
    }

    public boolean removeWaypointAt(int index) {
        if (index < 0 || index >= waypoints.size()) return false;
        waypoints.remove(index);
        notifyChanged();
        return true;
    }

    public void clearWaypoints() {
        waypoints.clear();
        notifyChanged();
    }

    public void loadAll(List<Waypoint> loaded) {
        waypoints.clear();
        if (loaded != null) {
            waypoints.addAll(loaded);
        }
    }

    private void notifyChanged() {
        Runnable cb = onChangeCallback;
        if (cb != null) {
            cb.run();
        }
    }

    /**
     * Records a death waypoint using strictly monotonically increasing numbering so rotating
     * out old death points at {@link #maxDeathPoints} never collides with an existing label.
     */
    public void recordDeathWaypoint(double x, double y, double z, String dimension, String worldKey) {
        String key = (worldKey == null || worldKey.isBlank()) ? "global" : worldKey;
        int limit = Math.max(1, (int) Math.round(maxDeathPoints.getValue()));

        List<Integer> deathIndices = new ArrayList<>();
        int maxNum = 0;
        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint w = waypoints.get(i);
            if (isDeathLabel(w.name) && w.worldKey.equals(key)) {
                deathIndices.add(i);
                maxNum = Math.max(maxNum, parseDeathNumber(w.name));
            }
        }

        // Remove oldest death waypoints until room exists for the new entry
        int excess = deathIndices.size() - (limit - 1);
        for (int r = 0; r < excess && r < deathIndices.size(); r++) {
            waypoints.remove(deathIndices.get(r) - r);
        }

        String label = limit == 1 ? "Death" : ("Death #" + (maxNum + 1));
        addWaypoint(label, x, y, z, deathColor.getValue(), dimension, key);
    }

    private static boolean isDeathLabel(String name) {
        return name != null && ("Death".equals(name) || name.startsWith("Death #"));
    }

    private static int parseDeathNumber(String name) {
        if ("Death".equals(name)) return 1;
        if (name != null && name.startsWith("Death #")) {
            try {
                return Integer.parseInt(name.substring("Death #".length()).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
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
            String worldKey = resolveCurrentWorldKey(mc);
            recordDeathWaypoint(mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(), dim, worldKey);
        }
        wasAlive = alive;
    }
}
