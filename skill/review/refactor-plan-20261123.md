---
name: 设置域分层根治 · data.settings 单入口（P0–P3 已实施，P4/P5 待排期）
status: P0、P0.5、P1 已实施（2026-11-23，记录见 §11 / §12 / §13）；P2-1…P2-6 已实施（§14 / §15 / §16 / §17 / §18 / §19）；P3 已实施（§20），S1/S2 基线归零；P4 的字幕键归位已实施（2026-11-24，§21），桌面本地键按方案不并入移动域；P5 已实施（2026-11-24，§22），公共 `reload()` 删除、`udf_gate` r3 扩口径
source: 2026-11-23 设置域分层现状分析与根治方案
---

# 结论摘要

- **现状不是"完全没有分层"，而是"设置域没有数据层"**：门禁口径内 0 违规，但设置值由 10 个全局单例持有，
  其中 8 个物理上位于 `shared/ui` 模块，共 **131 处直接 `KV.*`**；设置页 Composable 直接读写这些单例 **55 处**。
- **可观测的症状是"手工 reload 补偿"**：`UiSettingsState.reload()`（2 处）、`LiveSettingsState.reload()`（2 处）、
  `PlaybackSettingsState.reloadSubtitleTextStyle()`（1 处）——它们存在的原因就是"另有图层绕过状态对象直接改 KV"。
- **根因**：设置域把「状态容器 + 持久化 + UI 绑定」三件事塞进同一个 `object`，写入口不唯一，
  而两条门禁恰好都看不见（`ui_layer_gate` 只认 5 个下层包的 import；`udf_gate` r3 只认 `.value =`）。
- **方案**：设置域整体下沉 `shared/core` 的 `data.settings` 包，改成「不可变快照 + `StateFlow` + 单入口 store」；
  UI 只经 `ViewModel`/actions 消费，主题与玻璃通过 CompositionLocal 下发；新增 `settings_gate.py` 固化口径。
- **零数据迁移**：不改键名、不改编码、不动 `KVKeySpec` 既有登记，因此方案可逐域回滚、双向兼容。
- **不做**：不引 DI、不新建 Gradle 模块、不把 `player.core` 变成设置消费者、不为桌面端另开口径。

# 1. 现状取证（2026-11-23 实测）

## 1.1 门禁与基线

```
ui_layer_gate: composable_files=122  hits=0  baseline=0                     PASS
udf_gate:      r1..r8 全部 0/0                                             PASS
pkg_cycles:    packages=57 edges=239 nested=41 mutual=4 clusters=6 cyclic=15 largest=3  PASS
scc_full:      packages=57 edges=241 nested=41 mutual=4 clusters=6 cyclic=15 largest=3  PASS
```

结论：**按现有门禁口径，设置页没有违规**。本方案的依据不是门禁报警，而是门禁口径与 `AGENTS.md`
「状态只在 ViewModel / 状态机里产生，UI 只读」之间的缝。

## 1.2 设置域对象清单

| 对象 | 物理位置（模块 · 包） | 类型约束 | 引用文件 | 定义内 KV 直调 |
| --- | --- | --- | --- | --- |
| `UiSettingsState` | `shared/ui` · `ui.settings` | `DetailPlayEntryMode`（ui 枚举） | 16 | 22 |
| `PlaybackSettingsState` | `shared/ui` · `player.state` | `anime4kTier` 存字符串 | 5 | 35 |
| `DanmuSettingsState` | `shared/ui` · `util` | 纯值 + 调色板 | 12 | 20 |
| `SearchSettingsState` | `shared/ui` · `util` | `SearchLayout`（core）+ 嵌套 Map | 12 | 16 |
| `LiveSettingsState` | `shared/ui` · `ui.settings` | gson `JsonArray` | 4 | 11 |
| `AppThemeState` | `shared/ui` · `ui.theme` | materialkolor `PaletteStyle`、`ColorScheme` | 14 | 10 |
| `LiquidGlassState` | `shared/ui` · `ui.theme` | 纯值（Dp 数值以 Float 存） | 7 | 12 |
| `Anime4kSettings` | `shared/ui` · `player.effect.anime4k` | 枚举带 `StringResource` | 4 | 5 |
| `HomeSettings` | `shared/core` · `util` | 已是 `StateFlow` | 6 | 2 |
| `MusicSettings` | `shared/core` · `util` | 纯值 | 2 | 2 |

合计：`shared/ui` 内 **131 处** `KV.get/put/contains/delete`，全部落在上述 8 个设置对象里（模块内无其它 KV 直调文件）。

## 1.3 写点枚举

按"谁在写"分三类（判定域 = `app/src/main` + `shared/*/src/*Main`）：

| 类别 | 数量 | 代表位置 |
| --- | --- | --- |
| Composable 里 `XxxState.prop =` | **55** | `PlaySettingsPage` 15、`PreferenceSettingsPage` 14、`ThemeSettingsPage` 12、`DanmuSheets` 8、`SearchSettingsSheet` 1、`SettingsPageHost` 3、`SearchScreen` 1、`HomePage` 1 |
| ViewModel / Controller 里写 | **7** | `LivePlayViewModel` 5、`MusicPlayerViewModel` 1、`PlayContainerSubtitles` 1 |
| 非 UI 层的运行时写（绕过状态对象） | **15** | `base/App.kt` 2（`PLAY_TYPE`）、`net/HttpClients.kt` 3（`DOH_URL`）、`api/ApiConfig.kt` 7（`LIVE_GROUP_LIST` ×6 + `LIVE_CONNECT_TIMEOUT`）、`util/SubtitleHelper.kt` 3（字幕三键） |

## 1.4 同一键的多个写点与 reload 补偿

| 键 | 写点 | 读点 | 补偿函数 |
| --- | --- | --- | --- |
| `PLAY_TYPE` | `App.initParams`（归一化）×2 + `PlaybackSettingsState` | 播放器启动 | 无（`App` 先于设置页） |
| `DOH_URL` | `HttpClients.applyDohConfig` ×2 + `HttpClients` 越界回落 ×1 + `UiSettingsState` | 设置页、`HttpClients.initDnsOverHttps` | `UiSettingsState.reload()`（`SettingsViewModel:36,42`） |
| `LIVE_CONNECT_TIMEOUT` | `ApiConfig:561`（秒 → 档位换算）+ `LiveSettingsState` | 设置页、直播起播 | 无显式补偿（依赖下一次 `load`） |
| `LIVE_GROUP_LIST` | `ApiConfig` 6 处 + `LiveSettingsState` **只读不写** | `LiveSettingsState`、`LiveCatchupController` | `LiveSettingsState.reload()`（`LivePlayActivity:592,604`） |
| `SUBTITLE_TEXT_STYLE` | `PlaybackSettingsState` + `SubtitleHelper.reset()` 删除 + desktop | `PlayContainerSubtitles` | `PlaybackSettingsState.reloadSubtitleTextStyle()`（`PlayContainerSubtitles:93`） |
| `SUBTITLE_TIME_DELAY` | `SubtitleHelper.timeDelay` setter + `reset()` + desktop | `SubtitleSheets` | 无 |
| `DANMU_API_USE_DEFAULT` | `DanmuSettingsState.api` setter 删除 | `DanmakuApi:100` | 无 |

`HomeSettings` 还有一处隐性重复读：`layout` getter 每次都 `KV.get` + gson 解码（`HomeViewModel` 单次加载触发 7 次），
而 `layoutFlow` 已经持有同一份值。

## 1.5 为什么门禁看不见

| 门禁 | 现有口径 | 漏掉本问题的原因 |
| --- | --- | --- |
| `ui_layer_gate.py` | `ui/**` 且含 `@Composable` 的文件禁止 `import osc.{api,base,data,sourcedata,net}.*` | 设置对象在 `osc.ui.settings` / `osc.util` / `osc.player.state`，不在名单内；且只判 import，不判调用 |
| `udf_gate.py` r3 | `ui/` 内 `xxx.value =` 直写 | 设置页写的是属性 setter（`PlaybackSettingsState.playType = idx`），不匹配 `.value =` |
| `pkg_cycles.py` | 包级 import 环 | `ui → util`（KV）是既有合法方向；没有环，所以不报 |

## 1.6 判定

| # | 现象 | 层级 | 严重度 | 归属 |
| --- | --- | --- | --- | --- |
| 1 | 三个二级设置页无 VM，Composable 直读写全局单例 | 表现层绕过状态层 | 中 | 既有 |
| 2 | 一级设置页有 VM 但只承载 `cacheSizeText`，设置值全走全局单例 | 表现层绕过状态层 | 中 | 既有 |
| 3 | 设置状态对象位于 ui 模块并直接落 KV；同一键有 2~7 个写点，靠 reload 补偿 | 状态层与数据层未分离 | 中 | 既有 |

## 1.7 入口与路径矩阵

| 入口 | 触发文件 | 当前路径 | 迁移后路径 | 影响 |
| --- | --- | --- | --- | --- |
| 设置 tab → 播放设置 | `PageContainerActivity:57` → `PlaySettingsScreen` | Composable 直读写 `PlaybackSettingsState` / `UiSettingsState` | VM 收集 store → `PlaySettingsUi` + actions | 受影响 |
| 设置 tab → 个性化 | `PageContainerActivity:58` → `PreferenceSettingsScreen` | Composable 直读写 4 个设置对象 | 同上 | 受影响 |
| 设置 tab → 主题 | `PageContainerActivity:56` → `ThemeSettingsScreen` | Composable 直读写 `AppThemeState` / `LiquidGlassState` | store + CompositionLocal | 受影响（P3） |
| 设置 tab 一级页 | `SettingsPageHost`（app） | VM 只给缓存大小，其余直读全局 | VM 给全部 `SettingsPageUi` | 受影响 |
| 播放器弹幕设置 | `ui/player/DanmuSheets`（Composable） | 直写 `DanmuSettingsState` 8 处 | 播放器 VM actions | 受影响 |
| 播放器字幕设置 | `ui/player/SubtitleSheets`（Composable）→ `SubtitleHelper` | 直写 KV | `SubtitleSettingsStore` + actions | 受影响 |
| 首页搜索设置 sheet | `ui/components/SearchSettingsSheet` | 直写 `HomeSettings.layout` | VM actions | 受影响 |
| 直播设置 sheet | `LivePlayActivity` → `LiveSettingsState` | 直读写 + 打开时 `reload()` | store 快照，无 reload | 受影响 |
| 运行时：换源 | `ApiConfig` 装载器 | 直写 `LIVE_GROUP_LIST` / `LIVE_CONNECT_TIMEOUT` | store setter | 受影响 |
| 运行时：DoH 越界 | `HttpClients` | 直写 `DOH_URL` | store setter | 受影响 |
| 运行时：启动归一化 | `App.initParams` | 直写 `PLAY_TYPE` | `PlaybackSettingsStore.normalizePlayType()` | 受影响 |
| 桌面设置 | `DesktopPlaySettingsPage` / `DesktopSubtitleSettings` | 直写 KV | 可选阶段（不在判定域） | 未纳入本轮 |

## 1.8 底层代价（写/读原语）

- `KV.put`：Android 侧 MMKV 单键同步写；桌面 `PropertiesStore.encode` 每次都 `flushNow()` **全量重写** `kv.properties`
  （`DesktopPlatformEnv.kt:90-93`）。因此 store setter 必须保持"一次交互一次写"，不得在循环里逐条写。
- `KV.get`：每次都走 `KVCodec.decode`（gson 反序列化）+ `Probe.countKvCall()`。`HomeSettings.layout` 这类
  "getter 每次读 KV" 的写法在单次加载里会重复解码，改为读 `StateFlow` 快照后自然消失。

# 2. 根因

1. **职责三合一**：`XxxSettingsState` 同时是状态容器（Recomposition 源）、持久化入口（`KV.put`）、UI 绑定面（公共 setter）。
   三者本应分属表现层、数据层与它们的适配层。
2. **写入口不唯一**：`App`、`ApiConfig`、`HttpClients`、`SubtitleHelper` 各自持有同一批键的写逻辑，
   状态对象只能靠 `reload()` 追上它们 —— 补偿函数是症状，不是解法。
3. **模块归属错位**：`player.state`、`util.SearchSettingsState` 物理在 `shared/ui`，导致 `app/player/*` 读设置时要依赖 ui 模块；
   `HomeSettings` 反而在 core——同一类东西落在三处。
4. **门禁口径缺口**：`udf_gate` 只把 `.value =` 当作跨对象写，属性 setter 形态（本项目主流写法）落在缝里；
   `ui_layer_gate` 的名单不含设置域所在包。

# 3. 目标架构

## 3.1 分层与依赖方向

```
Composable（shared/ui，纯渲染）
      ↑ ui state / actions
Host + ViewModel（app，唯一写入口的发起方）
      ↑
data.settings.*Store（shared/core/data/settings，唯一真源 + 唯一落盘）
      ↓
util.KV（门面）→ KeyValueStore（MMKV / Properties）
```

- `data.settings` 只依赖 `bean` / `io` / `util` / `event`（符合 `data` 包不变量）。
- `player.core` **不**依赖 `data.settings`：内核需要的设置值由 app 层作为参数/端口传入（保持不变量 2）。
- Composable 不引用 store；非 Composable 的 Controller 可读 store 快照，但不写。
- 主题/玻璃是"表现层外观"，store 只存原始值，`ThemeConfig` / `LiquidGlassConfig` 与 `PaletteStyle` 映射留在 ui。

## 3.2 三条不变量（本方案验收口径）

- **S1 单一写入口**：设置键的 `KV.put/delete` 只允许出现在 `osc/data/settings/**`。
- **S2 UI 只读**：`ui/**` 的 `@Composable` 文件不得出现设置 store/state 符号；写入只经 actions/VM。
- **S3 单一真源**：设置值的读取一律来自 store 的内存快照（`state` / `current`），不得再 `KV.get`；
  `reload()` 只保留给"存储被外部进程改写"的极端场景，正常路径不存在调用。

## 3.3 代码骨架

`shared/core/.../data/settings/SettingsKeys.kt`（键名单直接引用 `KVKeys`，不复制字面量）：

```kotlin
object SettingsKeys {
    internal val ALL: List<String> = listOf(
        KVKeys.PLAY_TYPE, KVKeys.DOH_URL, KVKeys.PLAY_RENDER,
    )
}
```

`shared/core/.../data/settings/SettingsGroup.kt`（唯一状态容器；`set` 先落盘再更新快照，保持现有同步语义）：

```kotlin
class SettingsGroup<T>(initial: T) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<T> = _state
    val current: T get() = _state.value

    fun set(persist: (T) -> Unit, next: T) {
        persist(next)
        _state.value = next
    }

    fun reload(load: () -> T) {
        _state.value = load()
    }
}
```

`shared/core/.../data/settings/PlaybackSettingsStore.kt`（每个 setter 只落一个键；`normalizePlayType()` 承接
`App.initParams` 的两条归一化规则；`load()` 从原对象原样搬入）：

```kotlin
object PlaybackSettingsStore {
    private val group = SettingsGroup(load())
    val state: StateFlow<PlaybackSettings> = group.state
    val current: PlaybackSettings get() = group.current

    fun setPlayType(value: Int) =
        group.set({ KV.put(KVKeys.PLAY_TYPE, value) }, group.current.copy(playType = value))
}
```

