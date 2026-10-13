# WOK步战附属-指挥官支援 · 技能清单（增量维护）

> **这份文件是「我们做过哪些支援」的唯一清单。每做一个新支援技能，就在下面加一行 + 补一节，并且同步 `README.md`、根 `CHANGELOG.md`、`docs/VERSIONING.md` 和测试端。**
> 维护规则见文末「增量规则」。
>
> - 数值来源：模块源码（`src/main/` 中的 `SupportDefinition` 与各 provider/profile 常量）为**准**；《步战模式公示表》只提供设计口径。
> - 最后核对：2026-10-11，对照模块 `0.1.0-beta.4`（分支 `claude/指挥官新技能`）。
> - 状态口径：**已实现** = 代码、语言键、测试都在；**已游戏内验收** 单独标注，没标的都还没在客户端里验过。

## 一、总览

模块 `wok_commander_support` 当前注册 **8 个支援技能**。所有 ID 的命名空间都是 `wok_commander_support`，每个技能只有一个**全局冷却**（编制只决定能不能用，不能改冷却、不加点数或次数）。

| # | 短名（按钮） | 技能 ID | 冷却 | 地图表现 | 依赖 | 可用编制（默认白名单） | 状态 |
|---|---|---|---|---|---|---|---|
| 1 | 卫星侦察 | `recon_satellite` | 10 分钟 | 情报 `INTELLIGENCE` | 无 | 两阵营 `default`、`caesar_234_mechanized`、`millennium_seminar_cavalry_corps`、`millennium_seminar_mobile` | 已实现·未验收 |
| 2 | 无人机侦察 | `recon_drone` | 5 分钟 | 情报 `INTELLIGENCE` | 无（声音需卓越前线） | `millennium_seminar_cavalry_corps`、`millennium_seminar_mobile` | 已实现·未验收 |
| 3 | F-15EX JDAM空袭 | `millennium_f15ex_jdam_1000lb` | 10 分钟 | 攻击 `OFFENSIVE` | CBC（卓越前线可选） | 仅 `millennium_seminar_mobile` | 已实现·未验收 |
| 4 | F-16C 宝石路空袭 | `f16c_gbu12_paveway_500lb` | 10 分钟 | 攻击 `OFFENSIVE` | CBC、卓越前线 | 全部默认编制 | 已实现·未验收 |
| 5 | 三连发炮击 | `howitzer_3round_barrage` | 3 分钟 | 攻击 `OFFENSIVE` | 卓越前线 | 无（公示表编制未建） | 已实现·未验收 |
| 6 | 105快速三连发 | `howitzer_105mm_rapid_3round_barrage` | 2 分钟 | 攻击 `OFFENSIVE` | 卓越前线 | 无（公示表编制未建） | 已实现·未验收 |
| 7 | 105五连发 | `howitzer_105mm_5round_barrage` | 5 分钟 | 攻击 `OFFENSIVE` | 卓越前线 | 无（公示表编制未建） | 已实现·未验收 |
| 8 | 集束炸弹 | `cluster_bomb_strike` | 8 分钟 | 攻击 `OFFENSIVE` | 卓越前线 | 无（公示表编制未建） | 已实现·未验收 |

「未验收」= 构建、JUnit、独立安装检查都过了，但**真实客户端里的游戏内验收还没做**。不得把单测结果说成已经验收。

## 二、逐个技能

### 1. 侦察卫星 `recon_satellite` · 卫星侦察

| 项 | 值 |
|---|---|
| 显示名 | 侦察卫星 |
| 按钮短名 | 卫星侦察 |
| 目标模式 | 点目标 |
| 冷却 | 12000 tick（10 分钟） |
| 在途 | 0（受理后立即扫描） |
| 任务 | 6 步 × 100 tick；第 0 步立刻扫一次，此后每 5 秒一次，共覆盖 30 秒 |
| 扫描半径 | 150 格 |
| 区块要求 | `requiresLoadedFootprint = false`（不加载区块，只读已加载实体） |

