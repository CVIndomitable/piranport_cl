package com.piranport.npc.ai;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FleetGroupFormationYawTest {
    private static final double EPSILON = 1.0E-9;

    @Test
    void singleLineStaysBehindTheLeaderHeading() {
        FleetGroup group = new FleetGroup(UUID.randomUUID());
        group.setFormation(FleetGroup.FormationType.SINGLE_LINE);
        List<FleetHull> hulls = List.of(new FleetHull(2.0, 1.0), new FleetHull(1.0, 0.5));

        Vec3 offset = group.getFormationOffset(1, hulls, Vec3.ZERO, 90.0F);

        assertEquals(4.0, offset.x, EPSILON);
        assertEquals(0.0, offset.y, EPSILON);
        assertEquals(0.0, offset.z, EPSILON);
    }

    @Test
    void formationPlanningVectorMatchesTheLeaderHeadingOverload() {
        FleetGroup group = new FleetGroup(UUID.randomUUID());
        group.setFormation(FleetGroup.FormationType.SINGLE_LINE);
        List<FleetHull> hulls = List.of(new FleetHull(2.0, 1.0), new FleetHull(1.0, 0.5));

        Vec3 byYaw = group.getFormationOffset(1, hulls, Vec3.ZERO, 0.0F);
        Vec3 byForwardVector = group.getFormationOffset(1, hulls, Vec3.ZERO, new Vec3(0, 0, 1));

        assertEquals(byYaw.x, byForwardVector.x, EPSILON);
        assertEquals(byYaw.y, byForwardVector.y, EPSILON);
        assertEquals(byYaw.z, byForwardVector.z, EPSILON);
    }
}
