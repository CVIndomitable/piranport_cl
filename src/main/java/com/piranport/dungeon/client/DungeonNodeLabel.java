package com.piranport.dungeon.client;

import com.piranport.dungeon.data.NodeData;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** 传送门和节点地图共用的短标题。资源缺失时也不能把翻译键画到门上。 */
enum DungeonNodeLabel {
    BATTLE("战斗点", "Battle"),
    BOSS("Boss 点", "Boss"),
    RESOURCE("补给点", "Supply"),
    COST("收费点", "Toll"),
    DETOUR("迂回点", "Detour"),
    PORTAL("传送门", "Portal");

    final String key;
    private final String chinese;
    private final String english;

    DungeonNodeLabel(String chinese, String english) {
        this.key = "dungeon.piranportr.node_type." + name().toLowerCase(Locale.ROOT);
        this.chinese = chinese;
        this.english = english;
    }

    static DungeonNodeLabel of(NodeData.NodeType type) {
        return switch (type) {
            case BATTLE -> BATTLE;
            case BOSS -> BOSS;
            case RESOURCE -> RESOURCE;
            case COST -> COST;
            case DETOUR -> DETOUR;
        };
    }

    Component text() {
        return Component.literal(resolve(Language.getInstance().getOrDefault(key),
                Minecraft.getInstance().getLanguageManager().getSelected()));
    }

    String resolve(String translation, String language) {
        if (!translation.isBlank() && !key.equals(translation.strip())) return translation;
        return language.startsWith("zh_") ? chinese : english;
    }
}
