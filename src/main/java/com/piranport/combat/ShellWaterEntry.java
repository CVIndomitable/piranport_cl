package com.piranport.combat;

import com.piranport.network.CannonImpactEffectPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import javax.annotation.Nullable;

/** 每发只在第一次从上方穿过水面时播放水花，不改变碰撞、引信或水下飞行。 */
public final class ShellWaterEntry {
    private boolean sent;

    public void check(Projectile shell, Vec3 from, Vec3 to, float power, double speed) {
        if (sent || shell.level().isClientSide() || shell.isRemoved()) return;
        Vec3 entry = surface(shell.level(), from, to);
        if (entry == null) return;
        sent = true;
        float scale = Math.clamp(power * 0.55f + (float) speed * 0.35f, 0.6f, 4.0f);
        CannonImpactEffectBroadcaster.send(shell.level(), entry.x, entry.y, entry.z,
                scale, CannonImpactEffectPayload.Kind.WATER);
    }

    @Nullable
    static Vec3 surface(BlockGetter level, Vec3 from, Vec3 to) {
        if (from.y <= to.y) return null;
        // 原版 isInWater 反映移动前的包围盒，高速炮弹可能同一步穿过浅水并撞上海床。
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.WATER, CollisionContext.empty()));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos pos = hit.getBlockPos();
        FluidState water = level.getFluidState(pos);
        if (!water.is(FluidTags.WATER) || level.getFluidState(pos.above()).is(FluidTags.WATER)) return null;
        double top = pos.getY() + water.getHeight(level, pos);
        if (from.y < top || to.y > top) return null;
        // 在这一格水面求交，排除从水下或岸边横向撞进水体的情况。
        Vec3 entry = from.lerp(to, (from.y - top) / (from.y - to.y));
        return Math.abs(entry.x - (pos.getX() + 0.5)) <= 0.500001
                && Math.abs(entry.z - (pos.getZ() + 0.5)) <= 0.500001 ? entry : null;
    }
}
