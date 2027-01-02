package com.piranport.aviation;

import com.piranport.aviation.CarrierLaunchSchedule.Wing;
import com.piranport.component.AircraftState;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.AircraftItem;
import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanArmoredCarrierEntity;
import com.piranport.npc.deepocean.DeepOceanBossEntity;
import com.piranport.npc.deepocean.DeepOceanFlagshipEntity;
import com.piranport.npc.deepocean.DeepOceanLightCarrierEntity;
import com.piranport.npc.deepocean.DeepOceanShinanoEntity;
import com.piranport.npc.deepocean.DeepOceanTaihouEntity;
import com.piranport.npc.deepocean.DeepOceanZuikakuEntity;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Shared construction boundary for autonomous aircraft.
 *
 * <p>Callers identify an aircraft by its registered item ID rather than
 * maintaining their own item or definition switch. The service resolves the
 * immutable definition once, fills the launch copy, and passes the target and
 * NPC owner through the same low-level entity constructor.</p>
 */
public final class AircraftLaunchService {
    private AircraftLaunchService() {}

    /** 专职航母按实际机位放飞；只有航战旗舰等旧调用方沿用在空数量下标。 */
    @Nullable
    public static AircraftEntity launchCarrier(AbstractDeepOceanEntity carrier, int aircraftIndex) {
        Objects.requireNonNull(carrier, "carrier");
        Level level = carrier.level();
        int capacity = carrier.getMaxAircraft();
        if (level.isClientSide() || !carrier.isAlive() || capacity <= 0 || aircraftIndex < 0 || aircraftIndex >= capacity) {
            return null;
        }

        LivingEntity target = carrier.getTarget();
        if (!CarrierTargeting.isCarrier(carrier)) {
            if (target != null && !target.isAlive()) target = null;
            String itemId = carrier instanceof DeepOceanFlagshipEntity || carrier instanceof DeepOceanBossEntity
                    ? (aircraftIndex % 2 == 0 ? "piranportr:deep_sea_fighter_2" : "piranportr:deep_sea_bomber_2")
                    : Wing.ADVANCED.itemId(aircraftIndex % Wing.ADVANCED.size);
            AircraftEntity aircraft = createAutonomous(level, carrierSpawnPosition(carrier, target), itemId, target, carrier);
            return level.addFreshEntity(aircraft) ? aircraft : null;
        }

        // 教学窗的两架也分别复核目标，防止把本刻失效的引用置空后盲飞。
        if (!CarrierTargeting.canEngage(carrier, target)) return null;
        Wing wing = carrierWing(carrier);
        var schedule = new CarrierLaunchSchedule(carrier.getPersistentData());
        int slot = schedule.nextSlot(wing, capacity, () -> hasInterceptableAircraft(carrier));
        if (slot < 0) return null;
        Vec3 spawn = carrierSpawnPosition(carrier, target);
        if (DungeonNodeBoundary.applies(level)
                && DungeonNodeBoundary.tile(BlockPos.containing(spawn)) != DungeonNodeBoundary.tile(carrier.blockPosition())) {
            // 靠近节点边界时取消水平偏移，不让新机被登记到另一场战斗。
            spawn = carrier.position().add(0, 3, 0);
        }
        AircraftEntity aircraft = createAutonomous(level, spawn, wing.itemId(slot),
                slot < wing.fighters ? null : target, carrier);
        schedule.reserve(slot, aircraft.getUUID());
        if (!level.addFreshEntity(aircraft) || !aircraft.isAlive()) {
            schedule.release(aircraft.getUUID());
            return null;
        }
        schedule.launched(slot);
        return aircraft;
    }

