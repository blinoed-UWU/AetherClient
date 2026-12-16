package dev.aetherclient.bridge;

/**
 * Bootstrap-classloader bridge between transformed Minecraft 1.21.11 classes (KnotClassLoader)
 * and the injected AetherClient runtime. Kept strictly dependency-free.
 */
public final class AetherBridge {
    public interface FrameRenderHook {
        void onFrameRender(Object renderTickCounter, boolean tick);
    }

    public interface HudRenderHook {
        void onHudRender(Object drawContext, Object renderTickCounter);
    }

    public interface ClientTickHook {
        void onClientTick(Object minecraftClient);
    }

    public interface KeyHook {
        boolean onKey(long window, int action, Object keyInput);
    }

    public interface MouseButtonHook {
        boolean onMouseButton(long window, Object mouseInput, int action);
    }

    public interface CursorPosHook {
        void onCursorPos(long window, double x, double y);
    }

    public interface MouseScrollHook {
        boolean onMouseScroll(long window, double horizontal, double vertical);
    }

    public interface CharHook {
        boolean onChar(long window, Object charInput);
    }

    public interface SwingOffsetHook {
        boolean onApplySwingOffset(Object matrixStack, Object arm, float swingProgress);
    }

    public interface EquipOffsetHook {
        boolean onApplyEquipOffset(Object matrixStack, Object arm, float equipProgress);
    }

    public interface FovHook {
        float modifyFov(float originalFov, float tickDelta, boolean changingFov);
    }

    public interface FovMultiplierHook {
        float modifyFovMultiplier(float originalMultiplier);
    }

    public interface EntityLookHook {
        boolean onEntityLookDelta(Object entity, double cursorDeltaX, double cursorDeltaY);
    }

    public interface CameraUpdateHook {
        void onCameraUpdate(
                Object camera,
                Object area,
                Object focusedEntity,
                boolean thirdPerson,
                boolean inverseView,
                float tickDelta
        );
    }

    public interface HurtCamHook {
        boolean onHurtCam(Object matrixStack, float tickDelta);
    }

    public interface FloatingItemHook {
        boolean onShowFloatingItem(Object itemStack);
    }

    public interface FireOverlayHook {
        int onFireOverlayEnter(Object matrixStack);

        void onFireOverlayExit(Object matrixStack);
    }

    public interface TimeHook {
        long modifyTimeOfDay(long originalTime);
    }

    public interface WeatherGradientHook {
        float modifyWeatherGradient(boolean thunder, float originalGradient);
    }

    public interface SwingDurationHook {
        int modifyHandSwingDuration(Object livingEntity, int originalDuration);
    }

    public interface ItemPhysicsHook {
        boolean onItemEntityRenderEnter(Object itemRenderState, Object matrixStack);

        void onItemEntityRenderExit(Object matrixStack);
    }

    public interface ChatSendHook {
        boolean onSendChatMessage(String text);
    }

    public interface ChatReceiveHook {
        void onReceiveChatMessage(Object text);
    }

    public interface HandledTooltipHook {
        boolean onDrawHandledTooltip(Object handledScreen, Object drawContext, int mouseX, int mouseY);
    }

    private static volatile boolean initialized = false;
    private static volatile boolean hooksTransformed = false;

    private static volatile boolean hideScoreboard = false;
    private static volatile boolean hideTabList = false;
    private static volatile boolean hideCrosshair = false;
    private static volatile boolean hideUnderwaterOverlay = false;
    private static volatile boolean hidePortalOverlay = false;
    private static volatile boolean hideNauseaOverlay = false;
    private static volatile boolean hidePumpkinOverlay = false;
    private static volatile boolean hideBossBar = false;
    private static volatile boolean hideVanillaPotions = false;
    private static volatile boolean hideVanillaHotbar = false;
    private static volatile boolean hideVanillaNametags = false;
    private static volatile boolean hideVanillaBlockOutline = false;

    private static volatile float itemSpinAngle = 0f;
    private static volatile boolean customSkyActive = false;
    private static volatile int customSkyTopColor = 0;
    private static volatile int customSkyBottomColor = 0;
    private static volatile float lastEffectiveFov = 0f;

