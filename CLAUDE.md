# CLAUDE.md — 皮兰港 (Piran Port) Minecraft Mod

基于战舰少女R世界观的 Minecraft 综合同人模组：玩家扮演舰娘，装备舰载武器，与深海敌人战斗。
自有代码 [MIT](LICENSE)，已核实的 AI 资源 CC BY 4.0，手绘物品贴图保留权利。新增或替换资源时按[资源许可](LICENSE-ASSETS.md)核对来源并同步[清单](ASSETS-CC-BY.txt)；第三方内容见[声明](NOTICE.md)。
Mod ID `piranportr`，包名 `com.piranport`；Java 21 / NeoForge 21.1.265 / MC 1.21.1 / ModDevGradle。

## 分支与文档
- dev = 当前唯一主体开发线；main 和其他版本线暂停。主体与附属统一策划、独立程序仓库。
- 版本号以 `gradle.properties` 为准。**测试版 `mod_version` 必须带 `-dev` 后缀**，打包前检查
- 文档统一在 `../docs/`（独立 git 仓库），本仓库不放 docs/：
  - `../docs/策划决策/`：一切策划决策的真源（见下节）
  - `../docs/皮兰港技术参考手册.md`：目录结构、API 坑、配置系统。其中**「子系统实现备忘」一节**记录火控可视化、装填、蓝图配方、火炮数值、副本、终端参数、鱼雷、轰炸机、索敌等的类位置与实现细节，**改这些系统前先查**
  - 路线图 `../docs/皮兰港 版本路线图.md`；更新日志 `../docs/版本记录/`；问题排查 `../docs/troubleshooting/`；原始策划案 `../文档/总策划案20260510.md`
- 踩坑经验库：`/Users/lianran/IndomitableCache/ai记忆/mc模组开发踩坑记录.md`
- GitHub: https://github.com/CVIndomitable/piranport_cl.git

## 策划决策优先级（最高优先级规则）
- 一切策划决策以 `../docs/策划决策/` 为准。已有对应决策时**不向用户提问，直接按决策执行**
- 其他文档（技术手册、总策划案、教程、代码注释、README 等）与之冲突时，一律以 `策划决策/` 为准

## 代码规范
- 命名：类 `PascalCase`、注册 ID `snake_case`、常量 `UPPER_SNAKE_CASE`、翻译 key `block.piranportr.cooking_pot`
- 注册一律走 `DeferredRegister`；物品数据用 `DataComponents`，不用旧版 NBT
- Client-only 代码放 `@EventBusSubscriber(value = Dist.CLIENT)`
- 同时维护 `zh_cn.json` 和 `en_us.json`
- 注册物品必须同时创建 `models/item/*.json`，不能只放贴图
- 注释全部用中文；复杂逻辑注释 WHY 而不只是 WHAT
- **1.21.1 配方格式**：`key` / `ingredients` / `ingredient` 必须写 `{item:...}` 对象，不接受裸字符串（1.21.2+ 才支持）
- **1.21.1 数据目录为单数**：`recipe/`、`loot_table/`、`advancement/`、`structure/`。写错时整目录静默不加载，不报错
- 新村民 POI 必须同时登记 `data/minecraft/tags/point_of_interest_type/acquirable_job_site.json`，否则无业村民不认领；不往原版职业塞模组商品

### 手感参数一律进调试终端（强约定）
- 需要策划调手感的数值，一律用 `config/TerminalConfigValue.number/integer/bool(group, target, property, base, min, max)`，注册在 `ModEquipmentConfig` / `ModProjectilesConfig` / `ModArtilleryConfig`。键自动生成为 `global.<target>.<property>`，读取用同一对象的 `.get()`。下沉时默认值 = 原写死值
- **不要为手感参数手写 `TerminalParameterCatalog.add(...)`**：它生成非 `global.` 键，而 `.get()` 只读 `global.` 键，结果是终端里能改但不生效的死参数。`add()` 仅用于读取侧也按同一非 global 键直读的条目（雷达/声呐、导弹发射器）
- property 命名避开终端单位启发式：恰为 `speed` / `initial_speed` / `movement_speed` 等会按「格/tick × 20」显示；为 `reload_time` / `fire_cooldown` / `salvo_interval` 或以 `_cooldown` 结尾会按「× 0.05」显示成秒。单位对不上就换名（如 `speed_initial`）

