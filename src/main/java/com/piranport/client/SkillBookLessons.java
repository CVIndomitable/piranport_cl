package com.piranport.client;

import net.createmod.ponder.api.registration.StoryBoardEntry;
import net.createmod.ponder.foundation.PonderStoryBoardEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.HashMap;
import java.util.Map;

public enum SkillBookLessons {
    FEARLESS_RAM("fearless_ram", "small_armor_plate", "minecraft:clock", "5 m/s", "10 s"),
    FOUR_GUARDIANS("four_guardians", "single_small_gun", "minecraft:experience_bottle", "+15%", "×1.2"),
    LUCKY_E("lucky_e", "minecraft:shield", "minecraft:clock", "0", "120 s"),
    TORPEDO_SQUADRON("torpedo_squadron", "torpedo_533mm", "quad_torpedo_launcher", "×0.85", "20 s → 17 s"),
    BONDS("bonds", "shipgirl_core", "minecraft:clock", "×0.5", "120 s"),
    UNWAVERING("unwavering", "small_armor_plate", "large_armor_plate", "+5 / +3", "+15 / +9"),
    SUB_AMBUSH("sub_ambush", "submarine_ship_core", "standard_surface_radar", "+15%", "+0%"),
    COLD_WAR_VANGUARD("cold_war_vanguard", "standard_surface_radar", "standard_aa_radar", "+16", "16"),
    SHUTTLE_BOMBING("shuttle_bombing", "sbd_dauntless", "aerial_bomb", "×1.5", "×2"),
    MULTIROLE_CARRIER("multirole_carrier", "sbd_dauntless", "aerial_torpedo", "+4", "+4"),
    LONG_RANGE_RAID("long_range_raid", "b25_bomber", "standard_fire_control_radar", "100%", "1"),
    ROYAL_GLORY("royal_glory", "shipgirl_core", "flag_e", "+10% / +10%", "+20% / +20%");

    private static final Map<ResourceLocation, SkillBookLessons> BY_ID = new HashMap<>();
    static {
        for (var skill : values()) BY_ID.put(ResourceLocation.fromNamespaceAndPath("piranportr", skill.id), skill);
    }

    private final String id;
    private final String firstIcon;
    private final String secondIcon;
    private final String first;
    private final String second;

    SkillBookLessons(String name, String firstIcon, String secondIcon, String first, String second) {
        this.id = "skill_" + name;
        this.firstIcon = firstIcon;
        this.secondIcon = secondIcon;
        this.first = first;
        this.second = second;
    }

    public static SkillBookLessons find(ItemStack stack) {
        if (!stack.is(Items.ENCHANTED_BOOK)) return null;
        var stored = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        // 非标准多技能书也按注册 ID 排序，与载体选择生效技能的顺序一致。
        return stored.keySet().stream().flatMap(holder -> holder.unwrapKey().stream())
                .map(key -> key.location()).filter(BY_ID::containsKey)
                .min(ResourceLocation::compareTo).map(BY_ID::get).orElse(null);
    }

    public StoryBoardEntry entry(ResourceLocation item, ItemStack book) {
        // 按需编译一幕，避免把全部技能挂到原版附魔书的全局索引。
        return new PonderStoryBoardEntry((scene, util) -> new Lesson(book).play(scene,
                Component.translatable("enchantment.piranportr." + id).getString()),
                "piranportr", ResourceLocation.fromNamespaceAndPath("piranportr", "deck5"), item);
    }

    private final class Lesson extends TutorialOverlay {
        private final ItemStack book;
        private final ItemStack firstSymbol = PonderActions.stack(firstIcon);
        private final ItemStack secondSymbol = PonderActions.stack(secondIcon);
        private final ItemStack core = PonderActions.stack("small_ship_core");
        private final ItemStack result = core.copy();
        private final ItemStack anvil = new ItemStack(Items.ANVIL);

        Lesson(ItemStack original) {
            super(SkillBookLessons.this.id, 120, 120, 130, 120);
            book = original.copy();
            book.set(DataComponents.CUSTOM_NAME, Component.translatable("enchantment.piranportr." + id));
            result.set(DataComponents.ENCHANTMENTS, book.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY));
        }

        @Override
        void draw(GuiGraphics g, int step, float t, float time) {
            caption(g, step, book, null, false, step == 3 ? "piranportr.ponder.skill_book.obtain"
                    : step == 2 ? "piranportr.ponder.skill_book.apply"
                    : "piranportr.ponder." + id + ".text_" + (step + 1));
            g.fill(5, 25, 176, 142, 0xff132536);
            g.fill(5, 25, 176, 27, 0xff63c6c8);
            var font = Minecraft.getInstance().font;
            if (step == 3) {
                PonderActions.icon(g, 40, 48, new ItemStack(Items.FISHING_ROD));
                PonderActions.icon(g, 40, 86, new ItemStack(Items.CHEST));
                PonderActions.arrow(g, 80, 75, Math.round(20 * ease(t, 0, 22)));
                if (t >= 22) PonderActions.icon(g, 120, 67, book);
                return;
            }
            if (step == 2) {
                PonderActions.icon(g, 82, 36, anvil);
                PonderActions.slot(g, 22, 72, core, 0);
                g.drawString(font, "+", 49, 76, 0xffcce2ed);
                PonderActions.slot(g, 65, 72, t < 38 ? ItemStack.EMPTY : book, 0);
                if (t < 38) PonderActions.drag(g, book, 65, 109, 65, 72, ease(t, 3, 38));
                PonderActions.arrow(g, 97, 80, Math.round(20 * ease(t, 38, 65)));
                PonderActions.slot(g, 135, 72, t < 65 ? ItemStack.EMPTY : result, 0xff6dd8ae);
                return;
            }
            var label = Component.translatable("piranportr.ponder." + id + ".label_" + (step + 1));
            g.drawCenteredString(font, label, 90, 39, 0xffcce2ed);
            PonderActions.icon(g, 54, 67, book);
            PonderActions.arrow(g, 80, 75, Math.round(20 * ease(t, 0, 22)));
            PonderActions.icon(g, 110, 67, step == 0 ? firstSymbol : secondSymbol);
            if (t >= 22) {
                g.pose().pushPose();
                g.pose().translate(90, 111, 0);
                float scale = 1 + 0.5f * ease(t, 22, 34);
                g.pose().scale(scale, scale, 1);
                g.drawCenteredString(font, step == 0 ? first : second, 0, -4, 0xffffd16a);
                g.pose().popPose();
            }
        }
    }
}
