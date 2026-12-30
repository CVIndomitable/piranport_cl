package com.piranport.dungeon.event;

import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.SceneData;
import com.piranport.dungeon.data.StageData;

/** 《副本/12》进节点字幕的文案键。服务端只发键，客户端按自己的语言翻译。 */
public final class NodeCaption {

    private NodeCaption() {}

    public static String objectiveKey(StageData stage, NodeData node) {
        if (node.defense()) return "hud.piranportr.dungeon.objective.defense";
        if (node.type() == NodeData.NodeType.COST) return "dungeon.piranportr.pay_here";
        if (node.type() == NodeData.NodeType.RESOURCE) return "dungeon.piranportr.collect_here";
        if (node.type() == NodeData.NodeType.BOSS) return "hud.piranportr.dungeon.objective.boss";
        if (node.escort() != null) return "hud.piranportr.dungeon.objective.escort";
        if (node.completesByArrival()) return "hud.piranportr.dungeon.objective.reach";
        if (node.flagRadius(stage) > 0) {
            return "hud.piranportr.dungeon.objective.flag";
        }
        return "hud.piranportr.dungeon.objective.battle";
    }

    /** 白天与晴天不加字幕行，《副本/12》只列夜战、雷雨、大雾、烈日。 */
    static String sceneKey(SceneData scene) {
        return switch (scene) {
            case NIGHT -> "hud.piranportr.dungeon.scene.night";
            case STORM -> "hud.piranportr.dungeon.scene.storm";
            case FOG -> "hud.piranportr.dungeon.scene.fog";
            case HOT_SUN -> "hud.piranportr.dungeon.scene.hot_sun";
            case DAY, CLEAR -> "";
        };
    }
}
