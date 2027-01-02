package com.piranport.npc.ai.goal;

import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;

/** 原版在构造时缓存距离；深海在入场后才应用数据包和终端属性。 */
public final class DeepOceanPlayerTargetGoal extends NearestAttackableTargetGoal<Player> {
    private final AbstractDeepOceanEntity carrier;

    public DeepOceanPlayerTargetGoal(Mob mob) {
        super(mob, Player.class, true);
        carrier = mob instanceof AbstractDeepOceanEntity ship && CarrierTargeting.isCarrier(ship) ? ship : null;
        if (carrier != null) {
            targetConditions.ignoreLineOfSight().selector(candidate -> CarrierTargeting.canEngage(carrier, candidate));
        }
    }

    @Override
    public boolean canUse() {
        if (carrier == null || carrier.carrierContacts() == null) return super.canUse();
        // 已按实际服务端 tick 完成目视确认，不能再等原版随机扫描窗口。
        findTarget();
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        // 不能只换首次搜索，原版持续锁定仍会把 128 格以外的目标当成失联。
        if (carrier != null) return carrier.getTarget() instanceof Player player && CarrierTargeting.canEngage(carrier, player);
        return super.canContinueToUse();
    }

    @Override
    protected void findTarget() {
        targetConditions.range(getFollowDistance());
        super.findTarget();
    }
}
