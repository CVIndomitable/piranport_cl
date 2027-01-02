package com.piranport.dungeon.instance;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DungeonFleetApproachTest {
    @Test
    void interceptorsFromBothSidesConvergeOnEscortLane() {
        BlockPos center = new BlockPos(256, 64, 256);
        for (int wave = 1; wave <= 3; wave++) {
            BlockPos goal = DungeonFleetApproach.intercept(center, wave);
            assertEquals(new int[]{264, 360, 440}[wave - 1], goal.getX());
            assertEquals(256, goal.getZ());
            Vec3 pos = switch (wave) {
                case 1 -> new Vec3(148.5, 64, 148.5);
                case 2 -> new Vec3(224.5, 64, 364.5);
                default -> new Vec3(464.5, 64, 236.5);
            };
            for (int tick = 0; tick < 1300; tick++) {
                pos = pos.add(DungeonFleetApproach.approachVelocity(pos, goal));
            }
            assertTrue(pos.distanceTo(Vec3.atBottomCenterOf(goal)) <= 8);
        }
    }

    @Test
    void advancesTowardCenterAndStopsAtArrival() {
        BlockPos center = new BlockPos(1280, 64, 1280);
        Vec3 velocity = DungeonFleetApproach.approachVelocity(new Vec3(1408, 64, 1408), center);
        assertTrue(velocity.x < 0);
        assertTrue(velocity.z < 0);
        assertEquals(0.14, velocity.horizontalDistance(), 1e-9);
        assertEquals(Vec3.ZERO, DungeonFleetApproach.approachVelocity(new Vec3(1281, 64, 1281), center));
    }

    @Test
    void runsOnlyForActiveUnclearedNodeWithPresentPlayer() {
        DungeonInstance instance = new DungeonInstance(UUID.randomUUID(), "test", 0);
        instance.setState(DungeonInstance.State.ACTIVE);
        assertTrue(instance.beginNode("A"));
        assertTrue(DungeonFleetApproach.shouldRun(instance, "A", true));
        assertFalse(DungeonFleetApproach.shouldRun(instance, "A", false));
        assertFalse(DungeonFleetApproach.shouldRun(instance, "B", true));
        instance.setState(DungeonInstance.State.SUSPENDED);
        assertFalse(DungeonFleetApproach.shouldRun(instance, "A", true));
        instance.setState(DungeonInstance.State.ACTIVE);
        assertTrue(instance.clearNode("A"));
        assertFalse(DungeonFleetApproach.shouldRun(instance, "A", true));
    }

    @Test
    void aircraftPrefetchStaysInThisArenaAndPrioritizesTheActualNextStep() {
        assertEquals(new ChunkPos(1, 0), ahead(13, 8, 0.5, 0));
        assertEquals(new ChunkPos(1, 1), ahead(15.8, 15.8, 0.4, 0.4));
        assertEquals(new ChunkPos(1, 0), ahead(15.8, 14, 0.4, 0.4));
        assertEquals(new ChunkPos(31, 0), ahead(511, 8, 0.5, 0));
        assertEquals(new ChunkPos(-1, -1), ahead(-1, -8, 0.5, 0));
        assertEquals(new ChunkPos(-2, -1), ahead(-15.8, -8, -0.5, 0));
    }

    private static ChunkPos ahead(double x, double z, double vx, double vz) {
        Vec3 pos = new Vec3(x, 80, z), velocity = new Vec3(vx, 0, vz);
        return DungeonFleetApproach.flightDestination(new ChunkPos(BlockPos.containing(pos)),
                BlockPos.containing(pos.add(velocity)), pos, velocity);
    }

    @Test
    void preservesJourneyAcrossRestart() {
        UUID entity = UUID.randomUUID();
        UUID instance = UUID.randomUUID();
        ChunkPos chunk = new ChunkPos(-12, 44);
        CompoundTag item = new CompoundTag();
        item.putUUID("Entity", entity);
        item.putUUID("Instance", instance);
        item.putString("Node", "A");
        item.putLong("Chunk", chunk.toLong());
        ListTag list = new ListTag();
        list.add(item);
        CompoundTag input = new CompoundTag();
        input.put("Journeys", list);

        CompoundTag saved = DungeonFleetApproach.load(input, null).save(new CompoundTag(), null);
        CompoundTag restored = saved.getList("Journeys", 10).getCompound(0);
        assertEquals(entity, restored.getUUID("Entity"));
        assertEquals(instance, restored.getUUID("Instance"));
        assertEquals("A", restored.getString("Node"));
        assertEquals(chunk.toLong(), restored.getLong("Chunk"));
    }
}
