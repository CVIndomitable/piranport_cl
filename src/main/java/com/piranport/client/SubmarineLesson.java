package com.piranport.client;

import com.piranport.component.FuelData;
import com.piranport.item.ShipType;
import com.piranport.registry.ModDataComponents;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** 海面剖面演示。深度和鱼雷轨迹都从当前帧计算，不改变玩家或世界状态。 */
final class SubmarineLesson extends TutorialOverlay {
    private static final int SURFACE = 43;
    private static final int DEPTH = 119;
    private final ItemStack core = PonderActions.stack("submarine_ship_core");
    private final ItemStack fuel = PonderActions.stack("fuel");
    private final ItemStack loaded = TorpedoExample.standard().loaded();
    private final ItemStack empty = new ItemStack(loaded.getItem());
    private final ItemStack torpedo = PonderActions.stack("torpedo_533mm");
    private RiggingPreviewPlayer ready, spent;

    private SubmarineLesson() {
        super("submarine_core", 130, 105, 110, 125, 145, 115);
        int capacity = ShipType.SUBMARINE.effectiveFuelCapacity();
        core.set(ModDataComponents.SHIP_CORE_FUEL.get(), new FuelData(capacity, capacity));
    }

    static void story(SceneBuilder scene, SceneBuildingUtil util) {
        new SubmarineLesson().play(scene, "Submarine Core: Diving and Torpedo Attacks");
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        var mc = Minecraft.getInstance();
        if (ready == null || ready.level() != mc.level) {
            ready = new RiggingPreviewPlayer(mc.level);
            spent = new RiggingPreviewPlayer(mc.level);
            ready.dress(core, new ItemStack[]{loaded});
            spent.dress(core, new ItemStack[]{empty});
        }
        AswTutorialOverlay.sea(g, time);
        float depth = switch (step) {
            case 0 -> 0;
            case 1 -> ease(t, 10, 90);
            case 5 -> 1 - ease(t, 10, 90);
            default -> 1;
        };
        int y = Math.round(Mth.lerp(depth, SURFACE, DEPTH));
        int x = 32 + Math.round(30 * (step < 2 ? 0 : step == 2 ? ease(t, 10, 93) : 1));
        if (step == 2) {
            for (int i = 6; i < 170; i += 8) g.fill(i, DEPTH, i + 4, DEPTH + 1, 0xff9ffdeb);
        }
        if (step == 1 || step == 5) {
            g.fill(12, SURFACE, 14, DEPTH + 1, 0x907ccde5);
            g.fill(8, y - 1, 18, y + 2, 0xffffd06e);
        }
        boolean fired = step == 4 && t >= 25 || step == 5;
        AswTutorialOverlay.actor(g, fired ? spent : ready, x, y, 22, 117, time);
        if (step == 0) {
            PonderActions.slot(g, 114, 104, core, 0xff7dedc1);
            if (t < 65) PonderActions.drag(g, fuel, 47, 104, 114, 104, ease(t, 5, 50));
            else g.drawCenteredString(mc.font, Component.translatable("piranportr.ponder.submarine_core.ready"), 88, 137, 0xffdaf8ff);
        } else if (step == 3) {
            String[] effects = {"water_breathing", "night_vision", "invisibility"};
            for (int i = 0; i < effects.length && t >= 15 * i; i++) {
                g.drawCenteredString(mc.font, Component.translatable("effect.minecraft." + effects[i]),
                        88, 12 + 15 * i, 0xffffffff);
            }
        } else if (step == 4) {
            int target = 158 - Math.round(15 * ease(t, 0, 111));
            g.fill(target - 12, 58, target + 13, 65, 0xff24344c);
            g.fill(target - 5, 51, target + 5, 58, 0xffd5e1e8);
            g.fill(target - 10, 65, target + 11, 68, 0xffc9514a);
            float u = ease(t, 25, 112);
            for (int i = 0; i <= 28 * u; i++) {
                float p = i / 28f;
                int tx = 77 + Math.round(65 * p);
                int ty = torpedoY(p);
                g.fill(tx, ty, tx + 2, ty + 1, 0xffacf3fa);
            }
            if (fired && t < 112) PonderActions.icon(g, 69 + Math.round(65 * u), torpedoY(u) - 8, torpedo);
            if (t >= 112 && t < 129) g.renderOutline(target - 13, 54, 27, 23, 0xffffc85a);
        }
        Component key = switch (step) {
            case 1 -> mc.options.keyShift.getTranslatedKeyMessage();
            case 4 -> mc.options.keyUse.getTranslatedKeyMessage();
            case 5 -> mc.options.keyJump.getTranslatedKeyMessage();
            default -> null;
        };
        caption(g, step, step == 4 ? loaded : core, key,
                step == 4 ? t >= 22 && t < 33 : t >= 10 && t < 90);
    }

    private static int torpedoY(float u) {
        return Math.round(Mth.lerp(ease(u, 0, .62f), 113, 69));
    }
}
