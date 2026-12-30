package com.piranport.rigging;

import com.piranport.aviation.AircraftLandingTimeline;
import com.piranport.artillery.ArtilleryItem;
import com.piranport.client.RiggingDeckClientState;
import com.piranport.entity.MissileEntity;
import com.piranport.item.AircraftItem;
import com.piranport.item.MissileLauncherItem;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import com.piranport.terminal.TerminalParameters;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RiggingLoadout#STREAM_CODEC} 的往返测试。
 *
 * <p>ItemStack 的 StreamCodec 需要真实物品注册表，所以按仓库既有约定打
 * {@code mc-bootstrap} 标签，由独立的 {@code mcBootstrapTest} JVM 执行。
 *
 * <p>断言不能直接 {@code assertEquals(original, decoded)}：记录里的 ItemStack 没有重写
 * equals，按引用比较，必须逐项比 socket/category 并走 {@link ItemStack#matches}。
 */
@Tag("mc-bootstrap")
class RiggingLoadoutCodecTest {

    private static boolean bootstrapped;
    private static AircraftItem testAircraftA;
    private static AircraftItem testAircraftB;
    private static ArtilleryItem testCannon;
    private static MissileLauncherItem testAntiShipLauncher;

    @BeforeAll
    static void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;

        SharedConstants.tryDetectVersion();
        // 纯 JUnit 环境没有 FML 启动流程；FeatureFlags.<clinit> 会读 LoadingModList。
        // 塞一个空列表进去，加载器就会认为「没有模组声明特性开关」，bootstrap 得以继续。
        net.neoforged.fml.loading.LoadingModList.of(
                List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (BuiltInRegistries.ITEM instanceof MappedRegistry<?> mapped) {
            mapped.unfreeze();
        }
        testAircraftA = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("piranportr_test", "aircraft_a"),
                new AircraftItem(new Item.Properties()));
        testAircraftB = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("piranportr_test", "aircraft_b"),
                new AircraftItem(new Item.Properties()));
        testCannon = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("piranportr_test", "cannon"),
                new ArtilleryItem(new Item.Properties()));
        testAntiShipLauncher = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("piranportr_test", "anti_ship_launcher"),
                new MissileLauncherItem(new Item.Properties(), MissileEntity.MissileType.ANTI_SHIP,
                        1, 1, 1, 1, 1, () -> Items.ARROW));
        // 纯 JUnit 环境没有 NeoForge 的注册表同步阶段，item 注册表默认 doesSync=false，
        // ItemStack.STREAM_CODEC 会拒绝按 ID 编解码。这里只给测试 JVM 打上同步标记。
        markItemRegistrySynced();
    }

    private static void markItemRegistrySynced() {
        try {
            var setSync = Class.forName("net.neoforged.neoforge.registries.BaseMappedRegistry")
                    .getDeclaredMethod("setSync", boolean.class);
            setSync.setAccessible(true);
            setSync.invoke(BuiltInRegistries.ITEM, true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("无法把 item 注册表标记为同步", e);
        }
    }

    private static void enableSpecialRigging() {
        var values = Map.of("global.special_rigging.enabled", "true");
        TerminalParameters.applyClient(values, values, List.of(), 1, "");
    }

    @org.junit.jupiter.api.AfterEach
    void resetRiggingSettings() {
        TerminalParameters.clearClient();
    }

    @Test
    void defaultUsesFullGeneralLayoutAndRestoresItAfterSwitchingOff() {
        Inventory inventory = new Inventory(null);
        for (int slot = 0; slot < 3; slot++) inventory.items.set(slot, new ItemStack(testCannon));
        var general = RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), false, false, true);
        assertEquals(3, general.mounts().size());
        assertEquals(RiggingLoadout.HULL_DEFAULT, general.hullProfile());
        assertEquals(RiggingLoadout.HULL_DEFAULT,
                RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), true).hullProfile());
        enableSpecialRigging();
        var special = RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), false, false, true);
        assertNotEquals(general.fingerprint(), special.fingerprint());
        var off = Map.of("global.special_rigging.enabled", "false");
        TerminalParameters.applyClient(off, off, List.of(), 2, "");
        assertEquals(general.fingerprint(), RiggingLoadoutResolver.assign(inventory, 0, false, false,
                List.of(), false, false, true).fingerprint());
        assertEquals(RiggingLoadout.HULL_DEFAULT, RiggingLoadoutResolver.assign(new Inventory(null), 0, true).hullProfile());
    }

    @Test
    void droppingAircraftAndLastCannonRestoresBothSidesEvenDuringFlight() {
        Inventory inventory = new Inventory(null);
        inventory.items.set(1, new ItemStack(testCannon));
        inventory.items.set(3, new ItemStack(testAircraftA));
        inventory.items.set(5, new ItemStack(Items.IRON_PICKAXE));
        var mixed = RiggingLoadoutResolver.assign(inventory, 0);
        assertTrue(mixed.hasAircraft());
        assertFalse(mixed.hasRemovedWeapon(inventory));
        inventory.items.set(3, ItemStack.EMPTY);
        assertTrue(mixed.hasRemovedWeapon(inventory));
        var guns = RiggingLoadoutResolver.assign(inventory, 0, true);
        assertTrue(guns.hasAircraft());
        inventory.items.set(1, ItemStack.EMPTY);
        assertTrue(guns.hasRemovedWeapon(inventory));
        for (boolean flying : List.of(false, true)) {
            var empty = RiggingLoadoutResolver.assign(inventory, 0, flying);
            assertFalse(empty.isEmpty());
            assertFalse(empty.hasAircraft());
            assertTrue(empty.mounts().isEmpty());
            assertEquals(RiggingLoadout.HULL_DEFAULT, empty.hullProfile());
            assertEquals(4, RiggingLoadoutResolver.sideSockets(empty.hasAircraft()).size());
            assertNotEquals(mixed.fingerprint(), empty.fingerprint());
        }
        enableSpecialRigging();
        assertEquals(RiggingLoadout.HULL_DEFAULT, RiggingLoadoutResolver.assign(inventory, 0, true).hullProfile());
        assertEquals(RiggingLoadout.HULL_DEFAULT, RiggingLoadoutResolver.assign(inventory, 0, true, false,
                List.of(), false, false, true).hullProfile());
    }

    @Test
    void returningAircraftTemporarilyRestoresEmptyDeck() {
        enableSpecialRigging();
        var inventory = new net.minecraft.world.entity.player.Inventory(null);
        RiggingLoadout airborne = RiggingLoadoutResolver.assign(inventory, 0, true, true);
        assertTrue(airborne.hasAircraft());
        assertTrue(airborne.mounts().isEmpty());
        assertFalse(airborne.isEmpty(), "空甲板不是未变身哨兵，渲染层不能将其跳过");
        RegistryFriendlyByteBuf buffer = newBuffer();
        try {
            RiggingLoadout.STREAM_CODEC.encode(buffer, airborne);
            RiggingLoadout decoded = RiggingLoadout.STREAM_CODEC.decode(buffer);
            assertTrue(decoded.hasAircraft());
            assertEquals(RiggingLoadout.HULL_CORAL_SEA, decoded.hullProfile());
            assertFalse(decoded.isEmpty());
            assertTrue(decoded.mounts().isEmpty());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
        assertEquals(RiggingLoadout.HULL_CORAL_SEA, airborne.hullProfile());
        assertEquals(List.of(RiggingSocket.SIDE_LEFT_2, RiggingSocket.SIDE_LEFT_1),
                RiggingLoadoutResolver.sideSockets(airborne.hasAircraft()));
        RiggingLoadout landed = RiggingLoadoutResolver.assign(inventory, 0, false);
        assertFalse(landed.hasAircraft());
        assertEquals(RiggingLoadout.HULL_DEFAULT, landed.hullProfile());
        assertEquals(landed.hasAircraft(), RiggingLoadoutResolver.assign(inventory, 0).hasAircraft());
    }

    @Test
    void coralSeaIgnoresOrdinaryItemsButNotMixedEquipment() {
        enableSpecialRigging();
        Inventory inventory = new Inventory(null);
        inventory.items.set(1, new ItemStack(testAircraftA));
        inventory.items.set(2, new ItemStack(net.minecraft.world.item.Items.APPLE));
        assertEquals(RiggingLoadout.HULL_CORAL_SEA, RiggingLoadoutResolver.assign(inventory, 1).hullProfile());
        inventory.items.set(8, new ItemStack(testCannon));
        assertNotEquals(RiggingLoadout.HULL_CORAL_SEA, RiggingLoadoutResolver.assign(inventory, 1).hullProfile());
    }

    @Test
    void hoodRequiresLargeCoreAndOnlyCannons() {
        enableSpecialRigging();
        Inventory inventory = new Inventory(null);
        int hood = RiggingLoadout.HULL_HOOD;
        assertNotEquals(hood, RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), true).hullProfile());
        inventory.items.set(1, new ItemStack(testCannon));
        assertEquals(hood, RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), true).hullProfile());
        assertNotEquals(hood, RiggingLoadoutResolver.assign(inventory, 0).hullProfile());
        assertNotEquals(hood, RiggingLoadoutResolver.assign(inventory, 0, true, false, List.of(), true).hullProfile());
        inventory.items.set(8, new ItemStack(testAircraftA));
        assertNotEquals(hood, RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), true).hullProfile());
    }

    @Test
    void mediumShowsOnlyFirstTwoCannonsEvenWhenThirdIsSelected() {
        enableSpecialRigging();
        Inventory inventory = new Inventory(null);
        inventory.items.set(0, new ItemStack(testAircraftA));
        for (int i : List.of(1, 4, 7)) inventory.items.set(i, new ItemStack(testCannon));
        inventory.selected = 7;
        var result = RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(), false, false, true);
        assertEquals(RiggingLoadout.HULL_MEDIUM_1061, result.hullProfile());
        assertEquals(2, result.mounts().size());
        assertEquals(RiggingSocket.SIDE_LEFT_2, socketForSlot(result, 1));
        assertEquals(RiggingSocket.SIDE_RIGHT_2, socketForSlot(result, 4));
    }

    @Test
    void selectedAircraftUsesForwardDeckSlot() {
        Inventory inventory = new Inventory(null);
        ItemStack rearAircraft = new ItemStack(testAircraftA);
        ItemStack selectedAircraft = new ItemStack(testAircraftB);
        inventory.items.set(2, rearAircraft);
        inventory.items.set(5, selectedAircraft);
        inventory.selected = 5;

        RiggingLoadout loadout = RiggingLoadoutResolver.assign(inventory, 0);

        assertEquals(RiggingSocket.DECK_1, socketForSlot(loadout, 5),
                "主手飞机必须使用甲板前方机位，放飞交接才不会穿过舰装");
        assertEquals(RiggingSocket.DECK_2, socketForSlot(loadout, 2));
    }

    @Test
    void selectedSideWeaponKeepsLeftFrontWithParkedAirborneOrAnimatingDeck() {
        Inventory inventory = new Inventory(null);
        inventory.items.set(0, new ItemStack(testCannon));
        inventory.items.set(1, new ItemStack(testCannon));
        inventory.items.set(2, new ItemStack(testCannon));
        inventory.items.set(5, new ItemStack(testAntiShipLauncher));
        inventory.items.set(6, new ItemStack(testAircraftA));
        inventory.selected = 5;

        var parked = RiggingLoadoutResolver.assign(inventory, 0);
        assertEquals(RiggingSocket.SIDE_LEFT_2, socketForSlot(parked, 5));
        assertEquals(RiggingSocket.SIDE_LEFT_1, socketForSlot(parked, 0));
        assertEquals(RiggingSocket.DECK_1, socketForSlot(parked, 6));
        assertEquals(3, parked.mounts().size());

        inventory.items.set(6, ItemStack.EMPTY);
        inventory.selected = 1;
        var airborne = RiggingLoadoutResolver.assign(inventory, 0, true);
        assertEquals(RiggingSocket.SIDE_LEFT_2, socketForSlot(airborne, 1));
        var afterLanding = RiggingLoadoutResolver.assign(inventory, 0);
        assertEquals(RiggingSocket.SIDE_LEFT_2, socketForSlot(afterLanding, 1));
        assertEquals(RiggingSocket.SIDE_LEFT_1, socketForSlot(afterLanding, 2));
        assertFalse(RiggingDeckClientState.hidesSideMount(mountForSlot(afterLanding, 1), true));
        for (int slot : List.of(0, 5)) {
            assertTrue(RiggingDeckClientState.hidesSideMount(mountForSlot(afterLanding, slot), true));
            assertFalse(RiggingDeckClientState.hidesSideMount(mountForSlot(afterLanding, slot), false));
        }
    }

    @Test
    void selectingAircraftKeepsAircraftAndSpareCannonInTheirOwnFrontSlots() {
        Inventory inventory = new Inventory(null);
        inventory.items.set(0, new ItemStack(testCannon));
        inventory.items.set(1, new ItemStack(testAircraftA));
        inventory.items.set(5, new ItemStack(testAircraftB));
        inventory.selected = 5;

        var loadout = RiggingLoadoutResolver.assign(inventory, 0);
        assertEquals(RiggingSocket.SIDE_LEFT_2, socketForSlot(loadout, 0));
        assertEquals(RiggingSocket.DECK_1, socketForSlot(loadout, 5));
    }

    @Test
    void staggeredLandingsOnlyRestoreParkedAircraftAfterLastLanding() {
        Inventory inventory = new Inventory(null);
        inventory.items.set(2, new ItemStack(testAircraftA));
        var timeline = new AircraftLandingTimeline(16, 8, 6);
        var firstReturned = RiggingLoadoutResolver.assign(inventory, 0, true, true);

        assertTrue(firstReturned.hasAircraft());
        assertEquals(RiggingSocket.DECK_1, socketForSlot(firstReturned, 2));
        assertTrue(firstReturned.hidesParkedAircraft(timeline.holdsDeck(40)),
                "先到飞机的动画已经结束，但下一架仍在返航，甲板不能恢复显示");

        inventory.items.set(5, new ItemStack(testAircraftB));
        var lastReturned = RiggingLoadoutResolver.assign(inventory, 0, false, false);
        assertEquals(2, lastReturned.mounts().size());
        assertTrue(lastReturned.hidesParkedAircraft(timeline.holdsDeck(20)),
                "末架实体已回收，但仍在播放着舰滑行");
        assertTrue(lastReturned.hidesParkedAircraft(timeline.holdsDeck(24)),
                "滑行结束立即隐藏飞机，甲板保持空置直到复位结束");
        assertFalse(lastReturned.hidesParkedAircraft(timeline.holdsDeck(30)));
        assertNotEquals(lastReturned.fingerprint(),
                RiggingLoadoutResolver.assign(inventory, 0, true, true).fingerprint(),
                "即使挂点不变，返航标志改变也必须同步");
    }

    private static RiggingSocket socketForSlot(RiggingLoadout loadout, int sourceSlot) {
        return mountForSlot(loadout, sourceSlot).socket();
    }

    private static RiggingMount mountForSlot(RiggingLoadout loadout, int sourceSlot) {
        return loadout.mounts().stream()
                .filter(mount -> mount.sourceSlot() == sourceSlot)
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing mount for slot " + sourceSlot));
    }

    @Test
    void backPlatformFiltersBeforeLimitingAndSyncsInSlotOrder() {
        Item sonar = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.parse("piranportr_test:sonar"),
                new com.piranport.item.SonarItem(new Item.Properties(), 1));
        Item radar = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.parse("piranportr_test:radar"),
                new com.piranport.item.FireControlRadarItem(new Item.Properties(), 1, 1));
        Inventory inventory = new Inventory(null);
        inventory.items.set(0, new ItemStack(radar));
        assertTrue(RiggingLoadoutResolver.assign(inventory, 0).mounts().isEmpty());
        var loadout = RiggingLoadoutResolver.assign(inventory, 0, false, false, List.of(
                ItemStack.EMPTY, new ItemStack(Items.STONE), new ItemStack(sonar), new ItemStack(radar), new ItemStack(sonar)));
        var buf = newBuffer();
        RiggingLoadout.STREAM_CODEC.encode(buf, loadout);
        var mounts = RiggingLoadout.STREAM_CODEC.decode(buf).mounts();
        assertEquals(List.of(RiggingSocket.BACK_1, RiggingSocket.BACK_2), mounts.stream().map(RiggingMount::socket).toList());
        assertEquals(List.of(sonar, radar), mounts.stream().map(m -> m.stack().getItem()).toList());
        assertTrue(mounts.stream().allMatch(m -> m.category() == RiggingCategory.ENHANCEMENT && m.sourceSlot() == -1));
    }

    @Test
    void roundTripsFullLoadout() {
        RiggingLoadout original = new RiggingLoadout(
                List.of(
                        new RiggingMount(RiggingSocket.LEG_LEFT, RiggingCategory.TORPEDO,
                                new ItemStack(Items.DIAMOND_SWORD)),
                        new RiggingMount(RiggingSocket.SIDE_LEFT_1, RiggingCategory.CANNON,
                                new ItemStack(Items.IRON_AXE)),
                        new RiggingMount(RiggingSocket.DECK_1, RiggingCategory.AIRCRAFT,
                                new ItemStack(Items.ELYTRA), 7)),
                true,
                RiggingLoadout.HULL_CARRIER,
                3,
                true);

        RegistryFriendlyByteBuf buf = newBuffer();
        RiggingLoadout.STREAM_CODEC.encode(buf, original);
        RiggingLoadout decoded = RiggingLoadout.STREAM_CODEC.decode(buf);

        assertLoadoutMatches(original, decoded);
        assertEquals(3, decoded.mounts().size());
        assertEquals(0, buf.readableBytes(), "decode 应正好消费完 encode 写出的全部字节");
    }

    @Test
    void roundTripsEmptySentinel() {
        RegistryFriendlyByteBuf buf = newBuffer();
        RiggingLoadout.STREAM_CODEC.encode(buf, RiggingLoadout.EMPTY);
        RiggingLoadout decoded = RiggingLoadout.STREAM_CODEC.decode(buf);

        assertTrue(decoded.isEmpty(), "EMPTY 的 selectedSlot 哨兵必须原样往返");
        assertEquals(-1, decoded.selectedSlot());
        assertEquals(0, decoded.mounts().size());
        assertEquals(0, decoded.hullProfile());
        assertFalse(decoded.hasAircraft());
        assertFalse(decoded.hasReturningAircraft());
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void keepsDisplayStackCountAtOne() {
        ItemStack stacked = new ItemStack(Items.IRON_INGOT, 16);
        RiggingMount mount = new RiggingMount(RiggingSocket.BACK_1, RiggingCategory.DEPTH_CHARGE, stacked);

        assertEquals(1, mount.stack().getCount(), "挂点展示副本不应携带真实数量");
        assertEquals(16, stacked.getCount(), "原物品栈不能被展示副本改动");
    }

    private static void assertLoadoutMatches(RiggingLoadout expected, RiggingLoadout actual) {
        assertEquals(expected.hasAircraft(), actual.hasAircraft());
        assertEquals(expected.hasReturningAircraft(), actual.hasReturningAircraft());
        assertEquals(expected.hullProfile(), actual.hullProfile());
        assertEquals(expected.selectedSlot(), actual.selectedSlot());
        assertEquals(expected.mounts().size(), actual.mounts().size());
        for (int i = 0; i < expected.mounts().size(); i++) {
            RiggingMount expectedMount = expected.mounts().get(i);
            RiggingMount actualMount = actual.mounts().get(i);
            assertEquals(expectedMount.socket(), actualMount.socket());
            assertEquals(expectedMount.category(), actualMount.category());
            assertEquals(expectedMount.sourceSlot(), actualMount.sourceSlot());
            assertEquals(1, actualMount.stack().getCount());
            assertTrue(ItemStack.matches(expectedMount.stack(), actualMount.stack()),
                    "物品栈应逐项一致: " + expectedMount.stack() + " vs " + actualMount.stack());
        }
    }

    private static RegistryFriendlyByteBuf newBuffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(),
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }
}