    private static volatile FrameRenderHook frameRenderHook;
    private static volatile HudRenderHook hudRenderHook;
    private static volatile ClientTickHook clientTickHook;
    private static volatile KeyHook keyHook;
    private static volatile MouseButtonHook mouseButtonHook;
    private static volatile CursorPosHook cursorPosHook;
    private static volatile MouseScrollHook mouseScrollHook;
    private static volatile CharHook charHook;
    private static volatile SwingOffsetHook swingOffsetHook;
    private static volatile EquipOffsetHook equipOffsetHook;
    private static volatile FovHook fovHook;
    private static volatile FovMultiplierHook fovMultiplierHook;
    private static volatile EntityLookHook entityLookHook;
    private static volatile CameraUpdateHook cameraUpdateHook;
    private static volatile HurtCamHook hurtCamHook;
    private static volatile FloatingItemHook floatingItemHook;
    private static volatile FireOverlayHook fireOverlayHook;
    private static volatile TimeHook timeHook;
    private static volatile WeatherGradientHook weatherGradientHook;
    private static volatile SwingDurationHook swingDurationHook;
    private static volatile ItemPhysicsHook itemPhysicsHook;
    private static volatile ChatSendHook chatSendHook;
    private static volatile ChatReceiveHook chatReceiveHook;
    private static volatile HandledTooltipHook handledTooltipHook;
    private static volatile Runnable unloadHandler;

    private AetherBridge() {}

    public static boolean isInitialized() {
        return initialized;
    }

    public static synchronized void markInitialized() {
        initialized = true;
        System.setProperty("aether.client.active", "true");
    }

    public static boolean areHooksTransformed() {
        return hooksTransformed;
    }

    public static synchronized void markHooksTransformed() {
        hooksTransformed = true;
    }

    public static synchronized void markHooksTransformedReset() {
        hooksTransformed = false;
    }

    public static synchronized void setUnloadHandler(Runnable handler) {
        unloadHandler = handler;
    }

    public static synchronized void setFrameRenderHook(FrameRenderHook hook) {
        frameRenderHook = hook;
    }

    public static synchronized void registerHooks(
            FrameRenderHook frameRender,
            HudRenderHook hudRender,
            ClientTickHook tick,
            KeyHook key,
            MouseButtonHook mouseBtn,
            CursorPosHook cursor,
            MouseScrollHook scroll
    ) {
        registerHooks(frameRender, hudRender, tick, key, mouseBtn, cursor, scroll, null);
    }

    public static synchronized void registerHooks(
            FrameRenderHook frameRender,
            HudRenderHook hudRender,
            ClientTickHook tick,
            KeyHook key,
            MouseButtonHook mouseBtn,
            CursorPosHook cursor,
            MouseScrollHook scroll,
            CharHook charCb
    ) {
        frameRenderHook = frameRender;
        hudRenderHook = hudRender;
        clientTickHook = tick;
        keyHook = key;
        mouseButtonHook = mouseBtn;
        cursorPosHook = cursor;
        mouseScrollHook = scroll;
        charHook = charCb;
    }

    public static synchronized void setCharHook(CharHook charCb) {
        charHook = charCb;
    }

    public static synchronized void registerSwingHooks(SwingOffsetHook swing, EquipOffsetHook equip) {
        swingOffsetHook = swing;
        equipOffsetHook = equip;
    }

    public static synchronized void registerCameraHooks(
            FovHook fov,
            FovMultiplierHook fovMult,
            EntityLookHook look,
            CameraUpdateHook camUpdate,
            HurtCamHook hurtCam
    ) {
        fovHook = fov;
        fovMultiplierHook = fovMult;
        entityLookHook = look;
        cameraUpdateHook = camUpdate;
        hurtCamHook = hurtCam;
    }