要点：
- 一个 setter 只落一个键，保留现有"写入粒度"；`DanmuSettingsState.api` 的"写 + 删默认标记"要在同一 setter 内成对保留。
- 去重（同值不写）**默认不做**，作为 P5 的可选项逐域评估（避免改变现有写入次数与副作用时序）。
- `state` 暴露为 `StateFlow`，`MutableStateFlow` 保持 `private`（满足 `udf_gate` r2）。
- 骨架里的注释仅用于本文说明；实际落码遵守"全库零注释"。

## 3.4 读路径（三类消费者）

| 消费者 | 读法 | 约束 |
| --- | --- | --- |
| 设置页 | Host/VM 收集 `store.state` → 映射成 `XxxSettingsUi` → 纯 Composable 渲染 | Composable 不 import store |
| 播放器 / 网络 / 配置装载 | 读 `store.current`（内存快照） | `player.core` 只收参数，不 import |
| 主题 / 玻璃（全 UI 读） | app 根收集 → `AVBoxTheme(config)` + `CompositionLocalProvider(LocalThemeConfig / LocalGlassConfig)` | 深层组件读 CompositionLocal，不再读全局单例 |

`AppThemeState` / `LiquidGlassState` 降级为**纯函数对象**：保留 `isDark` / `resolveScheme` / `customScheme` /
`previewScheme` 与默认值常量，删掉 `mutableStateOf` 缓存与全部 `KV` 调用。

## 3.5 写路径与副作用

- UI：`onSelect = { actions.setPlayType(it) }` → VM → `Store.setPlayType`。
- 运行时写入方：`App.initParams`、`ApiConfig`、`HttpClients`、字幕面板全部改调 store setter。
- 副作用（内核预热、字幕视图重设样式、DoH 重载）由订阅者承担：
  `AppBootstrap` 安装 `SettingsEffects`，`state.drop(1).collect { ... }`；
  `PlaySettingsPort.onPrewarmChanged` 这类"UI 回调里产生副作用"的通道随之退役。

## 3.6 与仓库 6 条架构不变量逐条核对

| 不变量 | 本方案影响 |
| --- | --- |
| 1 `base` 只放 `App`、不依赖 `ui` | `App` 改依赖 `data.settings`，不新增 ui 依赖 ✅ |
| 2 `player.core` 不依赖 data | store 不被 `player.core` import；内核值经参数/端口传入 ✅ |
| 3 `server` 只做协议与端口 | 无交集 ✅ |
| 4 `data` 只依赖 bean/io/util/event | `data.settings` 只用 `util.KV`/`KVKeys`/`bean` ✅ |
| 5 Composable 不 import data | 设置页 Composable 只接 ui 模型 + actions；Host/VM 在 app ✅（新增 `settings_gate` 固化） |
| 6 不得新增包级循环 | 见 §7-R1：`util` 必须"去 KV 化"（`util → data.settings` 会与 `data.settings → util` 成环）；`net → data.settings` 允许单向；`data.settings` 不得 import 上层 ✅ |

## 3.7 已有形态的处置（保留 / 改造 / 退役）

| 已有形态 | 处置 | 阶段 |
| --- | --- | --- |
| `LiveSettingsSnapshot` + `LiveSettingsRules` | **保留原样**：只读投影 + 纯规则，本身就是目标形态。`LiveSettingsSource` 的实现方（`LivePlayActivity:608`）只把取值来源从 `LiveSettingsState.config` 换成 store 快照；快照结构与规则不动，`LiveSettingsSnapshotTest` / `LiveSettingsRulesTest` 继续作为回归锁 | P2-4 |
| `HomeSettings.layoutFlow` | **保留写法**：`private MutableStateFlow` + 公开 `StateFlow`，补上"getter 读快照而不是读 KV" | P2-6 |
| `PlaySettingsPort.playerTypes / playerName / renderName / scaleName` | **保留**：只读命名端口，由 `AppBootstrap` 安装，不在写路径上 | 不动 |
| `PlaySettingsPort.onPrewarmChanged` | **退役**：UI 回调里触发内核副作用，改为 `SettingsEffects` 订阅 `PlaybackSettingsStore.state` | P2-5 |
| `LivePlayViewModel` 的 5 处 `LiveSettingsState.* =` | 改为 VM 调 `LiveSettingsStore` setter（VM 仍是发起方，store 是唯一写入口） | P2-4 |
| `LiveSettingsState.reload()`（`LivePlayActivity:592,604`） | **删除**：打开设置 sheet / 换源后直接读 store 快照 | P2-4 |

判断口径很简单：**不含持久化、不含隐藏全局读、可脱离 Android 测试的形态一律保留**；
`LiveSettingsSnapshot`/`Rules` 与 `PlaySettingsPort` 的只读部分都满足，因此不进改造清单。

注意"目标形态"指的是**这些类本身**，不等于整条链路已达标：`LiveSettingsSource` 的当前实现
（`LivePlayActivity:608-634`）仍在 Activity 里直读 `LiveSettingsState.config`、`ApiConfig` 全局与
`KV.get(KVKeys.LIVE_API_URL)`，并且 `openSettingsSheet()` 靠 `LiveSettingsState.reload()` 追平
（§1.4/§1.7 的补偿点）。P2-4 要改的正是这两个**外围**：适配器改为读 store 快照、删 reload；
投影与规则不动。

# 4. 方案对比

| 方案 | 内容 | 改动面 | 收益 | 风险 | 结论 |
| --- | --- | --- | --- | --- | --- |
| **A（推荐）** | 设置域下沉 `data.settings` + store + VM/端口 | 10 对象、~40 消费文件 | 单一真源、可测、删补偿函数、去掉 player→ui 依赖 | 触及播放/网络/配置装载，需分域推进 | 采用 |
| B | 保留 ui 单例，只加 VM 包装与 actions | ~15 文件 | 快，Composable 不再直写 | 持久化仍在 ui；多写点与 reload 补偿仍在；门禁只能管到 ui | 仅作为过渡，不单独采用 |
| C | 引入 DI/Domain 层 | 全仓 | 形态最"标准" | 与 §10.4「不引 DI、不加空 domain 层」冲突；收益边际 | 不做 |

# 5. 分阶段实施

每阶段独立可回滚；每阶段结束立即跑 `assembleDebug` + 七处单测 + 全部门禁，不攒到最后。

## P0 门禁先行（1 天）

1. 新增 `.tools/settings_gate.py` + `.tools/settings_baseline.json`（按当前计数首冻，只允许下调）：
   - **S1**：`ui/**` 且含 `@Composable` 的文件出现 `SettingsStore|SettingsState|SettingsGroup` 符号 → 命中。
   - **S2**：判定域内除 `osc/data/settings/**`、`util/kv/KVKeySpec.kt`、`util/KVKeys.kt`（常量定义）外，
     出现 `KV.*(KVKeys.<设置键>)` 或 `KVKeys.<设置键>` 的读写 → 命中。设置键名单从 `SettingsKeys.kt` 中出现的
     `KVKeys.<Name>` 解析（该文件直接引用 `KVKeys`，不复制字面量）。
   - **S3**（无基线，直接 FAIL）：`SettingsKeys.ALL` 覆盖的设置键里，复杂类型（`JsonArray`、嵌套 Map 等）
     必须在 `KVKeySpec` 登记；新增复杂键而未登记即 FAIL。
2. 把 `settings_gate.py` 登记进 `AGENTS.md`「交付前必跑」与 `skill/SKILL.md` 门禁清单。
3. 基线首冻值 = 当前实测，不做任何迁移；此后每阶段 `--update` 只能下调。

判定域沿用现有口径（`app/src/main`、`app/src/python`、`shared/*/src/*Main`），**desktop 不在域内**。

## P1 data.settings 基建（1~2 天）

| 新增 | 内容 |
| --- | --- |
| `data/settings/SettingsKeys.kt` | 设置键白名单：`ALL` 直接引用 `KVKeys`，不复制字面量 |
| `data/settings/SettingsGroup.kt` | `private MutableStateFlow` + 同步落盘 + `reload`（骨架见 §3.3） |
| `data/settings/SettingsStoreTest.kt`（`jvmSharedTest`） | 内存 `KeyValueStore` 桩：写入→flow 发射、重载、夹取、成对写、同值策略 |

单测不得依赖 Android：`KV.install()` 注入内存实现即可（`KeyValueStore` 只有 5 个方法）。

## P2 域迁移（每批 0.5~1 天）

迁移顺序按"纯逻辑 → 影响面大 → 热路径"；每批一次性改完，不留双源。

| 批次 | 域 | 迁移后 | 主要消费方（文件数） | 同步处理的旁路写点 |
| --- | --- | --- | --- | --- |
| P2-1 | `SearchSettingsState` | `SearchSettingsStore` | 12（设置页、首页、搜索页、桌面） | 无 |
| P2-2 | `UiSettingsState` | `UiSettingsStore` | 16（一级设置页、记录页、首页、桌面） | `HttpClients` 的 `DOH_URL` 归位 |
| P2-3 | `DanmuSettingsState` | `DanmuSettingsStore` | 12（播放器弹层、设置页、桌面） | `DANMU_API_USE_DEFAULT` 成对删除保留 |
| P2-4 | `LiveSettingsState` | `LiveSettingsStore` | 4（直播设置 sheet、`LiveCatchupController`） | `ApiConfig` 7 处写点归位；删 `reload()`；`LiveSettingsSnapshot`/`Rules` 保留，只换 source 实现 |
| P2-5 | `PlaybackSettingsState` + 字幕三键 | `PlaybackSettingsStore` + `SubtitleSettingsStore` | 5（播放设置、个性化、播放控制器） | `App.initParams` 归一化、`SubtitleHelper` 去 KV 化 |
| P2-6 | `HomeSettings` / `MusicSettings` / `Anime4kSettings` | 三个 store | 12 | `HomeSettings.layout` 改为读快照 |

各批必须一并处理的事项：

1. **接口去隐藏依赖**：`SearchSettingsState.isSourcesEmpty/currentSelection/putSourcesForSearch` 现从 KV 读 `API_URL`，
   改为入参 `apiUrl: String`；`LiveSettingsStore` 的 `groupList` 只由 `replaceGroupList()` 写。
2. **类型映射**：`DetailPlayEntryMode` 存 Int、`anime4kTier` 存 String、主题 `style` 存 String，
   映射函数放 ui（纯函数，进 `jvmSharedTest`）。
3. **`SubtitleHelper` 去 KV 化**：只保留 `subtitleTextAutoSize` 等纯函数，5 个字幕键全部归 `SubtitleSettingsStore`，
   写点从 `SubtitleSheets` / `PlayContainerSubtitles` 上移到 VM actions —— 这是避免 `util ↔ data.settings` 成环的关键。
4. **删补偿**：每批迁完就删对应的 `reload*()` 及其调用点，不留"以防万一"的兜底。

## P3 主题与玻璃（1~2 天，风险最高，放最后）

- `ThemeSettingsStore`（source/mode/seed/styleName/pureBlack，全原始类型）与 `GlassSettingsStore`。
- `AVBoxTheme` 的 `config` 改为显式入参；app 根收集 store 后传入，并 `CompositionLocalProvider` 下发
  `LocalThemeConfig` / `LocalGlassConfig`。
- `AppThemeState` / `LiquidGlassState` 删掉状态与 KV，只留纯函数与默认值常量。
- 若一次性替换深层组件成本过高，允许先做"只读投影缓存"（store → ui 缓存，单向），但**不得**保留 ui → KV 写路径；
  P5 再删缓存。

## P4 桌面（可选，不阻塞 P0–P3）

- `DesktopSubtitleSettings` 若不迁，则继续用 desktop 本地键（`DESKTOP_SUBTITLE_*`），不得与移动端字幕键混写。
- `DesktopPlaySettingsPage` 的 `DESKTOP_BUFFER_MB` / `DESKTOP_HWDEC` 属桌面本地设置，不并入移动设置域。
- 桌面不在门禁判定域；此阶段只做一致性，不做强制。

## P5 收尾（1 天；已实施 2026-11-24，记录见 §22）

1. 删除全部 `reload()` 方法与调用；`settings_gate` 基线归零；`udf_gate` r3 扩到 `XxxStore.prop =` 形态（基线 0）。
2. 删除旧对象与空包；`KVKeys` 中仅被设置域使用的键做常量归并（不加解释性注释）。
3. 文档：更新 `AGENTS.md` 门禁清单与 `avbox-mobile-ui-spec.md` 设置页小节；本方案文件归档在 `skill/review/`，
   按仓库惯例不单独登记文档地图（地图已有 `skill/review/` 目录行）。

# 6. 测试与门禁

## 6.1 新增单测

| 位置 | 用例 |
| --- | --- |
| `shared/core/src/jvmSharedTest/.../settings/` | 每个 store：默认值、setter 落盘、flow 发射、夹取、成对删除、`reload` |
| `shared/core/src/jvmSharedTest/.../settings/` | `SearchSettingsStore`：选空/选全删键、部分选择只影响当前 api、不改其它 api 的 map |
| `shared/core/src/jvmSharedTest/.../settings/` | `LiveSettingsStore`：秒↔档位换算与 `ApiConfig` 原公式一致；空分组写空 `JsonArray` |
| `shared/ui/src/jvmSharedTest/.../settings/` | 映射纯函数：Int↔`DetailPlayEntryMode`、String↔`Anime4kTier`、String↔`PaletteStyle` |
| `app/src/test/.../ui/page/` | `SettingsViewModel`：状态来自 store、action 只调 store、不在 Composable 产生副作用 |

## 6.2 门禁改造

- `settings_gate.py`：S1/S2 带基线（首冻=当前值，只降不升），S3 无基线。
- `udf_gate.py`：P5 起把 r3 从 `.value =` 扩到 `XxxStore.<prop> =`（需同步更新 `skill/SKILL.md` 的口径描述）。
- `ui_layer_gate.py`：不变（设置页收敛后仍应为 0）。

## 6.3 交付前必跑

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :shared:core:testDebugUnitTest :shared:core:jvmTest `
  :shared:source:testDebugUnitTest :shared:ui:testDebugUnitTest :shared:ui:jvmTest :desktop:test
```

另跑：`ui_layer_gate.py`、`udf_gate.py`、`settings_gate.py`、`null_assert_gate.py`、`playstate_gate.py`、
`i18n_gate.py`、`pkg_cycles.py`、`scc_full.py`。

判读口径：`BUILD SUCCESSFUL` + 七处 `test-results` 用例 0 失败；包图 `mutual` 保持 4、`cyclic` 保持 15、`largest` 保持 3
（若某阶段后互导对增加，先查是否本方案引入，再决定是否继续）。

# 7. 风险与回滚

