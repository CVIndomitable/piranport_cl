package com.piranport.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.piranport.dungeon.instance.DungeonAirSectionCache;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(ChunkSerializer.class)
abstract class ChunkSerializerMixin {
    // 只包住方块状态的编码。其它版本或整合包若替换了该调用点，沿用原保存路径。
    @WrapOperation(method = "write", require = 0,
            slice = @Slice(from = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/level/chunk/LevelChunkSection;getStates()Lnet/minecraft/world/level/chunk/PalettedContainer;"),
                    to = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBiomes()Lnet/minecraft/world/level/chunk/PalettedContainerRO;")),
            at = @At(value = "INVOKE", target =
                    "Lcom/mojang/serialization/Codec;encodeStart(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;",
                    remap = false))
    private static DataResult<Tag> piranport$encodeSection(Codec<?> codec, DynamicOps<Tag> ops, Object value,
            Operation<DataResult<Tag>> original, ServerLevel level,
            @Share("piranportAir") LocalRef<DungeonAirSectionCache> cache) {
        if (ops != NbtOps.INSTANCE || !(value instanceof PalettedContainer<?> states)
                || !DungeonNodeBoundary.applies(level)) return original.call(codec, ops, value);
        if (cache.get() == null) cache.set(new DungeonAirSectionCache());
        return cache.get().encode(states, () -> original.call(codec, ops, value));
    }
}
