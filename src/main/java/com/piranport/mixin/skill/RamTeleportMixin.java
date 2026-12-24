package com.piranport.mixin.skill;

import com.piranport.skill.SkillCombatEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class RamTeleportMixin {
    @Shadow public ServerPlayer player;

    // 同维度短距离传送也会超过速度门槛，不能靠位移上限猜测。
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"))
    private void piranport$resetRam(CallbackInfo ci) {
        SkillCombatEvents.resetRam(player);
    }
}
