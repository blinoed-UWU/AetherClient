package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

/**
 * Item Scroller ("Быстрый перенос предметов").
 * Supports Shift+MouseWheel quick-moving hovered stacks and Shift+Ctrl bulk transfer
 * of matching items using production-safe intermediary focusedSlot lookup.
 */
public final class ItemScrollerModule extends Module {
    public final NumberSetting delayMs = addSetting(
            new NumberSetting("delay", "Задержка (мс)", 25.0, 5.0, 150.0, 5.0).withEn("Transfer Delay")
    );
    public final BooleanSetting wheelTransfer = addSetting(
            new BooleanSetting("wheel_transfer", "Перенос колёсиком (Shift + Колесо)", true).withEn("Shift+Wheel Transfer")
    );
    public final BooleanSetting moveAllSame = addSetting(
            new BooleanSetting("all_same", "Переносить все одинаковые (Shift+Ctrl)", true).withEn("Transfer All Matching")
    );
    public final BooleanSetting playSound = addSetting(
            new BooleanSetting("sound", "Звуковой эффект", true).withEn("Play Sound")
    );

    private volatile boolean isTransferring = false;

    public ItemScrollerModule() {
        super("item_scroller", "Быстрый перенос", "Перенос предметов колёсиком (Shift+Колесо) и массовый перенос по Shift+Ctrl", Category.UTILITY);
        setEn("Item Scroller", "Shift+Wheel quick item transfer and Shift+Ctrl matching bulk move");
    }

    public boolean onHandledScreenScroll(MinecraftClient mc, HandledScreen<?> screen, double vertical) {
        if (!isEnabled() || !wheelTransfer.isEnabled() || mc == null || mc.player == null || mc.interactionManager == null) {
            return false;
        }
        if (Math.abs(vertical) < 0.01) return false;
        long win = mc.getWindow().getHandle();
        boolean shiftDown = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (!shiftDown) return false;

        Slot focused = ShulkerPreviewModule.resolveFocusedSlot(screen);
        if (focused == null || !focused.hasStack()) return false;
        ScreenHandler handler = mc.player.currentScreenHandler;
        if (handler == null) return false;

        mc.interactionManager.clickSlot(handler.syncId, focused.id, 0, SlotActionType.QUICK_MOVE, mc.player);
        if (playSound.isEnabled()) {
            SoundEngine.get().playClick(mc, true, 0.55f);
        }
        return true;
    }

    public boolean onSlotClick(HandledScreen<?> screen, Slot slot, int slotId, int button, SlotActionType actionType) {
        if (!isEnabled() || !moveAllSame.isEnabled() || isTransferring || slot == null || !slot.hasStack()) {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.interactionManager == null) return false;

        boolean isShift = actionType == SlotActionType.QUICK_MOVE;
        long winHandle = mc.getWindow().getHandle();
        boolean isCtrlDown = GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;

        if (isShift && isCtrlDown) {
            Item targetItem = slot.getStack().getItem();
            ScreenHandler handler = mc.player.currentScreenHandler;
            if (handler == null) return false;

            int syncId = handler.syncId;
            int totalSlots = handler.slots.size();

            Thread t = new Thread(() -> {
                isTransferring = true;
                long delay = (long) delayMs.asFloat();
                int transferred = 0;

                try {
                    for (int i = 0; i < totalSlots; i++) {
                        Slot s = handler.getSlot(i);
                        if (s != null && s.hasStack() && s.inventory == slot.inventory) {
                            ItemStack st = s.getStack();
                            if (st.getItem() == targetItem) {
                                final int currentSlotIndex = i;
                                mc.execute(() -> {
                                    if (mc.player != null && mc.interactionManager != null && mc.player.currentScreenHandler.syncId == syncId) {
                                        mc.interactionManager.clickSlot(syncId, currentSlotIndex, 0, SlotActionType.QUICK_MOVE, mc.player);
                                    }
                                });
                                transferred++;
                                if (delay > 0) {
                                    Thread.sleep(delay);
                                }
                            }
                        }
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    isTransferring = false;
                }

                if (playSound.isEnabled() && transferred > 0) {
                    mc.execute(() -> SoundEngine.get().playClick(mc, true, 0.75f));
                }
            }, "Aether-ItemScroller");
            t.setDaemon(true);
            t.start();

            return true;
        }
        return false;
    }
}
