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
