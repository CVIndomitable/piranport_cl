package com.piranport.combat;

import com.piranport.PiranPort;
import com.piranport.entity.*;
import com.piranport.network.BattleReportPayload;
import com.piranport.network.BattleReportPayload.Weapon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 仅在服务端记录武器战果。一次弹体对同一目标的直击与爆炸各计伤害，合计一次命中。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class HitNotifier {
    private HitNotifier() {}

    private static final Set<UUID> optedOut = ConcurrentHashMap.newKeySet();
    private static final Map<DamageSource, Entity> sources = new IdentityHashMap<>();
    private static final Map<Impact, Result> results = new LinkedHashMap<>();

    private record Impact(Entity shot, Entity target) {}
    private record Group(ServerPlayer player, int targetId, Weapon weapon) {}

    private static final class Result {
        final ServerPlayer player;
        Weapon weapon;
        float before;
        float damage;
        int flags;
        int finish;

        Result(ServerPlayer player, Weapon weapon) {
            this.player = player;
            this.weapon = weapon;
        }
    }

    public static boolean isEnabled(UUID playerId) {
        return !optedOut.contains(playerId);
    }

    public static void setEnabled(UUID playerId, boolean enabled) {
        if (enabled) optedOut.remove(playerId);
        else optedOut.add(playerId);
    }

    public static void onPlayerLogout(UUID playerId) {
        optedOut.remove(playerId);
    }

    /** 航弹、机枪和空投鱼雷的伤害源可能指向飞机；近防炮没有弹体。只标记本次伤害，不改原版归属。 */
    public static DamageSource tag(Entity shot, DamageSource source) {
        if (!shot.level().isClientSide() && (shot instanceof ServerPlayer || shot != source.getDirectEntity())) sources.put(source, shot);
        return source;
    }

    private static Result find(Entity shot, Entity target) {
        if (shot == null || target.level().isClientSide()) return null;
        Entity owner = shot instanceof Projectile projectile ? projectile.getOwner() : shot;
        if (owner instanceof AircraftEntity aircraft) owner = aircraft.getOwner();
        if (!(owner instanceof ServerPlayer player) || player == target || !isEnabled(player.getUUID())) return null;
        Weapon weapon = switch (shot) {
            case CannonProjectileEntity shell -> Weapon.SHELL;
            case SanshikiPelletEntity pellet -> Weapon.SHELL;
            case TorpedoEntity torpedo -> Weapon.TORPEDO;
            case AerialBombEntity bomb -> Weapon.BOMB;
            case MissileEntity missile -> Weapon.MISSILE;
            case DepthChargeEntity charge -> Weapon.DEPTH_CHARGE;
            case BulletEntity bullet -> Weapon.GUN;
            case RailgunProjectileEntity railgun -> Weapon.SHELL;
            case ServerPlayer ignored -> Weapon.CIWS;
            default -> null;
        };
        if (weapon == null) return null;
        // 投射物接触的是龙的部位，LivingDamageEvent 报的却是本体；二者必须落在同一次命中。
        Entity victim = DragonDeathProtection.canonicalTarget(target);
        return results.computeIfAbsent(new Impact(shot, victim), key -> new Result(player, weapon));
    }

    private static Result fromDamage(DamageSource source, Entity target) {
        if (target.level().isClientSide()) return null;
        Entity shot = sources.get(source);
        if (shot == null && source.getDirectEntity() instanceof Projectile projectile) shot = projectile;
        return find(shot, target);
    }

    /** 直接碰到无生命值的实体或伤害被完全吸收时，也需要给出命中确认。 */
    public static void contact(Projectile shot, Entity target) {
        // 致命弹的实伤已经由 Post 记录；返航时碰到部位的后续弹不能再报一次空命中。
        if (!DragonDeathProtection.isDyingDragon(target)) find(shot, target);
    }

    public static void overpenetration(Projectile shot, Entity target) {
        Result hit = find(shot, target);
        if (hit != null) hit.weapon = Weapon.OVERPEN;
    }

    public static void fire(Projectile shot, Entity target) {
        Result hit = find(shot, target);
        if (hit != null) hit.flags |= BattleReportPayload.FIRE;
    }

    public static void critical(DamageSource source, Entity target) {
        Result hit = fromDamage(source, target);
        if (hit != null) hit.flags |= BattleReportPayload.CRITICAL;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeDamage(LivingDamageEvent.Pre event) {
        Result hit = fromDamage(event.getSource(), event.getEntity());
        if (hit != null) hit.before = event.getEntity().getHealth();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void afterDamage(LivingDamageEvent.Post event) {
        Result hit = fromDamage(event.getSource(), event.getEntity());
        if (hit == null) return;
        // Post 的数值可能超过目标剩余血量。按实际扣血封顶，盾、吸收和过量伤害不计入。
        float left = event.getEntity().getHealth();
        float lost = healthLost(hit.before, left, event.getNewDamage());
        hit.damage += lost;
        // 在致死伤害结算时就记录飞行状态，避免死亡后落地或清理飞行数据导致误判。
        if (lost > 0 && left <= 0) hit.finish = finishFlag(AirTarget.matches(event.getEntity()));
    }

    static int finishFlag(boolean airborne) {
        return airborne ? BattleReportPayload.DOWNED : BattleReportPayload.SUNK;
    }

    // 只确认 Post 已标记的致命弹，不能把同刻其他命中也算作击杀。返航时的 1 血不是保命。
    static int confirmedFinish(int lethalFlag, boolean alive, boolean dragonDeathFlight) {
        return !alive || dragonDeathFlight ? lethalFlag : 0;
    }

    static float healthLost(float before, float after, float amount) {
        float lost = Math.min(amount, before - Math.max(0, after));
        return Float.isFinite(lost) && lost > 0 ? lost : 0;
    }

    /** 舰载机有自己的耐久结算，不触发 LivingDamageEvent。 */
    public static void aircraftDamage(AircraftEntity target, DamageSource source, int before, int after) {
        Result hit = fromDamage(source, target);
        if (hit == null) return;
        hit.damage += Math.max(0, before - after);
        if (before > 0 && after == 0) hit.finish = BattleReportPayload.DOWNED;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void flush(ServerTickEvent.Post event) {
        sources.clear();
        if (results.isEmpty()) return;
        Map<Group, BattleReportPayload> packets = new LinkedHashMap<>();
        try {
            results.forEach((impact, hit) -> {
                Entity target = impact.target;
                ServerPlayer player = hit.player;
                if (player.hasDisconnected() || !isEnabled(player.getUUID()) || player.level() != target.level()) return;
                // 等本刻的不死图腾、损管等保命机制完成，再确认终结战果。
                if (hit.finish != 0) {
                    hit.flags |= confirmedFinish(hit.finish, target.isAlive(), DragonDeathProtection.isDyingDragon(target));
                }
                Group group = new Group(player, target.getId(), hit.weapon);
                packets.merge(group, new BattleReportPayload(target.getId(), target.getName(), hit.weapon,
                        1, hit.damage, hit.flags), BattleReportPayload::merge);
            });
        } finally {
            results.clear();
        }
        packets.forEach((group, payload) -> PacketDistributor.sendToPlayer(group.player, payload));
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        results.clear();
        sources.clear();
        optedOut.clear();
    }
}