| # | 风险 | 触发面 | 缓解 | 回滚 |
| --- | --- | --- | --- | --- |
| R1 | **新增 `util ↔ data.settings` 互导环**（`util.SubtitleHelper` 若调 store，而 store 调 `util.KV`） | P2-5 | `util` 去 KV 化，字幕键写点全部上移到 app 层；`util` 及其子包不得 import store；每批跑 `pkg_cycles`/`scc_full` | 单批 revert |
| R2 | `net.HttpClients` 调 store 造成 `net → data.settings` 新边 | P2-2 | 只允许 `net → data.settings` 单向；确认 `data.settings` 不 import net | 单批 revert |
| R3 | 写入时序变化（异步化）导致设置不生效 | 全部 | store 写入保持**同步**；不引入协程落盘 | 单批 revert |
| R4 | 主题/玻璃改动引发大面积重组 | P3 | CompositionLocal 下发；先在 `jvmSharedTest` 锁映射；真机走查 5 项 | revert P3 |
| R5 | 类型/编码变化导致旧数据读不出 | 全部 | 不改键名、不改编码、不动既有 `KVKeySpec` 登记；新增复杂类型才补登记并加 round-trip 单测 | 数据层无破坏，revert 即恢复 |
| R6 | 桌面 `KV.put` 全量重写文件 | P2/P4 | 不新增循环写；批量场景提供 store 级批量 setter，不逐条写 | 无需（不改写入次数） |
| R7 | 冷启动默认值依赖平台（`HomeSettings` 用 `PlatformEnv.smallestWidthDp`） | P2-6 | 默认值在 store 初始化时计算一次；不把 `PlatformEnv` 调用散到 setter | 单批 revert |

**回滚单位 = 单个批次**。因为不改存储格式，回滚后旧对象重新读同一批键即可恢复，不需要数据修复。

# 8. 验收清单

## 8.1 静态

- [ ] `python .tools/settings_gate.py` PASS，且基线为 0（P5）
- [ ] `python .tools/ui_layer_gate.py` 仍为 `hits=0 baseline=0`
- [ ] `python .tools/udf_gate.py` 8 条仍为 0（含 P5 扩展后的 r3）
- [ ] `grep -rn "KV\.\(put\|get\|delete\)(KVKeys\." shared app` 结果只剩 `data/settings/**` 与 `KVKeySpec.kt`
- [ ] `grep -rn "SettingsState" shared app` 为 0

## 8.2 行为（负向断言，逐条落成测试）

1. 设置页改动后，**不需要**任何 `reload()` 即可在返回时看到新值。
2. 改播放解码方式**不影响**渲染方式与缓存大小。
3. 打开隧道时渲染切换到 Surface，关闭隧道**不重置**其它渲染选择。
4. 弹幕改 API 时**同时**清掉 `DANMU_API_USE_DEFAULT`，改其它弹幕项**不**清。
5. 搜索源全选/全不选都**删除**该 api 的条目，部分选择**只**覆盖当前 api。
6. 直播换源后分组列表即时更新，**不**残留上一个源的分组。
7. 字幕样式改动即时生效，**不**影响时延；字幕重置**不**影响弹幕设置。
8. 主题切换**不丢** seed/style；恢复玻璃默认值**只**改 4 项，不动 navbar/controls 开关。
9. 同一设置值重复设置**不**产生额外落盘（若启用去重策略）。

## 8.3 真机走查（Android）

设置 tab → 播放设置 / 个性化 / 主题；播放器弹幕设置；播放器字幕设置；首页搜索设置；直播设置 sheet；
切换订阅源后重进设置页；DoH 选择后重启；桌面端设置页（可选）。

# 9. 不做 / 未决

- 不引入 DI 框架，不新增 domain 层（沿用 §10.4 结论）。
- 不新建 Gradle 模块：`data.settings` 落在 `shared/core`，避免模块拆分带来的构建成本。
- 不把 `player.core` 改成直接读 store（违反不变量 2）。
- 不给 desktop 另立一套设置域；桌面本轮只做一致性。
- 不重写 `LiveSettingsSnapshot` / `LiveSettingsRules`：它们已是目标形态，只换数据来源。
- 不治的相邻问题（同属"分层/职责"话题，但不属设置域，单独立项）：
  - `SettingsViewModel.clearCache` 在 VM 内手工编排 `FileUtils` / `VodImages` / `BootGuard` / `TmdbPoster`（缓存域没有 Repository）；
  - `PlaySettingsPort` 未安装时静默回落（`playerTypes` → `listOf(2)`），属端口默认值约定，另议；
  - 单域快照的 recomposition 粒度（改一个字段会通知整个域的收集者）；
  - 桌面 `KV.put` 每次全量重写 `kv.properties`（只避免新增写次数，不改存储实现）。
- 未决：同值去重是否开启（P5 逐域评估）；`SearchSettingsConfig.sourcesForSearch` 是否改成不可变 `Map`
  （会扩散到桌面，单独评估）；`LiveSettings.groupList` 是否从 `JsonArray` 改为 `List<String>`（涉及编码兼容，暂不动）。

# 10. 修订记录

| 日期 | 内容 |
| --- | --- |
| 2026-11-23 | 首版：现状取证（10 对象 / 131 处 KV / 55 处 Composable 直写 / 3 个 reload 补偿）、目标架构、P0–P5 分阶段、`settings_gate` 口径、风险与验收 |
| 2026-11-23 | P0 实施：`settings_gate.py`（S1/S2/S3）+ 首冻基线（S1 102 / S2 188）+ `SettingsKeys.kt`（61 键）+ `AGENTS.md`/`SKILL.md` 登记；三处口径调整、S2 实测面比 §1.2 宽 67 处、P1 命名冲突，均见 §11 |
| 2026-11-23 | P0.5 口径补全：6 个字符串字面量键折进 `KVKeys`、S1 纳入 `AppThemeState` / `LiquidGlassState`、删基线重冻（s1 102→148 / 19 文件、s2 188→201 / 33 文件），见 §12 |
| 2026-11-23 | P1 基建：`SettingsSlot<T>`（`set(persist, transform)` 原子写 + `reload`）、`InMemoryKeyValueStore` 桩与 6 例契约测试；门禁与包图零变化，见 §13 |
| 2026-11-23 | P2-1 搜索域：`SearchSettingsStore`（core，9 个用例）+ `SearchSettingsUi`（ui 纯模型）+ `PreferenceSettingsViewModel`；删 `SearchSettingsState`；s1 148→134、s2 201→187，见 §14 |
| 2026-11-23 | P2-2 UI/隐私域：`UiSettingsStore`（core，5 个用例）+ `UiSettingsUi`/`UiSettingsActions` + `PlaySettingsViewModel`；`HttpClients` 的 DoH 归位；删 `UiSettingsState` 与两处 `reload()`；s1 134→108、s2 187→159，见 §15 |
| 2026-11-23 | P2-3 弹幕域：`DanmuSettingsStore`（core，7 个用例）+ `DanmuSettingsUi`/`DanmuSettingsActions` + `DanmuPalette`；`DanmuCanvas` 改参数化、`DanmakuApi` 去 KV；删 `DanmuSettingsState`；s1 108→81、s2 159→136，见 §16 |
| 2026-11-23 | P2-4 直播域：`LiveSettingsStore`（core，6 个用例，`replaceGroupList` 收口 `LIVE_GROUP_LIST`）+ `ApiConfig` 8 处归位；删两处 `reload()` 与 `LiveSettingsState`；`LiveOverlayController` 改收 `StateFlow`；s1 81→81、s2 136→115，见 §17 |
| 2026-11-23 | P2-5 播放/字幕域：`PlaybackSettingsStore`（core，7 个用例，含 `normalizePlayType`）+ `SubtitleSettingsStore`（core，7 个用例，`textSize` 空值=自动）；`SubtitleHelper` 只留纯函数、字幕 5 键写点上移；`onPrewarmChanged` 退役改 `SettingsEffects`；删 `PlaybackSettingsState`；s1 81→60、s2 115→35，见 §18 |
| 2026-11-23 | P2-6 首页/音乐/Anime4k/历史域：`HomeSettingsStore`（core，4 例）+ `MusicSettingsStore`（core，3 例）+ `anime4kSharpen` 并入 `PlaybackSettingsStore`；`HistoryHelper`/`HistoryMerge`/`GestureHelper` 去 KV、删 `Anime4kSettings` 与 `Anime4kTier.current()`；s1 60→46、s2 35→22，见 §19 |
| 2026-11-23 | P3 主题/玻璃域：`ThemeSettingsStore` + `GlassSettingsStore`（core，6+6 例）、`LiquidGlassSpec`/`ThemeSource`/`ThemeMode`/`DefaultThemeSeedArgb` 下沉 `util`、`liquidGlassDefaultEnabled` 改 core expect/actual；`AVBoxTheme` 收 `glassConfig` 并下发 `LocalThemeConfig`/`LocalGlassConfig`，删 `AppThemeState`/`LiquidGlassState`；设置页改接 `ThemeSettingsActions`/`GlassSettingsActions`；s1 46→**0**、s2 22→**0**，见 §20 |
| 2026-11-24 | P4 字幕键归位：`DesktopSubtitleSettings` 的 `SUBTITLE_TIME_DELAY` / `SUBTITLE_TEXT_STYLE` 改走 `SubtitleSettingsStore`，`reset()` 改「写默认值」而非删键（避免连带删移动端 3 键）；新增 4 例桌面用例；桌面本地键不并入移动域，见 §21 |
| 2026-11-24 | P5 收尾：10 个 store 的公共 `reload()` 删除（保留 `internal reloadForTest()` 供单测复位）、删 9 条 `reloadPicksUpExternalWrite`、`udf_gate` r3 扩到 `XxxStore.<prop> =`（探针自测 FAIL/PASS 各一次）、删空目录，见 §22 |

# 11. P0 实施记录（2026-11-23）

## 11.1 交付物

| 文件 | 内容 |
| --- | --- |
| `.tools/settings_gate.py` | S1/S2/S3 三道判定 + `--detail` / `--update`（拒绝上调）/ `--accept-new`（首冻） |
| `.tools/settings_baseline.json` | 首冻：`s1=102`（11 文件）、`s2=188`（30 文件） |
| `shared/core/src/jvmSharedMain/.../osc/data/settings/SettingsKeys.kt` | 61 个设置键的 `ALL` 名单，直接引用 `KVKeys`、不复制字面量；S2 的唯一输入 |
| `AGENTS.md` / `skill/SKILL.md` | 门禁登记（命令清单一行 + 口径段落） |

## 11.2 与本文原方案的三处差异（含理由）

1. **`SettingsKeys.kt` 从 P1 提前到 P0**。S2 的键名单是它的唯一输入；没有它，"基线首冻 = 当前实测"只能冻 0，首冻失去意义。该文件是纯常量清单，无行为、无存储格式变化，回滚代价为零。
2. **S1 符号集去掉 `SettingsGroup`**。`ui/components/SettingsGroup.kt` 已有同名卡片容器 Composable（`LiveScreens`、`HomePage` 等在用），原符号集会把每处卡片容器调用误判成"Composable 引用设置对象"（实测 4 处假阳）。P1 的状态容器位于 `shared/core` 且为 `internal`，跨模块不可见，不需要门禁拦截。
3. **S1 补入 `HomeSettings` / `MusicSettings` / `Anime4kSettings`**。三者是 §1.2 表内设置对象但不带 `SettingsState/Store` 词素，原符号集看不见；P2-6 改成 store 后由通配符覆盖。

## 11.3 首冻实测

- `settings_gate: keys=61 composable_files=122 s1=102 s2=188 s3_complex=2 s3_unregistered=0` → **PASS**。
- S1 分布：`PreferenceSettingsPage` 22、`PlaySettingsPage` 20、`DanmuSheets` 19、`HomePage` 9、`SettingsPageHost` 8、`MainScreen` 6、`SearchScreen` 5、`SearchSettingsSheet` 5、`DanmuCanvas` 4、`DetailScreen` 2、`RecordsPageHost` 2。
- S2 口径是"引用 `KVKeys.<设置键>` 的行数"，不是 `KV.*` 调用次数。分布：8 个 ui 设置对象 121 处；其余 **67 处** = `app/player/**` 28、`app/util/SubtitleHelper` 13、`app/api/ApiConfig` 8、`app/base/App` 4、`shared/core`（`HttpClients` 6 / `HistoryRepository` / `GestureHelper` / `HistoryHelper`）9、`shared/source/DanmakuApi` 3、`app/ui`（`LiveCatchupController` / `LivePlayActivity`）2。
- 结论：**S2 的实际覆盖面比 §1.2「131 处全部落在 8 个设置对象里」宽 67 处**（§1.2 只统计了 `shared/ui` 模块内）。P2 各批必须连带把这些消费方改成读 store 快照（§3.4 允许的形态），否则基线降不到 0。
- S3：复杂键证据识别到 2 个（`LIVE_GROUP_LIST` 的 `JsonArray()` 默认值、`SOURCES_FOR_SEARCH` 的 `KV.get<HashMap<...>>` 泛型），二者均已在 `KVKeySpec` 登记，`s3_unregistered=0`。
- 反向自测：①在 `app/src/main/.../ui/` 临时放一个引用 `SearchSettingsState` + `KVKeys.PLAY_TYPE` 的 `@Composable` 探针 → S1/S2 双双 FAIL「新增命中文件」与「总数超基线」；②临时把未登记的 `KVKeys.LIVE_API_LINE_SOURCE` 塞进 `SettingsKeys.ALL`、并在探针里写成 `KV.get<HashMap<String,String>>` → S3 FAIL（同时 S2 也因口径扩张 FAIL，说明"往名单里加键"不能静默扩面）。探针与临时键均已回滚，复跑 PASS。
- 回归面：`pkg_cycles` 57→58 包（新增 `osc.data.settings`）、`edges` 239→240，`mutual=4 / clusters=6 / cyclic=15 / largest=3` 不变；`scc_full` 同步（edges 241→242）；`udf_gate` r1–r8 全 0/0；`ui_layer_gate` hits=0 baseline=0；`:app:assembleDebug` BUILD SUCCESSFUL（43s）。

## 11.4 遗留（P0.5 已全部处置，结论见 §12）

- **同名冲突** → 状态容器定名 `SettingsSlot<T>`；`ui.components.SettingsGroup` 卡片容器 Composable 不动（20 处调用 / 12 文件，含 desktop）。
- **主题两对象 S1 盲区** → 已纳入符号集，46 处一并冻结；P3 拆成 `ThemeSettingsStore` / `GlassSettingsStore` 后由通配符接管，两个过渡名届时可删。
- **6 个字符串字面量键** → 已折进 `KVKeys` 并补入 `SettingsKeys.ALL`，S2 缺口归零，不再留到 P2。

# 12. P0.5 实施记录（2026-11-23）

## 12.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../util/KVKeys.kt` | 新增 `HOME_LAYOUT` / `MUSIC_PLAY_MODE` / `HISTORY_MERGE` / `SEARCH_EXACT_MATCH` / `SEARCH_RESULT_LAYOUT` / `SEARCH_SOURCES_EMPTY`，字面量逐字沿用 |
| `util/HomeSettings.kt`、`util/MusicSettings.kt`、`util/HistoryMerge.kt`、`util/SearchSettingsState.kt` | 删 5 处私有字面量常量与 `HistoryMerge.KEY`，改引用 `KVKeys.*`；`HistoryMerge.KEY` 直接删除，不留别名 |
| `shared/core/.../data/settings/SettingsKeys.kt` | 61 → 67 键 |
| `.tools/settings_gate.py` | S1 符号集补 `AppThemeState` / `LiquidGlassState`；docstring 增加"扩容只能整体重冻" |
| `.tools/settings_baseline.json` | 重冻：s1=148（19 文件）、s2=201（33 文件） |
| `shared/core/src/jvmSharedTest/.../util/KVKeysSettingsValueTest.kt` | 6 个键的字面量锁 |

## 12.2 为什么合成一批

