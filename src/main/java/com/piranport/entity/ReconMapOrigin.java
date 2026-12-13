package com.piranport.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Keep vanilla player tracking, overriding terrain sampling only for this map update. */
public record ReconMapOrigin(Player owner, MapItemSavedData map, double x, double z) {
    private static final ThreadLocal<ReconMapOrigin> CURRENT = new ThreadLocal<>();

    static void update(AircraftEntity craft, Player owner, MapItem item, MapItemSavedData map) {
        ReconMapOrigin previous = CURRENT.get();
        CURRENT.set(new ReconMapOrigin(owner, map, craft.getX(), craft.getZ()));
        try {
            item.update(craft.level(), owner, map);
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static ReconMapOrigin forUpdate(Entity holder, MapItemSavedData map) {
        ReconMapOrigin origin = CURRENT.get();
        return origin != null && origin.owner == holder && origin.map == map ? origin : null;
    }
}
