package dev.aetherclient.client.gui;

import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Friends Manager tab with nearby player quick-add chips, live in-world status badges,
 * and strictly viewport-clamped scrolled list hitboxes.
 */
final class FriendsTab {
    private final GuiContext ctx;

    FriendsTab(GuiContext ctx) {
        this.ctx = ctx;
    }

    void render(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        FriendsManager fm = FriendsManager.get();

        float barH = 30f;
        float addW = 108f;
        float inputW = w - addW - 8f;
        ctx.drawTextInput(vg, palette, x, y, inputW, barH, ctx.newFriendName,
                I18n.tr("Ник игрока...", "Player username..."),
                ctx.focusedInput == GuiContext.FOCUS_FRIEND);
        ctx.addClick(x, y, inputW, barH, () -> {
            ctx.focusedInput = GuiContext.FOCUS_FRIEND;
            ctx.playClick(mc);
        });

        float addX = x + inputW + 8f;
        ctx.drawActionButton(vg, palette, addX, y, addW, barH, "+ " + I18n.tr("Добавить", "Add"), true, false);
        ctx.addClick(addX, y, addW, barH, () -> addFriendAction(mc));

        float cursorY = y + barH + 8f;

        // Track online nearby players for quick-add and status pills
        Set<String> nearbyOnlineLower = new HashSet<>();
        if (mc != null && mc.world != null && mc.player != null && fm != null) {
            List<String> nearbyUnfriended = new ArrayList<>();
            for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player) {
                    continue;
                }
                String name = p.getName().getString();
                nearbyOnlineLower.add(name.toLowerCase(Locale.ROOT));
                if (!fm.isFriend(name) && !nearbyUnfriended.contains(name)) {
                    nearbyUnfriended.add(name);
                    if (nearbyUnfriended.size() >= 6) {
                        break;
                    }
                }
            }
            if (!nearbyUnfriended.isEmpty()) {
                Render2D.drawText(vg, I18n.tr("Рядом:", "Nearby:"), x + 2f, cursorY + 11f, 8.5f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                float chipX = x + 48f;
                for (String name : nearbyUnfriended) {
                    float cw = Render2D.measureTextBold(vg, "+ " + name, 8.4f) + 14f;
                    if (chipX + cw > x + w - 4f) {
                        break;
                    }
                    ctx.drawActionButton(vg, palette, chipX, cursorY, cw, 22f, "+ " + name, false, false);
                    ctx.addClick(chipX, cursorY, cw, 22f, () -> {
                        fm.addFriend(name);
                        ctx.playToggle(mc, true);
                    });
                    chipX += cw + 5f;
                }
                cursorY += 30f;
            }
        }

        float listY = cursorY;
        float listH = Math.max(40f, (y + h) - listY);
        Set<String> friends = fm != null ? fm.getFriends() : Set.of();

        if (friends.isEmpty()) {
            Render2D.drawText(vg,
                    I18n.tr("Список друзей пуст — добавьте ник выше или нажмите СКМ по игроку",
                            "Friends list is empty — add a username above or middle-click a player"),
                    x + w * 0.5f, listY + listH * 0.42f, 9.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            ctx.maxScroll = 0f;
            return;
        }

        List<String> friendList = new ArrayList<>(friends);
        float rowH = 34f;
        float gap = 6f;
        float totalH = friendList.size() * (rowH + gap);
        ctx.maxScroll = Math.max(0f, totalH - listH);
        ctx.targetScroll = GuiContext.clamp(ctx.targetScroll, 0f, ctx.maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);
        for (int i = 0; i < friendList.size(); i++) {
            final String name = friendList.get(i);
            float ry = listY + i * (rowH + gap) - ctx.currentScroll;
            if (ry + rowH < listY - 4f || ry > listY + listH + 4f) {
                continue;
            }

            float rw = w - 6f;
            boolean inWorldNow = nearbyOnlineLower.contains(name.toLowerCase(Locale.ROOT));
            Render2D.drawRoundedRect(vg, x, ry, rw, rowH, 8f, palette.darkMode ? 0x0FFFFFFF : 0x7EFFFFFF);
            Render2D.drawRoundedOutline(vg, x + 0.4f, ry + 0.4f, rw - 0.8f, rowH - 0.8f, 7.6f, 0.8f, palette.outline);

            Render2D.drawIcon(vg, IconType.USER, x + 15f, ry + rowH * 0.5f, 11f, 0xFF10B981);

            float delX = x + rw - 28f;
            float btnY = ry + 6f;

            Render2D.pushScissor(vg, x + 28f, ry, Math.max(40f, delX - (x + 36f)), rowH);
            String label = inWorldNow ? (name + "  ·  " + I18n.tr("Рядом", "Nearby")) : name;
            Render2D.drawTextBold(vg, label, x + 29f, ry + rowH * 0.5f, 9.5f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            boolean dh = ctx.isHoveredClipped(delX, btnY, 22f, 22f, listY, listY + listH);
            Render2D.drawRoundedRect(vg, delX, btnY, 22f, 22f, 6f,
                    dh ? AetherPalette.withAlpha(0xFFF43F5E, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
            Render2D.drawIcon(vg, IconType.TRASH, delX + 11f, btnY + 11f, 10f,
                    dh ? 0xFFF43F5E : palette.onSurfaceVariant);

            if (fm != null) {
                ctx.addClippedClick(delX, btnY, 22f, 22f, listY, listY + listH, () -> {
                    fm.removeFriend(name);
                    ctx.playClick(mc);
                });
            }
        }
        Render2D.popScissor(vg);
        ctx.drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    void addFriendAction(MinecraftClient mc) {
        FriendsManager fm = FriendsManager.get();
        String name = ctx.newFriendName.trim();
        if (fm != null && !name.isEmpty()) {
            fm.addFriend(name);
            ctx.newFriendName = "";
            ctx.focusedInput = GuiContext.FOCUS_NONE;
            ctx.playToggle(mc, true);
            ToastManager.get().push(I18n.tr("Друзья", "Friends"), "+ " + name, 0xFF10B981, 2.0f);
        }
    }
}