两项都在扩判定面，而 `--update` 拒绝上调 ⇒ 必须删基线后 `--update --accept-new` 重冻。一次重冻 + 一条修订记录，优于分两次各破一次"只减不增"。

## 12.3 实测

- `settings_gate`：keys=67 composable_files=122 s1=148 s2=201 s3_complex=2 s3_unregistered=0 **PASS**
  > 注（2026-11-24 审查）：`s1=148` 是 P0.5 树 + 旧符号集（含 `AppThemeState` / `LiquidGlassState` 等 5 个过渡名）的口径；P3 已把这些名字从仓库清零，当前树不可复现，不能把 148→0 当作纯迁移收益。
- 探针自测：`app/src/main/.../ui/` 放一个引用 `AppThemeState` / `LiquidGlassState` / `KVKeys.PLAY_TYPE` 的 `@Composable` → S1 新增 4 处、S2 新增 1 处，双双 FAIL；删除探针后 PASS。
- 单测（七处，0 失败）：app 910、core 223 / 223（jvmTest）、source 206、ui 317 / 315（jvmTest）、desktop 521。
- 包图不变：`pkg_cycles` 58 包 / 240 边 / mutual=4 / cyclic=15 / largest=3；`scc_full` edges=242，其余同上。
- 其余门禁：`udf_gate` 8 条 0/0、`ui_layer_gate` hits=0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0。

## 12.4 负向断言（已落）

- 键值不变：`KVKeysSettingsValueTest` 锁 6 个键的字面量，防止折叠时改键名。
- 无第二份字面量：`grep -rn 'KEY_LAYOUT|HistoryMerge.KEY|PLAY_MODE' shared` 归零（`KEY_` 前缀常量已删）。
- 新引用被拦：探针自测（见 §12.3），证明扩容后的 S1 与 S2 仍能拦住新增绕过。

## 12.5 对 P1 的前置结论

- 状态容器定名 `SettingsSlot<T>`，`internal` 落 `osc.data.settings`。
- S1 基线里新增的 46 处主题/玻璃引用属 P3 域，P2 各批不应再去动那些文件；P2 只负责把各自域的计数降下来。
- 桌面端（`DesktopPlaySettingsPage` / `DesktopSubtitleSettings`）不在判定域，本轮未动。

# 13. P1 实施记录（2026-11-23）

## 13.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/src/jvmSharedMain/.../osc/data/settings/SettingsSlot.kt` | `internal class SettingsSlot<T>`：`private MutableStateFlow` + 只读 `StateFlow` + `current` 快照；`set` / `reload` 同一把锁 |
| `shared/core/src/jvmSharedTest/.../osc/data/settings/InMemoryKeyValueStore.kt` | `KeyValueStore` 内存桩：`writes` / `removals` 记录写入与删除，供 P2 各 store 用例复用 |
| `shared/core/src/jvmSharedTest/.../osc/data/settings/SettingsStoreTest.kt` | 6 例契约测试，含一个 `SampleSettingsStore` 参照实现（形态与 §3.3 一致） |

## 13.2 与 §3.3 骨架的唯一差异：`set(persist, transform)`

骨架是 `set(persist: (T) -> Unit, next: T)`，实现改为 `set(persist: (T) -> Unit, transform: (T) -> T)`，理由：

1. **整快照 store 需要原子读改写**。迁移后同一个域只有一个 `T`，若 setter 在锁外算 `slot.current.copy(...)`，`HttpClients` 等后台写点（DoH）与 UI 写点并发时会丢更新（存储里两个键都在，内存快照只剩一个，直到 `reload`）。`transform` 在锁内基于当前快照求 next，消掉这一类丢失。
2. **夹取与成对写的落盘值必须与快照一致**。`DanmuSettingsState.maxLine` 这类 setter 先 `clamp` 再落盘；交给 `persist(next)` 的 `next` 必须已是夹取后的值，否则 KV 与快照分叉。`transform` 先于 `persist` 执行，正好把"夹取 → 落盘 → 发布"串在同一临界区。
3. **保留"先落盘再更新快照"**：`_state.value = next` 在 `persist(next)` 之后执行，落盘过程抛异常时快照不变。

`reload` 同锁执行，避免与并发 `set` 交错发布过期快照。锁是每槽一把 `Any()`，只在写路径持有；MMKV 单键写与桌面 `PropertiesStore` 全量重写都是同步原语，不引入协程（符合 R3）。

调用形态（P2 直接照此写）：

```kotlin
fun setMaxLine(value: Int) =
    slot.set(
        persist = { KV.put(KVKeys.DANMU_MAX_LINE, it.maxLine) },
        transform = { it.copy(maxLine = value.coerceIn(1, 15)) },
    )
```

## 13.3 测试覆盖（6 例，`shared/core/src/jvmSharedTest`）

| 用例 | 锁定的契约 |
| --- | --- |
| `persistRunsBeforeSnapshotPublish` | `persist` 执行时 `slot.current` 仍是旧值，落盘成功后才发布 |
| `setPersistsAndEmitsNewSnapshot` | setter → KV 写入 → `state` 发射新快照 |
| `reloadPicksUpExternalWrite` | 外部写 KV（`ApiConfig` / `HttpClients` 形态）后 `reload()` 追平 |
| `clampedValueIsPersistedAndPublished` | 夹取后的值同时进 KV 与快照（上下界各一） |
| `pairedWriteClearsDefaultMarkerInOneSet` | `DANMU_API` 写入与 `DANMU_API_USE_DEFAULT` 删除在同一次 `set` 内完成，只发一次 |
| `sameValueStillWritesButDoesNotReemit` | 同值仍落盘（默认不去重），`StateFlow` 不重复发射 |

`SettingsStoreTest` 在 `testDebugUnitTest` 与 `jvmTest` 各执行一次，均 6/6 通过。

## 13.4 实测

- `:shared:core:testDebugUnitTest` / `:shared:core:jvmTest`：229 用例（223 → 229），0 失败。
- 七处单测汇总：app 910、core 229 / 229（jvmTest）、source 206、ui 317 / 315（jvmTest）、desktop 521，全部 0 失败；`:app:assembleDebug` BUILD SUCCESSFUL。
- 门禁：`settings_gate` keys=67 / s1=148 / s2=201 / s3_complex=2 / s3_unregistered=0 PASS（P1 不改判定面，基线未动）；`udf_gate` r1–r8 全 0/0；`pkg_cycles` 58 包 / 240 边 / mutual=4 / cyclic=15 / largest=3；`scc_full` edges=242，其余同上 —— 与 P0.5 完全一致。
- `SettingsSlot` 自身不 import `KV`（落盘由 store 的 `persist` 注入），`data.settings` 未产生新 import 边。

## 13.5 对 P2 的前置结论

- 每个 store 只持有一个 `SettingsSlot`，setter 一律 `persist` + `transform` 成对出现；`transform` 内不做 IO。
- 夹取/换算写在 `transform` 内；`persist` 只把 `next` 的相关字段写进对应键。
- `load()` 只在构造与 `reload()` 时调用；正常读取走 `state` / `current` 快照。
- 同值去重仍留到 P5 逐域评估，当前 `set` 不比对旧值。

# 14. P2-1 实施记录：搜索域（2026-11-23）

## 14.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../data/settings/SearchSettingsStore.kt` | `SearchSettingsSnapshot`（7 字段）+ 单槽 store：5 个 setter、`currentSelection(apiUrl)` / `isSourcesEmpty(apiUrl)` / `putSourcesForSearch(apiUrl, …)` 改入参、`reload()` |
| `shared/core/src/jvmSharedTest/.../settings/SearchSettingsStoreTest.kt` | 9 例：默认值、setter 落盘与快照、布局字符串往返、未知 api、全选删键、全不选标空、局部选择隔离、恢复选择清标记、空 api 忽略 |
| `shared/ui/.../ui/settings/SearchSettingsUi.kt` | 纯 UI 模型（5 字段，`SearchLayout` 来自 core util） |
| `app/.../ui/settings/SearchSettingsUiMapper.kt` | `SearchSettingsSnapshot.toUi()`（`internal`，映射只在 app 层） |
| `app/.../ui/page/PreferenceSettingsViewModel.kt` | `searchSettings` StateFlow + `setSearchThreads` / `setHistoryMerge`（后者承接 `UiChange.HistoryChanged` 副作用） |
| 删除 `shared/ui/.../util/SearchSettingsState.kt` | 含 `SearchSettingsConfig`，仓库内无第二引用 |

## 14.2 与方案的差异

1. **数据模型命名 `SearchSettingsSnapshot`**：app 已有 `net.SearchSettings`（精确匹配纯函数），同模块再引入 `data.settings.SearchSettings` 会在 `SearchViewModel` 撞名；沿用 `LiveSettingsSnapshot` 的命名先例。
2. **新增 `PreferenceSettingsViewModel`**：`PreferenceSettingsScreen` 原本没有 VM，而搜索域是该文件里唯一要下沉的域；P2-2/2-3/2-5 迁其余三域时复用同一 VM，不重复建。
3. **`putSourcesForSearch` 合并为一次 `slot.set`**：原实现先写 `SOURCES_FOR_SEARCH`、再在 `setEmptySources` 里写 `SEARCH_SOURCES_EMPTY`，两次落盘；现在两个键在同一 `persist` 内写完、只发一次快照。桌面 `KV.put` 是全量重写文件，这条同时消掉一次冗余写。
4. **`API_URL` 改入参**：`isSourcesEmpty` / `currentSelection` / `putSourcesForSearch` 不再自己 `KV.get(API_URL)`；调用方 `SearchSourcesState` 传 `ConfigRepository.vodUrl()`，`SearchHelper` 保留自己的读取（它本就需要该值）。

## 14.3 实测

- `settings_gate`：keys=67 / composable_files=122 / **s1 148→134** / **s2 201→187** / s3_complex=2 / s3_unregistered=0 PASS（基线已下调）。
- 搜索域 S1 全部消失：`SearchScreen`、`HomePage`、`SettingsPageHost`、`PreferenceSettingsPage` 只剩 Ui / Playback / Danmu / Home / Theme 域的命中；`SearchSettingsState` 全仓 0 引用。
- 七处单测 0 失败：app 910、core 238 / 238（jvmTest）、source 206、ui 317 / 315（jvmTest）、desktop 521；新增 9 例在两处源集各执行一次。
- `:app:assembleDebug` BUILD SUCCESSFUL（1m10s）。
- 包图：`pkg_cycles` 58 包 / **edges 240→245** / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` edges 242→247，其余同上 —— 无新增互导对、无新环。
- 其余门禁：`ui_layer_gate` hits=0、`udf_gate` r1–r8 全 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0。

## 14.4 负向断言（已落）

- `selectAllRemovesEntryAndEmptyMarker`：全选即删 `SOURCES_FOR_SEARCH`，且不写 `SEARCH_SOURCES_EMPTY`。
- `partialSelectionOnlyAffectsCurrentApi`：改 api-a 的选择不动 api-b 的条目。
- `restoringSelectionClearsEmptyMarker`：从"全不选"恢复后空标记被清掉。
- `blankApiIsIgnored`：空 api 不产生任何写入（计数器为 0）。
- `resultLayoutRoundTripsAcrossReload`：存储编码仍是 `horizontal` / `vertical` 字面量，旧数据可读。

## 14.5 对 P2-2 的前置结论

- `PreferenceSettingsViewModel` 已就位，P2-2/2-3/2-5 只需在同一 VM 上加 flow 与 action，`PreferenceSettingsScreen` 的参数按域逐个追加，不重构已有签名。
- `SettingsViewModel` 已带 `searchSettings` flow，一级设置页后续域按同一形态追加。
- 桌面端（`DesktopPreferencePage` / `DesktopTabPages` / `DesktopSearchController`）改为 `collectAsState()` 收 store 快照后仍能重组；桌面不在判定域，未做强制收敛。
- `app/.../ui/page/SettingsViewModel.kt` 里的 `SettingsState`（缓存大小）会命中 S1 通配符 `*SettingsState`；该文件不含 `@Composable` 故当前不判，若未来在 Composable 里引用需改名。

# 15. P2-2 实施记录：UI/隐私域（2026-11-23）

## 15.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../data/settings/UiSettingsStore.kt` | `UiSettingsSnapshot`（11 字段）+ 11 个 setter + `reload()`；`detailPlayEntryMode` 存 `Int` |
| `shared/core/src/jvmSharedTest/.../settings/UiSettingsStoreTest.kt` | 5 例：默认值、11 键逐一落盘与快照、`DETAIL_PLAY_MODE` ordinal 往返、`DOH_URL` 往返、外部写 `reload` |
| `shared/ui/.../ui/settings/UiSettingsUi.kt` | `UiSettingsUi` + `UiSettingsActions`（11 个 lambda 的聚合，沿用 `SettingsPageActions` 形态） |
| `app/.../ui/settings/UiSettingsUiMapper.kt` | `toUi()`（`DetailPlayEntryMode.from(Int)` 映射）+ `uiSettingsActions()`（唯一含 `UiChange.HistoryChanged` 副作用的位置） |
| `app/.../ui/page/PlaySettingsViewModel.kt` | `musicAutoOpenPage` flow + setter（P2-5 承载 `PlaybackSettingsState`） |
| 扩展现有 VM | `SettingsViewModel`（`uiSettings`/`uiActions`，删两处 `reload()`）、`PreferenceSettingsViewModel`、`HomeViewModel`、`SearchViewModel`（`incognito`）、`DetailViewModel`（`musicAutoOpenPage`）、`CollectViewModel`（`collectColumns`） |
| 删除 `shared/ui/.../ui/settings/UiSettingsState.kt` | 含 `UiSettingsConfig`，仓库内无第二引用 |

## 15.2 与方案的差异

1. **`detailPlayEntryMode` 在 core 存 `Int`**：`DetailPlayEntryMode` 是 ui 枚举，core 不能依赖 ui；映射用既有 `DetailPlayEntryMode.from(Int)`，放在 app 的 mapper 里，未新增映射函数。
2. **`UiSettingsActions` 聚合而非 11 个独立 lambda**：`PreferenceSettingsScreen` 一屏要写 8 个字段，独立参数会让签名不可读；聚合形态与仓库既有 `SettingsPageActions` / `RecordsUiActions` 一致。
3. **`HttpClients` 3 写 3 读改 store**：新增 `net → data.settings` 单向边（R2 允许），包图 edges 245→246，无新环。`initDohSelector` 的越界回落也走 `setDohIndex(0)`，行为与原来一致。
4. **删 `SettingsViewModel` 的两处 `UiSettingsState.reload()`**：这正是 §1.4 的补偿函数，P2-2 迁移后 `uiSettings` 由 store flow 驱动，reload 无意义。
5. **`MainScreen` 复用 `HomeViewModel.uiSettings`**：为读 3 个导航字段新建 VM 不值得，且 `SettingsViewModel.init` 会触发缓存扫描；`RecordsPageHost` 的 `collectColumns` 放 `CollectViewModel`。两者都在同一 `MainActivity` 作用域内。
6. **`DetailScreen` 的 `snapshotFlow` 拆分**：原来在 snapshotFlow 里读 `(playState, enabled)` 再 `filter`；改为 `LaunchedEffect(..., musicAutoOpenPage)` 早退 + snapshotFlow 只观察 playState。开关变 false 时新写法直接退出协程，不再空等，语义一致且更省。

## 15.3 实测

