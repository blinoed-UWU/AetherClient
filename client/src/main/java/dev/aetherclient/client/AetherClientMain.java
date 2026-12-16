package dev.aetherclient.client;

import dev.aetherclient.bridge.AetherBridge;
import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.discord.DiscordIpcClient;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.gui.AetherMenuScreen;
import dev.aetherclient.client.gui.ClickGuiController;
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
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.ShulkerPreviewModule;
import dev.aetherclient.client.module.impl.WaypointsModule;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.GlStateGuard;
import dev.aetherclient.client.render.HitColorApplier;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.VisualRenderer;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Runtime entry point called by AetherAgentMain inside Minecraft's KnotClassLoader hierarchy
 * on Minecraft's render thread.
 */
public final class AetherClientMain {
    public static final long CLIENT_START_TIME = System.currentTimeMillis();
    private static volatile AetherClientMain instance;

    private final ConfigManager configManager;
    private final ModuleManager moduleManager;
    private final AetherPalette palette;
    private final NanoVgEngine nanoVg;
    private final GlStateGuard glGuard;
    private final SoundEngine soundEngine;
    private final VisualRenderer visualRenderer;

    private final KeystrokesHud keystrokesHud;
    private final TargetHudElement targetHud;
    private final ComboCounterHud comboCounterHud;
    private final List<HudElement> hudElements;
    private final ClickGuiController clickGuiController;

    private long lastFrameNs = 0L;
    private long lastThemePollMs = 0L;
    private double rawMouseX = 0.0;
    private double rawMouseY = 0.0;
    private boolean hasCursorPos = false;
    private boolean inScaledLook = false;
    private volatile boolean unloadRequested = false;
    private volatile boolean unloaded = false;
    private boolean loggedBlurError = false;
    private boolean loggedRenderError = false;

    public static void requestUnload() {
        if (instance != null) {
            instance.unloadRequested = true;
        }
    }

    private AetherClientMain() {
        this.configManager = new ConfigManager();
        this.moduleManager = new ModuleManager();
        this.nanoVg = new NanoVgEngine();
        this.glGuard = new GlStateGuard();
        this.soundEngine = new SoundEngine();
        this.visualRenderer = new VisualRenderer();

        WatermarkHud watermark = new WatermarkHud(moduleManager.hud);
        CoordsHud coords = new CoordsHud(moduleManager.hud);
        this.keystrokesHud = new KeystrokesHud(moduleManager.hud);
        ArmorHud armor = new ArmorHud(moduleManager.hud);
        ArrayListHud arrayList = new ArrayListHud(moduleManager, moduleManager.hud);
        this.targetHud = new TargetHudElement(moduleManager.targetHud, moduleManager.hud);
        this.targetHud.setWorldToScreen(this.visualRenderer.getWorldToScreen());
        PotionsHud potions = new PotionsHud(moduleManager.hud);
        RadarHud radar = new RadarHud(moduleManager.hud);
        StatsHud stats = new StatsHud(moduleManager.hud, moduleManager.nameProtect);
        CompassHud compass = new CompassHud(moduleManager.hud);
        SpeedometerHud speedometer = new SpeedometerHud(moduleManager.hud);
        FpsPingGraphHud fpsPing = new FpsPingGraphHud(moduleManager.hud);
        InventoryHud inventory = new InventoryHud(moduleManager.hud);
        ArmorHudPro armorPro = new ArmorHudPro(moduleManager.hud);
        CooldownsHud cooldowns = new CooldownsHud(moduleManager.hud);
        HotkeysHud hotkeys = new HotkeysHud(moduleManager, moduleManager.hud);
        DynamicIslandHud dynamicIsland = new DynamicIslandHud(moduleManager.hud);
        SessionStatsHud sessionStats = new SessionStatsHud(moduleManager.hud);
        this.comboCounterHud = new ComboCounterHud(moduleManager.hud);

        this.hudElements = List.of(
                watermark, coords, keystrokesHud, armor, arrayList, targetHud,
                potions, radar, stats, compass, speedometer, fpsPing, inventory, armorPro,
                cooldowns, hotkeys, dynamicIsland, sessionStats, comboCounterHud
        );

        configManager.loadClientConfig(moduleManager, hudElements);
        moduleManager.waypoints.setOnChangeCallback(() -> configManager.saveWaypoints(moduleManager.waypoints));
        if (moduleManager.clickGui.syncTheme.isEnabled() && configManager.getSyncedLanguage() != null) {
            moduleManager.clickGui.language.setValue(configManager.getSyncedLanguage());
        }
        I18n.setLang(moduleManager.clickGui.language.getValue());
        this.palette = new AetherPalette(resolveActiveSeed(), resolveActiveDarkMode());
        new FriendsManager(configManager.getRootDir());
        this.clickGuiController = new ClickGuiController(
                moduleManager, configManager, hudElements, soundEngine, () -> unloadRequested = true
        );
    }

    public static void bootstrap(String agentArgs) {
        if (AetherBridge.isInitialized()) {
            return;
        }
        AetherClientMain app = new AetherClientMain();
        instance = app;

        AetherBridge.registerHooks(
                app::onFrameRender,
                app::onHudRender,
                app::onClientTick,
                app::onKey,
                app::onMouseButton,
                app::onCursorPos,
                app::onMouseScroll,
                app::onChar
        );
        AetherBridge.registerSwingHooks(
                app::onApplySwingOffset,
                app::onApplyEquipOffset
        );
        AetherBridge.registerCameraHooks(
                app::onModifyFov,
                app::onModifyFovMultiplier,
                app::onEntityLookDelta,
                app::onCameraUpdate,
                app::onHurtCam
        );
        AetherBridge.registerOverlayHooks(
                app::onShowFloatingItem,
                new AetherBridge.FireOverlayHook() {
                    @Override
                    public int onFireOverlayEnter(Object matrixStack) {
                        return app.onFireOverlayEnter(matrixStack);
                    }

                    @Override
                    public void onFireOverlayExit(Object matrixStack) {
                        app.onFireOverlayExit(matrixStack);
                    }
                },
                app::onDrawHandledTooltip
        );
        AetherBridge.registerWorldHooks(
                app::onModifyTime,
                app::onModifyWeatherGradient,
                app::onModifySwingDuration,
                new AetherBridge.ItemPhysicsHook() {
                    @Override
                    public boolean onItemEntityRenderEnter(Object itemRenderState, Object matrixStack) {
                        return app.onItemEntityRenderEnter(itemRenderState, matrixStack);
                    }

                    @Override
                    public void onItemEntityRenderExit(Object matrixStack) {
                        app.onItemEntityRenderExit(matrixStack);
                    }
                }
        );
        AetherBridge.registerChatHooks(
                app::onSendChatMessage,
                app::onReceiveChatMessage
        );
        AetherBridge.markInitialized();
    }

