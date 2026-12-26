package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Inventory Arranger ("Раскладка инвентаря").
 * Organizes hotbar, offhand, and best armor pieces sequentially on Minecraft's main client tick thread
 * (zero off-thread slot race conditions) and supports persistent custom layouts.
 */
public final class InventoryArrangerModule extends Module {
    public final KeybindSetting arrangeKey = addSetting(
            new KeybindSetting("key", "Клавиша раскладки", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Arrange Key")
                    .<KeybindSetting>withGroup("Основные", "General")
    );
    public final ModeSetting preset = addSetting(
            new ModeSetting("preset", "Шаблон", "Анархия PvP",
                    "Анархия PvP", "Кристаллы", "Грифер", "Пользовательский")
                    .withEnOptions("Anarchy PvP", "Crystal", "Griefer", "Custom")
                    .<ModeSetting>withEn("Preset")
                    .<ModeSetting>withGroup("Основные", "General")
                    .<ModeSetting>withDesc("Свой шаблон можно сохранить командой .invsave", "Save your current hotbar as Custom via .invsave")
    );
    public final BooleanSetting arrangeOffhand = addSetting(
            new BooleanSetting("offhand", "Вторая рука (Тотем)", true)
                    .<BooleanSetting>withEn("Arrange Offhand")
                    .<BooleanSetting>withGroup("Действия", "Actions")
    );
    public final BooleanSetting autoArmor = addSetting(
            new BooleanSetting("auto_armor", "Надевать лучшую броню", true)
                    .<BooleanSetting>withEn("Auto Armor")
                    .<BooleanSetting>withGroup("Действия", "Actions")
                    .<BooleanSetting>withDesc("Автоматически надевает лучшую броню из инвентаря при раскладке", "Equips the highest-tier armor found in inventory when arranging")
    );
    public final BooleanSetting cleanTrash = addSetting(
            new BooleanSetting("clean_trash", "Очищать мусор из хотбара", false)
                    .<BooleanSetting>withEn("Clean Trash")
                    .<BooleanSetting>withGroup("Действия", "Actions")
    );
    public final NumberSetting slotDelay = addSetting(
            new NumberSetting("delay", "Задержка кликов (мс)", 20.0, 0.0, 100.0, 10.0)
                    .<NumberSetting>withEn("Click Delay")
                    .<NumberSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting playSound = addSetting(
            new BooleanSetting("sound", "Звуковой эффект", true)
                    .<BooleanSetting>withEn("Play Sound")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting showToast = addSetting(
            new BooleanSetting("toast", "Уведомления", true)
                    .<BooleanSetting>withEn("Show Toast")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };
    private static final int[] ARMOR_SCREEN_SLOTS = {5, 6, 7, 8};

    private final Map<Integer, Item> customPreset = new HashMap<>();
    private final Deque<Map.Entry<Integer, Item>> pendingSlots = new ArrayDeque<>();
    private boolean pendingArmorCheck = false;
    private long nextStepAtMs = 0L;
    private int movedInBatch = 0;

    private static List<Item> trashItems;

    private static List<Item> getTrashItems() {
        if (trashItems == null) {
            trashItems = List.of(
                    Items.DIRT, Items.COBBLESTONE, Items.ROTTEN_FLESH, Items.SPIDER_EYE,
                    Items.STRING, Items.BONE, Items.STICK, Items.GRAVEL, Items.SAND, Items.NETHERRACK
            );
        }
        return trashItems;
    }

    public InventoryArrangerModule() {
        super("inv_arranger", "Раскладка инвентаря", "По клавише аккуратно раскладывает хотбар, броню и вторую руку по шаблону на главном потоке", Category.UTILITY);
        setEn("Inventory Arranger", "Sequentially organizes hotbar, armor, and offhand items according to saved presets");
        setEnabled(false);
    }

    public Map<Integer, Item> getCustomPreset() {
        return Collections.unmodifiableMap(customPreset);
    }

    public void setCustomPreset(Map<Integer, Item> loaded) {
        customPreset.clear();
        if (loaded != null) {
            customPreset.putAll(loaded);
        }
    }

    public boolean onKey(int key, int action) {
        if (!isEnabled()) return false;
        Integer bound = arrangeKey.getValue();
        if (action == GLFW.GLFW_PRESS && bound != null && key == bound && key != GLFW.GLFW_KEY_UNKNOWN) {
            executeArrange();
            return true;
        }
        return false;
    }

    public void saveCurrentLayout() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return;
        PlayerInventory inv = mc.player.getInventory();
        customPreset.clear();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isEmpty()) {
                customPreset.put(i, stack.getItem());
            }
        }
        ItemStack offhand = mc.player.getOffHandStack();
        if (!offhand.isEmpty()) {
            customPreset.put(40, offhand.getItem());
        }
        preset.setValue("Пользовательский");
        ToastManager.get().push(I18n.tr("Раскладка", "Arranger"),
                I18n.tr("Текущий шаблон инвентаря сохранён", "Current hotbar layout saved"), 0xFF10B981);
    }

