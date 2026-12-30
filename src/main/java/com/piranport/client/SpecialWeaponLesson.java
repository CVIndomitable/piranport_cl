package com.piranport.client;

import com.mojang.math.Axis;
import com.piranport.entity.FloatingTargetEntity;
import com.piranport.item.ShoukakuScytheItem;
import com.piranport.registry.ModEntityTypes;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 特殊武器在未变身时也能使用。全部动作取自思索时间，回放时不触发真实使用、伤害和冷却。 */
final class SpecialWeaponLesson extends TutorialOverlay {
    private final WeaponTopic topic;
    private final ItemStack weapon;
    private final ItemStack arrow = new ItemStack(Items.ARROW);
    private final ItemStack stone = new ItemStack(Items.STONE);
    private final ItemStack leaves = new ItemStack(Items.OAK_LEAVES);
    private RiggingPreviewPlayer player, ally;
    private FloatingTargetEntity target;

    SpecialWeaponLesson(WeaponTopic topic, Item item) {
        super(topic.sceneId(), 100, 100);
        this.topic = topic;
        weapon = new ItemStack(item);
    }

    void start(SceneBuilder scene) {
        play(scene, Component.translatable("piranportr.ponder." + topic.sceneId() + ".header").getString());
    }

    @Override
    void draw(GuiGraphics g, int step, float t, float time) {
        var mc = Minecraft.getInstance();
        if (player == null || player.level() != mc.level) {
            player = new RiggingPreviewPlayer(mc.level);
            player.swingingArm = InteractionHand.MAIN_HAND;
            if (topic == WeaponTopic.HARP) ally = new RiggingPreviewPlayer(mc.level);
            if (topic != WeaponTopic.HEADBAND) player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
            // 预览角色不跑世界 tick，手动应用主手攻速，令攻击指示条跟随所选武器。
            if (topic == WeaponTopic.MELEE || topic == WeaponTopic.AXE) {
                weapon.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                    if (attribute.equals(Attributes.ATTACK_SPEED)) {
                        player.getAttribute(attribute).addTransientModifier(modifier);
                    }
                });
            }
            if (topic == WeaponTopic.MELEE || topic == WeaponTopic.AXE || topic == WeaponTopic.RAIL) {
                target = new FloatingTargetEntity(ModEntityTypes.FLOATING_TARGET.get(), mc.level);
            }
        }
        TutorialActors.deck(g);
        boolean pressed = switch (topic) {
            case SHIELD, UMBRELLA -> guard(g, step, t, time);
            case MELEE, AXE -> strike(g, step, t, time);
            case RAIL -> fire(g, step, t, time);
            case SPEAR -> throwSpear(g, step, t, time);
            case HARP -> playHarp(g, step, t, time);
            case HEADBAND -> equip(g, step, t, time);
            default -> throw new IllegalStateException(topic.name());
        };
        Component action = switch (topic) {
            case MELEE, AXE -> mc.options.keyAttack.getTranslatedKeyMessage();
            case HEADBAND -> Component.translatable("key.mouse.left");
            default -> mc.options.keyUse.getTranslatedKeyMessage();
        };
        if (step == 1 && weapon.getItem() instanceof ShoukakuScytheItem) {
            caption(g, step, weapon, action, pressed, "piranportr.ponder.weapon_lesson_melee.scythe");
        } else {
            caption(g, step, weapon, action, pressed);
        }
    }

    private void actor(GuiGraphics g, float x, int size, float yaw, float time) {
        int center = Math.round(x);
        g.fill(center - 15, 129, center + 15, 134, 0x55261e23);
        TutorialActors.draw(g, player, x, 131 - size * .9f, size, yaw, time);
    }

    private boolean guard(GuiGraphics g, int step, float t, float time) {
        boolean umbrella = topic == WeaponTopic.UMBRELLA;
        boolean raised = step == 1 || t >= 20;
        // 第二次来袭换到另一侧。舰盾要转身迎敌，伞则继续拦截来自头顶的攻击。
        int side = step == 0 ? -1 : 1;
        float turn = step == 0 ? ease(t, 5, 24) : 1 - 2 * ease(t, 10, 38);
        player.previewBlocking(raised);
        player.setXRot(umbrella && raised ? -8 : 0);
        player.xRotO = player.getXRot();
        actor(g, 88, umbrella ? 39 : 46, umbrella ? 221 : 180 + 42 * turn, time);
        if (umbrella && raised) {
            // 实际手持模型仍用游戏的格挡姿态，弧光只标明头顶的拦截位置。
            for (int i = -34; i <= 34; i++) {
                int y = 44 + i * i / 96;
                g.fill(88 + i, y, 89 + i, y + 2, 0xd0c3fff2);
            }
        }
        if (t >= 24 && t < 82) {
            float flight = Mth.clamp((t - 24) / 38, 0, 1);
            float bounce = Mth.clamp((t - 62) / 20, 0, 1);
            int x = umbrella ? 88 + side * 12 : 88 + side * 18;
            int y = umbrella ? 46 : 76;
            float dx = umbrella ? side * 13 : side * 44;
            float dy = umbrella ? -26 : -5;
            float angle = umbrella ? 135 + side * 20 : side < 0 ? 45 : 225;
            projectile(g, arrow, x + dx * (1 - flight) + side * ((umbrella ? 3 : 9) + 34 * bounce),
                    y + dy * (1 - flight) + (umbrella ? -9 : 0) + 38 * bounce * bounce - 16 * bounce,
                    angle + side * 160 * bounce);
            spark(g, x, y, t - 62);
        }
        return raised;
    }

    private boolean strike(GuiGraphics g, int step, float t, float time) {
        boolean sweep = topic == WeaponTopic.MELEE;
        // 放慢攻击指示条，保留两把剑的攻速差异。先靠近、站稳，再出手。
        float recovery = 2 * player.getCurrentItemAttackStrengthDelay();
        float attack = t - (step == 0 ? 45 : 18);
        if (step == 1 && attack >= recovery + 8) attack -= recovery + 8;
        float swing = Mth.clamp(attack / 15, 0, 1);
        float close = step == 0 ? ease(t, 6, 33) : 1;
        player.attackAnim = player.oAttackAnim = swing == 1 ? 0 : swing;
        actor(g, 41 + 39 * close + 6 * Mth.sin(swing * Mth.PI), 39, 166 - 37 * close, time);
        dummy(g, 125, attack - 9, time);
        if (sweep && attack >= 8 && attack < 19) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 145);
            float p = (attack - 8) / 11;
            for (int i = 0; i < 39; i++) {
                float a = i / 19f - 1;
                int y = 98 - Math.round(9 * (1 - a * a) + 6 * p);
                g.fill(98 + i, y, 99 + i, y + 1 + Math.round(4 * (1 - p) * (1 - a * a)), 0xfff5ffff);
            }
            g.pose().popPose();
        }
        if (step == 1) meter(g, attack, recovery);
        return attack >= 0 && attack < 8;
    }

    private void dummy(GuiGraphics g, int x, float impact, float time) {
        target.hurtTime = impact >= 0 && impact < 9 ? 8 : 0;
        TutorialActors.draw(g, target, x + (target.hurtTime > 0 ? 3 : 0), 99, 32, 192, time);
        spark(g, x - 11, 96, impact);
    }

    private boolean fire(GuiGraphics g, int step, float t, float time) {
        float age = t - (step == 0 ? 34 : 18);
        if (step == 1 && age >= 45) age -= 45;
        float recoil = age < 0 ? 0 : 1 - ease(age, 0, 9);
        actor(g, 44 - 3 * recoil, 42, 136, time);
        dummy(g, 144, age - 8, time);
        if (age >= 0 && age < 9) {
            int x = 55 + Math.round(age * 9);
            g.fill(Math.max(49, x - 36), 98, x + 3, 101, 0xff72e1fc);
            g.fill(Math.max(50, x - 15), 99, x + 5, 100, 0xffffffff);
        }
        if (step == 1) meter(g, age, 30);
        return age >= 0 && age < 8;
    }

    private static void meter(GuiGraphics g, float age, float duration) {
        float fraction = age < 0 ? 1 : Math.min(1, age / duration);
        g.fill(49, 143, 127, 151, 0xff1b2834);
        g.fill(51, 145, 51 + Math.round(fraction * 74), 149, fraction < 1 ? 0xffffce63 : 0xff84efbb);
    }

    private boolean throwSpear(GuiGraphics g, int step, float t, float time) {
        float age = t - 24;
        boolean flying = age >= 0 && age < 60;
        player.setItemInHand(InteractionHand.MAIN_HAND, flying ? ItemStack.EMPTY : weapon);
        player.attackAnim = player.oAttackAnim = age >= -6 && age < 9 ? (age + 6) / 15 : 0;
        actor(g, 42, 41, 143, time);
        if (step == 1) {
            for (int y = 81; y < 122; y += 13) PonderActions.icon(g, 139, y, stone);
            if (age < 12) PonderActions.icon(g, 91, 81, leaves);
            spark(g, 99, 87, age - 12);
            spark(g, 140, 88, age - 24);
        }
        if (flying) {
            float p = age < 24 ? age / 24 : (60 - age) / 36;
            projectile(g, weapon, 51 + 85 * p, 89 - 5 * Mth.sin(p * Mth.PI), age < 24 ? 135 : -45);
        }
        PonderActions.slot(g, 80, 140, player.getMainHandItem(), 0xffffce63);
        return age >= -3 && age < 6;
    }

    private boolean playHarp(GuiGraphics g, int step, float t, float time) {
        float age = t - 22;
        if (step == 1 && age >= 42) age -= 42;
        int x = step == 0 ? 88 : 53;
        if (age >= 0 && age < UnicornHarpPerformance.DURATION) {
            UnicornHarpPerformance.preview(player, Math.round(time - age), () -> actor(g, x, 43, 178, time));
        } else {
            actor(g, x, 43, 178, time);
        }
        if (step == 1) {
            TutorialActors.draw(g, ally, 132, 98, 36, 200, time);
        }
        for (int i = 0; i < 3; i++) {
            float note = age - 4 * (i + 1);
            if (note < 0 || note > 31) continue;
            int nx = x + 18 + i * 7, ny = 85 - Math.round(1.7f * note);
            g.fill(nx, ny, nx + 5, ny + 4, 0xff953473);
            g.fill(nx + 4, ny - 6, nx + 5, ny, 0xff953473);
            g.fill(nx + 5, ny - 6, nx + 8, ny - 4, 0xff953473);
        }
        if (age >= 0) {
            effect(g, MobEffects.REGENERATION, x, 32);
            if (step == 1) effect(g, MobEffects.REGENERATION, 132, 46);
        }
        return age >= 0 && age < 9;
    }

    private static void effect(GuiGraphics g, Holder<MobEffect> effect, int x, int y) {
        g.fill(x - 11, y - 11, x + 11, y + 11, 0xcc152536);
        g.blit(x - 9, y - 9, 0, 18, 18, Minecraft.getInstance().getMobEffectTextures().get(effect));
    }

    private boolean equip(GuiGraphics g, int step, float t, float time) {
        // 只演示背包的头盔格。摘下后等待最后一段隐身效果自然结束。
        float p = ease(t, 18, 54);
        boolean on = step == 0 ? t >= 54 : t < 18;
        boolean hidden = step == 0 ? on : t < 43;
        g.pose().pushPose();
        g.pose().translate(33, 9, 0);
        g.pose().scale(1.4f, 1.4f, 1);
        g.fill(0, 0, 79, 106, 0xffc6c6c6);
        g.blit(InventoryScreen.INVENTORY_LOCATION, 0, 0, 0, 0, 76, 80);
        if (hidden) effect(g, MobEffects.INVISIBILITY, 51, 43);
        else TutorialActors.draw(g, player, 51, 44, 30, 170, time);
        var mc = Minecraft.getInstance();
        for (int i = 0; i < 4; i++) {
            var slot = player.inventoryMenu.slots.get(5 + i);
            var icon = slot.getNoItemIcon();
            if (icon != null && (i != 0 || !on)) {
                g.blit(slot.x, slot.y, 0, 16, 16, mc.getTextureAtlas(icon.getFirst()).apply(icon.getSecond()));
            }
        }
        boolean moving = t >= 18 && t < 54;
        PonderActions.slot(g, 8, 84, on || moving ? ItemStack.EMPTY : weapon, 0);
        g.renderOutline(6, 6, 20, 20, 0xffffd16a);
        if (on) PonderActions.icon(g, 8, 8, weapon);
        if (moving) PonderActions.drag(g, weapon, 8, step == 0 ? 84 : 8, 8, step == 0 ? 8 : 84, p);
        g.pose().popPose();
        return t >= 14 && t < 23 || t >= 50 && t < 59;
    }

    private static void projectile(GuiGraphics g, ItemStack stack, float x, float y, float angle) {
        g.pose().pushPose();
        g.pose().translate(x, y, 125);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        PonderActions.icon(g, -8, -8, stack);
        g.pose().popPose();
    }

    private static void spark(GuiGraphics g, int x, int y, float age) {
        if (age < 0 || age >= 12) return;
        for (int i = 0; i < 8; i++) {
            float angle = i * Mth.PI / 4;
            int dx = Math.round((age + 3) * Mth.cos(angle)), dy = Math.round((age + 3) * Mth.sin(angle));
            g.fill(x + dx - 1, y + dy - 1, x + dx + 2, y + dy + 2, i % 2 == 0 ? 0xffffdd60 : 0xffffffff);
        }
    }
}
