package dev.aetherclient.client;

import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.hud.impl.ArmorHud;
import dev.aetherclient.client.hud.impl.ArmorHudPro;
import dev.aetherclient.client.hud.impl.ArrayListHud;
import dev.aetherclient.client.hud.impl.ComboCounterHud;
import dev.aetherclient.client.hud.impl.CompassHud;
import dev.aetherclient.client.hud.impl.CooldownsHud;
import dev.aetherclient.client.hud.impl.CoordsHud;
import dev.aetherclient.client.hud.impl.DynamicIslandHud;
import dev.aetherclient.client.hud.impl.FpsPingGraphHud;
import dev.aetherclient.client.hud.impl.HotkeysHud;
import dev.aetherclient.client.hud.impl.InventoryHud;
import dev.aetherclient.client.hud.impl.KeystrokesHud;
import dev.aetherclient.client.hud.impl.PotionsHud;
import dev.aetherclient.client.hud.impl.RadarHud;
import dev.aetherclient.client.hud.impl.SessionStatsHud;
import dev.aetherclient.client.hud.impl.SpeedometerHud;
import dev.aetherclient.client.hud.impl.StatsHud;
import dev.aetherclient.client.hud.impl.TargetHudElement;
import dev.aetherclient.client.hud.impl.WatermarkHud;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.module.setting.Setting;
import dev.aetherclient.client.render.WorldToScreen;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AetherClientAuditTest {

    private static List<HudElement> buildAllHudElements(ModuleManager mm) {
        return List.of(
                new WatermarkHud(mm.hud),
                new CoordsHud(mm.hud),
                new KeystrokesHud(mm.hud),
                new ArmorHud(mm.hud),
                new ArrayListHud(mm, mm.hud),
                new TargetHudElement(mm.targetHud, mm.hud),
                new PotionsHud(mm.hud),
                new RadarHud(mm.hud),
                new StatsHud(mm.hud, mm.nameProtect),
                new CompassHud(mm.hud),
                new SpeedometerHud(mm.hud),
                new FpsPingGraphHud(mm.hud),
                new InventoryHud(mm.hud),
                new ArmorHudPro(mm.hud),
                new CooldownsHud(mm.hud),
                new HotkeysHud(mm, mm.hud),
                new DynamicIslandHud(mm.hud),
                new SessionStatsHud(mm.hud),
                new ComboCounterHud(mm.hud)
        );
    }

    @Test
    void allModulesHaveUniqueIdsValidCategoriesBilingualCopyAndValidSettings() {
        ModuleManager mm = new ModuleManager();
        List<Module> modules = mm.getModules();
        assertTrue(modules.size() >= 69, "Expected at least 69 modules, found " + modules.size());

        Set<String> seenIds = new HashSet<>();
        EnumSet<Category> populatedCategories = EnumSet.noneOf(Category.class);

        for (Module m : modules) {
            assertNotNull(m.getId());
            assertFalse(m.getId().isBlank(), "Module has blank ID");
            assertTrue(seenIds.add(m.getId()), "Duplicate module ID: " + m.getId());
            assertNotNull(m.getCategory(), "Module missing category: " + m.getId());
            populatedCategories.add(m.getCategory());

            I18n.setLang("RU");
            assertFalse(m.getName().isBlank(), "Blank RU name on " + m.getId());
            assertFalse(m.getDescription().isBlank(), "Blank RU desc on " + m.getId());

            I18n.setLang("EN");
            assertFalse(m.getName().isBlank(), "Blank EN name on " + m.getId());
            assertFalse(m.getDescription().isBlank(), "Blank EN desc on " + m.getId());

            Set<String> settingIds = new HashSet<>();
            for (Setting<?> s : m.getSettings()) {
                assertTrue(settingIds.add(s.getId()), "Duplicate setting id " + s.getId() + " in " + m.getId());
                I18n.setLang("RU");
                assertFalse(s.getName().isBlank(), "Blank RU setting name " + s.getId() + " in " + m.getId());
                I18n.setLang("EN");
                assertFalse(s.getName().isBlank(), "Blank EN setting name " + s.getId() + " in " + m.getId());
                assertNotNull(s.getValue(), "Null default value for " + s.getId() + " in " + m.getId());

                if (s instanceof NumberSetting ns) {
                    assertTrue(ns.getMin() <= ns.getValue() && ns.getValue() <= ns.getMax(),
                            "Default out of range for " + m.getId() + "." + ns.getId());
                    assertTrue(ns.getStep() > 0.0, "Non-positive step for " + m.getId() + "." + ns.getId());
                } else if (s instanceof ModeSetting ms) {
                    assertTrue(ms.getModes().contains(ms.getValue()),
                            "Default mode not in list for " + m.getId() + "." + ms.getId());
                }
            }
        }

        assertEquals(EnumSet.allOf(Category.class), populatedCategories, "Every Category must have at least one module");

        // Verify resetSettings restores modified values cleanly
        BooleanSetting b = mm.esp.nametags;
        boolean orig = b.isEnabled();
        b.setValue(!orig);
        mm.esp.resetSettings();
        assertEquals(orig, b.isEnabled());
        I18n.setLang("RU");
    }

    @Test
    void paletteSurfacesStayNeutralAndAllPaletteModesResolveCleanly() {
        int[] seeds = {0xFF7C5CFF, 0xFFF43F5E, 0xFF10B981, 0xFF38BDF8, 0xFFF59E0B};
        String[] modes = {
                "Свой цвет", "Тема", "Градиент", "Радуга",
                "Киберпанк", "Закат", "Неоновый закат",
                "Огонь", "Огонь/Лава", "Огонь/Кровь", "Стекло"
        };

        for (boolean dark : new boolean[]{true, false}) {
            for (int seed : seeds) {
                AetherPalette pal = new AetherPalette(seed, dark);
                float[] surfHsb = Color.RGBtoHSB(
                        (pal.surface >> 16) & 0xFF,
                        (pal.surface >> 8) & 0xFF,
                        pal.surface & 0xFF,
                        null
                );
                assertTrue(surfHsb[1] <= 0.065f,
                        "Surface saturation too high (" + surfHsb[1] + ") for seed " + Integer.toHexString(seed));

                for (String mode : modes) {
                    int c1 = pal.resolvePalette(mode, 0xFF7C5CFF, 0xFF38BDF8, 1.25f, 1.0f);
                    int c2 = pal.resolveSecondaryPalette(mode, 0xFF7C5CFF, 0xFF38BDF8, 1.25f, 1.0f);
                    assertTrue(((c1 >>> 24) & 0xFF) > 0, "Transparent primary for mode " + mode);
                    assertTrue(((c2 >>> 24) & 0xFF) > 0, "Transparent secondary for mode " + mode);
                }
            }
        }
    }

    @Test
    void defaultActiveHudWidgetsDoNotOverlapAtDesktopAndCompactResolutions() {
        ModuleManager mm = new ModuleManager();
        mm.hud.setEnabled(true);
        List<HudElement> elements = buildAllHudElements(mm);
        assertEquals(19, elements.size());

        float[][] viewports = {{1920f, 1080f}, {960f, 540f}};
        for (float[] vp : viewports) {
            float w = vp[0];
            float h = vp[1];
            List<HudElement> active = elements.stream().filter(HudElement::isActive).toList();
            assertFalse(active.isEmpty(), "Expected default-active HUD widgets");

            for (int i = 0; i < active.size(); i++) {
                HudElement a = active.get(i);
                float ax1 = a.getPixelX(w);
                float ay1 = a.getPixelY(h);
                float ax2 = ax1 + a.getScaledWidth();
                float ay2 = ay1 + a.getScaledHeight();

                assertTrue(ax1 >= -0.5f && ay1 >= -0.5f && ax2 <= w + 0.5f && ay2 <= h + 0.5f,
                        "Widget " + a.getId() + " out of bounds at " + w + "x" + h);

                for (int j = i + 1; j < active.size(); j++) {
                    HudElement b = active.get(j);
                    float bx1 = b.getPixelX(w);
                    float by1 = b.getPixelY(h);
                    float bx2 = bx1 + b.getScaledWidth();
                    float by2 = by1 + b.getScaledHeight();

                    boolean overlaps = ax1 < bx2 && ax2 > bx1 && ay1 < by2 && ay2 > by1;
                    assertFalse(overlaps,
                            "Default HUD overlap between " + a.getId() + " and " + b.getId() + " at " + w + "x" + h);
                }
            }
        }
    }

    @Test
    void worldToScreenClipsNearPlaneAndComputesExactBearings() {
        WorldToScreen wts = new WorldToScreen();
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70.0), 16f / 9f, 0.05f, 1000f);
        // Camera at origin looking down -Z (identity quaternion)
        wts.prepareDirectForTest(Vec3d.ZERO, new Quaternionf(), proj, 1920f, 1080f);

        float[] seg = new float[4];
        // Segment starting behind camera (+2 in Z) and ending ahead (-4 in Z)
        boolean visible = wts.projectClippedSegment(0.0, 0.0, 2.0, 0.0, 0.0, -4.0, seg);
        assertTrue(visible, "Segment crossing near plane must clip cleanly and remain visible");
        for (float v : seg) {
            assertTrue(Float.isFinite(v), "Clipped coordinate must be finite");
        }
        assertEquals(960f, seg[2], 2.0f, "Point directly ahead must project to screen center X");
        assertEquals(540f, seg[3], 2.0f, "Point directly ahead must project to screen center Y");

        // Segment fully behind camera (+2 -> +5 in Z) must be rejected
        assertFalse(wts.projectClippedSegment(0.0, 0.0, 2.0, 0.0, 0.0, 5.0, seg));

        // Camera view space: forward (-Z) -> -PI/2 (top), right (+X) -> 0, behind (+Z) -> +PI/2 (bottom), left (-X) -> PI
        Vector3f viewDir = new Vector3f();
        wts.projectDirection(0.0, 0.0, -10.0, viewDir);
        assertEquals((float) (-Math.PI * 0.5), WorldToScreen.computeHorizontalBearing(viewDir), 1e-3f);
        wts.projectDirection(10.0, 0.0, 0.0, viewDir);
        assertEquals(0f, WorldToScreen.computeHorizontalBearing(viewDir), 1e-3f);
        wts.projectDirection(0.0, 0.0, 10.0, viewDir);
        assertEquals((float) (Math.PI * 0.5), WorldToScreen.computeHorizontalBearing(viewDir), 1e-3f);
        wts.projectDirection(-10.0, 0.0, 0.0, viewDir);
        assertEquals((float) Math.PI, Math.abs(WorldToScreen.computeHorizontalBearing(viewDir)), 1e-3f);
    }

    @Test
    void configManagerRoundtripsStateWaypointsAndNeverPersistsTransientModules(@TempDir Path tempDir) {
        ModuleManager mm1 = new ModuleManager();
        List<HudElement> huds1 = buildAllHudElements(mm1);
        ConfigManager cm1 = new ConfigManager(tempDir);

        mm1.esp.setEnabled(true);
        mm1.esp.favorite = true;
        mm1.tntTimer.setEnabled(true);
        mm1.unHook.setEnabled(true);
        mm1.freecam.setEnabled(true);
        huds1.get(0).setNormPosition(0.25f, 0.35f);

        mm1.waypoints.addWaypoint("HomeBase", 120.0, 64.0, -45.0, 0xFF38BDF8, "minecraft:overworld", "sp:TestWorld");
        cm1.saveWaypoints(mm1.waypoints);
        cm1.saveClientConfig(mm1, huds1);

        String shareCode = cm1.exportConfigCode(mm1, huds1);
        assertTrue(shareCode.startsWith("aether://"));

        ModuleManager mm2 = new ModuleManager();
        List<HudElement> huds2 = buildAllHudElements(mm2);
        ConfigManager cm2 = new ConfigManager(tempDir);
        cm2.loadClientConfig(mm2, huds2);

        assertTrue(mm2.esp.isEnabled());
        assertTrue(mm2.esp.favorite);
        assertTrue(mm2.tntTimer.isEnabled());
        assertFalse(mm2.unHook.isEnabled(), "UnHook must never persist as enabled");
        assertFalse(mm2.freecam.isEnabled(), "Freecam must never persist as enabled");
        assertEquals(0.25f, huds2.get(0).getNormX(), 1e-4f);
        assertEquals(0.35f, huds2.get(0).getNormY(), 1e-4f);
        assertEquals(1, mm2.waypoints.getWaypoints().size());
        assertEquals("HomeBase", mm2.waypoints.getWaypoints().get(0).name);

        // Verify share-code import into a fresh manager
        ModuleManager mm3 = new ModuleManager();
        List<HudElement> huds3 = buildAllHudElements(mm3);
        assertTrue(cm2.importConfigCode(shareCode, mm3, huds3));
        assertTrue(mm3.esp.isEnabled());
        assertTrue(mm3.esp.favorite);
        assertFalse(mm3.unHook.isEnabled());
    }
}
