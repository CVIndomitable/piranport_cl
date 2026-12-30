# 皮兰港（Piran Port）许可范围与第三方声明

皮兰港是《战舰少女R》的非官方 Minecraft 同人模组。本声明区分项目代码、游戏资源和第三方内容。请使用对应提交或发行包所附的许可文件。

## 本项目代码：MIT

[MIT 许可证](LICENSE)适用于本项目有权授权的程序代码及配套技术说明，包括：

- `src/main/java/com/piranport/` 的本体、接口和兼容代码，以及 `src/test/java/com/piranport/` 的测试，包括 [PR #1](https://github.com/CVIndomitable/piranport_cl/pull/1) 中的程序贡献；
- 项目自行编写的构建逻辑、工具脚本和 `src/main/resources/data/` 下自编的配方、标签、战利品表及其他规则配置。

可修改、移植、商用或闭源发行上述代码，无须公开修改或提交给上游。请在软件的副本或实质性部分中保留版权及 MIT 许可声明，发行二进制版本时也请附上完整的 MIT 文本。第三方独立附属可自行选择许可证。

图像、模型、动画、音频、建筑结构、剧情及台词等不因嵌入代码、数据文件或同一个 JAR 而适用 MIT。请另见[资源许可](LICENSE-ASSETS.md)。

## 原作及第三方内容

- 《战舰少女R》的角色美术、立绘、台词、音乐等受保护内容，以及 Minecraft 的程序和资源，权利分别归相应权利人。项目不代为授权，也不代表原作官方。仓库根目录下的 `net/minecraft/` 与 `assets/minecraft/` 不属于本项目 MIT 或 CC BY 授权范围。
- Gradle Wrapper 及其启动脚本保留上游声明，见 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)。
- 构建配置通过 Jar-in-Jar 引入 [Ponder](https://github.com/Creators-of-Create/Ponder) 与 [GeckoLib](https://github.com/bernie-g/geckolib)。它们不适用本项目的 MIT 许可。分发时请保留嵌套包的许可和版权声明，并遵守对应版本的上游条款。
- NeoForge、JEI、Touhou Little Maid 等依赖与兼容对象各自保留原许可。本项目对接它们的代码与它们自身的代码是两回事。

本声明不限制法律本已允许的使用。使用本项目名称说明来源并不表示项目方或原权利人为修改版背书。
