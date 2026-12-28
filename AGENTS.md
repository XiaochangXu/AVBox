# AGENTS.md

本文件是在本仓库工作的协作约定，说明怎么改、怎么验、什么不能做。具体业务设计查 `docs/` 下各专题文档；会导致崩溃或运行事故的高危细节集中在 `docs/注意事项.md`，动手前先扫一遍，这里不再复述。

## 改动前先取证

只要改动会影响别人对现有代码的假设（例如状态写入、跨层调用、持久化、生命周期、多入口或多路径），动手前先查清再改，不要凭“应该只有这一处”下结论。只改纯函数内部实现、日志文案这类不影响外部行为的地方，只需核对调用入口、确认返回值和边界行为不变，并想好负向断言。

1. 找出目标键、setter 或状态的全部写入位置（含反射、反序列化等隐式写入），列成清单。
2. 找出全部读取位置，分清读取发生的线程和时机（起播前、运行中、UI 线程等）。
3. 列出目标函数的全部调用点和实现分支——例如面板点击之外的长按或对话框入口、Surface 与 Texture 两条路径、桌面与 Android 两端、内存与落盘两层——逐个标明受影响、不受影响还是未验证。
4. 看清底层存储或 IO 的代价：桌面非空 `KV.put` 每次都会同步重写整个 `kv.properties`（传 null 删除是延迟合并落盘），循环里逐条写等于全文件重写 N 次；存储接口没有批量写入，批量修改要在调用方合并键、减少 `put` 次数。
5. 写清这次改动“不应该发生什么”，并用一条测试或断言锁住（例如同值重复设置不落盘、清 A 不影响 B），别只靠正向用例。

改完看 diff 时重点看删除行，别把原有的防御逻辑顺手删掉。照抄既有代码要连它的判空、归一化等防御一起抄，同时确认原写法本身没有毛病。

## 结构与状态流

各包之间允许多向依赖，不能靠画一条单向层线去套，守下面几条边界：

- `base` 只放 Application 生命周期的 `App`，不依赖 `ui`。
- `player.core` 是播放内核底座，不依赖 `player` 的其他兄弟包，也不依赖 `api` / `server` / `ui` / `data`；确需共用能力只用更底层的 `util` / `bean`。
- `server` 只管协议与端口，不 import `api` / `base` / `player` / `sourcedata` / `catvod`；需要宿主能力走端口接口（`ServerQueryPorts` / `PlaybackPorts` / `ControlManager.onProxyPortReady`）。
- `data` 在依赖图底部，只依赖 `bean` / `io` / `util` / `event`，不依赖 `api` / `base` / `server` / `player` / `sourcedata`。
- Composable 只负责渲染，不 import `api` / `base` / `data` / `sourcedata` / `net`（`*ViewModel` 与 `AppBootstrap` 除外）；数据由 ViewModel 以只读状态暴露。
- 不新增包级循环，已有环只允许缩小。

状态流遵守单向数据流（UDF）：可变状态（`MutableStateFlow` / `mutableStateOf` / `MutableSharedFlow`）必须 `private` 或收在认可的页面状态容器（`PlayerUiState` / `MusicPlayerState`）里，对外只暴露只读流；UI 不直写其他对象或 Store 的属性，也不直接调 `scheduler.set*` / `mark*`；禁用 `EventBus` 和 `App.getVodInfo` / `setVodInfo` 这类全局单槽；不用 `override var` 表达可变接口属性，不加 `@Suppress("UNUSED_EXPRESSION")` 这类 hack。机械判定口径见 `.tools/udf_gate.py` 和 `.tools/ui_layer_gate.py` 的 docstring。

## 怎么验证

验证分编译通过、单测通过、真机或模拟器验证三档，做了哪档说哪档，没做就说未验证，不能拿编译通过冒充后两档。

日常在 PowerShell 下用 `.\gradlew.bat` 构建 debug 包并跑单测（release 构建属红线，见下文）：

```bash
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :shared:core:testDebugUnitTest :shared:core:jvmTest :shared:source:testDebugUnitTest :shared:ui:testDebugUnitTest :shared:ui:jvmTest :desktop:test
```

