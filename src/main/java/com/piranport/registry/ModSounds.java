package com.piranport.registry;

import com.piranport.PiranPort;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.Map;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, PiranPort.MOD_ID);

    // 发射音效（按口径分级）
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_SMALL = register("cannon_fire_small");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_MEDIUM = register("cannon_fire_medium");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_LARGE = register("cannon_fire_large");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_SMALL_TAIL = register("cannon_fire_small_tail");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_MEDIUM_TAIL = register("cannon_fire_medium_tail");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_LARGE_TAIL = register("cannon_fire_large_tail");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_MEDIUM_DISTANT = register("cannon_fire_medium_distant");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_FIRE_LARGE_DISTANT = register("cannon_fire_large_distant");
    // 装填音效
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_RELOAD = register("cannon_reload");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_RELOAD_BREECH = register("cannon_reload_breech");
    // 爆炸音效
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_EXPLOSION = register("cannon_explosion");
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_EXPLOSION_DISTANT = register("cannon_explosion_distant");
    // 炮弹呼啸飞行音效
    public static final DeferredHolder<SoundEvent, SoundEvent> SHELL_WHISTLE = register("shell_whistle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHELL_WHISTLE_FAST = register("shell_whistle_fast");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHELL_WHISTLE_HEAVY = register("shell_whistle_heavy");
    // 弹种切换音效
    public static final DeferredHolder<SoundEvent, SoundEvent> AMMO_SWITCH = register("ammo_switch");
    // 炮口火焰燃烧音效
    public static final DeferredHolder<SoundEvent, SoundEvent> MUZZLE_BURN = register("muzzle_burn");

    private static final Map<Integer, DeferredHolder<SoundEvent, SoundEvent>> OATH_VOICES = Map.ofEntries(
            Map.entry(4, register("shipgirl_oath_4")),
            Map.entry(5, register("shipgirl_oath_5")),
            Map.entry(6, register("shipgirl_oath_6")),
            Map.entry(8, register("shipgirl_oath_8")),
            Map.entry(12, register("shipgirl_oath_12")),
            Map.entry(13, register("shipgirl_oath_13")),
            Map.entry(14, register("shipgirl_oath_14")),
            Map.entry(17, register("shipgirl_oath_17")),
            Map.entry(18, register("shipgirl_oath_18")),
            Map.entry(20, register("shipgirl_oath_20")),
            Map.entry(21, register("shipgirl_oath_21")),
            Map.entry(22, register("shipgirl_oath_22")),
            Map.entry(23, register("shipgirl_oath_23")),
            Map.entry(24, register("shipgirl_oath_24")));

    public static void playOathVoice(net.minecraft.world.entity.player.Player player, int skin) {
        var voice = OATH_VOICES.get(skin);
        if (voice != null) {
            player.playNotifySound(voice.get(), net.minecraft.sounds.SoundSource.VOICE, 1.0f, 1.0f);
        }
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, name)));
    }
}