    /**
     * Creates an autonomous aircraft from a stable registered item ID.
     *
     * <p>The returned entity is not added to the level. This mirrors the other
     * projectile services: the caller decides when the entity enters the
     * world, while all aircraft state initialization stays here.</p>
     */
    public static AircraftEntity createAutonomous(Level level, Vec3 spawnPosition,
                                                   ResourceLocation aircraftItemId,
                                                   @Nullable LivingEntity target,
                                                   @Nullable AbstractDeepOceanEntity aircraftOwner) {
        Objects.requireNonNull(aircraftItemId, "aircraftItemId");
        ItemStack stack = new ItemStack(resolveAircraftItem(aircraftItemId));
        return createAutonomous(level, spawnPosition, stack, target, aircraftOwner);
    }

    /** String convenience overload for command and JSON-backed callers. */
    public static AircraftEntity createAutonomous(Level level, Vec3 spawnPosition,
                                                   String aircraftItemId,
                                                   @Nullable LivingEntity target,
                                                   @Nullable AbstractDeepOceanEntity aircraftOwner) {
        return createAutonomous(level, spawnPosition, parseItemId(aircraftItemId), target, aircraftOwner);
    }

    /**
     * Creates an autonomous aircraft while preserving stack-specific data such
     * as experience-shell bonuses. The registered item ID is still resolved and
     * validated before the copy is initialized.
     */
    public static AircraftEntity createAutonomous(Level level, Vec3 spawnPosition,
                                                   ItemStack aircraftStack,
                                                   @Nullable LivingEntity target,
                                                   @Nullable AbstractDeepOceanEntity aircraftOwner) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(spawnPosition, "spawnPosition");
        validatePosition(spawnPosition);
        Objects.requireNonNull(aircraftStack, "aircraftStack");

        ResourceLocation itemId = itemIdOf(aircraftStack);
        Item registeredItem = resolveAircraftItem(itemId);
        if (aircraftStack.getItem() != registeredItem) {
            throw new IllegalArgumentException("aircraft stack item does not match its registered ID: " + itemId);
        }
        if (target != null && target.level() != level) {
            throw new IllegalArgumentException("aircraft target must be in the launch level");
        }
        if (aircraftOwner != null && aircraftOwner.level() != level) {
            throw new IllegalArgumentException("aircraft owner must be in the launch level");
        }

        ItemStack launchStack = aircraftStack.copy();
        AircraftState state = AircraftDefinitionService.stateOf(launchStack);

        // 自主飞机按定义满油起飞；定义必须存在，缺失视为数据错误。
        AircraftDefinition definition = AircraftDefinitionService.resolve(launchStack);
        if (definition == null) {
            throw new IllegalArgumentException("aircraft item has no definition: " + itemId);
        }
        launchStack.set(ModDataComponents.AIRCRAFT_STATE.get(),
                withFullFuel(state, AircraftStatsService.resolve(definition)));

