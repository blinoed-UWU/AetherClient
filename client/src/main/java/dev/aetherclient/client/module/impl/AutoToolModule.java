package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Automatically selects the best tool in the hotbar when breaking a block,
 * accounting for Efficiency enchantments, durability protection, and clean slot restoration.
 */
public final class AutoToolModule extends Module {
    public final BooleanSetting switchBack = addSetting(new BooleanSetting("switch_back", "Возвращать слот обратно", true).withEn("Switch Back"));
    public final BooleanSetting saveDurability = addSetting(new BooleanSetting("save_durability", "Беречь прочность (<=5)", true).withEn("Save Durability"));
    public final BooleanSetting swordForCobweb = addSetting(new BooleanSetting("cobweb", "Меч для паутины", true).withEn("Sword for Cobweb"));
    public final BooleanSetting shearsForLeaves = addSetting(new BooleanSetting("shears", "Ножницы для листвы", true).withEn("Shears for Leaves"));
    public final BooleanSetting ignoreWeapons = addSetting(new BooleanSetting("weapons", "Не трогать при атаке мобов", true).withEn("Ignore on Attack"));

    private int previousSlot = -1;
    private boolean isSwapped = false;

    public AutoToolModule() {
        super("auto_tool", "Авто-инструмент", "Автоматически выбирает наиболее эффективный инструмент из хотбара с учётом чар Эффективности", Category.UTILITY);
        setEn("Auto Tool", "Automatically equips the fastest hotbar tool accounting for Efficiency enchantments");
        setEnabled(false);
    }

    @Override
    protected void onDisable() {
        if (isSwapped && previousSlot >= 0 && previousSlot < 9) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null && switchBack.isEnabled()) {
                mc.player.getInventory().setSelectedSlot(previousSlot);
            }
        }
        isSwapped = false;
        previousSlot = -1;
    }

    public void onTick() {
        if (!isEnabled()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) {
            isSwapped = false;
            previousSlot = -1;
            return;
        }

        boolean isMining = mc.options.attackKey.isPressed() && mc.crosshairTarget != null
                && mc.crosshairTarget.getType() == HitResult.Type.BLOCK;
        if (ignoreWeapons.isEnabled() && mc.crosshairTarget != null
                && mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            isMining = false;
        }

        if (isMining) {
            BlockHitResult bhr = (BlockHitResult) mc.crosshairTarget;
            BlockState state = mc.world.getBlockState(bhr.getBlockPos());
            if (state == null || state.isAir()) return;

            PlayerInventory inv = mc.player.getInventory();
            int bestSlot = -1;
            float bestSpeed = 1.0f;

            boolean isCobweb = state.isOf(Blocks.COBWEB);
            boolean isLeaves = state.isIn(BlockTags.LEAVES);

            for (int i = 0; i < 9; i++) {
                ItemStack stack = inv.getStack(i);
                if (stack == null || stack.isEmpty()) continue;

                if (saveDurability.isEnabled() && stack.isDamageable()) {
                    if (stack.getMaxDamage() - stack.getDamage() <= 5) {
                        continue;
                    }
                }

                if (isCobweb && swordForCobweb.isEnabled() && (stack.getItem().getTranslationKey().contains("sword") || stack.isOf(Items.SHEARS))) {
                    bestSlot = i;
                    break;
                }

                if (isLeaves && shearsForLeaves.isEnabled() && stack.isOf(Items.SHEARS)) {
                    bestSlot = i;
                    break;
                }

                float speed = stack.getMiningSpeedMultiplier(state);
                if (speed > 1.0f) {
                    int effLevel = getEfficiencyLevel(stack);
                    if (effLevel > 0) {
                        speed += (float) (effLevel * effLevel + 1);
                    }
                }
                if (speed > bestSpeed) {
                    bestSpeed = speed;
                    bestSlot = i;
                }
            }

            if (bestSlot != -1 && bestSlot != inv.getSelectedSlot()) {
                if (!isSwapped) {
                    previousSlot = inv.getSelectedSlot();
                    isSwapped = true;
                }
                inv.setSelectedSlot(bestSlot);
            }
        } else if (isSwapped) {
            if (switchBack.isEnabled() && previousSlot >= 0 && previousSlot < 9) {
                mc.player.getInventory().setSelectedSlot(previousSlot);
            }
            previousSlot = -1;
            isSwapped = false;
        }
    }

    private static int getEfficiencyLevel(ItemStack stack) {
        try {
            ItemEnchantmentsComponent ench = stack.get(DataComponentTypes.ENCHANTMENTS);
            if (ench == null || ench.isEmpty()) return 0;
            for (RegistryEntry<Enchantment> entry : ench.getEnchantments()) {
                if (entry.matchesKey(Enchantments.EFFICIENCY)) {
                    return ench.getLevel(entry);
                }
            }
        } catch (Throwable ignored) {}
        return 0;
    }
}
