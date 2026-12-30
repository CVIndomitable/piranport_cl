package com.piranport.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class AbyssalBaseStructure extends Structure {
    public static final MapCodec<AbyssalBaseStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(settingsCodec(instance),
                    StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(base -> base.startPool),
                    HeightProvider.CODEC.fieldOf("start_height").forGetter(base -> base.startHeight),
                    ResourceLocation.CODEC.listOf().fieldOf("templates_with_runway").forGetter(base -> base.runways))
                    .apply(instance, AbyssalBaseStructure::new));

    private static final int MAX_ATTEMPTS = 24;
    private static final Map<String, List<BlockPos>> APPROACHES = Map.of(
            "piranportr:abyssal_base_1", List.of(new BlockPos(10, 0, 0), new BlockPos(10, 0, 20)),
            "piranportr:abyssal_base_2", List.of(new BlockPos(12, 0, 3), new BlockPos(12, 0, 21)));

    private final Holder<StructureTemplatePool> startPool;
    private final HeightProvider startHeight;
    private final List<ResourceLocation> runways;

    private AbyssalBaseStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool,
                                HeightProvider startHeight, List<ResourceLocation> runways) {
        super(settings);
        this.startPool = startPool;
        this.startHeight = startHeight;
        this.runways = List.copyOf(runways);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var random = context.random();
        var heightContext = new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor());
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            BlockPos origin = context.chunkPos().getBlockAt(
                    random.nextInt(16), startHeight.sample(random, heightContext), random.nextInt(16));
            var candidate = net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement.addPieces(
                    context, startPool, Optional.empty(), 1, origin, false, Optional.empty(), 80,
                    net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup.EMPTY,
                    JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS);
            if (candidate.isEmpty() || !isAllowedBiome(context, candidate.get().position())) continue;
            var builder = candidate.get().getPiecesBuilder();
            var pieces = builder.build().pieces();
            if (pieces.size() == 1 && pieces.getFirst() instanceof PoolElementStructurePiece piece
                    && isValidSite(context, piece)) {
                return Optional.of(new GenerationStub(candidate.get().position(), com.mojang.datafixers.util.Either.right(builder)));
            }
        }
        return Optional.empty();
    }

    private boolean isAllowedBiome(GenerationContext context, BlockPos pos) {
        return context.validBiome().test(context.biomeSource().getNoiseBiome(
                pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2, context.randomState().sampler()));
    }

    private boolean isValidSite(GenerationContext context, PoolElementStructurePiece piece) {
        var ops = context.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var encoded = StructurePoolElement.CODEC.encodeStart(ops, piece.getElement()).result().orElse(null);
        if (!(encoded instanceof CompoundTag element)) return false;
        ResourceLocation location = ResourceLocation.tryParse(element.getString("location"));
        if (location == null) return false;
        StructureTemplate template = context.structureTemplateManager().get(location).orElse(null);
        if (template == null) return false;

        int seaLevel = context.chunkGenerator().getSeaLevel();
        int base = piece.getPosition().getY();
        if (Math.abs(base - seaLevel) > 4) return false;
        CompoundTag data = template.save(new CompoundTag());
        var palette = data.getList("palette", Tag.TAG_COMPOUND);
        Map<BlockPos, Integer> tops = new HashMap<>();
        for (Tag entry : data.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) entry;
            String id = palette.getCompound(block.getInt("state")).getString("Name");
            if (id.equals("minecraft:air") || id.equals("minecraft:structure_void")
                    || id.equals("minecraft:structure_block") || id.equals("minecraft:jigsaw")) continue;
            var coords = block.getList("pos", Tag.TAG_INT);
            BlockPos pos = worldPosition(piece, new BlockPos(coords.getInt(0), coords.getInt(1), coords.getInt(2)));
            if (id.equals("minecraft:chest") || id.equals("piranportr:dungeon_lectern")) {
                if (pos.getY() < firstFree(context, pos, Heightmap.Types.OCEAN_FLOOR_WG)
                        || pos.getY() < seaLevel - 2) return false;
            }
            tops.merge(pos.atY(0), pos.getY(), Math::max);
        }

        boolean exposed = false;
        for (var column : tops.entrySet()) {
            int surface = firstFree(context, column.getKey(), Heightmap.Types.WORLD_SURFACE_WG);
            int floor = firstFree(context, column.getKey(), Heightmap.Types.OCEAN_FLOOR_WG);
            if (surface > floor && surface - column.getValue() - 1 > 2) return false;
            if (column.getValue() >= surface) exposed = true;
        }
        if (!exposed) return false;
        if (!runways.contains(location)) return true;
        var ends = APPROACHES.get(location.toString());
        return ends != null && ends.stream().allMatch(end -> {
            BlockPos pos = worldPosition(piece, end);
            return pos.getY() >= firstFree(context, pos, Heightmap.Types.WORLD_SURFACE_WG);
        });
    }

    private static BlockPos worldPosition(PoolElementStructurePiece piece, BlockPos local) {
        return piece.getPosition().offset(StructureTemplate.transform(local, Mirror.NONE, piece.getRotation(), BlockPos.ZERO));
    }

    private static int firstFree(GenerationContext context, BlockPos pos, Heightmap.Types heightmap) {
        return context.chunkGenerator().getFirstFreeHeight(pos.getX(), pos.getZ(), heightmap,
                context.heightAccessor(), context.randomState());
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.ABYSSAL_BASE_TYPE.get();
    }
}
