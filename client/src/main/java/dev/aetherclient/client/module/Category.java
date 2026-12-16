package dev.aetherclient.client.module;

import dev.aetherclient.client.i18n.I18n;

public enum Category {
    VISUAL("Визуалы", "Visuals"),
    WORLD("Мир и Камера", "World & Cam"),
    PLAYER("Игрок и FX", "Player & FX"),
    HUD("Интерфейс", "Interface"),
    UTILITY("Утилиты", "Utilities"),
    CLIENT("Клиент", "Client");

    private final String displayName;
    private final String displayNameEn;

    Category(String displayName, String displayNameEn) {
        this.displayName = displayName;
        this.displayNameEn = displayNameEn;
    }

    public String getDisplayName() {
        return I18n.tr(displayName, displayNameEn);
    }
}