- 扫描同维度、半径内**已部署且存活**的敌方玩家（乘载具时只显示载具接触点）与带 WOK 编制 ownership 的敌方载具。
- 结果只进己方战术地图，红点不可手动选择/删除；不占手工标记额度、不写世界存档。
- 情报属于阵营：指挥官阵亡、进等待区、换维度都不影响刷新；指挥官离开受理阵营时跳过该次扫描，由核心取消任务。
- 代码：`recon/ReconSatelliteProvider.java`、`recon/ReconSatelliteScanner.java`、`WokCommanderSupportMod.reconSatelliteDefinition()`

### 2. 无人机侦察 `recon_drone` · 无人机侦察

| 项 | 值 |
|---|---|
| 显示名 | 无人机侦察 |
| 按钮短名 | 无人机侦察 |
| 目标模式 | 点目标 |
| 冷却 | 6000 tick（5 分钟） |
| 在途 | 0（受理后立即起飞） |
| 任务 | 60 步 × 40 tick（约 2 分钟）；第 0、5、10…55 步扫描，共 12 次 |
| 扫描半径 / 红点租期 | 96 格 / 240 tick（12 秒） |
| 盘旋 | 圆心为目标点、半径 24 格，速度约 0.6 格/tick，压坡度 22° |
| 飞行高度 | `max(目标地表 + 64, 盘旋圈 16 采样点最高地表 + 40)`，不超过建筑上限 − 16 |
| 血量 | 200 |
| 区块要求 | 扫描区 `requiresLoadedFootprint = false`；**起飞前**要求盘旋区（最多 5×5 区块）已加载完成且处于实体 tick |

- 是看得见、打得下来的实体：只有爆炸类伤害（`#minecraft:is_explosion`）与卓越前线弹体直击 `superbwarfare:projectile_hit` 扣血，同阵营伤害忽略；击落后抛物线坠毁冒烟，最多 100 tick。
- 实体 `noSave`，永不写区块存档；另有服务端兜底巡检 `ReconDroneWatchdog`（到期或连续 20 tick 没被 tick 就移除）。
- 数据包 tag `data/vvp/tags/entity_types/pantsir_air_target.json` 让 vvp 铠甲把它当空中目标；无人机自己不出现在任何一方的战术地图上。
- 代码：`drone/ReconDroneProvider.java`、`drone/ReconDroneEntity.java`、`drone/ReconDroneWatchdog.java`、`client/ReconDroneModel.java`

### 3. 千禧年 F-15EX 杰达姆 1000磅空袭 `millennium_f15ex_jdam_1000lb` · F-15EX JDAM空袭

| 项 | 值 |
|---|---|
| 目标模式 | 点目标 |
| 冷却 / 在途 | 12000 tick（10 分钟）/ 200 tick（10 秒） |
| 任务 | 4 步 × 20 tick；第 0 步释放 |
| 定义半径 | 32 格 |
| 弹体 | 真实 CBC `createbigcannons:he_shell`，目标正上方 200 格生成 |
| 飞行 | 20 tick（1 秒）垂直急坠后精确收束到地表静止，播放触地声，再 40 tick（2 秒）延迟引信 |
| 爆炸 | 优先卓越前线 `CustomExplosion`：1000 伤害 / 32 格 / `GIANT` 粒子；缺失时回退同一枚 CBC HE 的倒计时归零 |
| 可选 MOD | CBC `5.11.4` ~ `6.0.0` 之前；卓越前线 `0.8.9+`（可缺） |

- 专属技能：默认只给学院军 `millennium_seminar_mobile`（千禧年研讨会机动部队）。
- 代码：`airstrike/MillenniumJdamProvider.java`、`airstrike/SuperbWarfareExplosionAdapter.java`、`airstrike/JdamFlightPlan.java`

### 4. F-16C GBU-12 宝石路 II 500磅精准空袭 `f16c_gbu12_paveway_500lb` · F-16C 宝石路空袭

| 项 | 值 |
|---|---|
| 目标模式 | 点目标 |
| 冷却 / 在途 | 12000 tick（10 分钟）/ 200 tick（10 秒） |
| 任务 | 61 步 × 1 tick；飞行 60 tick（3 秒），逐 tick 修正 |
| 照射许可区 R64 | 只有落在许可圈内的照射点有效，释放与每次修正都按它判定 |
| 危险区 R80 | = 64 + 爆炸半径 16，定义半径与服务端区块校验、地图红圈都用它 |
| 弹体 | 真实 CBC `createbigcannons:he_shell`，四个对角候选释放点（光斑 ±96, +120, ±96）取第一个区块已加载的 |
| 爆炸 | 卓越前线 `CustomExplosion`：500 伤害 / 16 格 / `LARGE` 粒子 |
| 可选 MOD | CBC、卓越前线（F-16C 必须两者都在，否则显示不可用） |