    private int resolveActiveSeed() {
        return moduleManager.clickGui.syncTheme.isEnabled()
                ? configManager.getSyncedSeedArgb()
                : moduleManager.clickGui.accentColor.getValue();
    }

    private boolean resolveActiveDarkMode() {
        return moduleManager.clickGui.syncTheme.isEnabled()
                ? configManager.isSyncedDarkMode()
                : moduleManager.clickGui.darkMode.isEnabled();
    }

    private float resolveUiScale(Window win) {
        int fbH = Math.max(1, win.getFramebufferHeight());
        float autoBase = Math.max(1.18f, Math.min(2.15f, (fbH / 1080f) * 1.48f));
        return Math.max(0.75f, autoBase * moduleManager.clickGui.guiScale.asFloat());
    }

    private float resolveHudScale(Window win) {
        int fbH = Math.max(1, win.getFramebufferHeight());
        float autoBase = Math.max(1.12f, Math.min(1.95f, (fbH / 1080f) * 1.38f));
        return Math.max(0.70f, autoBase * moduleManager.hud.hudScale.asFloat());
    }

    private void syncCursorProjection(Window win) {
        if (!hasCursorPos) return;
        int fbW = Math.max(1, win.getFramebufferWidth());
        int fbH = Math.max(1, win.getFramebufferHeight());
        float uiScale = resolveUiScale(win);
        float hudScale = resolveHudScale(win);
        double uiW = fbW / (double) uiScale;
        double uiH = fbH / (double) uiScale;
        double hudW = fbW / (double) hudScale;
        double hudH = fbH / (double) hudScale;
        double winW = Math.max(1.0, win.getWidth());
        double winH = Math.max(1.0, win.getHeight());
        clickGuiController.onCursorMove(
                rawMouseX * uiW / winW,
                rawMouseY * uiH / winH,
                rawMouseX * hudW / winW,
                rawMouseY * hudH / winH,
                (float) hudW,
                (float) hudH
        );
    }

    private void syncBridgeFlags() {
        boolean nr = moduleManager.noRender.isEnabled();
        AetherBridge.setHideScoreboard(moduleManager.scoreboard.isEnabled());
        AetherBridge.setHideTabList(moduleManager.tabList.isEnabled());
        AetherBridge.setHideCrosshair(moduleManager.crosshair.isEnabled());
        AetherBridge.setHideUnderwaterOverlay(nr && moduleManager.noRender.hideUnderwater.isEnabled());
        AetherBridge.setHidePortalOverlay(nr && moduleManager.noRender.hidePortal.isEnabled());
        AetherBridge.setHideNauseaOverlay(nr && moduleManager.noRender.hideNausea.isEnabled());
        AetherBridge.setHidePumpkinOverlay(nr && moduleManager.noRender.hidePumpkin.isEnabled());
        AetherBridge.setHideBossBar(nr && moduleManager.noRender.hideBossBar.isEnabled());
        AetherBridge.setHideVanillaPotions(moduleManager.hud.isEnabled() && moduleManager.hud.potions.isEnabled());
        AetherBridge.setHideVanillaHotbar(moduleManager.customHotbar.isEnabled());
        AetherBridge.setHideVanillaNametags(moduleManager.esp.isEnabled() && moduleManager.esp.nametags.isEnabled());
        AetherBridge.setHideVanillaBlockOutline(moduleManager.blockOverlay.isEnabled());
    }

    private void onClientTick(Object mcObj) {
        if (unloadRequested || unloaded) return;
        MinecraftClient mc = mcObj instanceof MinecraftClient m ? m : MinecraftClient.getInstance();
        if (mc == null) return;

        syncBridgeFlags();

        for (Module module : moduleManager.getModules()) {
            if (module.isEnabled()) {
                module.onTick(mc);
            }
        }
        moduleManager.autoTool.onTick();
        moduleManager.chestStealer.onTick();
    }

    private void onHudRender(Object drawContext, Object tickCounter) {
        // Primary rendering happens cleanly at Window.swapBuffers via NanoVG
    }

    private void onFrameRender(Object tickCounter, boolean tick) {
        if (unloaded) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null) return;

        if (unloadRequested) {
            performUnload(mc);
            return;
        }

        Window win = mc.getWindow();
        int fbW = win.getFramebufferWidth();
        int fbH = win.getFramebufferHeight();
        if (fbW <= 0 || fbH <= 0) return;

        long nowNs = System.nanoTime();
        float dt = lastFrameNs == 0L ? (1f / 60f) : Math.max(0.001f, Math.min(0.1f, (nowNs - lastFrameNs) / 1_000_000_000f));
        lastFrameNs = nowNs;

        // Per-frame smooth camera/zoom/freelook updates even if overlay is suppressed
        moduleManager.zoom.updateFrame(dt);
        moduleManager.freeLook.updateFrame(dt);
        syncBridgeFlags();

        if (moduleManager.customSky.isEnabled()) {
            float tSec = (float) (nowNs / 1_000_000_000.0);
            AetherBridge.setCustomSkyColors(
                    true,
                    moduleManager.customSky.getTopColor(tSec),
                    moduleManager.customSky.getBottomColor(tSec)
            );
        } else {
            AetherBridge.setCustomSkyColors(false, 0, 0);
        }

        HitColorApplier.update(mc, moduleManager.hitColor, palette, (float) (nowNs / 1_000_000_000.0));

        // Clean screenshot overlay suppression
        if (moduleManager.screenshotPro.shouldSuppressOverlayNow()) {
            return;
        }

        long nowMs = System.currentTimeMillis();
        if (nowMs - lastThemePollMs > 750L) {
            lastThemePollMs = nowMs;
            if (configManager.pollLoaderThemeIfChanged() && moduleManager.clickGui.syncTheme.isEnabled()) {
                String syncedLang = configManager.getSyncedLanguage();
                if (syncedLang != null && !syncedLang.isEmpty()) {
                    moduleManager.clickGui.language.setValue(syncedLang);
                }
            }
        }
        I18n.setLang(moduleManager.clickGui.language.getValue());
        int targetSeed = resolveActiveSeed();
        boolean targetDark = resolveActiveDarkMode();
        if (targetSeed != palette.seedArgb || targetDark != palette.darkMode) {
            palette.update(targetSeed, targetDark);
        }

        boolean inWorld = mc.world != null && mc.player != null;
        boolean isChat = mc.currentScreen instanceof ChatScreen;
        boolean isGameMenu = mc.currentScreen instanceof GameMenuScreen;
        boolean canDrawOverlay = mc.currentScreen == null || mc.currentScreen instanceof AetherMenuScreen || isChat || isGameMenu;
        boolean showGui = clickGuiController.isVisibleOrAnimating();
        boolean showHud = inWorld && (moduleManager.hud.isEnabled() || moduleManager.targetHud.isEnabled()) && canDrawOverlay;
        boolean showVisuals = inWorld && canDrawOverlay && hasActiveOverlayVisuals();

