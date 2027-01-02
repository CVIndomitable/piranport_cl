package com.piranport.skill;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillCompatibilityTest {
    @Test
    void tableKeepsOnlyFirstRollWhenExternalSkillsLackExclusions() {
        assertTrue(SkillEnchantments.singleOffer(List.of()).isEmpty());
        assertEquals(List.of("native"), SkillEnchantments.singleOffer(List.of("native")));
        var selected = List.of("external:z", "external:a");
        assertEquals(List.of("external:z"), SkillEnchantments.singleOffer(selected));
        assertEquals(2, selected.size());
    }

    @Test
    void formationIncludesBoundaryAndUsesRecipientBonus() {
        assertTrue(SkillCombatEvents.inFormationRange(4096));
        assertFalse(SkillCombatEvents.inFormationRange(4096.01));
        assertEquals(0.20F, SkillCombatEvents.royalBonus(18));
        assertEquals(0.10F, SkillCombatEvents.royalBonus(1));
    }

    @Test
    void indicatorFollowsOnlyTheCurrentSkillAndNeverRestartsItsTimer() {
        CompoundTag data = new CompoundTag();
        data.putLong(SkillCooldowns.PREFIX + "fearless_ram", 300);
        data.putLong(SkillCooldowns.PREFIX + "lucky_e", 2500);
        var ram = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("piranportr", "skill_fearless_ram");
        var lucky = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("piranportr", "skill_lucky_e");
        var passive = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("piranportr", "skill_unwavering");
        assertEquals(200, SkillCooldowns.remaining(data, ram, 100));
        assertEquals(2399, SkillCooldowns.remaining(data, lucky, 101));
        assertEquals(0, SkillCooldowns.remaining(data, passive, 102));
        assertEquals(0, SkillCooldowns.remaining(data, null, 103));
        assertEquals(1, SkillCooldowns.remaining(data, ram, 299));
        assertEquals(0, SkillCooldowns.remaining(data, ram, 300));
        assertEquals(0, SkillCooldowns.remaining(data, ram, 301));
        assertEquals(2199, SkillCooldowns.remaining(data, lucky, 301));
    }

    @Test
    void recallPreservesDeadlineAndIgnoresExpiredEntries() {
        String skill = SkillCooldowns.PREFIX + "lucky_e";
        CompoundTag entity = new CompoundTag();
        entity.putLong(skill, 2500);
        entity.putLong("OtherMod", 5000);
        CompoundTag item = new CompoundTag();
        item.putLong(SkillCooldowns.PREFIX + "bonds", 4000);
        SkillCooldowns.transfer(entity, item, 100);
        assertEquals(1, item.size());
        CompoundTag summoned = new CompoundTag();
        SkillCooldowns.transfer(item, summoned, 2499);
        assertEquals(2500, summoned.getLong(skill));
        SkillCooldowns.transfer(item, summoned, 2500);
        assertFalse(summoned.contains(skill));
    }

    @Test
    void multiDropRollsOnceEvenOnMiss() {
        for (String result : List.of("", "book")) {
            var output = new ArrayList<String>();
            var rolls = new ArrayList<String>();
            var consumer = TreasureRoll.<String>once(output::add, () -> {
                rolls.add(result);
                return result;
            }, String::isEmpty);
            List.of("", "treasure", "extra").forEach(consumer);
            assertEquals(List.of(result), rolls);
            assertEquals(List.of("", result.isEmpty() ? "treasure" : result, "extra"), output);
        }
    }
}
