package com.piranport.dungeon.instance;

import com.mojang.serialization.DataResult;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class DungeonAirSectionCacheTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void airCopiesAreIndependentAndNeverMaskLaterChangesOrOtherAirTypes() {
        var codec = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC,
                PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());
        var cache = new DungeonAirSectionCache();
        var states = section(Blocks.AIR);
        var expected = codec.encodeStart(NbtOps.INSTANCE, states).getOrThrow();
        var first = cache.encode(states, () -> codec.encodeStart(NbtOps.INSTANCE, states)).getOrThrow();
        ((CompoundTag) first).remove("palette");
        var next = cache.encode(section(Blocks.AIR), () -> fail("纯空气重复打包")).getOrThrow();
        assertEquals(expected, next);
        ((CompoundTag) next).remove("palette");
        assertEquals(expected, cache.encode(states, () -> fail("缓存被上一段修改")).getOrThrow());

        states.set(15, 15, 15, Blocks.STONE.defaultBlockState());
        for (var input : java.util.List.of(states, section(Blocks.CAVE_AIR), section(Blocks.VOID_AIR), section(Blocks.WATER))) {
            var tag = cache.encode(input, () -> codec.encodeStart(NbtOps.INSTANCE, input)).getOrThrow();
            assertEquals(codec.encodeStart(NbtOps.INSTANCE, input).getOrThrow(), tag);
            var restored = codec.parse(NbtOps.INSTANCE, tag).getOrThrow();
            assertSame(input.get(0, 0, 0), restored.get(0, 0, 0));
            assertSame(input.get(15, 15, 15), restored.get(15, 15, 15));
        }
    }

    @Test
    void failedEncodingDoesNotPoisonThisOrAnotherChunk() {
        var cache = new DungeonAirSectionCache();
        var states = section(Blocks.AIR);
        assertTrue(cache.encode(states, () -> DataResult.error(() -> "failed")).isError());
        assertTrue(cache.encode(states, () -> DataResult.success(new CompoundTag())).isSuccess());
        assertTrue(new DungeonAirSectionCache().encode(states, () -> DataResult.error(() -> "failed")).isError());
    }

    private static PalettedContainer<BlockState> section(Block block) {
        return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, block.defaultBlockState(),
                PalettedContainer.Strategy.SECTION_STATES);
    }
}