两个 `:jvmTest` 不能省，漏了等于 jvm 变体的 `actual` 实现从未编译过。Gradle 输出建议重定向到文件再读，不要用 `Select-Object -First` 截断管道，否则命令会被提前截停、造成误判；除了看 `BUILD SUCCESSFUL`，还要核对各模块 `build/test-results/` 下 XML 的用例数和失败数。

涉及分层、状态流、设置、多语言或包循环等门禁覆盖面的改动，交付前跑 `.tools/` 下对应脚本；常规交付建议全部跑一遍：

```bash
python .tools/ui_layer_gate.py
python .tools/null_assert_gate.py
python .tools/udf_gate.py
python .tools/settings_gate.py
python .tools/playstate_gate.py
python .tools/i18n_gate.py
python .tools/pkg_cycles.py
python .tools/scc_full.py
```

各脚本的具体判定口径直接看它顶部的 docstring。带基线的门禁（`ui_layer`、`settings`、`udf`、非 ui 层 `i18n` 与包循环，基线文件在 `.tools/` 下）基线只允许下调、不允许上调；`null_assert` 存量已归零，新增即拦截；包循环在只看 import 与包含全限定调用两个口径结果不一致时，以 `scc_full.py` 为准。门禁判定域是 Android 与共享层主源码（`app/src/main`、`app/src/python`、`shared/<mod>/src/<*Main>`），不含桌面端和测试代码，不要给移动端口径开桌面例外。

## 文档规范

新增或修改文档时用自然语言写清楚，直接描述当前生效的现状；不写日期、修订记录、阶段汇报、实施步骤或“后来改成……”这类过程记录。设计稿或尚未落地验证的方案不要当成现行规范写进 docs/。同一规则只在一个文档里详细维护，其他文档需要时用一句话引用或写摘要速查（速查只给结论和指向，不复制细节）；两篇文档说法冲突时，先查代码与门禁脚本现状，改掉过时的一方。行文按正常句子分段，不要把整段话塞进一个长句；类名、方法名、键名等定位信息写准确即可，不抄大段代码、调用签名罗列或日志正则清单。详细判定口径归门禁脚本自身 docstring 维护，文档只给一句指向。跨文档引用优先写文档名加章节标题，少用容易因插删而失效的 §数字 编号。删除或重命名文档、章节前，先全局搜索文件名和旧章节号，同步改掉文档、脚本 docstring 和代码注释里的所有引用。

## 回复风格

报现象先给方案，别直接动手改。回复结论放在第一句，理由和细节放后面。用自然语言，少用术语和英文缩写，非用不可的顺手解释一句。不写客套话，不复述问题，只答问到的内容，没问的不顺带展开或给额外建议；但用户前提有误或有明显风险时要直接指出。一两句话能说清的不用列表，不做对比不用表格。精简是省掉废话，不是省掉关键信息：改了什么、为什么、验证到哪一步、有什么没验证或风险，都要说清楚。需要用户选择时，给出选项和各自代价。

## 红线

- 未经明确允许，不执行 git commit 或 push，不跑 release 构建，也不操作使用者的设备（启动应用、点击、改设置、安装应用等；已明确授权的日常 debug 包安装到指定模拟器除外）。
- 未经明确允许不要新增文档，宁缺毋滥。
- 小修改不要跑测试和门禁。
- 不要写解释性注释，注释尽量精简，不要在注释里指向文档（许可证头、门禁豁免标记除外）。`i18n: keep`、`null-assert: keep`、`udf: keep` 豁免标记按对应门禁脚本 docstring 的位置和格式书写，并带简短理由。
- 优先复用项目已有的组件和工具，不要重复造轮子。
- 代码、脚本和文档里不写本机绝对路径（盘符、用户主目录、SDK 路径），一律使用相对仓库根的路径或环境变量。
- 改动 `com.github.catvod.**` 签名或裁剪 gson、okhttp、zxing 等宿主依赖前，先读并遵守 `docs/注意事项.md`。