        if (!showGui && !showHud && !showVisuals) return;

        float uiScale = resolveUiScale(win);
        float screenW = fbW / uiScale;
        float screenH = fbH / uiScale;

        syncCursorProjection(win);

        glGuard.save();
        try {
            glGuard.prepareForNanoVg();
            nanoVg.ensureInit();
            nanoVg.setBlurAllowedForHud(showHud && moduleManager.hud.blurHud.isEnabled());

            boolean needBlur = (showGui && moduleManager.clickGui.blurRadius.asFloat() > 0.2f && clickGuiController.getBlurFactor() > 0.02f)
                    || (showHud && moduleManager.hud.blurHud.isEnabled())
                    || (inWorld && canDrawOverlay && moduleManager.motionBlur.isEnabled())
                    || (inWorld && canDrawOverlay && moduleManager.scoreboard.isEnabled() && moduleManager.scoreboard.blur.isEnabled())
                    || (inWorld && canDrawOverlay && moduleManager.tabList.isEnabled() && moduleManager.tabList.blur.isEnabled()
                    && mc.options != null && mc.options.playerListKey != null && mc.options.playerListKey.isPressed());

            if (needBlur) {
                try {
                    float radius = showGui
                            ? moduleManager.clickGui.blurRadius.asFloat() * clickGuiController.getBlurFactor()
                            : (moduleManager.motionBlur.isEnabled()
                            ? Math.max(3f, moduleManager.motionBlur.strength.asFloat() * 7f)
                            : Math.max(4f, moduleManager.clickGui.blurRadius.asFloat() * 0.72f));
                    if (radius > 0.2f) {
                        nanoVg.updateBlurTexture(glGuard.getSavedDrawFbo(), fbW, fbH, radius);
                    } else {
                        nanoVg.clearBlurTexture();
                    }
                } catch (Throwable blurErr) {
                    if (!loggedBlurError) {
                        loggedBlurError = true;
                        blurErr.printStackTrace(System.err);
                    }
                }
            } else {
                nanoVg.clearBlurTexture();
            }

            glGuard.prepareForNanoVg();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, glGuard.getSavedDrawFbo());
            GL11.glViewport(0, 0, fbW, fbH);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);

            boolean editMode = clickGuiController.isHudEditMode() || isChat;
            if (showHud || editMode || showVisuals) {
                float hudScale = resolveHudScale(win);
                float hudScreenW = fbW / hudScale;
                float hudScreenH = fbH / hudScale;
                nanoVg.beginFrame(hudScreenW, hudScreenH, hudScale);
                if (isGameMenu) {
                    Render2D.drawRoundedRect(nanoVg.handle(), 0f, 0f, hudScreenW, hudScreenH, 0f, 0x3A000000);
                }
                if (inWorld && canDrawOverlay) {
                    visualRenderer.renderWorldVisuals(mc, moduleManager, nanoVg, palette, hudScreenW, hudScreenH, dt);
                }
                if (showHud || editMode) {
                    float pauseDim = isGameMenu ? 0.35f : 1.0f;
                    long vgh = nanoVg.handle();
                    for (HudElement el : hudElements) {
                        boolean active = el.isActive();
                        boolean shouldShow = editMode || (active && el.hasRenderableContent(mc));
                        float anim = el.updateEnterAnim(dt, shouldShow);
                        if (anim <= 0.002f) continue;

                        el.prepareSize(mc, nanoVg);
                        float ex = el.getPixelX(hudScreenW);
                        float ey = el.getPixelY(hudScreenH);
                        float es = el.getElementScale();

                        float eased = HudElement.enterEase(anim);
                        float popAlpha = Math.max(0f, Math.min(1f, eased * 1.15f)) * pauseDim;
                        float popSlide = (1f - Math.max(0f, Math.min(1f, eased))) * 10f;
                        float popScale = 0.94f + 0.06f * eased;

                        NanoVG.nvgSave(vgh);
                        NanoVG.nvgGlobalAlpha(vgh, popAlpha);
                        // Fixed HUD scale pivot: pop-scale around scaled center, element-scale around (ex, ey)
                        float cx = ex + el.getScaledWidth() * 0.5f;
                        float cy = ey + el.getScaledHeight() * 0.5f;
                        if (Math.abs(popScale - 1f) > 0.0005f || popSlide > 0.05f) {
                            NanoVG.nvgTranslate(vgh, cx, cy + popSlide);
                            NanoVG.nvgScale(vgh, popScale, popScale);
                            NanoVG.nvgTranslate(vgh, -cx, -cy);
                        }
                        if (Math.abs(es - 1f) > 0.005f) {
                            NanoVG.nvgTranslate(vgh, ex, ey);
                            NanoVG.nvgScale(vgh, es, es);
                            NanoVG.nvgTranslate(vgh, -ex, -ey);
                        }
                        el.render(mc, nanoVg, palette, ex, ey, hudScreenW, hudScreenH, editMode, dt);
                        NanoVG.nvgRestore(vgh);
                    }
                    if (editMode) {
                        clickGuiController.renderHudEditorOutlines(nanoVg, palette, hudScreenW, hudScreenH);
                    }
                    if (moduleManager.aspectRatio.isEnabled() && !moduleManager.aspectRatio.hudOnTop.isEnabled()) {
                        visualRenderer.renderAspectRatioBars(moduleManager, nanoVg.handle(), palette, hudScreenW, hudScreenH, dt);
                    }
                }
                nanoVg.endFrame();
            }
            if (showGui) {
                nanoVg.beginFrame(screenW, screenH, uiScale);
                clickGuiController.render(nanoVg, palette, screenW, screenH, dt);
                nanoVg.endFrame();
            }
        } catch (Throwable err) {
            if (!loggedRenderError) {
                loggedRenderError = true;
                err.printStackTrace(System.err);
            }
            if (err instanceof LinkageError) {
                unloadRequested = true;
                performUnload(mc);
            }
        } finally {
            glGuard.restore();
        }
    }

    private float onModifyFov(float originalFov, float tickDelta, boolean changingFov) {
        if (unloadRequested || unloaded) return originalFov;
        if (moduleManager.zoom.isEnabled() || moduleManager.zoom.getZoomBlend() > 0.001f) {
            return moduleManager.zoom.modifyFov(originalFov);
        }
        return originalFov;
    }

    private float onModifyFovMultiplier(float originalMultiplier) {
        if (unloadRequested || unloaded) return originalMultiplier;
        if (moduleManager.dynamicFov.isEnabled()) {
            return moduleManager.dynamicFov.computeMultiplier(MinecraftClient.getInstance(), originalMultiplier);
        }
        return originalMultiplier;
    }

    private boolean onEntityLookDelta(Object entityObj, double cursorDeltaX, double cursorDeltaY) {
        if (unloadRequested || unloaded || inScaledLook) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || entityObj != mc.player) return false;

        if (moduleManager.freeLook.isFreeLooking()) {
            moduleManager.freeLook.updateCameraRotation(cursorDeltaX, cursorDeltaY);
            return true;
        }
        if (moduleManager.freecam.isFreecamActive()) {
            moduleManager.freecam.updateLookDelta(cursorDeltaX, cursorDeltaY);
            return true;
        }
        if (moduleManager.zoom.isEnabled() && moduleManager.zoom.mouseSensitivityReduction.isEnabled()) {
            double mult = moduleManager.zoom.getLookSensitivityMultiplier();
            if (mult < 0.999) {
                inScaledLook = true;
                try {
                    mc.player.changeLookDirection(cursorDeltaX * mult, cursorDeltaY * mult);
                } finally {
                    inScaledLook = false;
                }
                return true;
            }
        }
        return false;
    }

    private void onCameraUpdate(
            Object cameraObj, Object areaObj, Object focusedEntityObj,
            boolean thirdPerson, boolean inverseView, float tickDelta
    ) {
        if (unloadRequested || unloaded || !(cameraObj instanceof Camera camera)) return;
        moduleManager.freeLook.applyToCamera(camera, thirdPerson);
    }

    private boolean onHurtCam(Object matrixStackObj, float tickDelta) {
        if (unloadRequested || unloaded) return false;
        if (moduleManager.noRender.isEnabled()) {
            if (moduleManager.noRender.hideHurtCam.isEnabled()) {
                return true;
            }
            float strength = moduleManager.noRender.hurtCamStrength.asFloat();
            if (strength <= 0.02f) {
                return true;
            }
            if (strength < 0.98f && matrixStackObj instanceof MatrixStack matrices) {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null && mc.player != null && mc.player.hurtTime > 0) {
                    float f = (mc.player.hurtTime - tickDelta) / Math.max(1f, mc.player.maxHurtTime);
                    float tilt = MathHelper.sin(f * f * f * f * (float) Math.PI) * 14.0f * strength;
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-tilt));
                }
                return true;
            }
        }
        return false;
    }

    private boolean onShowFloatingItem(Object itemStackObj) {
        if (unloadRequested || unloaded) return false;
        if (itemStackObj instanceof ItemStack stack && stack.isOf(Items.TOTEM_OF_UNDYING)) {
            if (moduleManager.totemEffects.isEnabled()) {
                moduleManager.totemEffects.onLocalTotemPop(MinecraftClient.getInstance());
            }
            if (moduleManager.noRender.isEnabled() && moduleManager.noRender.hideTotem.isEnabled()) {
                return true;
            }
        }
        return false;
    }

    private int onFireOverlayEnter(Object matrixStackObj) {
        if (unloadRequested || unloaded) return 0;
        if (moduleManager.noRender.isEnabled()) {
            if (moduleManager.noRender.hideFire.isEnabled()) {
                return 1; // Fully suppress vanilla fire overlay
            }
            float lowOff = moduleManager.noRender.lowFireOffset.asFloat();
            if (lowOff < -0.01f && matrixStackObj instanceof MatrixStack matrices) {
                matrices.push();
                matrices.translate(0f, lowOff, 0f);
                return 2; // Pushed, must pop on exit
            }
        }
        return 0;
    }

    private void onFireOverlayExit(Object matrixStackObj) {
        if (matrixStackObj instanceof MatrixStack matrices) {
            matrices.pop();
        }
    }

    private boolean onDrawHandledTooltip(Object screenObj, Object drawContextObj, int mouseX, int mouseY) {
        if (unloadRequested || unloaded) return false;
        if (moduleManager.shulkerPreview.isEnabled()
                && screenObj instanceof HandledScreen<?> screen
                && drawContextObj instanceof DrawContext ctx) {
            return moduleManager.shulkerPreview.renderTooltip(screen, ctx, mouseX, mouseY);
        }
        return false;
    }

    private long onModifyTime(long originalTime) {
        if (unloadRequested || unloaded) return originalTime;
        if (moduleManager.timeChanger.isEnabled()) {
            return moduleManager.timeChanger.resolveOverrideTime(originalTime);
        }
        if (moduleManager.ambience.isEnabled()) {
            return moduleManager.ambience.resolveOverrideTime(originalTime);
        }
        return originalTime;
    }

    private float onModifyWeatherGradient(boolean thunder, float originalGradient) {
        if (unloadRequested || unloaded) return originalGradient;
        if (moduleManager.weather.isEnabled()) {
            return moduleManager.weather.modifyGradient(thunder, originalGradient);
        }
        return originalGradient;
    }

    private int onModifySwingDuration(Object livingEntityObj, int originalDuration) {
        if (unloadRequested || unloaded) return originalDuration;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (moduleManager.swingAnimation.isEnabled() && mc != null && livingEntityObj == mc.player) {
            float spd = Math.max(0.25f, moduleManager.swingAnimation.swingSpeed.asFloat());
            return Math.max(2, Math.min(24, Math.round(originalDuration / spd)));
        }
        return originalDuration;
    }

    private boolean onItemEntityRenderEnter(Object stateObj, Object matrixStackObj) {
        if (unloadRequested || unloaded) return false;
        if (moduleManager.itemPhysics.isEnabled() && matrixStackObj instanceof MatrixStack matrices) {
            matrices.push();
            matrices.translate(0.0f, -0.06f, 0.0f);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
            float spinSpd = moduleManager.itemPhysics.spinSpeed.asFloat();
            if (spinSpd > 0.01f) {
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(AetherBridge.getItemSpinAngle() * spinSpd));
            }
            return true;
        }
        return false;
    }

    private void onItemEntityRenderExit(Object matrixStackObj) {
        if (matrixStackObj instanceof MatrixStack matrices) {
            matrices.pop();
        }
    }

    private boolean onSendChatMessage(String rawText) {
        if (unloadRequested || unloaded || rawText == null) return false;
        String text = rawText.trim();
        if (!text.startsWith(".")) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return false;
        return executeDotCommand(mc, text);
    }

    private void onReceiveChatMessage(Object textObj) {
        if (unloadRequested || unloaded || !(textObj instanceof Text text)) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        String raw = text.getString();
        if (moduleManager.autoTpAccept.isEnabled()) {
            moduleManager.autoTpAccept.onChatMessage(raw);
        }
        if (moduleManager.chatEnhancements.isEnabled()) {
            moduleManager.chatEnhancements.onIncomingChat(mc, raw, moduleManager.nameProtect);
        }
    }

    private boolean onKey(long window, int action, Object keyInputObj) {
        if (unloadRequested || unloaded) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || !(keyInputObj instanceof KeyInput ki)) return false;

        int key = ki.key();
        Integer panicVal = moduleManager.clickGui.panicKey.getValue();
        int panic = panicVal != null ? panicVal : GLFW.GLFW_KEY_UNKNOWN;
        if (action == GLFW.GLFW_PRESS) {
            int mods = ki.modifiers();
            if ((key == GLFW.GLFW_KEY_DELETE && (mods & GLFW.GLFW_MOD_CONTROL) != 0 && (mods & GLFW.GLFW_MOD_SHIFT) != 0)
                    || (panic > 0 && key == panic)) {
                unloadRequested = true;
                performUnload(mc);
                return true;
            }
            if (moduleManager.screenshotPro.isEnabled() && mc.options != null && mc.options.screenshotKey != null
                    && mc.options.screenshotKey.matchesKey(ki)) {
                moduleManager.screenshotPro.onScreenshotKeyPressed(mc);
            }
        }

        if (clickGuiController.onKey(mc, key, ki.scancode(), ki.modifiers(), action)) {
            return true;
        }

        if (mc.currentScreen == null) {
            if (moduleManager.invArranger.onKey(key, action)) {
                return true;
            }
            if (moduleManager.maceHelper.onKey(key, action)) {
                return true;
            }
        }

        if (action == GLFW.GLFW_PRESS && mc.currentScreen == null && key != GLFW.GLFW_KEY_UNKNOWN) {
            if (handleModuleBindPress(mc, key)) {
                return true;
            }
        }
        if (action == GLFW.GLFW_RELEASE && key != GLFW.GLFW_KEY_UNKNOWN) {
            handleHoldModuleRelease(key);
        }
        return false;
    }

    private boolean handleModuleBindPress(MinecraftClient mc, int code) {
        for (Module m : moduleManager.getModules()) {
            if (m == moduleManager.clickGui) continue;
            Integer bind = m.getKeybind().getValue();
            if (bind != null && bind == code) {
                if (m == moduleManager.zoom && "Удержание".equals(moduleManager.zoom.zoomMode.getValue())) {
                    if (!m.isEnabled()) m.setEnabled(true);
                    continue;
                }
                if (m == moduleManager.freeLook && "Удержание".equals(moduleManager.freeLook.mode.getValue())) {
                    if (!m.isEnabled()) m.setEnabled(true);
                    continue;
                }
                m.toggle();
                soundEngine.playToggle(
                        mc,
                        m.isEnabled(),
                        moduleManager.clickGui.uiSounds.isEnabled(),
                        moduleManager.clickGui.soundVolume.asFloat()
                );
                if (moduleManager.notifications.isEnabled()) {
                    ToastManager.get().pushModuleToggle(m, moduleManager.notifications);
                }
                configManager.saveClientConfig(moduleManager, hudElements);
            }
        }
        if (moduleManager.clickPearl.key.getValue() == code) {
            moduleManager.clickPearl.triggerThrow(mc);
            return true;
        }
        if (moduleManager.fastSwap.key.getValue() == code) {
            moduleManager.fastSwap.triggerSwap(mc);
            return true;
        }
        return false;
    }

    private void handleHoldModuleRelease(int code) {
        Integer zoomKey = moduleManager.zoom.getKeybind().getValue();
        if (zoomKey != null && code == zoomKey
                && "Удержание".equals(moduleManager.zoom.zoomMode.getValue())
                && moduleManager.zoom.isEnabled()) {
            moduleManager.zoom.setEnabled(false);
        }
        Integer flKey = moduleManager.freeLook.getKeybind().getValue();
        if (flKey != null && code == flKey
                && "Удержание".equals(moduleManager.freeLook.mode.getValue())
                && moduleManager.freeLook.isEnabled()) {
            moduleManager.freeLook.setEnabled(false);
        }
    }

    private boolean onChar(long window, Object charInputObj) {
        if (unloadRequested || unloaded) return false;
        if (charInputObj instanceof CharInput ci && ci.isValidChar()) {
            return clickGuiController.onChar(ci.codepoint(), ci.asString());
        }
        return false;
    }

    private boolean onMouseButton(long window, Object mouseInputObj, int action) {
        if (unloadRequested || unloaded) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null || !(mouseInputObj instanceof MouseInput mi)) return false;

        int button = mi.button();
        int mouseKeycode = -100 - button;

        if (action == GLFW.GLFW_RELEASE) {
            handleHoldModuleRelease(mouseKeycode);
        }

        if (action == GLFW.GLFW_PRESS && mc.currentScreen == null && !clickGuiController.isOpen()) {
            keystrokesHud.recordMouseClick(button);
            handleModuleBindPress(mc, mouseKeycode);

            if (button == 0 && mc.crosshairTarget instanceof EntityHitResult ehr) {
                targetHud.onAttackEntity(ehr.getEntity());
                comboCounterHud.onAttackEntity(ehr.getEntity(), mc.player);
                visualRenderer.onAttackEntity(ehr.getEntity());
                if (moduleManager.hitSound.isEnabled()) {
                    boolean isCrit = mc.player != null && mc.player.fallDistance > 0f && !mc.player.isOnGround();
                    soundEngine.playHitSound(
                            mc,
                            moduleManager.hitSound.sound.getValue(),
                            moduleManager.hitSound.volume.asFloat(),
                            moduleManager.hitSound.pitch.asFloat(),
                            moduleManager.hitSound.pitchRandomness.asFloat(),
                            moduleManager.hitSound.critBoost.isEnabled(),
                            isCrit
                    );
                }
            }
            if (button == 2) {
                if (moduleManager.clickGui.middleClickFriend.isEnabled()
                        && mc.crosshairTarget instanceof EntityHitResult ehr
                        && ehr.getEntity() instanceof PlayerEntity pe) {
                    String name = pe.getName().getString();
                    boolean isFriend = FriendsManager.get().isFriend(name);
                    if (isFriend) {
                        FriendsManager.get().removeFriend(name);
                        ToastManager.get().push(I18n.tr("Друзья", "Friends"),
                                name + I18n.tr(" удалён из друзей", " removed from friends"), 0xFFF43F5E);
                    } else {
                        FriendsManager.get().addFriend(name);
                        ToastManager.get().push(I18n.tr("Друзья", "Friends"),
                                name + I18n.tr(" добавлен в друзья", " added to friends"), 0xFF10B981);
                    }
                    soundEngine.playClick(mc, moduleManager.clickGui.uiSounds.isEnabled(),
                            moduleManager.clickGui.soundVolume.asFloat());
                } else if (moduleManager.clickPearl.middleClick.isEnabled()) {
                    moduleManager.clickPearl.triggerThrow(mc);
                }
            }
        }

        if (action == GLFW.GLFW_PRESS && mc.currentScreen instanceof HandledScreen<?> handled) {
            if (moduleManager.itemScroller.isEnabled()) {
                Slot slot = ShulkerPreviewModule.resolveFocusedSlot(handled);
                if (slot != null && slot.hasStack()) {
                    if (moduleManager.itemScroller.onSlotClick(handled, slot, slot.id, button, SlotActionType.QUICK_MOVE)) {
                        return true;
                    }
                }
            }
        }

        boolean inChat = mc.currentScreen instanceof ChatScreen;
        if (inChat) {
            Window win = mc.getWindow();
            syncCursorProjection(win);
            float hudScale = resolveHudScale(win);
            float hudW = Math.max(1, win.getFramebufferWidth()) / hudScale;
            float hudH = Math.max(1, win.getFramebufferHeight()) / hudScale;
            if (clickGuiController.onChatHudMouseButton(mc, button, action, hudW, hudH)) {
                return true;
            }
        }

        if (clickGuiController.isOpen()) {
            Window win = mc.getWindow();
            syncCursorProjection(win);
            float uiScale = resolveUiScale(win);
            float hudScale = resolveHudScale(win);
            float uiW = Math.max(1, win.getFramebufferWidth()) / uiScale;
            float uiH = Math.max(1, win.getFramebufferHeight()) / uiScale;
            float hudW = Math.max(1, win.getFramebufferWidth()) / hudScale;
            float hudH = Math.max(1, win.getFramebufferHeight()) / hudScale;
            return clickGuiController.onMouseButton(mc, button, action, uiW, uiH, hudW, hudH);
        }
        return false;
    }

    private boolean hasActiveOverlayVisuals() {
        return moduleManager.esp.isEnabled()
                || moduleManager.tracers.isEnabled()
                || moduleManager.targetEsp.isEnabled()
                || moduleManager.arrows.isEnabled()
                || moduleManager.jumpCircles.isEnabled()
                || moduleManager.trails.isEnabled()
                || moduleManager.hitParticles.isEnabled()
                || moduleManager.crosshair.isEnabled()
                || moduleManager.ambience.isEnabled()
                || moduleManager.particles.isEnabled()
                || moduleManager.worldParticles.isEnabled()
                || moduleManager.killEffect.isEnabled()
                || moduleManager.damageVignette.isEnabled()
                || moduleManager.chams.isEnabled()
                || moduleManager.motionBlur.isEnabled()
                || moduleManager.breadcrumbs.isEnabled()
                || moduleManager.projectiles.isEnabled()
                || moduleManager.itemEsp.isEnabled()
                || moduleManager.blockOverlay.isEnabled()
                || moduleManager.holeEsp.isEnabled()
                || moduleManager.hitColor.isEnabled()
                || moduleManager.hpCounter.isEnabled()
                || moduleManager.hitboxes.isEnabled()
                || moduleManager.timeChanger.isEnabled()
                || moduleManager.weather.isEnabled()
                || moduleManager.scoreboard.isEnabled()
                || moduleManager.tabList.isEnabled()
                || moduleManager.cosmetics.isEnabled()
                || moduleManager.colorFilter.isEnabled()
                || moduleManager.notifications.isEnabled()
                || moduleManager.aspectRatio.isEnabled()
                || moduleManager.chinaHat.isEnabled()
                || moduleManager.pearlPredict.isEnabled()
                || moduleManager.itemRadius.isEnabled()
                || moduleManager.totemEffects.isEnabled()
                || moduleManager.waypoints.isEnabled()
                || moduleManager.customHotbar.isEnabled()
                || moduleManager.hpFocus.isEnabled()
                || moduleManager.tntTimer.isEnabled()
                || moduleManager.saturationOverlay.isEnabled()
                || (moduleManager.zoom.isEnabled() && moduleManager.zoom.vignette.isEnabled())
                || (moduleManager.autoSprint.isEnabled() && moduleManager.autoSprint.sprintParticles.isEnabled())
                || ToastManager.get().hasActive();
    }

    private void onCursorPos(long window, double rawX, double rawY) {
        if (unloadRequested || unloaded) return;
        this.rawMouseX = rawX;
        this.rawMouseY = rawY;
        this.hasCursorPos = true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        syncCursorProjection(mc.getWindow());
        if (moduleManager.freecam.isFreecamActive() && mc.player != null) {
            moduleManager.freecam.syncCameraRotation(mc.player.getYaw(), mc.player.getPitch());
        }
    }

    private boolean executeDotCommand(MinecraftClient mc, String text) {
        String[] parts = text.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        switch (cmd) {
            case ".help" -> {
                sendLocalMsg(mc, "§bAether §7Команды: §f.friend §7| §f.wp §7| §f.toggle <mod> §7| §f.bind <mod> <key|none> §7| §f.config <save|load|list> §7| §f.panic");
                return true;
            }
            case ".panic" -> {
                unloadRequested = true;
                return true;
            }
            case ".friend", ".f" -> {
                handleFriendCommand(mc, parts);
                return true;
            }
            case ".wp", ".waypoint" -> {
                handleWaypointCommand(mc, parts);
                return true;
            }
            case ".toggle", ".t" -> {
                if (parts.length < 2) {
                    sendLocalMsg(mc, "§7Использование: §f.toggle <id или имя>");
                    return true;
                }
                Module m = findModuleByQuery(parts[1]);
                if (m == null) {
                    sendLocalMsg(mc, "§cМодуль не найден: §f" + parts[1]);
                } else {
                    m.toggle();
                    configManager.saveClientConfig(moduleManager, hudElements);
                    sendLocalMsg(mc, "§f" + m.getName() + " §7-> " + (m.isEnabled() ? "§aON" : "§cOFF"));
                }
                return true;
            }
            case ".bind" -> {
                if (parts.length < 3) {
                    sendLocalMsg(mc, "§7Использование: §f.bind <модуль> <клавиша|none>");
                    return true;
                }
                Module m = findModuleByQuery(parts[1]);
                if (m == null) {
                    sendLocalMsg(mc, "§cМодуль не найден: §f" + parts[1]);
                } else {
                    int code = parseKeyName(parts[2]);
                    m.getKeybind().setValue(code);
                    configManager.saveClientConfig(moduleManager, hudElements);
                    sendLocalMsg(mc, "§f" + m.getName() + " §7бинд -> §b" + m.getKeybind().getKeyLabel());
                }
                return true;
            }
            case ".config", ".cfg" -> {
                if (parts.length == 1 || parts[1].equalsIgnoreCase("list")) {
                    sendLocalMsg(mc, "§7Конфиги: §f" + String.join(", ", configManager.listAvailableConfigs()));
                } else if (parts.length >= 3 && parts[1].equalsIgnoreCase("save")) {
                    boolean ok = configManager.saveNamedConfig(parts[2], moduleManager, hudElements);
                    sendLocalMsg(mc, ok ? "§aКонфиг сохранён: §f" + parts[2] : "§cОшибка сохранения.");
                } else if (parts.length >= 3 && parts[1].equalsIgnoreCase("load")) {
                    boolean ok = configManager.loadNamedConfig(parts[2], moduleManager, hudElements);
                    sendLocalMsg(mc, ok ? "§aКонфиг загружен: §f" + parts[2] : "§cКонфиг не найден: §f" + parts[2]);
                } else {
                    sendLocalMsg(mc, "§7Использование: §f.config list §7| §f.config save <имя> §7| §f.config load <имя>");
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void handleFriendCommand(MinecraftClient mc, String[] parts) {
        if (parts.length == 1 || (parts.length == 2 && parts[1].equalsIgnoreCase("list"))) {
            Set<String> friends = FriendsManager.get().getFriends();
            sendLocalMsg(mc, friends.isEmpty() ? "§7Список друзей пуст." : "§7Друзья: §a" + String.join(", ", friends));
        } else if (parts.length >= 2 && parts[1].equalsIgnoreCase("clear")) {
            FriendsManager.get().clear();
            sendLocalMsg(mc, "§7Список друзей очищен.");
            ToastManager.get().push(I18n.tr("Друзья", "Friends"), I18n.tr("Список очищен", "List cleared"), 0xFFF43F5E);
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("add") || parts[1].equals("+"))) {
            String name = parts[2];
            boolean added = FriendsManager.get().addFriend(name);
            sendLocalMsg(mc, added ? "§a" + name + " §7добавлен в друзья." : "§e" + name + " §7уже в друзьях.");
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("remove") || parts[1].equalsIgnoreCase("del") || parts[1].equals("-"))) {
            String name = parts[2];
            boolean removed = FriendsManager.get().removeFriend(name);
            sendLocalMsg(mc, removed ? "§c" + name + " §7удалён из друзей." : "§e" + name + " §7не найден.");
        } else {
            sendLocalMsg(mc, "§7Использование: §f.friend add <ник> §7| §f.friend del <ник> §7| §f.friend list §7| §f.friend clear");
        }
    }

    private void handleWaypointCommand(MinecraftClient mc, String[] parts) {
        if (mc.player == null || mc.world == null) return;
        if (parts.length == 1 || parts[1].equalsIgnoreCase("list")) {
            var wps = moduleManager.waypoints.getWaypoints();
            if (wps.isEmpty()) {
                sendLocalMsg(mc, "§7Меток пока нет. Добавьте через §f.wp add <имя>");
            } else {
                StringBuilder sb = new StringBuilder("§7Метки: ");
                for (int i = 0; i < wps.size(); i++) {
                    var wp = wps.get(i);
                    if (i > 0) sb.append("§7, ");
                    sb.append("§b").append(wp.name).append(" §7(").append((int) wp.x).append(",").append((int) wp.y).append(",").append((int) wp.z).append(")");
                }
                sendLocalMsg(mc, sb.toString());
            }
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("add") || parts[1].equals("+"))) {
            String name = parts[2];
            String dim = mc.world.getRegistryKey().getValue().toString();
            String worldKey = WaypointsModule.resolveCurrentWorldKey(mc);
            moduleManager.waypoints.addWaypoint(name, mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    moduleManager.waypoints.color.getValue(), dim, worldKey);
            if (!moduleManager.waypoints.isEnabled()) {
                moduleManager.waypoints.setEnabled(true);
            }
            sendLocalMsg(mc, "§aМетка добавлена: §f" + name);
        } else if (parts.length >= 3 && (parts[1].equalsIgnoreCase("del") || parts[1].equalsIgnoreCase("remove") || parts[1].equals("-"))) {
            boolean ok = moduleManager.waypoints.removeWaypoint(parts[2]);
            sendLocalMsg(mc, ok ? "§cМетка удалена: §f" + parts[2] : "§eМетка не найдена: §f" + parts[2]);
        } else if (parts.length >= 2 && parts[1].equalsIgnoreCase("clear")) {
            moduleManager.waypoints.clearWaypoints();
            sendLocalMsg(mc, "§7Все метки удалены.");
        } else {
            sendLocalMsg(mc, "§7Использование: §f.wp add <имя> §7| §f.wp del <имя> §7| §f.wp list §7| §f.wp clear");
        }
    }

    private Module findModuleByQuery(String query) {
        if (query == null || query.isBlank()) return null;
        Module exact = moduleManager.getById(query);
        if (exact != null) return exact;
        String q = query.toLowerCase(Locale.ROOT);
        for (Module m : moduleManager.getModules()) {
            if (m.getName().toLowerCase(Locale.ROOT).contains(q) || m.getId().toLowerCase(Locale.ROOT).contains(q)) {
                return m;
            }
        }
        return null;
    }

    private static int parseKeyName(String raw) {
        if (raw == null || raw.equalsIgnoreCase("none") || raw.equalsIgnoreCase("off")) {
            return GLFW.GLFW_KEY_UNKNOWN;
        }
        String u = raw.toUpperCase(Locale.ROOT);
        if (u.length() == 1 && u.charAt(0) >= 'A' && u.charAt(0) <= 'Z') {
            return GLFW.GLFW_KEY_A + (u.charAt(0) - 'A');
        }
        return switch (u) {
            case "RSHIFT" -> GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "LSHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "LALT", "ALT" -> GLFW.GLFW_KEY_LEFT_ALT;
            case "RALT" -> GLFW.GLFW_KEY_RIGHT_ALT;
            case "LCTRL", "CTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "RCTRL" -> GLFW.GLFW_KEY_RIGHT_CONTROL;
            case "M4" -> -103;
            case "M5" -> -104;
            default -> GLFW.GLFW_KEY_UNKNOWN;
        };
    }

    private static void sendLocalMsg(MinecraftClient mc, String msg) {
        if (mc.inGameHud != null && mc.inGameHud.getChatHud() != null) {
            mc.inGameHud.getChatHud().addMessage(Text.literal("§7[§bAether§7] " + msg));
        }
    }

    private boolean onMouseScroll(long window, double horizontal, double vertical) {
        if (unloadRequested || unloaded) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (clickGuiController.isOpen()) {
            return clickGuiController.onScroll(vertical);
        }
        if (mc != null && mc.currentScreen instanceof HandledScreen<?> handled && moduleManager.itemScroller.isEnabled()) {
            if (moduleManager.itemScroller.onHandledScreenScroll(mc, handled, vertical)) {
                return true;
            }
        }
        if (mc != null && mc.currentScreen == null && moduleManager.zoom.isEnabled()) {
            if (moduleManager.zoom.onMouseScroll(vertical)) {
                return true;
            }
        }
        return false;
    }

    private void performUnload(MinecraftClient mc) {
        if (unloaded) return;
        unloaded = true;
        try {
            try {
                configManager.saveClientConfig(moduleManager, hudElements);
                configManager.saveWaypoints(moduleManager.waypoints);
            } catch (Throwable ignored) {
            }
            try {
                for (Module m : moduleManager.getModules()) {
                    if (m.isEnabled()) {
                        m.setEnabled(false);
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                visualRenderer.reset();
            } catch (Throwable ignored) {
            }
            try {
                clickGuiController.forceCloseImmediate(mc);
            } catch (Throwable ignored) {
            }
            try {
                HitColorApplier.restore(mc);
            } catch (Throwable ignored) {
            }
            try {
                DiscordIpcClient.shutdownExecutor();
            } catch (Throwable ignored) {
            }
            try {
                soundEngine.destroy();
            } catch (Throwable ignored) {
            }
            try {
                glGuard.save();
                try {
                    glGuard.prepareForNanoVg();
                    nanoVg.destroy();
                } finally {
                    glGuard.restore();
                }
            } catch (Throwable ignored) {
            }
        } finally {
            AetherBridge.clearHooks();
            try {
                System.clearProperty("aether.client.active");
                System.clearProperty("aether.agent.loaded");
            } catch (Throwable ignored) {
            }
            instance = null;
        }
    }

    public boolean onApplySwingOffset(Object matrixStackObj, Object armObj, float swingProgress) {
        if (!moduleManager.swingAnimation.isEnabled()) return false;
        if (!(matrixStackObj instanceof MatrixStack matrices)) return false;
        if (!(armObj instanceof Arm arm)) return false;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        if (moduleManager.swingAnimation.ignoreMining.isEnabled() && mc.interactionManager != null && mc.interactionManager.isBreakingBlock()) {
            return false;
        }
        if (moduleManager.swingAnimation.onlyAttacking.isEnabled() && mc.targetedEntity == null) {
            return false;
        }
        if (!moduleManager.swingAnimation.offhandSwing.isEnabled() && arm != mc.player.getMainArm()) {
            return false;
        }

        int side = arm == Arm.RIGHT ? 1 : -1;
        float vmMult = moduleManager.viewmodel.isEnabled() ? moduleManager.viewmodel.swingMultiplier.asFloat() : 1.0f;
        float progress = Math.max(0f, Math.min(1f, swingProgress * moduleManager.swingAnimation.swingSpeed.asFloat() * vmMult));
        if (moduleManager.swingAnimation.smoothReturn.isEnabled()) {
            progress = (float) Math.sin(progress * Math.PI * 0.5);
        }
        float sin1 = MathHelper.sin(progress * progress * (float) Math.PI);
        float sin2 = MathHelper.sin(MathHelper.sqrt(progress) * (float) Math.PI);
        float pitchAngle = moduleManager.swingAnimation.angle.asFloat();
        float strength = moduleManager.swingAnimation.strength.asFloat();
        String style = moduleManager.swingAnimation.mode.getValue();
        float sinSmooth = (float) (Math.sin(progress * Math.PI) * 0.5f);

        switch (style) {
            case "Chop" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * -20.0F * side * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.translate(0.4F * side, 0.2F, 0.2F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            }
            case "Twist" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(80.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -90.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((sin1 - sin2) * 60.0F * side * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30.0F));
            }
            case "Swipe" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(70.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-20.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((sin2 * sin1) * -5.0F * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((sin2 * sin1) * -120.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70.0F));
            }
            case "Down" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * -5.0F * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -155.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F));
            }
            case "Smooth" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (45.0F + sin1 * -20.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * sin2 * -20.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -45.0F));
                matrices.translate(0, -0.1f * sin2, 0);
            }
            case "Smooth 2" -> {
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.translate(0, -0.1f * sin2, 0);
            }
            case "Power" -> {
                matrices.translate((-sinSmooth * sinSmooth * sin1) * side * strength, 0, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(61.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((sin2 * sin1) * -5.0F * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((sin2 * sin1) * -30.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sinSmooth * -60.0F * strength));
            }
            case "Feast" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * 75.0F * side * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -45.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            }
            case "Вращение" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (45.0F + sin2 * 80.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * (sin1 - sin2) * 50.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -70.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -45.0F));
            }
            case "Компактный" -> {
                matrices.scale(0.85f, 0.85f, 0.85f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (35.0F + sin2 * -15.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * sin2 * -12.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -50.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -35.0F));
            }
            case "1.7 Vanilla" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (45.0F + sin1 * -20.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * sin2 * -20.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -45.0F));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    public boolean onApplyEquipOffset(Object matrixStackObj, Object armObj, float equipProgress) {
        boolean vmOn = moduleManager.viewmodel.isEnabled();
        boolean noEquip = moduleManager.swingAnimation.isEnabled() && moduleManager.swingAnimation.noEquipReset.isEnabled();
        if (!vmOn && !noEquip) return false;
        if (!(matrixStackObj instanceof MatrixStack matrices)) return false;
        if (!(armObj instanceof Arm arm)) return false;

        int side = arm == Arm.RIGHT ? 1 : -1;
        float eqProg = noEquip ? 0f : equipProgress;

        if (!vmOn) {
            matrices.translate((float) side * 0.56F, -0.52F + eqProg * -0.6F, -0.72F);
            return true;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.player != null) {
            if (moduleManager.viewmodel.mainHandOnly.isEnabled() && arm != mc.player.getMainArm()) {
                return false;
            }
        }

        boolean isMainHand = mc != null && mc.player != null && arm == mc.player.getMainArm();
        float offX, offY, offZ, sc;
        if (moduleManager.viewmodel.separateHands.isEnabled() && !isMainHand) {
            offX = moduleManager.viewmodel.offhandX.asFloat();
            offY = moduleManager.viewmodel.offhandY.asFloat();
            offZ = moduleManager.viewmodel.offhandZ.asFloat();
            sc = moduleManager.viewmodel.offhandScale.asFloat();
        } else {
            boolean mirror = moduleManager.viewmodel.mirrorHands.isEnabled();
            offX = moduleManager.viewmodel.posX.asFloat() * (mirror ? (float) side : 1.0f);
            offY = moduleManager.viewmodel.posY.asFloat();
            offZ = moduleManager.viewmodel.posZ.asFloat();
            sc = moduleManager.viewmodel.scale.asFloat();
        }

        matrices.translate((float) side * 0.56F + offX, -0.52F + eqProg * -0.6F + offY, -0.72F + offZ);
        if (sc != 1.0f && sc > 0.01f) {
            matrices.scale(sc, sc, sc);
        }

        boolean mirrorRot = moduleManager.viewmodel.mirrorHands.isEnabled();
        float pitch = moduleManager.viewmodel.rotPitch.asFloat();
        float yaw = moduleManager.viewmodel.rotYaw.asFloat() * (mirrorRot ? (float) side : 1.0f);
        float roll = moduleManager.viewmodel.rotRoll.asFloat() * (mirrorRot ? (float) side : 1.0f);
        if (pitch != 0f) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        if (yaw != 0f) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        if (roll != 0f) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        return true;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public static AetherClientMain getInstance() {
        return instance;
    }
}
