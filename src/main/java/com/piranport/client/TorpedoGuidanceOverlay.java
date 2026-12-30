package com.piranport.client;

import com.piranport.registry.ModEntityTypes;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A shipgirl demonstrates the distinct paths and limits of the four torpedo types. */
final class TorpedoGuidanceOverlay extends TutorialOverlay {
    private static final int WATER = 65;
    private static final int TARGET_X = 139;
    private static final int TARGET_Y = 111;
    private static final String[] TORPEDO_IDS = {
            "torpedo_533mm", "magnetic_torpedo_533mm", "acoustic_torpedo_533mm", "wire_guided_torpedo_533mm"
    };
    private static final PlayerSkin SKIN = new PlayerSkin(ResourceLocation.fromNamespaceAndPath("piranportr",
            "textures/entity/follower/normal/skin_8.png"), null, null, null, PlayerSkin.Model.SLIM, false);

    private final ItemStack[] torpedoes = new ItemStack[TORPEDO_IDS.length];
    private final ItemStack launcher;
    private RiggingPreviewPlayer sailor;
    private com.piranport.npc.deepocean.DeepOceanDestroyerEntity target;

    private final int focus;

    private TorpedoGuidanceOverlay(int focus, TorpedoExample pair) {
        super(focus < 0 ? "torpedo_choices_guidance_choices" : "weapon_lesson_" + TORPEDO_IDS[focus],
                focus < 0 ? new int[]{100, 100, 110, 110, 100} : new int[]{130});
        this.focus = focus;
        for (int i = 0; i < TORPEDO_IDS.length; i++) torpedoes[i] = PonderActions.stack(TORPEDO_IDS[i]);
        if (focus >= 0) torpedoes[focus] = new ItemStack(pair.ammo());
        launcher = pair.loaded();
    }

    static void story(SceneBuilder scene, SceneBuildingUtil util) {
        new TorpedoGuidanceOverlay(-1, TorpedoExample.standard()).play(scene, "Straight Running and Guidance");
    }

    static void focused(SceneBuilder scene, int focus, TorpedoExample pair) {
        new TorpedoGuidanceOverlay(focus, pair).play(scene, new ItemStack(pair.ammo()).getHoverName().getString());
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        if (focus >= 0) step = focus;
        var mc = Minecraft.getInstance();
        if (sailor == null || sailor.level() != mc.level) {
            sailor = new RiggingPreviewPlayer(mc.level, SKIN);
            sailor.dress(PonderActions.stack("small_ship_core"), new ItemStack[]{launcher});
            target = new com.piranport.npc.deepocean.DeepOceanDestroyerEntity(
                    ModEntityTypes.DEEP_OCEAN_DESTROYER.get(), mc.level);
        }

        sea(g, time);
        int targetX = TARGET_X + (step == 0 ? Math.round(8 * Mth.sin(t * .055f)) : 0);
        target.setPos(targetX / 16.0, 0, TARGET_Y / 16.0);
        target.tickCount = (int) time;
        target.yBodyRotO = target.yBodyRot = target.yHeadRotO = target.yHeadRot = 220;
        target.setYRot(220);
        float roll = 4 * Mth.sin(t * .07f);
        sailor.tickCount = (int) time;
        sailor.yBodyRotO = sailor.yBodyRot = sailor.yHeadRotO = sailor.yHeadRot = 116 + roll;
        sailor.setYRot(116 + roll);
        actor(g, sailor, 25, 57, 23, time);
        actor(g, target, targetX, 112 + 2 * Mth.sin(time * .08f), 18, time);

        int launchX = 47;
        float progress = smooth(t, 16, 74);
        if (step < 4) {
            drawTargetMarker(g, targetX, TARGET_Y, time);
            if (step == 0) {
                int x = Math.round(Mth.lerp(progress, launchX, targetX - 12));
                int y = 102;
                drawLine(g, launchX + 4, y, x, y, 0x809de9f8);
                PonderActions.icon(g, x - 8, y - 8, torpedoes[0]);
                drawLead(g, targetX - 21, TARGET_Y, time);
            } else if (step == 1) {
                int x = Math.round(Mth.lerp(progress, launchX, targetX - 9));
                int y = 104;
                drawLine(g, launchX + 4, y, x - 3, y, 0x809de9f8);
                PonderActions.icon(g, x - 8, y - 8, torpedoes[1]);
                if (t > 61) burst(g, targetX - 8, TARGET_Y, t - 61, true);
            } else if (step == 2) {
                float p = progress;
                int x = Math.round((1 - p) * (1 - p) * launchX + 2 * (1 - p) * p * 91 + p * p * (targetX - 12));
                int y = Math.round((1 - p) * (1 - p) * 102 + 2 * (1 - p) * p * 75 + p * p * TARGET_Y);
                drawPath(g, launchX, 102, 91, 75, targetX - 12, TARGET_Y, p, 0x809de9f8);
                PonderActions.icon(g, x - 8, y - 8, torpedoes[2]);
                if (p > .82f) burst(g, targetX - 12, TARGET_Y, (p - .82f) * 75, false);
            } else {
                float p = progress;
                int x = Math.round(Mth.lerp(p, launchX, targetX - 12));
                int y = Math.round(102 - 22 * Mth.sin(p * Mth.PI));
                drawLine(g, 31, 57, x, y, t < 69 ? 0x707ed0ad : 0x307ed0ad);
                drawPath(g, launchX, 102, targetX - 12, 102, targetX - 12, 102, p, 0x809de9f8);
                PonderActions.icon(g, x - 8, y - 8, torpedoes[3]);
                if (t >= 69) {
                    g.fill(x - 8, y - 14, x + 8, y - 12, 0xffffd16a);
                    g.fill(x + 9, y - 15, x + 12, y - 11, 0xffffd16a);
                    g.drawString(mc.font, "LINK LOST", 83, 83, 0xffffd16a, true);
                }
            }
        } else {
            PonderActions.slot(g, 13, 136, launcher, 0xffd0aa42);
            for (int i = 0; i < torpedoes.length; i++) {
                int x = 42 + i * 33;
                PonderActions.slot(g, x, 136, torpedoes[i], i == 0 ? 0xffffd16a : 0);
            }
            drawLine(g, 49, 126, 151, 126, 0xff70b9c7);
            g.drawCenteredString(mc.font, "533 mm", 98, 118, 0xffd9eff2);
        }

        ItemStack subject = step < 4 ? torpedoes[step] : launcher;
        caption(g, focus < 0 ? step : 0, subject, null, false,
                launcher.isEmpty() ? "piranportr.ponder.weapon_lesson_tubes.unavailable"
                        : "piranportr.ponder.torpedo_choices_guidance_choices.text_" + (step + 1));
    }

