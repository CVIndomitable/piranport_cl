package com.piranport.skill;

import net.minecraft.nbt.CompoundTag;

public final class SkillCooldowns {
    static final String PREFIX = "PiranPortSkillCooldown_";

    private SkillCooldowns() {}

    public static void transfer(CompoundTag source, CompoundTag target, long now) {
        for (String key : target.getAllKeys().stream().filter(name -> name.startsWith(PREFIX)).toList()) {
            target.remove(key);
        }
        for (String key : source.getAllKeys()) {
            if (key.startsWith(PREFIX) && source.getLong(key) > now) {
                target.putLong(key, source.getLong(key));
            }
        }
    }
}
