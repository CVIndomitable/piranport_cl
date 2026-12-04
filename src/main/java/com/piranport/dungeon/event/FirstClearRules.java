package com.piranport.dungeon.event;

import com.piranport.dungeon.instance.DungeonInstance;

import java.util.UUID;

/** 《副本/18》《副本/22》：关卡奖励资格来自最终战的在场快照。 */
public final class FirstClearRules {
    private FirstClearRules() {}

    public static boolean eligible(DungeonInstance instance, UUID player) {
        return instance.hasBossParticipantSnapshot() && instance.getBossParticipants().contains(player);
    }
}
