package com.piranport.mixin.player;

import com.piranport.handler.WaterWalkingState;
import com.piranport.registry.ModAttachmentTypes;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Copies the vanilla jump input into the per-player movement state on the server. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketJumpInputMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handlePlayerInput", at = @At("TAIL"))
    private void piranport$captureJumpInput(ServerboundPlayerInputPacket packet, CallbackInfo callback) {
        WaterWalkingState state = player.getExistingDataOrNull(ModAttachmentTypes.WATER_WALKING.get());
        if (state != null) {
            state.setJumpingInput(packet.isJumping());
        }
    }
}