- `settings_gate`：**s1 134→108**（-26）/ **s2 187→159**（-28）/ s3 不变 PASS；基线已下调。
- 七处单测 0 失败：app 910、core **243 / 243**（jvmTest，+5）、source 206、ui 317 / 315、desktop 521。
- `:app:assembleDebug` BUILD SUCCESSFUL（1m18s）。
- 包图：`pkg_cycles` 58 包 / **edges 245→246** / mutual=4 / cyclic=15 / largest=3；`scc_full` 247→248，其余同上。
- 其余门禁全部 PASS（`ui_layer_gate` 0、`udf_gate` 8 条 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0）。

## 15.4 负向断言（已落）

- `settersPersistAndPublishSnapshot`：11 个键逐个断言"KV 值 = 快照值"，防 setter 漏抄字段。
- `detailPlayEntryModeRoundTripsAcrossReload`：`DETAIL_PLAY_MODE` 仍是 ordinal，旧值可读。
- `dohIndexRoundTripsAcrossReload`：`DOH_URL` 仍存索引，未改成 URL 字符串。
- `reloadPicksUpExternalWrite`：外部直写 `INCOGNITO` 后快照不变，`reload()` 才追平（说明正常路径不依赖 reload）。

## 15.5 对 P2-3 的前置结论

- `PreferenceSettingsScreen` 现在同时有 `ui`/`uiActions`、`search`/2 个 lambda，P2-3 继续按域追加 `danmu: DanmuSettingsUi` + `danmuActions`，签名不再膨胀到不可读。
- `DanmuSettingsState.api` 的"写 + 删 `DANMU_API_USE_DEFAULT`"必须保持在一个 `slot.set` 的 `persist` 内（`SettingsSlot` 的契约测试已锁该形态）。
- `DanmuCanvas`（4 处 S1）读的是绘制参数，属于高频重组面，映射成 `DanmuSettingsUi` 时要保持字段原样、不加派生值。

# 16. P2-3 实施记录：弹幕域（2026-11-23）

## 16.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../data/settings/DanmuSettingsStore.kt` | `DanmuSettingsSnapshot`（8 字段，含 `useDefaultApi`）+ 7 个 setter + `reset()` + `reload()`；夹取写在 `transform` 内 |
| `shared/core/src/jvmSharedTest/.../settings/DanmuSettingsStoreTest.kt` | 7 例：默认值、setter 落盘与快照、三个数值键夹取、`setApi` 成对清标记、其它 setter 不清标记、`reset` 只重置 5 项、`reload` 追平外部写 |
| `shared/ui/.../ui/settings/DanmuSettingsUi.kt` | `DanmuSettingsUi`（7 字段）+ `DanmuSettingsActions`（7 个 setter） |
| `shared/ui/.../ui/player/DanmuPalette.kt` | 调色板纯函数 `seededColor(seed)` |
| `shared/ui/.../player/state/PlayerUiState.kt` | 新增 `danmuSettings: DanmuSettingsUi`（`private set`）+ `updateDanmuSettings`；`DanmuSettingSheetState` 加 `settings: () -> DanmuSettingsUi` 与 `actions` |
| `shared/ui/.../ui/player/DanmuCanvas.kt` | 改为 `settings: DanmuSettingsUi` 显式入参，删除对全局单例的读取 |
| `shared/ui/.../ui/player/DanmuSheets.kt` | 读写改走 `sheet.settings()` / `sheet.actions`；重置后重读快照刷新本地滑块 |
| `shared/ui/.../ui/page/PreferenceSettingsPage.kt` | `PreferenceSettingsScreen` 追加 `danmu` / `danmuActions` 参数 |
| `app/.../ui/settings/DanmuSettingsUiMapper.kt` | `toUi()` + `danmuSettingsActions()` |
| `app/.../ui/page/PreferenceSettingsViewModel.kt` | 追加 `danmuSettings` flow 与 `danmuActions` |
| `app/.../ui/page/PageContainerActivity.kt` | 收集并传入弹幕域 |
| `app/.../player/danmu/DanmuLoadController.kt` | 4 处开关读点改快照；`publish()` 同步 `danmuSettings` |
| `app/.../player/controller/VideoPlayerController.kt` | `updateDanmuBtnState()` 同步快照；`updateDanmuSearchBtnState` 不变 |
| `app/.../ui/player/PlayContainerControlListener.kt` | sheet 构造注入 `settings`/`actions`；`onReset` 调 `DanmuSettingsStore.reset()` |
| `app/.../boot/AppBootstrap.kt` | `DanmakuEnv.enabled()` 改快照 |
| `shared/source/.../player/danmu/DanmakuApi.kt` | `enabled` / `isUseDefault` / `getApiUrl` 三处读点改快照，删 `KV`/`KVKeys` import |
| `desktop/.../DesktopDanmuSettingsUi.kt` | 桌面侧同构映射（不能复用 app 的 `internal` mapper） |
| `desktop/.../DesktopRuntime.kt`、`DesktopDanmakuController.kt`、`DesktopPreferencePage.kt`、`DesktopPlayerActions.kt`、`DesktopPipContent.kt` | 改读快照 / `collectAsState()`；`DanmuCanvas` 传 `settings` |
| 删除 `shared/ui/.../util/DanmuSettingsState.kt` | 含 `DanmuSettingsConfig`，全仓 0 引用 |

## 16.2 与方案的差异

1. **`DanmuSettingSheetState` 承载 `settings: () -> DanmuSettingsUi` 而非快照值**：sheet 内的滑块用 `remember` 只在首次组合取值，`reset` 后必须重读才能跟上新快照；函数形式复刻了原 `DanmuSettingsState.config` 的"每次读当前值"语义，同时不引入 Compose 状态耦合。
2. **`onReset` 回调保留，`DanmuSettingsActions` 不含 `reset`**：重置要连带播放器侧副作用（`container.applyDanmuSettings(false)` / `ui.danmuSessionOpen`），这两个宿主逻辑本来就在 `onReset` 里；action 只收敛 7 个纯写入口。
3. **快照新增 `useDefaultApi`**：`DANMU_API_USE_DEFAULT` 全仓只有"读 + 删除"，没有写 `true` 的点（旧版本/外部写入才可能为真）。若不在快照里承载，`DanmakuApi.isUseDefault()` 就仍要 `KV.get`，S2 降不下来；`setApi` 的 `persist` 仍成对 `delete`，`transform` 同步置 `false`。
4. **`reset()` 用 `slot.set` 而非 `slot.reload`**：原实现是"删 5 键 + `load()`"，等价于"5 个渲染项回默认、`open`/`api` 保留"；`reload` 会在锁外多一次全量读，`set` 能把删除与快照归一放在同一临界区（`SettingsSlot` 契约：`transform` 不做 IO）。
5. **`DanmuCanvas` 走参数而非 CompositionLocal**：只有两个调用点（`PlayerSurfaceHost`、`DesktopPipContent`），且弹幕设置是单点消费；CompositionLocal 留给 P3 的主题/玻璃（全 UI 读）更划算。
6. **`PlayerUiState.danmuSettings` 的两处同步点**：`DanmuLoadController.publish()`（sheet 改设置后经 `applySettings` 必然走到）与 `VideoPlayerController.updateDanmuBtnState()`（控制器初始化 / `setHasDanmu`）。没有新增订阅协程，避免在 Controller 里引入生命周期 scope。
7. **原 `randomColor()` 无参版本删除**：全仓 0 调用点，只保留 `seededColor(seed)`。

## 16.3 实测

- `settings_gate`：**s1 108→81**（-27）/ **s2 159→136**（-23）/ s3 不变 PASS；基线已下调。
- 对账：s1 减少 27 = `DanmuSheets` 19 + `DanmuCanvas` 4 + `PreferenceSettingsPage` 4（该文件剩 4 处属播放/主题域）；s2 减少 23 = `DanmuSettingsState` 20 + `DanmakuApi` 3。弹幕键在 `--detail` 中只剩 s3 的键名清单，无命中行。
- 七处单测 0 失败：app 910、core **250 / 250**（jvmTest，+7）、source 206、ui 317 / 315、desktop 521；`:app:assembleDebug` BUILD SUCCESSFUL（1m14s）。
- 包图：`pkg_cycles` 58 包 / **edges 246→254** / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` edges 248→256，其余同上 —— 新增边均为 `X → data.settings`（controller / danmu 加载器 / boot / source / ui.settings mapper）与 `player.state → ui.settings`，无新互导对、无新环。
- 其余门禁全部 PASS（`ui_layer_gate` 0、`udf_gate` 8 条 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0）。

## 16.4 负向断言（已落）

- `setApiClearsDefaultMarkerInOneSet`：改 API 与清 `DANMU_API_USE_DEFAULT` 在同一次 `set` 内，`state` 只发一次新快照。
- `otherSettersKeepDefaultMarker`：改开关 / 行数 / 速度 / 透明度 / 字号 / 随机色**不**清默认标记。
- `numericSettersClampBeforePersisting`：夹取后的值同时进 KV 与快照（上下界各三组）。
- `resetRestoresRenderingDefaultsAndKeepsOpenAndApi`：重置只回 5 个渲染项，`open` 与 `api` 原样保留，且 5 个键在存储中被删除。
- `reloadPicksUpExternalWrite`：外部直写 `DANMU_OPEN` 后快照不变，`reload()` 才追平 —— 正常路径不依赖 reload。

## 16.5 对 P2-4 的前置结论

- `DanmuCanvas` 的参数化范式可复用于播放器高频重组面：配置由 `PlayerUiState` 承载、由非 Composable 侧同步，Composable 不做 store 读取。
- 桌面端 `DesktopDanmuSettingsUi.kt` 是"app 的 internal mapper 不能跨模块"的处置先例；P2-4 的直播域桌面侧按同法补映射，不复用 app 文件。
- 桌面 `DesktopPreferencePage` 已改为 `collectAsState()` 收快照；P2-4 迁 `LiveSettingsState` 时，桌面若需读写直播设置，沿用同一形态（`DesktopPlaySettingsPage` 的本地键仍不并入移动域）。
- 弹幕设置的两处同步点（`publish()` / `updateDanmuBtnState()`）覆盖了"播放器内改设置"与"起播读设置"；**设置页改开关后正在后台播放的实例不会立刻跟随**，属真机走查项（P2 各批同构，直播域迁移时一并验证）。

# 17. P2-4 实施记录：直播域（2026-11-23）

## 17.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../data/settings/LiveSettingsStore.kt` | `LiveSettingsData`（6 字段：`connectTimeoutIndex` + 4 开关 + `groupList: JsonArray`）+ 5 个 setter + `replaceGroupList()`（`LIVE_GROUP_LIST` 唯一写入口）+ `reload()` |
| `shared/core/src/jvmSharedTest/.../settings/LiveSettingsStoreTest.kt` | 6 例：默认值、setter 落盘与快照、单 setter 只写自己的键、`replaceGroupList` 落盘与快照、JSON 跨 `reload` 往返、`reload` 追平外部写 |
| `app/.../ui/LivePlayViewModel.kt` | group 3/4 的 5 处写点改 store setter；group 5 的 `groupList` 改读快照 |
| `app/.../ui/LivePlayActivity.kt` | `settingSource` 的 `connectTimeoutIndex` + 4 个 `switchChecked`、`channelReverse`、`crossGroup` 改读快照；删 `openSettingsSheet()` / `onSettingsInputsChanged()` 两处 `reload()` |
| `app/.../ui/LiveOverlayController.kt` | 时间/网速两个开关的观察面由 `snapshotFlow` 改为收集 `LiveSettingsStore.state`（见 §17.2-1） |
| `app/.../ui/LiveCatchupController.kt` | `KV.get(LIVE_GROUP_LIST)` 改快照；删 `KV` / `KVKeys` / `JsonArray` import |
| `app/.../api/ApiConfig.kt` | 6 处 `LIVE_GROUP_LIST` 写 + 1 处超时档位写 + `liveConnectTimeoutSeconds` 读全部经 store |
| 删除 `shared/ui/.../ui/settings/LiveSettingsState.kt` | 含 `LiveSettingsConfig`，全仓 0 引用；`LiveSettingsSnapshot` / `LiveSettingsRules` / `LiveSettingsSource` 原样保留 |

## 17.2 与方案的差异

1. **`LiveOverlayController` 不能继续用 `snapshotFlow`**：原写法能生效是因为 `LiveSettingsState.config` 是 `mutableStateOf`；store 是 `StateFlow`，`snapshotFlow { store.current.showTime }` 不订阅任何 Compose 快照，**改开关后不会重发**。改为 `state.map { it.showTime }.drop(1).distinctUntilChanged().collect { showTime() }`，保留"首次不触发（起播由 `LiveChannelSourceLoader` 显式调）、之后每次变化触发"的原语义。
2. **数据模型定名 `LiveSettingsData`**：`LiveSettingsSnapshot` 已被 ui 的投影构建器占用（§3.7 要求原样保留），且 `LivePlayActivity` / `LivePlayViewModel` 都在 `osc.ui` 包内，同简名会与同包对象撞车。其余 store 仍沿用 `*Snapshot`。
3. **`LiveCatchupController` 删除 `liveGroups == null` 判断**：store 字段是非空 `JsonArray`；键缺失或解码失败时 `KVCodec.decode` 的 `parsed ?: defaultValue` 已回落到默认值，空值分支由 `size() == 0` 承担。
4. **连接超时倒计时改走 `ApiConfig.liveConnectTimeoutSeconds`**：原式 `(index + 1) * 5000L` 与该属性的 `(index + 1) * 5` 秒等价，避免 Activity 再持一份换算公式。
5. **未新增 UI 模型 / actions**：直播设置 sheet 早已由 `LiveSettingsUi`（纯快照）与 `LiveSettingsActions` 驱动，Composable 侧本来就没有设置对象引用（S1 里直播域为 0）。本批只换 source 实现与写入口。
6. **`groupList` 不做深拷贝**：与 `SearchSettingsStore.sourcesForSearch` 一致，快照持有传入 `replaceGroupList` 的引用；全仓无就地修改该数组的调用点。

## 17.3 实测

