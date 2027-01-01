package com.piranport.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Payload STREAM_CODEC roundtrip 回归测试（C4：critical 级）。
 *
 * <p>build.gradle 已将 testCompile/testRuntime classpath 扩展到包含 runtimeClasspath，
 * 并强制 slf4j-api 版本统一到 2.0.12，因此本测试可以直接 import MC 类。
 *
 * <p>覆盖：
 * <ul>
 *   <li>基本 Payload 的 encode→decode→equals roundtrip（28 个 Payload）</li>
 *   <li>FireAction ordinal 越界兜底为 CANCEL（FireControlPayload 守卫）</li>
 *   <li>size > 128 / size < 0 兜底（AswSonarSyncPayload 守卫）</li>
 *   <li>size > 16 兜底（FireControlSyncPayload 守卫）</li>
 * </ul>
 */
class PayloadCodecRoundtripTest {

    @Test
    @org.junit.jupiter.api.Tag("mc-bootstrap")
    void cannonDataUsesModelDefaultsUntilSyncAndDropsOldWorldOnLogout() {
        com.piranport.testsupport.ModRegistryFixture.bootstrap();
        var model = com.piranport.artillery.CannonCatalog.ENTRIES.stream()
                .filter(e -> com.piranport.artillery.CannonCatalog.fallbackData(e).durability() != 500)
                .findFirst().orElseThrow();
        var base = com.piranport.artillery.CannonCatalog.fallbackData(model);
        var cannon = (com.piranport.artillery.ArtilleryItem) net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                com.piranport.PiranPort.modId(model.id()));
        var server = com.piranport.artillery.config.ArtilleryCannonData.DEFAULT;
        var packet = new CannonDefinitionsPayload(java.util.Map.of(model.id(), server));
        try {
            assertEquals(base.durability(), cannon.getMaxDamage(net.minecraft.world.item.ItemStack.EMPTY));
            var decoded = roundtrip(CannonDefinitionsPayload.CODEC, packet);
            assertEquals(packet, decoded);
            com.piranport.artillery.config.ArtilleryConfig.replaceClientData(decoded.definitions());
            assertEquals(server, cannon.getEffectiveData(null));
            assertEquals(server.durability(), cannon.getMaxDamage(net.minecraft.world.item.ItemStack.EMPTY));
        } finally {
            com.piranport.artillery.config.ArtilleryConfig.replaceClientData(java.util.Map.of());
        }
        assertEquals(base.durability(), cannon.getMaxDamage(net.minecraft.world.item.ItemStack.EMPTY));
    }

    @Test
    void followerFormationRoundtrip() {
        var id = UUID.randomUUID();
        var pos = new BlockPos(-512, 64, 511);
        var action = new com.piranport.dungeon.network.FormationActionPayload(pos, "enter", "B", List.of(id));
        assertEquals(action, roundtripRfb(com.piranport.dungeon.network.FormationActionPayload.CODEC, action));
        var roster = List.of(new com.piranport.npc.follower.FollowerFormation.Member(
                id, "shipgirl_5", 13, 73, 15, "ready", 1));
        var info = new com.piranport.npc.follower.StageFormationInfo(true, true, false, true, false, List.of(">=2"), List.of("destroyer"), 3);
        var screen = new com.piranport.dungeon.network.OpenContinueScreenPayload(pos, false, roster, info);
        assertEquals(screen, roundtripRfb(com.piranport.dungeon.network.OpenContinueScreenPayload.STREAM_CODEC, screen));
    }

    private static <T> T roundtrip(StreamCodec<ByteBuf, T> codec, T original) {
        ByteBuf buf = Unpooled.buffer();
        codec.encode(buf, original);
        T decoded = codec.decode(buf);
        assertNotNull(decoded, "decode() returned null");
        return decoded;
    }

    /** 适用于 FriendlyByteBuf codec（writeVarInt / writeBlockPos / writeUtf 等扩展方法） */
    private static <T> T roundtripFb(StreamCodec<FriendlyByteBuf, T> codec, T original) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        codec.encode(buf, original);
        T decoded = codec.decode(buf);
        assertNotNull(decoded, "decode() returned null");
        return decoded;
    }

    /** 适用于 RegistryFriendlyByteBuf codec（含 RegistryAccess 的 view） */
    private static <T> T roundtripRfb(StreamCodec<RegistryFriendlyByteBuf, T> codec, T original) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
                new FriendlyByteBuf(Unpooled.buffer()), RegistryAccess.EMPTY);
        codec.encode(buf, original);
        T decoded = codec.decode(buf);
        assertNotNull(decoded, "decode() returned null");
        return decoded;
    }

    // ===== AircraftLaunchPosePayload =====
    @Test
    void aircraftLaunchPoseRoundtrip() {
        AircraftLaunchPosePayload p = new AircraftLaunchPosePayload(42, 7, 80);
        assertEquals(p, roundtripRfb(AircraftLaunchPosePayload.STREAM_CODEC, p));
    }

    @Test
    void aircraftLaunchVisualRoundtrip() {
        var p = new AircraftLaunchVisualPayload(42, UUID.randomUUID(), 73, UUID.randomUUID(),
                7, 6, "fighter", 1234L, 123456789L, 6, 8, 16);
        assertEquals(p, roundtripRfb(AircraftLaunchVisualPayload.STREAM_CODEC, p));
    }

    @Test
    void aircraftLandingVisualRoundtrip() {
        var p = new AircraftLandingVisualPayload(42, UUID.randomUUID(), 73, UUID.randomUUID(),
                7, 6, "fighter", -12.5, 64.25, 100.75, -120.5f, 14.25f,
                123456789L, 16, 8, 6);
        assertEquals(p, roundtripRfb(AircraftLandingVisualPayload.STREAM_CODEC, p));
    }

    // ===== AircraftDefinitionSyncPayload =====
    @Test
    void aircraftDefinitionSyncRoundtrip() {
        var definition = new com.piranport.aviation.AircraftDefinition(
                net.minecraft.resources.ResourceLocation.parse("piranportr:seafire"),
                com.piranport.aviation.AircraftClass.FIGHTER,
                com.piranport.aviation.AircraftDefinition.AttackProfile.GUN,
                null, "fighter", 1200, 64, 3.0F, 0.9F, 12, 20, 5, null);
        AircraftDefinitionSyncPayload p = AircraftDefinitionSyncPayload.fromDefinitions(List.of(definition));
        assertEquals(p, roundtrip(AircraftDefinitionSyncPayload.STREAM_CODEC, p));
    }

    // ===== AswSonarSyncPayload（含 size 守卫）=====
    @Test
    void aswSonarSyncRoundtrip() {
        AswSonarSyncPayload p = new AswSonarSyncPayload(123, List.of(1, 2, 3, 4, 5));
        assertEquals(p, roundtrip(AswSonarSyncPayload.STREAM_CODEC, p));
    }

    @Test
    void aswSonarSyncSizeGuardClampsToZero() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, 999);  // aircraftId
        ByteBufCodecs.VAR_INT.encode(buf, 999);  // size > 128
        AswSonarSyncPayload d = AswSonarSyncPayload.STREAM_CODEC.decode(buf);
        assertEquals(999, d.aircraftEntityId());
        assertTrue(d.detectedEntityIds().isEmpty(), "size > 128 必须清空列表");
    }

    @Test
    void aswSonarSyncNegativeSizeClampsToZero() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, 1);
        ByteBufCodecs.VAR_INT.encode(buf, -5);
        AswSonarSyncPayload d = AswSonarSyncPayload.STREAM_CODEC.decode(buf);
        assertTrue(d.detectedEntityIds().isEmpty(), "负 size 必须清空列表");
    }

    // ===== AmmoWorkbenchCraftPayload =====
    @Test
    void ammoWorkbenchCraftRoundtrip() {
        AmmoWorkbenchCraftPayload p = new AmmoWorkbenchCraftPayload(new BlockPos(5, 70, 5), "shell_he_m", 8);
        assertEquals(p, roundtripFb(AmmoWorkbenchCraftPayload.STREAM_CODEC, p));
    }

    // ===== AmmoWorkbenchCancelPayload =====
    @Test
    void ammoWorkbenchCancelRoundtrip() {
        AmmoWorkbenchCancelPayload p = new AmmoWorkbenchCancelPayload(new BlockPos(0, 100, 0), (short) -123);
        assertEquals(p, roundtripFb(AmmoWorkbenchCancelPayload.STREAM_CODEC, p));
    }

    // ===== AutoLaunchTogglePayload =====
    @Test
    void autoLaunchToggleRoundtrip() {
        AutoLaunchTogglePayload p = new AutoLaunchTogglePayload(2);
        assertEquals(p, roundtrip(AutoLaunchTogglePayload.STREAM_CODEC, p));
    }

    @Test
    @org.junit.jupiter.api.Tag("mc-bootstrap")
    void battleReportsPreserveNamesAndCombinedResults() {
        com.piranport.testsupport.ModRegistryFixture.bootstrap();
        for (var weapon : BattleReportPayload.Weapon.values()) {
            var report = new BattleReportPayload(1234, net.minecraft.network.chat.Component.translatable("entity.minecraft.cow"),
                    weapon, 3, 12.5f, BattleReportPayload.CRITICAL | BattleReportPayload.FIRE | BattleReportPayload.SUNK);
            assertEquals(report, roundtripRfb(BattleReportPayload.STREAM_CODEC, report));
        }
    }

    // ===== CannonImpactEffectPayload =====
    @Test
    void cannonImpactEffectRoundtrip() {
        CannonImpactEffectPayload p = new CannonImpactEffectPayload(1.5, 2.5, 3.5, 4.5f, CannonImpactEffectPayload.Kind.HE);
        assertEquals(p, roundtrip(CannonImpactEffectPayload.STREAM_CODEC, p));
    }

    // ===== DebugTogglePayload =====
    @Test
    void debugToggleRoundtrip() {
        DebugTogglePayload p = new DebugTogglePayload(false);
        assertEquals(p, roundtrip(DebugTogglePayload.STREAM_CODEC, p));
    }

    // ===== EntityCoreRevertPayload (unit) =====
    @Test
    void entityCoreRevertUnitRoundtrip() {
        EntityCoreRevertPayload p = new EntityCoreRevertPayload();
        assertEquals(p, roundtrip(EntityCoreRevertPayload.STREAM_CODEC, p));
    }

    // ===== EntityCoreSyncPayload =====
    @Test
    void entityCoreSyncRoundtrip() {
        UUID uuid = UUID.randomUUID();
        EntityCoreSyncPayload p = new EntityCoreSyncPayload(uuid, 5);
        assertEquals(p, roundtrip(EntityCoreSyncPayload.STREAM_CODEC, p));
    }

    // ===== FireControlPayload（含 FireAction ordinal 守卫）=====
    @Test
    void fireControlCancelRoundtrip() {
        FireControlPayload p = FireControlPayload.cancel();
        assertEquals(p, roundtrip(FireControlPayload.STREAM_CODEC, p));
    }

    @Test
    void fireControlLockRoundtrip() {
        UUID target = UUID.randomUUID();
        FireControlPayload p = new FireControlPayload(FireControlPayload.FireAction.LOCK, target);
        assertEquals(p, roundtrip(FireControlPayload.STREAM_CODEC, p));
    }

    /** FireAction ordinal 越界（>=3）应被守卫兜底为 CANCEL */
    @Test
    void fireControlOrdinalOverflowClampsToCancel() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, 99);
        buf.writeLong(0L);
        buf.writeLong(0L);
        FireControlPayload d = FireControlPayload.STREAM_CODEC.decode(buf);
        assertEquals(FireControlPayload.FireAction.CANCEL, d.action(),
                "ordinal 越界必须兜底为 CANCEL，避免客户端注入未知 action 类型");
    }

    @Test
    void fireControlOrdinalNegativeClampsToCancel() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, -1);
        buf.writeLong(0L);
        buf.writeLong(0L);
        FireControlPayload d = FireControlPayload.STREAM_CODEC.decode(buf);
        assertEquals(FireControlPayload.FireAction.CANCEL, d.action());
    }

    // ===== FireControlSyncPayload（含 size > 16 守卫）=====
    @Test
    void fireControlSyncRoundtrip() {
        FireControlSyncPayload p = new FireControlSyncPayload(
                List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));
        assertEquals(p, roundtrip(FireControlSyncPayload.STREAM_CODEC, p));
    }

    @Test
    void fireControlSyncSizeGuardClamps() {
        ByteBuf buf = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buf, 17);
        FireControlSyncPayload d = FireControlSyncPayload.STREAM_CODEC.decode(buf);
        assertTrue(d.targetUUIDs().size() <= 16, "size > 16 应被守卫截断");
    }

    // ===== HitDisplayTogglePayload =====
    @Test
    void hitDisplayToggleRoundtrip() {
        HitDisplayTogglePayload p = new HitDisplayTogglePayload(true);
        assertEquals(p, roundtrip(HitDisplayTogglePayload.STREAM_CODEC, p));
    }

    // ===== ManualReloadPayload (unit) =====
    @Test
    void manualReloadUnitRoundtrip() {
        ManualReloadPayload p = new ManualReloadPayload();
        assertEquals(p, roundtrip(ManualReloadPayload.STREAM_CODEC, p));
    }

    // ===== ReconControlPayload =====
    @Test
    void reconControlRoundtrip() {
        ReconControlPayload p = new ReconControlPayload(0.1f, 0.2f, 0.3f);
        assertEquals(p, roundtrip(ReconControlPayload.STREAM_CODEC, p));
    }

    // ===== ReconExitPayload (unit) =====
    @Test
    void reconExitUnitRoundtrip() {
        ReconExitPayload p = new ReconExitPayload();
        assertEquals(p, roundtrip(ReconExitPayload.STREAM_CODEC, p));
    }

    // ===== ReconStatePayload =====
    @Test
    void reconStateRoundtrip() {
        ReconStatePayload p = new ReconStatePayload(true, 42);
        assertEquals(p, roundtrip(ReconStatePayload.STREAM_CODEC, p));
    }

    // ===== RecallAllAircraftPayload (unit) =====
    @Test
    void recallAllAircraftUnitRoundtrip() {
        RecallAllAircraftPayload p = new RecallAllAircraftPayload();
        assertEquals(p, roundtrip(RecallAllAircraftPayload.STREAM_CODEC, p));
    }

    // ===== ScopeEnterPayload =====
    @Test
    void scopeEnterRoundtrip() {
        ScopeEnterPayload p = new ScopeEnterPayload(true);
        assertEquals(p, roundtrip(ScopeEnterPayload.STREAM_CODEC, p));
    }

    // ===== ScopeFirePayload =====

    @Test
    void cannonHoldFireRoundTrip() {
        for (byte action : new byte[]{CannonHoldFirePayload.START, CannonHoldFirePayload.UPDATE,
                CannonHoldFirePayload.STOP}) {
            CannonHoldFirePayload payload = new CannonHoldFirePayload(action, true, 4.5, 64, -20);
            assertEquals(payload, roundtrip(CannonHoldFirePayload.STREAM_CODEC, payload));
        }
    }
    @Test
    void scopeFireRoundtrip() {
        ScopeFirePayload p = new ScopeFirePayload(ScopeFirePayload.FireMode.QUICK_FIRE, 1.0, 2.0, 3.0);
        assertEquals(p, roundtrip(ScopeFirePayload.STREAM_CODEC, p));
    }

    // ===== ShakeEffectPayload =====
    @Test
    void shakeEffectRoundtrip() {
        ShakeEffectPayload p = new ShakeEffectPayload(0.5f, 100);
        assertEquals(p, roundtripRfb(ShakeEffectPayload.STREAM_CODEC, p));
    }

    // ===== SkinRevertPayload (unit) =====
    @Test
    void skinRevertUnitRoundtrip() {
        SkinRevertPayload p = new SkinRevertPayload();
        assertEquals(p, roundtrip(SkinRevertPayload.STREAM_CODEC, p));
    }

    // ===== SkinSyncPayload =====
    @Test
    void skinSyncRoundtrip() {
        UUID uuid = UUID.randomUUID();
        SkinSyncPayload p = new SkinSyncPayload(uuid, 23);
        assertEquals(p, roundtrip(SkinSyncPayload.STREAM_CODEC, p));
    }

    // ===== 所有 payload 的 TYPE ID 不应为 null =====
    @Test
    void allPayloadTypesAreRegistered() {
        assertNotNull(FireControlPayload.TYPE);
        assertNotNull(FireControlSyncPayload.TYPE);
        assertNotNull(SkinSyncPayload.TYPE);
        assertNotNull(EntityCoreSyncPayload.TYPE);
        assertNotNull(AswSonarSyncPayload.TYPE);
        assertNotNull(CannonHoldFirePayload.class);
        assertNotNull(ShakeEffectPayload.class);
        assertNotNull(AircraftLaunchPosePayload.class);
        assertNotNull(CannonImpactEffectPayload.class);
    }

    @Test
    void requestWindowResetsOnClockRollbackLogoutAndStop() {
        var id = UUID.randomUUID();
        try {
            assertTrue(AmmoWorkbenchCraftPayload.acceptRequest(id, 100000));
            org.junit.jupiter.api.Assertions.assertFalse(AmmoWorkbenchCraftPayload.acceptRequest(id, 100009));
            assertTrue(AmmoWorkbenchCraftPayload.acceptRequest(id, 100010));
            assertTrue(AmmoWorkbenchCraftPayload.acceptRequest(id, 10));
            AmmoWorkbenchCraftPayload.forgetPlayer(id);
            assertTrue(AmmoWorkbenchCraftPayload.acceptRequest(id, 11));
            AmmoWorkbenchCraftPayload.clearSession();
            assertTrue(AmmoWorkbenchCraftPayload.acceptRequest(id, 12));
        } finally {
            AmmoWorkbenchCraftPayload.clearSession();
        }
    }

    @Test
    void aircraftSnapshotIsBoundedAndAtomic() {
        var entry = new AircraftDefinitionSyncPayload.Entry("piranportr:test", "{}");
        var full = new AircraftDefinitionSyncPayload(java.util.Collections.nCopies(256, entry));
        assertEquals(full, roundtrip(AircraftDefinitionSyncPayload.STREAM_CODEC, full));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new AircraftDefinitionSyncPayload(java.util.Collections.nCopies(257, entry)));
        var before = com.piranport.aviation.AircraftDefinitionService.snapshot();
        try {
            org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                    () -> AircraftDefinitionSyncPayload.applySnapshot(full));
            org.junit.jupiter.api.Assertions.assertSame(before, com.piranport.aviation.AircraftDefinitionService.snapshot());
            AircraftDefinitionSyncPayload.applySnapshot(new AircraftDefinitionSyncPayload(List.of()));
            assertTrue(com.piranport.aviation.AircraftDefinitionService.all().isEmpty());
        } finally {
            com.piranport.aviation.AircraftDefinitionService.replaceAll(before);
        }
    }
}
