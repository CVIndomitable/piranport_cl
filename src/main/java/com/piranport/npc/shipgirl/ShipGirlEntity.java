package com.piranport.npc.shipgirl;

import com.piranport.advancement.ModAdvancements;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.ai.ShipMovement;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.item.ShipFuel;
import com.piranport.registry.ModItems;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Friendly ship girl NPC. Can be interacted with for basic status dialog.
 * Optionally fights deep ocean enemies when combat AI is enabled.
 */
public class ShipGirlEntity extends PathfinderMob implements Merchant {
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
    private static final int MAX_RAPPORT = 100;
    private static final int BRANCH_RECON = 1;
    private static final int BRANCH_MAINTENANCE = 1 << 1;
    private static final int BRANCH_DRILL = 1 << 2;
    private static final int BRANCH_AIR_COVER = 1 << 3;
    private static final int BRANCH_BEACON_RESEARCH = 1 << 4;
    private static final int BRANCH_ALLIANCE_SUPPLY = 1 << 5;
    private static final int[] BRANCH_FLAGS = {
            BRANCH_RECON,
            BRANCH_MAINTENANCE,
            BRANCH_DRILL,
            BRANCH_AIR_COVER,
            BRANCH_BEACON_RESEARCH,
            BRANCH_ALLIANCE_SUPPLY
    };

    private enum OrderMode {
        PATROL("message.piranport.ship_girl_order_mode_patrol"),
        FOLLOW("message.piranport.ship_girl_order_mode_follow"),
        HOLD_POSITION("message.piranport.ship_girl_order_mode_hold");

        private final String translationKey;

        OrderMode(String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private enum QuestStage {
        INTEL("message.piranport.ship_girl_quest_stage_intel"),
        PREPARATION("message.piranport.ship_girl_quest_stage_preparation"),
        CALIBRATION("message.piranport.ship_girl_quest_stage_calibration"),
        COMPLETE("message.piranport.ship_girl_quest_stage_complete");

        private final String translationKey;

        QuestStage(String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private enum FollowUpStage {
        FLAGSHIP_DEBRIEF("message.piranport.ship_girl_followup_stage_flagship"),
        BEACON_STABILIZATION("message.piranport.ship_girl_followup_stage_beacon"),
        ALLIANCE_CONTACT("message.piranport.ship_girl_followup_stage_alliance"),
        COMPLETE("message.piranport.ship_girl_followup_stage_complete");

        private final String translationKey;

        FollowUpStage(String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private static final String[] DIALOGUE_KEYS = {
            "message.piranport.ship_girl_greet",
            "message.piranport.ship_girl_patrol",
            "message.piranport.ship_girl_abyssal",
            "message.piranport.ship_girl_supplies"
    };

    private static final String[] INTEL_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_intel_1",
            "message.piranport.ship_girl_dialogue_intel_2"
    };

    private static final String[] PREPARATION_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_preparation_1",
            "message.piranport.ship_girl_dialogue_preparation_2"
    };

    private static final String[] CALIBRATION_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_calibration_1",
            "message.piranport.ship_girl_dialogue_calibration_2"
    };

    private static final String[] COMPLETE_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_complete_1",
            "message.piranport.ship_girl_dialogue_complete_2"
    };

    private static final String[] FOLLOWUP_FLAGSHIP_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_followup_flagship_1",
            "message.piranport.ship_girl_dialogue_followup_flagship_2",
            "message.piranport.ship_girl_dialogue_followup_flagship_3"
    };

    private static final String[] FOLLOWUP_BEACON_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_followup_shard_1",
            "message.piranport.ship_girl_dialogue_followup_shard_2",
            "message.piranport.ship_girl_dialogue_followup_shard_3"
    };

