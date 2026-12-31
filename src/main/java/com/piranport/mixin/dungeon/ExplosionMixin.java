package com.piranport.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Explosion.class)
abstract class ExplosionMixin {
    @Shadow @Final private Level level;

    // hurt 可能已将阵亡玩家传回书台。此时按原爆心在主世界射线采样会同步加载沿线区块。
    @WrapOperation(method = "explode", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Explosion;getSeenPercent(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)F"))
    private float piranport$skipDepartedTarget(Vec3 center, Entity target, Operation<Float> original) {
        if (target.level() != level && DungeonNodeBoundary.applies(level)) return 0.0F;
        return original.call(center, target);
    }
}