- `settings_gate`：**s1 81→81**（直播域本无 S1 命中）/ **s2 136→115**（-21），基线已下调。
- 对账：-21 = `LiveSettingsState` 11 + `ApiConfig` 8 + `LivePlayActivity` 1 + `LiveCatchupController` 1；`--detail` 中已无 `LIVE_*` 的 s1/s2 命中行，仅剩 s3 键名清单（`LIVE_GROUP_LIST` 仍登记在 `KVKeySpec`）。
- 七处单测 0 失败：app 910、core **256 / 256**（jvmTest，+6）、source 206、ui 317 / 315、desktop 521；`:app:assembleDebug` BUILD SUCCESSFUL（54s）。
- 包图：`pkg_cycles` 58 包 / **edges 254（不变）** / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` edges=256，其余同上 —— `app.api`、`app.ui` 在 P2-2/P2-3 已有到 `data.settings` 的边，本批未新增互导对或新环。
- 其余门禁全部 PASS（`ui_layer_gate` 0、`udf_gate` 8 条 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0）。

## 17.4 负向断言（已落）

- `eachSetterWritesOnlyItsOwnKey`：改 `showTime` 只写 `LIVE_SHOW_TIME`，改 `crossGroup` 只写 `LIVE_CROSS_GROUP`（`InMemoryKeyValueStore.writes` 逐条断言）。
- `groupListRoundTripsAcrossReload`：`LIVE_GROUP_LIST` 仍按 `JsonArray` 编码，`reload()` 后旧数据可读。
- `reloadPicksUpExternalWrite`：外部直写 `LIVE_CROSS_GROUP` / `LIVE_GROUP_LIST` 后快照不变，`reload()` 才追平 —— 正常路径不依赖 reload。
- 删除 `LiveSettingsState` 后全仓编译通过，即"0 残留引用"的编译期断言。

## 17.5 对 P2-5 的前置结论

- 播放/字幕域是最大一批（`PlaybackSettingsState` 35 + `SubtitleHelper` 13 + `app/player/**` 28）。`SubtitleHelper` 在 `app/util`，迁移时按 R1 处理：`util` 及其子包不得 import store，字幕键写点全部上移到 app 层。
- §17.2-1 的教训通用：凡原先靠 `mutableStateOf` + `snapshotFlow` 观察的设置项，改 `StateFlow` 后必须换 `flow.map{}.drop(1)` 或 `collectAsState`，否则表现为"设置改了不生效"且无任何报错 —— P2-5 的字幕样式/时延观察面要逐个核对。
- 直播域的两条链路（`settingSource` 读快照、VM 写 store）已覆盖"打开 sheet 读到最新值"与"改完立即重绘选中态"；两处 `reload()` 删除后不再依赖补偿。真机走查项：设置 sheet 内改开关后，正在播放的实例的左上角时间/网速浮层应即时跟随。

# 18. P2-5 实施记录：播放/字幕域（2026-11-23）

## 18.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../data/settings/PlaybackSettingsStore.kt` | `PlaybackSettingsSnapshot`（16 字段）+ 16 个 setter + `normalizePlayType()` + `reload()` |
| `shared/core/.../data/settings/SubtitleSettingsStore.kt` | `SubtitleSettingsSnapshot`（5 字段，`textSize: Int?` 空值=自动）+ 5 个 setter + `reset()` + `reload()`；`textSizeOr(autoSize)` |
| `shared/core/src/jvmSharedTest/.../settings/PlaybackSettingsStoreTest.kt` | 7 例：默认值、逐键单写、全量落盘与快照、归一化三条（缺键 / 合法值 2 与 13 / 非法值 0·1·3·12·14）、`reload` 追平 |
| `shared/core/src/jvmSharedTest/.../settings/SubtitleSettingsStoreTest.kt` | 7 例：默认值、逐键单写、`textSizeOr` 回落、`reset` 删 5 键并回默认、`textSize=0` 与未设置的区分、`reload` 追平 |
| `shared/ui/.../ui/settings/PlaybackSettingsUi.kt` | `PlaybackSettingsUi`（15 字段）+ `PlaybackSettingsActions`（14 个 setter） |
| `shared/ui/.../ui/settings/SubtitleSettingsUi.kt` | `SubtitleSettingsUi`（5 字段）+ `SubtitleSettingsActions`（5 个 setter） |
| `shared/ui/.../player/state/PlayerUiState.kt` | `SubtitleSheetState` 追加 `settings: () -> SubtitleSettingsUi` 与 `actions`（默认值保证既有构造点不受影响） |
| `shared/ui/.../ui/page/PlaySettingsPage.kt` | 改接 `settings` / `actions`；渲染选择与隧道开关的联动下沉到 app actions |
| `shared/ui/.../ui/page/PreferenceSettingsPage.kt` | 追加 `playback` / `playbackActions`，只保留 `autoSwitchLine` 与 `bufferTimes` |
| `shared/ui/.../ui/platform/PlaySettingsPort.kt` | 删 `onPrewarmChanged`，只留 4 个只读命名函数 |
| `app/.../ui/settings/PlaybackSettingsUiMapper.kt` | `toUi()`（`Anime4kTier.byName` 归一、枚举名不落 core）+ `playbackSettingsActions()`（渲染↔隧道联动） |
| `app/.../ui/settings/SubtitleSettingsUiMapper.kt` | `toUi()` + `subtitleSettingsActions()` |
| `app/.../ui/page/PlaySettingsViewModel.kt` / `PreferenceSettingsViewModel.kt` | 追加 `playbackSettings` flow 与 `playbackActions` |
| `app/.../ui/PageContainerActivity.kt` | 两条路由收集并传参 |
| `app/.../ui/player/PlayContainerSubtitles.kt` | 字幕 5 键读写改 `SubtitleSettingsStore`；sheet 注入 `settings` / `actions`；删 `reloadSubtitleTextStyle()` 调用 |
| `app/.../ui/player/SubtitleSheets.kt` | 读写改 `sheet.settings()` / `sheet.actions`；exo 档位与位置每次点按重读快照 |
| `app/.../util/SubtitleHelper.kt` | 只保留 `subtitleTextAutoSize`（去 KV 后才满足 R1） |
| `app/.../base/App.kt` | `initParams` 的 4 处 `PLAY_TYPE` 改 `PlaybackSettingsStore.normalizePlayType()`（`PLAYER_IS_LIVE` 保留 KV 直写，非设置键） |
| `app/.../boot/AppBootstrap.kt` | 退役 `onPrewarmChanged` 安装，改 `installSettingsEffects()` 订阅 `kernelPrewarm`（`Dispatchers.Main.immediate` 专用 scope） |
| 12 个 `app/player/**` 消费方 | `BasePlayerView` / `ExoPlayer` / `KernelConfigApplier` / `LivePlayerManager` / `PlaybackConfigDelegate` / `PlaybackEngine` / `PlaybackRetryDelegate` / `PlaybackService` / `PreloadManagerHolder` / `InfoOsdText` / `PlayerCache` / `VideoGestureActionsImpl` 全改读快照 |
| `PlayerConfigDelegate` / `DefaultSubtitleEngine` / `VideoPlayerController` | anime4k 面板写入、内置字幕时延、字幕字号改读快照 |
| 删除 `shared/ui/.../player/state/PlaybackSettingsState.kt` | 含 `PlaybackSettingsConfig`，全仓 0 引用 |

## 18.2 与方案的差异

1. **`subtitleTextStyle` 归 `SubtitleSettingsStore`**，不留在播放 store：5 个字幕键同源，`PlayContainerSubtitles` 不再跨域取字幕样式；`PlaybackSettingsSnapshot` 因此是 16 字段而非原 17。
2. **`textSize` 建模为 `Int?`（null = 自动）**：原实现是 `KV.get(SUBTITLE_TEXT_SIZE, autoSize)`，键缺失时回落到屏幕自适应。若把平台自适应值塞进 core 当默认（R7 的写法），`reset()` 后就无法再回落到"按屏幕算"，故改为空值语义 + `textSizeOr(autoSize)`，屏幕值由调用点传入。
3. **`onPrewarmChanged` 退役改 `SettingsEffects`**：`PlaybackService.ensurePrewarmed` 会在调用线程构建 `PlaybackEngine`（含 View），因此订阅必须跑在 `Dispatchers.Main.immediate`；放进 `AppBootstrap.scope`（IO）会踩 Looper。`drop(1)` 保留"启动不触发、之后每次变化触发"的原语义。
4. **渲染↔隧道联动留在 app 的 actions**（`setPlayRender` 清隧道、`setPlayTunnel` 拉回 Surface）：联动是两次独立落盘，顺序与旧实现逐字一致；下沉到 `persist` 需要锁外读旧值（违反 §13.2 的"锁内原子读改写"），故不下沉。
5. **`SubtitleHelper` 只留纯函数**：`util` 不 import store，`util ↔ data.settings` 环未形成（包图无新互导对）；`textSize` / `textStyle` / `timeDelay` / `exoScale` / `exoPosition` 的写点全部上移到 app 层。
6. **`SubtitleSheets` 的 exo 档位/位置每次点按重读 `sheet.settings()`**：旧实现每次读 KV，若改成读组合期快照，连点"+"会原地踏步（与 §17.2-1 的 `snapshotFlow` 坑同类）。非 exo 字号沿用本地 `sizeText`，与旧实现一致。
7. **`anime4kTier` 在 core 存原始字符串（默认 `"Standard"`）**：`Anime4kTier` 带 `StringResource`，core 不能依赖；归一化 `Anime4kTier.byName()` 移到 app mapper，播放侧原本就用 `byName` 兜底。
8. **顺带收掉 P2-2 遗留**：`VideoGestureActionsImpl` 的 `LONG_PRESS_SPEED` 直读改 `UiSettingsStore.current`。它属 `app/player/**` 的 28 处之一，不顺手改则 S2 无法降到纯 P2-6/P3 面。

## 18.3 实测

- `settings_gate`：**s1 81→60**（-21 = `PlaySettingsPage` 17 + `PreferenceSettingsPage` 4）/ **s2 115→35**（-80 = `PlaybackSettingsState` 35 + `app/player/**` 28 + `SubtitleHelper` 13 + `App.initParams` 4）/ s3 不变 PASS；基线已下调。
- 剩余 s2 35 = `AppThemeState` 10 + `LiquidGlassState` 12 + `Anime4kSettings` 5 + `HomeSettings` 2 + `MusicSettings` 2 + `HistoryRepository` 1 + `GestureHelper` 1 + `HistoryHelper` 1 + `HistoryMerge` 1 —— 即 P2-6 与 P3 的合面。
- 剩余 s1 60 = `ThemeSettingsPage` 21、`HomePage` 9、`MainScreen` 5、`SearchSettingsSheet` 5、`DetailScreen` 4、`DetailHero` 4、`GlassTopBar` 3、`MusicPlayerScreen` 3、`Theme.kt` 2、`EdgeToEdgeTopBar` 2、`ThemeEdgeToEdge` 1、`PlatformColorScheme.jvm` 1。
- 七处单测 0 失败：app 910、core **270 / 270**（jvmTest，+14）、source 206、ui 317 / 315、desktop 521；`:app:assembleDebug` BUILD SUCCESSFUL（54s）。
- 包图：`pkg_cycles` 58 包 / **edges 254→256** / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` edges 256→258，其余同上 —— 新增边为 `app.player.controller → data.settings` 与 `app.player.engine → data.settings`（同方向边已存在于其它 app 包），无新互导对、无新环。
- 其余门禁：`ui_layer_gate` hits=0、`udf_gate` r1–r8 全 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0（字幕/播放文案无新增）。

## 18.4 负向断言（已落）

- `eachSetterWritesOnlyItsOwnKey`（播放 16 键 / 字幕 5 键各一份）：改解码方式不写渲染与缓存键，改字幕样式不写时延键 —— §8.2-2 与 §8.2-7 的"互不影响"。
- `normalizePlayTypeKeepsSupportedValues` / `normalizePlayTypeRewritesUnsupportedValues`：合法值（2、13）不产生任何落盘，非法值（0、1、3、12、14）才写 —— 锁住"启动归一化不额外写盘"（§1.8 / R6）。
- `resetDeletesAllFiveKeysAndRestoresDefaults`：重置只删 5 个字幕键、且只回默认值，不触碰弹幕设置 —— §8.2-7。
- `textSizeRoundTripsAcrossReload`：`textSize=0` 与"未设置"在存储层可区分（前者读回 0，后者读回 null 回落到自适应）—— 防把空值语义写成 0。
- `reloadPicksUpExternalWrite`（两域各一）：外部直写键后快照不变，`reload()` 才追平 —— 正常路径不依赖 reload。

## 18.5 对 P2-6 的前置结论

- 剩余面很集中：`HomeSettings`（2）+ `MusicSettings`（2）+ `Anime4kSettings`（5）三个对象，外加历史域 4 处消费点（`HistoryRepository` / `HistoryHelper` / `HistoryMerge` / `GestureHelper`）。P2-6 只剩"三个 store + 首页/搜索 sheet 的 UI 模型"，`SearchSettingsSheet` 的 5 处 S1 会在 `HomeSettings.layout` 迁移后归零。
- `Anime4kSettings` 的 `enabled()` / `deblur()` 与 `PlaybackSettingsStore` 的 `anime4kEnabled` / `anime4kDeblur` 是同两个键的两个读源。P2-5 已让写入方统一走 store（KV 同步写），读侧留待 P2-6 收口；`Anime4kTier.current()` 同理。**P2-6 迁 `Anime4kSettings` 时必须删掉 `sharpenCached` 的 `@Volatile` 缓存**，改读快照，否则会留下第三份真源。
- `PlaySettingsPort` 已只剩只读命名函数；`SettingsEffects` 的位置（`AppBootstrap.installSettingsEffects`，Main.immediate）是后续"设置变更触发副作用"的统一落点，P3 的主题/玻璃若要触发重建也放这里。
- 真机走查项（本批新增）：字幕面板改字号/样式/时延/Exo 档位与位置后即时生效；字幕重置五项回默认且不影响弹幕；设置页关内核预热后不再起预热服务、打开后立即生效；隧道开关与渲染选择互相拉齐。

# 19. P2-6 实施记录：首页/音乐/Anime4k 与历史域读点（2026-11-23）

## 19.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../util/HomeLayout.kt` | `HomeLayout` 枚举 + `VALUE_LAYOUT_*` 字面量 + `resolveHomeLayoutVertical`（原 `HomeSettings` 的顶层常量与纯函数原样搬入，`TABLET_MIN_WIDTH_DP` 不变） |
| `shared/core/.../data/settings/HomeSettingsStore.kt` | `HomeSettingsSnapshot`（1 字段 `layout`）+ `setLayout` + `reload`；默认值在 `load()` 里按 `PlatformEnv.smallestWidthDp` 算一次（R7） |
| `shared/core/.../data/settings/MusicSettingsStore.kt` | `MusicSettingsSnapshot`（`playMode: String`）+ `setPlayMode` + `reload` |
| `shared/core/.../data/settings/PlaybackSettingsStore.kt` | 追加 `anime4kSharpen`（17 字段）与 `setAnime4kSharpen`：`transform` 内夹 0..1，`load` 也夹 |
| `shared/core/src/jvmSharedTest/.../settings/HomeSettingsStoreTest.kt` | 4 例：默认回落、字面量落盘与快照、跨 `reload` 往返、`reload` 追平外部写 |
| `shared/core/src/jvmSharedTest/.../settings/MusicSettingsStoreTest.kt` | 3 例：空存储、单键落盘、`reload` 追平 |
| `shared/core/src/jvmSharedTest/.../settings/IncognitoSearchHistoryTest.kt` | 2 例：隐身后写搜索历史不落盘、退出隐身才落盘 |
| `shared/core/src/jvmSharedTest/.../settings/PlaybackSettingsStoreTest.kt` | 扩展：`ANIME4K_SHARPEN` 单写 / 落盘 / 写入夹取 / 载入夹取（7 → 9 例） |
| 删除 `util/HomeSettings.kt`、`util/MusicSettings.kt`、`util/GestureHelper.kt` | 三个无 State/Store 词素的旧单例，全仓 0 残留引用 |
| `util/HistoryHelper.kt` | 删 `isIncognito()`；`setSearchHistory(title, incognito)` 由调用方传快照值，守卫仍在 util 内 |
| `util/HistoryMerge.kt` | 删 `isEnabled()`，只留纯函数 |
| `data/HistoryRepository.kt` | `HISTORY_MERGE` / `HISTORY_NUM` / `INCOGNITO` 三个读点改 store 快照 |
| `data/WatchProgressStore.kt`、`PlaybackProgress.kt`、`EpisodeTotals.kt` | 5 + 2 + 2 处 incognito 判定改 `UiSettingsStore.current.incognito` |
| `app/.../ui/page/HomeViewModel.kt` | 新增 `homeLayout: StateFlow<HomeLayout>` 与 `setHomeLayout`；5 处布局判定改快照 |
| `app/.../ui/page/HomePage.kt` | 收 VM 的 flow；搜索设置 sheet 传 `homeLayout` / `onHomeLayoutChange` |
| `app/.../ui/page/MainScreen.kt` | 顶部收集 `homeLayout`，替换玻璃导航分支里的条件性 `layoutFlow` |
| `shared/ui/.../ui/components/SearchSettingsSheet.kt` | 新增 `homeLayout` / `onHomeLayoutChange` 参数（带默认值，桌面不渲染该控件） |
| `app/.../ui/MusicPlayerViewModel.kt` | `initPlayMode` / `cyclePlayMode` 改 `MusicSettingsStore` |
| `app/.../player/effect/PictureEffects.kt` | 9 处 `Anime4kSettings.*` 改 `PlaybackSettingsStore.current`；tier 改 `Anime4kTier.byName(快照)` |
| `app/.../player/effect/anime4k/Anime4kChainProgram.kt` | sharpen / deblur 改快照（不再每次 `KV.get`） |
| `app/.../player/controller/PlayerConfigDelegate.kt` | 锐化初值改快照 |
| `shared/ui/.../player/effect/anime4k/Anime4kSettings.kt` | 删 `object Anime4kSettings`（含 `@Volatile sharpenCached`）与 `Anime4kTier.current()` |
| app / desktop 的 incognito 与手势调用点 | `PlayContainer`、`FollowingViewModel`、`DetailViewModel`、`PreloadCoordinator`、`PlaybackProgressTracker`、`ComposeLiveController`、`VideoGestureActionsImpl`、`SearchViewModel`、`DesktopPlaybackSession`、`DesktopLibraryController`、`DesktopDetailController`、`DesktopSearchController` |

## 19.2 与方案的差异

1. **`HomeLayout` 落 `util`、不做 Ui 包装**：与 P2-1 的 `SearchLayout` 同形。单枚举再包一层 `HomeSettingsUi` 没有收益，`HomeViewModel.homeLayout` 直接暴露 `StateFlow<HomeLayout>`；Composable 只 import `util.HomeLayout`，不触 `ui_layer_gate` 的 5 个下层包，也不入 `settings_gate` 符号集。原 `layoutFlow` 的公开形态因此原样保留，`HomePage` 的 `LaunchedEffect(homeLayout)` 不用改结构。
2. **Anime4k 不新建 store**：`ANIME4K_ENABLED` / `DEBLUR` / `TIER` 在 P2-5 已进 `PlaybackSettingsStore`，本批只补 `anime4kSharpen`。§18.5 要求的"必须删 `sharpenCached` 的 `@Volatile` 缓存"通过改读快照落地，同时删掉 `Anime4kTier.current()`（唯一按 KV 读档位的入口）。
3. **`HISTORY_NUM` / `HISTORY_MERGE` 不另建 store**：P2-1 已把两者放进 `SearchSettingsStore`（`historyNumIndex` / `historyMerge`），`HistoryRepository` 与桌面列表直接读快照，避免同一键出现第二真源。
4. **`HistoryHelper.setSearchHistory` 改显式入参**：`util` 不得 import store（R1），守卫保留为 `if (incognito) return`，两个调用方（`SearchViewModel` / `DesktopSearchController`）传 `UiSettingsStore.current.incognito`。不把守卫挪给调用方，是为了漏传时仍然"宁可不写"。
5. **`SearchSettingsSheet` 新参数带默认值**：桌面 wrapper（`showPosterStyle = false`）本来就不渲染海报样式段，故不传；移动端 `HomePage` 显式传入。默认值只作为"该控件不渲染"的兜底，不构成第二写入口。
6. **`MainScreen` 的 `homeLayout` 提到顶部收集**：原写法在 `if (liquidGlassEnabled)` 里条件调用 `collectAsStateWithLifecycle`；提到顶部后无条件订阅一路 flow，顺带消掉条件性收集（`HomePage` 侧本来就要这一路）。
7. **桌面顺带收口**：`DesktopLibraryController` 的两处 `KV.get(HISTORY_NUM)` 与四处 incognito 判定一并改快照（桌面不在判定域，但同批改动避免留下第二读源）。

## 19.3 实测

- `settings_gate`：**s1 60→46**（-14 = `HomePage` 6 + `SearchSettingsSheet` 5 + `MainScreen` 3）/ **s2 35→22**（-13 = `HistoryRepository` 1 + `GestureHelper` 1 + `HistoryHelper` 1 + `HistoryMerge` 1 + `HomeSettings` 2 + `MusicSettings` 2 + `Anime4kSettings` 5）；s3 不变，基线已下调。
- 剩余 s1 46 / s2 22 全是 P3 面：`AppThemeState` 10 + `LiquidGlassState` 12 及其 Composable 读点（`DetailScreen` 4、`DetailHero` 4、`MusicPlayerScreen` 3、`HomePage` 3、`GlassTopBar` 3、`MainScreen` 2、`EdgeToEdgeTopBar` 2、`Theme.kt` 2、`ThemeEdgeToEdge` 1、`PlatformColorScheme.jvm` 1 等）。
- 七处单测 0 失败：app 910、core **281 / 281**（jvmTest，+11）、source 206、ui 317 / 315、desktop 521。
- `:app:assembleDebug` BUILD SUCCESSFUL（2m15s）；`:desktop:compileKotlin` BUILD SUCCESSFUL（1m11s）。
- 包图：`pkg_cycles` 58 包 / **edges 256→259** / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` 258→261，其余同上 —— 新增边为 `osc.data → data.settings` 与 `app.player.effect(.*) → data.settings`；`util` 仍未 import store，`util ↔ data.settings` 环未形成。
- 其余门禁全部 PASS（`ui_layer_gate` hits=0、`udf_gate` 8 条 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0）。

## 19.4 负向断言（已落）

- `setLayoutPersistsStoredLiteralAndPublishes`：改首页布局只写 `HOME_LAYOUT`，存储仍是 `horizontal` / `vertical` 字面量（旧值可读）。
- `setPlayModePersistsAndPublishes`：音乐模式只写 `MUSIC_PLAY_MODE`。
- `anime4kSharpenClampsToUnitRange` / `storedSharpenIsClampedOnLoad`：写入与载入都夹到 0..1；`eachSetterWritesOnlyItsOwnKey` 同时锁住"改 `ANIME4K_ENABLED` / `DEBLUR` 不写 `ANIME4K_SHARPEN`"。
- `incognitoSkipsSearchHistoryWrite` / `visibleModeWritesSearchHistory`：隐身后写搜索历史不落盘，退出隐身才写 —— §8.2 的隐身红线。
- `reloadPicksUpExternalWrite`（两个新 store 各一）：外部直写后快照不变，`reload()` 才追平 —— 正常路径不依赖 reload。
- 删除 `HomeSettings` / `MusicSettings` / `GestureHelper` / `Anime4kSettings` 后全仓编译通过，即"0 残留引用"的编译期断言。

## 19.5 对 P3 的前置结论

- 剩余面只有主题与玻璃：`AppThemeState` 10 + `LiquidGlassState` 12 处 KV，加它们的 Composable 读点。P3 拆成 `ThemeSettingsStore` / `GlassSettingsStore` 后由 `*SettingsStore` 通配符接管，`settings_gate` 的两个过渡名可删。
- §17.2-1 的教训继续适用：主题/玻璃现在是 `mutableStateOf`（Compose 快照），切到 `StateFlow` 后，所有用 `snapshotFlow` 观察它们的位置必须一并换 `state.map{}.drop(1)` 或 `collectAsState`，否则表现为"改了不生效且无任何报错"。
- 真机走查项（本批新增）：首页横向/纵向切换后顶栏 scrim、海报样式段、排序方向同步；纵向布局下胶囊导航遮罩不出现；音乐播放模式重启后保留；Anime4K 锐化滑块即时生效且被夹在 0..1；隐身开关切换后搜索历史、观看进度、历史列表同时停止写入；直播/播放域名下 HistoryHelper 的搜索历史语义不变。

# 20. P3 实施记录：主题/玻璃域（2026-11-23）

## 20.1 交付物

| 文件 | 内容 |
| --- | --- |
| `shared/core/.../data/settings/ThemeSettingsStore.kt` | `ThemeSettingsSnapshot`（5 字段：source / mode / seedArgb / styleName / pureBlack）+ 5 个 setter + `isDark(systemDark)` + `reload()`；`styleName` 存原始字符串，`""` 表示未设置 |
| `shared/core/.../data/settings/GlassSettingsStore.kt` | `GlassSettingsSnapshot`（6 字段）+ 6 个 setter + `restoreDefaults()`（一次 `set` 内写 4 键）+ `reload()`；数值在 `transform`/`load` 两处夹取 |
| `shared/core/.../util/ThemeMode.kt` | `ThemeSource` / `ThemeMode`（原 `ui.theme.ThemeConfig.kt` 迁入）+ `DefaultThemeSeedArgb`（原 `DefaultSeedArgb`） |
| `shared/core/.../util/LiquidGlassSpec.kt` | 4 个默认值 + 3 个区间，store 夹取与设置页滑块共用同一份 |
| `shared/core/src/commonMain/.../util/LiquidGlassDefaults.kt` + `androidMain` / `jvmMain` actual | `liquidGlassDefaultEnabled` 从 `shared/ui` 迁入 core（android true / 桌面 false），store 默认值可用 |
| `shared/ui/.../theme/ThemeScheme.kt` | 纯函数：`ThemeConfig.isDark` / `resolveThemeScheme` / `customScheme` / `previewThemeScheme`（含两个 scheme 缓存），原 `AppThemeState` 的计算面 |
| `shared/ui/.../theme/ThemeConfig.kt` | 只留 `ThemeConfig` + `DefaultPaletteStyle` + `DefaultThemeConfig` + `paletteStyleByName`（原 `valueOf` + `runCatching` 的等价纯函数） |
| `shared/ui/.../theme/Theme.kt` | 新增 `LocalThemeConfig` / `LocalGlassConfig`；`AVBoxTheme(config, glassConfig, …)` 默认取 local，并在内部 `CompositionLocalProvider` 下发 |
| `shared/ui/.../theme/LiquidGlassConfig.kt` | 新增 `DefaultGlassConfig`（平台默认 + 规格默认） |
| `shared/ui/.../theme/ThemeConfig.android.kt` | `ThemeConfig.windowSurfaceArgb(context)`（原 `AppThemeState.windowSurfaceArgb`） |
| `shared/ui/.../settings/ThemeSettingsUi.kt` | `ThemeSettingsActions`（5 个 setter）+ `GlassSettingsActions`（6 个 setter + `restoreDefaults`） |
| `shared/ui/.../page/ThemeSettingsPage.kt` | 改接 `theme: ThemeConfig` / `themeActions` / `glass: LiquidGlassConfig` / `glassActions`，内部零全局单例、零 KV |
| `shared/ui/.../components/GlassTopBar.kt`、`EdgeToEdgeTopBar.kt` | 读 `LocalGlassConfig.current` |
| `shared/ui/.../DetailHero.kt` | 读 `LocalThemeConfig.current` + `customScheme` |
| 删除 `AppThemeState.kt` / `LiquidGlassState.kt` / `AppThemeState.android.kt` / `GlassDefaults*.kt` | 全仓 0 残留引用 |
| `app/.../ui/settings/ThemeSettingsUiMapper.kt` | `toUi()`（两个接收者）+ actions 聚合 + `ThemeSettingsFlows`（`Flow<ThemeConfig>` / `Flow<LiquidGlassConfig>`，object 内只建一次，避免重组时重建流） |
| `app/.../ui/settings/AppThemeHost.kt` | **组合根适配器**：收集两条 flow → `AVBoxTheme`；Composable 侧不出现 store 符号 |
| `app/.../ui/page/ThemeSettingsViewModel.kt` | `theme` / `glass` StateFlow + `themeActions` / `glassActions` |
| `app/.../ui/EdgeToEdgeSetup.kt` | `ComponentActivity.enableTransparentEdgeToEdge()` 收 `ThemeSettingsStore.current.toUi()` 算窗口底色 |
| 7 个 Activity（Main / PageContainer / Detail / LivePlay / MusicPlayer / ConfigManage / PartitionList）+ `PlayerSurfaceHost` | 根节点由 `AVBoxTheme{}` 换 `AppThemeHost{}` |
| `app/.../ui/page/{HomePage,MainScreen,DetailScreen}.kt`、`ui/music/MusicPlayerScreen.kt` | 改读 `LocalThemeConfig` / `LocalGlassConfig` |
| `desktop/.../DesktopThemeHost.kt` | 桌面组合根 + `DesktopThemeSettingsPage` + 本地映射（跨模块不能复用 app 的 `internal` mapper） |
| `desktop/{Main,DesktopPipWindow,DesktopApp,DesktopDetailPage,DesktopNavigation}.kt` | 两个窗口根换 `DesktopThemeHost`；玻璃读 local；设置页换桌面包装 |
| `shared/core/src/jvmSharedTest/.../settings/{ThemeSettingsStoreTest,GlassSettingsStoreTest}.kt` | 6 + 6 例 |
| `shared/ui/src/jvmSharedTest/.../theme/ThemeConfigMappingTest.kt` | 5 例（风格串映射、未知/空回落、明暗映射） |

## 20.2 与方案的差异

1. **`ThemeSource` / `ThemeMode` / `DefaultThemeSeedArgb` 落 `util` 而不是 `data.settings`**：`ThemeSettingsPage` 是 Composable，`ui_layer_gate` 禁止其 import `osc.data.*`；`util` 是既有白名单方向（同 `HomeLayout`）。
2. **`styleName` 在 core 存空串而非默认风格名**：core 不能依赖 `PaletteStyle`，把 `"TonalSpot"` 写死等于让 core 认识 ui 枚举名。空串语义与原 `KV.get(THEME_PALETTE_STYLE, "")` 完全一致，映射 `paletteStyleByName("")` → `DefaultPaletteStyle`。
3. **`liquidGlassDefaultEnabled` 由 `shared/ui` 迁到 `shared/core`（expect/actual）**：store 的 `load()` 需要平台默认（android 开 / 桌面关）。放 `PlatformEnv` 会动 3 个实现与测试桩，改 expect/actual 更小。**注意 `jvmSharedMain` 通过 `dependsOn(commonMain)` 引用 expect，由 android/jvm 两个叶子源集各自 actual**。
4. **`AVBoxTheme` 的默认参数取 `LocalThemeConfig.current` / `LocalGlassConfig.current`**：嵌套/内层调用（`CastSheet`、`DesktopApp`、Preview）自动继承上层配置，不必逐处改签名；真正的根由 `AppThemeHost` / `DesktopThemeHost` 用 store 快照喂。
5. **组合根适配器 `AppThemeHost` 落 `ui.settings` 包，不落 `ui.theme`**：`ui/settings` 的 mapper 必须 import `ui.theme`（`ThemeConfig`/`LiquidGlassConfig`/`paletteStyleByName`），若 Host 留在 `ui.theme` 且 import `ui.settings.ThemeSettingsFlows`，就形成 `ui.settings ↔ ui.theme` 互导对（实测 `mutual 4→5`、`cyclic 15→17`）。同理 `enableTransparentEdgeToEdge`（原 `ui/theme/ThemeEdgeToEdge.kt`，需要 `ui.settings.toUi`）迁到 `osc.ui` 包（父子包不计边）。**依赖方向固定为 `ui.settings → ui.theme`**。
6. **`AppThemeHost` 直接读 `ThemeSettingsFlows` 而不是逐 Activity 传 flow**：7 个 Activity + 播放器根各写两行易漏（漏了就是"主题不生效且无报错"，同 §17.2-1 的坑）。所有 `AVBoxTheme{}` 根都收敛到一个适配器文件，store 依赖只有这一处。
7. **`enableTransparentEdgeToEdge` 保留无参形态**：预拆分到 `ThemePreviews.kt`，助手文件不再含 `@Composable`，因此可以合法读 store（否则它会被 S1 判成"Composable 直连设置对象"）。
8. **`ThemeSettingsFlows` 用 object 缓存两条 flow**：`state.map{}` 放在 Composable 体内会在每次重组重建流，`collectAsState` 随之重启收集；用 object 静态初始化只建一次。
9. **桌面 `DesktopThemeHost` 同时承载设置页适配**：`DesktopNavigation` 里 `ThemeSettingsScreen(...)` 需要 4 个参数，桌面不能复用 app 的 `internal` mapper，按 §16.1 先例补本地映射（`DesktopDanmuSettingsUi` 同形）。

## 20.3 实测

- `settings_gate`：**s1 46→0**、**s2 22→0**（`keys=67 composable_files=123 s3_complex=2 s3_unregistered=0`）；基线已下调至 0/0。过渡名 `AppThemeState` / `LiquidGlassState` 与三个无后缀旧单例已从仓库清零（§19.5 承诺的"过渡名可删"）；S1 符号集仍保留这 5 个旧名，防止旧名回归时门禁失明（2026-11-24 审查 P1-2），`SKILL.md` 口径同步更新。
- 七处单测 0 失败：app 910、core **293 / 293**（jvmTest，+12 = 主题 6 + 玻璃 6）、source 206、ui **322 / 320**（jvmTest，+5 映射用例）、desktop 521。
- `:app:assembleDebug` BUILD SUCCESSFUL（57s）；`:desktop:compileKotlin` 与四模块联合编译 BUILD SUCCESSFUL（58s）。
- 包图：`pkg_cycles` 58 包 / **edges 259→260** / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` 261→262，其余同上 —— 新增边是 `ui.settings → ui.theme`，互导对与环簇回到 P2-6 基线。
- 其余门禁全部 PASS（`ui_layer_gate` hits=0（composable_files 122→123，新增 `AppThemeHost`）、`udf_gate` 8 条 0/0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0）。

## 20.4 负向断言（已落）

- `eachSetterWritesOnlyItsOwnKey`（主题 5 键 / 玻璃 6 键各一）：改主题来源不动模式与种子；改模糊不动失真与透明度 —— 逐键比对 `InMemoryKeyValueStore.writes`。
- `restoreDefaultsOnlyTouchesFourRenderingKeys`：重置玻璃只写 `BLUR` / `DISTORTION` / `TRANSLUCENCY` / `DISPERSION` 四键，`NAVBAR` / `CONTROLS` 原样保留（§8.2-8）。
- `numericSettersClampBeforePersisting` / `storedValuesAreClampedOnLoad`：模糊/失真是 0..40、0..30，透明度 0..1，写入与载入都夹；落盘值与快照一致。
- `styleNameRoundTripsAcrossReload` + `storedStyleNameResolvesToPaletteStyle`：存储仍是 `PaletteStyle.name` 字面量，旧数据可读；未知/空串回落默认风格。
- `isDarkFollowsStoredMode` / `explicitModeOverridesSystemTheme`：模式映射（跟随系统 / 强制浅色 / 强制深色）逐条锁定。
- `reloadPicksUpExternalWrite`（两域各一）：外部直写后快照不变，`reload()` 才追平 —— 正常路径不依赖 reload。
- 删除 `AppThemeState` / `LiquidGlassState` 后全仓编译通过，即"0 残留引用"的编译期断言；`settings_gate` s1/s2 双零即"Composable 不再引用设置对象、设置键写点只在 `data.settings`"的静态断言。

## 20.5 对 P4 / P5 的前置结论

- **P4（桌面一致性）只剩可选面**：桌面两个窗口根已走 `DesktopThemeHost`（读同一批键），`DesktopThemeSettingsPage` 已能读写主题/玻璃；`DESKTOP_SUBTITLE_*` / `DESKTOP_BUFFER_MB` / `DESKTOP_HWDEC` 仍属桌面本地键，按 §5-P4 不并入移动域。
- **P5（收尾）待办**：①`udf_gate` r3 扩到 `XxxStore.<prop> =` 形态（本批已无此写法，扩口径应为 0）；②`reload()` 仍保留在 10 个 store 上（无正常路径调用，仅内存桩单测在用），按 §5-P5 评估是否整体删除；③`ui/settings/SettingsLinks` 等纯导航常量属 UI 常量、不属设置域，不再动。
- **真机走查项（本批新增）**：设置 tab → 主题页改来源/模式/种子/风格/纯黑后全局即时重绘；改玻璃开关与三个滑块后导航胶囊与顶栏玻璃同步，重置只回 4 项、不动导航/控件开关；首页/详情/音乐页的海报取色仍跟随主题；播放器浮层（`PlayerSurfaceHost`）主题正确、切主题返回后不闪默认色；桌面主窗口与 PiP 小窗主题一致；重启后 11 个键全部回读正确。

# 21. P4 实施记录：桌面字幕键归位（2026-11-24）

## 21.1 交付物

| 文件 | 内容 |
| --- | --- |
| `desktop/.../DesktopSubtitleSettings.kt` | `delayMs()` / `setDelayMs()` / `style()` / `setStyle()` 改走 `SubtitleSettingsStore`（快照读 + setter 写）；`reset()` 的 `SUBTITLE_TIME_DELAY` / `SUBTITLE_TEXT_STYLE` 从「删键」改为「写默认值 0」 |
| `desktop/src/test/.../DesktopSubtitleSettingsTest.kt` | 4 例：两键经 store 落盘并更新快照、外部直写 `reload()` 前不可见、`reset` 不动其余 3 个字幕键、`SIZE`/`POS` 仍走本地键并夹取 |

## 21.2 与方案的差异

1. **`reset()` 不调 `SubtitleSettingsStore.reset()`**：后者会删 `SUBTITLE_TEXT_SIZE` / `SUBTITLE_EXO_SCALE` / `SUBTITLE_EXO_POSITION` 三个桌面不拥有的键。改为对两个共享键写默认值 0，读结果与「删键」等价（`KV.get(key, 0)` 两种情况都返回 0），且快照与存储同步、不引入 `reload()`（§3.2-S3 要求正常路径不依赖它）。
2. **去掉 `runCatching` 兜底**：`KVDecoder.decode` 内部 `catch (Throwable)` 后回落 `defaultValue`，`SubtitleSettingsStore.load()` 与旧写法走同一条解码路径，防御未丢失；KV 未安装时两者都会抛 `IllegalStateException`，桌面 `main()` 在 `DesktopRuntime.install()` 之前已 `KV.install`。
3. **`DesktopSubtitleSheet` 未改**：它用 `remember` 初始化四个值、`reset` 后逐项重读，读写都经 `DesktopSubtitleSettings` 访问器，签名与调用点不变。
4. **桌面本地键维持现状**：`DESKTOP_HWDEC` / `DESKTOP_BUFFER_MB` / `DESKTOP_VIDEO_SCALE` / `DESKTOP_SKIP_MARKS` / `DESKTOP_CONTENT_PREFS` / `DESKTOP_LOG_LEVEL` 不并入移动域、不另建桌面 store —— 桌面不在判定域，建 store 没有门禁保护，只增维护面。

## 21.3 实测

- `:desktop:test` BUILD SUCCESSFUL：`tests=525 failures=0 errors=0 skipped=25`（521→525，新增 4 例；skipped 为既有平台相关用例）。
- `settings_gate`：`keys=67 composable_files=123 s1=0 s2=0 s3_complex=2 s3_unregistered=0` PASS（桌面不在判定域，口径不变）。
- 全仓 `SUBTITLE_TIME_DELAY` / `SUBTITLE_TEXT_STYLE` 的 `KV.put/delete` 写点只剩 `SubtitleSettingsStore` 一处（grep 复核）。

## 21.4 负向断言（已落）

- `delayAndStyleGoThroughStoreSnapshot`：写后 KV 与 `SubtitleSettingsStore.current` 同时更新，证明桌面不再是绕过快照的第二写源。
- `directKvWriteStaysInvisibleUntilReload`：外部直写 `SUBTITLE_TIME_DELAY` 后 `delayMs()` 仍读旧值，`reload()` 才追平 —— 与其余 store 的 `reloadPicksUpExternalWrite` 同形。
- `resetRestoresSharedDefaultsWithoutTouchingOtherSubtitleKeys`：重置只回 4 项，`SUBTITLE_TEXT_SIZE` / `EXO_SCALE` / `EXO_POSITION` 原样保留 —— 锁住「不能直接调 `store.reset()`」这条约束。
- `sizeAndPosStayClampedAndLocal`：`SIZE` / `POS` 仍只写桌面本地键且写入前夹取。

## 21.5 对 P5 的前置结论

- 字幕域在桌面侧已无第二写源，P5 收尾时不必再为桌面开例外。
- P5 剩余两项不变：①`udf_gate` r3 扩到 `XxxStore.<prop> =`；②10 个 store 上 `reload()` 的去留评估（本批未新增任何 `reload()` 调用点）。

# 22. P5 实施记录：收尾（2026-11-24）

## 22.1 交付物

| 文件 | 内容 |
| --- | --- |
| 10 个 `data/settings/*Store.kt` | 公共 `fun reload()` 删除，改为 `internal fun reloadForTest()`（跨模块不可见） |
| `SettingsSlot.kt` | `reload(load)` 保留为 internal 复位原语，`reloadForTest` 与槽契约测试共用 |
| 9 个 store 测试 | 删 `reloadPicksUpExternalWrite`（Danmu / Glass / Home / Live / Music / Playback / Subtitle / Theme / Ui；Search 域原本无此用例）；`@Before` 与"落盘往返 / 载入夹取"用例改调 `reloadForTest()` |
| 7 个用例改名 | `...AcrossReload` → `...ThroughStorage`（Home `storedLayout` / Live `groupList` / Search `resultLayout` / Subtitle `textSize` / Theme `styleName` / Ui `detailPlayEntryMode` / Ui `dohIndex`） |
| `desktop/.../DesktopSubtitleSettingsTest.kt` | 删 `directKvWriteStaysInvisibleUntilReload`；`@Before` 的复位改 `DesktopSubtitleSettings.reset()`（`internal` 跨模块不可见）；删一处多余 reload |
| `.tools/udf_gate.py` | r3 扩到 `XxxStore.<prop> =`（仅首字母大写的 `*Store` 对象接收者）；docstring 与 RULES 描述同步 |
| `shared/ui/src/jvmSharedMain/.../osc/util/` | 空目录删除 |
| `AGENTS.md` / `skill/SKILL.md` / `skill/avbox-mobile-ui-spec.md` | 门禁口径与 §6.7 设置域单一写入口登记 |

## 22.2 与方案的差异

1. **没有"零残留"地删除 reload 能力**：10 个 store 是 `object` 单例，快照在同一 JVM 内跨测试类共享，`@Before` 必须能把快照复位到新装的内存桩。公共 API 归零，但保留 `internal reloadForTest()`；桌面测试跨模块看不到它，改用 `DesktopSubtitleSettings.reset()` 走公开 setter 复位。
2. **`SettingsSlot.reload` 保留**：它是 `reloadForTest` 的实现原语（锁内整体替换快照），`SettingsStoreTest` 的 6 条槽契约用例继续锁它。
3. **删 9 条而非 11 条 `reloadPicksUpExternalWrite`**：Search 域从未有过该用例；`SettingsStoreTest` 那条测的是 `SettingsSlot` 本身（不是 store 公共 API），保留。
4. **"落盘往返 / 载入夹取"用例保留**：`textSize` 空值语义、`DETAIL_PLAY_MODE` ordinal、`styleName` 字面量、`HOME_LAYOUT` 字面量、`LIVE_GROUP_LIST` JSON、`ANIME4K_SHARPEN` 载入夹取等 R5 覆盖没有丢，只是把追平手段换成 `reloadForTest()`。
5. **r3 只认 `*Store` 对象形态**：小写局部变量（`store.foo =`）不计，避免与"同文件自有属性豁免"冲突；实测 0 命中，探针 `UiSettingsStore.incognito = true` 触发 FAIL。
6. **`KVKeys` 常量归并不做**：144 个常量无重复字面量；且 S2 的键名单输入就是 `SettingsKeys.kt` 里的 `KVKeys.<Name>` 引用，把常量搬出 `KVKeys` 等于让门禁失去输入。
7. **`SettingsViewModel.SettingsState`（缓存大小 UI 模型）保留原名**：不含 `@Composable`，S1 不判；改名属口味改动。

## 22.3 实测

- `udf_gate`：r1–r8 全 0/0（r3 含新形态）PASS；探针自测：`app/src/main/.../ui/` 放 `UiSettingsStore.incognito = true` → `r3=1/0` FAIL，删除探针后 PASS。
- `settings_gate`：`keys=67 composable_files=123 s1=0 s2=0 s3_complex=2 s3_unregistered=0` PASS（本批不动判定面）。
- 七处单测 0 失败：app 910、core **284 / 284**（jvmTest，-9）、source 206、ui 322 / 320、desktop **524**（-1，skipped 25）。
- `:app:assembleDebug` BUILD SUCCESSFUL（1m36s，与 core 两处同批）。
- 包图：`pkg_cycles` 58 包 / 260 边 / mutual=4 / clusters=6 / cyclic=15 / largest=3；`scc_full` 262，其余同上 —— 与 P3 完全一致（删方法不产生新边）。
- 其余门禁：`ui_layer_gate` hits=0、`null_assert_gate` 0、`playstate_gate` 0、`i18n_gate` ui=0。

## 22.4 负向断言（已落）

- 探针自测（r3 新形态）证明 `ui/` 内 `XxxStore.<prop> =` 会被拦（见 §22.3）。
- `grep -rn "SettingsStore.reload()"` 除 `reloadForTest` 外 0 命中；桌面侧由编译期保证（`internal` 跨模块不可见）。
- 删除后全仓编译通过，即"0 残留引用"的编译期断言。
- 保留的 `...ThroughStorage` 用例继续锁存储编码（R5：不改键名、不改编码、旧数据可读）。

## 22.5 P5 之后仍开放

- 同值去重是否开启（§9 未决，逐域评估）。
- `SearchSettingsConfig.sourcesForSearch` 是否改不可变 `Map`、`LiveSettings.groupList` 是否改 `List<String>`（涉及编码兼容，单独评估）。
- 桌面 `KV.put` 每次全量重写 `kv.properties`（只避免新增写次数，不改存储实现）。
- 真机走查项沿用 §8.3 与各批 §x.5 的清单，本批无新增行为面。
