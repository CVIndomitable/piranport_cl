package com.piranport.client.gecko;

import com.piranport.rigging.RiggingLoadout;
import com.piranport.rigging.RiggingSocket;
import java.util.Set;

/** GeckoLib 镜像 X，模型左臂对应玩家右舷。 */
public final class GeneralHullCovers {
    private GeneralHullCovers() {}

    public static void hide(Set<String> hidden, RiggingLoadout loadout, boolean deck, boolean firstPerson) {
        if (deck) {
            hidden.add("arm_left");
            hidden.add("cover_left_1");
            hidden.add("cover_left_2");
        }
        for (var mount : loadout.mounts()) {
            String cover = coverFor(mount.socket(), firstPerson);
            if (cover != null) hidden.add(cover);
        }
    }

    /** 盖板 1 位于模型 -Z，盖板 2 位于 +Z；两个视角的前向相反。 */
    public static String coverFor(RiggingSocket socket, boolean firstPerson) {
        return switch (socket) {
            case SIDE_LEFT_1 -> firstPerson ? "cover_right_1" : "cover_right_2";
            case SIDE_LEFT_2 -> firstPerson ? "cover_right_2" : "cover_right_1";
            case SIDE_RIGHT_1 -> firstPerson ? "cover_left_1" : "cover_left_2";
            case SIDE_RIGHT_2 -> firstPerson ? "cover_left_2" : "cover_left_1";
            default -> null;
        };
    }
}