    public static synchronized void registerOverlayHooks(
            FloatingItemHook floatingItem,
            FireOverlayHook fireOverlay,
            HandledTooltipHook tooltip
    ) {
        floatingItemHook = floatingItem;
        fireOverlayHook = fireOverlay;
        handledTooltipHook = tooltip;
    }

    public static synchronized void registerWorldHooks(
            TimeHook time,
            WeatherGradientHook weather,
            SwingDurationHook swingDuration,
            ItemPhysicsHook itemPhysics
    ) {
        timeHook = time;
        weatherGradientHook = weather;
        swingDurationHook = swingDuration;
        itemPhysicsHook = itemPhysics;
    }

    public static synchronized void registerChatHooks(ChatSendHook send, ChatReceiveHook receive) {
        chatSendHook = send;
        chatReceiveHook = receive;
    }

    public static synchronized void clearHooks() {
        frameRenderHook = null;
        hudRenderHook = null;
        clientTickHook = null;
        keyHook = null;
        mouseButtonHook = null;
        cursorPosHook = null;
        mouseScrollHook = null;
        charHook = null;
        swingOffsetHook = null;
        equipOffsetHook = null;
        fovHook = null;
        fovMultiplierHook = null;
        entityLookHook = null;
        cameraUpdateHook = null;
        hurtCamHook = null;
        floatingItemHook = null;
        fireOverlayHook = null;
        timeHook = null;
        weatherGradientHook = null;
        swingDurationHook = null;
        itemPhysicsHook = null;
        chatSendHook = null;
        chatReceiveHook = null;
        handledTooltipHook = null;

        customSkyActive = false;
        customSkyTopColor = 0;
        customSkyBottomColor = 0;
        lastEffectiveFov = 0f;
        hideScoreboard = false;
        hideTabList = false;
        hideCrosshair = false;
        hideUnderwaterOverlay = false;
        hidePortalOverlay = false;
        hideNauseaOverlay = false;
        hidePumpkinOverlay = false;
        hideBossBar = false;
        hideVanillaPotions = false;
        hideVanillaHotbar = false;
        hideVanillaNametags = false;
        hideVanillaBlockOutline = false;
        itemSpinAngle = 0f;
        initialized = false;
        System.clearProperty("aether.client.active");

        Runnable handler = unloadHandler;
        unloadHandler = null;
        if (handler != null) {
            try {
                handler.run();
            } catch (Throwable ignored) {}
        }
    }

    public static void dispatchFrameRender(Object renderTickCounter, boolean tick) {
        FrameRenderHook hook = frameRenderHook;
        if (hook != null) {
            hook.onFrameRender(renderTickCounter, tick);
        }
    }

    public static void dispatchHudRender(Object drawContext, Object renderTickCounter) {
        HudRenderHook hook = hudRenderHook;
        if (hook != null) {
            hook.onHudRender(drawContext, renderTickCounter);
        }
    }

    public static void dispatchClientTick(Object minecraftClient) {
        ClientTickHook hook = clientTickHook;
        if (hook != null) {
            hook.onClientTick(minecraftClient);
        }
    }

    public static boolean dispatchKey(long window, int action, Object keyInput) {
        KeyHook hook = keyHook;
        return hook != null && hook.onKey(window, action, keyInput);
    }

    public static boolean dispatchMouseButton(long window, Object mouseInput, int action) {
        MouseButtonHook hook = mouseButtonHook;
        return hook != null && hook.onMouseButton(window, mouseInput, action);
    }

    public static void dispatchCursorPos(long window, double x, double y) {
        CursorPosHook hook = cursorPosHook;
        if (hook != null) {
            hook.onCursorPos(window, x, y);
        }
    }

    public static boolean dispatchMouseScroll(long window, double horizontal, double vertical) {
        MouseScrollHook hook = mouseScrollHook;
        return hook != null && hook.onMouseScroll(window, horizontal, vertical);
    }

    public static boolean dispatchChar(long window, Object charInput) {
        CharHook hook = charHook;
        return hook != null && hook.onChar(window, charInput);
    }

