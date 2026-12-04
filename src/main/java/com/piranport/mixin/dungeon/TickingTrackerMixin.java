package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonDistanceScope;

import net.minecraft.server.level.TickingTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(TickingTracker.class)
abstract class TickingTrackerMixin implements DungeonDistanceScope {
    @Unique private boolean piranport$nodeLimited;

    @Override
    public boolean piranport$isNodeLimited() {
        return piranport$nodeLimited;
    }

    @Override
    public void piranport$limitToNode() {
        piranport$nodeLimited = true;
    }
}
