package com.piranport.item;

import com.piranport.combat.AASilenceManager;
import com.piranport.combat.CombatTargeting;
import com.piranport.combat.TransformationManager;
import com.piranport.component.EquipmentTier;
import com.piranport.config.ModEquipmentConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;

/** 强化槽中的自动近防炮；只有已装入核心的部件才提供独立自动火力。 */
public class AutoCIWSItem extends Item {
    // DETECT_RADIUS / FIRE_INTERVAL / DAMAGE 三个写死常量已删除：
    // 前两者早已被 CIWSConfig 的 range/interval 取代（无任何引用），
    // DAMAGE 下沉为终端参数 ciws_<caliber>.damage（见 ModEquipmentConfig）。
    private final EquipmentTier tier;
    private final ModEquipmentConfig.CIWSConfig config;

    public AutoCIWSItem(Properties properties, EquipmentTier tier,
                        ModEquipmentConfig.CIWSConfig config) {
        super(properties);
        this.tier = tier;
        this.config = config;
    }

    public EquipmentTier getTier() { return tier; }
    public ModEquipmentConfig.CIWSConfig getConfig() { return config; }
    public int getWeight() { return config.weight().get(); }

    /**
     * 敌机包括敌对生物、深海自主飞机和非友军玩家飞机；不拦截普通箭矢。
     *
     * <p>判据已下沉到 {@link CombatTargeting#isHostileTarget(Player, Entity)}，
     * 同时修掉了原判据只认空中敌人（FlyingMob/Phantom/Vex）而对地/对海漏判的问题。
     */
    public static boolean isHostileAircraft(Player player, Entity target) {
        return CombatTargeting.isHostileTarget(player, target);
    }

    public static void tickAutoCIWS(Player player, boolean autoFireEnabled) {
        if (player == null || !autoFireEnabled || player.level().isClientSide()
                || AASilenceManager.isSilenced(player)) return;
        ItemStack core = TransformationManager.findTransformedCore(player);
        for (ItemStack enhancement : TransformationManager.getCoreStoredContents(core)) {
            if (!(enhancement.getItem() instanceof AutoCIWSItem ciws)) continue;
            if (player.tickCount % ciws.config.interval().get() != 0) continue;
            double range = ciws.config.range().get();
            Entity target = player.level().getEntitiesOfClass(Entity.class,
                    player.getBoundingBox().inflate(range),
                    candidate -> isHostileAircraft(player, candidate)
                            && player.distanceToSqr(candidate) <= range * range
                            && player.hasLineOfSight(candidate)).stream()
                    .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
            if (target == null) continue;
            // 舰载机继承 Entity 并自行处理耐久；不能在已选中飞机后再用 LivingEntity 过滤掉。
            // 一次齐射 = 联装数 × 单发 × 命中率；火箭的命中率按「齐射期望命中」折算（舰装/06）。
            target.hurt(com.piranport.combat.HitNotifier.tag(player, player.damageSources().mobAttack(player)),
                    (float) (ciws.config.damage().get() * ciws.config.barrels().get()
                            * ciws.config.accuracy().get()));
        }
    }
}
