package com.piranport.client;

import com.piranport.PiranPort;
import com.piranport.client.input.DebugInputHandler;
import com.piranport.network.BattleReportPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 个人战果位于右侧，独立于火控、变身、持有武器以及目标是否仍在客户端视野内。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID, value = Dist.CLIENT)
public final class BattleReportHud {
    private static final BattleReportFeed FEED = new BattleReportFeed();
    private static final int ROW_HEIGHT = 41;
    private static final int GAP = 3;

    private BattleReportHud() {}

    // 每行一个八位掩码，按原版 GUI 像素绘制。图形和文字同时区分战果，避免仅依赖颜色。
    private enum Medal {
        SHELL("shell", 0x27639a, 0xbfe7ff, 0x07,0x0f,0x1f,0x3e,0x7c,0x38,0x94,0x48),
        OVERPEN("overpen", 0x675787, 0xf4d9a5, 0x30,0x34,0x02,0xff,0x02,0x34,0x30,0x30),
        TORPEDO("torpedo", 0x167272, 0xb3f6df, 0,0,0x80,0xfe,0xff,0xfe,0x80,0),
        BOMB("bomb", 0x245a90, 0xbcefff, 0x81,0x7e,0x18,0x3c,0x7e,0x7e,0x3c,0x18),
        MISSILE("missile", 0x295a88, 0xc7edff, 0x03,0x07,0x0f,0x7e,0x1c,0x2a,0x42,0x80),
        DEPTH("depth", 0x126866, 0xaceedf, 0x7e,0x42,0x7e,0x7e,0x42,0x7e,0,0x66),
        GUN("gun", 0x386788, 0xc8edff, 0,0x42,0x66,0x66,0x66,0x66,0,0x66),
        RAIL("railgun", 0x315893, 0x89ffff, 0x06,0x0c,0x18,0x3e,0x7c,0x18,0x30,0x60),
        SPEAR("spear", 0x415996, 0xffde83, 0x0f,0x07,0x0b,0x11,0x20,0x40,0x80,0),
        CIWS("ciws", 0x20678a, 0xb4eeff, 0x11,0x22,0x44,0x38,0x7c,0xfe,0x38,0xff),
        ROCKET("rocket", 0x275986, 0xffdea6, 0x18,0x3c,0x3c,0x3c,0x7e,0x5a,0x18,0x08),
        FIRE("fire", 0xb54720, 0xffcb75, 0x10,0x18,0x1a,0x5e,0x7f,0x6f,0x66,0x3c),
        CRIT("critical", 0xa36913, 0xffdf73, 0x10,0x54,0x38,0xfe,0x38,0x54,0x10,0),
        SUNK("sunk", 0x9d2434, 0xffcf7e, 0x10,0x38,0x7c,0x10,0xff,0x7e,0,0x66),
        DOWNED("downed", 0x9d2434, 0xffcf7e, 0x18,0x18,0x7e,0xff,0x18,0x18,0x3c,0x18),
        KILL("killed", 0x9d2434, 0xffcf7e, 0x3c,0x7e,0xff,0x99,0xff,0x7e,0x24,0x3c);

        final String key;
        final int color, stripe;
        final int[] pixels;

        Medal(String key, int color, int stripe, int... pixels) {
            this.key = "hud.piranportr.battle." + key;
            this.color = color;
            this.stripe = stripe;
            this.pixels = pixels;
        }

        static Medal weapon(BattleReportPayload.Weapon weapon) {
            return switch (weapon) {
                case SHELL -> SHELL;
                case OVERPEN -> OVERPEN;
                case TORPEDO -> TORPEDO;
                case BOMB -> BOMB;
                case MISSILE -> MISSILE;
                case DEPTH_CHARGE -> DEPTH;
                case GUN -> GUN;
                case RAILGUN -> RAIL;
                case SPEAR -> SPEAR;
                case CIWS -> CIWS;
                case ROCKET -> ROCKET;
            };
        }
    }

