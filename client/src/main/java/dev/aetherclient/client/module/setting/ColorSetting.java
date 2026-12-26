package dev.aetherclient.client.module.setting;

import java.util.Objects;

public final class ColorSetting extends Setting<Integer> {
    public ColorSetting(String id, String name, int defaultArgb) {
        super(id, name, defaultArgb);
    }

    @Override
    public boolean isModified() {
        return !Objects.equals(getValue(), getDefaultValue());
    }

    @Override
    public void resetToDefault() {
        super.resetToDefault();
    }
}