    public static float dispatchModifyFov(float originalFov, float tickDelta, boolean changingFov) {
        FovHook hook = fovHook;
        float result = hook != null ? hook.modifyFov(originalFov, tickDelta, changingFov) : originalFov;
        if (changingFov) {
            lastEffectiveFov = result;
        }
        return result;
    }

    public static float getLastEffectiveFov() {
        return lastEffectiveFov;
    }

    public static float dispatchModifyFovMultiplier(float originalMultiplier) {
        FovMultiplierHook hook = fovMultiplierHook;
        return hook != null ? hook.modifyFovMultiplier(originalMultiplier) : originalMultiplier;
    }

    public static boolean dispatchEntityLookDelta(Object entity, double cursorDeltaX, double cursorDeltaY) {
        EntityLookHook hook = entityLookHook;
        return hook != null && hook.onEntityLookDelta(entity, cursorDeltaX, cursorDeltaY);
    }

    public static void dispatchCameraUpdate(
            Object camera,
            Object area,
            Object focusedEntity,
            boolean thirdPerson,
            boolean inverseView,
            float tickDelta
    ) {
        CameraUpdateHook hook = cameraUpdateHook;
        if (hook != null) {
            hook.onCameraUpdate(camera, area, focusedEntity, thirdPerson, inverseView, tickDelta);
        }
    }

    public static boolean dispatchHurtCam(Object matrixStack, float tickDelta) {
        HurtCamHook hook = hurtCamHook;
        return hook != null && hook.onHurtCam(matrixStack, tickDelta);
    }

    public static boolean dispatchShowFloatingItem(Object itemStack) {
        FloatingItemHook hook = floatingItemHook;
        return hook != null && hook.onShowFloatingItem(itemStack);
    }

    public static int dispatchFireOverlayEnter(Object matrixStack) {
        FireOverlayHook hook = fireOverlayHook;
        return hook != null ? hook.onFireOverlayEnter(matrixStack) : 0;
    }

    public static void dispatchFireOverlayExit(Object matrixStack) {
        FireOverlayHook hook = fireOverlayHook;
        if (hook != null) {
            hook.onFireOverlayExit(matrixStack);
        }
    }

    public static long dispatchModifyTimeOfDay(long originalTime) {
        TimeHook hook = timeHook;
        return hook != null ? hook.modifyTimeOfDay(originalTime) : originalTime;
    }

    public static float dispatchModifyRainGradient(float originalGradient) {
        WeatherGradientHook hook = weatherGradientHook;
        return hook != null ? hook.modifyWeatherGradient(false, originalGradient) : originalGradient;
    }

    public static float dispatchModifyThunderGradient(float originalGradient) {
        WeatherGradientHook hook = weatherGradientHook;
        return hook != null ? hook.modifyWeatherGradient(true, originalGradient) : originalGradient;
    }

    public static int dispatchModifyHandSwingDuration(Object livingEntity, int originalDuration) {
        SwingDurationHook hook = swingDurationHook;
        return hook != null ? hook.modifyHandSwingDuration(livingEntity, originalDuration) : originalDuration;
    }

    public static boolean dispatchItemEntityRenderEnter(Object itemRenderState, Object matrixStack) {
        ItemPhysicsHook hook = itemPhysicsHook;
        return hook != null && hook.onItemEntityRenderEnter(itemRenderState, matrixStack);
    }

    public static void dispatchItemEntityRenderExit(Object matrixStack) {
        ItemPhysicsHook hook = itemPhysicsHook;
        if (hook != null) {
            hook.onItemEntityRenderExit(matrixStack);
        }
    }

    public static boolean dispatchSendChatMessage(String text) {
        ChatSendHook hook = chatSendHook;
        return hook != null && hook.onSendChatMessage(text);
    }

    public static void dispatchReceiveChatMessage(Object text) {
        ChatReceiveHook hook = chatReceiveHook;
        if (hook != null) {
            hook.onReceiveChatMessage(text);
        }
    }

    public static boolean dispatchDrawHandledTooltip(Object handledScreen, Object drawContext, int mouseX, int mouseY) {
        HandledTooltipHook hook = handledTooltipHook;
        return hook != null && hook.onDrawHandledTooltip(handledScreen, drawContext, mouseX, mouseY);
    }

