package com.piranport.npc.follower;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.StageData;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public record StageFormationInfo(boolean surface, boolean submarine, boolean aircraft,
                                 boolean asw, boolean aa, List<String> escorts) {
    public int flags() {
        return (surface ? 1 : 0) | (submarine ? 2 : 0) | (aircraft ? 4 : 0)
                | (asw ? 8 : 0) | (aa ? 16 : 0);
    }

    public static StageFormationInfo fromFlags(int flags, List<String> escorts) {
        return new StageFormationInfo((flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0,
                (flags & 8) != 0, (flags & 16) != 0, escorts);
    }

    public static StageFormationInfo from(StageData stage) {
        boolean surface = false;
        boolean submarine = false;
        boolean aircraft = false;
        boolean asw = false;
        boolean aa = false;
        var escorts = new LinkedHashSet<String>();
        for (var node : stage.nodes().values()) {
            for (var branch : node.branches()) {
                aa |= "防空".equals(branch.role()) || "aa".equals(branch.role());
                asw |= "反潜".equals(branch.role()) || "asw".equals(branch.role());
                if (branch.escorts() != null) escorts.add(branch.escorts());
            }
            var set = node.enemies() == null ? null : DungeonRegistry.INSTANCE.getEnemySet(node.enemies());
            if (set == null) continue;
            var enemies = new ArrayList<>(set.spawnList());
            if (set.flagship() != null) enemies.add(set.flagship());
            for (var enemy : enemies) {
                String entity = enemy.entity();
                boolean sub = entity.contains("submarine");
                boolean plane = entity.contains("aircraft") || entity.contains("fighter")
                        || entity.contains("bomber") || entity.contains("torpedo_plane") || entity.contains("carrier");
                submarine |= sub;
                aircraft |= plane;
                surface |= !sub && (!plane || entity.contains("carrier"));
            }
        }
        return new StageFormationInfo(surface, submarine, aircraft, asw || submarine, aa || aircraft, List.copyOf(escorts));
    }
}
