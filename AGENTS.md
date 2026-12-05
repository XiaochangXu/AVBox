# AGENTS.md

本文件是**架构硬约束速查 + 交付前检查清单**，给所有在本仓库工作的 agent 与新人。
完整规范、决策理由与历史在 `skill/SKILL.md` 与 `skill/avbox-*-spec.md`；**冲突时以 `skill/` 为准**，
本文件只负责两件事：哪些做法会破坏结构、改完怎么验。

## 架构不变量（不可协商）

本仓库**没有单一线性层序** —— `api`、`player`、`sourcedata` 之间存在多向的合法依赖
（`api → player.usecase`、`api → server`、`player → sourcedata`、`sourcedata → api`）。
所以约束只能写成下面的**禁止清单**，别试图画一条"层线"去套。

1. **`base` 只放 `App`（Application 生命周期），不得依赖 `ui`**。
2. **`player.core` 是内核底座**：不得依赖 `player` 的任何兄弟包，也不得依赖 `api` / `server` /
   `ui` / `data`；确需共用能力时只允许更底层的 `util` / `bean`。
3. **`server` 只做协议与端口**：不得 import `api` / `base` / `player` / `sourcedata` / `catvod`；
   需要宿主能力一律走端口（`ServerQueryPorts` / `PlaybackPorts` / `ControlManager.onProxyPortReady`）。
4. **`data` 在依赖图底部**：只依赖 `bean` / `io` / `util` / `event`，不得依赖
   `api` / `base` / `server` / `player` / `sourcedata`。
5. **Composable 只渲染**：不得 import `api` / `base` / `data` / `sourcedata` / `net`
   （`*ViewModel` 与 `AppBootstrap` 除外）—— 数据由 ViewModel 暴露为 state。
   门禁只判定 `@Composable` 文件；Activity 与 ViewModel 不在判定域（VM → Repository / ApiConfig
   是 MVVM 的正常方向），但「不在判定域」不等于「可以随便绕」——新增的 VM 直连网络封装属审查项。
6. **不得新增包级循环**：现有环只允许缩小，不允许扩大或新增。复核工具与口径见
   `skill/review/refactor-plan-20261025.md` §0（`pkg_cycles` 只看 import 行；含 FQN 全限定调用的环
   只能看 `scc_full`，两者结论不一致时以后者为准）。

## 单向数据流（UDF）

状态只在 ViewModel / 状态机里产生，UI 只读：

- **`MutableStateFlow` / `mutableStateOf` / `MutableSharedFlow` 必须 `private`**，对外只暴露
  `StateFlow` / `asSharedFlow()` 只读投影（`private set` 亦可）。`PlayerUiState` / `MusicPlayerState`
  这类状态容器是项目认可的形态，不受此限。
- **`ui/` 不得直写别人的状态**：`vm.editTarget.value = ...` 这类跨对象写值禁止；写本文件自有状态不算违规。
- **`ui/` 不得直接调度**：`scheduler.set*` / `mark*` 一律经 ViewModel 或控制器。
- **禁用 EventBus**（`EventBus.getDefault().post` / `@Subscribe`）。
- **禁用全局单槽**：`App.setVodInfo` / `App.getVodInfo` 这种全局可变量不得新增。
- 不加 `@Suppress("UNUSED_EXPRESSION")` 这类 revision hack；不用 `override var` 表达可变接口属性。

验法：`python .tools/udf_gate.py`（8 条规则，其中 r3 同时判 `*.value =` 与 `XxxStore.<prop> =`
两种跨对象直写形态；存量已全部归零，新增即 FAIL）。

## 改动前自查（强制）

改任何**会改变别人假设**的地方之前，先取证再动手；「应该只有一处在写」这类判断一律替换成一次检索。

适用范围：改动涉及状态写入、跨层调用、持久化、生命周期、多入口/多路径之一时，走全套 5 步；
只改本地实现、不动对外行为（日志文案、纯函数内部重构）时，只做 1（写点）、3（入口与路径矩阵）、
5（负向断言）。判断标准是「这次改动是否改变了别人对它的假设」，不是「改了几行」。

1. **写点枚举**：grep 该键 / 该 setter 的全部写入位置，列清单。禁止凭记忆
   （例：`KV.put(KVKeys.X`、`add("vo" to`、`setX(`）。