        // Keep createAutonomous on AircraftEntity as the low-level field mapper;
        // this service owns the stable ID, definition and context preparation.
        return AircraftEntity.createAutonomous(level, spawnPosition, launchStack, target, aircraftOwner);
    }

    private static Wing carrierWing(AbstractDeepOceanEntity carrier) {
        if (carrier instanceof DeepOceanLightCarrierEntity) return Wing.LIGHT;
        if (carrier instanceof DeepOceanArmoredCarrierEntity) return Wing.ARMORED;
        if (carrier instanceof DeepOceanTaihouEntity) return Wing.TAIHOU;
        if (carrier instanceof DeepOceanShinanoEntity) return Wing.SHINANO;
        if (carrier instanceof DeepOceanZuikakuEntity) return Wing.ZUIKAKU_SHOUKAKU;
        // 低级和高级正规航母共用实体类，以注册类型区分。
        return carrier.getType() == ModEntityTypes.DEEP_OCEAN_CARRIER.get() ? Wing.BASIC : Wing.ADVANCED;
    }

    /** 只在机型有选择时，按战斗机实际自主索敌半径查同节点的玩家机和随从机。 */
    private static boolean hasInterceptableAircraft(AbstractDeepOceanEntity carrier) {
        double range = ModEquipmentConfig.AIRCRAFT_AUTONOMOUS_SEEK_RANGE.get();
        return range > 0 && !carrier.level().getEntitiesOfClass(AircraftEntity.class,
                carrier.getBoundingBox().inflate(range), aircraft -> {
                    if (!aircraft.isAlive() || aircraft.getAircraftHealth() <= 0 || aircraft.isDeepOceanAircraft()
                            || !aircraft.isFollowerAircraft() && (aircraft.isAutonomous() || aircraft.getOwnerUUID() == null)
                            || carrier.isAlliedTo(aircraft) || carrier.distanceToSqr(aircraft) > range * range
                            || !DungeonNodeBoundary.sameNode(carrier, aircraft)) return false;
                    LivingEntity owner = aircraft.getSkillCarrier();
                    return owner != null && owner.isAlive() && !owner.isSpectator() && !carrier.isAlliedTo(owner);
                }).isEmpty();
    }

    private static Vec3 carrierSpawnPosition(AbstractDeepOceanEntity carrier, @Nullable LivingEntity target) {
        if (target != null && target.isAlive()) {
            double dx = target.getX() - carrier.getX();
            double dz = target.getZ() - carrier.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > 0.01) {
                return new Vec3(carrier.getX() + dx / distance * 1.5,
                        carrier.getY() + 3.0,
                        carrier.getZ() + dz / distance * 1.5);
            }
        }
        return new Vec3(carrier.getX(), carrier.getY() + 3.0, carrier.getZ() + 1.5);
    }

    /** Resolves and validates a registered aircraft item from its stable ID. */
    public static Item resolveAircraftItem(ResourceLocation aircraftItemId) {
        Objects.requireNonNull(aircraftItemId, "aircraftItemId");
        Item item = BuiltInRegistries.ITEM.get(aircraftItemId);
        if (!(item instanceof AircraftItem)) {
            throw new IllegalArgumentException("registered item is not an aircraft: " + aircraftItemId);
        }
        return item;
    }

    /** Resolves the definition attached to a stable registered aircraft item ID. */
    public static AircraftDefinition resolveDefinition(ResourceLocation aircraftItemId) {
        ItemStack stack = new ItemStack(resolveAircraftItem(aircraftItemId));
        AircraftDefinition definition = AircraftDefinitionService.resolve(stack);
        if (definition == null) {
            throw new IllegalArgumentException("aircraft item has no definition: " + aircraftItemId);
        }
        return definition;
    }

    /** Returns the stable registered item ID carried by an aircraft stack. */
    public static ResourceLocation itemIdOf(ItemStack aircraftStack) {
        Objects.requireNonNull(aircraftStack, "aircraftStack");
        if (aircraftStack.isEmpty()) {
            throw new IllegalArgumentException("aircraft stack must not be empty");
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(aircraftStack.getItem());
        if (itemId == null) {
            throw new IllegalArgumentException("aircraft item is not registered");
        }
        return itemId;
    }

    private static ResourceLocation parseItemId(String aircraftItemId) {
        if (aircraftItemId == null || aircraftItemId.isBlank()) {
            throw new IllegalArgumentException("aircraftItemId must not be blank");
        }
        ResourceLocation parsed = ResourceLocation.tryParse(aircraftItemId.trim());
        if (parsed == null) {
            throw new IllegalArgumentException("invalid aircraft item ID: " + aircraftItemId);
        }
        return parsed;
    }

    private static void validatePosition(Vec3 position) {
        if (!Double.isFinite(position.x) || !Double.isFinite(position.y) || !Double.isFinite(position.z)) {
            throw new IllegalArgumentException("spawnPosition must be finite");
        }
    }

    private static AircraftState withFullFuel(AircraftState state, ResolvedAircraftStats stats) {
        return state.withCurrentFuel(stats.fuelCapacity());
    }
}
