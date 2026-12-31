package com.piranport.registry;

import com.mojang.serialization.Codec;
import com.piranport.PiranPort;
import com.piranport.handler.WaterWalkingState;
import com.piranport.rigging.RiggingLoadout;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public class ModAttachmentTypes {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, PiranPort.MOD_ID);

    // 不存档，实体卸载后重新累计。
    public static final Supplier<AttachmentType<com.piranport.combat.AirTime>> AIR_TIME =
            ATTACHMENT_TYPES.register("air_time", () -> AttachmentType.builder(com.piranport.combat.AirTime::new).build());

    public static final Supplier<AttachmentType<net.minecraft.world.item.ItemStack>> SUPPLY_PRESET =
            ATTACHMENT_TYPES.register("supply_preset", () -> AttachmentType.builder(() -> net.minecraft.world.item.ItemStack.EMPTY)
                    .serialize(net.minecraft.world.item.ItemStack.OPTIONAL_CODEC).copyOnDeath().build());

    // 每枚原件独立序列化，随玩家数据存档，死亡后复制到新玩家。
    public static final Supplier<AttachmentType<java.util.List<net.minecraft.world.item.ItemStack>>> WAREHOUSE =
            ATTACHMENT_TYPES.register("warehouse", () -> AttachmentType
                    .<java.util.List<net.minecraft.world.item.ItemStack>>builder(() -> new java.util.ArrayList<>())
                    .serialize(net.minecraft.world.item.ItemStack.CODEC.listOf().xmap(
                            java.util.ArrayList::new, java.util.List::copyOf)).copyOnDeath().build());

    // 基础属性会随实体保存，撤销覆盖所需的原值也必须随同保存。
    public static final Supplier<AttachmentType<CompoundTag>> TERMINAL_ATTRIBUTE_BASES =
            ATTACHMENT_TYPES.register("terminal_attribute_bases",
                    () -> AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC).build());

    public static final Supplier<AttachmentType<Integer>> ACTIVE_SKIN =
            ATTACHMENT_TYPES.register("active_skin",
                    () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());

    public static final Supplier<AttachmentType<Integer>> ACTIVE_ENTITY_CORE =
            ATTACHMENT_TYPES.register("active_entity_core",
                    () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());

    /**
     * 「已进入过副本」持久标记（策划决策/副本/17 §二）。第一次成功进入任意副本时写入，
     * 死亡、换钥匙、换书台都不清除（copyOnDeath）。书台遗迹开箱据此发 1-1 或金猫猫钥匙。
     */
    public static final Supplier<AttachmentType<Boolean>> ENTERED_DUNGEON =
            ATTACHMENT_TYPES.register("entered_dungeon",
                    () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).copyOnDeath().build());

    public static final Supplier<AttachmentType<java.util.Optional<net.minecraft.core.GlobalPos>>> DUNGEON_RETURN =
            ATTACHMENT_TYPES.register("dungeon_return", () -> AttachmentType
                    .builder(java.util.Optional::<net.minecraft.core.GlobalPos>empty)
                    .serialize(net.minecraft.core.GlobalPos.CODEC.optionalFieldOf("pos").codec())
                    .build());

    /**
     * 《副本/18》ulan 彩蛋的当日计数：按玩家、按 UTC 地球日。
     * 只统计「新钥匙第一次成功进本」，死亡重进不重复计数；跨日由 day 字段判零。
     */
    public static final Supplier<AttachmentType<Long>> ULAN_DAILY_DAY =
            ATTACHMENT_TYPES.register("ulan_daily_day",
                    () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath().build());
    public static final Supplier<AttachmentType<Integer>> ULAN_DAILY_COUNT =
            ATTACHMENT_TYPES.register("ulan_daily_count",
                    () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    // 移动预测缓存属于各端的玩家实例，不持久化、不同步，也不复制到重生玩家。
    public static final Supplier<AttachmentType<WaterWalkingState>> WATER_WALKING =
            ATTACHMENT_TYPES.register("water_walking",
                    () -> AttachmentType.builder(WaterWalkingState::new).build());
    // 服务端权威、按需同步到本地玩家；死亡与退出时随玩家实例释放。
    public static final Supplier<AttachmentType<com.piranport.combat.AASilenceState>> AA_SILENCE =
            ATTACHMENT_TYPES.register("aa_silence",
                    () -> AttachmentType.builder(com.piranport.combat.AASilenceState::new).build());

    // 只同步取弹失败的武器种类，换装或补给后移除，旁观者无需读取女仆或主人的背包。
    public static final Supplier<AttachmentType<Item>> MAID_EMPTY_WEAPON =
            ATTACHMENT_TYPES.register("maid_empty_weapon",
                    () -> AttachmentType.builder(() -> Items.AIR)
                            .sync(ByteBufCodecs.registry(Registries.ITEM)).build());

    /**
     * 玩家舰装挂点快照：服务端 {@link com.piranport.handler.RiggingLoadoutHandler} 定时重建，
     * 内容变化才 setData（附件同步自动广播给看得见该玩家的客户端）。
     *
     * <p><b>只 sync 不 serialize</b>：值里是 count=1 的 ItemStack 展示副本，只服务渲染，
     * 不需要进存档；NeoForge 的 {@code AttachmentType.Builder#sync(StreamCodec)} 支持独立使用。
     * 非持久化附件在玩家重生时也不会被复制，服务端下一个周期会重新填上。
     */
    public static final Supplier<AttachmentType<RiggingLoadout>> RIGGING_LOADOUT =
            ATTACHMENT_TYPES.register("rigging_loadout",
                    () -> AttachmentType.builder(() -> RiggingLoadout.EMPTY)
                            .sync(RiggingLoadout.STREAM_CODEC)
                            .build());
}
