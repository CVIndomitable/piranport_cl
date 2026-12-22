package com.piranport.compat.maid.combat.handlers;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.ammo.CreativeAmmoCache;
import com.piranport.compat.maid.combat.AmmoConsumer;
import com.piranport.compat.maid.combat.WeaponHandler;
import com.piranport.entity.TorpedoEntity;
import com.piranport.item.TorpedoItem;
import com.piranport.item.TorpedoLauncherItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

public class TorpedoHandler implements WeaponHandler {
    private static final float DEFAULT_SPEED = 0.3f;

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
        Player owner = AmmoConsumer.ownerPlayer(maid);
        if (CreativeAmmoCache.hasInfiniteTorpedo(owner, launcher.getCaliber())) return true;
        return AmmoConsumer.has(owner, caliberMatcher(launcher.getCaliber()), 1);
    }

    @Override
    public boolean fire(EntityMaid maid, LivingEntity target, ItemStack stack) {
        if (!(stack.getItem() instanceof TorpedoLauncherItem launcher)) return false;
        Player owner = AmmoConsumer.ownerPlayer(maid);
        int tubes = Math.max(1, launcher.getTubeCount());
        int caliber = launcher.getCaliber();
        TorpedoItem reference = findFirstTorpedo(owner, caliber);
        if (reference == null) reference = CreativeAmmoCache.findInfiniteTorpedo(owner, caliber);

        // 弹道判定必须先于扣弹药：本 handler 把瞄准向量抹掉 Y 分量（鱼雷只走水平面），
        // 当目标与女仆处于同一 x/z 柱时 aim 退化为零向量，此处会 return。
        // 若放到消耗之后再判，这一次发射的鱼雷已被扣掉却一发未出（无退款分支），
        // 且 fire 提前返回仍会走满整段冷却 —— 玩家持续站桩就持续白扣。
        Vec3 origin = maid.position().add(0, 0.2, 0);
        float speed = reference != null ? reference.getSpeed() : DEFAULT_SPEED;
        Vec3 predicted = com.piranport.compat.maid.combat.MaidAimPrediction.predict(target, origin, speed);
        Vec3 aim = predicted.subtract(origin);
        aim = new Vec3(aim.x, 0, aim.z);
        if (aim.lengthSqr() < 1.0E-6) return false;
        aim = aim.normalize();
        float baseYaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));

        // 弹药库勾选的同口径鱼雷视为无限：整轮齐射都打出去，不扣实体鱼雷。
        boolean infinite = CreativeAmmoCache.hasInfiniteTorpedo(owner, caliber);
        int loaded;
        if (infinite) {
            loaded = tubes;
        } else {
            loaded = AmmoConsumer.consume(owner, caliberMatcher(caliber), tubes);
            if (loaded <= 0) return false;
        }

        Level level = maid.level();
        float damage = reference != null ? reference.getDamage() : 27f;
        int lifetime = reference != null ? reference.getLifetimeTicks() : 360;

        float[] offsets = spreadOffsets(loaded);
        int emitted = 0;
        for (int i = 0; i < loaded; i++) {
            float yaw = baseYaw + offsets[i];
            TorpedoEntity torp = new TorpedoEntity(level, maid, caliber);
            torp.setDamage(damage);
            torp.setSpeed(speed);
            torp.setLifetime(lifetime);
            // 离开发射者碰撞箱后再生成，避免鱼雷第一 tick 反撞女仆。
            Vec3 direction = new Vec3(-Math.sin(Math.toRadians(yaw)), 0,
                    Math.cos(Math.toRadians(yaw)));
            Vec3 spawn = origin.add(direction.scale(0.6));
            torp.setPos(spawn.x, spawn.y, spawn.z);
            torp.shootFromRotation(maid, 0f, yaw, 0f, speed, 0.5f);
            if (level.addFreshEntity(torp)) emitted++;
        }
        return emitted > 0;
    }

    private static Predicate<ItemStack> caliberMatcher(int caliber) {
        return s -> !s.isEmpty()
                && s.getItem() instanceof TorpedoItem ti
                && ti.getCaliber() == caliber;
    }

    private static TorpedoItem findFirstTorpedo(Player player, int caliber) {
        if (player == null) return null;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof TorpedoItem ti && ti.getCaliber() == caliber) {
                return ti;
            }
        }
        return null;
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
