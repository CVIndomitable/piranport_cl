package com.piranport.npc.ai;

import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("mc-bootstrap")
class ShipMovementTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        ModRegistryFixture.bootstrapLivingEntities();
    }

    @Test
    void bodyFollowsTravelInAllEightDirectionsWithoutChangingGazeOrBuoyancy() {
        var ship = new TestShip();
        ship.setYHeadRot(37);
        ship.setDeltaMovement(0, 0.04, 0);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                Vec3 velocity = new Vec3(x, 0, z).normalize().scale(0.14);
                ShipMovement.setHorizontalVelocity(ship, velocity);

                assertEquals(new Vec3(velocity.x, 0.04, velocity.z), ship.getDeltaMovement());
                assertEquals(37, ship.getYHeadRot());
                assertEquals(ship.getYRot(), ship.yBodyRot);
                assertEquals(1.0, ship.getForward().normalize().dot(velocity.normalize()), 1.0E-6);
            }
        }
    }

    @Test
    void arrivalAndVerticalMotionKeepLastHeading() {
        var ship = new TestShip();
        ship.setDeltaMovement(0, -0.05, 0);
        ShipMovement.setHorizontalVelocity(ship, new Vec3(0.12, 0, 0));
        ShipMovement.setHorizontalVelocity(ship, Vec3.ZERO);

        assertEquals(new Vec3(0, -0.05, 0), ship.getDeltaMovement());
        assertEquals(-90, ship.getYRot());
        assertEquals(-90, ship.yBodyRot);
    }

    @Test
    void followerTurnsOnlyAfterBrakingThroughZero() {
        var ship = new TestShip();
        Vec3 leader = new Vec3(-0.12, 0, 0);
        Vec3 velocity = new Vec3(0.06, 0, 0);
        for (float expectedYaw : new float[]{-90, -90, 90}) {
            velocity = DeepOceanMovementPhysics.approachVelocity(velocity, leader, 0.03, 0.03);
            ship.setDeltaMovement(velocity);
            ShipMovement.faceMovement(ship);
            assertEquals(expectedYaw, ship.yBodyRot);
        }
    }

    // 只用原版的速度、身体和视线字段，测试不需要加载世界或运行 AI。
    private static final class TestShip extends LivingEntity {
        TestShip() { super(EntityType.ZOMBIE, null); }
        @Override public Iterable<ItemStack> getArmorSlots() { return List.of(); }
        @Override public ItemStack getItemBySlot(EquipmentSlot slot) { return ItemStack.EMPTY; }
        @Override public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}
        @Override public HumanoidArm getMainArm() { return HumanoidArm.RIGHT; }
    }
}
