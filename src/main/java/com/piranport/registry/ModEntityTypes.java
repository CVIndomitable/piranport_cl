package com.piranport.registry;

import com.piranport.PiranPort;
import com.piranport.entity.AerialBombEntity;
import com.piranport.entity.AircraftDropEntity;
import com.piranport.entity.AircraftEntity;
import com.piranport.entity.BulletEntity;
import com.piranport.entity.CannonProjectileEntity;
import com.piranport.entity.FlareProjectileEntity;
import com.piranport.entity.GungnirEntity;
import com.piranport.entity.RailgunProjectileEntity;
import com.piranport.entity.DungeonTransportPlaneEntity;
import com.piranport.entity.LowTierDestroyerEntity;
import com.piranport.entity.SanshikiPelletEntity;
import com.piranport.entity.FloatingTargetEntity;
import com.piranport.entity.DepthChargeEntity;
import com.piranport.entity.MissileEntity;
import com.piranport.entity.TorpedoEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModEntityTypes {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, PiranPort.MOD_ID);

    // ===== Phase 27: Artillery System =====
    public static final DeferredHolder<EntityType<?>, EntityType<CannonProjectileEntity>>
            CANNON_PROJECTILE = ENTITY_TYPES.register("cannon_projectile",
            () -> EntityType.Builder.<CannonProjectileEntity>of(CannonProjectileEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("piranportr:cannon_projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<TorpedoEntity>>
            TORPEDO_ENTITY = ENTITY_TYPES.register("torpedo_entity",
            () -> EntityType.Builder.<TorpedoEntity>of(TorpedoEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.75f)
                    .clientTrackingRange(8)
                    // Low-speed torpedoes otherwise run several client ticks
                    // between authoritative corrections and visibly snap forward
                    // then back.  One-tick updates keep local creative testing and
                    // multiplayer observers on the same smooth path.
                    .updateInterval(1)
                    .build("piranportr:torpedo_entity"));

    // Phase 19
    public static final DeferredHolder<EntityType<?>, EntityType<AircraftEntity>>
            AIRCRAFT_ENTITY = ENTITY_TYPES.register("aircraft_entity",
            () -> EntityType.Builder.<AircraftEntity>of(AircraftEntity::new, MobCategory.MISC)
                    .sized(1.0f, 0.5f)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("piranportr:aircraft_entity"));

    public static final DeferredHolder<EntityType<?>, EntityType<AircraftDropEntity>>
            AIRCRAFT_DROP = ENTITY_TYPES.register("aircraft_drop",
            () -> EntityType.Builder.<AircraftDropEntity>of(AircraftDropEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(6)
                    .updateInterval(20)
                    .build("piranportr:aircraft_drop"));

    public static final DeferredHolder<EntityType<?>, EntityType<FloatingTargetEntity>>
            FLOATING_TARGET = ENTITY_TYPES.register("floating_target",
            () -> EntityType.Builder.<FloatingTargetEntity>of(FloatingTargetEntity::new, MobCategory.MISC)
                    .sized(0.5f, 1.975f)
                    .clientTrackingRange(10)
                    .updateInterval(3)
                    .build("piranportr:floating_target"));

    // Phase 21
    public static final DeferredHolder<EntityType<?>, EntityType<AerialBombEntity>>
            AERIAL_BOMB = ENTITY_TYPES.register("aerial_bomb",
            () -> EntityType.Builder.<AerialBombEntity>of(AerialBombEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    // 与落点标记渲染器的 MAX_DISTANCE（256 格）对齐：航弹落点圈要能覆盖
                    // 俯冲投弹点被提前量甩远的极端情况，8 格区块（128 格）会在边界外静默丢实体。
                    .clientTrackingRange(16)
                    .updateInterval(5)
                    .build("piranportr:aerial_bomb"));

    public static final DeferredHolder<EntityType<?>, EntityType<DepthChargeEntity>>
            DEPTH_CHARGE = ENTITY_TYPES.register("depth_charge",
            () -> EntityType.Builder.<DepthChargeEntity>of(DepthChargeEntity::new, MobCategory.MISC)
                    .sized(0.35f, 0.35f)
                    .clientTrackingRange(8)
                    .updateInterval(5)
                    .build("piranportr:depth_charge"));

    public static final DeferredHolder<EntityType<?>, EntityType<BulletEntity>>
            BULLET = ENTITY_TYPES.register("bullet",
            () -> EntityType.Builder.<BulletEntity>of(BulletEntity::new, MobCategory.MISC)
                    .sized(0.15f, 0.15f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("piranportr:bullet"));

    // Sanshiki (Type 3) pellet
    public static final DeferredHolder<EntityType<?>, EntityType<SanshikiPelletEntity>>
            SANSHIKI_PELLET = ENTITY_TYPES.register("sanshiki_pellet",
            () -> EntityType.Builder.<SanshikiPelletEntity>of(SanshikiPelletEntity::new, MobCategory.MISC)
                    .sized(0.15f, 0.15f)
                    .clientTrackingRange(8)
                    .updateInterval(5)
                    .build("piranportr:sanshiki_pellet"));

    // Dungeon transport plane (artillery intro script)
    public static final DeferredHolder<EntityType<?>, EntityType<DungeonTransportPlaneEntity>>
            DUNGEON_TRANSPORT_PLANE = ENTITY_TYPES.register("dungeon_transport_plane",
            () -> EntityType.Builder.<DungeonTransportPlaneEntity>of(DungeonTransportPlaneEntity::new, MobCategory.MISC)
                    .sized(1.5f, 1.0f)
                    .clientTrackingRange(16)
                    .updateInterval(3)
                    .build("piranportr:dungeon_transport_plane"));

    // Missile / Rocket
    public static final DeferredHolder<EntityType<?>, EntityType<MissileEntity>>
            MISSILE_ENTITY = ENTITY_TYPES.register("missile_entity",
            () -> EntityType.Builder.<MissileEntity>of(MissileEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .clientTrackingRange(8)
                    .updateInterval(3)
                    .build("piranportr:missile_entity"));

    // Dungeon enemies
    public static final DeferredHolder<EntityType<?>, EntityType<LowTierDestroyerEntity>>
            LOW_TIER_DESTROYER = ENTITY_TYPES.register("low_tier_destroyer",
            () -> EntityType.Builder.<LowTierDestroyerEntity>of(LowTierDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(16)
                    .updateInterval(3)
                    .build("piranportr:low_tier_destroyer"));

    // Dungeon System
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.dungeon.entity.DungeonPortalEntity>>
            DUNGEON_PORTAL = ENTITY_TYPES.register("dungeon_portal",
            () -> EntityType.Builder.<com.piranport.dungeon.entity.DungeonPortalEntity>of(
                            com.piranport.dungeon.entity.DungeonPortalEntity::new, MobCategory.MISC)
                    .sized(2.0f, 3.0f)
                    .clientTrackingRange(64)
                    .updateInterval(5)
                    .build("piranportr:dungeon_portal"));

    // Flare projectile
    public static final DeferredHolder<EntityType<?>, EntityType<FlareProjectileEntity>>
            FLARE_PROJECTILE = ENTITY_TYPES.register("flare_projectile",
            () -> EntityType.Builder.<FlareProjectileEntity>of(FlareProjectileEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(8)
                    .updateInterval(5)
                    .build("piranportr:flare_projectile"));

    // Railgun projectile
    public static final DeferredHolder<EntityType<?>, EntityType<RailgunProjectileEntity>>
            RAILGUN_PROJECTILE = ENTITY_TYPES.register("railgun_projectile",
            () -> EntityType.Builder.<RailgunProjectileEntity>of(RailgunProjectileEntity::new, MobCategory.MISC)
                    .sized(0.15f, 0.15f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("piranportr:railgun_projectile"));

    // Gungnir thrown spear
    public static final DeferredHolder<EntityType<?>, EntityType<GungnirEntity>>
            GUNGNIR = ENTITY_TYPES.register("gungnir",
            () -> EntityType.Builder.<GungnirEntity>of(GungnirEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("piranportr:gungnir"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.dungeon.entity.LootShipEntity>>
            LOOT_SHIP = ENTITY_TYPES.register("loot_ship",
            () -> EntityType.Builder.<com.piranport.dungeon.entity.LootShipEntity>of(
                            com.piranport.dungeon.entity.LootShipEntity::new, MobCategory.MISC)
                    .sized(1.5f, 1.0f)
                    .clientTrackingRange(10)
                    .updateInterval(10)
                    .build("piranportr:loot_ship"));

    // --- Deep Ocean Projectile ---
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.entity.DeepOceanProjectileEntity>>
            DEEP_OCEAN_PROJECTILE = ENTITY_TYPES.register("deep_ocean_projectile",
            () -> EntityType.Builder.<com.piranport.entity.DeepOceanProjectileEntity>of(
                            com.piranport.entity.DeepOceanProjectileEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("piranportr:deep_ocean_projectile"));

    // --- Deep Ocean NPC Entities ---
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanSupplyEntity>>
            DEEP_OCEAN_SUPPLY = ENTITY_TYPES.register("deep_ocean_supply",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanSupplyEntity>of(
                            com.piranport.npc.deepocean.DeepOceanSupplyEntity::new, MobCategory.MONSTER)
                    .sized(1.20f, 2.13f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_supply"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanDestroyerEntity>>
            DEEP_OCEAN_DESTROYER = ENTITY_TYPES.register("deep_ocean_destroyer",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanDestroyerEntity>of(
                            com.piranport.npc.deepocean.DeepOceanDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_destroyer"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity>>
            DEEP_OCEAN_AIR_DEFENSE_DESTROYER = ENTITY_TYPES.register("deep_ocean_air_defense_destroyer",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity>of(
                            com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_air_defense_destroyer"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanMissileDestroyerEntity>>
            DEEP_OCEAN_MISSILE_DESTROYER = ENTITY_TYPES.register("deep_ocean_missile_destroyer",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanMissileDestroyerEntity>of(
                            com.piranport.npc.deepocean.DeepOceanMissileDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_missile_destroyer"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanLightCruiserEntity>>
            DEEP_OCEAN_LIGHT_CRUISER = ENTITY_TYPES.register("deep_ocean_light_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanLightCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanLightCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.60f, 2.38f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_light_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity>>
            DEEP_OCEAN_HEAVY_CRUISER = ENTITY_TYPES.register("deep_ocean_heavy_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.75f, 2.48f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_heavy_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity>>
            DEEP_OCEAN_BATTLE_CRUISER = ENTITY_TYPES.register("deep_ocean_battle_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.85f, 2.58f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_battle_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBattleshipEntity>>
            DEEP_OCEAN_BATTLESHIP = ENTITY_TYPES.register("deep_ocean_battleship",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBattleshipEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBattleshipEntity::new, MobCategory.MONSTER)
                    .sized(2.00f, 2.68f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_battleship"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanYamatoEntity>>
            DEEP_OCEAN_YAMATO = ENTITY_TYPES.register("deep_ocean_yamato",
            () -> EntityType.Builder.of(com.piranport.npc.deepocean.DeepOceanYamatoEntity::new, MobCategory.MONSTER)
                    .sized(2.00f, 2.68f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_yamato"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanLightCarrierEntity>>
            DEEP_OCEAN_LIGHT_CARRIER = ENTITY_TYPES.register("deep_ocean_light_carrier",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanLightCarrierEntity>of(
                            com.piranport.npc.deepocean.DeepOceanLightCarrierEntity::new, MobCategory.MONSTER)
                    .sized(1.95f, 2.53f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_light_carrier"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanCarrierEntity>>
            DEEP_OCEAN_CARRIER = ENTITY_TYPES.register("deep_ocean_carrier",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanCarrierEntity>of(
                            com.piranport.npc.deepocean.DeepOceanCarrierEntity::new, MobCategory.MONSTER)
                    .sized(2.20f, 2.78f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_carrier"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanSubmarineEntity>>
            DEEP_OCEAN_SUBMARINE = ENTITY_TYPES.register("deep_ocean_submarine",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanSubmarineEntity>of(
                            com.piranport.npc.deepocean.DeepOceanSubmarineEntity::new, MobCategory.MONSTER)
                    .sized(1.50f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_submarine"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBossEntity>>
            DEEP_OCEAN_NU = ENTITY_TYPES.register("deep_ocean_nu",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBossEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBossEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.98f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_nu"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBossEntity>>
            DEEP_OCEAN_BISMARCK = ENTITY_TYPES.register("deep_ocean_bismarck",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBossEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBossEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.98f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_bismarck"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBossEntity>>
            DEEP_OCEAN_MUSASHI = ENTITY_TYPES.register("deep_ocean_musashi",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBossEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBossEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.98f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_musashi"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBossEntity>>
            DEEP_OCEAN_TIRPITZ = ENTITY_TYPES.register("deep_ocean_tirpitz",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBossEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBossEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.98f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_tirpitz"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBossEntity>>
            DEEP_OCEAN_SAVOY = ENTITY_TYPES.register("deep_ocean_savoy",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBossEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBossEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.98f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_savoy"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBossEntity>>
            DEEP_OCEAN_PACHINA = ENTITY_TYPES.register("deep_ocean_pachina",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBossEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBossEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.98f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_pachina"));

    // --- 深海扩展舰种（《深海/01》装甲航母 / 雷巡 / 三位 Boss）---
    // 保留旧注册名以兼容已有存档和护航节点。
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.entity.EscortTransportEntity>>
            ESCORT_TRANSPORT = ENTITY_TYPES.register("deep_ocean_transport",
            () -> EntityType.Builder.<com.piranport.entity.EscortTransportEntity>of(
                            com.piranport.entity.EscortTransportEntity::new, MobCategory.MISC)
                    .sized(3.00f, 2.00f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_transport"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanArmoredCarrierEntity>>
            DEEP_OCEAN_ARMORED_CARRIER = ENTITY_TYPES.register("deep_ocean_armored_carrier",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanArmoredCarrierEntity>of(
                            com.piranport.npc.deepocean.DeepOceanArmoredCarrierEntity::new, MobCategory.MONSTER)
                    .sized(2.30f, 2.80f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_armored_carrier"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanTorpedoCruiserEntity>>
            DEEP_OCEAN_TORPEDO_CRUISER = ENTITY_TYPES.register("deep_ocean_torpedo_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanTorpedoCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanTorpedoCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.70f, 2.45f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_torpedo_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanTaihouEntity>>
            DEEP_OCEAN_TAIHOU = ENTITY_TYPES.register("deep_ocean_taihou",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanTaihouEntity>of(
                            com.piranport.npc.deepocean.DeepOceanTaihouEntity::new, MobCategory.MONSTER)
                    .sized(2.30f, 2.80f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_taihou"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanShinanoEntity>>
            DEEP_OCEAN_SHINANO = ENTITY_TYPES.register("deep_ocean_shinano",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanShinanoEntity>of(
                            com.piranport.npc.deepocean.DeepOceanShinanoEntity::new, MobCategory.MONSTER)
                    .sized(2.40f, 2.90f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_shinano"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanZuikakuEntity>>
            DEEP_OCEAN_ZUIKAKU = ENTITY_TYPES.register("deep_ocean_zuikaku",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanZuikakuEntity>of(
                            com.piranport.npc.deepocean.DeepOceanZuikakuEntity::new, MobCategory.MONSTER)
                    .sized(2.20f, 2.78f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_zuikaku"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanZuikakuEntity>>
            DEEP_OCEAN_SHOUKAKU = ENTITY_TYPES.register("deep_ocean_shoukaku",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanZuikakuEntity>of(
                            com.piranport.npc.deepocean.DeepOceanZuikakuEntity::new, MobCategory.MONSTER)
                    .sized(2.20f, 2.78f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_shoukaku"));

    // --- 深海高级档（《深海/01》§一：低级/高级是两个独立登记项，高级复用低级的类与模型） ---
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanDestroyerEntity>>
            DEEP_OCEAN_HIGH_DESTROYER = ENTITY_TYPES.register("deep_ocean_high_destroyer",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanDestroyerEntity>of(
                            com.piranport.npc.deepocean.DeepOceanDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_destroyer"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity>>
            DEEP_OCEAN_HIGH_AIR_DEFENSE_DESTROYER = ENTITY_TYPES.register("deep_ocean_high_air_defense_destroyer",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity>of(
                            com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_air_defense_destroyer"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanMissileDestroyerEntity>>
            DEEP_OCEAN_HIGH_MISSILE_DESTROYER = ENTITY_TYPES.register("deep_ocean_high_missile_destroyer",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanMissileDestroyerEntity>of(
                            com.piranport.npc.deepocean.DeepOceanMissileDestroyerEntity::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_missile_destroyer"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanLightCruiserEntity>>
            DEEP_OCEAN_HIGH_LIGHT_CRUISER = ENTITY_TYPES.register("deep_ocean_high_light_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanLightCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanLightCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.60f, 2.38f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_light_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity>>
            DEEP_OCEAN_HIGH_HEAVY_CRUISER = ENTITY_TYPES.register("deep_ocean_high_heavy_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.75f, 2.48f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_heavy_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity>>
            DEEP_OCEAN_HIGH_BATTLE_CRUISER = ENTITY_TYPES.register("deep_ocean_high_battle_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.85f, 2.58f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_battle_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanBattleshipEntity>>
            DEEP_OCEAN_HIGH_BATTLESHIP = ENTITY_TYPES.register("deep_ocean_high_battleship",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanBattleshipEntity>of(
                            com.piranport.npc.deepocean.DeepOceanBattleshipEntity::new, MobCategory.MONSTER)
                    .sized(2.00f, 2.68f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_battleship"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanLightCarrierEntity>>
            DEEP_OCEAN_HIGH_LIGHT_CARRIER = ENTITY_TYPES.register("deep_ocean_high_light_carrier",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanLightCarrierEntity>of(
                            com.piranport.npc.deepocean.DeepOceanLightCarrierEntity::new, MobCategory.MONSTER)
                    .sized(1.95f, 2.53f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_light_carrier"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanCarrierEntity>>
            DEEP_OCEAN_HIGH_CARRIER = ENTITY_TYPES.register("deep_ocean_high_carrier",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanCarrierEntity>of(
                            com.piranport.npc.deepocean.DeepOceanCarrierEntity::new, MobCategory.MONSTER)
                    .sized(2.20f, 2.78f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_carrier"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanTorpedoCruiserEntity>>
            DEEP_OCEAN_HIGH_TORPEDO_CRUISER = ENTITY_TYPES.register("deep_ocean_high_torpedo_cruiser",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanTorpedoCruiserEntity>of(
                            com.piranport.npc.deepocean.DeepOceanTorpedoCruiserEntity::new, MobCategory.MONSTER)
                    .sized(1.75f, 2.48f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_torpedo_cruiser"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanSubmarineEntity>>
            DEEP_OCEAN_HIGH_SUBMARINE = ENTITY_TYPES.register("deep_ocean_high_submarine",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanSubmarineEntity>of(
                            com.piranport.npc.deepocean.DeepOceanSubmarineEntity::new, MobCategory.MONSTER)
                    .sized(1.50f, 2.23f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_high_submarine"));

    // --- 深海旗舰（只有一档；战列舰 AI，见《深海/01》§六） ---
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.deepocean.DeepOceanFlagshipEntity>>
            DEEP_OCEAN_FLAGSHIP = ENTITY_TYPES.register("deep_ocean_flagship",
            () -> EntityType.Builder.<com.piranport.npc.deepocean.DeepOceanFlagshipEntity>of(
                            com.piranport.npc.deepocean.DeepOceanFlagshipEntity::new, MobCategory.MONSTER)
                    .sized(2.00f, 2.68f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:deep_ocean_flagship"));

    // --- Goldencatcat (Goldencatcat 活动关卡训练靶) ---
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.entity.GoldencatcatEntity>>
            GOLDENCATCAT = ENTITY_TYPES.register("goldencatcat",
            () -> EntityType.Builder.<com.piranport.entity.GoldencatcatEntity>of(
                            com.piranport.entity.GoldencatcatEntity::new, MobCategory.MONSTER)
                    .sized(0.8f, 2.0f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:goldencatcat"));

    // --- Ship Girl NPC ---
    public static final DeferredHolder<EntityType<?>, EntityType<com.piranport.npc.shipgirl.ShipGirlEntity>>
            SHIP_GIRL = ENTITY_TYPES.register("ship_girl",
            () -> EntityType.Builder.<com.piranport.npc.shipgirl.ShipGirlEntity>of(
                            com.piranport.npc.shipgirl.ShipGirlEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.8f).clientTrackingRange(16).updateInterval(3)
                    .build("piranportr:ship_girl"));
}
