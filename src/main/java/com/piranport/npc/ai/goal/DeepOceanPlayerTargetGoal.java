package com.piranport.npc.ai.goal;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;

/** 原版在构造时缓存距离；深海在入场后才应用数据包和终端属性。 */
public final class DeepOceanPlayerTargetGoal extends NearestAttackableTargetGoal<Player> {
    public DeepOceanPlayerTargetGoal(Mob mob) {
        super(mob, Player.class, true);
    }

    @Override
    protected void findTarget() {
        targetConditions.range(getFollowDistance());
        super.findTarget();
    }
}
