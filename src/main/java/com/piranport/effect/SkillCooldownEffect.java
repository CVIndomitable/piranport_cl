package com.piranport.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 只显示技能冷却的剩余时间，不提供属性修正，也不参与技能可用性判定。 */
public final class SkillCooldownEffect extends MobEffect {
    public SkillCooldownEffect() {
        super(MobEffectCategory.HARMFUL, 0x75869B);
    }
}
