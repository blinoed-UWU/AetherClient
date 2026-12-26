package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Item Scroller ("Быстрый перенос предметов").
 * Supports Shift+MouseWheel quick-moving hovered stacks and Shift+Ctrl+LMB bulk transfer
 * (or Shift+Ctrl+RMB optional bulk drop) with 100% client-thread ScreenHandler slot access.
 */
public final class ItemScrollerModule extends Module {
    public final NumberSetting delayMs = addSetting(
            new NumberSetting("delay", "Задержка (мс)", 25.0, 5.0, 150.0, 5.0)
                    .<NumberSetting>withEn("Transfer Delay")
                    .<NumberSetting>withGroup("Скорость", "Timing")
    );
    public final BooleanSetting wheelTransfer = addSetting(
            new BooleanSetting("wheel_transfer", "Перенос колёсиком (Shift + Колесо)", true)
                    .<BooleanSetting>withEn("Shift+Wheel Transfer")
                    .<BooleanSetting>withGroup("Жесты", "Gestures")
    );
    public final BooleanSetting moveAllSame = addSetting(
            new BooleanSetting("all_same", "Переносить все одинаковые (Shift+Ctrl+ЛКМ)", true)
                    .<BooleanSetting>withEn("Transfer All Matching (Shift+Ctrl+LMB)")
                    .<BooleanSetting>withGroup("Жесты", "Gestures")
    );
    public final BooleanSetting dropMatching = addSetting(
            new BooleanSetting("drop_matching", "Выбросить одинаковые (Shift+Ctrl+ПКМ)", false)
                    .<BooleanSetting>withEn("Drop All Matching (Shift+Ctrl+RMB)")
                    .<BooleanSetting>withGroup("Жесты", "Gestures")
    );
    public final BooleanSetting playSound = addSetting(
            new BooleanSetting("sound", "Звуковой эффект", true)
                    .<BooleanSetting>withEn("Play Sound")
                    .<BooleanSetting>withGroup("Оповещение", "Feedback")
    );

    private volatile boolean isTransferring = false;

    public ItemScrollerModule() {
        super("item_scroller", "Быстрый перенос", "Перенос предметов колёсиком (Shift+Колесо) и массовый перенос по Shift+Ctrl", Category.UTILITY);
        setEn("Item Scroller", "Shift+Wheel quick item transfer and Shift+Ctrl matching bulk move");
    }

    @Override
    protected void onDisable() {
        isTransferring = false;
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
        if (!isEnabled() || isTransferring || slot == null || !slot.hasStack()) {
            return false;
        }

        boolean wantMove = button == 0 && moveAllSame.isEnabled();
        boolean wantDrop = button == 1 && dropMatching.isEnabled();
        if (!wantMove && !wantDrop) {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.interactionManager == null || mc.getWindow() == null) return false;

        long winHandle = mc.getWindow().getHandle();
        boolean isShiftDown = actionType == SlotActionType.QUICK_MOVE
                && (GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
        boolean isCtrlDown = GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;

        if (!isShiftDown || !isCtrlDown) {
            return false;
        }

        ScreenHandler handler = mc.player.currentScreenHandler;
        if (handler == null) return false;

        // Snapshot all matching slot indices strictly on the client/render thread
        Item targetItem = slot.getStack().getItem();
        int syncId = handler.syncId;
        List<Integer> matchingSlots = new ArrayList<>();
        int totalSlots = handler.slots.size();
        for (int i = 0; i < totalSlots; i++) {
            Slot s = handler.getSlot(i);
            if (s != null && s.hasStack() && s.inventory == slot.inventory && s.getStack().getItem() == targetItem) {
                matchingSlots.add(i);
            }
        }
        if (matchingSlots.isEmpty()) return false;

        final SlotActionType clickAction = wantDrop ? SlotActionType.THROW : SlotActionType.QUICK_MOVE;
        final int clickButton = wantDrop ? 1 : 0;
        final long delay = (long) delayMs.asFloat();

        isTransferring = true;
        Thread t = new Thread(() -> {
            int transferred = 0;
            try {
                for (int idx : matchingSlots) {
                    if (!isEnabled() || !isTransferring) break;
                    final int currentSlotIndex = idx;
                    mc.execute(() -> {
                        if (!isEnabled() || mc.player == null || mc.interactionManager == null) return;
                        ScreenHandler active = mc.player.currentScreenHandler;
                        if (active == null || active.syncId != syncId || currentSlotIndex >= active.slots.size()) return;
                        Slot s = active.getSlot(currentSlotIndex);
                        if (s != null && s.hasStack() && s.getStack().getItem() == targetItem) {
                            mc.interactionManager.clickSlot(syncId, currentSlotIndex, clickButton, clickAction, mc.player);
                        }
                    });
                    transferred++;
                    if (delay > 0) {
                        Thread.sleep(delay);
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
}
