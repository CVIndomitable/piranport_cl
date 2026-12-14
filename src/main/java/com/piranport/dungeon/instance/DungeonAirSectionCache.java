package com.piranport.dungeon.instance;

import com.mojang.serialization.DataResult;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.function.Supplier;

/** 仅在一次副本区块写出期间复用纯空气的方块状态编码。光照、生物群系等仍逐段写出。 */
public final class DungeonAirSectionCache {
    private Tag air;

    public DataResult<Tag> encode(PalettedContainer<?> states, Supplier<DataResult<Tag>> original) {
        // hasOnlyAir 会合并洞穴空气等状态。只接受原版容器且整张调色板都为普通空气；
        // 写过其它方块、全局调色板和第三方容器一律交给原编码器。
        if (states.getClass() != PalettedContainer.class
                || states.maybeHas(state -> state != Blocks.AIR.defaultBlockState())) return original.get();
        if (air != null) return DataResult.success(air.copy());
        DataResult<Tag> encoded = original.get();
        // 存档事件可以修改单独区段的 NBT，不能让不同区段共享可变对象。
        encoded.result().ifPresent(tag -> air = tag.copy());
        return encoded;
    }
}
