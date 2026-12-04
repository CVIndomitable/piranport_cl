package com.piranport.network;

import com.piranport.PiranPort;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = PiranPort.MOD_ID)
public class ModPackets {
    public static final String PROTOCOL_VERSION = "5";

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(com.piranport.dungeon.network.FollowerOfferPayload.TYPE,
                com.piranport.dungeon.network.FollowerOfferPayload.STREAM_CODEC,
                com.piranport.dungeon.network.FollowerOfferPayload::handle);
        registrar.playToServer(com.piranport.dungeon.network.ChooseFollowerPayload.TYPE,
                com.piranport.dungeon.network.ChooseFollowerPayload.STREAM_CODEC,
                com.piranport.dungeon.network.ChooseFollowerPayload::handle);
        registrar.playToClient(HarpPerformancePayload.TYPE, HarpPerformancePayload.STREAM_CODEC, HarpPerformancePayload::handle);
        registrar.playToClient(AircraftLaunchVisualPayload.TYPE, AircraftLaunchVisualPayload.STREAM_CODEC,
                AircraftLaunchVisualPayload::handle);
        registrar.playToClient(AircraftLandingVisualPayload.TYPE, AircraftLandingVisualPayload.STREAM_CODEC,
                AircraftLandingVisualPayload::handle);
        // Phase 20: fire control
        registrar.playToServer(
                FireControlPayload.TYPE,
                FireControlPayload.STREAM_CODEC,
                FireControlPayload::handle
        );
        registrar.playToClient(
                FireControlSyncPayload.TYPE,
                FireControlSyncPayload.STREAM_CODEC,
                FireControlSyncPayload::handle
        );
        // Phase 32: recon aircraft
        registrar.playToServer(
                ReconControlPayload.TYPE,
                ReconControlPayload.STREAM_CODEC,
                ReconControlPayload::handle
        );
        registrar.playToServer(
                ReconExitPayload.TYPE,
                ReconExitPayload.STREAM_CODEC,
                ReconExitPayload::handle
        );
        registrar.playToClient(
                ReconStatePayload.TYPE,
                ReconStatePayload.STREAM_CODEC,
                ReconStatePayload::handle
        );
        // Phase 36: ship config
        registrar.playToServer(
                AutoLaunchTogglePayload.TYPE,
                AutoLaunchTogglePayload.STREAM_CODEC,
                AutoLaunchTogglePayload::handle
        );
        registrar.playToClient(
                AASilenceSyncPayload.TYPE,
                AASilenceSyncPayload.STREAM_CODEC,
                AASilenceSyncPayload::handle
        );
        // H 键自动模式总开关
        registrar.playToServer(
                ToggleAutoModePayload.TYPE,
                ToggleAutoModePayload.STREAM_CODEC,
                ToggleAutoModePayload::handle
        );
        // Debug system
        registrar.playToServer(
                DebugTogglePayload.TYPE,
                DebugTogglePayload.STREAM_CODEC,
                DebugTogglePayload::handle
        );
        // S2C: 服务端确认调试开关结果
        registrar.playToClient(
                DebugToggleAckPayload.TYPE,
                DebugToggleAckPayload.STREAM_CODEC,
                DebugToggleAckPayload::handle
        );
        // S2C: 飞机定义同步（客户端资源管理器看不到 data/，由服务端下发）
        registrar.playToClient(
                AircraftDefinitionSyncPayload.TYPE,
                AircraftDefinitionSyncPayload.STREAM_CODEC,
                AircraftDefinitionSyncPayload::handle
        );
        registrar.playToServer(
                SnapshotRequestPayload.TYPE,
                SnapshotRequestPayload.STREAM_CODEC,
                SnapshotRequestPayload::handle
        );
        registrar.playToServer(
                HitDisplayTogglePayload.TYPE,
                HitDisplayTogglePayload.STREAM_CODEC,
                HitDisplayTogglePayload::handle
        );
        registrar.playToClient(
                HitDisplayAckPayload.TYPE,
                HitDisplayAckPayload.STREAM_CODEC,
                HitDisplayAckPayload::handle
        );

        // Empty-hand recall all aircraft
        registrar.playToServer(
                RecallAllAircraftPayload.TYPE,
                RecallAllAircraftPayload.STREAM_CODEC,
                RecallAllAircraftPayload::handle
        );

        // Manual reload (R key) — 火炮/舰载机/鱼雷/导弹统一走这一个意图包，读条在服务端
        registrar.playToServer(
                ManualReloadPayload.TYPE,
                ManualReloadPayload.STREAM_CODEC,
                ManualReloadPayload::handle
        );

