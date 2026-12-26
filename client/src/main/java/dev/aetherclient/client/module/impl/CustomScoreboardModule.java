package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

public final class CustomScoreboardModule extends Module {
    private static final Pattern SERVER_DOMAIN_PATTERN = Pattern.compile(
            "(?i)(?:play\\.|mc\\.|hub\\.|lobby\\.)?[a-z0-9-]+\\.(?:ru|net|com|org|gg|xyz|fun|su|me|pro|io|dev|top|club)"
    );

    public final ModeSetting position = addSetting(
            new ModeSetting("position", "Сторона экрана", "Правый",
                    "Правый", "Левый", "По центру")
                    .withEnOptions("Right", "Left", "Center")
                    .<ModeSetting>withEn("Screen Side")
                    .<ModeSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб скорборда", 1.0, 0.6, 1.6, 0.05)
                    .<NumberSetting>withEn("Scoreboard Scale")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting offsetX = addSetting(
            new NumberSetting("offset_x", "Смещение по X", 0.0, -250.0, 250.0, 5.0)
                    .<NumberSetting>withEn("Offset X")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting offsetY = addSetting(
            new NumberSetting("offset_y", "Смещение по Y", 0.0, -250.0, 250.0, 5.0)
                    .<NumberSetting>withEn("Offset Y")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент", "Киберпанк", "Стекло")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient", "Cyberpunk", "Glass")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting textColor = addSetting(
            new ColorSetting("text_col", "Цвет текста", 0xFFFFFFFF)
                    .<ColorSetting>withEn("Text Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Плотность стекла", 0.62, 0.15, 0.95, 0.02)
                    .<NumberSetting>withEn("Glass Opacity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting roundedCorners = addSetting(
            new BooleanSetting("rounded", "Скругленные углы", true)
                    .<BooleanSetting>withEn("Rounded Corners")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting cornerRadius = addSetting(
            new NumberSetting("radius", "Радиус скругления", 8.0, 2.0, 18.0, 1.0)
                    .<NumberSetting>withEn("Corner Radius")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
                    .visibleIf(roundedCorners::isEnabled)
    );
    public final BooleanSetting accentBar = addSetting(
            new BooleanSetting("accent_bar", "Акцентная полоса сверху", true)
                    .<BooleanSetting>withEn("Top Accent Bar")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting blur = addSetting(
            new BooleanSetting("blur", "Размытие фона (Kawase)", true)
                    .<BooleanSetting>withEn("Blur Background")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting showTitle = addSetting(
            new BooleanSetting("show_title", "Показывать заголовок", true)
                    .<BooleanSetting>withEn("Show Title")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting redScores = addSetting(
            new BooleanSetting("red_scores", "Красные очки справа", true)
                    .<BooleanSetting>withEn("Red Scores")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting hideNumbers = addSetting(
            new BooleanSetting("hide_numbers", "Скрыть числа справа", false)
                    .<BooleanSetting>withEn("Hide Score Numbers")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
                    .<BooleanSetting>withDesc("Убирает правую колонку ванильных номеров строк", "Hides the vanilla right-hand score number column")
    );
    public final BooleanSetting smoothHeight = addSetting(
            new BooleanSetting("smooth_height", "Плавная высота", true)
                    .<BooleanSetting>withEn("Smooth Height Transition")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting hideServerIp = addSetting(
            new BooleanSetting("hide_ip", "Скрывать IP сервера (Стример)", false)
                    .<BooleanSetting>withEn("Hide Server IP")
                    .<BooleanSetting>withGroup("Приватность", "Privacy")
    );

    public CustomScoreboardModule() {
        super("scoreboard", "Скорборд", "Стилизованный скорборд в стиле Material 3 Liquid Glass со скруглением и размытием", Category.HUD);
        setEn("Scoreboard", "Material 3 styled scoreboard with custom scale, offsets, blur and streamer mode");
    }

    public static String maskServerDomains(String raw) {
        if (raw == null || raw.isEmpty()) return raw;
        if (SERVER_DOMAIN_PATTERN.matcher(raw).find()) {
            return SERVER_DOMAIN_PATTERN.matcher(raw).replaceAll("AetherClient.dev");
        }
        return raw;
    }

    public String readTitle(MinecraftClient mc) {
        if (mc == null || mc.world == null) return null;
        try {
            Scoreboard sb = mc.world.getScoreboard();
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj == null) return null;
            String title = obj.getDisplayName().getString();
            return hideServerIp.isEnabled() ? maskServerDomains(title) : title;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public List<String[]> readRows(MinecraftClient mc) {
        List<String[]> rows = new ArrayList<>();
        if (mc == null || mc.world == null) return rows;
        try {
            Scoreboard sb = mc.world.getScoreboard();
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj == null) return rows;
            Collection<ScoreboardEntry> entries = sb.getScoreboardEntries(obj);
            if (entries == null || entries.isEmpty()) return rows;

            for (ScoreboardEntry entry : entries) {
                if (entry.hidden()) continue;
                Team team = sb.getScoreHolderTeam(entry.owner());
                String name = Team.decorateName(team, entry.name()).getString();
                if (hideServerIp.isEnabled()) {
                    name = maskServerDomains(name);
                }
                String score = Integer.toString(entry.value());
                rows.add(new String[]{name, score});
            }

            rows.sort(Comparator.comparingInt((String[] a) -> {
                try {
                    return Integer.parseInt(a[1]);
                } catch (Exception ignored) {
                    return 0;
                }
            }).reversed());

            if (rows.size() > 15) {
                return rows.subList(0, 15);
            }
            return rows;
        } catch (Throwable ignored) {
            return rows;
        }
    }
}