    private static void sea(GuiGraphics g, float time) {
        g.fill(0, 0, 176, 166, 0xff0f1f30);
        g.fillGradient(1, 1, 175, WATER, 0xff5196cb, 0xffe2f5ee);
        g.fillGradient(1, WATER, 175, 165, 0xff1889a2, 0xff092342);
        g.fill(1, WATER - 1, 175, WATER + 1, 0xffbaf6fd);
        for (int i = 0; i < 18; i++) {
            int x = 4 + (i * 47 + (int) (time * .35f)) % 164;
            int y = WATER + (i * 29) % 15;
            g.fill(x, y, x + 5 + i % 7, y + 1, 0x809de9f8);
        }
    }

    private static void actor(GuiGraphics g, LivingEntity actor, float x, float y, int scale, float time) {
        actor.tickCount = (int) time;
        g.flush();
        InventoryScreen.renderEntityInInventory(g, x, y, scale,
                new Vector3f(0, actor.getBbHeight() / 2, 0),
                new Quaternionf().rotationZ(Mth.PI).rotateX(.1f), null, actor);
    }

    private static void drawTargetMarker(GuiGraphics g, int x, int y, float time) {
        int pulse = 7 + Math.round(2 * Mth.sin(time * .12f));
        g.fill(x - pulse, y - 1, x + pulse, y + 1, 0xffffdf72);
        g.fill(x - 1, y - pulse, x + 1, y + pulse, 0xffffdf72);
        g.fill(x - 2, y - 2, x + 2, y + 2, 0xffff684b);
    }

    private static void drawLead(GuiGraphics g, int x, int y, float time) {
        for (int i = 0; i < 4; i++) {
            int p = (int) ((time / 4 + i * 5) % 20);
            g.fill(x + p - 1, y - 1, x + p + 1, y + 2, 0xffffd16a);
        }
    }

    private static void drawPath(GuiGraphics g, int x0, int y0, int x1, int y1,
                                 int x2, int y2, float progress, int color) {
        for (int i = 0; i < 16; i++) {
            float p = i / 15f;
            if (p > progress) break;
            int x = Math.round((1 - p) * (1 - p) * x0 + 2 * (1 - p) * p * x1 + p * p * x2);
            int y = Math.round((1 - p) * (1 - p) * y0 + 2 * (1 - p) * p * y1 + p * p * y2);
            g.fill(x, y, x + 2, y + 2, color);
        }
    }

    private static void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            float p = steps == 0 ? 0 : (float) i / steps;
            int x = Math.round(Mth.lerp(p, x0, x1));
            int y = Math.round(Mth.lerp(p, y0, y1));
            g.fill(x, y, x + 2, y + 2, color);
        }
    }

    private static void burst(GuiGraphics g, int x, int y, float age, boolean magnetic) {
        float p = Mth.clamp(age / (magnetic ? 18 : 28), 0, 1);
        int radius = Math.round((magnetic ? 17 : 27) * p);
        for (int i = 0; i < 16; i++) {
            float angle = i * Mth.TWO_PI / 16;
            int px = x + Math.round(Mth.cos(angle) * radius);
            int py = y + Math.round(Mth.sin(angle) * radius);
            int color = i % 3 == 0 ? 0xffff9854 : 0xffffe58b;
            g.fill(px - 2, py - 2, px + 2, py + 2, color);
        }
        g.fill(x - radius, y - 1, x + radius, y + 1, 0xffd8faff);
        g.fill(x - 1, y - radius, x + 1, y + radius, 0xffd8faff);
    }

    private static float smooth(float value, float start, float end) {
        float p = Mth.clamp((value - start) / (end - start), 0, 1);
        return p * p * (3 - 2 * p);
    }
}