        // Phase 4: ammo type switching (Tab key)
        registrar.playToServer(
                SwitchAmmoPayload.TYPE,
                SwitchAmmoPayload.STREAM_CODEC,
                SwitchAmmoPayload::handle
        );

        // 创造模式弹药库 GUI：勾选/全选/清空
        registrar.playToServer(
                CreativeAmmoCachePayload.TYPE,
                CreativeAmmoCachePayload.STREAM_CODEC,
                CreativeAmmoCachePayload::handle
        );

        // Wire-guided torpedo guidance (view-control mode)
        registrar.playToServer(
                TorpedoGuidanceInputPayload.TYPE,
                TorpedoGuidanceInputPayload.STREAM_CODEC,
                TorpedoGuidanceInputPayload::handle
        );
        registrar.playToServer(
                TorpedoGuidanceExitPayload.TYPE,
                TorpedoGuidanceExitPayload.STREAM_CODEC,
                TorpedoGuidanceExitPayload::handle
        );
        registrar.playToClient(
                TorpedoGuidanceStatePayload.TYPE,
                TorpedoGuidanceStatePayload.STREAM_CODEC,
                TorpedoGuidanceStatePayload::handle
        );

        // ===== ASW Sonar =====
        registrar.playToClient(
                AswSonarSyncPayload.TYPE,
                AswSonarSyncPayload.STREAM_CODEC,
                AswSonarSyncPayload::handle
        );

        // ===== Skin System =====
        registrar.playToClient(
                SkinSyncPayload.TYPE,
                SkinSyncPayload.STREAM_CODEC,
                SkinSyncPayload::handle
        );
        registrar.playToServer(
                SkinRevertPayload.TYPE,
                SkinRevertPayload.STREAM_CODEC,
                SkinRevertPayload::handle
        );

        // ===== Entity Core System =====
        registrar.playToClient(
                EntityCoreSyncPayload.TYPE,
                EntityCoreSyncPayload.STREAM_CODEC,
                EntityCoreSyncPayload::handle
        );
        registrar.playToServer(
                EntityCoreRevertPayload.TYPE,
                EntityCoreRevertPayload.STREAM_CODEC,
                EntityCoreRevertPayload::handle
        );

        // ===== Ammo Workbench =====
        registrar.playToServer(
                AmmoWorkbenchCraftPayload.TYPE,
                AmmoWorkbenchCraftPayload.STREAM_CODEC,
                AmmoWorkbenchCraftPayload::handle
        );
        registrar.playToServer(
                AmmoWorkbenchCancelPayload.TYPE,
                AmmoWorkbenchCancelPayload.STREAM_CODEC,
                AmmoWorkbenchCancelPayload::handle
        );

