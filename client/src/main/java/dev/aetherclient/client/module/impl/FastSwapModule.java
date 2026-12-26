package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class FastSwapModule extends Module {
    public static final String[] ITEM_CHOICES = {
            "Талисман (Талик)",
            "Шар / Сфера",
            "Обычный тотем",
            "Любой тотем",
            "Щит",
            "Золотое яблоко",
            "Чар. яблоко",
            "Эндер-жемчуг",
            "Фейерверк",
            "Булава",
            "Ветровой заряд"
    };

    private static final String[] ITEM_CHOICES_EN = {
            "Talisman",
            "Orb / Sphere",
            "Plain Totem",
            "Any Totem",
            "Shield",
            "Golden Apple",
            "Enchanted Apple",
            "Ender Pearl",
            "Firework Rocket",
            "Mace",
            "Wind Charge"
    };

    public final ModeSetting targetHand = addSetting(
            new ModeSetting("target_hand", "Целевой слот", "Левая рука (Offhand)",
                    "Левая рука (Offhand)", "Хотбар (Выбор)")
                    .withEnOptions("Offhand", "Hotbar Select")
                    .<ModeSetting>withEn("Target Slot")
                    .<ModeSetting>withGroup("Основные", "General")
    );
    public final ModeSetting item1 = addSetting(
            new ModeSetting("item1", "Первый предмет", "Талисман (Талик)", ITEM_CHOICES)
                    .withEnOptions(ITEM_CHOICES_EN)
                    .<ModeSetting>withEn("First Item")
                    .<ModeSetting>withGroup("Основные", "General")
    );
    public final ModeSetting item2 = addSetting(
            new ModeSetting("item2", "Второй предмет", "Шар / Сфера", ITEM_CHOICES)
                    .withEnOptions(ITEM_CHOICES_EN)
                    .<ModeSetting>withEn("Second Item")
                    .<ModeSetting>withGroup("Основные", "General")
    );
    public final KeybindSetting key = addSetting(
            new KeybindSetting("key", "Клавиша смены", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Swap Key")
                    .<KeybindSetting>withGroup("Основные", "General")
    );
    public final BooleanSetting freezeMovement = addSetting(
            new BooleanSetting("freeze_movement", "Останавливать движение при инв-свапе", true)
                    .<BooleanSetting>withEn("Freeze Movement On Inv Swap")
                    .<BooleanSetting>withGroup("Безопасность", "Safety")
    );
    public final BooleanSetting autoCloseInv = addSetting(
            new BooleanSetting("auto_close", "Закрывать инвентарь для сервера", true)
                    .<BooleanSetting>withEn("Auto Close Server Inventory")
                    .<BooleanSetting>withGroup("Безопасность", "Safety")
    );

    private boolean swapping = false;
    private int swapTicks = 0;
    private int targetInvSlot = -1;
    private String pendingDesired = null;
    private boolean isOffhandSwap = true;
    private String lastSwapped = null;

    public FastSwapModule() {
        super("fast_swap", "Быстрый свап", "Переключение между 2 предметами в левую руку или хотбар по 1 кнопке", Category.UTILITY);
        setEn("Fast Swap", "Toggle between 2 items in offhand or hotbar with one key");
    }

    @Override
    protected void onDisable() {
        swapping = false;
        swapTicks = 0;
        targetInvSlot = -1;
        pendingDesired = null;
        isOffhandSwap = true;
    }

    public boolean isSwapping() {
        return swapping;
    }

    public void triggerSwap(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        if (swapping) return;

        String type1 = item1.getValue();
        String type2 = item2.getValue();

        boolean offhandMode = "Левая рука (Offhand)".equals(targetHand.getValue());
        ItemStack currentStack = offhandMode ? mc.player.getOffHandStack() : mc.player.getMainHandStack();

        String desired;
        boolean matches1 = isMatching(currentStack, type1);
        boolean matches2 = isMatching(currentStack, type2);

        if (matches1 && !matches2) {
            desired = type2;
        } else if (matches2 && !matches1) {
            desired = type1;
        } else if (type1.equals(lastSwapped)) {
            desired = type2;
        } else {
            desired = type1;
        }

        String displayDesired = item1.getDisplayValueFor(desired);

        // 1. Check hotbar first (slots 0-8)
        int hotbarSlot = findHotbarSlot(mc, desired);
        if (hotbarSlot != -1) {
            if (offhandMode) {
                int prevSelected = mc.player.getInventory().getSelectedSlot();
                if (mc.player.networkHandler != null) {
                    if (prevSelected != hotbarSlot) {
                        mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(hotbarSlot));
                        mc.player.getInventory().setSelectedSlot(hotbarSlot);
                    }
                    mc.player.networkHandler.sendPacket(new PlayerActionC2SPacket(
                            PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                            BlockPos.ORIGIN,
                            Direction.DOWN
                    ));
                    if (prevSelected != hotbarSlot) {
                        mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(prevSelected));
                        mc.player.getInventory().setSelectedSlot(prevSelected);
                    }
                }
                lastSwapped = desired;
                ToastManager.get().push(
                        I18n.tr("Свап", "Fast Swap"),
                        I18n.tr("В левую руку: ", "To offhand: ") + displayDesired,
                        0xFF10B981
                );
                return;
            } else {
                if (mc.player.networkHandler != null) {
                    mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(hotbarSlot));
                }
                mc.player.getInventory().setSelectedSlot(hotbarSlot);
                lastSwapped = desired;
                ToastManager.get().push(
                        I18n.tr("Свап", "Fast Swap"),
                        I18n.tr("Выбран слот: ", "Selected slot: ") + (hotbarSlot + 1) + " (" + displayDesired + ")",
                        0xFF10B981
                );
                return;
            }
        }

        // 2. Check main inventory (slots 9-35)
        int invSlot = findInventorySlot(mc, desired);
        if (invSlot != -1) {
            startInventorySwap(mc, invSlot, desired, offhandMode);
            return;
        }

        ToastManager.get().push(
                I18n.tr("Свап", "Fast Swap"),
                displayDesired + I18n.tr(" не найден в инвентаре!", " not found in inventory!"),
                0xFFF43F5E
        );
    }

    private void startInventorySwap(MinecraftClient mc, int invSlot, String desired, boolean offhandMode) {
        swapping = true;
        swapTicks = 0;
        targetInvSlot = invSlot;
        pendingDesired = desired;
        isOffhandSwap = offhandMode;

        if (freezeMovement.isEnabled()) {
            mc.player.setSprinting(false);
            mc.player.setVelocity(0.0, mc.player.getVelocity().y, 0.0);
            if (mc.player.input != null) {
                mc.player.input.playerInput = PlayerInput.DEFAULT;
            }
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!swapping || mc == null || mc.player == null) return;

        if (freezeMovement.isEnabled()) {
            mc.player.setSprinting(false);
            mc.player.setVelocity(0.0, mc.player.getVelocity().y, 0.0);
            if (mc.player.input != null) {
                mc.player.input.playerInput = PlayerInput.DEFAULT;
            }
        }

        swapTicks++;

        if (swapTicks == 1) {
            if (mc.interactionManager != null) {
                int syncId = mc.player.playerScreenHandler.syncId;
                if (isOffhandSwap) {
                    mc.interactionManager.clickSlot(syncId, targetInvSlot, 40, SlotActionType.SWAP, mc.player);
                } else {
                    int selected = mc.player.getInventory().getSelectedSlot();
                    mc.interactionManager.clickSlot(syncId, targetInvSlot, selected, SlotActionType.SWAP, mc.player);
                }
            }
        } else if (swapTicks == 2) {
            if (autoCloseInv.isEnabled() && mc.player.networkHandler != null) {
                int syncId = mc.player.playerScreenHandler.syncId;
                mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(syncId));
            }
        } else if (swapTicks >= 3) {
            swapping = false;
            swapTicks = 0;
            lastSwapped = pendingDesired;
            String displayDesired = item1.getDisplayValueFor(pendingDesired);
            ToastManager.get().push(
                    I18n.tr("Свап", "Fast Swap"),
                    I18n.tr("Свапнут из инвентаря: ", "Swapped from inventory: ") + displayDesired,
                    0xFF10B981
            );
        }
    }

    private static int findHotbarSlot(MinecraftClient mc, String desiredType) {
        for (int i = 0; i < 9; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (isMatching(st, desiredType)) return i;
        }
        return -1;
    }

    private static int findInventorySlot(MinecraftClient mc, String desiredType) {
        for (int i = 9; i < 36; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (isMatching(st, desiredType)) return i;
        }
        return -1;
    }

    public static boolean isMatching(ItemStack stack, String typeName) {
        if (stack == null || stack.isEmpty()) return false;
        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        StringBuilder textBuilder = new StringBuilder(name);
        try {
            var loreComp = stack.get(DataComponentTypes.LORE);
            if (loreComp != null) {
                for (var line : loreComp.lines()) {
                    textBuilder.append(" ").append(line.getString().toLowerCase(Locale.ROOT));
                }
            }
        } catch (Throwable ignored) {
        }
        String fullText = textBuilder.toString();

        boolean isTalik = fullText.contains("талисман") || fullText.contains("талик") || fullText.contains("talisman");
        boolean isBall = (fullText.contains("шар") || fullText.contains("сфер") || fullText.contains("sphere") || fullText.contains("ball")) && !isTalik;

        return switch (typeName) {
            case "Талисман (Талик)" -> isTalik;
            case "Шар / Сфера" -> isBall || (stack.getItem() == Items.PLAYER_HEAD && !isTalik);
            case "Обычный тотем" -> stack.getItem() == Items.TOTEM_OF_UNDYING && !isTalik && !isBall;
            case "Любой тотем" -> stack.getItem() == Items.TOTEM_OF_UNDYING;
            case "Щит" -> stack.getItem() == Items.SHIELD;
            case "Золотое яблоко" -> stack.getItem() == Items.GOLDEN_APPLE;
            case "Чар. яблоко" -> stack.getItem() == Items.ENCHANTED_GOLDEN_APPLE;
            case "Эндер-жемчуг" -> stack.getItem() == Items.ENDER_PEARL;
            case "Фейерверк" -> stack.getItem() == Items.FIREWORK_ROCKET;
            case "Булава" -> stack.getItem() == Items.MACE;
            case "Ветровой заряд" -> stack.getItem() == Items.WIND_CHARGE;
            default -> false;
        };
    }
}
