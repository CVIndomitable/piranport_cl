package com.piranport.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 火控目标存活判定 —— 服务端清理与客户端显示共用同一口径。
 *
 * <p>WHY 不能只看 {@code isRemoved()}：深海舰船死亡后要走下沉动画，实体在
 * {@code die()} 之后仍会留在世界中若干 tick。只判「是否被移除」会在这段窗口里
 * 继续把尸体当目标，HUD 行、红框、落点预瞄都挂在一具正在下沉的尸体上。</p>
 *
 * <p>原版末影龙死亡返航时会回到 1 血。此时 isAlive() 仍为真、isDeadOrDying() 仍为假，
 * 需要额外检查龙本体的 DYING 阶段。部位没有独立血量，跟随本体失效。</p>
 *
 * <p>{@code AircraftEntity} 不是 {@code LivingEntity}，没有 {@code isDeadOrDying()}，
 * 这类目标只按实体级的「存在 + 未移除 + 存活」判定。</p>
 */
public final class FireControlTargetState {

    private FireControlTargetState() {
        // 纯静态工具类，禁止实例化
    }

    /**
     * 纯状态判定，便于单测：四个条件全部满足才算仍是有效火控目标。
     *
     * @param present     实体是否存在（null 视为不存在）
     * @param removed     是否已被移除
     * @param alive       是否存活
     * @param deadOrDying 是否已死亡/正在死亡
     */
    public static boolean trackable(boolean present, boolean removed, boolean alive, boolean deadOrDying) {
        return trackable(present, removed, alive, deadOrDying, false);
    }

    // 原版龙死亡返航时仍为 1 血，isAlive 和 isDeadOrDying 都无法识别该阶段。
    static boolean trackable(boolean present, boolean removed, boolean alive, boolean deadOrDying,
                             boolean dragonDeathFlight) {
        return present && !removed && alive && !deadOrDying && !dragonDeathFlight;
    }

    /** @return true 表示该实体仍可作为火控目标被显示与追踪 */
    public static boolean trackable(@Nullable Entity entity) {
        if (entity == null) return false;
        Entity target = DragonDeathProtection.canonicalTarget(entity);
        boolean deadOrDying = target instanceof LivingEntity living && living.isDeadOrDying();
        return trackable(true, entity.isRemoved(), target.isAlive(), deadOrDying,
                DragonDeathProtection.isDyingDragon(target));
    }

    /** @return true 表示该目标已失效（不存在/已移除/已死亡/正在死亡） */
    public static boolean lost(@Nullable Entity entity) {
        return !trackable(entity);
    }
}
