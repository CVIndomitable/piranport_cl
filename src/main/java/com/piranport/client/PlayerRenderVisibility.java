package com.piranport.client;

import com.piranport.combat.TransformationManager;
import com.piranport.item.ShipCoreItem;
import com.piranport.item.ShipType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

/** Local-player visibility exceptions used only by client rendering. */
public final class PlayerRenderVisibility {
    private PlayerRenderVisibility() {}

    /**
     * Submarine stealth hides the player from other viewers, while the local player can still see their own hull
     * in third person.
     */
    public static boolean shouldShowSubmarineSelf(AbstractClientPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player || minecraft.options.getCameraType().isFirstPerson()) return false;

        var core = TransformationManager.findTransformedCore(player);
        return core.getItem() instanceof ShipCoreItem shipCore
                && shipCore.getShipType() == ShipType.SUBMARINE;
    }

    /** Whether an invisibility effect should suppress this player's model and attached rigging layers. */
    public static boolean isHiddenFromSelfRender(AbstractClientPlayer player) {
        return player.isInvisible() && !shouldShowSubmarineSelf(player);
    }
}
