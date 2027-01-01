package com.piranport.client;

import com.piranport.PiranPort;
import com.piranport.client.input.DebugInputHandler;
import com.piranport.network.BattleReportPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;

/** 个人战果位于右侧，独立于火控、变身、持有武器以及目标是否仍在客户端视野内。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID, value = Dist.CLIENT)
public final class BattleReportHud {
    private static final BattleReportFeed FEED = new BattleReportFeed();
    private static final int WIDTH = 32;
    private static final int HEIGHT = 20;
    private static final int GAP = 3;

    private BattleReportHud() {}

    // 图案按行存储，以整数倍居中绘制到 16×16 像素区域。
    private enum Medal {
        SHELL(0x27639a, 0xbfe7ff, 0x03,0x0f,0x1f,0x3e,0x7c,0xb8,0x50,0x20),
        OVERPEN(0x675787, 0xf4d9a5, 0x30,0x34,0x06,0xff,0xff,0x06,0x34,0x30),
        TORPEDO(0x167272, 0xb3f6df,
                0x0000, 0x0000, 0x0000, 0x0000, 0x6000, 0x7000, 0x3ffe, 0xffff,
                0xffff, 0x3ffe, 0x7000, 0x6000, 0x0000, 0x0000, 0x0000, 0x0000),
        BOMB(0x245a90, 0xbcefff,
                0x1998, 0x1db8, 0x1ff8, 0x0ff0, 0x03c0, 0x07e0, 0x0ff0, 0x0ff0,
                0x0ff0, 0x0ff0, 0x0ff0, 0x0ff0, 0x0ff0, 0x0ff0, 0x0ff0, 0x0ff0),
        MISSILE(0x295a88, 0xc7edff,
                0x0003, 0x000f, 0x001f, 0x003e, 0x007c, 0x07f8, 0x0ff0, 0x03e0,
                0x07e0, 0x4fe0, 0x7fc0, 0x7e00, 0x3e00, 0x1e00, 0x0e00, 0x0600),
        DEPTH(0x126866, 0xaceedf,
                0x0000, 0x0000, 0x0000, 0x0000, 0x7ffe, 0x799e, 0x799e, 0x799e,
                0x799e, 0x799e, 0x799e, 0x7ffe, 0x0000, 0x0000, 0x0000, 0x0000),
        GUN(0x386788, 0xc8edff,
                0x0180, 0x0180, 0x03c0, 0x03c0, 0x03c0, 0x03c0, 0x07e0, 0x07e0,
                0x07e0, 0x07e0, 0x07e0, 0x07e0, 0x07e0, 0x03c0, 0x07e0, 0x07e0),
        CIWS(0x20678a, 0xb4eeff, 0x11,0x22,0x44,0x38,0x7c,0xfe,0x38,0xff),
        ROCKET(0x275986, 0xffdea6,
                0x0180, 0x0180, 0x03c0, 0x03c0, 0x03c0, 0x03c0, 0x07e0, 0x0ff0,
                0x1ff8, 0x33cc, 0x03c0, 0x03c0, 0x07e0, 0x0ff0, 0x1ff8, 0x03c0),
        FIRE(0xb54720, 0xffcb75, 0x10,0x18,0x1c,0x5e,0x7e,0xf7,0x66,0x24),
        CRIT(0xa36913, 0xffdf73, 0x10,0x54,0x38,0xfe,0x38,0x54,0x10,0),
        // 双烟囱轮船从中部断开，艏艉上翘。中间留两列空白，避免小尺寸下连成一整条船。
        SUNK(0x9d2434, 0xffcf7e,
                0x0000, 0x0000, 0x0660, 0x0660, 0x0c30, 0x7c3e, 0x566a, 0x7e7e,
                0x9a59, 0xe667, 0xf81f, 0x7e7e, 0x3c3c, 0x0e70, 0x0240, 0x0000),
        DOWNED(0x9d2434, 0xffcf7e, 0x3c,0x18,0x18,0x7e,0xff,0x18,0x18,0),
        KILL(0x9d2434, 0xffcf7e, 0x3c,0x7e,0xff,0x99,0xff,0x7e,0x24,0x3c);

        final int color, stripe;
        final int[] pixels;

        Medal(int color, int stripe, int... pixels) {
            this.color = color;
            this.stripe = stripe;
            this.pixels = pixels;
        }

        static Medal weapon(BattleReportPayload.Weapon weapon) {
            return switch (weapon) {
                // 旧服务端可能仍发送 RAILGUN，保留原协议枚举位置。
                case SHELL, RAILGUN -> SHELL;
                case OVERPEN -> OVERPEN;
                case TORPEDO -> TORPEDO;
                case BOMB -> BOMB;
                case MISSILE -> MISSILE;
                case DEPTH_CHARGE -> DEPTH;
                case GUN -> GUN;
                case SPEAR -> null;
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
        Fill fill = gui::fill;
        // 勋带图案由大量短横线组成，合并提交，避免逐像素刷新缓冲。
        gui.drawManaged(() -> {
            for (int i = 0; i < rows.size(); i++) {
                BattleReportFeed.Row row = rows.get(i);
                drawRow(fill, row.report().weapon(), row.report().flags(), right, top + i * (HEIGHT + GAP), row.alpha(now));
            }
        });
    }

    @FunctionalInterface
    interface Fill {
        void rect(int x1, int y1, int x2, int y2, int color);
    }

    // 绘制层只接收武器与战果标记。目标、伤害和发数仍由原有结算及合并逻辑维护。
    static void drawRow(Fill fill, BattleReportPayload.Weapon weapon, int flags, int right, int y, int alpha) {
        Medal primary = Medal.weapon(weapon);
        if (primary == null) return;
        int x = right - WIDTH;
        if ((flags & BattleReportPayload.FINISH) != 0) {
            Medal finish = (flags & BattleReportPayload.DOWNED) != 0 ? Medal.DOWNED
                    : (flags & BattleReportPayload.SUNK) != 0 ? Medal.SUNK : Medal.KILL;
            drawBand(fill, finish, x, y, alpha);
            x -= WIDTH + GAP;
        }
        if ((flags & BattleReportPayload.FIRE) != 0) {
            drawBand(fill, Medal.FIRE, x, y, alpha);
            x -= WIDTH + GAP;
        }
        if ((flags & BattleReportPayload.CRITICAL) != 0) {
            drawBand(fill, Medal.CRIT, x, y, alpha);
            x -= WIDTH + GAP;
        }
        drawBand(fill, primary, x, y, alpha);
    }

    private static void drawBand(Fill fill, Medal medal, int x, int y, int alpha) {
        int a = alpha << 24;
        int edge = a | medal.stripe;
        int right = x + WIDTH;
        int bottom = y + HEIGHT;
        fill.rect(x, y, right, bottom, a | medal.color);
        fill.rect(x + 2, y, x + 4, bottom, edge);
        fill.rect(x + 5, y, x + 6, bottom, edge);
        fill.rect(right - 4, y, right - 2, bottom, edge);
        fill.rect(right - 6, y, right - 5, bottom, edge);
        fill.rect(x, y, right, y + 1, alpha / 3 << 24 | 0xffffff);
        fill.rect(x, bottom - 2, right, bottom, alpha / 3 << 24);
        int left = x + (WIDTH - 16) / 2;
        int size = medal.pixels.length;
        int scale = 16 / size;
        for (int v = 0; v < size; v++) {
            int row = medal.pixels[v];
            int top = y + 2 + v * scale;
            for (int u = 0; u < size; u++) {
                if ((row & (1 << (size - 1 - u))) == 0) continue;
                int start = u;
                while (u + 1 < size && (row & (1 << (size - 2 - u))) != 0) u++;
                int x1 = left + start * scale;
                int x2 = left + (u + 1) * scale;
                fill.rect(x1, top + 1, x2, top + scale + 1, a | 0x152537);
                fill.rect(x1, top, x2, top + scale, a | 0xfff4d6);
            }
        }
    }
}
