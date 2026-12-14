package com.piranport.handler;

import com.piranport.aviation.AircraftIndex;
import com.piranport.combat.TransformationManager;
import net.minecraft.world.entity.LivingEntity;
import java.util.HashSet;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.entity.DungeonPortalEntity;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.entity.AircraftEntity;
import com.piranport.item.RadarItem;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.skill.SkillEnchantments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** One node per chart. Send only decorations; drawing the grid never loads terrain. */
public final class TownScrollChart {
    private TownScrollChart() {}

    public static void drawSea(byte[] colors) {
        for (int i = 0; i < colors.length; i++) {
            int x = i % 128, z = i / 128;
            boolean line = x % 16 == 0 || z % 16 == 0 || x == 127 || z == 127;
            colors[i] = MapColor.WATER.getPackedId(line ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL);
        }
    }

    public static ClientboundMapItemDataPacket packet(ServerPlayer player, MapId id) {
        List<MapDecoration> marks = new ArrayList<>();
        var level = player.serverLevel();
        var instance = DungeonInstanceManager.get(level).getInstanceForPlayer(player);
        if (instance != null) {
            long tile = DungeonNodeBoundary.playerTile(player);
            var stage = DungeonRegistry.INSTANCE.getStage(instance.getStageId());
            if (stage != null && tile == DungeonNodeBoundary.tile(player.blockPosition())) {
                for (String node : stage.nodes().keySet()) {
                    BlockPos center = instance.getNodeSpawnPos(node);
                    if (DungeonNodeBoundary.tile(center) != tile) continue;
                    var data = stage.nodes().get(node);
                    var spawns = instance.chartSpawns(node);
                    if (spawns.isEmpty() && ("ulan_activity".equals(data.script()) || "boss_intro".equals(data.script())
                            || (data.enemies() != null && data.escort() == null && data.script() == null))) {
                        spawns = Set.of(instance.getEnemySpawnPos(node));
                    }
                    for (BlockPos spawn : spawns) {
                        marks.add(mark(MapDecorationTypes.RED_X, center, spawn.getX(), spawn.getZ(), 0));
                    }
                    var portals = instance.chartPortals(node);
                    if (portals.isEmpty() && instance.getClearedNodes().contains(node)) {
                        // Older saves have no chart positions. Query loaded entities only.
                        for (var portal : level.getEntitiesOfClass(DungeonPortalEntity.class,
                                new AABB(center).inflate(DungeonConstants.NODE_AREA_SIZE / 2.0),
                                p -> instance.getInstanceId().equals(p.getInstanceId()) && node.equals(p.getNodeId()))) {
                            instance.recordPortal(node, portal.blockPosition());
                        }
                        portals = instance.chartPortals(node);
                    }
                    for (var portal : portals) marks.add(mark(MapDecorationTypes.BLUE_MARKER, center,
                            portal.getX() + 0.5, portal.getZ() + 0.5, 0));
                    addContacts(player, center, marks);
                    marks.add(mark(MapDecorationTypes.PLAYER, center, player.getX(), player.getZ(), player.getYRot()));
                    break;
                }
            }
        }
        return new ClientboundMapItemDataPacket(id, (byte) 2, true, marks, null);
    }

    private static void addContacts(ServerPlayer player, BlockPos center, List<MapDecoration> marks) {
        var core = TransformationManager.findTransformedCore(player);
        Set<Integer> echoes = new HashSet<>();
        for (var craft : AircraftIndex.snapshot(player.getUUID())) {
            if (!craft.isAlive() || !DungeonNodeBoundary.sameNode(player, craft) || !craft.hasSonar()) continue;
            var state = craft.getFlightState();
            if (state == AircraftEntity.FlightState.CRUISING || state == AircraftEntity.FlightState.ATTACKING) {
                echoes.addAll(ChartEchoes.read(craft));
            }
        }
        int limit = player.server.getPlayerList().getSimulationDistance() * 16 - 8;
        if (!core.isEmpty() && TransformationManager.hasSonarEquipped(player, core)) {
            double radius = Math.min(limit, TransformationManager.getEquippedSonarRadius(player, core));
            for (int id : ChartEchoes.read(player)) {
                if (player.serverLevel().getEntity(id) instanceof LivingEntity target
                        && PlayerDetectionTick.inPassiveSonar(player, target, radius)) echoes.add(id);
            }
        }
        for (int id : echoes) {
            if (player.serverLevel().getEntity(id) instanceof LivingEntity target && target.isAlive()
                    && target != player && DungeonNodeBoundary.sameNode(player, target)) {
                marks.add(mark(MapDecorationTypes.PURPLE_BANNER, center, target.getX(), target.getZ(), 0));
            }
        }
        if (core.isEmpty()) return;
        int surface = 0, air = 0;
        for (RadarItem radar : TransformationManager.getEquippedRadars(core)) {
            switch (radar.getTarget()) {
                case SURFACE -> surface = Math.max(surface, radar.getRange());
                case AIR -> air = Math.max(air, radar.getRange());
            }
        }
        if (surface == 0 && air == 0) return;
        int bonus = SkillEnchantments.has(player, "cold_war_vanguard") ? 16 : 0;
        int range = effectiveRange(surface, bonus, limit);
        if (range > 0) addSurfaceContacts(player, center, marks, range);
        int airRange = effectiveRange(air, bonus, limit);
        if (airRange == 0) return;
        for (var plane : player.serverLevel().getEntitiesOfClass(AircraftEntity.class,
                player.getBoundingBox().inflate(airRange))) {
            if (plane.isAlive() && plane.isDeepOceanAircraft() && DungeonNodeBoundary.sameNode(player, plane)
                    && player.distanceToSqr(plane) <= airRange * airRange) {
                marks.add(mark(MapDecorationTypes.YELLOW_BANNER, center, plane.getX(), plane.getZ(), 0));
            }
        }
    }

    static int effectiveRange(int base, int bonus, int limit) {
        return base > 0 ? Math.min(base + bonus, limit) : 0;
    }

    private static void addSurfaceContacts(ServerPlayer player, BlockPos center, List<MapDecoration> marks, int range) {
        for (var enemy : player.serverLevel().getEntitiesOfClass(AbstractDeepOceanEntity.class,
                player.getBoundingBox().inflate(range))) {
            if (enemy.isAlive() && DungeonNodeBoundary.sameNode(player, enemy)
                    && player.distanceToSqr(enemy) <= range * range
                    && !PlayerDetectionTick.isUnderwaterTarget(enemy) && !PlayerDetectionTick.isAirborneTarget(enemy)) {
                marks.add(mark(MapDecorationTypes.RED_MARKER, center, enemy.getX(), enemy.getZ(), enemy.getYRot()));
            }
        }
    }

    // Vanilla decorations have two coordinate units per pixel, north is negative Z.
    static byte coordinate(double offset) {
        return (byte) Math.clamp(Math.round(offset * 256 / DungeonConstants.NODE_AREA_SIZE), -128, 127);
    }

    private static MapDecoration mark(Holder<MapDecorationType> type, BlockPos center, double x, double z, float yaw) {
        return new MapDecoration(type, coordinate(x - center.getX()), coordinate(z - center.getZ()),
                (byte) (Math.round(yaw / 22.5f) & 15), Optional.empty());
    }
}