2. **读点枚举**：grep 全部读取位置，标注线程与时机（起播前 / 运行时 / UI 线程）。
3. **入口与路径矩阵**：目标函数的全部调用点、全部实现路径逐个列表并标注影响，不得用线性叙述代替。
   三种典型形态：多入口（面板点击之外还有长按重置、选择对话框、直播设置）、多路径（`vo=gpu` 与
   `vo=libmpv`、`Surface` 与 `Texture`）、多端或多层（桌面与安卓、内存状态与持久化存储）。
   逐格标注 受影响 / 不受影响 / 未验证。
4. **底层代价**：被调用的存储 / IO 原语是否每次落盘、是否全量拷贝。桌面 `KV.put` 会同步重写整个
   `kv.properties`，循环里逐条写 = N 次全文件写；需要批量入口。
5. **负向断言**：写清这次改动「不应该发生什么」，并落成一条测试或一条断言（例：点同值不写条目、
   清 A 订阅不影响 B、嵌入路径不下发 `video-unscaled`）。正向用例锁不住隐式约定。
   以上例子非穷举，按同构自行扩展。

改后与提交前：

- **只看 diff 的删除行**：删除行最容易连带删掉既有防御（如把 `clearAll()` 换成逐条清，丢掉的是
  「一次落盘」这个隐式保证）。
- **抄既有写法要双查**：既连带抄它的防御，也验证既有写法本身是否正确；照抄会把既有缺陷一起复制。
- **验证分三档且不混用**：编译通过 / 单测通过 / 真机验证。任何一档没做就说「未验证」，不得用前一档代替后一档。

## 交付前必跑

门禁脚本随仓库入库，位于 `.tools/`（`_source.py` 为共用的源集枚举与注释/字符串状态机，
`_graph.py` 为包依赖图底座）：

```bash
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :shared:core:testDebugUnitTest :shared:core:jvmTest :shared:source:testDebugUnitTest :shared:ui:testDebugUnitTest :shared:ui:jvmTest :desktop:test   # 判读 BUILD SUCCESSFUL + 七处任务用例 0 失败（jvmTest 两处漏了等于 jvm actual 没编译过）
python .tools/ui_layer_gate.py      # Composable 穿透（根含 shared/ui/src/）；基线只减不增（数字见 .tools/ui_layer_baseline.json）
python .tools/null_assert_gate.py   # 裸 !!；判定域已归零，新增即 FAIL
python .tools/udf_gate.py           # 单向数据流 8 条规则（r3 含 Store 属性直写）
python .tools/settings_gate.py      # 设置域分层：S1 Composable 不引设置对象 / S2 设置键只在 data.settings 落盘 / S3 复杂键须登记；S1、S2 基线只减不增
python .tools/playstate_gate.py     # PlayState 单一真源
python .tools/i18n_gate.py          # ui 层硬闸门须 0 处（根含 shared/ui/src/，测试源集不在判定域）
python .tools/pkg_cycles.py         # 包循环（只看 import）；基线只减不增（.tools/cycles_baseline.json）
python .tools/scc_full.py           # 包循环（import ∪ FQN）；与 pkg_cycles 不一致时以本工具为准
```

**判定域 = `app/src/main`、`app/src/python`、`shared/<mod>/src/<*Main>`；desktop 端不在判定域** ——
桌面端的 UI 文案与外层依赖不被上述门禁覆盖，需要覆盖时另立桌面口径，不要在移动端口径里开例外。
包循环基线按 2026-11-21 实测首冻（packages=57 / mutual=4 / clusters=6 / cyclic=15 / largest=3；
`scc_full` 另多 2 条 FQN 边）；判定只看 `cyclic`、`largest` 与「有无新互导对」，不看环簇个数
（大环拆成两个小环时环簇会变多，但那是改进）；`skill/review/refactor-plan-20261025.md`
里的 4/4/2 是 2026-10-25 快照，之后又长回来了。

## 红线

- **小修改禁止跑门禁和测试**
- **禁止重复造轮子，优先复用公共组件**
- **禁止未经允许提交**（本地 commit 也不行，先问）
- **禁止未经允许操控用户的设备**
- **禁止未经允许跑 release 构建**
- **禁止硬编码本机绝对路径**（盘符、用户主目录、SDK 路径）—— 文档、代码、脚本一律用相对仓库根或环境变量。
- **改 `com.github.catvod.**` 前必须过 `javap -p -s` 符号守恒**：该包被动态 jar 按字节码访问，
  改签名会表现为“启动正常、点开某个源才崩”。细则见 `skill/avbox-kotlin-migration-spec.md` §3.2。
- **裁剪依赖前先读 `skill/avbox-mobile-ui-spec.md` §6.3**：动态加载的爬虫 jar 需要宿主提供。
  gson / okhttp / zxing，静态引用为 0 也不代表能删。
