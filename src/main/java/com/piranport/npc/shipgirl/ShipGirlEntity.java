package com.piranport.npc.shipgirl;

import com.piranport.config.ModEquipmentConfig;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.follower.DeployedFollowers;
import com.piranport.npc.ai.ShipMovement;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.item.ShipFuel;
import com.piranport.registry.ModItems;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Shared by raised followers and temporary dungeon followers. */
public class ShipGirlEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DATA_SKIN_VARIANT =
            SynchedEntityData.defineId(ShipGirlEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RAPPORT =
            SynchedEntityData.defineId(ShipGirlEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_OATH =
            SynchedEntityData.defineId(ShipGirlEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int FIRST_SHIPGIRL_SKIN = 4;
    private static final int LAST_SHIPGIRL_SKIN = 24;
    public static final int KITCHEN_GODDESS_VARIANT = 9857;
    private static final int[] DEFAULT_SKIN_VARIANTS = {
            4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23,
            KITCHEN_GODDESS_VARIANT
    };
    enum OrderMode {
        PATROL("message.piranportr.ship_girl_order_mode_patrol"),
        FOLLOW("message.piranportr.ship_girl_order_mode_follow"),
        HOLD_POSITION("message.piranportr.ship_girl_order_mode_hold");

        private final String translationKey;

        OrderMode(String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private OrderMode orderMode = OrderMode.PATROL;
    private UUID orderPlayerUuid = null;
    private BlockPos orderHomePos = null;
    private final Set<String> followerRoles = new HashSet<>();
    private int[] equipmentSlots = new int[3];
    private UUID followerOwner;
    private UUID followerInstance;
    private net.minecraft.core.GlobalPos followerAnchor;
    private long followerLastPresent;
    private boolean temporaryFollower;
    private float followerDamageScale = 1;
    private ShipGirlRoster character;
    private CompoundTag growth;
    private ShipGirlInventory cargo;
    private long aaSilencedUntil;
    private ItemEnchantments growthEnchantments = ItemEnchantments.EMPTY;

    public ShipGirlEntity(EntityType<? extends ShipGirlEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 60.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.FOLLOW_RANGE, 24.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.ARMOR_TOUGHNESS, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .add(Attributes.ARMOR, 8.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN_VARIANT, 0);
        builder.define(DATA_RAPPORT, 0);
        builder.define(DATA_OATH, false);
    }

    @Override
    protected void registerGoals() {
        // Movement
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
        this.goalSelector.addGoal(2, new FollowOrderGoal(this, 1.05, 4.0f, 12.0f));
        this.goalSelector.addGoal(3, new HoldPositionGoal(this, 0.9));
        this.goalSelector.addGoal(4, new ShipGirlCombatGoal(this));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        // Dungeon targeting is managed separately.
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(
                this, LivingEntity.class, 10, true, false,
                e -> e instanceof AbstractDeepOceanEntity) {
            @Override
            public boolean canUse() {
                return followerInstance == null && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return followerInstance == null && super.canContinueToUse();
            }
        });
    }

    @Override
    public void tick() {
        // Older saves also used this entity type for standalone NPCs.
        if (!level().isClientSide() && growth == null && !temporaryFollower) {
            discard();
            return;
        }
        if (level() instanceof ServerLevel server && !ModEquipmentConfig.FOLLOWERS_ENABLED.get()) {
            // 区块或战场快照恢复后同样先执行回收，不再运行寻路、拾取、战斗和养成。
            if (temporaryFollower) {
                discard();
            } else if (cargo != null && growth.hasUUID("Owner")) {
                recallGrowthAircraft();
                var core = ShipGirlCoreItem.stack(growthSnapshot(), growthEnchantments);
                DeployedFollowers.get(server.getServer()).queueReturn(getUUID(), growth.getUUID("Owner"), core, registryAccess());
                discard();
            }
            return;
        }
        super.tick();
    }

    private FollowerRadar radar = new FollowerRadar(0, 0);

    FollowerRadar currentRadar() { return radar; }

    @Override
    public void aiStep() {
        if (growth != null && !level().isClientSide() && tickCount % 24000 == 0) addGrowthRapport(0.01);
        if (level() instanceof ServerLevel serverLevel && followerInstance != null) {
            com.piranport.npc.follower.DungeonFollowerManager.tickFollower(this, serverLevel);
            if (isRemoved()) return;
            if (temporaryFollower && tickCount % 5 == 0) collectForOwner(serverLevel);
        }
        // 巡逻或暂时不能开火时也保留被动探测。
        if (level() instanceof ServerLevel server && tickCount % 10 == 0) {
            radar = FollowerRadar.scan(this, server);
        }
        var priorPosition = position();
        super.aiStep();
        if (growth != null && !level().isClientSide()) {
            double traveled = position().subtract(priorPosition).horizontalDistance();
            if (traveled > 0 && traveled < 4 && (followerInstance != null || isFollowingOrder() && getOrderPlayer() != null)) {
                burnGrowthFuel(traveled);
            }
            if (tickCount % 20 == 0) {
                syncGrowthAttributes();
                com.piranport.npc.follower.DeployedFollowers.get(((ServerLevel) level()).getServer()).update(this);
            }
            if (tickCount % 5 == 0 && !isPatrolOrder() && !isInCombat()) collectGrowthSupplies((ServerLevel) level());
        }
        if (followerInstance != null && !level().isClientSide() && isInWater() && getSkinVariant() != 17) {
            var velocity = getDeltaMovement();
            double vertical = isUnderWater() ? Math.max(0.08, velocity.y) : Math.max(0, velocity.y);
            setDeltaMovement(velocity.x, vertical, velocity.z);
            resetFallDistance();
        }
        if (!level().isClientSide() && getSkinVariant() <= 0) {
            setSkinVariant(pickDefaultSkinVariant());
        }
    }

    /**
     * 按关卡难度缩放属性，场内属性归一化。
     * 需配合 DungeonDifficultyProvider 使用（接口已定义，后续接入）。
     *
     * @param difficultyScale 难度缩放系数（例如 1.0 = 基准，1.5 = 难度 +50%）
     * @return 归一化后的属性快照
     */
    public ShipGirlData.NormalizedAttributes normalizeAttributes(float difficultyScale) {
        // 职能补位：随从 DPS 上限刻意低于同配置玩家（终端可调，默认 0.7）
        float followerDpsCap = (float) (double) ModEquipmentConfig.FOLLOW_COMBAT_DPS_CAP.get();

        double baseMaxHp = getMaxHealth();
        double baseAttack = getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        double baseDefense = getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);

        int normalizedMaxHp = (int) Math.round(baseMaxHp * difficultyScale);
        float normalizedAttack = (float) (baseAttack * difficultyScale * followerDpsCap);
        float normalizedDefense = (float) (baseDefense * difficultyScale);

        return new ShipGirlData.NormalizedAttributes(
                normalizedMaxHp, normalizedAttack, normalizedDefense, 1, 0);
    }

    public int getSkinVariant() {
        return entityData.get(DATA_SKIN_VARIANT);
    }

    /** 随从职能标签（如“防空”“反潜”），供副本分歧门判定；职能来源见《NPC/02》§5、§9。 */
    public Set<String> getFollowerRoles() {
        Set<String> roles = new HashSet<>(followerRoles);
        if (equipment(com.piranport.item.AutoCIWSItem.class).findAny().isPresent()) roles.add("防空");
        if (equipment(com.piranport.item.DepthChargeLauncherItem.class).findAny().isPresent()
                && equipment(com.piranport.item.SonarItem.class).findAny().isPresent()) roles.add("反潜");
        if (equipment(com.piranport.item.SonarItem.class).findAny().isPresent()) roles.addAll(Set.of("侦察", "声呐"));
        return Set.copyOf(roles);
    }

    public <T extends net.minecraft.world.item.Item> java.util.stream.Stream<T> equipment(Class<T> type) {
        if (cargo != null) return cargo.equipment().map(ItemStack::getItem).filter(type::isInstance).map(type::cast);
        return java.util.Arrays.stream(equipmentSlots).filter(id -> id > 0)
                .mapToObj(net.minecraft.core.registries.BuiltInRegistries.ITEM::byId)
                .filter(type::isInstance).map(type::cast);
    }

    public UUID getFollowerOwner() { return followerOwner != null ? followerOwner : orderPlayerUuid; }
    public void setFollowerOwner(UUID owner) { followerOwner = owner; }
    public UUID getFollowerInstance() { return followerInstance; }
    public net.minecraft.core.GlobalPos getFollowerAnchor() { return followerAnchor; }
    public long getFollowerLastPresent() { return followerLastPresent; }
    public void setFollowerLastPresent(long tick) { followerLastPresent = tick; }
    public boolean isTemporaryFollower() { return temporaryFollower; }
    public float getFollowerDamageScale() { return followerDamageScale; }

    public boolean isRaisedFollower() { return character != null; }
    public com.piranport.npc.follower.DeployedFollowers.Entry deploymentEntry() {
        return new com.piranport.npc.follower.DeployedFollowers.Entry(getUUID(), getFollowerOwner(),
                character.id(), growth.getInt("Level"), getRapport(), getHealth());
    }
    public ItemEnchantments growthEnchantments() { return growthEnchantments; }

    public void loadGrowth(CompoundTag data, ItemEnchantments enchantments) {
        character = ShipGirlRoster.byId(data.getString("Character"));
        if (character == null) return;
        growth = data.copy();
        com.piranport.skill.SkillCooldowns.transfer(growth, getPersistentData(), level().getGameTime());
        entityData.set(DATA_OATH, growth.getBoolean("Oath"));
        growthEnchantments = enchantments;
        setUUID(data.getUUID("Identity"));
        followerOwner = data.getUUID("Owner");
        orderPlayerUuid = followerOwner;
        orderMode = OrderMode.FOLLOW;
        restoreAppearance();
        setCustomName(Component.translatable("shipgirl.piranportr." + character.id()));
        loadGrowthCargo();
        syncGrowthAttributes();
        setHealth(Math.clamp(data.getFloat("Health"), 1, getMaxHealth()));
        addGrowthRapport(0);
    }

    public void awardGrowthExperience(int amount) {
        if (growth == null || amount <= 0) return;
        int level = Math.clamp(growth.getInt("Level"), 1, 100);
        int experience = growth.getInt("Experience") + amount;
        while (level < 100 && experience >= level * 100) experience -= level++ * 100;
        growth.putInt("Level", level);
        growth.putInt("Experience", level == 100 ? 0 : experience);
        syncGrowthAttributes();
    }

    public void addGrowthRapport(double amount) {
        if (growth == null) return;
        double next = Math.clamp(growth.getDouble("Affection") + amount, 0, growth.getBoolean("Oath") ? 200 : 100);
        growth.putDouble("Affection", next);
        entityData.set(DATA_RAPPORT, (int) next);
    }

    public double growthReload() {
        if (growth == null) return 1;
        double ratio = growthLoadRatio();
        double penalty = ratio > 1.50 ? 2 : ratio > 1.30 ? 1.5 : ratio > 1.15 ? 1.25 : 1;
        return penalty * (1.5 - 0.75 * (Math.clamp(growth.getInt("Level"), 1, 100) - 1) / 99);
    }

    private boolean isInCombat() {
        if (getTarget() != null || findHostileAircraft(32) != null) return true;
        return level().getEntitiesOfClass(AbstractDeepOceanEntity.class, getBoundingBox().inflate(32),
                enemy -> enemy.isAlive()
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(this, enemy)).size() > 0;
    }

    void silenceAntiAir() {
        aaSilencedUntil = level().getGameTime() + com.piranport.combat.AASilenceManager.SILENCE_DURATION_TICKS;
    }

    boolean isAntiAirSilenced() { return level().getGameTime() < aaSilencedUntil; }

    public float growthSpread() {
        return growth == null ? 1 : (float) (1 - growth.getDouble("Affection") / 200);
    }

    public float growthDamage(float damage) {
        double chance = growth == null ? 0 : growth.getDouble("Affection") / 1000;
        float multiplier = 1.5F;
        if (com.piranport.skill.SkillCombatEvents.formationHas(this, "royal_glory")) {
            float bonus = com.piranport.skill.SkillCombatEvents.royalBonus(identitySkin());
            chance += bonus;
            multiplier += bonus;
        }
        return chance > 0 && random.nextDouble() < chance ? damage * multiplier : damage;
    }

    public boolean consumeGrowthAmmo(java.util.function.Predicate<ItemStack> accepts, int count) {
        return cargo == null || cargo.consume(accepts, count);
    }

    java.util.stream.Stream<ItemStack> growthWeapons() {
        return java.util.stream.IntStream.range(18, 22).mapToObj(cargo::getItem).filter(stack -> !stack.isEmpty());
    }

    ItemStack loadGrowthWeapon(ItemStack weapon, int rounds, int ticks, java.util.function.Predicate<ItemStack> accepts) {
        long now = level().getGameTime();
        var state = new com.piranport.combat.data.WeaponState(weapon);
        if (state.isOnCooldown(now) || com.piranport.item.WeaponDurabilityBar.isBroken(weapon)) return ItemStack.EMPTY;
        var loaded = state.getLoadedAmmo();
        ItemStack ammo = com.piranport.combat.cannon.CannonAmmoRules.createAmmoStack(loaded.ammoItemId());
        if (loaded.count() >= rounds && !ammo.isEmpty() && accepts.test(ammo)) {
            state.clearLoadedAmmo();
            return ammo;
        }
        int needed = rounds - loaded.count();
        if (needed <= 0) return ItemStack.EMPTY;
        ItemStack source = cargo.selectSupply(loaded.hasAmmo() && !ammo.isEmpty()
                ? stack -> stack.is(ammo.getItem()) && accepts.test(stack) : accepts, needed);
        ItemStack ammunition = source.copy();
        if (!ammunition.isEmpty() && cargo.consume(stack -> ItemStack.isSameItemSameComponents(stack, ammunition), needed)) {
            state.setLoadedAmmo(rounds, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ammunition.getItem()).toString());
            state.setCooldown(now, Math.max(1, ticks));
        }
        return ItemStack.EMPTY;
    }

    boolean consumeSortieSupplies(@org.jetbrains.annotations.Nullable net.minecraft.world.item.Item payload) {
        if (cargo == null) return true;
        if (!cargo.hasSupply(stack -> stack.is(ModItems.FUEL.get()), 1)) return false;
        if (payload != null && !cargo.consume(stack -> stack.is(payload), 1)) return false;
        return cargo.consume(stack -> stack.is(ModItems.FUEL.get()), 1);
    }

    boolean launchGrowthAircraft(ServerLevel level, @Nullable LivingEntity target) {
        boolean launched = false;
        for (int slot = 18; slot < 22; slot++) {
            ItemStack stack = cargo.getItem(slot);
            if (!(stack.getItem() instanceof com.piranport.item.AircraftItem)) continue;
            var definition = com.piranport.aviation.AircraftDefinitionService.resolve(stack);
            if (definition == null || definition.isRecon()) continue;
            var payload = definition.payloadItem() == null ? null
                    : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(definition.payloadItem());
            if (!cargo.hasSupply(ammo -> ammo.is(ModItems.FUEL.get()), 1)
                    || payload != null && !cargo.hasSupply(ammo -> ammo.is(payload), 1)) continue;
            var plane = AircraftEntity.createFollowerAircraft(this, stack.copy(), target);
            if (!level.addFreshEntity(plane)) continue;
            consumeSortieSupplies(payload);
            var flight = new CompoundTag();
            flight.putUUID("Aircraft", plane.getUUID());
            flight.putInt("Slot", slot);
            flight.put("Stack", cargo.removeItem(slot, 1).save(registryAccess()));
            var airborne = airborneAircraft();
            airborne.add(flight);
            growth.put("Airborne", airborne);
            launched = true;
        }
        if (launched) silenceAntiAir();
        return launched;
    }

    private net.minecraft.nbt.ListTag airborneAircraft() {
        return growth.getList("Airborne", Tag.TAG_COMPOUND);
    }

    public boolean hasGrowthAircraft(UUID id) {
        for (Tag entry : airborneAircraft()) {
            if (((CompoundTag) entry).getUUID("Aircraft").equals(id)) return true;
        }
        return false;
    }

    public void finishGrowthFlight(UUID id, boolean recovered) {
        if (growth == null) return;
        var flights = airborneAircraft();
        for (int i = 0; i < flights.size(); i++) {
            var flight = flights.getCompound(i);
            if (!flight.getUUID("Aircraft").equals(id)) continue;
            flights.remove(i);
            if (recovered) {
                ItemStack stack = ItemStack.parseOptional(registryAccess(), flight.getCompound("Stack"));
                int slot = flight.getInt("Slot");
                if (cargo.getItem(slot).isEmpty()) cargo.setItem(slot, stack);
                else {
                    ItemStack rest = cargo.storeSupply(stack);
                    if (!rest.isEmpty()) {
                        if (!ModEquipmentConfig.FOLLOWERS_ENABLED.get() && level() instanceof ServerLevel level) {
                            DeployedFollowers.get(level.getServer()).queueReturn(id, growth.getUUID("Owner"), rest, registryAccess());
                        } else spawnAtLocation(rest);
                    }
                }
                silenceAntiAir();
            }
            return;
        }
    }

    public void recallGrowthAircraft() {
        if (growth == null || !(level() instanceof ServerLevel level)) return;
        var ids = airborneAircraft().stream().map(tag -> ((CompoundTag) tag).getUUID("Aircraft")).toList();
        for (UUID id : ids) {
            finishGrowthFlight(id, true);
            if (level.getEntity(id) instanceof AircraftEntity plane) plane.discard();
        }
    }

    public boolean hasEmptyGrowthFuel() {
        return growth != null && growth.getInt("Fuel") <= 0;
    }

    public boolean canFireGrowthWeapons() {
        return growth == null || !lowGrowthFuel() && growthLoadRatio() <= 1.30;
    }

    public boolean isSworn() {
        return entityData.get(DATA_OATH);
    }

    private boolean lowGrowthFuel() {
        return growth.getInt("Fuel") * 10 < character.hull().fuelCapacity();
    }

    private double growthLoadRatio() {
        return (double) growthWeight() / character.hull().maxLoad(Math.clamp(growth.getInt("Level"), 1, 100));
    }

    private int growthWeight() {
        int equipped = cargo.equipment().mapToInt(stack -> stack.getItem() instanceof com.piranport.item.AutoCIWSItem ciws
                ? ciws.getWeight() : com.piranport.combat.TransformationManager.getItemLoad(stack)).sum();
        return equipped + airborneAircraft().stream()
                .map(tag -> ItemStack.parseOptional(registryAccess(), ((CompoundTag) tag).getCompound("Stack")))
                .mapToInt(com.piranport.combat.TransformationManager::getItemLoad).sum();
    }

    // 战斗与编队使用本体身份，外观只提供渲染变体。
    public int identitySkin() {
        return character == null ? getSkinVariant() : character.skin();
    }

    private boolean unlocked(int skin) {
        return skin > 0 && (skin == character.skin() || skin == character.alternative()
                && java.util.Arrays.stream(growth.getIntArray("UnlockedSkins")).anyMatch(id -> id == skin));
    }

    private void restoreAppearance() {
        int skin = growth.getInt("Appearance");
        setSkinVariant(unlocked(skin) ? skin : character.skin());
    }

    boolean switchAppearance() {
        if (character == null || !unlocked(character.alternative())) return false;
        int next = getSkinVariant() == character.skin() ? character.alternative() : character.skin();
        growth.putInt("Appearance", next);
        setSkinVariant(next);
        return true;
    }

    int panelStat(int index) {
        return switch (index) {
            case 0 -> growth.getInt("Level");
            case 1 -> getRapport();
            case 2 -> (int) Math.ceil(getHealth());
            case 3 -> (int) getMaxHealth();
            case 4 -> growth.getInt("Fuel");
            case 5 -> character.hull().fuelCapacity();
            case 6 -> growthWeight();
            case 7 -> isSworn() ? 1 : 0;
            case 8 -> growth.getInt("Experience");
            case 9 -> character.hull().maxLoad(growth.getInt("Level"));
            case 10 -> getArmorValue();
            case 11 -> character.hull().weaponSlots();
            case 12 -> character.hull().enhancementSlots();
            case 13 -> getSkinVariant();
            case 14 -> unlocked(character.alternative()) ? 1 : 0;
            default -> 0;
        };
    }

    private void burnGrowthFuel(double distance) {
        int fuel = growth.getInt("Fuel");
        if (fuel <= 0) return;
        double progress = growth.getDouble("FuelDistance") + distance;
        int cost = (int) (progress / character.hull().distancePerFuel());
        growth.putDouble("FuelDistance", progress - cost * character.hull().distancePerFuel());
        boolean wasLow = lowGrowthFuel();
        growth.putInt("Fuel", Math.max(0, fuel - cost));
        if (!wasLow && lowGrowthFuel() && getOrderPlayer() instanceof ServerPlayer owner) {
            owner.displayClientMessage(Component.translatable("message.piranportr.shipgirl_low_fuel", getDisplayName()), true);
        }
    }

    private void loadGrowthCargo() {
        cargo = new ShipGirlInventory(this, character.hull());
        cargo.loadSlots(growth.getList("Cargo", Tag.TAG_COMPOUND));
    }

    private void syncGrowthAttributes() {
        var hull = character.hull();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hull.health(Math.clamp(growth.getInt("Level"), 1, 100)));
        int armor = equipment(com.piranport.item.ArmorPlateItem.class)
                .mapToInt(com.piranport.item.ArmorPlateItem::getArmorBonus).sum();
        getAttribute(Attributes.ARMOR).setBaseValue(Math.min(30, hull.armor() + armor));
        getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(hull.toughness());
        double ratio = growthLoadRatio();
        var type = com.piranport.item.ShipType.valueOf(hull.name());
        double speed = net.minecraft.util.Mth.lerp(Math.min(ratio, 1), type.effectiveEmptySpeed(), type.effectiveFullLoadSpeed());
        speed += equipment(com.piranport.item.EngineItem.class).mapToDouble(com.piranport.item.EngineItem::getSpeedBonus).sum();
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(ratio > 1.50 ? 0 : 0.30 * speed * ShipGirlRoster.Hull.speedScale(growth.getInt("Level")) * (lowGrowthFuel() ? 0.5 : 1));
    }

    public CompoundTag stationState() {
        if (growth == null || followerInstance != null || temporaryFollower) return null;
        CompoundTag state = growth.copy();
        state.putFloat("Health", getHealth());
        state.put("Cargo", cargo.saveSlots());
        return state;
    }

    public void applyStationState(CompoundTag state) {
        growth.putInt("Fuel", state.getInt("Fuel"));
        setHealth(state.getFloat("Health"));
        growth.put("Cargo", state.getList("Cargo", Tag.TAG_COMPOUND).copy());
        cargo.clearContent();
        cargo.loadSlots(growth.getList("Cargo", Tag.TAG_COMPOUND));
        syncGrowthAttributes();
    }

    private CompoundTag growthSnapshot() {
        CompoundTag state = growth.copy();
        com.piranport.skill.SkillCooldowns.transfer(getPersistentData(), state, level().getGameTime());
        state.putFloat("Health", getHealth());
        state.put("Cargo", cargo.saveSlots());
        return state;
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        if (growth != null && level() instanceof ServerLevel serverLevel && !isRemoved()) {
            if (com.piranport.dungeon.instance.DungeonNodeBoundary.applies(serverLevel) && followerInstance != null) {
                setHealth(1);
                com.piranport.npc.follower.DungeonFollowerManager.retreatToAnchor(this, serverLevel);
                return;
            }
            recallGrowthAircraft();
            CompoundTag state = growthSnapshot();
            state.putFloat("Health", 1);
            state.putDouble("Affection", Math.max(0, state.getDouble("Affection") - 10));
            var core = spawnAtLocation(ShipGirlCoreItem.stack(state, growthEnchantments));
            if (core != null) {
                core.setUnlimitedLifetime();
                com.piranport.npc.follower.DeployedFollowers.get(serverLevel.getServer()).remove(getUUID());
                discard();
                return;
            }
        }
        super.die(source);
    }

    public boolean recall(ServerPlayer player) {
        if (cargo == null || !cargo.stillValid(player) || player.isSpectator()) return false;
        return packCore(player);
    }

    public boolean packCore(ServerPlayer player) {
        if (growth == null || !isAlive() || !player.getUUID().equals(getFollowerOwner())) return false;
        recallGrowthAircraft();
        ItemStack core = ShipGirlCoreItem.stack(growthSnapshot(), growthEnchantments);
        if (!player.getInventory().add(core)) player.drop(core, false);
        com.piranport.npc.follower.DeployedFollowers.get(player.server).remove(getUUID());
        discard();
        return true;
    }

    private InteractionResult interactRaisedFollower(Player player, ItemStack held) {
        if (player.isSpectator()) return InteractionResult.PASS;
        if (held.isEmpty()) {
            cargo.refundTo(player);
            if (player.isShiftKeyDown()) cycleOrder(player);
            else ((ServerPlayer) player).openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inventory, viewer) -> new ShipGirlMenu(id, inventory, cargo, this), getDisplayName()),
                    buf -> {});
            return InteractionResult.SUCCESS;
        }
        if (held.getItem() instanceof com.piranport.item.SkinCoreItem core) {
            int id = core.getSkinId();
            if (id <= 0 || id != character.alternative() || unlocked(id)) return InteractionResult.FAIL;
            growth.putIntArray("UnlockedSkins", new int[]{character.skin(), id});
            switchAppearance();
        } else if (held.is(ModItems.OATH_RING.get())) {
            if (growth.getBoolean("Oath") || growth.getDouble("Affection") < 100) return InteractionResult.FAIL;
            growth.putBoolean("Oath", true);
            entityData.set(DATA_OATH, true);
            com.piranport.registry.ModSounds.playOathVoice(player, character.skin());
        } else if (held.is(Items.IRON_INGOT) || held.is(ModItems.ALUMINUM_INGOT.get())) {
            if (getHealth() >= getMaxHealth()) return InteractionResult.FAIL;
            heal(10);
        } else {
            if (level().dimension().equals(Level.OVERWORLD)) {
                int current = growth.getInt("Fuel");
                ShipFuel refill = ShipFuel.plan(held.copyWithCount(1), character.hull().fuelCapacity() - current);
                if (refill != null) {
                    if (refill.points() == 0) return InteractionResult.FAIL;
                    if (!player.getAbilities().instabuild && !refill.consume(held, player, remaining -> {
                        player.setItemInHand(InteractionHand.MAIN_HAND, remaining);
                        return true;
                    })) return InteractionResult.FAIL;
                    growth.putInt("Fuel", current + refill.points());
                    return InteractionResult.SUCCESS;
                }
            }
            if (!applyFood(player, held)) return InteractionResult.PASS;
        }
        if (!player.getAbilities().instabuild) held.shrink(1);
        return InteractionResult.SUCCESS;
    }

    public boolean canDine(ServerPlayer player) {
        return ModEquipmentConfig.FOLLOWERS_ENABLED.get() && growth != null && !temporaryFollower && isAlive() && level() == player.level()
                && player.isAlive() && !player.isSpectator() && player.getUUID().equals(getFollowerOwner())
                && !isFollowingOrder() && getTarget() == null;
    }

    /** 直接投喂和用餐共用结算，食物由各自的来源扣除。 */
    public boolean applyFood(Player player, ItemStack stack) {
        var food = stack.getFoodProperties(player);
        if (food == null || growth == null || stack.isEmpty()) return false;
        addGrowthRapport(food.saturation() * 0.02);
        heal((float) Math.ceil(food.nutrition() + food.saturation() / 2));
        return true;
    }

    public boolean isSmallEscort() {
        return switch (getSkinVariant()) {
            case 5, 6, 7, 8, 9, 12, 13, 14, 15, 19, 21, 22 -> true;
            default -> false;
        };
    }

    public void steerFollowerTo(net.minecraft.world.phys.Vec3 target, double speed) {
        if (!isInWater()) {
            getNavigation().moveTo(target.x, target.y, target.z, speed);
            return;
        }
        getNavigation().stop();
        var direction = target.subtract(position()).multiply(1, 0, 1).normalize();
        var movement = direction.scale(getAttributeValue(Attributes.MOVEMENT_SPEED) * speed);
        ShipMovement.setHorizontalVelocity(this, movement);
    }

    public void configureTemporary(UUID owner, float scale, int[] equipment) {
        followerOwner = owner;
        orderPlayerUuid = owner;
        orderMode = OrderMode.FOLLOW;
        temporaryFollower = true;
        followerDamageScale = scale;
        equipmentSlots = equipment.clone();
    }

    public void attachToDungeon(UUID instance, net.minecraft.core.GlobalPos anchor, long tick) {
        followerOwner = getFollowerOwner();
        followerInstance = instance;
        followerAnchor = anchor;
        followerLastPresent = tick;
    }

    public void detachFromDungeon() {
        followerInstance = null;
        followerAnchor = null;
        followerLastPresent = 0;
    }

    private void collectForOwner(ServerLevel level) {
        Player owner = getOrderPlayer();
        if (owner == null || !owner.isAlive()) return;
        for (var drop : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                getBoundingBox().inflate(1.2), item -> item.isAlive() && !item.hasPickUpDelay()
                        && (item.getOwner() == null || item.getOwner() == owner))) {
            ItemStack stack = drop.getItem();
            owner.getInventory().add(stack);
            if (stack.isEmpty()) drop.discard();
            else drop.setItem(stack);
        }
    }

    private void collectGrowthSupplies(ServerLevel level) {
        for (var drop : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                getBoundingBox().inflate(1.2), item -> item.isAlive() && !item.hasPickUpDelay() && item.getOwner() == null)) {
            ItemStack rest = cargo.storeSupply(drop.getItem());
            if (rest.isEmpty()) drop.discard();
            else drop.setItem(rest);
        }
    }

    public void setFollowerRoles(Collection<String> roles) {
        followerRoles.clear();
        followerRoles.addAll(roles);
    }

    public int getRapport() {
        return entityData.get(DATA_RAPPORT);
    }

    public int[] getEquipmentSlots() {
        return equipmentSlots.clone();
    }

    public int getEquipmentSlot(int index) {
        if (index >= 0 && index < equipmentSlots.length) {
            return equipmentSlots[index];
        }
        return -1;
    }

    public void setEquipmentSlot(int index, int itemId) {
        if (index >= 0 && index < equipmentSlots.length) {
            equipmentSlots[index] = itemId;
        }
    }

    public void setSkinVariant(int skinVariant) {
        entityData.set(DATA_SKIN_VARIANT, clampSkinVariant(skinVariant));
    }

    private int pickDefaultSkinVariant() {
        return DEFAULT_SKIN_VARIANTS[Math.floorMod(getUUID().hashCode(), DEFAULT_SKIN_VARIANTS.length)];
    }

    private static int clampSkinVariant(int skinVariant) {
        if (skinVariant == KITCHEN_GODDESS_VARIANT) {
            return skinVariant;
        }
        if (skinVariant < FIRST_SHIPGIRL_SKIN || skinVariant > LAST_SHIPGIRL_SKIN) {
            return FIRST_SHIPGIRL_SKIN;
        }
        return skinVariant;
    }

    /**
     * 对空索敌入口：返回范围内最近的敌方（深海自主）飞机。
     *
     * <p>WHY 需要独立入口：{@code AircraftEntity} 不是 {@link LivingEntity}，
     * 原版 targetSelector / {@code setTarget} 无法把它设为目标。随从舰娘承担
     * 防空职能时只能自己扫描飞机，再交给 {@code ShipGirlCombatGoal} 的对空分支开火。
     * 玩家所属飞机（ownerUUID != null）是友军，不由本方法返回。
     */
    @Nullable
    public AircraftEntity findHostileAircraft(double range) {
        if (level().isClientSide()) return null;
        return level().getEntitiesOfClass(AircraftEntity.class,
                        getBoundingBox().inflate(range),
                        aircraft -> aircraft.isAlive() && aircraft.isAutonomous() && !aircraft.isFollowerAircraft()
                                && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(this, aircraft)
                                && distanceToSqr(aircraft) <= range * range)
                .stream()
                .min(java.util.Comparator.comparingDouble(this::distanceTo))
                .orElse(null);
    }

    public boolean isFollowingOrder() {
        return orderMode == OrderMode.FOLLOW;
    }

    private boolean isHoldingPositionOrder() {
        return orderMode == OrderMode.HOLD_POSITION;
    }

    boolean isPatrolOrder() {
        return orderMode == OrderMode.PATROL;
    }

    private Player getOrderPlayer() {
        if (!(level() instanceof ServerLevel serverLevel) || orderPlayerUuid == null) {
            return null;
        }
        return serverLevel.getPlayerByUUID(orderPlayerUuid);
    }

    private Component orderModeName() {
        return Component.translatable(orderMode.translationKey);
    }

    // --- Interaction ---

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (!ModEquipmentConfig.FOLLOWERS_ENABLED.get() || hand != InteractionHand.MAIN_HAND || temporaryFollower || !isRaisedFollower()
                || !player.getUUID().equals(getFollowerOwner())) return InteractionResult.CONSUME;
        return interactRaisedFollower(player, player.getItemInHand(hand));
    }

    private void cycleOrder(Player player) {
        if (orderMode == OrderMode.PATROL) {
            orderMode = OrderMode.FOLLOW;
            orderPlayerUuid = player.getUUID();
            followerOwner = player.getUUID();
            orderHomePos = blockPosition();
        } else if (orderMode == OrderMode.FOLLOW) {
            orderMode = OrderMode.HOLD_POSITION;
            orderPlayerUuid = null;
            orderHomePos = blockPosition();
            getNavigation().stop();
        } else {
            orderMode = OrderMode.PATROL;
            orderPlayerUuid = null;
            orderHomePos = null;
            if (isRaisedFollower()) {
                getNavigation().stop();
                setTarget(null);
            }
        }

        player.sendSystemMessage(Component.translatable(
                "message.piranportr.ship_girl_order_set", orderModeName()));
    }

    // --- Don't retaliate against players ---

    // NOTE: 故意不加 HurtByTargetGoal —— ShipGirl 不应还手打玩家
    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!ModEquipmentConfig.FOLLOWERS_ENABLED.get()) return false;
        if (source.getEntity() instanceof Player) {
            setTarget(null);
        }
        return super.hurt(source, amount);
    }

    // --- Rendering ---

    @Override
    public boolean isCurrentlyGlowing() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distSq) {
        return false;
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (growth != null) {
            tag.put("ShipGirlGrowth", growthSnapshot());
            ItemEnchantments.CODEC.encodeStart(registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                    growthEnchantments).result().ifPresent(value -> tag.put("ShipGirlEnchantments", value));
        }
        if (followerOwner != null) tag.putUUID("FollowerOwner", followerOwner);
        if (followerInstance != null) tag.putUUID("FollowerInstance", followerInstance);
        if (followerAnchor != null) net.minecraft.core.GlobalPos.CODEC
                .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, followerAnchor).result()
                .ifPresent(value -> tag.put("FollowerAnchor", value));
        tag.putLong("FollowerLastPresent", followerLastPresent);
        tag.putBoolean("TemporaryFollower", temporaryFollower);
        tag.putFloat("FollowerDamageScale", followerDamageScale);
        tag.putString("OrderMode", orderMode.name());
        tag.putInt("SkinVariant", getSkinVariant());
        net.minecraft.nbt.ListTag roleList = new net.minecraft.nbt.ListTag();
        for (String role : followerRoles) {
            roleList.add(net.minecraft.nbt.StringTag.valueOf(role));
        }
        tag.put("FollowerRoles", roleList);
        int[] slots = getEquipmentSlots();
        if (slots.length > 0) {
            net.minecraft.nbt.ListTag slotList = new net.minecraft.nbt.ListTag();
            for (int slot : slots) {
                slotList.add(net.minecraft.nbt.IntTag.valueOf(slot));
            }
            tag.put("EquipmentSlots", slotList);
        }
        if (orderPlayerUuid != null) {
            tag.putUUID("OrderPlayer", orderPlayerUuid);
        }
        if (orderHomePos != null) {
            tag.putInt("OrderHomeX", orderHomePos.getX());
            tag.putInt("OrderHomeY", orderHomePos.getY());
            tag.putInt("OrderHomeZ", orderHomePos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ShipGirlGrowth")) {
            growth = tag.getCompound("ShipGirlGrowth");
            character = ShipGirlRoster.byId(growth.getString("Character"));
            entityData.set(DATA_OATH, character != null && growth.getBoolean("Oath"));
            if (tag.contains("ShipGirlEnchantments")) {
                growthEnchantments = ItemEnchantments.CODEC.parse(
                        registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                        tag.get("ShipGirlEnchantments")).result().orElse(ItemEnchantments.EMPTY);
            }
        }
        followerOwner = tag.hasUUID("FollowerOwner") ? tag.getUUID("FollowerOwner") : null;
        followerInstance = tag.hasUUID("FollowerInstance") ? tag.getUUID("FollowerInstance") : null;
        followerAnchor = tag.contains("FollowerAnchor") ? net.minecraft.core.GlobalPos.CODEC
                .parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("FollowerAnchor")).result().orElse(null) : null;
        followerLastPresent = tag.getLong("FollowerLastPresent");
        temporaryFollower = tag.getBoolean("TemporaryFollower");
        followerDamageScale = tag.contains("FollowerDamageScale") ? tag.getFloat("FollowerDamageScale") : 1;
        if (tag.contains("OrderMode")) {
            try {
                orderMode = OrderMode.valueOf(tag.getString("OrderMode"));
            } catch (IllegalArgumentException ignored) {
                orderMode = OrderMode.PATROL;
            }
        }
        if (tag.contains("SkinVariant")) {
            setSkinVariant(tag.getInt("SkinVariant"));
        }
        followerRoles.clear();
        if (tag.contains("FollowerRoles", Tag.TAG_LIST)) {
            net.minecraft.nbt.ListTag roleList = tag.getList("FollowerRoles", Tag.TAG_STRING);
            for (int i = 0; i < roleList.size(); i++) {
                followerRoles.add(roleList.getString(i));
            }
        }
        if (tag.contains("EquipmentSlots", Tag.TAG_LIST)) {
            net.minecraft.nbt.ListTag slotList = tag.getList("EquipmentSlots", Tag.TAG_INT);
            equipmentSlots = new int[Math.max(3, Math.min(slotList.size(), 8))];
            int len = Math.min(slotList.size(), equipmentSlots.length);
            for (int i = 0; i < len; i++) {
                equipmentSlots[i] = slotList.getInt(i);
            }
        }
        orderPlayerUuid = tag.hasUUID("OrderPlayer") ? tag.getUUID("OrderPlayer") : null;
        if (tag.contains("OrderHomeX") && tag.contains("OrderHomeY") && tag.contains("OrderHomeZ")) {
            orderHomePos = new BlockPos(
                    tag.getInt("OrderHomeX"),
                    tag.getInt("OrderHomeY"),
                    tag.getInt("OrderHomeZ"));
        } else {
            orderHomePos = null;
        }
        if (character != null) {
            restoreAppearance();
            loadGrowthCargo();
            syncGrowthAttributes();
            addGrowthRapport(0);
        }
    }

    private static class FollowOrderGoal extends Goal {
        private final ShipGirlEntity shipGirl;
        private final double speedModifier;
        private final float stopDistance;
        private final float startDistance;
        private Player owner;

        FollowOrderGoal(ShipGirlEntity shipGirl, double speedModifier,
                        float stopDistance, float startDistance) {
            this.shipGirl = shipGirl;
            this.speedModifier = speedModifier;
            this.stopDistance = stopDistance;
            this.startDistance = startDistance;
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!shipGirl.isFollowingOrder() || shipGirl.getTarget() != null) return false;
            Player player = shipGirl.getOrderPlayer();
            if (player == null || player.isSpectator() || !player.isAlive()) return false;
            if (shipGirl.distanceToSqr(player) < startDistance * startDistance) return false;
            owner = player;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return owner != null
                    && shipGirl.isFollowingOrder()
                    && shipGirl.getTarget() == null
                    && owner.isAlive()
                    && !owner.isSpectator()
                    && shipGirl.distanceToSqr(owner) > stopDistance * stopDistance;
        }

        @Override
        public void stop() {
            owner = null;
            shipGirl.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (owner == null) return;
            shipGirl.getLookControl().setLookAt(owner, 30.0f, 30.0f);
            if (shipGirl.getFollowerInstance() != null) {
                shipGirl.steerFollowerTo(owner.position(), speedModifier);
            } else {
                shipGirl.getNavigation().moveTo(owner, speedModifier);
            }
        }
    }

    private static class HoldPositionGoal extends Goal {
        private final ShipGirlEntity shipGirl;
        private final double speedModifier;

        HoldPositionGoal(ShipGirlEntity shipGirl, double speedModifier) {
            this.shipGirl = shipGirl;
            this.speedModifier = speedModifier;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return shipGirl.isHoldingPositionOrder() && shipGirl.getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void tick() {
            BlockPos home = shipGirl.orderHomePos;
            if (home == null || shipGirl.distanceToSqr(home.getX() + 0.5, home.getY(), home.getZ() + 0.5) <= 4.0) {
                shipGirl.getNavigation().stop();
                return;
            }
            shipGirl.getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, speedModifier);
        }
    }
}