    private static final String[] FOLLOWUP_ALLIANCE_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_followup_alliance_1",
            "message.piranport.ship_girl_dialogue_followup_alliance_2",
            "message.piranport.ship_girl_dialogue_followup_alliance_3"
    };

    private static final String[] BRANCH_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_branch_1",
            "message.piranport.ship_girl_dialogue_branch_2",
            "message.piranport.ship_girl_dialogue_branch_3",
            "message.piranport.ship_girl_dialogue_branch_4"
    };

    private static final String[] BRANCH_COMPLETE_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_branch_complete_1",
            "message.piranport.ship_girl_dialogue_branch_complete_2"
    };

    private static final String[] HIGH_RAPPORT_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_rapport_1",
            "message.piranport.ship_girl_dialogue_rapport_2",
            "message.piranport.ship_girl_dialogue_rapport_3"
    };

    private static final String[] FACTION_J_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_j_1",
            "message.piranport.ship_girl_dialogue_faction_j_2",
            "message.piranport.ship_girl_dialogue_faction_j_3"
    };

    private static final String[] FACTION_C_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_c_1",
            "message.piranport.ship_girl_dialogue_faction_c_2",
            "message.piranport.ship_girl_dialogue_faction_c_3"
    };

    private static final String[] FACTION_G_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_g_1",
            "message.piranport.ship_girl_dialogue_faction_g_2",
            "message.piranport.ship_girl_dialogue_faction_g_3"
    };

    private static final String[] FACTION_I_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_i_1",
            "message.piranport.ship_girl_dialogue_faction_i_2",
            "message.piranport.ship_girl_dialogue_faction_i_3"
    };

    private static final String[] FACTION_E_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_e_1",
            "message.piranport.ship_girl_dialogue_faction_e_2",
            "message.piranport.ship_girl_dialogue_faction_e_3"
    };

    private static final String[] FACTION_F_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_f_1",
            "message.piranport.ship_girl_dialogue_faction_f_2",
            "message.piranport.ship_girl_dialogue_faction_f_3"
    };

    private static final String[] FACTION_U_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_u_1",
            "message.piranport.ship_girl_dialogue_faction_u_2",
            "message.piranport.ship_girl_dialogue_faction_u_3"
    };

    private boolean combatAiEnabled = true;
    private OrderMode orderMode = OrderMode.PATROL;
    private UUID orderPlayerUuid = null;
    private BlockPos orderHomePos = null;
    private Player tradingPlayer = null;
    private MerchantOffers offers = null;
    private int tradeXp = 0;
    private QuestStage questStage = QuestStage.INTEL;
    private FollowUpStage followUpStage = FollowUpStage.FLAGSHIP_DEBRIEF;
    private int rapport = 0;
    private int branchMask = 0;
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
        this.goalSelector.addGoal(5, new PatrolStrollGoal(this, 0.8));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        // Target deep ocean enemies — runtime-gated by combatAiEnabled
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(
                this, LivingEntity.class, 10, true, false,
                e -> e instanceof AbstractDeepOceanEntity) {
            @Override
            public boolean canUse() {
                return followerInstance == null && isCombatAiEnabled() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return followerInstance == null && isCombatAiEnabled() && super.canContinueToUse();
            }
        });
    }

    @Override
    public void aiStep() {
        if (growth != null && !level().isClientSide() && tickCount % 24000 == 0) addGrowthRapport(0.01);
        if (level() instanceof ServerLevel serverLevel && followerInstance != null) {
            com.piranport.npc.follower.DungeonFollowerManager.tickFollower(this, serverLevel);
            if (isRemoved()) return;
            if (temporaryFollower && tickCount % 5 == 0) collectForOwner(serverLevel);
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
        entityData.set(DATA_OATH, growth.getBoolean("Oath"));
        growthEnchantments = enchantments;
        setUUID(data.getUUID("Identity"));
        followerOwner = data.getUUID("Owner");
        orderPlayerUuid = followerOwner;
        orderMode = OrderMode.FOLLOW;
        setSkinVariant(character.skin());
        setCustomName(Component.translatable("shipgirl.piranport." + character.id()));
        setCombatAiEnabled(true);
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
            float bonus = switch (getSkinVariant()) {
                case 18, 22, 23 -> 0.20F;
                default -> 0.10F;
            };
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
                    if (!rest.isEmpty()) spawnAtLocation(rest);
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
            owner.displayClientMessage(Component.translatable("message.piranport.shipgirl_low_fuel", getDisplayName()), true);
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
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(ratio > 1.50 ? 0 : 0.30 * speed * (lowGrowthFuel() ? 0.5 : 1));
    }

    private CompoundTag growthSnapshot() {
        CompoundTag state = growth.copy();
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
            if (player.isShiftKeyDown()) cycleOrder(player);
            else ((ServerPlayer) player).openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inventory, viewer) -> new ShipGirlMenu(id, inventory, cargo, this), getDisplayName()),
                    buf -> {});
            return InteractionResult.SUCCESS;
        }
        if (held.is(ModItems.OATH_RING.get())) {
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
            var food = held.getFoodProperties(player);
            if (food == null) return InteractionResult.PASS;
            addGrowthRapport(food.saturation() * 0.02);
            heal((float) Math.ceil(food.nutrition() + food.saturation() / 2));
        }
        if (!player.getAbilities().instabuild) held.shrink(1);
        return InteractionResult.SUCCESS;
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

    public boolean isCombatAiEnabled() {
        return combatAiEnabled;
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
        if (!combatAiEnabled || level().isClientSide()) return null;
        return level().getEntitiesOfClass(AircraftEntity.class,
                        getBoundingBox().inflate(range),
                        aircraft -> aircraft.isAlive() && aircraft.isAutonomous() && !aircraft.isFollowerAircraft()
                                && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(this, aircraft)
                                && distanceToSqr(aircraft) <= range * range)
                .stream()
                .min(java.util.Comparator.comparingDouble(this::distanceTo))
                .orElse(null);
    }

    public void setCombatAiEnabled(boolean enabled) {
        this.combatAiEnabled = enabled;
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
        if (temporaryFollower || getFollowerOwner() != null && !player.getUUID().equals(getFollowerOwner())) {
            return InteractionResult.CONSUME;
        }
        if (!level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
            ItemStack held = player.getItemInHand(hand);
            if (growth != null) return interactRaisedFollower(player, held);
            if (player.isShiftKeyDown()) {
                setCombatAiEnabled(!isCombatAiEnabled());
                player.sendSystemMessage(Component.translatable(isCombatAiEnabled()
                        ? "message.piranport.ship_girl_combat_on"
                        : "message.piranport.ship_girl_combat_off"));
            } else if (held.is(ModItems.RICHELIEU_COMMAND_SWORD.get())) {
                cycleOrder(player);
            } else if (held.is(Items.BOOK)) {
                handleAbyssalReport(player, held);
            } else if (held.is(ModItems.REPAIR_KIT.get())) {
                handleRepairKit(player, held);
            } else if (held.getItem() instanceof com.piranport.dungeon.key.DungeonKeyItem) {
                handleDungeonKey(player, held);
            } else if (held.is(ModItems.EXP_SHELL.get())) {
                handleDrillBranch(player, held);
            } else if (held.is(ModItems.FUEL.get())) {
                handleAirCoverBranch(player, held);
            } else if (isRawAluminum(held) && expectsRawAluminum()) {
                handleRawAluminum(player, held);
            } else if (isNationalFlag(held)) {
                handleNationalFlag(player, held);
            } else if (held.is(ModItems.FUEL.get())) {
                acceptSupply(player, held);
            } else {
                sendDialogue(player);
                sendStatus(player);
                sendQuestHint(player);
                setTradingPlayer(player);
                openTradingScreen(player, Component.translatable("entity.piranport.ship_girl"), 1);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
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
                "message.piranport.ship_girl_order_set", orderModeName()));
    }

    private void sendDialogue(Player player) {
        String key;
        if (!combatAiEnabled) {
            key = "message.piranport.ship_girl_dialogue_combat_off";
        } else if (orderMode == OrderMode.FOLLOW) {
            key = "message.piranport.ship_girl_dialogue_follow";
        } else if (orderMode == OrderMode.HOLD_POSITION) {
            key = "message.piranport.ship_girl_dialogue_hold";
        } else {
            String[] narrativeDialogues = narrativeDialogueKeys(player);
            String[] skinDialogues = skinFactionDialogueKeys();
            if (rapport >= 80 && random.nextFloat() < 0.24f) {
                key = pick(HIGH_RAPPORT_DIALOGUE_KEYS);
            } else if (skinDialogues.length > 0 && random.nextFloat() < 0.30f) {
                key = pick(skinDialogues);
            } else if (random.nextFloat() < 0.72f) {
                key = pick(narrativeDialogues);
            } else {
                key = pick(DIALOGUE_KEYS);
            }
        }
        player.sendSystemMessage(Component.translatable(key));
    }

    private String[] narrativeDialogueKeys(Player player) {
        if (questStage != QuestStage.COMPLETE) {
            return switch (questStage) {
                case INTEL -> INTEL_DIALOGUE_KEYS;
                case PREPARATION -> PREPARATION_DIALOGUE_KEYS;
                case CALIBRATION -> CALIBRATION_DIALOGUE_KEYS;
                case COMPLETE -> COMPLETE_DIALOGUE_KEYS;
            };
        }

        if (followUpStage == FollowUpStage.FLAGSHIP_DEBRIEF) {
            if (player instanceof ServerPlayer serverPlayer
                    && ModAdvancements.has(serverPlayer, "story/defeat_abyssal_flagship")) {
                return FOLLOWUP_FLAGSHIP_DIALOGUE_KEYS;
            }
            return COMPLETE_DIALOGUE_KEYS;
        }
        if (followUpStage == FollowUpStage.BEACON_STABILIZATION) {
            return FOLLOWUP_BEACON_DIALOGUE_KEYS;
        }
        if (followUpStage == FollowUpStage.ALLIANCE_CONTACT) {
            return FOLLOWUP_ALLIANCE_DIALOGUE_KEYS;
        }
        if (completedBranchCount() >= BRANCH_FLAGS.length) {
            return BRANCH_COMPLETE_DIALOGUE_KEYS;
        }
        return BRANCH_DIALOGUE_KEYS;
    }

    private String[] skinFactionDialogueKeys() {
        return switch (getSkinVariant()) {
            case 4, 8, 9, 11, 13 -> FACTION_J_DIALOGUE_KEYS;
            case 5, 6, 7, 14, 15 -> FACTION_C_DIALOGUE_KEYS;
            case 12, 17 -> FACTION_G_DIALOGUE_KEYS;
            case 10, 16 -> FACTION_I_DIALOGUE_KEYS;
            case 18, 22 -> FACTION_E_DIALOGUE_KEYS;
            case 19 -> FACTION_F_DIALOGUE_KEYS;
            case 20, 21 -> FACTION_U_DIALOGUE_KEYS;
            default -> new String[0];
        };
    }

    private String pick(String[] keys) {
        return keys[random.nextInt(keys.length)];
    }

    private void sendStatus(Player player) {
        player.sendSystemMessage(Component.translatable(
                "message.piranport.ship_girl_status",
                orderModeName(),
                Component.translatable(isCombatAiEnabled()
                        ? "message.piranport.ship_girl_status_combat_on"
                        : "message.piranport.ship_girl_status_combat_off"),
                Math.round(getHealth()),
                Math.round(getMaxHealth()),
                rapport,
                rapportTierName()));
    }

    private void sendQuestHint(Player player) {
        if (questStage == QuestStage.COMPLETE) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_followup_status",
                    Component.translatable(followUpStage.translationKey)));
            if (isBranchReady()) {
                player.sendSystemMessage(Component.translatable(
                        "message.piranport.ship_girl_branch_status",
                        completedBranchCount(),
                        BRANCH_FLAGS.length));
            }
        } else {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_quest_status",
                    Component.translatable(questStage.translationKey)));
        }
    }

    private void handleAbyssalReport(Player player, ItemStack held) {
        if (questStage == QuestStage.INTEL) {
            consumeOne(player, held);
            giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), 1));
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 120, 0));
            questStage = QuestStage.PREPARATION;
            if (player instanceof ServerPlayer serverPlayer) {
                ModAdvancements.award(serverPlayer, "story/turn_in_intel");
                ModAdvancements.award(serverPlayer, "story/ship_girl_story_intel");
            }
            addRapport(player, 10);
            player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_quest_intel_done"));
            playQuestFeedback(player, ParticleTypes.ENCHANT, 24, 1.15f);
            return;
        }
        if (questStage == QuestStage.COMPLETE && followUpStage == FollowUpStage.FLAGSHIP_DEBRIEF) {
            handleFlagshipDebrief(player, held);
            return;
        }
        if (isBranchReady()) {
            handleReconBranch(player, held);
            return;
        }
        completeIntelTurnIn(player, held);
    }

    private void handleRepairKit(Player player, ItemStack held) {
        if (isBranchReady()) {
            handleMaintenanceBranch(player, held);
            return;
        }
        if (questStage != QuestStage.PREPARATION) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_quest_not_ready",
                    Component.translatable(questStage.translationKey)));
            playNoSound(player);
            return;
        }

        consumeOne(player, held);
        heal(18.0f);
        addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 8, 1));
        giveOrDrop(player, new ItemStack(ModItems.FUEL.get(), 3));
        questStage = QuestStage.CALIBRATION;
        addRapport(player, 10);
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/ship_girl_story_preparation");
        }
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_quest_preparation_done"));
        playQuestFeedback(player, ParticleTypes.HAPPY_VILLAGER, 18, 1.25f);
    }

    /**
     * 交付副本钥匙完成校准：QuestStage 状态机里唯一把 {@code questStage} 推到 COMPLETE 的入口，
     * 也是所有 FollowUpStage 分支的闸门（见 isReadyForFollowUp）。消耗品口径为副本钥匙。
     */
    private void handleDungeonKey(Player player, ItemStack held) {
        if (questStage != QuestStage.CALIBRATION) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_quest_not_ready",
                    Component.translatable(questStage.translationKey)));
            playNoSound(player);
            return;
        }

        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1));
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), 2));
        giveOrDrop(player, new ItemStack(ModItems.FLAG_J.get(), 1));
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 20 * 90, 0));
        questStage = QuestStage.COMPLETE;
        addRapport(player, 15);
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/ship_girl_story_complete");
        }
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_quest_complete"));
        playQuestFeedback(player, ParticleTypes.FIREWORK, 36, 1.45f);
    }

    private void handleFlagshipDebrief(Player player, ItemStack held) {
        if (player instanceof ServerPlayer serverPlayer
                && !ModAdvancements.has(serverPlayer, "story/defeat_abyssal_flagship")) {
            player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_followup_need_flagship"));
            playNoSound(player);
            return;
        }

        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), 2));
        giveOrDrop(player, new ItemStack(ModItems.FUEL.get(), 4));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 180, 0));
        followUpStage = FollowUpStage.BEACON_STABILIZATION;
        addRapport(player, 12);
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/ship_girl_story_flagship_debrief");
        }
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_followup_flagship_done"));
        playQuestFeedback(player, ParticleTypes.SOUL_FIRE_FLAME, 30, 1.2f);
    }

    private void handleRawAluminum(Player player, ItemStack held) {
        if (isBranchReady()) {
            handleBeaconResearchBranch(player, held);
            return;
        }
        if (!isReadyForFollowUp(player, FollowUpStage.BEACON_STABILIZATION)) {
            return;
        }

        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.REPAIR_KIT.get(), 1));
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), 2));
        player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 20 * 120, 0));
        followUpStage = FollowUpStage.ALLIANCE_CONTACT;
        addRapport(player, 12);
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/ship_girl_story_shard_stabilization");
        }
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_followup_shard_done"));
        playQuestFeedback(player, ParticleTypes.REVERSE_PORTAL, 34, 0.9f);
    }

    private void handleNationalFlag(Player player, ItemStack held) {
        if (isBranchReady()) {
            handleAllianceSupplyBranch(player, held);
            return;
        }
        if (!isReadyForFollowUp(player, FollowUpStage.ALLIANCE_CONTACT)) {
            return;
        }

        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1));
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), 3));
        giveOrDrop(player, new ItemStack(ModItems.FUEL.get(), 6));
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 20 * 120, 0));
        followUpStage = FollowUpStage.COMPLETE;
        addRapport(player, 15);
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/ship_girl_story_alliance");
        }
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_followup_alliance_done"));
        playQuestFeedback(player, ParticleTypes.FIREWORK, 42, 1.55f);
    }

    private boolean isReadyForFollowUp(Player player, FollowUpStage expectedStage) {
        if (questStage != QuestStage.COMPLETE) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_quest_not_ready",
                    Component.translatable(questStage.translationKey)));
            playNoSound(player);
            return false;
        }
        if (followUpStage != expectedStage) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_followup_not_ready",
                    Component.translatable(followUpStage.translationKey)));
            playNoSound(player);
            return false;
        }
        return true;
    }

    private boolean isBranchReady() {
        return questStage == QuestStage.COMPLETE && followUpStage == FollowUpStage.COMPLETE;
    }

    /**
     * 生铝现在是很常见的材料，不能像碎片那样一持有就拦截右键交互。
     * 只有定标阶段或信标研究分支真正需要交付时才拦截；其余情况回落普通对话/交易。
     */
    private boolean expectsRawAluminum() {
        return isBranchReady()
                || (questStage == QuestStage.COMPLETE
                    && followUpStage == FollowUpStage.BEACON_STABILIZATION);
    }

    private void handleReconBranch(Player player, ItemStack held) {
        boolean first = markBranchCompleted(BRANCH_RECON);
        consumeOne(player, held);
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 180, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 20 * 60, 0));
        addRapport(player, first ? 12 : 2);
        awardBranchAdvancement(player, "story/ship_girl_branch_recon", first);
        player.sendSystemMessage(Component.translatable(first
                ? "message.piranport.ship_girl_branch_recon_done"
                : "message.piranport.ship_girl_branch_recon_repeat"));
        playQuestFeedback(player, ParticleTypes.ENCHANT, first ? 28 : 14, 1.25f);
    }

    private void handleMaintenanceBranch(Player player, ItemStack held) {
        boolean first = markBranchCompleted(BRANCH_MAINTENANCE);
        consumeOne(player, held);
        heal(first ? 24.0f : 10.0f);
        addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 10, 1));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 12, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 60, 0));
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), first ? 2 : 1));
        addRapport(player, first ? 10 : 2);
        awardBranchAdvancement(player, "story/ship_girl_branch_maintenance", first);
        player.sendSystemMessage(Component.translatable(first
                ? "message.piranport.ship_girl_branch_maintenance_done"
                : "message.piranport.ship_girl_branch_maintenance_repeat"));
        playQuestFeedback(player, ParticleTypes.HEART, first ? 24 : 10, 1.35f);
    }

    private void handleDrillBranch(Player player, ItemStack held) {
        if (!isBranchReady()) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_branch_locked",
                    Component.translatable(followUpStage.translationKey)));
            playNoSound(player);
            return;
        }
        boolean first = markBranchCompleted(BRANCH_DRILL);
        consumeOne(player, held);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 90, 0));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 90, 0));
        giveOrDrop(player, new ItemStack(ModItems.RAW_ALUMINUM.get(), first ? 10 : 4));
        addRapport(player, first ? 10 : 2);
        awardBranchAdvancement(player, "story/ship_girl_branch_drill", first);
        player.sendSystemMessage(Component.translatable(first
                ? "message.piranport.ship_girl_branch_drill_done"
                : "message.piranport.ship_girl_branch_drill_repeat"));
        playQuestFeedback(player, ParticleTypes.CRIT, first ? 26 : 12, 1.45f);
    }

    private void handleAirCoverBranch(Player player, ItemStack held) {
        if (!isBranchReady()) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_branch_locked",
                    Component.translatable(followUpStage.translationKey)));
            playNoSound(player);
            return;
        }
        boolean first = markBranchCompleted(BRANCH_AIR_COVER);
        consumeOne(player, held);
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20 * 120, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 20 * 90, 0));
        if (first) {
            giveOrDrop(player, new ItemStack(Items.BOOK, 1));
        }
        addRapport(player, first ? 10 : 2);
        awardBranchAdvancement(player, "story/ship_girl_branch_air_cover", first);
        player.sendSystemMessage(Component.translatable(first
                ? "message.piranport.ship_girl_branch_air_cover_done"
                : "message.piranport.ship_girl_branch_air_cover_repeat"));
        playQuestFeedback(player, ParticleTypes.CLOUD, first ? 30 : 12, 1.55f);
    }

    private void handleBeaconResearchBranch(Player player, ItemStack held) {
        boolean first = markBranchCompleted(BRANCH_BEACON_RESEARCH);
        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.RAW_ALUMINUM.get(), first ? 16 : 6));
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), first ? 2 : 1));
        player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 20 * 150, 0));
        addRapport(player, first ? 12 : 2);
        awardBranchAdvancement(player, "story/ship_girl_branch_shard_research", first);
        player.sendSystemMessage(Component.translatable(first
                ? "message.piranport.ship_girl_branch_shard_done"
                : "message.piranport.ship_girl_branch_shard_repeat"));
        playQuestFeedback(player, ParticleTypes.REVERSE_PORTAL, first ? 32 : 14, 0.95f);
    }

    private void handleAllianceSupplyBranch(Player player, ItemStack held) {
        boolean first = markBranchCompleted(BRANCH_ALLIANCE_SUPPLY);
        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.FUEL.get(), first ? 8 : 3));
        giveOrDrop(player, new ItemStack(ModItems.REPAIR_KIT.get(), first ? 2 : 1));
        if (first) {
            giveOrDrop(player, new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1));
        }
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 20 * 150, 0));
        addRapport(player, first ? 12 : 2);
        awardBranchAdvancement(player, "story/ship_girl_branch_alliance_supply", first);
        player.sendSystemMessage(Component.translatable(first
                ? "message.piranport.ship_girl_branch_alliance_done"
                : "message.piranport.ship_girl_branch_alliance_repeat"));
        playQuestFeedback(player, ParticleTypes.FIREWORK, first ? 36 : 16, 1.65f);
    }

    private void awardBranchAdvancement(Player player, String path, boolean firstCompletion) {
        if (firstCompletion && player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, path);
        }
    }

    private boolean markBranchCompleted(int branchFlag) {
        if ((branchMask & branchFlag) != 0) {
            return false;
        }
        branchMask |= branchFlag;
        return true;
    }

    private int completedBranchCount() {
        int count = 0;
        for (int branchFlag : BRANCH_FLAGS) {
            if ((branchMask & branchFlag) != 0) {
                count++;
            }
        }
        return count;
    }

    private void addRapport(Player player, int amount) {
        addRapport(player, amount, true);
    }

    private void addRapport(Player player, int amount, boolean notify) {
        int previous = rapport;
        rapport = Math.max(0, Math.min(MAX_RAPPORT, rapport + amount));
        entityData.set(DATA_RAPPORT, rapport);
        if (rapport <= previous) {
            return;
        }
        offers = null;
        if (notify) {
            player.sendSystemMessage(Component.translatable(
                    "message.piranport.ship_girl_rapport_gain",
                    rapport,
                    rapportTierName()));
        }
        if (rapport >= 80 && player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/ship_girl_high_rapport");
        }
    }

    private Component rapportTierName() {
        String key;
        if (rapport >= 80) {
            key = "message.piranport.ship_girl_rapport_tier_core";
        } else if (rapport >= 50) {
            key = "message.piranport.ship_girl_rapport_tier_comrade";
        } else if (rapport >= 20) {
            key = "message.piranport.ship_girl_rapport_tier_trusted";
        } else {
            key = "message.piranport.ship_girl_rapport_tier_contact";
        }
        return Component.translatable(key);
    }

    /**
     * 判断手持物是否为生铝。
     *
     * <p>钥匙碎片体系已整体删除，定标阶段与信标研究分支统一改为交付生铝。</p>
     */
    private boolean isRawAluminum(ItemStack stack) {
        return stack.is(ModItems.RAW_ALUMINUM.get());
    }

    private boolean isNationalFlag(ItemStack stack) {
        return stack.is(ModItems.FLAG_J.get())
                || stack.is(ModItems.FLAG_E.get())
                || stack.is(ModItems.FLAG_U.get())
                || stack.is(ModItems.FLAG_G.get())
                || stack.is(ModItems.FLAG_F.get())
                || stack.is(ModItems.FLAG_I.get())
                || stack.is(ModItems.FLAG_C.get());
    }

    private void completeIntelTurnIn(Player player, ItemStack held) {
        consumeOne(player, held);
        giveOrDrop(player, new ItemStack(ModItems.EXP_SHELL.get(), 1));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 120, 0));
        if (player instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/turn_in_intel");
        }
        addRapport(player, 3);
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_intel_turn_in"));
    }

    private void acceptSupply(Player player, ItemStack held) {
        if (getHealth() >= getMaxHealth()) {
            player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_supply_full"));
            return;
        }
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        heal(12.0f);
        addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 5, 0));
        addRapport(player, 2);
        player.sendSystemMessage(Component.translatable("message.piranport.ship_girl_supply_accept"));
    }

    private void consumeOne(Player player, ItemStack stack) {
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    private void giveOrDrop(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private void playNoSound(Player player) {
        level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.45f, 1.0f);
    }

    private void playQuestFeedback(Player player, net.minecraft.core.particles.ParticleOptions particle,
                                   int count, float pitch) {
        level().playSound(null, blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL,
                0.7f, pitch);
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle,
                    getX(), getY() + 1.1, getZ(),
                    count, 0.45, 0.45, 0.45, 0.03);
        }
    }

    // --- Trading ---

    @Override
    public void setTradingPlayer(Player player) {
        this.tradingPlayer = player;
    }

    @Override
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        if (offers == null) {
            offers = createOffers();
        }
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        tradeXp += offer.getXp();
        if (tradingPlayer instanceof ServerPlayer serverPlayer) {
            ModAdvancements.award(serverPlayer, "story/trade_with_ship_girl");
            addRapport(serverPlayer, 1, false);
        }
        playSound(getNotifyTradeSound(), 0.6f, 1.0f + random.nextFloat() * 0.2f);
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
    }

    @Override
    public int getVillagerXp() {
        return tradeXp;
    }

    @Override
    public void overrideXp(int xp) {
        tradeXp = Math.max(0, xp);
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    private MerchantOffers createOffers() {
        MerchantOffers result = new MerchantOffers();
        result.add(new MerchantOffer(
                new ItemCost(Items.BOOK, 1),
                new ItemStack(ModItems.EXP_SHELL.get(), 1),
                16, 4, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(ModItems.RAW_ALUMINUM.get(), 8),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(ModItems.REPAIR_KIT.get(), 1),
                6, 8, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(ModItems.FUEL.get(), 3),
                new ItemStack(ModItems.FUEL.get(), 2),
                12, 3, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(Items.PAPER, 12),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(ModItems.FLAG_J.get(), 1),
                4, 6, 0.05f));
        result.add(new MerchantOffer(
                new ItemCost(ModItems.stageDungeonKey("1-1"), 1),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1),
                2, 12, 0.05f));
        if (rapport >= 20) {
            result.add(new MerchantOffer(
                    new ItemCost(Items.BOOK, 1),
                    Optional.of(new ItemCost(ModItems.RAW_ALUMINUM.get(), 6)),
                    new ItemStack(ModItems.FUEL.get(), 4),
                    8, 6, 0.05f));
        }
        if (rapport >= 50) {
            result.add(new MerchantOffer(
                    new ItemCost(ModItems.EXP_SHELL.get(), 1),
                    Optional.of(new ItemCost(ModItems.RAW_ALUMINUM.get(), 8)),
                    new ItemStack(ModItems.REPAIR_KIT.get(), 2),
                    6, 8, 0.05f));
        }
        if (rapport >= 80) {
            result.add(new MerchantOffer(
                    new ItemCost(Items.BOOK, 2),
                    Optional.of(new ItemCost(ModItems.FLAG_J.get(), 1)),
                    new ItemStack(ModItems.SHIP_GIRL_CONTRACT.get(), 1),
                    2, 16, 0.05f));
        }
        return result;
    }

    // --- Don't retaliate against players ---

    // NOTE: 故意不加 HurtByTargetGoal —— ShipGirl 不应还手打玩家
    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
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
        tag.putBoolean("CombatAi", combatAiEnabled);
        tag.putString("OrderMode", orderMode.name());
        tag.putString("QuestStage", questStage.name());
        tag.putString("FollowUpStage", followUpStage.name());
        tag.putInt("SkinVariant", getSkinVariant());
        tag.putInt("TradeXp", tradeXp);
        tag.putInt("Rapport", rapport);
        tag.putInt("BranchMask", branchMask);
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
        if (tag.contains("CombatAi")) {
            combatAiEnabled = tag.getBoolean("CombatAi");
        }
        if (tag.contains("OrderMode")) {
            try {
                orderMode = OrderMode.valueOf(tag.getString("OrderMode"));
            } catch (IllegalArgumentException ignored) {
                orderMode = OrderMode.PATROL;
            }
        }
        if (tag.contains("QuestStage")) {
            try {
                questStage = QuestStage.valueOf(tag.getString("QuestStage"));
            } catch (IllegalArgumentException ignored) {
                questStage = QuestStage.INTEL;
            }
        }
        if (tag.contains("FollowUpStage")) {
            try {
                followUpStage = FollowUpStage.valueOf(tag.getString("FollowUpStage"));
            } catch (IllegalArgumentException ignored) {
                followUpStage = FollowUpStage.FLAGSHIP_DEBRIEF;
            }
        }
        if (tag.contains("SkinVariant")) {
            setSkinVariant(tag.getInt("SkinVariant"));
        }
        tradeXp = tag.getInt("TradeXp");
        rapport = Math.max(0, Math.min(MAX_RAPPORT, tag.getInt("Rapport")));
        entityData.set(DATA_RAPPORT, rapport);
        branchMask = tag.getInt("BranchMask");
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
            loadGrowthCargo();
            syncGrowthAttributes();
            addGrowthRapport(0);
        }
    }

    private static class PatrolStrollGoal extends RandomStrollGoal {
        private final ShipGirlEntity shipGirl;

        PatrolStrollGoal(ShipGirlEntity shipGirl, double speedModifier) {
            super(shipGirl, speedModifier);
            this.shipGirl = shipGirl;
        }

        @Override
        public boolean canUse() {
            return !shipGirl.isRaisedFollower() && shipGirl.isPatrolOrder() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !shipGirl.isRaisedFollower() && shipGirl.isPatrolOrder() && super.canContinueToUse();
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
