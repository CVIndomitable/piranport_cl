package com.piranport.client.gecko;

import com.piranport.rigging.RiggingLoadout;
import java.util.Set;

/** GeckoLib 镜像 X，模型左臂对应玩家右舷。 */
public final class GeneralHullCovers {
    private GeneralHullCovers() {}

    public static void hide(Set<String> hidden, RiggingLoadout loadout, boolean deck) {
        if (deck) {
            hidden.add("arm_left");
            hidden.add("cover_left_1");
            hidden.add("cover_left_2");
        }
        for (var mount : loadout.mounts()) {
            switch (mount.socket()) {
                case SIDE_LEFT_1 -> hidden.add("cover_right_1");
                case SIDE_LEFT_2 -> hidden.add("cover_right_2");
                case SIDE_RIGHT_1 -> hidden.add("cover_left_1");
                case SIDE_RIGHT_2 -> hidden.add("cover_left_2");
                default -> { }
            }
        }
    }
}
