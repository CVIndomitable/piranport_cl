package com.piranport.client;

import com.piranport.combat.cannon.ammo.AmmoBehavior;
import com.piranport.combat.cannon.ammo.AmmoDefinitionService;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

final class ShellLessons {
    private ShellLessons() {}

    // 思索在进入存档前注册，使用内置定义的稳定顺序，每组首件作为章节入口。
    static void register(PortScenes.SceneList scenes) {
        var groups = new EnumMap<AmmoBehavior, List<String>>(AmmoBehavior.class);
        var wheel = new ArrayList<String>();
        wheel.add("piranportr:single_small_gun");
        for (var shell : AmmoDefinitionService.builtInInOrder()) {
            String id = shell.itemId().toString();
            groups.computeIfAbsent(shell.behavior(), ignored -> new ArrayList<>()).add(id);
            wheel.add(id);
        }
        groups.forEach((kind, items) -> scenes.add(PortChapter.GUNS, "deck5",
                (scene, util) -> explain(scene, kind), items.toArray(String[]::new)));

        String[] wheelItems = wheel.toArray(String[]::new);
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::ammo_wheel_open_wheel, wheelItems);
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::ammo_wheel_wheel_limits, wheelItems);

        // 对比演示只附在舰炮与两种防空弹之后。
        var comparison = new ArrayList<String>();
        comparison.add(wheel.getFirst());
        comparison.addAll(groups.get(AmmoBehavior.VT));
        comparison.addAll(groups.get(AmmoBehavior.TYPE3));
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::shell_effects, comparison.toArray(String[]::new));
    }

    private static void explain(SceneBuilder scene, AmmoBehavior kind) {
        switch (kind) {
            case AP -> {
                scene.title("shell_ap", "AP • Direct hits");
                step(scene, kind, "Aim at the armored target itself. AP ignores part of its armor on impact. A near miss deals no splash damage.");
                step(scene, kind, "Slower impacts deal less damage. Large-caliber AP can overpenetrate small shipgirls, sharply reducing damage.");
            }
            case HE -> {
                scene.title("shell_he", "HE • Blast damage");
                step(scene, kind, "Aim into a group. HE explodes at the point of impact and can hit several nearby targets.");
                step(scene, kind, "A direct hit deals blast damage only, with no extra impact damage. It can also start a fire.");
            }
            case VT -> {
                scene.title("shell_vt", "VT • Proximity fuse");
                step(scene, kind, "The small-caliber VT fuse takes time to arm after firing. Allow some distance when engaging aircraft.");
                step(scene, kind, "The fuse scans a cone ahead of the shell. A target inside the cone can trigger a burst before contact.");
            }
            case TYPE3 -> {
                scene.title("shell_type3", "Type 3 • Barrage");
                step(scene, kind, "Type 3 releases multiple pellets at the muzzle. Aim the center of the spread ahead of the aircraft.");
                step(scene, kind, "Each pellet hits independently. At longer range the spread covers more space, with fewer pellets on one target.");
            }
            case MK23 -> {
                scene.title("shell_mk23", "MK23 • Heavy blast");
                step(scene, kind, "MK23 fits large-caliber guns only. Hold a compatible gun and select MK23 on the wheel.");
                step(scene, kind, "MK23 uses HE blast rules. Its default blast power is ten times that of ordinary HE from the same gun. Keep clear.");
            }
        }
        scene.markAsFinished();
    }

    private static void step(SceneBuilder scene, AmmoBehavior kind, String caption) {
        ItemStack plane = kind == AmmoBehavior.VT || kind == AmmoBehavior.TYPE3
                ? PortScenes.item("piranportr:f4f_wildcat") : ItemStack.EMPTY;
        PonderActions.show(scene, 120, (g, tick) -> draw(g, kind, plane, tick % 60));
        scene.overlay().showText(115).text(caption).pointAt(new Vec3(2.5, 1, 2.5)).attachKeyFrame();
        scene.idle(120);
    }

    // 按思索时钟重画轨迹，暂停或拖动时间轴时不依赖世界中的弹射物。
    private static void draw(GuiGraphics g, AmmoBehavior kind, ItemStack plane, int tick) {
        g.fillGradient(3, 3, 129, 61, 0xff172d48, 0xff598aa1);
        g.fill(3, 49, 129, 61, 0xff154363);
        g.fill(3, 49, 129, 50, 0xff8dd0dc);
        g.fill(7, 32, 23, 39, 0xff364557);
        g.fill(12, 28, 30, 32, 0xffaebac1);
        g.fill(6, 39, 25, 49, 0xff202e40);
        int x = 30 + Math.min(tick, 32) * 2;
        if (!plane.isEmpty()) {
            PonderActions.icon(g, 88, 22, plane);
        } else {
            ship(g, 94, 30);
            if (kind != AmmoBehavior.AP) {
                ship(g, 105, 16);
                ship(g, 108, 43);
            }
        }
        if (kind == AmmoBehavior.TYPE3) {
            for (int i = -4; i <= 4; i++) {
                int px = 30 + 2 * tick - Math.abs(i);
                if (px > 125) continue;
                int py = 30 + i * tick / 9;
                g.fill(px - 3, py, px + 1, py + 1, 0xffffac54);
                g.fill(px, py, px + 2, py + 2, 0xffffedac);
            }
            return;
        }
        boolean vt = kind == AmmoBehavior.VT;
        int impact = vt ? 24 : 32;
        if (tick < impact) {
            if (vt && tick >= 10) {
                for (int d = 4; d <= 24; d += 4) {
                    g.fill(x + d, 30 - d / 2, x + d + 2, 31 - d / 2, 0xff75eeef);
                    g.fill(x + d, 30 + d / 2, x + d + 2, 31 + d / 2, 0xff75eeef);
                }
            }
            g.fill(x - 10, 30, x, 31, 0xffffb459);
            g.fill(x - 2, 29, x + 2, 32, 0xfffff5c8);
        } else if (kind == AmmoBehavior.AP) {
            g.fill(91, 25, 94, 36, 0xffffa440);
            g.fill(88, 29, 105, 32, 0xffffeb9e);
        } else {
            int cx = vt ? 78 : 94;
            int radius = Math.min(kind == AmmoBehavior.MK23 ? 26 : 19, (tick - impact + 1) * 2);
            for (int y = -radius; y <= radius; y++) {
                int dx = (int) Math.sqrt(radius * radius - y * y);
                g.fill(cx - dx, 30 + y, cx + dx + 1, 31 + y, 0x66ff9933);
                g.fill(cx - dx, 30 + y, cx - dx + 1, 31 + y, 0xffffd477);
                g.fill(cx + dx, 30 + y, cx + dx + 1, 31 + y, 0xffffd477);
            }
        }
    }

    private static void ship(GuiGraphics g, int x, int y) {
        g.fill(x + 4, y - 6, x + 9, y, 0xffd7dfe5);
        g.fill(x, y - 2, x + 15, y + 3, 0xff27334a);
        g.fill(x + 2, y + 3, x + 13, y + 5, 0xffde6056);
    }
}