- 需要同阵营在线玩家在主手**持续使用**卓越前线 `superbwarfare:artillery_indicator`；多名友军同时照射时锁定落点最接近许可区中心的一名。
- 制导员松开、换物品、离线、死亡、换维度、改阵营或把照射点移出许可区 → 制导**永久断开**，航弹按最后一次合法修正飞完，不自动换人。
- 许可区内没有有效照射时不生成航弹、直接返还冷却并聊天告知；四个释放点区块都未加载时同样不释放并返还。
- 地图在红色危险区内另画琥珀色虚线内圈「照射许可 R64m」。
- 代码：`airstrike/F16PavewayProvider.java`、`airstrike/ArtilleryIndicatorDesignation.java`、`airstrike/PavewayGuidancePlan.java`

### 5. 三连发榴弹炮击 `howitzer_3round_barrage` · 三连发炮击

| 项 | 值 |
|---|---|
| 口径档 | 155 级（炮声相隔 6 tick、炮阵地偏移 180 格、呼啸音调 0.95） |
| 冷却 / 预备 | 3600 tick（3 分钟）/ 200 tick（10 秒） |
| 在途 / 步数 | 170 tick / 46 步 × 10 tick |
| 波次 | 5 波 × 3 发 = 15 发；波间隔 100 tick（5 秒） |
| 散布 | R_area 30、σ 7、scatterMax 18 → 落点距目标不超过 48 格 |
| 单发 | 伤害 250、爆炸半径 10、粒子 `LARGE` |
| 危险区（定义半径） | 58 格（30 + 18 + 10） |
| 炮声 | `howitzer_155_report`（包装 `superbwarfare:plz_05_veryfar`，音量 20） |

- 时间线（受理为 0 秒）：炮声在 0、5、10、15、20 秒各 3 声；落弹 10–11、15–16、20–21、25–26、30–31 秒；最后一发约 31 秒。
- 代码：`artillery/ArtilleryProfile.HOWITZER_3ROUND`、`artillery/ArtilleryBarrageProvider.java`

### 6. 快速三连发105毫米榴弹炮打击 `howitzer_105mm_rapid_3round_barrage` · 105快速三连发

| 项 | 值 |
|---|---|
| 口径档 | 105 级（炮声相隔 3 tick、炮阵地偏移 120 格、呼啸音调 1.15） |
| 冷却 / 预备 | 2400 tick（2 分钟）/ 60 tick（3 秒） |
| 在途 / 步数 | 30 tick / 18 步 × 10 tick |
| 波次 | 3 波 × 3 发 = 9 发；波间隔 60 tick（3 秒） |
| 散布 | R_area 10、σ 3.5、scatterMax 9 → 落点距目标不超过 19 格 |
| 单发 | 伤害 150、爆炸半径 7、粒子 `MEDIUM` |
| 危险区（定义半径） | 26 格（10 + 9 + 7） |
| 炮声 | `howitzer_105_report`（包装 `superbwarfare:mk_42_veryfar`，音量 14） |

- 时间线：炮声在 0、3、6 秒各 3 声；落弹 3–4、6–7、9–10 秒；最后一发约 10 秒。
- 代码：`artillery/ArtilleryProfile.RAPID_105`

### 7. 五连发105毫米榴弹炮打击 `howitzer_105mm_5round_barrage` · 105五连发

| 项 | 值 |
|---|---|
| 口径档 | 105 级（同第 6 条） |
| 冷却 / 预备 | 6000 tick（5 分钟）/ 120 tick（6 秒） |
| 在途 / 步数 | 90 tick / 32 步 × 10 tick |
| 波次 | 4 波 × 5 发 = 20 发；波间隔 80 tick（4 秒） |
| 散布 / 单发 | 与第 6 条相同（R_area 10、σ 3.5、scatterMax 9；150 / 7 / `MEDIUM`） |
| 危险区（定义半径） | 26 格 |
| 炮声 | `howitzer_105_report` |

