# Imaginary Space Meteorite Excavation

虚数陨星采矿场，一个面向 Minecraft 1.7.10、目标整合包为 GTNH 2.9.0 正式稳定版的附属 Mod 工程。

| 配置项 | 值 |
| --- | --- |
| Project Name / Mod Name | Imaginary Space Meteorite Excavation |
| Root Project Name / Artifact Name | Imaginary-Space-Meteorite-Excavation |
| Mod ID | `imaginaryspacemeteoriteexcavation` |
| Group ID / Java Package | `com.kyou.imaginaryspacemeteoriteexcavation` |
| Mod 主类 | `ImaginarySpaceMeteoriteExcavation` |
| 资源命名空间 | `assets/imaginaryspacemeteoriteexcavation/` |

Java 源码位于 `src/main/java/com/kyou/imaginaryspacemeteoriteexcavation/`；Mod 元数据位于 `src/main/resources/mcmod.info`。

在项目根目录执行构建：

```powershell
.\gradlew.bat build
```

构建产物输出到 `build/libs/`，基础名称为 `Imaginary-Space-Meteorite-Excavation`，版本沿用现有构建版本机制。

阶段 2 至 7 已完成控制器接线、开工扣费、原生耗能、完工输出、暂停和正常持久化；后续 ME 适配、[规划优化/WAILA](docs/OPTIMIZATION_WAILA.md)、[空间塔公式调整](docs/TOWER_RADIUS_RULE.md)、[现代 Java 构建](docs/MODERN_JAVA_BUILD.md)及[原生 debug 仓体兼容](docs/DEBUG_HATCH_COMPATIBILITY.md)也已完成。完整构建通过，100 项测试在 Java 8/17/21/25 通过。过滤书右键单本编辑，复制出的两本需先拆分。

2026-11-06 [过滤书 GUI 修复](docs/FILTER_BOOK_GUI_FIX.md)：修复右键后仪式和产物消失、重置无效的问题，保留原书配置。该次修复包为 `0.1.0-beta1-fix1`，完整构建和 101 项测试通过；跨 JVM 和成品结果见报告。用户已开始游戏验收，F-01 修复后待复测，其余项目未验证。

随后按用户要求[调整结构与合成输入](docs/ORE_DRILL2_STRUCTURE_RECIPE.md)：对标采矿场 II（整包 IV 制作），使用钛框架、稳定钛机械方块及 1 个采矿场 II 控制器。3×7×3 布局、其余合成材料和机器生产规则保持。旧结构需要将锇铱框架和采矿用锇铱外壳换成新材料；最新包为 `0.1.0-beta1-fix2`，完整构建和既有 101 项测试通过，四 JVM 发布 JAR 类加载通过，详见本轮报告。

全部待人工测试集中在[人工游戏测试总清单](docs/MANUAL_GAME_TESTS.md)，阶段 2 至 7 的开发实现及开发端验证完成后由用户统一导入游戏执行；不作为各开发阶段继续工作的前置条件。

机器生产入口已接通。开工按整批扣输入、LP 和过滤前钻井液一次，完工按快照交付。暂停保留进度，正常保存、卸载和控制器掉落保留本机状态，跳电丢弃未完成产物且不退款。

### 输入仓体

| 用途 | 支持的 GTNH 2.9.0 输入 |
| --- | --- |
| 陨星焦点 | 普通、Debug、压缩、量子、共享、超级输入总线，以及存储输入总线（ME）和进阶存储输入总线（ME） |
| 钻井液 | 普通单液、Debug、巨型、四重、巨型四重输入仓，以及存储输入仓（ME）和进阶存储输入仓（ME） |

ME 总线可在任意存储槽配置焦点，手动格也可供料。电路槽不参与配方。同一 ME 网络重复配置同一物品或流体时只计一次，独立网络和本地库存可以合用。多液仓的任意槽都可供给钻井液。开工前会复核 ME 库存和提取所需的网络电量，实际提取由 GT5U 在同一 Tick 结束配方检查时执行。若网络在最后提交期间失效，原生停机会中止该批，已扣资源不会自动退还。

