package dev.aetherclient.client.module.setting;

import dev.aetherclient.client.i18n.I18n;

import java.util.List;
import java.util.Objects;

public final class ModeSetting extends Setting<String> {
    private final List<String> modes;
    private List<String> enOptions;
    private List<String> ruOptions;

    public ModeSetting(String id, String name, String defaultMode, String... modes) {
        super(id, name, defaultMode);
        this.modes = List.of(modes);
    }

    public List<String> getModes() {
        return modes;
    }

    public ModeSetting withEnOptions(String... enOptions) {
        if (enOptions != null && enOptions.length > 0) {
            this.enOptions = List.of(enOptions);
        }
        return this;
    }

    public ModeSetting withRuOptions(String... ruOptions) {
        if (ruOptions != null && ruOptions.length > 0) {
            this.ruOptions = List.of(ruOptions);
        }
        return this;
    }

    public String getDisplayValue() {
        return getDisplayValueFor(getValue());
    }

    public String getDisplayValueFor(String mode) {
        if (mode == null) return "";
        int idx = modes.indexOf(mode);
        if (idx >= 0) {
            if (I18n.isEn() && enOptions != null && idx < enOptions.size()) {
                return enOptions.get(idx);
            }
            if (!I18n.isEn() && ruOptions != null && idx < ruOptions.size()) {
                return ruOptions.get(idx);
            }
        }
        return mode;
    }

    @Override
    public void setValue(String mode) {
        if (mode == null) return;
        if (modes.contains(mode)) {
            super.setValue(mode);
            return;
        }
        if (enOptions != null) {
            int idx = enOptions.indexOf(mode);
            if (idx >= 0 && idx < modes.size()) {
                super.setValue(modes.get(idx));
                return;
            }
        }
        if (ruOptions != null) {
            int idx = ruOptions.indexOf(mode);
            if (idx >= 0 && idx < modes.size()) {
                super.setValue(modes.get(idx));
            }
        }
    }

    @Override
    public boolean isModified() {
        return !Objects.equals(getValue(), getDefaultValue());
    }

    @Override
    public void resetToDefault() {
        super.resetToDefault();
    }

    public void cycle(int dir) {
        if (modes.isEmpty()) return;
        int idx = modes.indexOf(getValue());
        if (idx < 0) idx = 0;
        int next = (idx + dir + modes.size()) % modes.size();
        setValue(modes.get(next));
    }
}
