package com.piranport.dungeon.instance;

import com.piranport.dungeon.data.TerrainType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 以节点西北角为原点。每个图号只缓存一份局部剖面，生成区块时再平移。 */
final class SeaLayout {
    private record Column(int x, int z, int bottom, int top, Block block) {}
    private static final Map<TerrainType, SeaLayout> CACHE = new ConcurrentHashMap<>();
    private final Map<Integer, List<Column>> chunks = new java.util.HashMap<>();
    private final java.util.BitSet land = new java.util.BitSet(512 * 512);

    static SeaLayout of(TerrainType type) {
        return CACHE.computeIfAbsent(type, SeaLayout::new);
    }

    boolean blocked(int x, int z) {
        return land.get((z & 511) * 512 + (x & 511));
    }

    void generate(ChunkAccess chunk) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        var cursor = new BlockPos.MutableBlockPos();
        for (Column c : chunks.getOrDefault((z0 & 496) * 32 + ((x0 & 511) >> 4), List.of())) {
            for (int y = c.bottom; y <= c.top; y++) {
                cursor.set((x0 & ~511) + c.x, y, (z0 & ~511) + c.z);
                chunk.setBlockState(cursor, c.block.defaultBlockState(), false);
            }
        }
    }

    private void column(int x, int z, int lo, int hi, Block block) {
        if (hi < lo) return;
        if (lo <= 63 && hi >= 63) land.set(z * 512 + x);
        chunks.computeIfAbsent((z >> 4) * 512 + (x >> 4), key -> new java.util.ArrayList<>())
                .add(new Column(x, z, lo, hi, block));
    }

    private void box(int x1, int x2, int z1, int z2, int lo, int hi, Block block) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) column(x, z, lo, hi, block);
    }

    private SeaLayout(TerrainType type) {
        switch (type) {
            case T1_OCEAN -> {}
            case T2_ISLAND_REEFS -> islands(false, new int[][]{{176,216,18,14,72},{214,306,25,19,74},
                    {296,204,17,18,73},{376,352,26,15,72},{408,144,18,18,76},{144,360,14,13,71}});
            case T3_WRECKAGE -> {
                wreck(188,192,36);
                wreck(212,318,30);
                wreck(304,172,30);
                wreck(404,352,30);
            }
            case T4_ISLAND_CHAIN -> islands(true, new int[][]{{156,204,36,25,81},{192,184,31,30,86},
                    {169,324,44,33,82},{201,310,26,26,78},{321,164,43,33,85},{302,194,24,32,80},
                    {392,156,41,31,88},{374,362,50,38,84},{420,368,40,28,79}});
            case T5_FORTRESS_REEF -> fortress();
            case T6_PORT_RUINS -> port();
        }
    }

    private void islands(boolean chain, int[][] shapes) {
        for (int[] s : shapes) for (int u = -s[2]; u <= s[2]; u++) for (int v = -s[3]; v <= s[3]; v++) {
            double q = (double) u*u/(s[2]*s[2]) + (double) v*v/(s[3]*s[3]);
            if (q > 1) continue;
            int x = s[0]+u, z = s[1]+v;
            column(x,z,48,63,Blocks.BASALT);
            column(x,z,64,65,Blocks.SANDSTONE);
            if (q <= .76*.76) column(x,z,66,68,chain ? Blocks.STONE_BRICKS : Blocks.ANDESITE);
            if (q <= .48*.48) column(x,z,69,s[4]-2,chain ? Blocks.TUFF : Blocks.STONE);
            if (q <= .24*.24) column(x,z,s[4]-1,s[4],chain ? Blocks.MOSSY_COBBLESTONE : Blocks.DEEPSLATE);
        }
    }

    private void wreck(int x, int z, int length) {
        for (int v = -length; v <= length; v++) for (int u = -11; u <= 11; u++) {
            if (Math.abs(u) > 11 - Math.max(0, Math.abs(v) - length + 8)) continue;
            int top = v <= 8 ? 69 : v <= 16 ? 68 : 66;
            if (v >= -18 && v <= -16 && u <= -5) top = 74+u;
            column(x+u,z+v,48,58,Blocks.TUFF);
            column(x+u,z+v,59,63,Blocks.RED_TERRACOTTA);
            column(x+u,z+v,64,top-1,Blocks.GRAY_CONCRETE);
            column(x+u,z+v,top,top,Math.abs(u)<=3 && v>=17 && v<=length-4 ? Blocks.DARK_OAK_PLANKS : Blocks.OAK_PLANKS);
        }
        box(x-6,x+6,z-8,z+2,70,75,Blocks.LIGHT_GRAY_CONCRETE);
        box(x-6,x+6,z+2,z+2,74,74,Blocks.BLACK_CONCRETE);
        box(x-2,x+2,z+4,z+8,70,79,Blocks.BRICKS);
        box(x-2,x+2,z+4,z+8,80,81,Blocks.BLACKSTONE);
    }

    private void fortress() {
        for (int u=-90; u<=90; u++) for (int v=-90; v<=90; v++) {
            int d=u*u+v*v;
            if (Math.abs(u)<=24 || Math.abs(v)<=24 || d<68*68 || d>90*90) continue;
            column(360+u,256+v,48,63,Blocks.DEEPSLATE);
            column(360+u,256+v,64,68,Blocks.STONE_BRICKS);
            if (d>=73*73 && d<=85*85) column(360+u,256+v,69,72,Blocks.POLISHED_ANDESITE);
        }
        for (int x : new int[]{304,416}) for (int z : new int[]{200,312}) {
            box(x-6,x+6,z-6,z+6,48,76,Blocks.DEEPSLATE_BRICKS);
            box(x-4,x+4,z-4,z+4,77,82,Blocks.WHITE_CONCRETE);
            box(x-2,x+2,z-2,z+2,83,84,Blocks.BLACKSTONE);
            for (int dz : new int[]{-2,2}) box(x+(x<360?-6:5),x+(x<360?-5:6),z+dz,z+dz,80,80,Blocks.BLACKSTONE);
        }
    }

    private void building(int a,int b,int c,int d,int y,int roof,Block walls,Block cap) {
        box(a,b,c,d,roof,roof+1,cap);
        for (int x=a; x<=b; x++) for (int z=c; z<=d; z++) {
            if (x==a || x==b || z==c || z==d) column(x,z,y,roof-1,walls);
        }
    }

    private void port() {
        for (int[] p : new int[][]{{132,211,172,202,66},{148,162,203,225,66},{312,432,104,184,67},
                {304,316,176,224,67},{116,208,310,362,65},{122,140,286,312,65},{184,202,286,312,65},
                {360,440,330,410,68},{405,419,298,330,68}}) {
            box(p[0],p[1],p[2],p[3],48,p[4],Blocks.STONE_BRICKS);
        }
        box(140,180,176,196,67,75,Blocks.DEEPSLATE);
        box(151,169,196,196,67,72,Blocks.BLACK_CONCRETE);
        box(320,424,120,134,67,67,Blocks.BLACK_CONCRETE);
        for (int x=320; x<=424; x+=8) box(x,Math.min(424,x+3),127,127,67,67,Blocks.WHITE_CONCRETE);
        building(328,368,144,174,68,79,Blocks.WHITE_CONCRETE,Blocks.GRAY_CONCRETE);
        box(338,358,144,144,68,75,Blocks.AIR);
        building(392,402,152,162,68,87,Blocks.QUARTZ_BLOCK,Blocks.GRAY_CONCRETE);
        box(392,402,152,162,84,85,Blocks.GRAY_STAINED_GLASS);
        building(124,164,318,350,66,75,Blocks.BRICKS,Blocks.SPRUCE_PLANKS);
        box(142,146,350,350,66,70,Blocks.AIR);
        box(132,138,318,318,66,70,Blocks.AIR);
        for (int x : new int[]{131,193}) for (int i=0;i<3;i++) {
            box(x-1,x+1,286+i,286+i,63+i,65,Blocks.AIR);
            box(x-1,x+1,286+i,286+i,63+i,63+i,Blocks.STRIPPED_SPRUCE_WOOD);
        }
        box(388,412,344,368,69,75,Blocks.DEEPSLATE_BRICKS);
        box(394,406,350,362,76,81,Blocks.GRAY_CONCRETE);
        for (int x : new int[]{397,403}) box(x,x,338,349,79,79,Blocks.BLACKSTONE);
    }
}