样板输入、双输入和其他未经核实的专用仓体仍不支持。实现依据及开发验证范围见[输入仓体兼容报告](docs/STORAGE_INPUT_COMPATIBILITY.md)。

[原生 debug 仓体兼容](docs/DEBUG_HATCH_COMPATIBILITY.md)：debug 输入按配置提供可重复使用的虚拟物品，样板不消耗，LP/钻井液仍按整批计费；debug 能源仓使用原生配置电流并实际抽能，计入普通能源仓且不与多安仓混装；debug 维护仓复用原生自动维修。

[Debug 流体输入仓补充](docs/DEBUG_FLUID_INPUT_COMPATIBILITY.md)：全部 16 个配置槽参与供液，每个槽提供 int 上限的虚拟流体，样板不消耗。钻井液成本仍按过滤前整批整数产物计算；按仓体顺序分配，普通仓承担的部分正常扣除，LP 和其他条件仍生效。

真实成型、GUI、完整 Forge 批处理生命周期、Soul Network、ME 网络、存档与 TPS/MSPT 尚未游戏验收。发布 JAR 已通过四种 JVM 的直接类加载及 Mod 注解检查，这不代替完整 Forge/整包启动；实际实例依赖仍在 A-01 核对。

开发使用 JDK 25 和 GTNHGradle 2.0.33 的官方 JVM Downgrader，支持标准非预览 Java 25 语法及经过降级验证的新 API。发布根目录为 Java 8 字节码，MR 配置为 17/21/25，所需 API 私有封装；现代游戏优先 GTNH 2.9.0 Java 17–26 包上的 Java 25。默认 `runClient`/`runServer` 仍使用 Java 8，现代任务为 `runClient25`/`runServer25`（插件可能下载 JetBrains 25）。RFG 的 Minecraft/启动器编译保留 Java 8。细节、运行版本与验证边界见[构建报告](docs/MODERN_JAVA_BUILD.md)。

输出会保留普通堵塞后的余量。ME 按原生缓存/检查模式接收：未检查模式有正余量时可接管超出默认 1600 门槛的整批，满后阻挡后续预检；接管到总线缓存不等于送达磁盘。pending 每 Tick 至多交付一次、64 种，不设搬运件数预算；保留 2^40 总容量及必要的 int 接口分片。总线内 void/overflow 配置拒绝作为安全接收端；正常存档无效或提交结果不确定时保留记录并封锁自动发货。详见[ME 输出调整](docs/ME_OUTPUT_IMPLEMENTATION.md)。

开工仅复用纯计算与不可变身份序列化，不缓存库存容量，扣费前仍实时复核。WAILA 显示结构/运行状态、进度与 EU/t、半径与塔需求、当前批次和有限产物预览、pending 与故障；空闲不显示上批产物。真实 HUD 布局、ME 网络和游戏性能仍待用户验收。

空间塔门槛为 `(2r+1) <= n/3-1`，等价于 `n >= 6(r+1)`；半径 1/32 分别需要 12/198 个塔。GUI 支持半径与 WAILA 需求已同步，实际配方仍限已审核的标准半径。

书配方不支持目标 MUI2 的示例 InventoryCraftingWrapper 合成容器。复制余量未增加持久化暂存，外部取消满包掉落可能损失余量，详见阶段 5 报告的兼容边界。

开发目标采用理想环境标准配方、无试剂、直接方块物品输出、整批累计期望后向下取整、最终物品过滤和过滤前钻井液计费。使用原生 128 Tick 批处理及普通/ME 输出，不自研 Long 输出。

当前规则见[技术设计](docs/STAGE1_FINAL_DESIGN.md)，阶段安排见[开发计划](docs/DEVELOPMENT_PLAN.md)，决定依据见[技术决策](docs/TECHNICAL_DECISIONS.md)。旧调查方案作为来源证据保留，实施以最新反馈和 AGENTS.md 为准。
