package com.piranport.compat.maid.combat.handlers;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.ammo.CreativeAmmoCache;
import com.piranport.compat.maid.combat.AmmoConsumer;
import com.piranport.compat.maid.combat.WeaponHandler;
import com.piranport.entity.TorpedoEntity;
import com.piranport.item.TorpedoItem;
import com.piranport.item.TorpedoLauncherItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

public class TorpedoHandler implements WeaponHandler {

    @Override
    public boolean handles(Item item) {
        return item instanceof TorpedoLauncherItem;
    }

    @Override
    public int cooldownTicks(ItemStack stack) {
        return stack.getItem() instanceof TorpedoLauncherItem t ? t.getCooldownTicks() : 100;
    }

    @Override
    public boolean hasAmmo(EntityMaid maid, ItemStack stack) {
        if (!(stack.getItem() instanceof TorpedoLauncherItem launcher)) return false;
        return !plan(maid, AmmoConsumer.forMaid(maid), launcher.getCaliber(), 1).isEmpty();
    }

    private static List<Item> plan(EntityMaid maid, AmmoConsumer supply, int caliber, int tubes) {
        TorpedoItem infinite = CreativeAmmoCache.findInfiniteTorpedo(
                maid.getOwner() instanceof net.minecraft.world.entity.player.Player p ? p : null, caliber);
        if (infinite != null) return Collections.nCopies(tubes, infinite);
        return supply.matching(item -> item instanceof TorpedoItem t && t.getCaliber() == caliber, tubes);
    }

    @Override
    public boolean fire(EntityMaid maid, LivingEntity target, ItemStack stack) {
        if (!(stack.getItem() instanceof TorpedoLauncherItem launcher)) return false;
        int tubes = Math.max(1, launcher.getTubeCount());
        int caliber = launcher.getCaliber();
        AmmoConsumer supply = AmmoConsumer.forMaid(maid);
        List<Item> rounds = plan(maid, supply, caliber, tubes);
        int loaded = rounds.size();
        if (loaded == 0) return false;
        Vec3 origin = maid.position().add(0, 0.2, 0);
        Level level = maid.level();
        float[] offsets = spreadOffsets(loaded);
        int emitted = 0;
        for (int i = 0; i < loaded; i++) {
            TorpedoItem round = (TorpedoItem) rounds.get(i);
            float speed = round.getSpeed();
            Vec3 aim = com.piranport.compat.maid.combat.MaidAimPrediction.predict(target, origin, speed).subtract(origin);
            if (aim.horizontalDistanceSqr() < 1.0E-6) continue;
            float baseYaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
            float yaw = baseYaw + offsets[i];
            TorpedoEntity torp = new TorpedoEntity(level, maid, caliber);
            torp.setDamage(round.getDamage());
            torp.setSpeed(speed);
            torp.setLifetime(round.getLifetimeTicks());
            // 离开发射者碰撞箱后再生成，避免鱼雷第一 tick 反撞女仆。
            Vec3 direction = new Vec3(-Math.sin(Math.toRadians(yaw)), 0,
                    Math.cos(Math.toRadians(yaw)));
            Vec3 spawn = origin.add(direction.scale(0.6));
            torp.setPos(spawn.x, spawn.y, spawn.z);
            torp.shootFromRotation(maid, 0f, yaw, 0f, speed, 0.5f);
            if (level.addFreshEntity(torp)) {
                supply.consumeOne(round);
                emitted++;
            }
        }
        return emitted > 0;
    }

    private static float[] spreadOffsets(int tubes) {
        return switch (tubes) {
            case 1 -> new float[]{0f};
            case 2 -> new float[]{-3f, 3f};
            case 3 -> new float[]{-4f, 0f, 4f};
            case 4 -> new float[]{-6f, -2f, 2f, 6f};
            default -> {
                float[] arr = new float[tubes];
                float step = 8f / Math.max(1, tubes - 1);
                for (int i = 0; i < tubes; i++) arr[i] = -4f + i * step;
                yield arr;
            }
        };
    }
}
