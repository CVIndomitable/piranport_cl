package com.piranport.aviation;

import com.piranport.ammo.CreativeAmmoCache;
import com.piranport.combat.TransformationManager;
import com.piranport.component.AircraftAttackMode;
import com.piranport.component.AircraftState;
import com.piranport.component.SelectedAmmoType;
import com.piranport.component.SlotCooldowns;
import com.piranport.component.WeaponCooldown;
import com.piranport.config.ModCommonConfig;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.AircraftItem;
import com.piranport.item.ShipCoreItem;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.handler.RiggingLoadoutHandler;
import com.piranport.network.AircraftLaunchVisualPayload;
import com.piranport.registry.ModAttachmentTypes;
import com.piranport.registry.ModDataComponents;
import com.piranport.rigging.RiggingLoadoutResolver;
import com.piranport.rigging.RiggingMount;
import com.piranport.rigging.RiggingSocket;
import com.piranport.registry.ModItems;
import com.piranport.skin.SkinManager;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 飞机发射策略 — 从 {@link com.piranport.item.ShipCoreCombat} 提取的飞机相关静态方法集合。
 *
 * <p>负责舰载机的起飞、燃料补给、召回、自动升空以及起飞视觉效果：
 * <ul>
 *   <li>背包内起飞：消耗挂载物、播放起飞特效、清除物品、设置冷却</li>
 *   <li>起飞视觉效果：按皮肤 ID 选择起飞姿态、生成云雾/特征粒子、播放起飞音效</li>
 *   <li>燃料补给：消耗背包内航空燃料为舰载机加满油</li>
 *   <li>召回：召回所有存活的本舰载机</li>
 *   <li>自动升空：检测到幻影等敌对目标时自动起飞一架战斗机</li>
 * </ul>
 *
 * <p><b>线程模型</b>: 服务端主线程。
 * <p><b>包级访问</b>: 通过 {@code ShipCoreItem.SMALL_SHELLS} 访问标签字段（同包不可见，仅同包引用时不重要）。
 * <p><b>设计</b>: 纯静态方法集合，无实例状态。所有方法从 ShipCoreCombat 平移过来，保持方法体不变，仅将可见性从 private 调整为 public。
 *
 * @see com.piranport.item.ShipCoreCombat
 */
public class AircraftFireStrategy {

    private AircraftFireStrategy() {}

    // ===== Launch entrypoint =====

    public static void launchAircraftInventoryMode(Level level, Player player, ItemStack coreStack,
                                              Inventory inv, int weaponSlot, int coreInventorySlot,
                                              SlotCooldowns cooldowns) {
        ItemStack aircraftStack = weaponSlot == 40 ? inv.offhand.get(0) : inv.items.get(weaponSlot);

        if (com.piranport.dungeon.weather.WeatherRuntime.blocksLaunch(level, player)) {
            player.displayClientMessage(Component.translatable("message.piranportr.weather_no_launch"), true);
            return;
        }

        // 燃料校验：油量归零则拒绝放飞。创造模式同样要求先完成 R 键装填，
        // 只是不消耗补给；不再跳过准备状态校验。
        AircraftState launchState = AircraftDefinitionService.stateOf(aircraftStack);
        AircraftDefinition definition = AircraftDefinitionService.resolve(aircraftStack);
        if (definition == null || launchState.currentFuel() <= 0) {
            player.displayClientMessage(Component.translatable("message.piranportr.no_fuel"), true);
            return;
        }

        AircraftAttackMode attackMode = AircraftAttackMode.FOCUS;
        String payloadType = launchState.nuclearPayload()
                ? "piranportr:nuclear_aerial_bomb"
                : definition.payloadItem() == null ? "" : definition.payloadItem().toString();

        // 对海挂载未装填则拒绝放飞，创造模式同样适用。
        // 装填由 R 键读条完成，见 tryStartAircraftReload —— 放飞不再扫描背包消耗挂载物，
        // 挂载物只作装填消耗品，避免"装填后放飞又被扣一次"的双重消耗。
        if (definition.requiresPayload() && !launchState.payloadLoaded()) {
            player.displayClientMessage(Component.translatable("message.piranportr.aircraft_not_loaded"), true);
            com.piranport.debug.PiranPortDebug.aircraftLaunchFailed(
                    player, weaponSlot, aircraftStack, "NO_PAYLOAD");
            return;
        }

        AircraftEntity aircraft = AircraftEntity.create(level, player, weaponSlot, aircraftStack,
                attackMode, coreInventorySlot);
        level.addFreshEntity(aircraft);
        if (level instanceof ServerLevel serverLevel) {
            // 最近同步的机位可能比背包落后半秒，交接以客户端实际看见的那份快照为准。
            var loadout = player.getData(ModAttachmentTypes.RIGGING_LOADOUT.get());
            var mount = loadout.mounts().stream().filter(m -> m.sourceSlot() == weaponSlot
                    && m.stack().is(aircraftStack.getItem())).findFirst();
            if (mount.isEmpty()) {
                loadout = RiggingLoadoutResolver.assign(inv, SkinManager.getActiveSkin(player));
                mount = loadout.mounts().stream().filter(m -> m.sourceSlot() == weaponSlot).findFirst();
            }
            // 选中后立刻右键时，挂点快照可能还没同步新主手；手动放飞仍走前机位。
            RiggingSocket socket = weaponSlot == inv.selected ? RiggingSocket.DECK_1
                    : mount.map(RiggingMount::socket).orElse(RiggingSocket.DECK_1);
            PacketDistributor.sendToPlayersNear(serverLevel, null, player.getX(), player.getY(), player.getZ(),
                    Math.max(48.0, serverLevel.getServer().getPlayerList().getSimulationDistance() * 16.0),
                    new AircraftLaunchVisualPayload(player.getId(), player.getUUID(),
                            aircraft.getId(), aircraft.getUUID(), weaponSlot, socket.ordinal(), definition.visualId(),
                            loadout.fingerprint(), level.getGameTime(),
                            ModEquipmentConfig.AIRCRAFT_LAUNCH_DEPLOY_TICKS.get(),
                            ModEquipmentConfig.AIRCRAFT_LAUNCH_ROLL_TICKS.get(),
                            ModEquipmentConfig.AIRCRAFT_LAUNCH_FLIGHT_TICKS.get()));
        }
        com.piranport.combat.AASilenceManager.startSilence(player);
        spawnAircraftLaunchEffect(level, player, definition);
        // P0-3: 起飞成功埋点（带玩家短UUID、槽位、物品hash、payload、mode、entityId）
        com.piranport.debug.PiranPortDebug.aircraftLaunched(
                player, weaponSlot, aircraftStack, payloadType, attackMode.name(), aircraft.getId());
        // 旧版事件保留，便于历史脚本兼容
        com.piranport.debug.PiranPortDebug.event(
                "Aircraft LAUNCH | class={} entityId={} payload={} mode={}",
                aircraft.getAircraftClass().getSerializedName(), aircraft.getId(), payloadType,
                attackMode.name());

        // Clear the aircraft from inventory
        if (weaponSlot == 40) {
            inv.offhand.set(0, ItemStack.EMPTY);
        } else {
            inv.items.set(weaponSlot, ItemStack.EMPTY);
        }

        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            RiggingLoadoutHandler.refresh(serverPlayer);
        }