    public void executeArrange() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.interactionManager == null) return;
        pendingSlots.clear();
        movedInBatch = 0;
        pendingArmorCheck = autoArmor.isEnabled();
        Map<Integer, Item> target = resolveTargetLayout();
        for (Map.Entry<Integer, Item> e : target.entrySet()) {
            pendingSlots.addLast(e);
        }
        nextStepAtMs = 0L;
    }

    @Override
    protected void onDisable() {
        pendingSlots.clear();
        pendingArmorCheck = false;
        movedInBatch = 0;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null || mc.interactionManager == null) {
            pendingSlots.clear();
            pendingArmorCheck = false;
            return;
        }
        if (pendingSlots.isEmpty() && !pendingArmorCheck) return;
        long now = System.currentTimeMillis();
        if (now < nextStepAtMs) return;

        PlayerInventory inv = mc.player.getInventory();
        long stepDelay = (long) slotDelay.asFloat();
        int maxOpsThisTick = stepDelay <= 0L ? 4 : 1;

        for (int ops = 0; ops < maxOpsThisTick && !pendingSlots.isEmpty(); ops++) {
            Map.Entry<Integer, Item> entry = pendingSlots.pollFirst();
            int slot = entry.getKey();
            Item desiredItem = entry.getValue();
            if (desiredItem == null || desiredItem == Items.AIR) continue;

            if (slot == 40) {
                if (arrangeOffhand.isEnabled() && mc.player.getOffHandStack().getItem() != desiredItem) {
                    int sourceSlot = findItemSlot(inv, desiredItem, -1);
                    if (sourceSlot != -1) {
                        int screenSlot = sourceSlot < 9 ? 36 + sourceSlot : sourceSlot;
                        mc.interactionManager.clickSlot(0, screenSlot, 40, SlotActionType.SWAP, mc.player);
                        movedInBatch++;
                    }
                }
            } else if (slot >= 0 && slot < 9) {
                ItemStack current = inv.getStack(slot);
                if (current.getItem() != desiredItem) {
                    int sourceSlot = findItemSlot(inv, desiredItem, slot);
                    if (sourceSlot != -1) {
                        int screenSlot = sourceSlot < 9 ? 36 + sourceSlot : sourceSlot;
                        mc.interactionManager.clickSlot(0, screenSlot, slot, SlotActionType.SWAP, mc.player);
                        movedInBatch++;
                    }
                }
            }
        }

        nextStepAtMs = now + stepDelay;

        if (pendingSlots.isEmpty()) {
            if (pendingArmorCheck) {
                pendingArmorCheck = false;
                equipBestArmor(mc, inv);
            }
            if (cleanTrash.isEnabled()) {
                for (int i = 0; i < 9; i++) {
                    ItemStack st = inv.getStack(i);
                    if (!st.isEmpty() && getTrashItems().contains(st.getItem())) {
                        mc.interactionManager.clickSlot(0, 36 + i, 1, SlotActionType.THROW, mc.player);
                        movedInBatch++;
                    }
                }
            }
            if (movedInBatch > 0) {
                if (mc.currentScreen == null && mc.getNetworkHandler() != null) {
                    mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(0));
                }
                if (playSound.isEnabled()) {
                    SoundEngine.get().playClick(mc, true, 0.7f);
                }
                if (showToast.isEnabled()) {
                    ToastManager.get().push(I18n.tr("Раскладка", "Arranger"),
                            I18n.tr("Упорядочено слотов: ", "Organized slots: ") + movedInBatch, 0xFF10B981);
                }
            }
            movedInBatch = 0;
        }
    }

    private void equipBestArmor(MinecraftClient mc, PlayerInventory inv) {
        if (mc.player == null || mc.interactionManager == null) return;
        int syncId = mc.player.playerScreenHandler.syncId;
        for (int idx = 0; idx < ARMOR_SLOTS.length; idx++) {
            EquipmentSlot targetSlot = ARMOR_SLOTS[idx];
            int armorScreenSlot = ARMOR_SCREEN_SLOTS[idx];
            ItemStack equipped = mc.player.getEquippedStack(targetSlot);
            // Never unequip worn Elytra automatically
            if (targetSlot == EquipmentSlot.CHEST && equipped.isOf(Items.ELYTRA)) {
                continue;
            }
            int currentScore = scoreArmor(equipped, targetSlot);
            int bestInvSlot = -1;
            int bestScore = currentScore;

            for (int i = 0; i < 36; i++) {
                ItemStack candidate = inv.getStack(i);
                if (candidate.isEmpty() || candidate.isOf(Items.ELYTRA)) continue;
                int score = scoreArmor(candidate, targetSlot);
                if (score > bestScore) {
                    bestScore = score;
                    bestInvSlot = i;
                }
            }

            if (bestInvSlot != -1) {
                int screenSlot = bestInvSlot < 9 ? 36 + bestInvSlot : bestInvSlot;
                if (equipped.isEmpty()) {
                    mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.QUICK_MOVE, mc.player);
                } else {
                    mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.PICKUP, mc.player);
                    mc.interactionManager.clickSlot(syncId, armorScreenSlot, 0, SlotActionType.PICKUP, mc.player);
                    mc.interactionManager.clickSlot(syncId, screenSlot, 0, SlotActionType.PICKUP, mc.player);
                }
                movedInBatch++;
            }
        }
    }

    private static int scoreArmor(ItemStack stack, EquipmentSlot expectedSlot) {
        if (stack == null || stack.isEmpty()) return 0;
        EquippableComponent eq = stack.get(DataComponentTypes.EQUIPPABLE);
        if (eq == null || eq.slot() != expectedSlot) return 0;

        String key = stack.getItem().getTranslationKey();
        int base;
        if (key.contains("netherite")) base = 60;
        else if (key.contains("diamond")) base = 50;
        else if (key.contains("iron")) base = 35;
        else if (key.contains("turtle")) base = 30;
        else if (key.contains("chainmail")) base = 25;
        else if (key.contains("golden")) base = 20;
        else if (key.contains("leather")) base = 12;
        else base = 10;

        try {
            ItemEnchantmentsComponent ench = stack.get(DataComponentTypes.ENCHANTMENTS);
            if (ench != null && !ench.isEmpty()) {
                for (RegistryEntry<Enchantment> entry : ench.getEnchantments()) {
                    int lvl = ench.getLevel(entry);
                    if (entry.matchesKey(Enchantments.PROTECTION)) {
                        base += lvl * 4;
                    } else if (entry.matchesKey(Enchantments.UNBREAKING) || entry.matchesKey(Enchantments.MENDING)) {
                        base += lvl;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return base;
    }

    private int findItemSlot(PlayerInventory inv, Item desired, int excludeSlot) {
        for (int i = 9; i < 36; i++) {
            ItemStack st = inv.getStack(i);
            if (!st.isEmpty() && st.getItem() == desired) {
                return i;
            }
        }
        for (int i = 0; i < 9; i++) {
            if (i == excludeSlot) continue;
            ItemStack st = inv.getStack(i);
            if (!st.isEmpty() && st.getItem() == desired) {
                return i;
            }
        }
        return -1;
    }

    private Map<Integer, Item> resolveTargetLayout() {
        String p = preset.getValue();
        if ("Пользовательский".equals(p) && !customPreset.isEmpty()) {
            return customPreset;
        }
        Map<Integer, Item> map = new HashMap<>();
        if ("Кристаллы".equals(p)) {
            map.put(0, Items.NETHERITE_SWORD);
            map.put(1, Items.END_CRYSTAL);
            map.put(2, Items.OBSIDIAN);
            map.put(3, Items.RESPAWN_ANCHOR);
            map.put(4, Items.GLOWSTONE);
            map.put(5, Items.ENCHANTED_GOLDEN_APPLE);
            map.put(6, Items.ENDER_PEARL);
            map.put(7, Items.EXPERIENCE_BOTTLE);
            map.put(8, Items.TOTEM_OF_UNDYING);
            map.put(40, Items.TOTEM_OF_UNDYING);
        } else if ("Грифер".equals(p)) {
            map.put(0, Items.NETHERITE_SWORD);
            map.put(1, Items.NETHERITE_AXE);
            map.put(2, Items.GOLDEN_APPLE);
            map.put(3, Items.ENDER_PEARL);
            map.put(4, Items.BOW);
            map.put(5, Items.COBWEB);
            map.put(6, Items.WATER_BUCKET);
            map.put(7, Items.NETHERITE_PICKAXE);
            map.put(8, Items.CHORUS_FRUIT);
            map.put(40, Items.TOTEM_OF_UNDYING);
        } else {
            map.put(0, Items.NETHERITE_SWORD);
            map.put(1, Items.GOLDEN_APPLE);
            map.put(2, Items.ENDER_PEARL);
            map.put(3, Items.EXPERIENCE_BOTTLE);
            map.put(4, Items.NETHERITE_PICKAXE);
            map.put(5, Items.COBWEB);
            map.put(6, Items.FIREWORK_ROCKET);
            map.put(7, Items.WIND_CHARGE);
            map.put(8, Items.TOTEM_OF_UNDYING);
            map.put(40, Items.TOTEM_OF_UNDYING);
        }
        return map;
    }
}
