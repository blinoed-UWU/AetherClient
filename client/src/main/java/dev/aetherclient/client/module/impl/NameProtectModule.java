package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;

import java.util.regex.Pattern;

public final class NameProtectModule extends Module {
    public final ModeSetting alias = addSetting(
            new ModeSetting("alias", "Псевдоним", "AetherUser",
                    "AetherUser", "Protected", "Anonymous", "You", "Ghost", "Legend")
                    .<ModeSetting>withEn("Alias")
                    .<ModeSetting>withGroup("Псевдоним", "Identity")
                    .<ModeSetting>withDesc("Свой произвольный ник можно задать в чате командой .nick <имя>", "Set any custom nickname in chat using .nick <name>")
    );
    public final BooleanSetting maskInScoreboard = addSetting(
            new BooleanSetting("mask_scoreboard", "В скорборде", true)
                    .<BooleanSetting>withEn("In Scoreboard")
                    .<BooleanSetting>withGroup("Области скрытия", "Mask Targets")
    );
    public final BooleanSetting maskInTab = addSetting(
            new BooleanSetting("mask_tab", "В табе", true)
                    .<BooleanSetting>withEn("In Tab")
                    .<BooleanSetting>withGroup("Области скрытия", "Mask Targets")
    );
    public final BooleanSetting maskInNametag = addSetting(
            new BooleanSetting("mask_nametag", "В именах", true)
                    .<BooleanSetting>withEn("In Nametags")
                    .<BooleanSetting>withGroup("Области скрытия", "Mask Targets")
    );
    public final BooleanSetting maskInTargetHud = addSetting(
            new BooleanSetting("mask_targethud", "В Target HUD", true)
                    .<BooleanSetting>withEn("In Target HUD")
                    .<BooleanSetting>withGroup("Области скрытия", "Mask Targets")
    );
    public final BooleanSetting maskInChat = addSetting(
            new BooleanSetting("mask_chat", "В чате", true)
                    .<BooleanSetting>withEn("In Chat")
                    .<BooleanSetting>withGroup("Области скрытия", "Mask Targets")
    );
    public final BooleanSetting maskOthers = addSetting(
            new BooleanSetting("mask_others", "Скрывать чужие ники (Стример)", false)
                    .<BooleanSetting>withEn("Mask Other Players")
                    .<BooleanSetting>withGroup("Режим стримера", "Streamer Mode")
    );
    public final BooleanSetting maskServerIp = addSetting(
            new BooleanSetting("mask_server_ip", "Скрывать IP сервера", true)
                    .<BooleanSetting>withEn("Mask Server IP")
                    .<BooleanSetting>withGroup("Режим стримера", "Streamer Mode")
    );
    public final BooleanSetting maskSkin = addSetting(
            new BooleanSetting("mask_skin", "Скрывать скин в виджетах", false)
                    .<BooleanSetting>withEn("Mask Avatar Skin")
                    .<BooleanSetting>withGroup("Режим стримера", "Streamer Mode")
    );

    private String customAlias = "";

    public NameProtectModule() {
        super("name_protect", "Скрыть ник", "Заменяет ваш никнейм и ники игроков на выбранный псевдоним во всех элементах интерфейса (чат, таб, скорборд, ESP)", Category.CLIENT);
        setEn("Name Protect", "Masks your username and opponents' names across widgets, chat, tab, scoreboard and ESP");
    }

    public String getCustomAlias() {
        return customAlias;
    }

    public void setCustomAlias(String customAlias) {
        this.customAlias = customAlias == null ? "" : customAlias.trim();
    }

    public String getEffectiveAlias() {
        return (customAlias != null && !customAlias.isEmpty()) ? customAlias : alias.getValue();
    }

    public String mask(String rawName) {
        if (!isEnabled() || rawName == null || rawName.isEmpty()) return rawName;
        return getEffectiveAlias();
    }

    public String filterText(String text, String clientPlayerName) {
        if (!isEnabled() || text == null || text.isEmpty()) return text;
        if (clientPlayerName == null || clientPlayerName.isEmpty()) return text;
        return text.replaceAll("(?i)" + Pattern.quote(clientPlayerName), getEffectiveAlias());
    }

    public String maskIp(String serverAddress) {
        if (!isEnabled() || !maskServerIp.isEnabled() || serverAddress == null || serverAddress.isEmpty()) {
            return serverAddress;
        }
        return "AetherClient.dev";
    }

    @Override
    public String getDisplaySuffix() {
        return getEffectiveAlias();
    }
}
