package com.piranport.client;

import com.piranport.component.LoadedAmmo;
import com.piranport.item.TorpedoItem;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.registry.ModDataComponents;
import com.piranport.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** 示例必须和装填校验使用相同口径。孤立弹种可以讲解航迹，但不得伪造已装填的发射器。 */
record TorpedoExample(@Nullable TorpedoLauncherItem launcher, TorpedoItem ammo) {
    static TorpedoExample standard() {
        return new TorpedoExample(ModItems.QUAD_533MM_TORPEDO.get(), ModItems.TORPEDO_533MM.get());
    }

    static TorpedoExample forItem(Item subject) {
        if (subject instanceof TorpedoItem ammo) {
            if (ammo.getCaliber() == 533) return new TorpedoExample(standard().launcher(), ammo);
            for (Item candidate : BuiltInRegistries.ITEM) {
                if (candidate instanceof TorpedoLauncherItem tubes && tubes.getCaliber() == ammo.getCaliber())
                    return new TorpedoExample(tubes, ammo);
            }
            return new TorpedoExample(null, ammo);
        }
        if (subject instanceof TorpedoLauncherItem tubes) {
            for (Item candidate : BuiltInRegistries.ITEM) {
                if (candidate instanceof TorpedoItem ammo && tubes.getCaliber() == ammo.getCaliber())
                    return new TorpedoExample(tubes, ammo);
            }
        }
        return standard();
    }

    ItemStack loaded() {
        if (launcher == null) return ItemStack.EMPTY;
        var result = new ItemStack(launcher);
        result.set(ModDataComponents.LOADED_AMMO.get(), new LoadedAmmo(launcher.getTubeCount(),
                BuiltInRegistries.ITEM.getKey(ammo).toString()));
        return result;
    }
}
