package com.piranport.combat;

import com.piranport.PiranPort;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;

/** 原版龙在死亡返航时仍有 1 点生命。只认阶段，不干预低血量的正常战斗。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class DragonDeathProtection {
    private DragonDeathProtection() {}

    /** 只归并原版末影龙，不改变其他模组自己的多部位生物规则。 */
    static EnderDragon vanillaDragon(Entity target) {
        if (target instanceof EnderDragonPart part) target = part.parentMob;
        return target instanceof EnderDragon dragon && dragon.getType() == EntityType.ENDER_DRAGON
                ? dragon : null;
    }

    /** 锁定和战果按本体识别；实际受击仍交给命中的部位。 */
    public static Entity canonicalTarget(Entity target) {
        EnderDragon dragon = vanillaDragon(target);
        return dragon != null ? dragon : target;
    }

    public static boolean isDyingDragon(Entity target) {
        EnderDragon dragon = vanillaDragon(target);
        return dragon != null && dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInvulnerabilityCheck(EntityInvulnerabilityCheckEvent event) {
        // 只覆盖本次判定，不写入永久无敌标记；原版仍能自行归零、掉经验和开门。
        if (isDyingDragon(event.getEntity())) event.setInvulnerable(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDetonate(ExplosionEvent.Detonate event) {
        // 在 HE 接管实体列表、清除无敌帧之前排除已返航的龙，其他实体与地形照常结算。
        event.getAffectedEntities().removeIf(DragonDeathProtection::isDyingDragon);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosionKnockback(ExplosionKnockbackEvent event) {
        // 致命伤可能在 Detonate 之后才切换阶段。原版和 HE 都在伤害后走此钩子，
        // 仅去掉即将叠加的冲量，不能清空龙自身的返航速度。
        if (isDyingDragon(event.getAffectedEntity())) event.setKnockbackVelocity(Vec3.ZERO);
    }
}
