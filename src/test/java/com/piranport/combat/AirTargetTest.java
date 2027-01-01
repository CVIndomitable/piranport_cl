package com.piranport.combat;

import com.google.gson.JsonParser;
import com.piranport.network.BattleReportPayload;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class AirTargetTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        ModRegistryFixture.bootstrapModEntities();
    }

    @Test
    void platformAtEdgeOfFootprintCountsButAdjacentWallDoesNot() {
        var box = new AABB(1, -10, 2, 2, -8, 3);
        var wall = Shapes.box(2, -12, 2, 3, -11, 3);
        var slab = Shapes.box(1.9, -13, 2, 3, -12.5, 3);
        var platform = Shapes.box(1, -13, 2, 2, -12, 3);
        assertEquals(3, AirTarget.clearance(box, List.of(wall)));
        assertEquals(2.5, AirTarget.clearance(box, List.of(wall, slab)));
        assertEquals(2, AirTarget.clearance(box, List.of(slab, platform)));
    }

    @Test
    void vanillaIdsExistAndModEntriesAreOptionalAndDisjoint() throws Exception {
        Set<String> all = new HashSet<>();
        for (String name : List.of("blacklist", "whitelist")) {
            Path path = Path.of("src/main/resources/data/piranportr/tags/entity_type/air_radar_" + name + ".json");
            Set<String> ids = new HashSet<>();
            for (var entry : JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonArray("values")) {
                String id;
                if (entry.isJsonObject()) {
                    id = entry.getAsJsonObject().get("id").getAsString();
                    assertFalse(entry.getAsJsonObject().get("required").getAsBoolean());
                } else {
                    id = entry.getAsString();
                    assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.parse(id)), id);
                }
                assertTrue(all.add(id), id);
                ids.add(id);
            }
            if (name.equals("blacklist")) assertTrue(ids.containsAll(List.of("minecraft:slime", "minecraft:horse",
                    "piranportr:deep_ocean_submarine", "piranportr:deep_ocean_high_submarine")));
            else assertTrue(ids.contains("touhou_little_maid:fairy"));
        }
    }

    @Test
    void finishUsesFlightAtImpactRatherThanSpecies() {
        var target = new TestFlyer();
        assertEquals(BattleReportPayload.DOWNED, HitNotifier.finishFlag(AirTarget.matches(target, null)));
        target.grounded = true;
        assertEquals(BattleReportPayload.SUNK, HitNotifier.finishFlag(AirTarget.matches(target, null)));
        target.grounded = false;
        target.inWater = true;
        assertEquals(BattleReportPayload.SUNK, HitNotifier.finishFlag(AirTarget.matches(target, null)));
    }

    @Test
    void rainDoesNotBlockFlightAndMultipleQueriesDoNotAdvanceTimers() {
        var entity = new TestFlyer();
        assertTrue(entity.isInWaterOrRain());
        assertTrue(AirTarget.matches(entity, null));
        entity.flying = false;
        assertFalse(AirTarget.matches(entity, null));
        var time = new AirTime();
        time.beginCandidate(false);
        entity.flying = true;
        for (int i = 0; i < 300; i++) assertFalse(AirTarget.matches(entity, time));
        for (int i = 0; i < 20; i++) time.update(false, 3);
        assertTrue(AirTarget.matches(entity, time));
        entity.grounded = true;
        assertFalse(AirTarget.matches(entity, time));
        entity.grounded = false;
        assertTrue(AirTarget.matches(entity, time));
        entity.inWater = true;
        assertFalse(AirTarget.matches(entity, time));
    }

    // 借用非白名单的原版类型模拟只实现飞行接口的模组生物。
    private static final class TestFlyer extends LivingEntity implements FlyingAnimal {
        boolean grounded;
        boolean inWater;
        boolean flying = true;

        TestFlyer() { super(EntityType.ZOMBIE, null); }
        @Override public boolean onGround() { return grounded; }
        @Override public boolean isFlying() { return flying; }
        @Override public boolean isInWaterOrRain() { return true; }
        @Override public boolean isInWater() { return inWater; }
        @Override public boolean isUnderWater() { return false; }
        @Override public boolean isInLava() { return false; }
        @Override public Iterable<ItemStack> getArmorSlots() { return List.of(); }
        @Override public ItemStack getItemBySlot(EquipmentSlot slot) { return ItemStack.EMPTY; }
        @Override public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}
        @Override public HumanoidArm getMainArm() { return HumanoidArm.RIGHT; }
    }
}
