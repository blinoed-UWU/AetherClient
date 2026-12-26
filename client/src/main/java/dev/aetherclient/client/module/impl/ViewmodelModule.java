package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class ViewmodelModule extends Module {
    public final NumberSetting posX = addSetting(
            new NumberSetting("pos_x", "Смещение X", 0.0, -1.2, 1.2, 0.05)
                    .<NumberSetting>withEn("Offset X")
                    .<NumberSetting>withGroup("Позиция", "Position")
    );
    public final NumberSetting posY = addSetting(
            new NumberSetting("pos_y", "Смещение Y", 0.0, -1.2, 1.2, 0.05)
                    .<NumberSetting>withEn("Offset Y")
                    .<NumberSetting>withGroup("Позиция", "Position")
    );
    public final NumberSetting posZ = addSetting(
            new NumberSetting("pos_z", "Смещение Z", 0.0, -1.2, 1.2, 0.05)
                    .<NumberSetting>withEn("Offset Z")
                    .<NumberSetting>withGroup("Позиция", "Position")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Размер", 1.0, 0.3, 2.0, 0.05)
                    .<NumberSetting>withEn("Item Scale")
                    .<NumberSetting>withGroup("Позиция", "Position")
    );
    public final NumberSetting swingMultiplier = addSetting(
            new NumberSetting("swing_mult", "Множитель взмаха", 1.0, 0.2, 2.0, 0.05)
                    .<NumberSetting>withEn("Swing Multiplier")
                    .<NumberSetting>withGroup("Позиция", "Position")
    );

    public final NumberSetting rotPitch = addSetting(
            new NumberSetting("rot_pitch", "Наклон (Pitch)", 0.0, -90.0, 90.0, 2.0)
                    .<NumberSetting>withEn("Pitch")
                    .<NumberSetting>withGroup("Поворот", "Rotation")
    );
    public final NumberSetting rotYaw = addSetting(
            new NumberSetting("rot_yaw", "Поворот (Yaw)", 0.0, -90.0, 90.0, 2.0)
                    .<NumberSetting>withEn("Yaw")
                    .<NumberSetting>withGroup("Поворот", "Rotation")
    );
    public final NumberSetting rotRoll = addSetting(
            new NumberSetting("rot_roll", "Крен (Roll)", 0.0, -90.0, 90.0, 2.0)
                    .<NumberSetting>withEn("Roll")
                    .<NumberSetting>withGroup("Поворот", "Rotation")
    );

    public final BooleanSetting mirrorHands = addSetting(
            new BooleanSetting("mirror_hands", "Зеркалить левую руку", true)
                    .<BooleanSetting>withEn("Mirror Left Hand")
                    .<BooleanSetting>withGroup("Левая рука", "Offhand")
    );
    public final BooleanSetting mainHandOnly = addSetting(
            new BooleanSetting("main_hand", "Только правая рука", false)
                    .<BooleanSetting>withEn("Main Hand Only")
                    .<BooleanSetting>withGroup("Левая рука", "Offhand")
    );
    public final BooleanSetting separateHands = addSetting(
            new BooleanSetting("separate_hands", "Раздельная настройка рук", false)
                    .<BooleanSetting>withEn("Separate Hands")
                    .<BooleanSetting>withGroup("Левая рука", "Offhand")
                    .visibleIf(() -> !mainHandOnly.isEnabled())
    );
    public final NumberSetting offhandX = addSetting(
            new NumberSetting("off_x", "Левая рука X", 0.0, -1.2, 1.2, 0.05)
                    .<NumberSetting>withEn("Offhand X")
                    .<NumberSetting>withGroup("Левая рука", "Offhand")
                    .visibleIf(() -> !mainHandOnly.isEnabled() && separateHands.isEnabled())
    );
    public final NumberSetting offhandY = addSetting(
            new NumberSetting("off_y", "Левая рука Y", 0.0, -1.2, 1.2, 0.05)
                    .<NumberSetting>withEn("Offhand Y")
                    .<NumberSetting>withGroup("Левая рука", "Offhand")
                    .visibleIf(() -> !mainHandOnly.isEnabled() && separateHands.isEnabled())
    );
    public final NumberSetting offhandZ = addSetting(
            new NumberSetting("off_z", "Левая рука Z", 0.0, -1.2, 1.2, 0.05)
                    .<NumberSetting>withEn("Offhand Z")
                    .<NumberSetting>withGroup("Левая рука", "Offhand")
                    .visibleIf(() -> !mainHandOnly.isEnabled() && separateHands.isEnabled())
    );
    public final NumberSetting offhandScale = addSetting(
            new NumberSetting("off_scale", "Размер левой руки", 1.0, 0.3, 2.0, 0.05)
                    .<NumberSetting>withEn("Offhand Scale")
                    .<NumberSetting>withGroup("Левая рука", "Offhand")
                    .visibleIf(() -> !mainHandOnly.isEnabled() && separateHands.isEnabled())
    );

    public ViewmodelModule() {
        super("viewmodel", "Позиция рук", "Кастомизация позиции, угла и масштаба рук и предметов от первого лица с отзеркаливанием и раздельной настройкой", Category.PLAYER);
        setEn("Viewmodel", "Custom 1st-person hand position, rotation and item scale with mirrored and separate hand controls");
    }
}
