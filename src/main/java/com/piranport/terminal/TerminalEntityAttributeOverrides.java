package com.piranport.terminal;

import com.piranport.registry.ModAttachmentTypes;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 终端只接管显式配置的实体基础属性，修饰符仍由原持有方管理。 */
public final class TerminalEntityAttributeOverrides {
    private enum Field {
        HEALTH("max_health", Attributes.MAX_HEALTH),
        SPEED("movement_speed", Attributes.MOVEMENT_SPEED),
        ATTACK("attack_damage", Attributes.ATTACK_DAMAGE),
        FOLLOW("follow_range", Attributes.FOLLOW_RANGE),
        ARMOR("armor", Attributes.ARMOR);

        final String name;
        final Holder<Attribute> attribute;

        Field(String name, Holder<Attribute> attribute) {
            this.name = name;
            this.attribute = attribute;
        }
    }

    private static final Field[] FIELDS = Field.values();
    // 注册类型的键在游戏内固定，避免为同种生物在每个 tick 重新拼接。
    private static final Map<EntityType<?>, String[]> KEYS = new ConcurrentHashMap<>();

    private TerminalEntityAttributeOverrides() {}

    public static void apply(LivingEntity entity) {
        if (entity.level().isClientSide()) return;
        var attachment = ModAttachmentTypes.TERMINAL_ATTRIBUTE_BASES;
        CompoundTag owned = entity.getExistingDataOrNull(attachment);
        Map<String, String> overrides = TerminalParameters.serverOverrides();
        if (overrides.isEmpty() && owned == null) return;
        String[] keys = KEYS.computeIfAbsent(entity.getType(), TerminalEntityAttributeOverrides::keysFor);
        for (Field field : FIELDS) {
            String key = keys[field.ordinal()];
            boolean active = overrides.containsKey(key);
            if (!active && (owned == null || !owned.contains(field.name))) continue;
            AttributeInstance attribute = entity.getAttribute(field.attribute);
            if (attribute == null) {
                if (owned != null) owned.remove(field.name);
                continue;
            }
            if (active) {
                double value = TerminalParameters.getDouble(key, Double.NaN);
                if (!Double.isFinite(value) || value < 0) continue;
                if (owned == null) owned = entity.getData(attachment);
                enforce(owned, field.name, attribute, value);
            } else {
                release(owned, field.name, attribute);
            }
            if (field == Field.HEALTH && entity.getHealth() > entity.getMaxHealth()) {
                entity.setHealth(entity.getMaxHealth());
            }
        }
        if (owned != null && owned.isEmpty()) entity.removeData(attachment);
    }

    static void enforce(CompoundTag owned, String name, AttributeInstance attribute, double value) {
        CompoundTag entry = owned.getCompound(name);
        if (!owned.contains(name)) {
            entry.putDouble("original", attribute.getBaseValue());
            owned.put(name, entry);
        }
        if (!entry.contains("applied") || entry.getDouble("applied") != value) entry.putDouble("applied", value);
        if (attribute.getBaseValue() != value) attribute.setBaseValue(value);
    }

    static void release(CompoundTag owned, String name, AttributeInstance attribute) {
        CompoundTag entry = owned.getCompound(name);
        // 撤销后到本实体下一次 tick 之间，指令或其他模组可能已经写入新值。
        if (attribute.getBaseValue() == entry.getDouble("applied")) {
            attribute.setBaseValue(entry.getDouble("original"));
        }
        owned.remove(name);
    }

    private static String[] keysFor(EntityType<?> type) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        String prefix = group(id) + "." + id + ".";
        String[] keys = new String[FIELDS.length];
        for (Field field : FIELDS) keys[field.ordinal()] = prefix + field.name;
        return keys;
    }

    static String group(ResourceLocation id) {
        if ("minecraft".equals(id.getNamespace())) return "vanilla_mob";
        String path = id.getPath();
        if ("ship_girl".equals(path)) return "ship_girl";
        if ("deep_ocean_transport".equals(path)) return "dungeon";
        if (path.startsWith("deep_ocean_") || "low_tier_destroyer".equals(path)
                || "goldencatcat".equals(path)) return "deep_ocean";
        return "vanilla_mob";
    }
}
