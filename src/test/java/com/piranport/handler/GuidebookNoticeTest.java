package com.piranport.handler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuidebookNoticeTest {
    @Test void noticeSurvivesRejoinAndRespawnAndIsIndependentOfBookGift() {
        var data = new CompoundTag();
        assertTrue(PlayerDataHelper.firstGuidebookNotice(data));
        assertFalse(PlayerDataHelper.firstGuidebookNotice(data.copy()));
        var respawn = new CompoundTag();
        respawn.put(Player.PERSISTED_NBT_TAG, data.getCompound(Player.PERSISTED_NBT_TAG).copy());
        assertFalse(PlayerDataHelper.firstGuidebookNotice(respawn));
        var other = new CompoundTag();
        other.putBoolean(PlayerDataHelper.NBT_KEY_RECEIVED_GUIDEBOOK, true);
        assertTrue(PlayerDataHelper.firstGuidebookNotice(other));
    }
}
