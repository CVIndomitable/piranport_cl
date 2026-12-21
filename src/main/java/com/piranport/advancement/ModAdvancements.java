package com.piranport.advancement;

import com.piranport.PiranPort;
import com.piranport.event.TransformationEvent;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

/** 服务端主动授予的进度。剧情和引导使用独立的根节点。 */
public final class ModAdvancements {
    private static final String ROOT = "root";
    private static final String CRITERION = "done";

    private ModAdvancements() {
    }

    public static void award(ServerPlayer player, String path) {
        awardSingle(player, ROOT);
        awardSingle(player, path);
    }

    public static void onTransformation(TransformationEvent event) {
        if (event.activated() && event.player() instanceof ServerPlayer player) {
            awardGuide(player, "transform");
        }
    }

    public static boolean has(ServerPlayer player, String path) {
        AdvancementHolder advancement = player.server.getAdvancements().get(PiranPort.modId(path));
        return advancement != null
                && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    // 引导页不能连带点亮旧的剧情根节点，否则新玩家会提前看见其他分支。
    // 原版按玩家持久保存进度，只有首次授予时返回 true。
    public static boolean awardGuide(ServerPlayer player, String step) {
        return awardSingle(player, "guide/" + step);
    }

    private static boolean awardSingle(ServerPlayer player, String path) {
        AdvancementHolder advancement = player.server.getAdvancements().get(PiranPort.modId(path));
        return advancement != null && player.getAdvancements().award(advancement, CRITERION);
    }
}
