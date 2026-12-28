# COUI-Kit 本地 fork 说明

本目录是 COUI-Kit 的**源码级本地 fork**：`coui`、`coui-material3`、`coui-icons` 三模块全量入库，
由 `settings.gradle.kts` include，`app` 与 `shared/ui` 通过 `project(":libs:coui")` 参与编译。

## 当前同步状态

> 只描述当前状态，每次同步原地覆盖；历史看 `git log -- libs/coui/UPSTREAM.md`。
> 正文控制在 100 行以内，接近上限时删旧段落，不要追加。

| 项 | 值 |
|---|---|
| 同步基线 | `v17.0.2-alpha2`（`11b1546`） |
| 本地替代（不跟随） | 窗口版 `Dialog`/`InputDialog`、`TopAppBarButton` 顶栏外能力、`Menu` 的 `PopupPositionProvider`、`SheetScrim` 抽取；退场期 `FLAG_NOT_TOUCHABLE/NOT_FOCUSABLE`（本地无 Dialog window，面板走覆盖层） |

## 本地偏差清单

逐文件明细由脚本生成，文档不维护文件级清单（对照 `v17.0.2-alpha2`）：

```bash
python .tools/coui_sync.py --tag v17.0.2-alpha2 --inventory-only
```

当前：`coui` 一致 135、内容偏差 41、本地缺失 5、本地新增 7；`coui-material3` 一致；
`coui-icons` 仅 `CouiIcons.kt` 注释 1 处偏差。
偏差 41 中 26 个为本地定制，其余 15 个是本地仍沿用旧版实现的文件（旧 `CouiIcon` 引用、
`progressbar`、`CouiFloatingGeometry`、`SegmentedControl`、`NavigationBar` 等）与 1 处 import 顺序差异。
缺失 5 个：`effect/CouiCausticShader.kt`（移除焦散）与上游新增的 `effect/CouiGlassPanel.kt`、
`icon/Icon.kt`、`progressbar/ProgressBar.kt`、`progressbar/CouiProgressBarDefaults.kt`。
本地新增：`overlay/` 三文件、`sheet/CouiSheetOrientation.kt` 与 3 个许可文件；各模块 `build.gradle.kts` 由本仓库重写，不跟随上游。

本地定制的主题（不逐文件列举）：

- **覆盖层承载**：`dialog/` 与 `menu/` 走本地 overlay 而不建 Dialog window；`sheet/` 覆盖层渲染与侧滑 `End` 变体；`dialog/` 保留 `titleLeading`/`titleTrailing`/`imeFollow`；`CouiMenuMinWidthWithSubMenu` 196→180dp。
- **源录制与绘制复用**：`backdrop/`、`TopAppBarSurface`、`MenuBackdrop`、`GradientBlur` 的 `isolateWhenIdle` / 切页冻结 / display list 复用与录制缓存失效；`Scaffold` 支持宿主外置正文源。
- **浮动表面**：移除焦散层；双主体合并为单个材质 patch（数组入参 + `u_mergeCoverage`），保留上游 patch 缓存与 prefix 包围盒裁剪。
- **交互细节**：列表按压取消不补最低进度；`TopAppBarSearch` 按压反馈仅在收起静止态启用；`TopAppBarButton` 仅顶栏内使用，不跟随顶栏外能力。

## 同步流程

1. 准备上游 clone（`示例文件/` 已被 gitignore，新机器需重新 clone）：

```bash
git clone https://github.com/ItosEO/COUI-Kit.git 示例文件/COUI-Kit
```

2. 生成差异清单（三态：已同步 / 可整文件覆盖 / 需手工合并；`--three-way` 给出冲突块数）：

```bash
python .tools/coui_sync.py --tag <目标tag> --baseline <当前tag>
python .tools/coui_sync.py --tag <目标tag> --baseline <当前tag> --three-way
```

3. 同步后只更新上面的状态表与偏差清单，基线随之更新为本次目标 tag；全量对齐时打 `coui-sync/upstream-<目标tag>` tag；过程写进提交信息，不写进本文件：

```bash
git tag coui-sync/upstream-<目标tag>
```

## 判断标准

- 可整文件覆盖：直接覆盖，先 `git grep` 确认新 API 无内部引用。
- 需手工合并：先看上游改的函数再对照本地 hunk；语义等价但实现不同的不硬搬（如窗口 FLAG vs 覆盖层 scrim）。
- 上游新增文件：默认采用；与本地 `overlay/` 职责冲突时以本地为准。
- 上游删除文件：先确认本地引用，再决定是否跟随删除。