- 时间线：炮声在 0、4、8、12 秒各 5 声；落弹 6–8、10–12、14–16、18–20 秒；最后一发约 20 秒。
- 代码：`artillery/ArtilleryProfile.FIVE_ROUND_105`


### 8. 集束炸弹攻击 `cluster_bomb_strike` · 集束炸弹

本轮试验版 `0.1.0-beta.6` 定位为大范围反步兵清场。以下均是游戏参数，最终平衡仍需玩家实战体验。

| 项目 | 当前实现 |
| --- | --- |
| 技能 ID | `wok_commander_support:cluster_bomb_strike`，不变 |
| 冷却 / 在途预警 | 8 分钟 / 10 秒，不变 |
| 主覆盖 / 危险边界 | 半径 60 / 67 格；后者是主覆盖 + 7 格破片范围 |
| 数量与时序 | 180 发，45 批 × 4；每 2 tick 一批，20 tick 下落；第一发至最后一发间隔 88 tick（4.4 秒） |
| 任务预算 | 57 步 × 2 tick，低于核心 64 步上限；下落由实体实际计时 |
| 落点 | 6 圈分区，受限随机偏移；内圈稍密、40–60 格环带固定分配 90 发；同一呼叫 ID 可复现 |
| 破片 | 近点上限 48；到 7 格线性降为 0；按目标身体中心计算距离、低/中/高三条射线检查方块碰撞遮挡 |
| 密集命中 | 同目标 5 tick 窗口合并，单窗口上限 72；仅此伤害类型使用 `bypasses_cooldown`，不直接清零目标无敌计时 |
| 护甲与部位 | 移除绕甲标签；进入现有爆炸护甲处理与部位血量七部位分摊路径；未重做护甲模块的爆炸部位算法 |
| 载具 | 破片排除 SBW 载具基类，封闭座位读取 `isEnclosed(Entity)`；开放座位仍会受伤；单发小爆炸 20 / 2 格，由载具自身规则继续减伤 |
| 地形 | 本轮暂时保留全部方块（SBW `keepBlock`），用于稳定测试墙体/屋顶保护；与 beta.5 的小范围破坏不同 |

地图外圈表示可能受伤的边界，内圈表示主覆盖，不保证圈内每一处必死。主覆盖内圈和正确标签需要核心 `0.5.0-beta.5`；旧兼容核心保留外圈，不因缺少新界面接口崩溃。

子弹药有实际可见的下落实体；没有额外的可见母机/撒布器模型。爆炸和呼啸复用卓越前线接口及注册声音，不打包第三方素材。爆炸不会再对步兵额外叠一遍 SBW 伤害。调用者归属随子弹药传递，取消任务移除空中的子弹药。未瞄准的 `/summon` 实体安全移除。

#### 集束炸弹的测试指令

```text
/wokcs test bomblet <位置> [fallTicks]
/wokcs test strike <位置> [speed] [waves] [fallTicks]
```

需要权限等级 2。坐标支持 `~ ~ ~` 和 `^ ^ ^`。`strike` 默认实际分批投放 180 发，不再一次生成全部；`waves` 指小批次数，范围 1–45；`speed` 0.05–20；`fallTicks` 1–400。`strike` 自动取各列地表，`bomblet` 使用指定爆点。测试指令最多同时排程 4 次，不扣正式支援冷却，也不替代战术地图的权限与冷却验收。

详细实现边界和测试记录见 [设计说明](docs/CLUSTER_BOMB_DESIGN.md) 与 [beta.6 验收记录](docs/CLUSTER_BOMB_BETA6_ACCEPTANCE.md)。

### 三种炮击共用的规则

- 不生成炮弹实体，每发在落点直接调用卓越前线 `CustomExplosion`（直接来源是移到落点但不加入世界的原版 marker，攻击者为呼叫的指挥官）；是否破坏方块跟随卓越前线服务端 `EXPLOSION_DESTROY`。
- 要求已安装卓越前线 `0.8.9+` 且 `CustomExplosion` 反射可用，**不需要 CBC**；缺失时显示不可用。
- 受理时（核心 `accepted` 回调）立刻响第 0 波第一声，其余炮声排进延迟炮声调度器（服务端 tick 驱动、按 callId 分组、不写存档，带租约兜底）。
- 落点：每波先在半径 R_area 圆内均匀取瞄准点，再加二维高斯偏移；随机种子由 callId、波序、发序派生的 SplitMix64 决定，**同一次呼叫可复现**。

