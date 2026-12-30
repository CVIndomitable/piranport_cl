package com.piranport.client;

import net.createmod.ponder.api.element.PonderOverlayElement;
import net.createmod.ponder.api.scene.PonderStoryBoard;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.TextWindowElement;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/** Shared caption card for Ponder lessons, with each scene's own item and keyframe text. */
final class TutorialCardOverlay extends PonderElementBase implements PonderOverlayElement {
    private static final int WIDTH = 304;
    private static final int HEIGHT = 166;
    private static final int CARD_LEFT = 184;
    private static final Set<String> FULL_CANVAS_TUTORIALS = Set.of(
            "asw_defense_detect_and_attack",
            "submarine_core",
            "debug_terminal",
            "enhancement_slot_install_enhancement",
            "enhancement_slot_remove_enhancement",
            "enhancement_slot_fuel_drop",
            "first_voyage_fuel_and_transform",
            "torpedo_choices_guidance_choices",
            "rigging_appearance"
    );

    private static boolean fullCanvas(String id) {
        return id.startsWith("weapon_lesson_") || id.startsWith("equipment_lesson_")
                || FULL_CANVAS_TUTORIALS.contains(id);
    }

    private final String rewardStage;

    private TutorialCardOverlay(String rewardStage) {
        this.rewardStage = rewardStage;
    }

    static PonderStoryBoard wrap(PonderStoryBoard story) {
        return wrap(story, "");
    }

    static PonderStoryBoard wrap(PonderStoryBoard story, String rewardStage) {
        return (builder, util) -> {
            TutorialCardOverlay card = new TutorialCardOverlay(rewardStage);
            // This instruction is queued before the scene's own instructions so it is
            // re-added whenever Ponder resets or seeks back to the start.
            builder.addInstruction(scene -> {
                if (!fullCanvas(scene.getId().getPath())) {
                    scene.addElement(card);
                    card.setVisible(true);
                }
            });
            story.program(builder, util);
        };
    }

    @Override
    public void render(PonderScene scene, PonderUI ui, GuiGraphics g, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || fullCanvas(scene.getId().getPath())) return;
        if (scene.getKeyframeCount() == 0) return;
        // The custom card carries the same localized keyframe copy. Hide Ponder's
        // floating speech balloon so it cannot cover the scene or overlap this card.
        scene.forEachVisible(TextWindowElement.class, text -> text.setVisible(false));

        int stepCount = Math.max(1, scene.getKeyframeCount());
        int step = 0;
        for (int i = 0; i < scene.getKeyframeCount(); i++) {
            if (scene.getCurrentTime() < scene.getKeyframeTime(i)) break;
            step = i;
        }
        String body = scene.getString("text_" + (step + 1));
        if (body == null || body.isBlank()) return;
        if (!rewardStage.isEmpty()) {
            body = Component.translatable("piranportr.ponder.reward_stage", rewardStage).getString() + " " + body;
        }

        float scale = Math.min(1.65f, Math.min((ui.width - 82f) / WIDTH, (ui.height - 108f) / HEIGHT));
        if (scale <= 0) return;
        g.pose().pushPose();
        g.pose().translate((ui.width - WIDTH * scale) / 2 + 15,
                (ui.height - HEIGHT * scale) / 2, 180);
        g.pose().scale(scale, scale, 1);

        // Opaque card replaces Ponder's default speech box while leaving the animated
        // scene, controls and item interactions visible on the left.
        g.fill(CARD_LEFT, 10, WIDTH, 156, 0xff101922);
        g.fill(CARD_LEFT + 1, 11, WIDTH - 1, 155, 0xee111b27);
        g.fill(CARD_LEFT + 1, 11, WIDTH - 1, 12, 0xff526575);
        g.fill(CARD_LEFT + 1, 154, WIDTH - 1, 155, 0xff526575);

        int progressWidth = WIDTH - CARD_LEFT - 16;
        int segmentWidth = progressWidth / stepCount;
        for (int i = 0; i < stepCount; i++) {
            int x0 = CARD_LEFT + 6 + segmentWidth * i;
            int x1 = i == stepCount - 1 ? WIDTH - 6 : CARD_LEFT + 6 + segmentWidth * (i + 1) - 2;
            int color = i == step ? 0xffffd16a : i < step ? 0xffb0c5d4 : 0xff516476;
            g.fill(x0, 19, Math.max(x0 + 1, x1), 22, color);
        }

        ItemStack icon = ui.getSubject();
        if (icon != null && !icon.isEmpty()) PonderActions.icon(g, CARD_LEFT + 6, 29, icon);
        Component title = Component.literal(scene.getTitle());
        g.drawWordWrap(minecraft.font, title, CARD_LEFT + 27, 31, WIDTH - CARD_LEFT - 38, 0xffffd78a);
        var lines = minecraft.font.split(Component.literal(body), WIDTH - CARD_LEFT - 14);
        int keyframeTime = scene.getKeyframeTime(Math.min(step, scene.getKeyframeCount() - 1));
        float reveal = Mth.clamp((scene.getCurrentTime() + partialTick - keyframeTime) / 12f, 0, 1);
        int visibleLines = Math.max(1, Mth.ceil(lines.size() * reveal));
        int textColor = Mth.floor(reveal * 255) << 24 | 0x00f0f6fc;
        for (int i = 0; i < Math.min(visibleLines, lines.size()); i++) {
            g.drawString(minecraft.font, lines.get(i), CARD_LEFT + 6,
                    60 + i * minecraft.font.lineHeight, textColor, false);
        }

        // Keep a subtle live cue when the scene is between keyframes.
        if (stepCount > 1) {
            float phase = (scene.getCurrentTime() + partialTick) / 8f;
            int dotX = CARD_LEFT + 7 + Mth.floor(Mth.frac(phase) * 3);
            g.fill(dotX, 145, dotX + 2, 147, 0xff7f9db0);
        }
        g.pose().popPose();
    }
}
