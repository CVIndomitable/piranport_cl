package com.piranport.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class ModKeyMappings {
    private static final String CATEGORY = "key.categories.piranportr";

    /**
     * 火控选择目标（鼠标中键）。
     *
     * <p>三种语义由「是否蹲下 × 准心是否有实体」派生：
     * 不蹲下=加选（追加到火控列表，上限 4）；蹲下=单选（替换整个列表）；
     * 蹲下且准心无实体=清空列表。
     *
     * <p>必须用带 {@link InputConstants.Type} 的构造重载：用 (String,int,String)
     * 重载会把鼠标键码当成键盘 keysym，永远匹配不上鼠标。
     */
    public static final KeyMapping FIRE_CONTROL_SELECT =
            new KeyMapping("key.piranportr.fire_control_select",
                    InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, CATEGORY);

    public static final KeyMapping TOGGLE_AUTO_LAUNCH =
            new KeyMapping("key.piranportr.toggle_auto_mode", GLFW.GLFW_KEY_H, CATEGORY);

    public static final KeyMapping ACTIVE_EQUIPMENT =
            new KeyMapping("key.piranportr.active_equipment", GLFW.GLFW_KEY_G, CATEGORY);

    public static final KeyMapping MANUAL_RELOAD =
            new KeyMapping("key.piranportr.manual_reload", GLFW.GLFW_KEY_R, CATEGORY);

    /** Phase 4: 切换弹种（Tab） */
    public static final KeyMapping SWITCH_AMMO =
            new KeyMapping("key.piranportr.switch_ammo", GLFW.GLFW_KEY_TAB, CATEGORY);
}