## 三、公示表里有、但代码里还没做的支援

来源：《步战模式公示表》「阵营」表「支援力量」行（B13–I13、B29–H29）。

| 支援 | 公示表归属编制 | 公示表冷却 | 现状 |
|---|---|---|---|
| 快速部署 | 正义实现委员会 | 5 分钟 | **不属于指挥官支援**：公示表把它同时写在「队长技能」，应走队长技能线，不是本模块 |

公示表里点名过的支援技能，代码已经**全部做完**（集束炸弹攻击于 2026-10-11 完成，见第 8 节）。

**编制本身也还没建**（所以上表之外的支援虽然代码已实现，却没人能用）：格赫娜风纪委员、格赫娜万魔殿、圣三一茶话会、正义实现委员会、研讨会陆军部队、研讨会骑兵军团、凯撒两栖作战单元、第17装甲作战单元、第917快速反应单元。这些编制建好后，由管理员把 ID 加进对应编制的 `support.allowList`。

## 四、已知差异（照实记，别修文档修成假的）

1. **公示表 H 列与代码一致、G/I 列是旧名**：公示表 H13「研讨会机动部队」写的是 F15EX 杰达姆（= 代码现状，对得上）；G13「研讨会陆军部队」和 I13「研讨会骑兵军团」写的是「千禧年 F16C 500磅空袭」，而代码把 F-15EX JDAM 给了 `millennium_seminar_mobile`、F-16C 给全部默认编制。**这两个编制都还没建**，等建制时再按公示表定。
2. **测试端 `formations.json` 比核心旧**：测试端现有文件是核心 0.3.0-beta.6 之前生成的，只含 `recon_satellite` 与 `f16c_gbu12_paveway_500lb`（连 `recon_drone` 都没有）。老文件不会被自动改写，要用新技能得管理员加白名单，或删掉让它按新默认重新生成。
3. **风纪委员的「无人机侦察 5+2 分钟」没实现**：框架每个技能只有一个全局冷却，编制不能改冷却。以后要做，得像 F-15EX 那样注册一个 7 分钟冷却的变体 ID，或者扩展核心框架支持按编制修正冷却。
4. **卫星红点会闪**：卫星每批红点租期 5.5 秒、每 5 秒扫一次，而战局快照每 20 tick 才发一次；按任务相位，约一半的卫星呼叫里红点会在两批之间从客户端消失最多约 0.45 秒。**留待本模块或核心快照节奏解决，尚未修。**

## 五、增量规则（每加一个技能照做）

1. **本文件**：总览表加一行；下面加一节，写清 ID、显示名、按钮短名、目标模式、冷却、在途、步数与步长、半径、依赖、可用编制、状态。
2. **`README.md`**：技能一览表同步；有独立机制的补一节；「验证」节按新版本号加一段（构建、JUnit 项数、独立安装检查、未做项）。
3. **`docs/VERSIONING.md` 与根 `CHANGELOG.md`**：模块版本号升位；CHANGELOG 按「新增 / 修改 / 修复 / 兼容性 / 配置与存档影响 / 测试结果」六栏写全，**没有内容的栏写「无」，不得省略**。
4. **测试**：`CommanderSupportDefinitionContractTest`（定义数值与语言键）、必要时加专门的包级测试；中英语言键都要有。
5. **构建与检查**：先构建核心再构建本模块；`tools/verify_mod_independence.ps1` 必须 PASS；`tools/verify_versions.ps1` 限定本轮模块跑 PASS。
6. **部署**：只部署到 `D:\WOK步战测试\1.20.1-Forge_47.4.22\mods`（WOK步战附属专用测试目录），旧包改名 `.bak` 备份。
7. **状态**：没有真实客户端验收前，一律标「已实现·未验收」；验收通过后才改成「已验收」并写清验收范围。
