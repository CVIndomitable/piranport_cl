package com.piranport.mixin.skill;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.piranport.entity.AircraftEntity;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.skill.SkillEnchantments;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class FollowerExperienceMixin {
    @Shadow protected Player lastHurtByPlayer;

    @Unique
    private static boolean piranport$guardian(Entity killer) {
        if (killer instanceof AircraftEntity aircraft) killer = aircraft.getSkillCarrier();
        return killer instanceof ShipGirlEntity && SkillEnchantments.has(killer, "four_guardians");
    }

    // 仅放开经验的玩家命中条件，保留掉落规则、经验消耗检查和原版战利品归属。
    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;lastHurtByPlayerTime:I"))
    private int piranport$allowFollowerKill(int ticks, Entity killer) {
        return ticks <= 0 && piranport$guardian(killer) ? 1 : ticks;
    }

    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int piranport$boostFollowerKill(int xp, Entity killer) {
        // 玩家参与过战斗且已有经验提升时，保留事件中的较高倍率。
        if (!piranport$guardian(killer) || com.piranport.server.ServerGameEvents.hasExperienceBoost(lastHurtByPlayer)) return xp;
        return (int) (xp * com.piranport.effect.CombatEffectRules.experienceMultiplier(0));
    }
}
