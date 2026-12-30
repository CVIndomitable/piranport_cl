package com.piranport.client;

import com.mojang.authlib.GameProfile;
import com.piranport.combat.TransformationManager;
import com.piranport.registry.ModAttachmentTypes;
import com.piranport.rigging.RiggingLoadoutResolver;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 只用于客户端试衣，不加入世界，也不向真实玩家或皮肤同步表写入数据。 */
final class RiggingPreviewPlayer extends RemotePlayer {
    private static final UUID PREVIEW_ID = UUID.nameUUIDFromBytes("piranportr:rigging".getBytes(StandardCharsets.UTF_8));
    private final PlayerTeam previewTeam = new PlayerTeam(new Scoreboard(), "preview");

    private final PlayerSkin previewSkin;

    RiggingPreviewPlayer(ClientLevel level) {
        this(level, null);
    }

    RiggingPreviewPlayer(ClientLevel level, PlayerSkin skin) {
        super(level, new GameProfile(PREVIEW_ID, "Rigging"));
        previewSkin = skin;
        previewTeam.setNameTagVisibility(Team.Visibility.NEVER);
        // 主手留空，让背负姿态和快捷栏顺序在任意回放位置都一致。
        getInventory().selected = RiggingLoadoutResolver.HOTBAR_SIZE - 1;
    }

    @Override
    public PlayerSkin getSkin() {
        return previewSkin == null ? super.getSkin() : previewSkin;
    }

    @Override
    public PlayerTeam getTeam() {
        return previewTeam;
    }

    void dress(ItemStack core, ItemStack[] hotbar) {
        ItemStack equipped = core.copy();
        TransformationManager.setTransformed(equipped, true);
        setItemInHand(InteractionHand.OFF_HAND, equipped);
        for (int i = 0; i < RiggingLoadoutResolver.HOTBAR_SIZE; i++) {
            getInventory().setItem(i, i < hotbar.length ? hotbar[i].copy() : ItemStack.EMPTY);
        }
        setData(ModAttachmentTypes.RIGGING_LOADOUT.get(), RiggingLoadoutResolver.resolve(this, 0));
    }
}
