package com.piranport.handler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * 玩家持久化数据键名常量集中管理。
 * 使用 player.getPersistentData() 存储的 NBT 标记。
 */
public class PlayerDataHelper {
    /** 玩家是否已收到指南书 */
    public static final String NBT_KEY_RECEIVED_GUIDEBOOK = "piranport:received_guidebook";

    private static final String GUIDEBOOK_NOTICE = "piranport:guidebook_notice";

    static boolean firstGuidebookNotice(CompoundTag data) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(GUIDEBOOK_NOTICE)) return false;
        persisted.putBoolean(GUIDEBOOK_NOTICE, true);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        return true;
    }

    private PlayerDataHelper() {}
}
