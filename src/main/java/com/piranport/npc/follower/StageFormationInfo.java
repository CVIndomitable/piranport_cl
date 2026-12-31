package com.piranport.npc.follower;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.StageData;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public record StageFormationInfo(boolean surface, boolean submarine, boolean aircraft,
                                 boolean asw, boolean aa, List<String> escorts, List<String> shipTypes, int playerRoles) {
    // 高位仅同步本人预览能力，沿用原来的 VAR_INT，不发送物品清单。
    public static final int RECON = 4, SONAR = 8, DEPTH = 16;

    public StageFormationInfo(boolean surface, boolean submarine, boolean aircraft, boolean asw, boolean aa, List<String> escorts) {
        this(surface, submarine, aircraft, asw, aa, escorts, List.of(), 0);
    }

    public static StageFormationInfo fromFlags(int flags, List<String> escorts, List<String> shipTypes) {
        return new StageFormationInfo((flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0,
                (flags & 8) != 0, (flags & 16) != 0, escorts, shipTypes, (flags >> 5) & 31);
    }

    public int flags() {
        return (surface ? 1 : 0) | (submarine ? 2 : 0) | (aircraft ? 4 : 0)
                | (asw ? 8 : 0) | (aa ? 16 : 0) | (playerRoles << 5);
    }

    public static StageFormationInfo fromFlags(int flags, List<String> escorts) {
        return fromFlags(flags, escorts, List.of());
    }

    public static StageFormationInfo from(StageData stage) {
        return from(stage, 0);
    }

    public static StageFormationInfo from(StageData stage, int playerRoles) {
        boolean surface = false;
        boolean submarine = false;
        boolean aircraft = false;
        boolean asw = false;
        boolean aa = false;
        var escorts = new LinkedHashSet<String>();
        var types = new java.util.TreeSet<String>();
        for (var node : stage.nodes().values()) {
            for (var branch : node.branches()) {
                aa |= "防空".equals(branch.role()) || "aa".equals(branch.role());
                asw |= "反潜".equals(branch.role()) || "asw".equals(branch.role());
                if (branch.escorts() != null) escorts.add(branch.escorts());
            }
            for (int wave = 1; wave <= Math.min(32, node.waves()); wave++) {
            var set = node.enemies() == null ? null : DungeonRegistry.INSTANCE.getEnemySet(
                    com.piranport.dungeon.instance.NodeBattleField.waveSet(node, wave));
            if (set == null) continue;
            var enemies = new ArrayList<>(set.spawnList());
            if (set.flagship() != null) enemies.add(set.flagship());
            for (var enemy : enemies) {
                String entity = enemy.entity();
                String type = entity.replace("piranportr:deep_ocean_", "").replace("high_", "");
                if ("low_tier_destroyer".equals(type)) type = "destroyer";
                if (type.matches("destroyer|missile_destroyer|air_defense_destroyer|light_cruiser|heavy_cruiser|battleship|carrier|light_carrier|submarine|flagship")) {
                    types.add(type);
                }
                boolean sub = entity.contains("submarine");
                boolean plane = entity.contains("aircraft") || entity.contains("fighter")
                        || entity.contains("bomber") || entity.contains("torpedo_plane") || entity.contains("carrier");
                submarine |= sub;
                aircraft |= plane;
                surface |= !sub && (!plane || entity.contains("carrier"));
            }
            }
        }
        return new StageFormationInfo(surface, submarine, aircraft, asw || submarine, aa || aircraft, List.copyOf(escorts), List.copyOf(types), playerRoles);
    }
}
