package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonDistanceScope;

import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.level.DistanceManager$FixedPlayerDistanceChunkTracker")
abstract class PlayerDistanceTrackerMixin implements DungeonDistanceScope {
    @Unique private DungeonDistanceScope piranport$manager;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void piranport$bindManager(DistanceManager manager, int distance, CallbackInfo ci) {
        piranport$manager = (DungeonDistanceScope) manager;
    }

    @Override
    public boolean piranport$isNodeLimited() {
        return piranport$manager.piranport$isNodeLimited();
    }

    @Override
    public void piranport$limitToNode() {
        piranport$manager.piranport$limitToNode();
    }
}