    public static boolean dispatchSwingOffset(Object matrixStack, Object arm, float swingProgress) {
        SwingOffsetHook hook = swingOffsetHook;
        return hook != null && hook.onApplySwingOffset(matrixStack, arm, swingProgress);
    }

    public static boolean dispatchEquipOffset(Object matrixStack, Object arm, float equipProgress) {
        EquipOffsetHook hook = equipOffsetHook;
        return hook != null && hook.onApplyEquipOffset(matrixStack, arm, equipProgress);
    }

    public static void setHideScoreboard(boolean hide) {
        hideScoreboard = hide;
    }

    public static boolean shouldHideScoreboard() {
        return hideScoreboard;
    }

    public static void setHideTabList(boolean hide) {
        hideTabList = hide;
    }

    public static boolean shouldHideTabList() {
        return hideTabList;
    }

    public static void setHideCrosshair(boolean hide) {
        hideCrosshair = hide;
    }

    public static boolean shouldHideCrosshair() {
        return hideCrosshair;
    }

    public static void setHideUnderwaterOverlay(boolean hide) {
        hideUnderwaterOverlay = hide;
    }

    public static boolean shouldHideUnderwaterOverlay() {
        return hideUnderwaterOverlay;
    }

    public static void setHidePortalOverlay(boolean hide) {
        hidePortalOverlay = hide;
    }

    public static boolean shouldHidePortalOverlay() {
        return hidePortalOverlay;
    }

    public static void setHideNauseaOverlay(boolean hide) {
        hideNauseaOverlay = hide;
    }

    public static boolean shouldHideNauseaOverlay() {
        return hideNauseaOverlay;
    }

    public static void setHidePumpkinOverlay(boolean hide) {
        hidePumpkinOverlay = hide;
    }

    public static boolean shouldHideTextureOverlay(Object identifier) {
        if (!hidePumpkinOverlay || identifier == null) {
            return false;
        }
        String s = identifier.toString();
        return s.contains("pumpkinblur") || s.contains("powder_snow_outline");
    }

    public static void setHideBossBar(boolean hide) {
        hideBossBar = hide;
    }

    public static boolean shouldHideBossBar() {
        return hideBossBar;
    }

    public static void setHideVanillaPotions(boolean hide) {
        hideVanillaPotions = hide;
    }

    public static boolean shouldHideVanillaPotions() {
        return hideVanillaPotions;
    }

    public static void setHideVanillaHotbar(boolean hide) {
        hideVanillaHotbar = hide;
    }

    public static boolean shouldHideVanillaHotbar() {
        return hideVanillaHotbar;
    }

    public static void setHideVanillaNametags(boolean hide) {
        hideVanillaNametags = hide;
    }

    public static boolean shouldHideVanillaNametags() {
        return hideVanillaNametags;
    }

    public static void setHideVanillaBlockOutline(boolean hide) {
        hideVanillaBlockOutline = hide;
    }

    public static boolean shouldHideVanillaBlockOutline() {
        return hideVanillaBlockOutline;
    }

    public static void setItemSpinAngle(float angleRadians) {
        itemSpinAngle = angleRadians;
    }

    public static float getItemSpinAngle() {
        return itemSpinAngle;
    }

    public static void setCustomSkyColors(boolean active, int topColor, int bottomColor) {
        customSkyActive = active;
        customSkyTopColor = topColor;
        customSkyBottomColor = bottomColor;
    }

    public static void setCustomSkyColor(int color) {
        customSkyActive = color != 0;
        customSkyTopColor = color;
        customSkyBottomColor = color;
    }

    public static int getCustomSkyTopColor(int original) {
        return customSkyActive ? customSkyTopColor : original;
    }

    public static int getCustomSkyBottomColor(int original) {
        return customSkyActive ? customSkyBottomColor : original;
    }

    public static int getCustomSkyColor(int original) {
        return getCustomSkyTopColor(original);
    }
}