        int launchCooldown = TransformationManager.boostedCooldown(player, 20);
        coreStack.set(ModDataComponents.SLOT_COOLDOWNS.get(),
                cooldowns.withSlotCooldown(weaponSlot, launchCooldown, level.getGameTime()));


        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6f, 1.3f);
        player.displayClientMessage(
                Component.translatable("message.piranportr.aircraft_launched", aircraftStack.getHoverName()), true);
    }

    public enum LaunchStyle {
        J_DECK_BOW,
        J_SNOW_BOW,
        J_CRUISER_BOW,
        J_RIBBON_BOW,
        C_SIGNAL,
        C_MISSILE_RAIL,
        G_MECHANICAL,
        G_SUBMARINE,
        I_CATAPULT,
        I_AERIAL_FRAME,
        E_LONGBOW,
        E_DECK_LONGBOW,
        U_MUSKET,
        U_CARRIER_CATAPULT,
        F_RAPIER,
        DEFAULT
    }

    public record LaunchProfile(LaunchStyle style, ParticleOptions accentParticle, SoundEvent sound,
                                 float volume, float pitch, double width, double lift, int accentBonus) {}

    public static void spawnAircraftLaunchEffect(Level level, Player player, AircraftDefinition definition) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        Vec3 look = player.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0, look.z);
        if (horizontal.lengthSqr() < 1.0e-5) {
            horizontal = new Vec3(0, 0, 1);
        } else {
            horizontal = horizontal.normalize();
        }
        Vec3 right = new Vec3(-horizontal.z, 0, horizontal.x);
        Vec3 origin = player.position().add(0, 1.1, 0).add(horizontal.scale(0.35));
        int skinId = SkinManager.getActiveSkin(player);
        LaunchProfile profile = resolveLaunchProfile(skinId);
        for (int i = 0; i < 9; i++) {
            double t = (i - 4) / 4.0;
            Vec3 p = origin.add(right.scale(t * profile.width()))
                    .add(horizontal.scale(Math.abs(t) * 0.15))
                    .add(0, profile.lift(), 0);
            serverLevel.sendParticles(ParticleTypes.CLOUD, p.x, p.y, p.z,
                    2, 0.04, 0.03, 0.04, 0.01);
        }

        spawnSkinLaunchGesture(serverLevel, origin, horizontal, right, profile, definition);

        int accentCount = definition.usesBulletAttack() ? 14 : 10;
        serverLevel.sendParticles(profile.accentParticle(),
                origin.x + horizontal.x * 0.6,
                origin.y + 0.1 + profile.lift(),
                origin.z + horizontal.z * 0.6,
                accentCount + profile.accentBonus(),
                0.35, 0.18, 0.35, 0.04);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                profile.sound(), SoundSource.PLAYERS, profile.volume(), profile.pitch());
    }

    public static LaunchProfile resolveLaunchProfile(int skinId) {
        return switch (skinId) {
            case 4 -> new LaunchProfile(LaunchStyle.J_DECK_BOW, ParticleTypes.CRIT,
                    SoundEvents.ARROW_SHOOT, 0.58f, 1.12f, 0.72, 0.04, 4);
            case 5 -> new LaunchProfile(LaunchStyle.C_MISSILE_RAIL, ParticleTypes.ENCHANT,
                    SoundEvents.CROSSBOW_SHOOT, 0.56f, 1.35f, 0.52, 0.02, 3);
            case 6 -> new LaunchProfile(LaunchStyle.C_SIGNAL, ParticleTypes.ENCHANT,
                    SoundEvents.AMETHYST_BLOCK_CHIME, 0.54f, 1.08f, 0.46, 0.02, 1);
            case 7 -> new LaunchProfile(LaunchStyle.C_SIGNAL, ParticleTypes.ENCHANT,
                    SoundEvents.AMETHYST_BLOCK_CHIME, 0.54f, 1.28f, 0.58, 0.05, 2);
            case 8 -> new LaunchProfile(LaunchStyle.J_SNOW_BOW, ParticleTypes.SNOWFLAKE,
                    SoundEvents.ARROW_SHOOT, 0.56f, 1.18f, 0.56, 0.03, 2);
            case 9 -> new LaunchProfile(LaunchStyle.J_SNOW_BOW, ParticleTypes.SNOWFLAKE,
                    SoundEvents.ARROW_SHOOT, 0.58f, 1.38f, 0.66, 0.06, 4);
            case 10 -> new LaunchProfile(LaunchStyle.I_CATAPULT, ParticleTypes.CRIT,
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.58f, 1.04f, 0.62, 0.02, 3);
            case 11 -> new LaunchProfile(LaunchStyle.J_CRUISER_BOW, ParticleTypes.CRIT,
                    SoundEvents.ARROW_SHOOT, 0.56f, 1.30f, 0.50, 0.04, 2);
            case 12 -> new LaunchProfile(LaunchStyle.G_MECHANICAL, ParticleTypes.WITCH,
                    SoundEvents.CROSSBOW_SHOOT, 0.56f, 0.95f, 0.54, 0.02, 2);
            case 13 -> new LaunchProfile(LaunchStyle.J_RIBBON_BOW, ParticleTypes.HEART,
                    SoundEvents.ARROW_SHOOT, 0.58f, 1.42f, 0.62, 0.07, 5);
            case 14 -> new LaunchProfile(LaunchStyle.C_SIGNAL, ParticleTypes.ENCHANT,
                    SoundEvents.AMETHYST_BLOCK_CHIME, 0.56f, 0.92f, 0.64, 0.04, 4);
            case 15 -> new LaunchProfile(LaunchStyle.C_MISSILE_RAIL, ParticleTypes.ENCHANT,
                    SoundEvents.CROSSBOW_SHOOT, 0.58f, 1.48f, 0.60, 0.04, 5);
            case 16 -> new LaunchProfile(LaunchStyle.I_AERIAL_FRAME, ParticleTypes.CRIT,
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.56f, 1.22f, 0.50, 0.03, 2);
            case 17 -> new LaunchProfile(LaunchStyle.G_SUBMARINE, ParticleTypes.BUBBLE,
                    SoundEvents.CROSSBOW_SHOOT, 0.48f, 0.78f, 0.42, -0.03, 1);
            case 18 -> new LaunchProfile(LaunchStyle.E_DECK_LONGBOW, ParticleTypes.END_ROD,
                    SoundEvents.ARROW_SHOOT, 0.56f, 1.06f, 0.68, 0.07, 4);
            case 19 -> new LaunchProfile(LaunchStyle.F_RAPIER, ParticleTypes.CRIT,
                    SoundEvents.CROSSBOW_SHOOT, 0.54f, 1.26f, 0.48, 0.04, 3);
            case 20 -> new LaunchProfile(LaunchStyle.U_CARRIER_CATAPULT, ParticleTypes.END_ROD,
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.62f, 0.98f, 0.76, 0.02, 5);
            case 21 -> new LaunchProfile(LaunchStyle.U_MUSKET, ParticleTypes.POOF,
                    SoundEvents.FIREWORK_ROCKET_BLAST, 0.58f, 1.16f, 0.50, 0.02, 3);
            case 22 -> new LaunchProfile(LaunchStyle.E_LONGBOW, ParticleTypes.END_ROD,
                    SoundEvents.ARROW_SHOOT, 0.56f, 1.34f, 0.56, 0.08, 3);
            case 23 -> new LaunchProfile(LaunchStyle.E_LONGBOW, ParticleTypes.END_ROD,
                    SoundEvents.ARROW_SHOOT, 0.58f, 1.30f, 0.58, 0.08, 3);
            default -> new LaunchProfile(LaunchStyle.DEFAULT, ParticleTypes.FIREWORK,
                    SoundEvents.CROSSBOW_SHOOT, 0.55f, 1.25f, 0.55, 0.0, 0);
        };
    }

    public static void spawnSkinLaunchGesture(ServerLevel level, Vec3 origin, Vec3 forward, Vec3 right,
                                               LaunchProfile profile, AircraftDefinition definition) {
        boolean fighter = definition.usesBulletAttack();
        switch (profile.style()) {
            case J_DECK_BOW -> {
                spawnRunwayStreak(level, origin, forward, right, ParticleTypes.CRIT, 7, 0.34, 0.02);
                spawnBowArc(level, origin.add(0, 0.08, 0), forward, right, ParticleTypes.CRIT, 0.58, 0.24);
                Vec3 arrow = origin.add(forward.scale(fighter ? 1.05 : 0.82)).add(0, 0.24, 0);
                level.sendParticles(ParticleTypes.END_ROD, arrow.x, arrow.y, arrow.z,
                        fighter ? 12 : 8, 0.08, 0.05, 0.08, 0.02);
            }
            case J_SNOW_BOW -> {
                spawnBowArc(level, origin, forward, right, ParticleTypes.SNOWFLAKE, 0.52, 0.22);
                for (int i = 0; i < 8; i++) {
                    Vec3 p = origin.add(forward.scale(0.16 * i)).add(0, 0.08 + i * 0.018, 0);
                    level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z,
                            2, 0.04, 0.04, 0.04, 0.0);
                }
            }
            case J_CRUISER_BOW -> {
                spawnBowArc(level, origin.add(0, 0.05, 0), forward, right, ParticleTypes.CRIT, 0.44, 0.20);
                for (int i = -1; i <= 1; i++) {
                    Vec3 p = origin.add(right.scale(i * 0.18)).add(forward.scale(0.22)).add(0, 0.12, 0);
                    level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z,
                            fighter ? 4 : 3, 0.02, 0.02, 0.02, 0.01);
                }
            }
            case J_RIBBON_BOW -> {
                spawnBowArc(level, origin.add(0, 0.06, 0), forward, right, ParticleTypes.CRIT, 0.56, 0.20);
                for (int i = 0; i < 6; i++) {
                    double angle = i * Math.PI * 2.0 / 6.0;
                    Vec3 p = origin.add(right.scale(Math.cos(angle) * 0.32))
                            .add(forward.scale(Math.sin(angle) * 0.12))
                            .add(0, 0.18, 0);
                    level.sendParticles(ParticleTypes.HEART, p.x, p.y, p.z,
                            1, 0.0, 0.0, 0.0, 0.0);
                }
            }
            case C_SIGNAL -> {
                for (int i = 0; i < 8; i++) {
                    double angle = i * Math.PI * 2.0 / 8.0;
                    Vec3 p = origin.add(right.scale(Math.cos(angle) * profile.width() * 0.75))
                            .add(forward.scale(Math.sin(angle) * 0.20))
                            .add(0, 0.12 + profile.lift(), 0);
                    level.sendParticles(ParticleTypes.ENCHANT, p.x, p.y, p.z,
                            2, 0.02, 0.02, 0.02, 0.0);
                }
                if (profile.accentBonus() >= 4) {
                    spawnSignalBars(level, origin, right, ParticleTypes.ENCHANT);
                }
            }
            case C_MISSILE_RAIL -> {
                spawnRunwayStreak(level, origin, forward, right, ParticleTypes.ENCHANT, 9, 0.22, profile.lift());
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 rail = origin.add(right.scale(side * profile.width() * 0.55)).add(forward.scale(0.18));
                    level.sendParticles(ParticleTypes.ENCHANT, rail.x, rail.y + 0.1, rail.z,
                            fighter ? 7 : 5, 0.03, 0.04, 0.03, 0.02);
                }
            }
            case G_MECHANICAL -> {
                for (int i = 0; i < 6; i++) {
                    double angle = i * Math.PI * 2.0 / 6.0;
                    Vec3 p = origin.add(right.scale(Math.cos(angle) * 0.34))
                            .add(forward.scale(Math.sin(angle) * 0.16))
                            .add(0, 0.10, 0);
                    level.sendParticles(ParticleTypes.WITCH, p.x, p.y, p.z,
                            2, 0.02, 0.02, 0.02, 0.01);
                }
                spawnRunwayStreak(level, origin, forward, right, ParticleTypes.CRIT, 5, 0.18, 0.03);
            }
            case G_SUBMARINE -> {
                for (int i = 0; i < 9; i++) {
                    Vec3 p = origin.add(forward.scale(i * 0.10)).add(0, -0.08 + i * 0.012, 0)
                            .add(right.scale(Math.sin(i * 0.8) * 0.10));
                    level.sendParticles(ParticleTypes.BUBBLE, p.x, p.y, p.z,
                            3, 0.03, 0.02, 0.03, 0.01);
                }
                level.sendParticles(ParticleTypes.WITCH,
                        origin.x, origin.y + 0.05, origin.z,
                        fighter ? 8 : 5, 0.16, 0.05, 0.16, 0.01);
            }
            case I_CATAPULT -> {
                spawnRunwayStreak(level, origin, forward, right, ParticleTypes.CRIT, 9, 0.30, 0.02);
                Vec3 exhaust = origin.add(forward.scale(-0.10)).add(0, 0.05, 0);
                level.sendParticles(ParticleTypes.POOF, exhaust.x, exhaust.y, exhaust.z,
                        fighter ? 10 : 7, 0.16, 0.05, 0.16, 0.02);
            }
            case I_AERIAL_FRAME -> {
                for (int side = -1; side <= 1; side += 2) {
                    for (int i = 0; i < 4; i++) {
                        Vec3 p = origin.add(right.scale(side * (0.18 + i * 0.06)))
                                .add(forward.scale(0.10 + i * 0.05))
                                .add(0, 0.08 + i * 0.018, 0);
                        level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z,
                                2, 0.02, 0.02, 0.02, 0.01);
                    }
                }
            }
            case E_LONGBOW, E_DECK_LONGBOW -> {
                double height = profile.style() == LaunchStyle.E_DECK_LONGBOW ? 0.52 : 0.44;
                for (int i = 0; i < 13; i++) {
                    double t = (i - 6) / 6.0;
                    Vec3 p = origin.add(right.scale(t * 0.30))
                            .add(forward.scale(Math.abs(t) * 0.10))
                            .add(0, height - Math.abs(t) * 0.34, 0);
                    level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z,
                            1, 0.01, 0.01, 0.01, 0.0);
                }
                if (profile.style() == LaunchStyle.E_DECK_LONGBOW) {
                    spawnRunwayStreak(level, origin, forward, right, ParticleTypes.END_ROD, 7, 0.30, 0.04);
                }
                Vec3 arrow = origin.add(forward.scale(fighter ? 1.05 : 0.82)).add(0, height * 0.75, 0);
                level.sendParticles(ParticleTypes.END_ROD, arrow.x, arrow.y, arrow.z,
                        fighter ? 12 : 8, 0.08, 0.05, 0.08, 0.02);
            }
            case U_MUSKET -> {
                Vec3 muzzle = origin.add(forward.scale(0.64)).add(0, 0.12, 0);
                level.sendParticles(ParticleTypes.POOF, muzzle.x, muzzle.y, muzzle.z,
                        fighter ? 12 : 8, 0.12, 0.04, 0.12, 0.02);
                level.sendParticles(ParticleTypes.CRIT, muzzle.x + forward.x * 0.15, muzzle.y, muzzle.z + forward.z * 0.15,
                        fighter ? 9 : 6, 0.04, 0.02, 0.04, 0.04);
                spawnRunwayStreak(level, origin, forward, right, ParticleTypes.POOF, 5, 0.16, 0.00);
            }
            case U_CARRIER_CATAPULT -> {
                spawnRunwayStreak(level, origin, forward, right, ParticleTypes.END_ROD, 11, 0.36, 0.02);
                Vec3 exhaust = origin.add(forward.scale(-0.12));
                level.sendParticles(ParticleTypes.POOF, exhaust.x, exhaust.y, exhaust.z,
                        fighter ? 12 : 8, 0.20, 0.06, 0.20, 0.025);
            }
            case F_RAPIER -> {
                for (int i = 0; i < 8; i++) {
                    Vec3 p = origin.add(forward.scale(i * 0.13))
                            .add(right.scale((i - 3.5) * 0.035))
                            .add(0, 0.12 + i * 0.012, 0);
                    level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z,
                            2, 0.02, 0.02, 0.02, 0.02);
                }
                Vec3 flourish = origin.add(forward.scale(0.34)).add(right.scale(0.22)).add(0, 0.22, 0);
                level.sendParticles(ParticleTypes.ENCHANT, flourish.x, flourish.y, flourish.z,
                        7, 0.06, 0.05, 0.06, 0.01);
            }
            case DEFAULT -> {
                Vec3 p = origin.add(forward.scale(0.45)).add(0, 0.12, 0);
                level.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z,
                        fighter ? 8 : 5, 0.18, 0.08, 0.18, 0.03);
            }
        }
    }

    public static void spawnBowArc(ServerLevel level, Vec3 origin, Vec3 forward, Vec3 right,
                                    ParticleOptions particle, double width, double height) {
        for (int i = 0; i < 13; i++) {
            double t = (i - 6) / 6.0;
            Vec3 p = origin.add(right.scale(t * width))
                    .add(forward.scale(Math.abs(t) * 0.08))
                    .add(0, height - Math.abs(t) * height * 0.72, 0);
            level.sendParticles(particle, p.x, p.y, p.z,
                    1, 0.01, 0.01, 0.01, 0.0);
        }
    }

    public static void spawnRunwayStreak(ServerLevel level, Vec3 origin, Vec3 forward, Vec3 right,
                                          ParticleOptions particle, int points, double halfWidth, double lift) {
        for (int i = 0; i < points; i++) {
            double t = points <= 1 ? 0.0 : i / (double) (points - 1);
            double side = i % 2 == 0 ? -halfWidth : halfWidth;
            Vec3 p = origin.add(forward.scale(t * 0.95))
                    .add(right.scale(side * (0.28 + 0.72 * t)))
                    .add(0, 0.04 + lift + t * 0.10, 0);
            level.sendParticles(particle, p.x, p.y, p.z,
                    2, 0.02, 0.02, 0.02, 0.01);
        }
    }

    public static void spawnSignalBars(ServerLevel level, Vec3 origin, Vec3 right, ParticleOptions particle) {
        for (int bar = 0; bar < 3; bar++) {
            for (int i = -2; i <= 2; i++) {
                Vec3 p = origin.add(right.scale(i * 0.08)).add(0, 0.10 + bar * 0.08, 0);
                level.sendParticles(particle, p.x, p.y, p.z,
                        1, 0.01, 0.01, 0.01, 0.0);
            }
        }
    }

    // ===== Fuel refill =====

    /**
     * Recall all airborne aircraft owned by this player. Returns the count recalled.
     */
    public static int recallAllAircraft(ServerLevel level, Player player) {
        UUID ownerUUID = player.getUUID();
        // Reduced recall range from 300 to 128 blocks for better performance
        List<AircraftEntity> aircraft = level.getEntitiesOfClass(
                AircraftEntity.class,
                new AABB(player.getX() - 128, player.getY() - 64, player.getZ() - 128,
                         player.getX() + 128, player.getY() + 64, player.getZ() + 128),
                a -> ownerUUID.equals(a.getOwnerUUID()) && a.isAlive());
        for (AircraftEntity a : aircraft) {
            a.startReturning("core_recall");
        }
        // End recon mode if active
        if (!aircraft.isEmpty()) {
            ReconManager.endRecon(ownerUUID);
            FireControlManager.clearTargets(ownerUUID);
            // 清空火控列表后必须同步，否则客户端 HUD 仍会显示已作废的锁定目标。
            com.piranport.network.FireControlSyncPayload.syncIfServerPlayer(player);
        }
        return aircraft.size();
    }

    /**
     * On transformation: consume fuel to fill aircraft.
     * One fuel item fills one aircraft to full fuelCapacity.
     */
    public static void refillAircraftFuel(Player player, ItemStack coreStack) {
        // 自动装填固定关闭；燃油由手动补给流程处理。
    }

    /**
     * Inventory mode fuel refill: scan inventory for AircraftItem stacks and fuel,
     * consuming one fuel per aircraft that needs it.
     */
    public static void refillAircraftFuelInventoryMode(Player player) {
        Inventory inv = player.getInventory();

        boolean infiniteFuel = CreativeAmmoCache.isInfinite(player, ModItems.FUEL.get());
        for (ItemStack weapon : inv.items) {
            if (!(weapon.getItem() instanceof AircraftItem)) continue;
            AircraftDefinition definition = AircraftDefinitionService.resolve(weapon);
            if (definition == null) continue;
            AircraftState state = AircraftDefinitionService.stateOf(weapon);
            int fuelCapacity = AircraftStatsService.resolve(definition).fuelCapacity();
            if (state.currentFuel() >= fuelCapacity) continue;
            if (infiniteFuel) {
                weapon.set(ModDataComponents.AIRCRAFT_STATE.get(), state.withCurrentFuel(fuelCapacity));
                continue;
            }
            for (ItemStack ammo : inv.items) {
                if (ammo.is(ModItems.FUEL.get()) && ammo.getCount() > 0) {
                    ammo.shrink(1);
                    weapon.set(ModDataComponents.AIRCRAFT_STATE.get(), state.withCurrentFuel(fuelCapacity));
                    break;
                }
            }
        }
    }

    // ===== R 键装填（对海挂载）=====

    /** 返回该槽位飞机是否还需要 R 键装填（对海机型；战斗机/侦察机无挂载概念，返回 false）。 */
    public static boolean needsPayloadLoad(ItemStack aircraftStack) {
        AircraftDefinition definition = AircraftDefinitionService.resolve(aircraftStack);
        if (definition == null) return false;
        return definition.requiresPayload()
                && !AircraftDefinitionService.stateOf(aircraftStack).payloadLoaded();
    }

    // ===== R 键装填读条（与火炮共用 WEAPON_COOLDOWN 计时）=====

    /**
     * R 键启动舰载机装填读条。
     *
     * <p>《武器/09-装填类似弩模型》：按键只启动计时，读条到期由服务端扣补给并写入出击准备状态，
     * 因此本方法不做任何消耗。计时组件与火炮共用 {@code WEAPON_COOLDOWN}，于是装填条
     * （ReloadProgressHudLayer，物品图标上不再画进度条）、离开快捷栏清理
     * （WeaponReloadLifecycle）全部直接复用，不另立一套状态 —— 这就是"飞机与火炮同一套装填交互"。
     *
     * <p>补给前置校验：缺油/缺挂载物时不启动读条，避免玩家等满读条才发现白等。
     *
     * @param weaponSlot 飞机所在槽位（0-8 主手，40 副手）
     */
    public static void tryStartAircraftReload(Player player, Inventory inv, ItemStack aircraftStack,
                                              int weaponSlot, ItemStack coreStack, int coreSlot) {
        if (player.level().isClientSide()) return;
        AircraftState state = AircraftDefinitionService.stateOf(aircraftStack);
        AircraftDefinition definition = AircraftDefinitionService.resolve(aircraftStack);
        if (definition == null) return;
        ResolvedAircraftStats stats = AircraftStatsService.resolve(definition);
        long now = player.level().getGameTime();

        WeaponCooldown cooldown = aircraftStack.get(ModDataComponents.WEAPON_COOLDOWN.get());
        if (cooldown != null && cooldown.isOnCooldown(now)) {
            player.displayClientMessage(Component.translatable("message.piranportr.weapon_reloading"), true);
            return;
        }
        if (isReadyForSortie(state, definition, stats)) {
            player.displayClientMessage(Component.translatable("message.piranportr.aircraft_already_loaded"), true);
            return;
        }
        if (!suppliesAvailable(player, inv, weaponSlot, coreSlot, definition, state, stats)) {
            return; // 缺什么已由 suppliesAvailable 提示
        }

        startSortiePreparation(player, aircraftStack, stats, now);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.6f);
        player.displayClientMessage(Component.translatable("message.piranportr.reload_start"), true);
    }

    private static void startSortiePreparation(Player player, ItemStack aircraftStack,
                                               ResolvedAircraftStats stats, long now) {
        int ticks = TransformationManager.boostedCooldown(player, stats.reloadTime());
        aircraftStack.set(ModDataComponents.WEAPON_COOLDOWN.get(),
                WeaponCooldown.of(player.getUUID(), now, ticks));
    }

    /**
     * 服务端每 tick：结算读条到期的舰载机。
     *
     * <p>WHY 由 tick 结算而不是等玩家再按一次 R：《武器/09》规定"读条完成时才从背包消耗足量弹药"，
     * 一次按键即一次完整操作。火炮的到期结算（原 {@code CannonReloadPhase.COMPLETE} 分支）在
     * 2026-09-26 随"关闭自动装填"被一并误删，已按同一语义恢复，见
     * {@code CannonReloading#tickCannonAutoReload}。
     */
    public static void tickAircraftReload(Player player) {
        if (player.level().isClientSide()) return;
        ItemStack coreStack = TransformationManager.findTransformedCore(player);
        if (coreStack.isEmpty()) return;
        Inventory inv = player.getInventory();
        long now = player.level().getGameTime();
        for (int slot = 0; slot < inv.items.size(); slot++) {
            tickReloadSlot(player, inv, slot, inv.items.get(slot), now);
        }
        tickReloadSlot(player, inv, 40, inv.offhand.get(0), now);
        if (now % 10 == 0) startAutomaticPreparation(player, inv, now);
    }

    private record Preparation(ItemStack stack, ResolvedAircraftStats stats, Item fuel, Item payload) {}

    private static void startAutomaticPreparation(Player player, Inventory inv, long now) {
        int coreSlot = com.piranport.combat.cannon.CannonInventory.findCoreSlotIndex(inv, player, -1);
        if (coreSlot == -1) return;
        List<Preparation> readyToStart = new ArrayList<>();
        Map<Item, Integer> demand = new HashMap<>();
        for (int slot = 0; slot <= 40; slot++) {
            if (slot >= inv.items.size() && slot != 40) continue;
            ItemStack stack = stackAt(inv, slot);
            if (!(stack.getItem() instanceof AircraftItem)) continue;
            WeaponCooldown cooldown = stack.get(ModDataComponents.WEAPON_COOLDOWN.get());
            boolean preparing = cooldown != null && cooldown.isOnCooldown(now);
            if (slot >= 9 && slot != 40 && !preparing) continue;
            AircraftDefinition definition = AircraftDefinitionService.resolve(stack);
            if (definition == null) continue;
            AircraftState state = AircraftDefinitionService.stateOf(stack);
            ResolvedAircraftStats stats = AircraftStatsService.resolve(definition);
            if (isReadyForSortie(state, definition, stats)) continue;
            Item fuel = AircraftSortieReadiness.needsFuel(state, stats) ? ModItems.FUEL.get() : null;
            Item payload = AircraftSortieReadiness.needsPayload(definition, state)
                    ? selectPayloadItem(player, inv, definition, slot, coreSlot) : null;
            if (fuel != null) demand.merge(fuel, 1, Integer::sum);
            if (payload != null) demand.merge(payload, 1, Integer::sum);
            if (!preparing && (payload != null || !AircraftSortieReadiness.needsPayload(definition, state))) {
                readyToStart.add(new Preparation(stack, stats, fuel, payload));
            }
        }
        if (readyToStart.isEmpty()) return;
        int airborne = AircraftIndex.snapshot(player.getUUID()).size();
        Map<Item, Integer> stock = new HashMap<>();
        for (ItemStack stack : inv.items) {
            if (!stack.isEmpty()) stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        ItemStack offhand = inv.offhand.getFirst();
        if (!offhand.isEmpty()) stock.merge(offhand.getItem(), offhand.getCount(), Integer::sum);
        for (Preparation preparation : readyToStart) {
            if (hasSurplus(player, preparation.fuel(), demand, stock, airborne)
                    && hasSurplus(player, preparation.payload(), demand, stock, airborne)) {
                startSortiePreparation(player, preparation.stack(), preparation.stats(), now);
            }
        }
    }

    private static boolean hasSurplus(Player player, Item item, Map<Item, Integer> demand,
                                      Map<Item, Integer> stock, int airborne) {
        return item == null || CreativeAmmoCache.isInfinite(player, item)
                || stock.getOrDefault(item, 0) >= airborne + demand.getOrDefault(item, 0);
    }

    private static void tickReloadSlot(Player player, Inventory inv, int slot, ItemStack stack, long now) {
        if (!(stack.getItem() instanceof AircraftItem)) return;
        WeaponCooldown cooldown = stack.get(ModDataComponents.WEAPON_COOLDOWN.get());
        if (cooldown == null || cooldown.endTick() <= 0 || cooldown.isOnCooldown(now)) return;
        int coreSlot = com.piranport.combat.cannon.CannonInventory.findCoreSlotIndex(inv, player, slot);
        if (coreSlot != -1) {
            commitSortieSupplies(player, inv, stack, slot, coreSlot, true);
        }
        // 找不到核心槽（变身已解除等）时也要清掉读条，否则物品上会永远留着一条不会完成的计时
        // 成功则状态已写入；失败（读条期间补给被拿走）则清掉读条退回未准备态，与火炮同规则
        stack.remove(ModDataComponents.WEAPON_COOLDOWN.get());
    }

    /** 是否已完成出击准备（判定规则见 {@link AircraftSortieReadiness}）。 */
    public static boolean isReadyForSortie(AircraftState state, AircraftDefinition definition,
                                           ResolvedAircraftStats stats) {
        return AircraftSortieReadiness.isReady(state, definition, stats);
    }

    /** 补给是否齐备；不齐时提示缺什么并返回 false（读条前置校验用）。 */
    private static boolean suppliesAvailable(Player player, Inventory inv,
                                             int weaponSlot, int coreSlot,
                                             AircraftDefinition definition, AircraftState state,
                                             ResolvedAircraftStats stats) {
        net.minecraft.world.item.Item payload = selectPayloadItem(player, inv, definition, weaponSlot, coreSlot);
        boolean payloadInfinite = payload != null && CreativeAmmoCache.isInfinite(player, payload);
        boolean fuelInfinite = CreativeAmmoCache.isInfinite(player, ModItems.FUEL.get());

        if (AircraftSortieReadiness.needsPayload(definition, state)
                && !payloadInfinite
                && findPayloadSlot(inv, payload, weaponSlot, coreSlot) < 0) {
            player.displayClientMessage(Component.translatable("message.piranportr.no_ammo"), true);
            return false;
        }
        if (AircraftSortieReadiness.needsFuel(state, stats)
                && !fuelInfinite
                && findPayloadSlot(inv, ModItems.FUEL.get(), weaponSlot, coreSlot) < 0) {
            player.displayClientMessage(Component.translatable("message.piranportr.aircraft_no_fuel_item"), true);
            return false;
        }
        return true;
    }

    /** 对海挂载物物品；无挂载概念的机型返回 null。 */
    private static net.minecraft.world.item.Item payloadItem(AircraftDefinition definition) {
        return definition.payloadItem() == null ? null : BuiltInRegistries.ITEM.get(definition.payloadItem());
    }

    /**
     * 本次装填实际使用的挂载物。
     *
     * <p>核航弹是普通航弹的替代装填项（副本/08），不写进 {@code payload_item}：
     * 白名单机型背包里带着核航弹时优先装核航弹，否则仍装普通航弹。这样同一架飞机
     * 可以按携带物切换弹种，而无需给每架飞机再定义一套"核弹版"物品。
     */
    private static net.minecraft.world.item.Item selectPayloadItem(Player player, Inventory inv,
                                                                   AircraftDefinition definition,
                                                                   int weaponSlot, int coreSlot) {
        ItemStack aircraftStack = stackAt(inv, weaponSlot);
        SelectedAmmoType selected = aircraftStack.get(ModDataComponents.SELECTED_AMMO_TYPE.get());
        if (definition.aircraftClass() == AircraftClass.LEVEL_BOMBER
                && selected != null && selected.hasSelection()) {
            if ("piranportr:aerial_bomb".equals(selected.ammoItemId())) {
                return payloadItem(definition);
            }
            if ("piranportr:nuclear_aerial_bomb".equals(selected.ammoItemId())
                    && definition.canCarryNuclearBomb()) {
                return ModItems.NUCLEAR_AERIAL_BOMB.get();
            }
        }
        if (definition.canCarryNuclearBomb()) {
            net.minecraft.world.item.Item nuclear = ModItems.NUCLEAR_AERIAL_BOMB.get();
            if (CreativeAmmoCache.isInfinite(player, nuclear)
                    || findPayloadSlot(inv, nuclear, weaponSlot, coreSlot) >= 0) {
                return nuclear;
            }
        }
        return payloadItem(definition);
    }

    /**
     * 执行一次出击补给事务：消耗 1 航空燃料（加满油）+ 1 对海挂载物。
     *
     * <p>先全量校验再消耗，避免"扣了油才发现没弹"导致状态半残。任一补给在读条期间被拿走
     * 就在这里中止，飞机保持未准备态（{@code warn} 控制是否提示）。
     */
    private static boolean commitSortieSupplies(Player player, Inventory inv, ItemStack aircraftStack,
                                                int weaponSlot, int coreSlot, boolean warn) {
        AircraftState state = AircraftDefinitionService.stateOf(aircraftStack);
        AircraftDefinition definition = AircraftDefinitionService.resolve(aircraftStack);
        if (definition == null) return false;
        ResolvedAircraftStats stats = AircraftStatsService.resolve(definition);

        boolean needsFuel = AircraftSortieReadiness.needsFuel(state, stats);
        boolean needsPayload = AircraftSortieReadiness.needsPayload(definition, state);
        if (!needsFuel && !needsPayload) return true;

        net.minecraft.world.item.Item payloadItem = selectPayloadItem(player, inv, definition,
                weaponSlot, coreSlot);
        boolean payloadInfinite = needsPayload && payloadItem != null
                && CreativeAmmoCache.isInfinite(player, payloadItem);
        boolean fuelInfinite = needsFuel
                && CreativeAmmoCache.isInfinite(player, ModItems.FUEL.get());
        int payloadSlot = needsPayload && !payloadInfinite && payloadItem != null
                ? findPayloadSlot(inv, payloadItem, weaponSlot, coreSlot) : -1;
        int fuelSlot = needsFuel && !fuelInfinite
                ? findPayloadSlot(inv, ModItems.FUEL.get(), weaponSlot, coreSlot) : -1;

        if (needsPayload && !payloadInfinite && payloadSlot < 0) {
            if (warn) player.displayClientMessage(Component.translatable("message.piranportr.no_ammo"), true);
            return false;
        }
        if (needsFuel && !fuelInfinite && fuelSlot < 0) {
            if (warn) player.displayClientMessage(
                    Component.translatable("message.piranportr.aircraft_no_fuel_item"), true);
            return false;
        }

        if (needsFuel) {
            if (!fuelInfinite) {
                stackAt(inv, fuelSlot).shrink(1);
            }
            state = state.withCurrentFuel(stats.fuelCapacity());
        }
        if (needsPayload) {
            if (!payloadInfinite) {
                stackAt(inv, payloadSlot).shrink(1);
            }
            state = state.withPayload(true, payloadItem == ModItems.NUCLEAR_AERIAL_BOMB.get());
        }
        aircraftStack.set(ModDataComponents.AIRCRAFT_STATE.get(), state);

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5f, 1.4f);
        if (warn) {
            player.displayClientMessage(Component.translatable("message.piranportr.aircraft_loaded",
                    aircraftStack.getHoverName()), true);
        }
        return true;
    }

    /** 取槽位对应的实际 ItemStack（40 = 副手）。消耗必须落在这个栈上，才能正确写回背包。 */
    private static ItemStack stackAt(Inventory inv, int slot) {
        return slot == 40 ? inv.offhand.get(0) : inv.items.get(slot);
    }

    /**
     * 查找背包内指定物品所在槽位（排除飞机自身槽位与核心槽位），未找到返回 -1。
     * 返回 40 代表副手。
     */
    private static int findPayloadSlot(Inventory inv, net.minecraft.world.item.Item item,
                                       int weaponSlot, int coreSlot) {
        for (int i = 0; i < inv.items.size(); i++) {
            if (i == coreSlot || i == weaponSlot) continue;
            ItemStack s = inv.items.get(i);
            if (!s.isEmpty() && s.getItem() == item) return i;
        }
        if (weaponSlot != 40 && coreSlot != 40) {
            ItemStack oh = inv.offhand.get(0);
            if (!oh.isEmpty() && oh.getItem() == item) return 40;
        }
        return -1;
    }

    // ===== Auto-launch (Phase 36) =====

    /**
     * Server-side: refuel + launch the first available FIGHTER in weapon slots.
     * Called by the auto-launch tick when phantoms are detected nearby.
     * Returns true if a fighter was launched.
     */
    public static boolean tryAutoLaunchFighter(Level level, Player player, ItemStack coreStack, int coreSlot) {
        if (!(coreStack.getItem() instanceof ShipCoreItem)) return false;
        if (level.isClientSide()) return false;

        // Refuel aircraft before checking.
        refillAircraftFuel(player, coreStack);

        Inventory inv = player.getInventory();
        SlotCooldowns cooldowns = coreStack.getOrDefault(
                ModDataComponents.SLOT_COOLDOWNS.get(), SlotCooldowns.EMPTY);
        long gameTime = level.getGameTime();

        for (int wi = 0; wi < 9; wi++) {
            if (wi == coreSlot) continue;
            if (cooldowns.isOnCooldown(wi, gameTime)) continue;
            // 玩家手持槽里的飞机是正在手动整备、准备自己放飞的那一架，自动升空不得代劳。
            // WHY：R 键装填会把手持飞机写成就绪，若自动升空只按“可出击”判定，玩家按完 R
            // 就会被下一 tick 自动放出去。航空/23 规定放飞仍由玩家右键主动输入；
            // 这里的自动升空只应接替玩家去放飞其它槽位里闲置且已就绪的战斗机。
            if (wi == inv.selected) continue;

            ItemStack weapon = inv.items.get(wi);
            if (weapon.isEmpty() || !(weapon.getItem() instanceof AircraftItem)) continue;
            AircraftDefinition definition = AircraftDefinitionService.resolve(weapon);
            if (definition == null) continue;
            if (!definition.usesBulletAttack()) continue;
            // 与手动放飞、tooltip、图标共用同一出击准备判定：只有真正 ready
            // （满油 + 需要挂载的机型已挂载）的飞机才允许自动升空。
            // 不能再用“油量 > 0”放行：半油或没完成整备的飞机会被自动升空提前消耗。
            AircraftState state = AircraftDefinitionService.stateOf(weapon);
            ResolvedAircraftStats stats = AircraftStatsService.resolve(definition);
            if (!AircraftSortieReadiness.isReady(state, definition, stats)) continue;

            launchAircraftInventoryMode(level, player, coreStack, inv, wi, coreSlot, cooldowns);
            com.piranport.debug.PiranPortDebug.event(
                    "Auto fighter launch | slot={} aircraft={}",
                    wi, BuiltInRegistries.ITEM.getKey(weapon.getItem()).getPath());
            return true;
        }
        return false;
    }
}