        // ===== Dungeon System =====（整合版副本系统总体设计 2026-09-07：副本/10 联机大厅已作废）
        // C2S
        registrar.playToServer(
                com.piranport.dungeon.network.SelectNodePayload.TYPE,
                com.piranport.dungeon.network.SelectNodePayload.STREAM_CODEC,
                com.piranport.dungeon.network.SelectNodePayload::handle
        );
        registrar.playToServer(
                com.piranport.dungeon.network.TownScrollUsePayload.TYPE,
                com.piranport.dungeon.network.TownScrollUsePayload.STREAM_CODEC,
                com.piranport.dungeon.network.TownScrollUsePayload::handle
        );
        // 整合版 §3.1：讲台入口"继续/从头开始"对话框（P1-B）
        registrar.playToServer(
                com.piranport.dungeon.network.ContinueFromCheckpointPayload.TYPE,
                com.piranport.dungeon.network.ContinueFromCheckpointPayload.STREAM_CODEC,
                com.piranport.dungeon.network.ContinueFromCheckpointPayload::handle
        );
        registrar.playToServer(
                com.piranport.dungeon.network.RestartFromBeginningPayload.TYPE,
                com.piranport.dungeon.network.RestartFromBeginningPayload.STREAM_CODEC,
                com.piranport.dungeon.network.RestartFromBeginningPayload::handle
        );
        // S2C
        registrar.playToClient(
                com.piranport.dungeon.network.OpenContinueScreenPayload.TYPE,
                com.piranport.dungeon.network.OpenContinueScreenPayload.STREAM_CODEC,
                com.piranport.dungeon.network.OpenContinueScreenPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.CheckpointReachedPayload.TYPE,
                com.piranport.dungeon.network.CheckpointReachedPayload.STREAM_CODEC,
                com.piranport.dungeon.network.CheckpointReachedPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.DungeonStatePayload.TYPE,
                com.piranport.dungeon.network.DungeonStatePayload.STREAM_CODEC,
                com.piranport.dungeon.network.DungeonStatePayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.NodeEnteredPayload.TYPE,
                com.piranport.dungeon.network.NodeEnteredPayload.STREAM_CODEC,
                com.piranport.dungeon.network.NodeEnteredPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.DungeonResultPayload.TYPE,
                com.piranport.dungeon.network.DungeonResultPayload.STREAM_CODEC,
                com.piranport.dungeon.network.DungeonResultPayload::handle
        );
        // 《副本/19》2026-10-22：节点通关右上角进度式横幅（取代结算页弹窗）
        registrar.playToClient(
                com.piranport.dungeon.network.NodeClearedToastPayload.TYPE,
                com.piranport.dungeon.network.NodeClearedToastPayload.STREAM_CODEC,
                com.piranport.dungeon.network.NodeClearedToastPayload::handle
        );
        // 《副本/26》2026-10-22：出口一片式门面的"先演出、后传送"开关
        registrar.playToClient(
                com.piranport.dungeon.network.PortalTransitPayload.TYPE,
                com.piranport.dungeon.network.PortalTransitPayload.STREAM_CODEC,
                com.piranport.dungeon.network.PortalTransitPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.DungeonBossOverlayPayload.TYPE,
                com.piranport.dungeon.network.DungeonBossOverlayPayload.STREAM_CODEC,
                com.piranport.dungeon.network.DungeonBossOverlayPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.CaptureProgressPayload.TYPE,
                com.piranport.dungeon.network.CaptureProgressPayload.STREAM_CODEC,
                com.piranport.dungeon.network.CaptureProgressPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.BranchDoorsPayload.TYPE,
                com.piranport.dungeon.network.BranchDoorsPayload.STREAM_CODEC,
                com.piranport.dungeon.network.BranchDoorsPayload::handle
        );
        registrar.playToClient(
                com.piranport.dungeon.network.DungeonRegistrySyncPayload.TYPE,
                com.piranport.dungeon.network.DungeonRegistrySyncPayload.STREAM_CODEC,
                com.piranport.dungeon.network.DungeonRegistrySyncPayload::handle
        );

        // ===== Phase 5: Fire Control System (Scope) =====
        registrar.playToServer(
                ScopeEnterPayload.TYPE,
                ScopeEnterPayload.STREAM_CODEC,
                ScopeEnterPayload::handle
        );
        registrar.playToServer(
                ScopeFirePayload.TYPE,
                ScopeFirePayload.STREAM_CODEC,
                ScopeFirePayload::handle
        );
        registrar.playToServer(
                CannonHoldFirePayload.TYPE,
                CannonHoldFirePayload.STREAM_CODEC,
                CannonHoldFirePayload::handle
        );

        // ===== Phase 10: Screen Shake =====
        registrar.playToClient(
                ShakeEffectPayload.TYPE,
                ShakeEffectPayload.STREAM_CODEC,
                ShakeEffectPayload::handle
        );
        registrar.playToClient(
                AircraftLaunchPosePayload.TYPE,
                AircraftLaunchPosePayload.STREAM_CODEC,
                AircraftLaunchPosePayload::handle
        );
        // 弹道解算统计（服务端→客户端）
        registrar.playToClient(
                SolverStatsPayload.TYPE,
                SolverStatsPayload.STREAM_CODEC,
                SolverStatsPayload::handle
        );
        registrar.playToClient(
                CannonImpactEffectPayload.TYPE,
                CannonImpactEffectPayload.STREAM_CODEC,
                CannonImpactEffectPayload::handle
        );

        // ===== Debug Terminal =====
        registrar.playToServer(
                UpdateTerminalParameterPayload.TYPE,
                UpdateTerminalParameterPayload.STREAM_CODEC,
                UpdateTerminalParameterPayload::handle
        );
        registrar.playToServer(
                SaveTerminalParametersPayload.TYPE,
                SaveTerminalParametersPayload.STREAM_CODEC,
                SaveTerminalParametersPayload::handle
        );
        registrar.playToServer(
                TerminalParameterActionPayload.TYPE,
                TerminalParameterActionPayload.STREAM_CODEC,
                TerminalParameterActionPayload::handle
        );
        registrar.playToClient(
                SyncTerminalParametersPayload.TYPE,
                SyncTerminalParametersPayload.STREAM_CODEC,
                SyncTerminalParametersPayload::handle
        );
    }
}
