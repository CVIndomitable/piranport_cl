package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonDistanceScope;

import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.TickingTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin implements DungeonDistanceScope {
    @Shadow @Final private TickingTracker tickingTicketsTracker;
    @Unique private boolean piranport$nodeLimited;

    @Override
    public boolean piranport$isNodeLimited() {
        return piranport$nodeLimited;
    }

    @Override
    public void piranport$limitToNode() {
        piranport$nodeLimited = true;
        ((DungeonDistanceScope) tickingTicketsTracker).piranport$limitToNode();
    }
}
