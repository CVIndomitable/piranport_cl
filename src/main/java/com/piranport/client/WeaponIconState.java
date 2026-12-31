package com.piranport.client;

import com.piranport.registry.ModDataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 物品模型谓词和自定义渲染器共用的装填判定。仅在渲染线程绘制指定图标期间覆盖。 */
public final class WeaponIconState {
    private static ItemStack icon;
    private static boolean ready;

    private WeaponIconState() {}

    // 女仆直接从背包取弹。用同一物品堆的引用限定覆盖范围，避免给武器写入虚构的弹药或燃油。
    public static void renderMaidIcon(ItemStack stack, @Nullable Item emptyWeapon, Runnable draw) {
        ItemStack previousIcon = icon;
        boolean previousReady = ready;
        icon = stack;
        ready = stack.getItem() != emptyWeapon;
        try {
            draw.run();
        } finally {
            icon = previousIcon;
            ready = previousReady;
        }
    }

    static @Nullable Boolean overrideFor(ItemStack stack) {
        return stack == icon ? ready : null;
    }

    static boolean isLoaded(ItemStack stack) {
        if (stack == icon) return ready;
        var ammo = stack.get(ModDataComponents.LOADED_AMMO.get());
        return ammo != null && ammo.hasAmmo();
    }
}