    public static void receive(BattleReportPayload report) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && DebugInputHandler.isHitDisplayEnabled()) FEED.accept(report, mc.gui.getGuiTicks());
    }

    public static void clear() { FEED.clear(); }

    @SubscribeEvent
    public static void render(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.HOTBAR)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !DebugInputHandler.isHitDisplayEnabled()) return;
        int now = mc.gui.getGuiTicks();
        List<BattleReportFeed.Row> rows = FEED.visible(now);
        if (rows.isEmpty()) return;
        GuiGraphics gui = event.getGuiGraphics();
        int right = gui.guiWidth() - 8;
        int top = Math.max(30, gui.guiHeight() / 5);
        int maxWidth = gui.guiWidth() / 2 - 18;
        // 勋带图案由大量短横线组成，合并提交，避免逐像素刷新缓冲。
        gui.drawManaged(() -> {
            for (int i = 0; i < rows.size(); i++) {
                BattleReportFeed.Row row = rows.get(i);
                drawRow(gui, mc.font, row.report(), right, top + i * ROW_HEIGHT, maxWidth, row.alpha(now));
            }
        });
    }

    private static void drawRow(GuiGraphics gui, Font font, BattleReportPayload p, int right, int y, int maxWidth, int alpha) {
        int fg = alpha << 24 | 0xffffff;
        int bg = alpha * 3 / 4 << 24 | 0x081a2b;
        String amount = formatDamage(p.damage());
        String damage = Component.translatable("hud.piranportr.battle.damage", amount).getString();
        int dx = right - 3 - font.width(damage);
        String name = font.plainSubstrByWidth(p.name().getString(), Math.max(0, maxWidth - font.width(damage) - 12));
        int nx = dx - 6 - font.width(name);
        gui.fill(nx - 3, y, right, y + 12, bg);
        gui.drawString(font, name, nx, y + 2, fg);
        gui.drawString(font, damage, dx, y + 2, alpha << 24 | 0xffe1a3);

        List<Medal> medals = new ArrayList<>(4);
        medals.add(Medal.weapon(p.weapon()));
        if ((p.flags() & BattleReportPayload.CRITICAL) != 0) medals.add(Medal.CRIT);
        if ((p.flags() & BattleReportPayload.FIRE) != 0) medals.add(Medal.FIRE);
        if ((p.flags() & BattleReportPayload.SUNK) != 0) medals.add(Medal.SUNK);
        if ((p.flags() & BattleReportPayload.DOWNED) != 0) medals.add(Medal.DOWNED);
        if ((p.flags() & BattleReportPayload.KILLED) != 0) medals.add(Medal.KILL);
        int width = Math.min(52, (maxWidth + GAP) / medals.size() - GAP);
        for (int i = 0; i < medals.size(); i++) {
            Medal medal = medals.get(i);
            int x = right - (medals.size() - i) * (width + GAP) + GAP;
            drawBand(gui, font, medal, i == 0 ? p.hits() : 1, x, y + 14, width, alpha);
            String label = Component.translatable(medal.key).getString();
            int center = x + width / 2;
            float scale = Math.min(1f, (float) (width - 2) / Math.max(1, font.width(label)));
            gui.fill(x, y + 28, x + width, y + 39, bg);
            gui.pose().pushPose();
            gui.pose().translate(center, y + 29 + (1 - scale) * 4, 0);
            gui.pose().scale(scale, scale, 1f);
            gui.drawString(font, label, -font.width(label) / 2, 0, fg);
            gui.pose().popPose();
        }
    }

    static String formatDamage(float damage) {
        if (damage > 0 && damage < 0.05f) return "<0.1";
        return String.format(Locale.ROOT, "%.1f", damage).replaceFirst("\\.0$", "");
    }

    private static void drawBand(GuiGraphics gui, Font font, Medal medal, int count, int x, int y, int w, int alpha) {
        int a = alpha << 24;
        gui.fill(x, y, x + w, y + 13, a | medal.color);
        for (int d : new int[]{2, 3, 5, w - 6, w - 4, w - 3}) {
            gui.fill(x + d, y, x + d + 1, y + 13, a | medal.stripe);
        }
        gui.fill(x, y, x + w, y + 1, alpha / 3 << 24 | 0xffffff);
        gui.fill(x, y + 11, x + w, y + 13, alpha / 3 << 24);
        String text = count > 1 ? "×" + count : "";
        int iconX = x + (w - 8 - (text.isEmpty() ? 0 : font.width(text) + 3)) / 2;
        for (int v = 0; v < 8; v++) {
            int row = medal.pixels[v];
            for (int u = 0; u < 8; u++) {
                if ((row & (128 >> u)) == 0) continue;
                int start = u;
                while (u < 7 && (row & (64 >> u)) != 0) u++;
                gui.fill(iconX + start, y + 2 + v, iconX + u + 1, y + 3 + v, a | 0xfff4d6);
            }
        }
        if (!text.isEmpty()) gui.drawString(font, text, iconX + 11, y + 2, a | 0xffffff);
    }
}
