package com.piranport.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 仅更新思索中的展示角色。同步前后帧，暂停、跳转时也不会从初始朝向插值。 */
final class TutorialActors {
    private TutorialActors() {}

    static void deck(GuiGraphics g) {
        g.fill(0, 0, 176, 166, 0xff142535);
        g.fillGradient(1, 1, 175, 96, 0xff5898bd, 0xffdcf4f4);
        g.fillGradient(1, 96, 175, 118, 0xff488da9, 0xff28657e);
        for (int i = 0; i < 18; i++) {
            int x = 2 + i * 47 % 161, y = 97 + i * 23 % 19;
            g.fill(x, y, x + 4 + i % 7, y + 1, 0x70dffcff);
        }
        g.fill(1, 118, 175, 165, 0xff815636);
        for (int y = 119; y < 165; y += 8) {
            g.fill(1, y, 175, Math.min(y + 7, 165), 0xffad8050);
            g.fill(1, y, 175, y + 1, 0xffcc9f65);
            for (int x = 9 + y * 4 % 58; x < 175; x += 58) g.fill(x, y, x + 1, Math.min(y + 7, 165), 0xff815636);
        }
    }

    static void draw(GuiGraphics g, LivingEntity actor, float x, float y, int scale, float yaw, float time) {
        actor.tickCount = (int) time;
        face(actor, yaw);
        g.flush();
        InventoryScreen.renderEntityInInventory(g, x, y, scale, new Vector3f(0, actor.getBbHeight() / 2, 0),
                new Quaternionf().rotationZ(Mth.PI).rotateX(.10f), null, actor);
    }

    static void face(LivingEntity actor, float yaw) {
        actor.setYRot(yaw);
        actor.yRotO = yaw;
        actor.yBodyRotO = actor.yBodyRot = yaw;
        actor.yHeadRotO = actor.yHeadRot = yaw;
    }
}
