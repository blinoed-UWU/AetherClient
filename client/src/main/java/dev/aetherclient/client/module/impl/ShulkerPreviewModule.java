package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BundleContentsComponent;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.collection.DefaultedList;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Interactive 3x9 container preview rendered natively inside HandledScreen.drawMouseoverTooltip
 * using Minecraft's DrawContext.drawItem for Shulker Boxes, Bundles, and cached Ender Chest contents.
 */
public final class ShulkerPreviewModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль окна", "Стекло",
                    "Стекло", "Темная тема", "Компакт")
                    .withEnOptions("Glass", "Dark Theme", "Compact")
                    .<ModeSetting>withEn("Preview Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб тултипа", 1.0, 0.7, 1.6, 0.05)
                    .<NumberSetting>withEn("Tooltip Scale")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting accentColor = addSetting(
            new ColorSetting("accent", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting blur = addSetting(
            new BooleanSetting("blur", "Размытие фона", true)
                    .<BooleanSetting>withEn("Blur Background")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting showItemCounts = addSetting(
            new BooleanSetting("show_counts", "Количество предметов", true)
                    .<BooleanSetting>withEn("Show Stack Counts")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showDurability = addSetting(
            new BooleanSetting("durability", "Полоска прочности", true)
                    .<BooleanSetting>withEn("Show Durability")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showEmptySlots = addSetting(
            new BooleanSetting("empty_slots", "Сетка пустых слотов", true)
                    .<BooleanSetting>withEn("Show Empty Slots")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showTotalStacks = addSetting(
            new BooleanSetting("total_stacks", "Счётчик занятых слотов", true)
                    .<BooleanSetting>withEn("Show Filled Count")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );

    private DefaultedList<ItemStack> cachedEnderChest;
    private boolean hasCachedEnderChest = false;
    private static Field focusedSlotField;
    private static boolean focusedSlotLookupDone = false;

    private DefaultedList<ItemStack> getEnderChestCache() {
        if (cachedEnderChest == null) {
            cachedEnderChest = DefaultedList.ofSize(27, ItemStack.EMPTY);
        }
        return cachedEnderChest;
    }

    public ShulkerPreviewModule() {
        super("shulker_preview", "Превью шалкера", "Интерактивный предпросмотр содержимого шалкер-боксов, мешков и эндер-сундука", Category.HUD);
        setEn("Shulker Preview", "Interactive 3x9 inventory preview of hovered shulker boxes, bundles, and ender chest");
        setEnabled(true);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        if (mc.player.currentScreenHandler instanceof GenericContainerScreenHandler gch
                && gch.getRows() == 3
                && mc.currentScreen != null) {
            String title = mc.currentScreen.getTitle().getString().toLowerCase(Locale.ROOT);
            if (title.contains("ender") || title.contains("эндер")) {
                for (int i = 0; i < 27 && i < gch.slots.size(); i++) {
                    getEnderChestCache().set(i, gch.getSlot(i).getStack().copy());
                }
                hasCachedEnderChest = true;
            }
        }
    }

    /**
     * Called from HandledScreen.drawMouseoverTooltip (class_465.method_2380).
     * Returns true when a custom preview card was rendered so vanilla tooltip does not duplicate/overlap.
     */
    public boolean renderTooltip(HandledScreen<?> screen, DrawContext ctx, int mouseX, int mouseY) {
        if (!isEnabled() || screen == null || ctx == null) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.textRenderer == null) return false;

        Slot focused = resolveFocusedSlot(screen);
        if (focused == null || !focused.hasStack()) return false;
        ItemStack hovered = focused.getStack();

        List<ItemStack> items = extractPreviewItems(hovered);
        if (items == null) return false;

        boolean compact = "Компакт".equals(style.getValue());
        int cols = 9;
        int totalSlots = Math.min(27, Math.max(items.size(), showEmptySlots.isEnabled() && !compact ? 27 : items.size()));
        if (totalSlots == 0) return false;
        int rows = Math.max(1, (totalSlots + cols - 1) / cols);

        int filledCount = 0;
        for (ItemStack st : items) {
            if (!st.isEmpty()) filledCount++;
        }

        int cell = compact ? 16 : 18;
        int pad = 6;
        int headerH = 14;
        int cardW = pad * 2 + cols * cell;
        int cardH = pad * 2 + headerH + rows * cell;

        float sc = Math.max(0.7f, Math.min(1.6f, scale.asFloat()));
        int scaledW = Math.round(cardW * sc);
        int scaledH = Math.round(cardH * sc);

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int drawX = mouseX + 12;
        int drawY = mouseY - scaledH / 2;
        if (drawX + scaledW > sw - 6) drawX = Math.max(6, mouseX - scaledW - 12);
        if (drawY + scaledH > sh - 6) drawY = Math.max(6, sh - scaledH - 6);
        if (drawY < 6) drawY = 6;

        int bgCol = "Темная тема".equals(style.getValue()) ? 0xEE0F1117 : (blur.isEnabled() ? 0xDC14161F : 0xF014161F);
        int borderCol = (0x88 << 24) | (accentColor.getValue() & 0xFFFFFF);
        int slotBg = 0x26FFFFFF;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(drawX, drawY);
        if (Math.abs(sc - 1.0f) > 0.005f) {
            ctx.getMatrices().scale(sc, sc);
        }

        ctx.fill(0, 0, cardW, cardH, bgCol);
        ctx.fill(0, 0, cardW, 1, borderCol);
        ctx.fill(0, cardH - 1, cardW, cardH, borderCol);
        ctx.fill(0, 0, 1, cardH, borderCol);
        ctx.fill(cardW - 1, 0, cardW, cardH, borderCol);

        String title = hovered.getName().getString();
        if (title.length() > 22) title = title.substring(0, 21) + "...";
        ctx.drawTextWithShadow(mc.textRenderer, title, pad, 4, 0xFFF4F4F7);
        if (showTotalStacks.isEnabled()) {
            String badge = filledCount + "/" + totalSlots;
            int bw = mc.textRenderer.getWidth(badge);
            ctx.drawTextWithShadow(mc.textRenderer, badge, cardW - pad - bw, 4, 0xFFA3A6B5);
        }

        int gridX = pad;
        int gridY = pad + headerH;
        boolean drawCounts = showItemCounts.isEnabled();
        boolean drawDur = showDurability.isEnabled();
        for (int i = 0; i < totalSlots; i++) {
            int c = i % cols;
            int r = i / cols;
            int sx = gridX + c * cell;
            int sy = gridY + r * cell;
            ItemStack st = i < items.size() ? items.get(i) : ItemStack.EMPTY;
            if (!st.isEmpty() || showEmptySlots.isEnabled()) {
                ctx.fill(sx + 1, sy + 1, sx + cell - 1, sy + cell - 1, slotBg);
            }
            if (!st.isEmpty()) {
                ctx.drawItem(st, sx + 1, sy + 1);
                if (drawDur) {
                    String countOverride = (drawCounts && st.getCount() > 1)
                            ? Integer.toString(st.getCount())
                            : "";
                    ctx.drawStackOverlay(mc.textRenderer, st, sx + 1, sy + 1, countOverride);
                } else if (drawCounts && st.getCount() > 1) {
                    // Render ONLY stack count without vanilla durability bar
                    String countStr = Integer.toString(st.getCount());
                    int cw = mc.textRenderer.getWidth(countStr);
                    ctx.drawTextWithShadow(mc.textRenderer, countStr, sx + cell - cw - 1, sy + cell - 8, 0xFFFFFFFF);
                }
            }
        }
        ctx.getMatrices().popMatrix();
        return true;
    }

    private List<ItemStack> extractPreviewItems(ItemStack stack) {
        ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
        if (container != null) {
            DefaultedList<ItemStack> list = DefaultedList.ofSize(27, ItemStack.EMPTY);
            container.copyTo(list);
            boolean hasAny = false;
            for (ItemStack s : list) {
                if (!s.isEmpty()) {
                    hasAny = true;
                    break;
                }
            }
            if (!hasAny) return null;
            return list;
        }
        BundleContentsComponent bundle = stack.get(DataComponentTypes.BUNDLE_CONTENTS);
        if (bundle != null) {
            List<ItemStack> list = new ArrayList<>();
            for (ItemStack s : bundle.iterate()) {
                if (!s.isEmpty()) list.add(s);
            }
            return list.isEmpty() ? null : list;
        }
        if (stack.isOf(Items.ENDER_CHEST) && hasCachedEnderChest) {
            return getEnderChestCache();
        }
        return null;
    }

    public static Slot resolveFocusedSlot(HandledScreen<?> screen) {
        if (!focusedSlotLookupDone) {
            focusedSlotLookupDone = true;
            Class<?> cur = HandledScreen.class;
            while (cur != null && cur != Object.class && focusedSlotField == null) {
                for (String name : new String[]{"field_2787", "focusedSlot"}) {
                    try {
                        Field f = cur.getDeclaredField(name);
                        f.setAccessible(true);
                        focusedSlotField = f;
                        break;
                    } catch (NoSuchFieldException ignored) {
                    }
                }
                cur = cur.getSuperclass();
            }
        }
        if (focusedSlotField == null) return null;
        try {
            Object val = focusedSlotField.get(screen);
            return val instanceof Slot s ? s : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
