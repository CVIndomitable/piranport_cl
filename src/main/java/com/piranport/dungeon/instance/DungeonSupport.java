package com.piranport.dungeon.instance;

import com.piranport.aviation.AircraftLaunchService;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.entity.CannonProjectileEntity;
import com.piranport.entity.TorpedoEntity;
import com.piranport.registry.ModEntityTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

final class DungeonSupport {
    private DungeonSupport() {}

    static int suppression(DungeonInstance instance, NodeData node) {
        var stage = DungeonRegistry.INSTANCE.getStage(instance.getStageId());
        if (stage == null) return 0;
        int count = 0;
        for (String id : instance.bossHistory(node.nodeId())) {
            NodeData source = stage.nodes().get(id);
            if (source != null && source.effect() == NodeData.Effect.SUPPRESS && ++count == 3) break;
        }
        return count;
    }

    static void launch(ServerLevel level, DungeonInstance instance, StageData stage, NodeData boss, List<Entity> fleet) {
        var effects = EnumSet.noneOf(NodeData.Effect.class);
        for (String id : instance.bossHistory(boss.nodeId())) {
            var source = stage.nodes().get(id);
            if (source != null) effects.add(source.effect());
        }
        effects.remove(NodeData.Effect.NONE);
        effects.remove(NodeData.Effect.SUPPRESS);
        if (effects.isEmpty()) return;
        var targets = fleet.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).toList();
        if (targets.isEmpty()) return;
        float damage = (float) (com.piranport.config.ModEquipmentConfig.DUNGEON_SUPPORT_DAMAGE.get()
                * DungeonScaling.effectiveDifficulty(boss.difficultyScale(), stage.difficultyScale()));
        var title = Component.empty();
        for (var effect : effects) {
            if (!title.getSiblings().isEmpty()) title.append(" / ");
            title.append(Component.translatable("dungeon.piranport.support." + effect.name().toLowerCase(Locale.ROOT)));
            LivingEntity target = targets.get(level.random.nextInt(targets.size()));
            Vec3 origin = Vec3.atCenterOf(instance.getNodeSpawnPos(boss.nodeId()));
            Vec3 start = target.position().add(new Vec3(origin.x - target.getX(), 0, origin.z - target.getZ()).normalize().scale(48));
            Entity unit;
            switch (effect) {
                case AIR -> {
                    var plane = AircraftLaunchService.createAutonomous(level, start.add(0, 22, 0), "piranport:b25_bomber", target, null);
                    if (plane == null) continue;
                    plane.setDungeonSupportDamage(damage);
                    unit = plane;
                }
                case SHORE -> {
                    var shell = new CannonProjectileEntity(ModEntityTypes.CANNON_PROJECTILE.get(), level);
                    shell.setDamage(damage);
                    shell.setPos(start.add(0, 12, 0));
                    shell.setDeltaMovement(target.getEyePosition().subtract(shell.position()).scale(1.0 / 12));
                    unit = shell;
                }
                case SUBMARINE -> {
                    var torpedo = new TorpedoEntity(ModEntityTypes.TORPEDO_ENTITY.get(), level);
                    torpedo.setDamage(damage);
                    torpedo.setPos(start.x, com.piranport.dungeon.DungeonConstants.SEA_LEVEL - 1, start.z);
                    torpedo.setDeltaMovement(target.position().subtract(start).normalize().scale(torpedo.getTorpedoSpeed()));
                    unit = torpedo;
                }
                default -> throw new IllegalStateException(effect.name());
            }
            unit.addTag("dungeon_instance_" + instance.getInstanceId());
            unit.addTag("dungeon_node_" + boss.nodeId());
            level.addFreshEntity(unit);
        }
        for (var player : DungeonInstanceManager.get(level).getPresentPlayers(instance, level.getServer())) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(title));
        }
    }
}