## 已记录的设计取舍
细节见技术手册「子系统实现备忘」。以下是当前实现及其原因的记录，不是禁止质疑的清单：审查或开发中发现其中有问题，照常上报，改不改由用户裁定。
- **装填到期结算必须保留**：R 键只启动读条，到期由服务端结算（火炮 `CannonReloading.tickCannonAutoReload`、舰载机 `AircraftFireStrategy.tickAircraftReload`）。自动*启动*关闭，自动*结算*不能删（`a48acb7f` 曾误删，2026-10-02 已恢复）
- **蓝图校验**：`WeaponWorkbenchRecipeRegistry.blueprintSatisfied` 中 `requiredBlueprint == null` 表示无需蓝图，不是不可合成。07 表炮不得有原版工作台配方（会绕过蓝图门槛）
- **负重**：鱼雷发射器走 `TorpedoLauncherItem#computeWeight`，07 表炮走 `ArtilleryItem.getFormulaWeight()`，不要往 `TransformationManager.getWeaponLoadMap` 加条目
- **鱼雷发射器不区分弹种**：610 毫米三、四、五联氧气版已并入同管数普通版，旧物品和蓝图不迁移。九三式一型、三型氧气鱼雷仍作为弹药保留，按口径装填，实战特性取自膛内弹药
- **鱼雷散布**：`CombatFireUtils.getSpreadAngles(n)` 返回长度必须等于管数（火控扇形也依赖它）
- **火控瞄准点 = 目标眼睛高度**，统一走 `CombatTargeting.aimPoint`（`getEyeY`）。例外保持原样：炮弹 VT 近炸取几何中心；鱼雷拦截点 y 取发射高度
- **鱼雷在水面之下贴水面潜航**，不是浮在水面上；捕获窗口外不强行把深雷拉回水面（`TorpedoEntity.solveSurfaceVy`）
- **线导鱼雷客户端权威**（覆写 `isControlledByLocalInstance` / `lerpMotion`）：目的是消除延迟回拉。2026-12-03 审查核实：客户端只上传方向向量，服务端校验（NaN、分量夹取、归一、频率限制）后自己跑一份权威副本判定命中，客户端无法借此改位置
- **水平轰炸机**保留前抛；投弹时机由 `LevelBombLead.releaseDistance` 按真实弹道反推，不要改回固定距离
- **自动索敌只打敌对目标**（`CombatTargeting.isHostileTarget`）。声呐仍标记所有水生生物：过滤只放在 `isHostileAswTarget`，别加回 `isAswTarget`。手动锁定不限制
- **副本伤害缩放**走 `DungeonDamageScaleHandler`；舰炮/鱼雷伤害来自射弹参数，改 `ATTACK_DAMAGE` 无效

## 已删除功能（勿照旧文档加回）
- Y 键战场高亮（`ac9ec5bb`）：模组高亮只剩火控红框 > 声呐黄框（原版发光最优先）
- 火控雷达 0 键准星吸附（`9003fc00`）：火控雷达只保留炮弹追踪
- `large_gun` 大型火炮：引用已改指 `british_triple_16inch_gun`；`large_gun_blueprint` 与 `medium_gun_blueprint` 已于 `2dad8c1f` 删除
- 副本入口传送门：书台即入口；传送门方块注册仅为兼容旧存档保留
- `AircraftReloadPayload` 长按读条：R 键统一走 `ManualReloadPayload`

## 舰装视觉实现
- `RiggingSocketTransforms` 统一舰体、支架与武器的呼吸位移；资产动画不再单独移动承载骨骼。呼吸参数在 `global.rigging_motion.*`。
- 鱼雷使用腰部细支架侧挂，底座朝腿、上表面朝外、管口朝前。有飞机时右炮架让位给翻折甲板，`RiggingLoadoutResolver` 只分配左侧炮位；GeckoLib 导入镜像 X，玩家右架对应 geo 的 `arm_left`。
- `AircraftLaunchVisualPayload` 关联来源槽位、旧快照和真实飞机 UUID；`AircraftLaunchVisualClientState` 在甲板上画滑跑飞机，离板后由 `AircraftRenderer` 过渡到真实实体位置和飞行尺寸。该过程不修改服务端运动、清槽或冷却。
- `global.aircraft_launch.deploy_ticks/roll_ticks/flight_ticks` 默认 6/8/16 tick。`RiggingDeckClientState` 统一甲板俯仰：待机 -45°、接机 0°、放飞 +15°；待机/放飞角度在 `global.rigging_deck.*`。
- `AircraftLandingVisualPayload` 在真实返航抵达且成功返还原快捷栏机位后触发，`AircraftLandingVisualClientState` 接续进场缩小、着舰滑行和空甲板复位，默认 16/8/6 tick（`global.aircraft_landing.*`）。每架飞机滑行完即消失；停放展示须等同维度没有返航机且降落动画全部结束后恢复。物品回收不延迟；硬清理、远距离超时回收、无显示机位不播放。
- 舰装快照的 `hasAircraft` 同时包括快捷栏飞机及 `AircraftIndex` 中所属玩家同维度存活的在飞飞机，末架放飞后继续保留空甲板；两种视角及远程玩家共用同步结果。
- 离线组合预览：`python3 ../ai美术工具/测试版/小工具/preview_rigging_assembly.py . build/offline-renders/rigging`；只读成品资产，不生成或覆盖模型。完整动态效果仍以客户端实际渲染为准。

## Build & Run
```bash
./gradlew runClient    # 运行客户端
./gradlew runData      # DataGen
./gradlew build        # → build/libs/piranportr-<mod_version>.jar
```
