package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.discord.DiscordIpcClient;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DiscordRpcModule extends Module {
    public final BooleanSetting showServer = addSetting(
            new BooleanSetting("show_server", "Показывать сервер", true)
                    .<BooleanSetting>withEn("Show Server")
                    .<BooleanSetting>withGroup("Информация", "Activity Details")
                    .<BooleanSetting>withDesc("Отображать адрес текущего мультиплеер-сервера", "Displays the current multiplayer server address")
    );
    public final BooleanSetting showName = addSetting(
            new BooleanSetting("show_name", "Показывать ник", true)
                    .<BooleanSetting>withEn("Show Nickname")
                    .<BooleanSetting>withGroup("Информация", "Activity Details")
    );
    public final BooleanSetting showDimension = addSetting(
            new BooleanSetting("show_dimension", "Показывать измерение", true)
                    .<BooleanSetting>withEn("Show Dimension")
                    .<BooleanSetting>withGroup("Информация", "Activity Details")
    );
    public final BooleanSetting showBiome = addSetting(
            new BooleanSetting("show_biome", "Показывать биом", false)
                    .<BooleanSetting>withEn("Show Biome")
                    .<BooleanSetting>withGroup("Информация", "Activity Details")
    );
    public final BooleanSetting showHeldItem = addSetting(
            new BooleanSetting("show_held_item", "Предмет в руке", false)
                    .<BooleanSetting>withEn("Show Held Item")
                    .<BooleanSetting>withGroup("Информация", "Activity Details")
    );
    public final BooleanSetting showElapsed = addSetting(
            new BooleanSetting("show_elapsed", "Таймер сессии", true)
                    .<BooleanSetting>withEn("Show Elapsed Time")
                    .<BooleanSetting>withGroup("Оформление", "Presentation")
    );
    public final ModeSetting customStatePreset = addSetting(
            new ModeSetting("custom_state", "Статус / теглайн", "Авто",
                    "Авто", "PvP Арена", "Выживание SMP", "Строительство", "Чистый клиент")
                    .withEnOptions("Auto", "PvP Arena", "SMP Survival", "Building", "Clean Client")
                    .<ModeSetting>withEn("State Preset")
                    .<ModeSetting>withGroup("Оформление", "Presentation")
    );
    public final BooleanSetting privacyMask = addSetting(
            new BooleanSetting("privacy_mask", "Режим приватности", false)
                    .<BooleanSetting>withEn("Privacy Mask")
                    .<BooleanSetting>withGroup("Приватность", "Privacy")
                    .<BooleanSetting>withDesc("Скрывает ваш ник и IP сервера в Discord (режим стримера)", "Hides your username and server IP from Discord Rich Presence")
    );

    private DiscordIpcClient client;
    private long lastUpdateMs = 0L;
    private final AtomicBoolean updating = new AtomicBoolean(false);
    private ExecutorService rpcExecutor;

    /** Guards against queued tasks re-creating the IPC client after disable(). */
    private volatile boolean disabled = true;

    public DiscordRpcModule() {
        super("discord_rpc", "Discord RPC", "Отображение красивого статуса в профиле Discord", Category.CLIENT);
        setEn("Discord RPC", "Rich Presence status in your Discord profile");
    }

    @Override
    protected void onEnable() {
        disabled = false;
        initExecutor();
        lastUpdateMs = 0L;
        ExecutorService exec = rpcExecutor;
        if (exec != null) {
            exec.execute(() -> {
                if (disabled || !isEnabled()) return;
                try {
                    if (client == null) {
                        client = new DiscordIpcClient();
                    }
                    client.connect();
                } catch (Throwable ignored) {
                }
            });
        }
    }

    @Override
    protected void onDisable() {
        disabled = true;
        ExecutorService exec;
        synchronized (this) {
            exec = rpcExecutor;
            rpcExecutor = null;
        }
        if (exec != null) {
            try {
                exec.execute(() -> {
                    if (client != null) {
                        client.close();
                        client = null;
                    }
                });
            } catch (Throwable ignored) {
                if (client != null) {
                    client.close();
                    client = null;
                }
            }
            // Graceful shutdown so the queued close() packet flushes cleanly before worker exits
            exec.shutdown();
        } else if (client != null) {
            client.close();
            client = null;
        }
    }

    private synchronized void initExecutor() {
        if (rpcExecutor == null || rpcExecutor.isShutdown()) {
            rpcExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Aether-DiscordRPC-Worker");
                t.setDaemon(true);
                return t;
            });
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || disabled) return;
        long now = System.currentTimeMillis();
        if (now - lastUpdateMs < 4000L) return;
        lastUpdateMs = now;

        if (mc == null) return;

        NameProtectModule np = null;
        AetherClientMain main = AetherClientMain.getInstance();
        if (main != null && main.getModuleManager() != null) {
            np = main.getModuleManager().nameProtect;
        }
        boolean hideIdentity = privacyMask.isEnabled() || (np != null && np.isEnabled());
        boolean hideIp = privacyMask.isEnabled() || (np != null && np.isEnabled() && np.maskServerIp.isEnabled());

        StringBuilder detailsSb = new StringBuilder();
        if (showName.isEnabled() && mc.player != null) {
            String rawName = mc.player.getName().getString();
            String shownName = hideIdentity
                    ? (np != null && np.isEnabled() ? np.getEffectiveAlias() : "AetherUser")
                    : rawName;
            detailsSb.append(shownName).append(" • MC 1.21.11");
        } else {
            detailsSb.append("AetherClient • MC 1.21.11");
        }

        if (showHeldItem.isEnabled() && mc.player != null) {
            ItemStack mainStack = mc.player.getMainHandStack();
            if (!mainStack.isEmpty()) {
                String itemTitle = mainStack.getName().getString();
                if (itemTitle.length() > 24) {
                    itemTitle = itemTitle.substring(0, 23) + "...";
                }
                detailsSb.append(" · ").append(itemTitle);
            }
        }

        String stateStr;
        String serverIpStr = null;
        String preset = customStatePreset.getValue();
        if (!"Авто".equals(preset)) {
            stateStr = customStatePreset.getDisplayValue();
        } else if (mc.world == null) {
            stateStr = I18n.tr("В главном меню", "In Main Menu");
        } else if (mc.isInSingleplayer()) {
            stateStr = I18n.tr("Одиночная игра", "Singleplayer");
        } else {
            ServerInfo sInfo = mc.getCurrentServerEntry();
            if (sInfo != null && showServer.isEnabled() && !hideIp) {
                stateStr = I18n.tr("Сервер: ", "Server: ") + sInfo.address;
                serverIpStr = sInfo.address;
            } else {
                stateStr = I18n.tr("Сетевая игра", "Multiplayer");
            }
        }

        if (mc.world != null && mc.player != null) {
            if (showDimension.isEnabled()) {
                stateStr = stateStr + " · " + formatDimension(mc);
            }
            if (showBiome.isEnabled()) {
                String biome = formatBiome(mc);
                if (!biome.isEmpty()) {
                    stateStr = stateStr + " (" + biome + ")";
                }
            }
        }

        final String details = detailsSb.toString();
        final String state = stateStr;
        final String serverIp = serverIpStr;
        final boolean elapsed = showElapsed.isEnabled();

        initExecutor();
        ExecutorService exec = rpcExecutor;
        if (exec == null || exec.isShutdown()) return;

        if (updating.compareAndSet(false, true)) {
            try {
                exec.execute(() -> {
                    try {
                        if (disabled || !isEnabled()) return;
                        if (client == null) {
                            client = new DiscordIpcClient();
                        }
                        client.updatePresence(details, state, serverIp, elapsed);
                    } catch (Throwable ignored) {
                    } finally {
                        updating.set(false);
                    }
                });
            } catch (Throwable ignored) {
                updating.set(false);
            }
        }
    }

    private static String formatDimension(MinecraftClient mc) {
        String path = mc.world.getRegistryKey().getValue().getPath();
        return switch (path) {
            case "the_nether" -> I18n.tr("Незер", "Nether");
            case "the_end" -> I18n.tr("Энд", "End");
            default -> I18n.tr("Верхний мир", "Overworld");
        };
    }

    private static String formatBiome(MinecraftClient mc) {
        try {
            BlockPos pos = mc.player.getBlockPos();
            var entry = mc.world.getBiome(pos);
            if (entry != null && entry.getKey().isPresent()) {
                String raw = entry.getKey().get().getValue().getPath().replace('_', ' ');
                if (!raw.isEmpty()) {
                    return Character.toUpperCase(raw.charAt(0)) + raw.substring(1).toLowerCase(Locale.ROOT);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
}
