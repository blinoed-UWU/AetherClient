package dev.aetherclient.client.module.setting;

import dev.aetherclient.client.i18n.I18n;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public abstract class Setting<T> {
    private final String id;
    private final String name;
    private String nameEn;
    private String descRu = "";
    private String descEn = "";
    private String groupRu = "";
    private String groupEn = "";
    private T value;
    private final T defaultValue;
    private BooleanSupplier visibility = () -> true;

    protected Setting(String id, String name, T defaultValue) {
        this.id = id;
        this.name = name;
        this.nameEn = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return I18n.tr(name, nameEn);
    }

    public String getDesc() {
        return I18n.tr(descRu, descEn);
    }

    public boolean hasDesc() {
        return !getDesc().isEmpty();
    }

    public String getGroup() {
        return I18n.tr(groupRu, groupEn);
    }

    public String getGroupKey() {
        return groupEn != null && !groupEn.isEmpty() ? groupEn : groupRu;
    }

    public boolean hasGroup() {
        return !getGroup().isEmpty();
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S withEn(String nameEn) {
        this.nameEn = nameEn;
        return (S) this;
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S withDesc(String descRu, String descEn) {
        this.descRu = descRu != null ? descRu : "";
        this.descEn = descEn != null ? descEn : this.descRu;
        return (S) this;
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S withGroup(String groupRu, String groupEn) {
        this.groupRu = groupRu != null ? groupRu : "";
        this.groupEn = groupEn != null ? groupEn : this.groupRu;
        return (S) this;
    }

    public T getValue() {
        return value;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    public void setValue(T value) {
        this.value = value;
    }

    public boolean isVisible() {
        return visibility.getAsBoolean();
    }

    public boolean isModified() {
        return !Objects.equals(value, defaultValue);
    }

    public void resetToDefault() {
        setValue(defaultValue);
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S visibleIf(BooleanSupplier supplier) {
        this.visibility = supplier;
        return (S) this;
    }
}
