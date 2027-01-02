package com.piranport.skill;

import com.piranport.registry.ModMobEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public final class SkillCooldowns {
    static final String PREFIX = "PiranPortSkillCooldown_";

    private SkillCooldowns() {}

    static int remaining(CompoundTag data, ResourceLocation skill, long now) {
        if (skill == null || !"piranportr".equals(skill.getNamespace()) || !skill.getPath().startsWith("skill_")) {
            return 0;
        }
        // 存档沿用短名（如 fearless_ram），不能把附魔 ID 的 skill_ 前缀重复写入。
        long deadline = data.getLong(PREFIX + skill.getPath().substring("skill_".length()));
        return deadline <= now ? 0 : Math.clamp(deadline - now, 0, Integer.MAX_VALUE);
    }

    static void syncIndicator(LivingEntity entity) {
        MobEffectInstance current = entity.getEffect(ModMobEffects.SKILL_COOLDOWN);
        ResourceLocation active = SkillEnchantments.activeSkill(entity);
        int ticks = active == null ? 0 : remaining(entity.getPersistentData(), active, entity.level().getGameTime());
        // 原版每刻自然倒计时。只在触发、净化、换装或校时后更新，不逐刻发包。
        if (current != null) {
            if (ticks > 0 && current.getDuration() == ticks && current.getAmplifier() == 0
                    && !current.isVisible() && current.showIcon()) return;
            // 同等级的短效果不能覆盖长效果；换技能时先移除旧的显示。
            entity.removeEffect(ModMobEffects.SKILL_COOLDOWN);
        }
        if (ticks > 0) {
            entity.addEffect(new MobEffectInstance(ModMobEffects.SKILL_COOLDOWN, ticks, 0, false, false, true));
        }
    }

    public static void transfer(CompoundTag source, CompoundTag target, long now) {
        for (String key : target.getAllKeys().stream().filter(name -> name.startsWith(PREFIX)).toList()) {
            target.remove(key);
        }
        for (String key : source.getAllKeys()) {
            if (key.startsWith(PREFIX) && source.getLong(key) > now) {
                target.putLong(key, source.getLong(key));
            }
        }
    }
}
