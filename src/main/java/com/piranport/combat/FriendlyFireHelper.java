package com.piranport.combat;

import com.piranport.entity.AircraftEntity;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * 皮兰港所有弹药的友军伤害判定逻辑。
 * 返回 true 表示该弹药应跳过对此目标的命中。
 *
 * 决策树（首次匹配即返回）：
 *   0. 玩家手动火控锁定的目标 → 放行（手动锁定优先级最高，可覆盖下列内部防呆）
 *   1. 深海实体 → 深海实体    → 拦截（禁止自相残杀）
 *   2. 女仆 → 自身             → 拦截（禁止自伤）
 *   3. 女仆 → 同主人女仆        → 拦截（禁止友伤）
 *   4. 玩家 → 自己的女仆        → 拦截（禁止友伤）
 *   5. 玩家 → 自己的飞机        → 始终拦截
 *   6. 自主飞机 → 自主飞机      → 拦截（禁止AI飞机互相残杀）
 *   7. 以上都不匹配             → 放行（允许命中）
 *
 * 策划口径（战斗/07，2026-10-14 修订）：玩家对玩家、玩家对同队玩家召唤物
 * 一律**不拦截**，友伤防护交由 FTB Teams 等外部组队模组负责。本类只保留
 * 与「队伍」无关的内部防呆：深海间互伤、女仆对主人、玩家对自己飞机。
 * <p>手动火控锁定是玩家的显式意图，优先于上述防呆——锁自己的飞机/女仆时允许命中。
 */
public final class FriendlyFireHelper {

    private static Boolean maidModLoaded;
    private static Class<?> maidClass;
    private static MethodHandle getOwnerHandle;
    private static boolean maidReflectionReady;

    /** 延迟初始化：检查女仆模组是否加载（避免静态初始化时访问 ModList）*/
    private static boolean isMaidModLoaded() {
        if (maidModLoaded == null) {
            maidModLoaded = ModList.get().isLoaded("touhou_little_maid");
            if (maidModLoaded) {
                try {
                    maidClass = Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid");
                    getOwnerHandle = MethodHandles.lookup().findVirtual(maidClass, "getOwner",
                            MethodType.methodType(LivingEntity.class));
                    maidReflectionReady = true;
                } catch (Throwable e) {
                    maidReflectionReady = false;
                }
            }
        }
        return maidModLoaded;
    }

    private FriendlyFireHelper() {}

    /**
     * @param target 弹药将要命中的实体
     * @param owner  发射弹药的实体（可为 null）
     * @return true 表示应拦截（目标为友方）
     */
    public static boolean shouldBlockHit(Entity target, Entity owner) {
        // 0. 玩家手动火控锁定优先于内部防呆：玩家明确锁定的目标，即使是自己飞机/女仆，
        //    也允许命中。否则会出现「锁了友方目标，飞机追上去但子弹全被吃掉」的怪现象。
        //    只认玩家锁定，自主飞机/AI 没有手动锁定，仍受下面的防呆保护。
        if (owner instanceof Player player
                && com.piranport.aviation.FireControlManager.isLocked(player.getUUID(), target.getUUID())) {
            return false;
        }
        // 1. 深海实体禁止互相残杀
        if (target instanceof AbstractDeepOceanEntity && owner instanceof AbstractDeepOceanEntity) {
            return true;
        }
        // 2-3. 女仆友伤保护（仅在女仆mod加载时检查）
        if (isMaidModLoaded() && checkMaidFriendlyFire(target, owner)) {
            return true;
        }
        // 4-5. 飞机友伤保护：只保护"自己的飞机"——他人飞机不再拦截（战斗/07 2026-10-14 修订）。
        if (target instanceof AircraftEntity aircraft && aircraft.getOwnerUUID() != null) {
            if (owner instanceof Player p && p.getUUID().equals(aircraft.getOwnerUUID())) {
                return true; // 始终保护自己的飞机
            }
            if (owner instanceof AircraftEntity ownerAir && ownerAir.getOwnerUUID() != null
                    && ownerAir.getOwnerUUID().equals(aircraft.getOwnerUUID())) {
                return true; // 自航飞机保护同主人的玩家飞机
            }
        }
        // 7. 自主飞机之间禁止互相残杀
        if (target instanceof AircraftEntity targetAir && targetAir.isAutonomous()
                && owner instanceof AircraftEntity ownerAir && ownerAir.isAutonomous()
                && targetAir.isFollowerAircraft() == ownerAir.isFollowerAircraft()
                && owner != target) {
            return true;
        }
        boolean followerWeapon = owner instanceof com.piranport.npc.shipgirl.ShipGirlEntity girl
                && girl.getFollowerInstance() != null || owner instanceof AircraftEntity air && air.isFollowerAircraft();
        if (followerWeapon && !(target instanceof AbstractDeepOceanEntity
                && !(target instanceof com.piranport.npc.deepocean.DeepOceanTransportEntity)
                || target instanceof AircraftEntity air && air.isAutonomous() && !air.isFollowerAircraft())) return true;
        // 8. 以上都不匹配，允许命中
        return false;
    }

    /**
     * 女仆友伤检查（通过反射调用，避免硬依赖）
     * @return true 表示应拦截
     */
    private static boolean checkMaidFriendlyFire(Entity target, Entity owner) {
        if (!maidReflectionReady) return false;
        if (!maidClass.isInstance(target)) {
            return false;
        }
        if (target == owner) {
            return true;
        }

        LivingEntity targetOwner = getMaidOwner(target);
        if (targetOwner == null) {
            return false;
        }

        if (owner instanceof Player player) {
            return targetOwner.getUUID().equals(player.getUUID());
        }

        if (maidClass.isInstance(owner)) {
            LivingEntity ownerOwner = getMaidOwner(owner);
            if (targetOwner != null && ownerOwner != null && targetOwner.getUUID().equals(ownerOwner.getUUID())) {
                return true;
            }
        }
        return false;
    }

    private static LivingEntity getMaidOwner(Entity maid) {
        try {
            return (LivingEntity) getOwnerHandle.invoke(maid);
        } catch (Throwable e) {
            // 反射失败时静默忽略
            return null;
        }
    }
}
