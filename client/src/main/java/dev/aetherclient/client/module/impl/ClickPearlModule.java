package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.notify.ToastManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

public final class ClickPearlModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Режим", "Legit (Безопасный)",
                    "Legit (Безопасный)", "Instant (Быстрый)")
                    .withEnOptions("Legit (Safe)", "Instant (Fast)")
                    .<ModeSetting>withEn("Mode")
                    .<ModeSetting>withGroup("Основные", "General")
    );
    public final KeybindSetting key = addSetting(
            new KeybindSetting("key", "Клавиша броска", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Throw Key")
                    .<KeybindSetting>withGroup("Основные", "General")
    );
    public final BooleanSetting middleClick = addSetting(
            new BooleanSetting("middle_click", "Клик колесиком (СКМ)", true)
                    .<BooleanSetting>withEn("Middle Click")
                    .<BooleanSetting>withGroup("Основные", "General")
    );
    public final BooleanSetting swapBack = addSetting(
            new BooleanSetting("swap_back", "Возврат на прошлый слот", true)
                    .<BooleanSetting>withEn("Swap Back")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting cooldownCheck = addSetting(
            new BooleanSetting("cooldown_check", "Проверка кулдауна перла", true)
                    .<BooleanSetting>withEn("Check Pearl Cooldown")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
                    .<BooleanSetting>withDesc("Не переключает слот, пока эндер-жемчуг на перезарядке", "Skips slot switching while Ender Pearl is on cooldown")
    );
    public final NumberSetting silentSwitchBackDelay = addSetting(
            new NumberSetting("swap_back_delay", "Задержка возврата (тики)", 1.0, 1.0, 4.0, 1.0)
                    .<NumberSetting>withEn("Swap-Back Delay (ticks)")
                    .<NumberSetting>withGroup("Поведение", "Behavior")
                    .visibleIf(swapBack::isEnabled)
    );

    private enum Phase {
        IDLE, SELECT_SLOT, SWAP_BACK
    }

    private Phase phase = Phase.IDLE;
    private int savedSlot = -1;
    private int pearlSlot = -1;
    private int ticksInPhase = 0;

    public ClickPearlModule() {
        super("click_pearl", "Быстрый перл", "Безопасный бросок эндер-жемчуга из хотбара без флагов античита (GrimAC/Matrix)", Category.UTILITY);
        setEn("Click Pearl", "Anticheat-safe legit pearl thrower from hotbar");
    }

    @Override
    protected void onDisable() {
        phase = Phase.IDLE;
        savedSlot = -1;
        pearlSlot = -1;
        ticksInPhase = 0;
    }

    public void triggerThrow(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null || phase != Phase.IDLE) return;

        savedSlot = mc.player.getInventory().getSelectedSlot();
        pearlSlot = -1;
        ItemStack pearlStack = ItemStack.EMPTY;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() == Items.ENDER_PEARL) {
                pearlSlot = i;
                pearlStack = stack;
                break;
            }
        }

        if (pearlSlot == -1) {
            ToastManager.get().push(
                    I18n.tr("Перл", "Click Pearl"),
                    I18n.tr("Жемчуг края не найден в хотбаре!", "No Ender Pearl found in hotbar!"),
                    0xFFF43F5E
            );
            return;
        }

        if (cooldownCheck.isEnabled() && mc.player.getItemCooldownManager().isCoolingDown(pearlStack)) {
            return;
        }

        if ("Instant (Быстрый)".equals(mode.getValue())) {
            if (pearlSlot != savedSlot && mc.player.networkHandler != null) {
                mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(pearlSlot));
                mc.player.getInventory().setSelectedSlot(pearlSlot);
            }
            if (mc.interactionManager != null) {
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            } else if (mc.player.networkHandler != null) {
                mc.player.networkHandler.sendPacket(new PlayerInteractItemC2SPacket(
                        Hand.MAIN_HAND,
                        0,
                        mc.player.getYaw(),
                        mc.player.getPitch()
                ));
            }
            mc.player.swingHand(Hand.MAIN_HAND);
            if (swapBack.isEnabled() && pearlSlot != savedSlot && mc.player.networkHandler != null) {
                mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(savedSlot));
                mc.player.getInventory().setSelectedSlot(savedSlot);
            }
            phase = Phase.IDLE;
        } else {
            phase = Phase.SELECT_SLOT;
            ticksInPhase = 0;
            if (pearlSlot != savedSlot && mc.player.networkHandler != null) {
                mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(pearlSlot));
                mc.player.getInventory().setSelectedSlot(pearlSlot);
            }
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (phase == Phase.IDLE || mc == null || mc.player == null) return;
        ticksInPhase++;

        switch (phase) {
            case SELECT_SLOT -> {
                if (mc.player.getMainHandStack().getItem() == Items.ENDER_PEARL || ticksInPhase >= 1) {
                    if (mc.interactionManager != null) {
                        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    } else if (mc.player.networkHandler != null) {
                        mc.player.networkHandler.sendPacket(new PlayerInteractItemC2SPacket(
                                Hand.MAIN_HAND,
                                0,
                                mc.player.getYaw(),
                                mc.player.getPitch()
                        ));
                    }
                    mc.player.swingHand(Hand.MAIN_HAND);
                    phase = swapBack.isEnabled() && pearlSlot != savedSlot ? Phase.SWAP_BACK : Phase.IDLE;
                    ticksInPhase = 0;
                }
            }
            case SWAP_BACK -> {
                int delayTicks = Math.max(1, (int) Math.round(silentSwitchBackDelay.getValue()));
                if (ticksInPhase >= delayTicks) {
                    if (mc.player.networkHandler != null && savedSlot >= 0 && savedSlot < 9) {
                        mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(savedSlot));
                        mc.player.getInventory().setSelectedSlot(savedSlot);
                    }
                    phase = Phase.IDLE;
                    ticksInPhase = 0;
                }
            }
            default -> phase = Phase.IDLE;
        }
    }
}
