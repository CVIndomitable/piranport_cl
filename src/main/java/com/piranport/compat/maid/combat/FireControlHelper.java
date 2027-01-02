package com.piranport.compat.maid.combat;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitEntities;
import com.piranport.aviation.FireControlManager;
import com.piranport.combat.FireControlTargetState;
import com.piranport.combat.TransformationManager;
import com.piranport.compat.maid.task.TaskMaidRigging;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent.LivingTargetType;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;

public final class FireControlHelper {
    private FireControlHelper() {}

    public static Optional<LivingEntity> getOwnerFireControlTarget(EntityMaid maid) {
        // 舰装任务沿用原有的主动指定规则，不套用其他战斗模式的自动索敌条件。
        return getOwnerFireControlTarget(maid, (owner, target) -> true);
    }

    private static Optional<LivingEntity> getOwnerFireControlTarget(
            EntityMaid maid, BiPredicate<Player, LivingEntity> allowed) {
        if (!(maid.getOwner() instanceof Player owner)) return Optional.empty();
        if (!(maid.level() instanceof ServerLevel serverLevel)) return Optional.empty();
        if (!TransformationManager.isPlayerTransformed(owner)) return Optional.empty();

        for (UUID id : FireControlManager.getTargets(owner.getUUID())) {
            Entity entity = serverLevel.getEntity(id);
            if (entity instanceof LivingEntity living && FireControlTargetState.trackable(living)
                    && allowed.test(owner, living)) {
                return Optional.of(living);
            }
        }
        return Optional.empty();
    }

    static Optional<LivingEntity> preferredCombatTarget(EntityMaid maid) {
        if (!(maid.getTask() instanceof IAttackTask task) || task instanceof TaskMaidRigging) return Optional.empty();
        return getOwnerFireControlTarget(maid, (owner, target) -> {
            // 跟随近战以主人为追击中心。远程（含魔法）按女仆自身到目标的距离判断。
            Entity center = task instanceof IRangedAttackTask || maid.hasRestriction() ? maid : owner;
            return center.distanceTo(target) <= task.searchRadius(maid)
                    && target != maid && !maid.isAlliedTo(target) && DungeonNodeBoundary.sameNode(maid, target)
                    && maid.isWithinRestriction(target.blockPosition()) && maid.canAttack(target)
                    && maid.canSee(target) && maid.hasLineOfSight(target);
        });
    }

    static void retargetInCombat(EntityMaid maid) {
        // 首次索敌由原任务发起，避免跳过持械、弹药和施法条件。这里只处理中途换锁。
        LivingEntity current = maid.getTarget();
        if (current == null || maid.guiOpening || maid.isNoAi() || maid.isSleeping() || !maid.isAlive()) return;
        var brain = maid.getBrain();
        if (!brain.isActive(Activity.WORK) && !brain.isActive(InitEntities.RIDE_WORK.get())) return;

        // 非舰装任务也可能保留上一次主人指定的攻击记忆，不能继续追击返航的龙。
        if (com.piranport.combat.DragonDeathProtection.isDyingDragon(current)) {
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            return;
        }
        LivingEntity preferred = preferredCombatTarget(maid).orElse(null);
        if (preferred == null || preferred == current) return;

        // 和 StartAttacking 一样先经过 NeoForge 的选敌事件，尊重其他模组的拦截或改选。
        var change = CommonHooks.onLivingChangeTarget(maid, preferred, LivingTargetType.BEHAVIOR_TARGET);
        LivingEntity next = change.getNewAboutToBeSetTarget();
        if (change.isCanceled() || FireControlTargetState.lost(next) || next == current) return;
        brain.setMemory(MemoryModuleType.ATTACK_TARGET, next);
        brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
    }
}
