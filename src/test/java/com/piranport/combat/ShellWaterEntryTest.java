package com.piranport.combat;

import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class ShellWaterEntryTest {
    // 水深只有一格，下方是海床。直接使用原版的流体形状、方块碰撞和射线检测。
    private record Pool(BlockState top) implements BlockGetter {
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public BlockState getBlockState(BlockPos pos) {
            if (pos.getY() == 62) return top;
            return (pos.getY() < 62 ? Blocks.STONE : Blocks.AIR).defaultBlockState();
        }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public int getHeight() { return 384; }
        public int getMinBuildHeight() { return -64; }
    }

    @Test
    void fastShallowImpactAndPartialFlightSegments() {
        ModRegistryFixture.bootstrap();
        var registry = BuiltInRegistries.FLUID;
        var previous = registry.getTags().collect(Collectors.toMap(
                pair -> pair.getFirst(), pair -> pair.getSecond().stream().toList()));
        try {
            registry.bindTags(Map.of(FluidTags.WATER, List.of(Fluids.WATER.builtInRegistryHolder(),
                    Fluids.FLOWING_WATER.builtInRegistryHolder())));
            Pool pool = new Pool(Blocks.WATER.defaultBlockState());
            Vec3 start = new Vec3(0, 66, 0.5);
            Vec3 bed = new Vec3(8, 62, 0.5);
            Vec3 entry = ShellWaterEntry.surface(pool, start, bed);
            assertNotNull(entry);
            assertEquals(62 + 8.0 / 9, entry.y, 1e-5);
            assertEquals((66 - entry.y) * 2, entry.x, 1e-5);
            assertNull(ShellWaterEntry.surface(pool, start, start.lerp(bed, .65)));
            assertNull(ShellWaterEntry.surface(pool, new Vec3(6, 62.6, .5), bed));
            assertNull(ShellWaterEntry.surface(pool, bed, start));
            assertNull(ShellWaterEntry.surface(new Pool(Blocks.STONE.defaultBlockState()), start, bed));
            assertNull(ShellWaterEntry.surface(new Pool(Blocks.LAVA.defaultBlockState()), start, bed));
            var flowing = new Pool(Fluids.FLOWING_WATER.getFlowing(4, false).createLegacyBlock());
            Vec3 low = ShellWaterEntry.surface(flowing, start, bed);
            assertNotNull(low);
            assertEquals(62 + 4.0 / 9, low.y, 1e-5);
        } finally {
            registry.bindTags(previous);
        }
    }
}
