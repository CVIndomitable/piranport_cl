package com.piranport.compat.maid.combat.handlers;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.compat.maid.combat.AmmoConsumer;
import com.piranport.compat.maid.combat.WeaponHandler;
import com.piranport.config.ModProjectilesConfig;
import com.piranport.entity.DepthChargeEntity;
import com.piranport.item.DepthChargeLauncherItem;
import com.piranport.registry.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class DepthChargeHandler implements WeaponHandler {

    @Override
    public boolean handles(Item item) {
        return item instanceof DepthChargeLauncherItem;
    }

    @Override
    public int cooldownTicks(ItemStack stack) {
        return stack.getItem() instanceof DepthChargeLauncherItem l ? l.getCooldownTicks() : 80;
    }

    @Override
    public boolean hasAmmo(EntityMaid maid, ItemStack stack) {
        Player owner = AmmoConsumer.ownerPlayer(maid);
        return AmmoConsumer.hasItem(owner, ModItems.DEPTH_CHARGE.get(), 1);
    }

    @Override
    public boolean fire(EntityMaid maid, LivingEntity target, ItemStack stack) {
        if (!(stack.getItem() instanceof DepthChargeLauncherItem launcher)) return false;

        // 弹道判定先于扣弹药：目标位置与发射点重合时 aim 退化为零向量，
        // 且 Math.asin 在 |y| > 1 时返回 NaN。判定若放在消耗之后，
        // 就会出现「深弹已扣掉却一枚未投」的净损失。
        Vec3 origin = maid.getEyePosition();
        Vec3 predictedPoint = com.piranport.compat.maid.combat.MaidAimPrediction.predict(target, origin, 1.6);
        Vec3 horizontal = new Vec3(predictedPoint.x - origin.x, 0, predictedPoint.z - origin.z);
        if (horizontal.lengthSqr() < 1.0E-6) return false;
        float yaw = (float) Math.toDegrees(Math.atan2(-horizontal.x, horizontal.z));
        float pitch = ballisticPitchDegrees(origin, predictedPoint, 1.6,
                (float) (double) ModProjectilesConfig.DEPTH_CHARGE_GRAVITY.get());

        Player owner = AmmoConsumer.ownerPlayer(maid);
        int requested = Math.max(1, launcher.getChargeCount());
        int loaded = AmmoConsumer.consumeItem(owner, ModItems.DEPTH_CHARGE.get(), requested);
        if (loaded <= 0) return false;

        Level level = maid.level();

        // 基础伤害/威力与玩家发射路径同源（global.depth_charge.*）
        float damage = (float) (double) ModProjectilesConfig.DEPTH_CHARGE_DAMAGE.get();
        float explosion = (float) (double) ModProjectilesConfig.DEPTH_CHARGE_EXPLOSION_POWER.get();
        int emitted = 0;
        for (int i = 0; i < loaded; i++) {
            DepthChargeEntity dc = new DepthChargeEntity(level, maid, damage, explosion);
            dc.setPos(origin.x, origin.y, origin.z);
            float spread = (i - (loaded - 1) / 2f) * 4f;
            float offsetYaw = yaw;
            float offsetPitch = pitch;
            if (launcher.getSpreadPattern() == DepthChargeLauncherItem.SpreadPattern.TRIANGLE) {
                offsetYaw += spread;
            } else if (launcher.getSpreadPattern() == DepthChargeLauncherItem.SpreadPattern.FRONT_BACK) {
                offsetPitch += i == 0 ? -2f : 2f;
            }
            dc.shootFromRotation(maid, offsetPitch, offsetYaw, 0f, 1.6f, 1.0f);
            if (level.addFreshEntity(dc)) emitted++;
        }
        return emitted > 0;
    }


    /**
     * 估算带重力抛体的低弹道俯角，避免把深弹当作直线炮弹瞄准。
     * Minecraft 的 xRot 正值向下，因此返回值取负的数学仰角。
     */
    private static float ballisticPitchDegrees(Vec3 origin, Vec3 target, double speed, double gravity) {
        double distance = Math.sqrt(Math.pow(target.x - origin.x, 2) + Math.pow(target.z - origin.z, 2));
        if (distance < 1.0E-6 || gravity <= 1.0E-6) {
            return (float) Math.toDegrees(-Math.atan2(target.y - origin.y, Math.max(distance, 1.0E-6)));
        }
        double dy = target.y - origin.y;
        double v2 = speed * speed;
        double discriminant = v2 * v2 - gravity * (gravity * distance * distance + 2.0 * dy * v2);
        double tanAngle;
        if (discriminant >= 0.0) {
            double root = Math.sqrt(discriminant);
            tanAngle = (v2 - root) / (gravity * distance);
        } else {
            // 超出理论射程时用接近最大射程的 45 度低弹道，保证仍朝目标方向投掷。
            tanAngle = 1.0;
        }
        double angle = Math.atan(tanAngle);
        return (float) Math.toDegrees(-angle);
    }

    /** 把方向向量的 y 分量夹到 asin 定义域内，防浮点误差产生 NaN 俯仰角。 */
    private static double clampUnit(double v) {
        return v < -1.0 ? -1.0 : Math.min(v, 1.0);
    }
}
