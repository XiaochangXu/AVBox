# 移动端UI

Android 界面基于 Jetpack Compose 和 COUI 组件库构建。跨端共享的组件、纯函数规则和部分面板放在 `shared/ui`（主要在 `jvmSharedMain` 与 `androidMain` 源码集），Android 页面宿主、ViewModel 和播放器桥接放在 `app/src/main/kotlin/com/github/avbox/osc/ui/`。界面文案使用 Compose 多平台资源的 `stringResource(Res.string.*)`，资源目录与文案维护规则见 `多语言.md`「资源目录与文案写法」。

本文描述各页面的结构、导航、状态来源与交互规则。分层与单向数据流的约束见 `架构约束.md`「结构与状态流」，播放状态真源的约束见 `播放服务.md`「所有权与组件职责」，判定口径分别以 `.tools/ui_layer_gate.py`、`.tools/udf_gate.py` 和 `.tools/playstate_gate.py` 顶部 docstring 为准。跨页面刷新通知走 `shared/core` 的 `UiEvents`（`UiChange.HistoryChanged` 事件），不使用 EventBus，也不经 `App.getVodInfo` / `setVodInfo` 全局单槽传递播放数据。Composable 只负责渲染，可变状态收在 ViewModel 或页面状态容器里并对外暴露只读 `StateFlow` / `State`。

播放器机制见 `播放服务.md`：播放器归属看「所有权与组件职责」，容器挂摘看「挂摘、遮黑与内核复用」，进度统计看「进度统计与存储」，内核切换看「内核细节、换源与轨道字幕」，画中画生命周期看「画中画（PiP）」。持久化与爬虫运行时约束分别见 `KV存储.md`「双端后端与持久化特点」和 `注意事项.md`「契约层与爬虫运行时」。

## 入口 Activity 与主壳

应用基类 `BaseActivity`（`ui/base/BaseActivity.kt`）统一处理语言 `attachBaseContext` 包裹、状态栏隐藏偏好（`UiSettingsStore.hideStatusBar` 或子类 `keepStatusBarHidden()` 满足时按滑动临时呼出方式隐藏状态栏）以及方向策略。`orientationPolicyValue()` 调 `WindowSize.shouldLockPortrait(smallestScreenWidthDp)`：最小屏幕宽度小于 600dp 时锁 `SCREEN_ORIENTATION_SENSOR_PORTRAIT`，否则用 `SCREEN_ORIENTATION_UNSPECIFIED` 跟随系统方向；子类可按全屏或播放状态覆盖策略。

Manifest 里的业务 Activity 分工如下：

- `MainActivity`：桌面入口（`AppTheme.Splash`），布局里挂 `ComposeView`（`R.id.compose_view`），内容包在 `AppThemeHost` 和 `CouiOverlayHost(isolateSampling = false)` 中渲染 `MainScreen()`。`onResume` 延迟 2 秒调 `PlaybackService.prewarm` 预热内核，预热与回收规则见 `播放服务.md`「挂摘、遮黑与内核复用」。Android 11 以下缺少存储权限时请求存储权限，并按需请求通知权限。状态栏和导航栏图标明暗随当前主题深浅切换。
- `LivePlayActivity`：独立直播页，`configChanges` 包含 `orientation|screenSize|keyboardHidden|screenLayout|smallestScreenSize`，旋转和尺寸变化自行处理。
- `DetailActivity`：点播详情与播放页，`launchMode="singleTop"`、`supportsPictureInPicture="true"`、`windowSoftInputMode="adjustResize"`，`configChanges` 包含方向与屏幕尺寸参数。它是唯一声明支持画中画的 Activity，画中画进入条件和生命周期见 `播放服务.md`「画中画（PiP）」。
- `MusicPlayerActivity`：音乐播放页，实现 `PlaybackPage`，`configChanges` 含 `orientation|screenSize`。
- `PageContainerActivity`：通用二级页容器，按路由加载搜索或三个设置子页。
- `PartitionListActivity`：分类、文件夹和搜索结果分区的列表页。
- `ConfigManageActivity`：订阅与配置管理页，`launchMode="singleTop"`、`exported="true"`，声明 `ACTION_VIEW` 过滤器接收外部 `content` 文件导入。

### MainScreen 启动门控、底栏与分页

`MainScreen`（`ui/page/MainScreen.kt`）首次进入时 `LaunchedEffect` 调 `AppBootstrap.start()`。`AppBootstrap.state` 为 `Boot.Error` 时弹出不可点击外部关闭的错误对话框：「重试」调 `AppBootstrap.retry()`，「取消」调 `AppBootstrap.continueOffline()` 离线继续进入界面。

主内容 `MainContent` 在 `AppBootstrap.Boot.Ready` 且未自动跳转过时检查 `defaultLoadLive`（`UiSettingsStore` 的 `KVKeys.DEFAULT_LOAD_LIVE`）。为真时自动打开一次 `LivePlayActivity`，并用 `homeViewModel.markDefaultLiveLaunched()` 标记，避免重组后重复拉起。

主页内部用 `HorizontalPager` 承载 4 个 `AppTab`：首页、记录、追剧、设置（`tab_home`、`tab_records`、`tab_following`、`tab_settings`），`beyondViewportPageCount = 3` 保持相邻页组合活跃。底栏用 `CouiBottomBar`（最大宽度受 `BottomBarMaxWidth` 限制）：

- 直播项是动作项不是 tab：`CouiNavContract.liveSlot(pageCount)` 把它插在 `pageCount / 2`（4 个页面时落在「记录」和「追剧」之间）。`CouiNavContract.navBarState` 计算底栏条目数和选中下标映射，`pageForItemIndex` 对直播位和越界下标返回 `null`，所以直播项永远不占选中态；点击直接 `startActivity` 打开 `LivePlayActivity`。
- 隐藏底栏直播：偏好设置里的「导航栏隐藏直播」写 `KVKeys.NAV_LIVE_HIDDEN`（`UiSettingsStore.navLiveHidden`），为真时 `liveVisible = false`，底栏只显示 4 个页面项。
- 底栏 `action` 是搜索按钮（`Icons.Filled.Search`），点击调 `PageRoute.SEARCH.start(context)` 打开搜索页。
- 禁用导航动画：偏好设置写 `KVKeys.NAV_ANIMATION_DISABLED`（`UiSettingsStore.navAnimationDisabled`）。`CouiNavContract.pageChangeIsAnimated` 取反得到 `navAnimationEnabled`，它同时控制点底栏切页走 `animateScrollToPage` 还是 `scrollToPage`，以及 `HorizontalPager.userScrollEnabled`——因此开启「禁用导航动画」也会禁用左右滑动手势翻页，只能点底栏切页。

背景模糊与采样配合 `CouiBackdrop`：4 个 tab 各自持有 backdrop，`targetPage` 决定底栏采样背景源（首页 `NavPageSource.HOME`，其他页 `PAGE`，切页过渡或目标背景未录到时 `TRANSITION`）。主壳在切页过渡期（`transitioning`）对四个页面源置暂停录制，避免采到正在滑出的旧页面。

主壳返回键由 `PlatformBackHandler` 处理：先调 `homeViewModel.onBackPressedOnce()` 做双击退出判定。未命中第二次时 Toast 提示再按一次退出。命中时执行 `ActivityStack.getInstance().finishAllActivity()`、`ControlManager.get().stopServer()` 和 `finishAffinity()`。主壳返回键不会先把非首页 tab 切回首页，新增需要拦截返回的主页内状态（如搜索展开）在各自页面内用局部 `BackHandler` 处理。

### PageRoute 与二级页容器

`PageRoute`（`ui/PageRoute.kt`）定义 4 条由 `PageContainerActivity` 承载的路由：

| 枚举 | `key` | `sheetHost` | 额外参数与软键盘配置 |
|---|---|---|---|
| `SEARCH` | `"search"` | `true` | 可传 `EXTRA_SEARCH_TITLE`（`"title"`）作为初始搜索词；`softInput` 设为 `SOFT_INPUT_STATE_HIDDEN or SOFT_INPUT_ADJUST_RESIZE` |
| `THEME_SETTINGS` | `"theme"` | `false` | 无 |
| `PLAY_SETTINGS` | `"play"` | `false` | 无 |
| `PREFERENCE_SETTINGS` | `"preference"` | `false` | 无 |

`PageRoute.start(context, title)` 通过 `EXTRA_ROUTE`（`"page_route"`）传递路由 `key`，非 Activity Context 调用时补 `FLAG_ACTIVITY_NEW_TASK`。`PageContainerActivity.init()` 解析不出合法路由时记日志并 `finish()`。合法时设置 `softInput` 并开透明沉浸边到边（`enableTransparentEdgeToEdge()`），外层包 `AppThemeHost` 和 `CouiOverlayHost(isolateSampling = route != PageRoute.SEARCH)`（搜索页自己处理采样隔离）。`route.sheetHost` 为真时（搜索页）内容外层再包项目组件 `SheetHostScaffold`。三个设置子页分别用 `viewModel()` 创建对应 ViewModel 并以只读 `StateFlow` 驱动界面。`PageContainerActivity` 实现 `RouteTaggedActivity`（`routeKey` 返回当前路由 `key`），`shouldRefreshAutoSize()` 恒为 `true`。

## 屏幕尺寸、方向与主题

### 尺寸分档与网格列数

`WindowSize`（`shared/ui/src/jvmSharedMain/kotlin/com/github/avbox/osc/ui/WindowSize.kt`）是纯函数尺寸规则：

- 宽度分档：`Compact` 小于 `600dp`，`Medium` 为 600–839dp，`Expanded` 大于等于 `840dp`（`MEDIUM_MIN_WIDTH_DP = 600`、`EXPANDED_MIN_WIDTH_DP = 840`）。`LARGE_SCREEN_MIN_WIDTH_DP = 600` 同时用于上面的手机锁竖屏阈值。
- 海报网格列数 `gridColumns(availableWidthDp, minColumns)`：按目标卡宽 `TARGET_CARD_WIDTH_DP = 130` 加间距 `12` 计算可容纳列数，下限为 `minColumns`（可用宽度未知即 `<= 0` 时直接返回 `minColumns`）。横屏重载 `landscapeColumns` 把竖屏列数减半向上取整且至少 2 列（`maxOf(2, (n + 1) / 2)`）。
- 横向行卡列数 `rowColumns(availableWidthDp, maxColumns)`：按目标卡宽 `TARGET_ROW_CARD_WIDTH_DP = 200` 加间距 `12` 计算，结果夹在 `1..maxColumns`。历史横向卡网格用它并传 `maxColumns = 3`；收藏竖海报网格用 `gridColumns` 并把 `COLLECT_COLUMNS`（2 或 3）作为最小列数。

平台尺寸判断辅助函数在共享 UI 层（如 `platformSmallestWidthDp()`、`screenOrientationLandscape()`、`screenWidthDp()`），播放器顶栏、底栏、侧按钮和 sheet 方向据此区分手机竖屏、横屏和宽屏。播放器面板方向统一由 `playerSheetOrientation()` 决定：横屏为右侧抽屉 `CouiSheetOrientation.End`，竖屏为底部弹窗 `CouiSheetOrientation.Bottom`。

### 主题宿主与取色

各 Activity 和 `PlayerSurfaceHost` 的根主题是 `AppThemeHost`（`ui/settings/AppThemeHost.kt`）。它收集 `ThemeSettingsFlows.theme` 传给 `AVBoxTheme`，由 `ThemeSettingsStore.state` 映射为 `ThemeConfig`。`AppThemeHost` 统一维护 COUI 主题、Material `ColorScheme` 和状态栏图标明暗。

局部页面覆盖主题色用 `AVBoxSubTheme`：

- 详情页按当前背景/海报取色种子 `seed` 计算 `customScheme(argb, darkTheme, themeConfig.style, themeConfig.specVersion)`；`flatHero` 平铺模式或强制深色背景下 `darkTheme` 为 `true`。
- 音乐播放页按封面取色 `seed` 覆盖配色，未取到封面色时回落 `MaterialTheme.colorScheme`。
- 音乐/详情里的子主题只改局部 `ColorScheme` 和 `specVersion` 记忆键，不改全局 `ThemeSettingsStore`。

`ThemeSettingsStore` 持久化六类键。主题来源与模式：`THEME_SOURCE`（`ThemeSource.SYSTEM` 动态取色或 `ThemeSource.CUSTOM` 自定义种子色）和 `THEME_MODE`（跟随系统/浅色/深色）。种子与配色：`THEME_SEED`（种子色 ARGB）、`THEME_PALETTE_STYLE`（配色风格 `styleName`）和 `THEME_SPEC`（配色规格 `specName`）。Monet 开关：`THEME_MONET`（默认 `false`）。

## 首页与卡片跳转

首页由 `HomePage`（`ui/page/HomePage.kt`）渲染，`HomeViewModel` 暴露源、订阅列表、分类、推荐与分区的只读 `StateFlow`。首页布局方式来自 `HomeSettingsStore.layout`（`HomeLayout.Vertical` 或 `HomeLayout.Horizontal`），由顶栏菜单或海报菜单切换（`vm.setHomeLayout`）。

### 两种首页布局

- 竖版 `HomeLayout.Vertical`：走 `HomeVerticalContent`，顶部是分类 tab 与筛选栏 `CouiHomeSortHeader`（标出当前激活的快速筛选 `quickFilterActive` 或筛选面板筛选 `sheetFilterActive`），下面 `HomeGridLayout` 展示当前选中分类（`activeSortId`）的海报网格。下拉刷新调 `vm.reload()` 重新加载首页数据；每个分类的网格滚动状态按 `sortId` 单独保存在 `gridStates` 中，切分类不丢各自滚动位置。分类横向列表上方/下方带 `HomePullRefreshIndicator`。
- 横版 `HomeLayout.Horizontal`：走 `HomeHorizontalContent`，结构是 Hero 大图区 + 推荐分区（源分类里 `id == "my0"` 的分类单独抽为推荐 `rec` 请求，不进普通 `partitions` 列表）+ 其他各分类分区列表（`PartitionSection`）。各分区滚动接近底部时调 `loadMorePartition` 分页；点分区「全部」进 `PartitionListActivity.startForPartition` 看完整分类。`PartitionSection` 自身有加载中、空内容（`common_empty_content`）和加载失败重试（`common_load_failed_network` / `common_retry`）三态，重试调 `vm.retryPartition`。

分类 `id == "my0"` 的识别在 `HomeViewModel` 解析分类结果时完成（`onSortResult`）。分区并发加载由 `loadSemaphore = Semaphore(2)` 限制最多 2 个并发请求，`loadGeneration` 代次让切源前的旧请求结果直接失效。首页带加载看门狗，超时会把仍在 `Loading` 的推荐/分区标为失败并给超时文案（`home_load_timeout`），用户可单分区重试（`retryPartition` / `retrySort`）。当前 KV `API_URL` 为空即未配置点播源时，`HomeBody` 显示无源空态（`home_no_source`）和「添加订阅」（`config_add_subscribe`）按钮引导去配置管理。`HomePage` 的卡片海报形状由 `landscapePoster`（`KVKeys.LANDSCAPE_POSTER`）决定：为 `true` 用 `PosterShape.Landscape`，否则用 `PosterShape.Portrait`。

### 首页顶栏与浮层

`HomeTopBar` 与 `HomeOverlays`（`HomeContent.kt`）提供源切换、搜索设置、分类筛选与海报/订阅菜单：

- 左侧源名称按钮打开源/订阅切换弹层 `CouiHomeSourceSheet`，内部用 `SiteSearch.filter` 过滤源列表，面板高度固定 420dp。切换源调 `vm.switchSource(bean)`，切换订阅仓调 `vm.switchSubscribe(item)`。`subscribeItems` 与 `activeSubscribeIndex` 跟踪当前订阅仓，当前源地址与 `KVKeys.API_URL` 对齐。
- 顶栏「搜索设置」按钮（`search_settings`）打开 `CouiSearchSettingsSheet`，修改搜索设置存储（`SearchSettingsStore`）的精确匹配（`SEARCH_EXACT_MATCH`）和参与搜索的源选择（`vm.applySourceSelection(keys)` → `SearchSourcesState.applySelection`）。顶栏也提供全部分类入口（`home_all_categories`）与海报形状快捷菜单（`search_home_poster`）。
- 海报/卡片菜单里的显示选项含竖海报（`home_poster_portrait`）、横海报（`home_poster_landscape`）以及「换源」子菜单（`home_switch_source`，列出订阅源供 `vm.switchSubscribe` 快速切换当前源仓）。

### 卡片点击分发与卡片菜单

卡片点击集中在 `ui/page/VodCardAction.kt`，有两个不同入口，不能混用：

1. `Context.dispatchVodCardClick(video, onAction)`（首页卡片、`PartitionListActivity` 的普通分区列表使用）：按纯函数 `resolveVodCardTarget` 依次判定：
   - `video.action` 非空 → `VodCardTarget.Action`，交给调用方 `onAction`（首页 `vm.handleAction`、列表页 `vm.runAction` 执行源自定义动作）。
   - `video.tag == "folder"` → `VodCardTarget.Folder`：打开 `PartitionListActivity.startForFolder(context, folderId, name, sourceKey)`；`id` 为空时只弹 `toast_folder_data_missing` 不跳转。
   - 非「仅搜索源」且 `hasOpenableDetailId()` → `VodCardTarget.Detail`：「仅搜索源」指 `sourceKey` 为空或该源 `isIndexSource == true`（`isSearchOnlySource`）；可打开详情 id 要求 `id` 非空且不以 `"msearch:"` 开头。命中后调 `jumpToDetail` 启动 `DetailActivity`。
   - 其余情况 → `VodCardTarget.Search`：调 `jumpToSearch(title)`，即 `PageRoute.SEARCH.start(context, title)` 直接带片名打开搜索页。
2. `Context.openVodCardOrDetail(video)`（搜索结果卡片、`PartitionListActivity` 的静态结果列表使用）：只特判文件夹（`tag == "folder"` 时 `openVodFolder`），其余一律直接 `jumpToDetail`。搜索结果的条目本来就属于确定站点，不再按 `isIndexSource` 退回搜索页。

`jumpToDetail`（`ui/page/Jump.kt`）用 extras 传 `id`、`sourceKey`、`title`、`picture`、`collect`（布尔，默认 `false`）启动 `DetailActivity`。卡片长按或菜单键弹 `CouiVodCardMenu`（状态由 `rememberVodCardMenuState(lookupCollected, onCollectToggle)` 管理），提供收藏/取消收藏（查询与写入各 ViewModel 的收藏仓库）和按名称搜索相似内容等操作；详情页内嵌卡片也复用同一个菜单组件。

### 分类、文件夹与搜索汇总列表页

`PartitionListActivity` 有三种打开方式，通过 `EXTRA_MODE` 区分：

- `startForPartition(context, sort)`：`MODE_PARTITION`，把 `MovieSort.SortData` 序列化进 `EXTRA_SORT`，分页加载该分类列表，卡片点击走 `dispatchVodCardClick`。
- `startForFolder(context, folderId, folderName, sourceKey)`：`MODE_FOLDER`，把文件夹 id 包装成 `SortData` 并额外传 `EXTRA_SOURCE`（来源站点），用于打开 `folder` 类型卡片。
- `startForSearch(context, videos, title)`：`MODE_SEARCH`，在 IO 协程把已有视频列表序列化为 `EXTRA_VIDEOS` 后再回主线程启动（列表不跨进程二次请求），用于搜索结果页按站点查看全部结果，卡片点击走 `openVodCardOrDetail`。

## 记录、收藏与追剧

### 记录 tab（历史与收藏）

记录页宿主 `RecordsPageHost` 提供 `HistoryViewModel` 与 `CollectViewModel`，交给 `CouiRecordsPage` 渲染。

界面骨架与交互：

- 顶栏是 COUI `LargeTopAppBar` 加 `SegmentedControl` 分段切换「历史」「收藏」（`commitOnRelease = true`，松手才提交切换）；顶部管理/删除按钮区用 `AnimatedContent` 在普通态与编辑态动作之间切换。
- 历史与收藏各自维护独立的 `LazyGridState`，来回切分段保持各自的滚动位置。列表加载中和空态用 `CouiLoadStateOverlay` 或对应空态视图呈现；删除确认统一走 `CouiRecordsDialog` 确认弹窗。
- 历史网格用横向卡片列数 `WindowSize.rowColumns(width, 3)`（最多 3 列，按 200dp 目标卡宽排布）。收藏网格用 `WindowSize.gridColumns(width, collectColumns)`，最小列数取偏好设置的 `collectColumns`（`COLLECT_COLUMNS`，2 或 3）。
- 编辑态 `editMode` 和选中集 `selected` 收在各自的 ViewModel 里（不在 Composable 本地另存一份）。切换历史/收藏分段时退出编辑并关闭确认弹窗。列表数据刷新时按现存记录 id 调用 `pruneSelection` 收敛选中集，选中集为空时收藏 ViewModel 自动退出编辑态。点击卡片在编辑态切换勾选、非编辑态打开目标详情；长按在非编辑态请求单条删除确认、在编辑态切换勾选。

数据来源与删除规则：

- 历史列表来自 `HistoryRepository`（Room，`androidx.room3`）的 Flow 观察，百分比进度订阅 `PlaybackProgress.percents`（`StateFlow<Map<String, Int>>`）展示卡片进度。`HistoryViewModel` 订阅 `UiSettingsStore.state.map { it.incognito }`，无痕开启时显示 `history_incognito` 空态、不展示历史条目也不展示进度百分比；`UiEvents` 的 `HistoryChanged` 驱动刷新历史相关查询。
- 历史删除由 `HistoryViewModel` 调 `WatchProgressStore.clearOwners(owners)`，单条/选中与清空记录入口都把对应 `owner` 集交进去。`WatchProgressStore` 在单线程队列里级联删除续播位置、登记作废键，经 `PlaybackPorts.discardStartedContentOf` 解除在播接管归属，并移除对应历史百分比（`PlaybackProgress.forgetMany`）。历史表自身的条数裁剪在写入侧 `RoomHistoryRepository` 的 `dao.reserver` 完成，不会级联删续播点（细则见 `播放服务.md`「进度统计与存储」）。`owner` 取历史记录的 `sourceKey|vodId`。
- 收藏列表由 `CollectViewModel` 在 `Dispatchers.IO` 收集 `CollectRepository.observeAll()`，并按 `AppBootstrap.subscriptionCid` 变化重算失效源标记 `unavailableKeys`。两类条目会被标进 `unavailableKeys` 供列表标灰提示：收藏所属订阅 `cid` 不在当前订阅列表 `SubscribeList.vodUrls()` 中；或属于当前/空 `cid` 但源配置里已无 `sourceKey`。删除选中在 IO 协程逐条调 `collect.deleteVodCollect(id)` 并置 `_placementAnim` 触发放置动画，全部删除调 `collect.deleteVodCollectAll()`。删除收藏只删收藏记录，不清除续播进度。

### 追剧 tab

追剧页由 `FollowingPageHost` 提供 `FollowingViewModel`，渲染 `CouiFollowingPage`（`ui/page/CouiFollowingPage.kt`，子组件在 `CouiFollowingContent.kt`）。

- 状态合成：`FollowingViewModel` 组合 `follows.observeAll()`（订阅追剧表）、`FollowWatched.state`（已看记录）、`PlaybackProgress.percents` 以及集数总表快照，生成 `FollowingUiState` 与 `List<FollowEntry>`。每条 `List<FollowEntry>` 元素含 `follow: FollowRowModel`、`history: VodInfo?` 与 `watchedDays: Set<Int>`。它收集 `UiEvents` 的 `HistoryChanged` 重新查询匹配的历史记录。无痕开启时 `playedPercents` 置空且不挂历史记录，关闭无痕后恢复。顶部背景模糊采样规则与主页一致。
- 星期筛选：页面内 `selectedDay: Int?` 默认 `null`，`null` 表示「本周」视图。`CouiFollowingHeader` 渲染星期 chip 行，含「本周」chip、今天日期轮廓提示和当天未看完更新数角标 `dayCounts`。`dayCounts` 的计算方式是把每条追剧的更新星期集合减去 `watchedDays` 后按星期计数。点击 chip 把 `selectedDay` 设为对应星期值或点回本周 `null`。
- 列表过滤与排序由纯函数 `FollowListRules` 决定。`visible(items, day)` 在 `day == null` 时返回全部并按加入时间 `addedTime` 倒序；在 `day != null` 时只保留排期 `updateDays` 包含该天的条目，并按 `updateHour` 升序、同小时按 `addedTime` 倒序排。列表分组标题随当前视图区分本周/单日文案，空结果时提示当天无更新（`following_day_empty`）并可一键回本周视图。
- 已看判定：`FollowListRules.isWatched(entry, day)` 在指定天视图看 `day in entry.watchedDays`；在本周视图要求该剧有更新排期且全部排期天都在 `watchedDays` 内。卡片 `CouiFollowCard` 展示海报（支持 `tmdbLookup` 海报查询）、片名、更新星期与更新时间文案、已看/未看标记、集数进度与进度条，卡片上的状态菜单 `CouiFollowStatusMenu` 可手动切换已看状态。点击与长按在非编辑态打开详情/触发菜单、在编辑态切换选中。
- 顶栏与删除确认：非空列表顶栏有「编辑」入口（编辑态变成「完成」）、删除所选（`common_delete_selected`，带数量提示）和清空追剧（`following_clear`）。所有删除都经 `CouiFollowingDialog` 弹确认框，确认后才调用 ViewModel 动作。确认框分 `ClearAll`、`DeleteSelected(count)`、`DeleteItem(item)` 三种密封类型，文案分别对应清空全部、删除所选和移除单部说明。

## 详情页

### 入口、目标切换与状态

`DetailActivity` 承载 `DetailScreen(activity, vm)`，ViewModel 是 `DetailViewModel`（同时实现 `TmdbPosterCache`）。首次创建走 `vm.initFromIntent(intent)`，Activity `onNewIntent` 走 `vm.pushTargetFromIntent(intent)`。`DetailViewModel` 用 `DetailNavStack` 保存当前目标，`Target` 含 `vodId`、`sourceKey`、`title`、`picture`、`fromCollect`。`DetailNavStack.MAX_DEPTH = 1`：栈内已有相同 `vodId + sourceKey + title` 时不重复 push，`pop()` 在只有一条记录时返回 `null`。因此详情返回键不做页内多级详情回退，目标替换直接由 `applyTarget` 切换并重置页面数据。

页面状态聚合为 `DetailUiState`（`shared/ui/src/jvmSharedMain/kotlin/com/github/avbox/osc/ui/DetailUiState.kt`），字段按域分组如下：
- 基础数据：`pageState`（`DetailPageState.Loading` / `Empty(msg)` / `Ready`）和 `info: VodInfo?`。
- 收藏与追剧：收藏态 `collected`；追剧排期 `followed`、`followUpdateDays`、`followUpdateHour`（默认小时 21）。
- 源与选集：当前源名与可选源 chips（`currentSourceName`、`sourceChips: List<DetailSourceChip>`、`sourcesSearching`）；清晰度选项 `qualityOptions`、`qualitySelected`。
- 播放模式：`playMode`（`DetailPlayMode.Detail` / `Inline` / `Fullscreen`）和 `fullScreen`。
- TMDB 数据：`tmdbDetail`、`tmdbLogoPath`、`tmdbEpisodeMeta`、`tmdbHeroImages`、`tmdbHeroBackdrops`、`tmdbPosterPath`、`tmdbPerson`。

用户动作通过 `DetailHost` 接口回调，包括 `onPlay`、`onMusic`、`onCast`、`onCollectToggle`、`onFollowSave`、`onEpisodeClick`、`onFlagClick`、`onQualitySwitch`、`onSourceSwitch`、`onToggleReverse` 和各 `ensureTmdb*` 懒加载方法。

### 播放入口偏好与三种播放模式

播放入口的策略写在纯函数 `DetailPlaybackPolicy` 和 `DetailInlineGate`（`shared/ui/src/jvmSharedMain/kotlin/com/github/avbox/osc/ui/DetailPlaybackPolicy.kt`，各有单测），UI 不自行写分支：

- 偏好枚举 `DetailPlayEntryMode`：`Fullscreen`（0，默认）与 `Inline`（1），存于 `UiSettingsStore.detailPlayEntryMode`（`KVKeys.DETAIL_PLAY_MODE`）。
- `DetailInlineGate.effectivePreference(preference, smallestWidthDp, portrait)` 只有在偏好为 `Inline`、最小宽度 `< 600` 且当前竖屏（`portrait == true`）时才生效返回 `Inline`，其余一律返回 `Fullscreen`。偏好设置页的「详情播放方式」行同样只在 `platformSmallestWidthDp() < 600 && !screenOrientationLandscape()` 时显示。
- `DetailPlaybackPolicy.plan(entry, preference, resumable)` 返回 `DetailPlaybackPlan(startPlayback, targetMode, stopPlayback)`：
  - `PlayCapsule`（播放胶囊）和 `Episode`（点击选集）：起播，`targetMode` 按上述偏好取 `Inline` 或 `Fullscreen`。
  - `Line`（切线路）和 `Cast`（投屏）：不自动起播、不改变 `playMode`。
  - `ExitFullscreen`（退出全屏）：不起播，`stopPlayback = true`，目标模式回到 `DetailPlayMode.Detail`。
  - `SwitchRollback`（换源失败回滚）和 `MusicReturn`（音乐页返回）：不改 `playMode`，仅当 `resumable == true` 时起播。

三种 `DetailPlayMode` 对应的画面结构（`DetailScreen.kt`、`DetailLayout.kt`）：

- `Detail`（详情态）：不显示页内播放器框，顶部展示完整 Hero 海报背景。`PlayContainer` 仍在页面挂载体系内（页面生命周期与播放器容器挂摘见 `播放服务.md`「挂摘、遮黑与内核复用」）。
- `Inline`（页内小窗）：顶部是固定 16:9 播放器区域，宽度取屏幕短边，高度为短边乘 9/16。高度不随片源真实比例变化（宽银幕或 4:3 片源在框内 letterbox），保证进出小窗时下方列表位置稳定。播放器下方紧跟紧凑头 `CouiDetailInlineHeader` 和内容列表。进入/退出全屏时通过 `morph` 动画在顶部 Hero 区和播放器框之间插值高度（`headerMorphHeight`），并画状态栏遮罩 `DetailStatusScrim`。
- `Fullscreen`（全屏态）：由 `DetailFullScreenFrame.fullBox(rotating, full, isLandscapeNow)` 计算全屏容器框，`fullBox` 为真时播放器铺满屏幕。全屏且横屏时的选集面板从右侧滑出（`CouiSheetOrientation.End`），其余场景从底部弹出（`CouiSheetOrientation.Bottom`）。海报缩略过渡由 `DetailOverlayLayer` 里的 `DetailMorphPoster` 画在两个 `DpRect`（Hero 图区域与紧凑头缩略图区域）之间，避免搬动 Surface 造成闪帧。

### 页面内容区块

详情列表 `CouiDetailContent`（`shared/ui/src/androidMain/kotlin/com/github/avbox/osc/ui/CouiDetailContent.kt`）是一个 `LazyColumn`，内容依次是：

- 头部区 `detail_header`：在同一槽位叠放完整 Hero `CouiDetailHero` 和紧凑头 `CouiDetailInlineHeader`，按滚动/过渡进度 `LocalDetailPlayProgress` 交叉控制 alpha 与高度偏移。Hero 在进度小于淡出阈值时可见，紧凑头在进度越过阈值后可见；不可见的分支用大幅负偏移移出画面避免误触。
  - `CouiDetailHero` 展示海报背景与取色（回调 `onPosterPicture`、`onSeed`），片名与原名（`info.en`），以及年份/地区/类型/备注（`note`）元信息。简介经过去 HTML 标签处理（`removeHtmlTag(info.des)`）。操作按钮有播放（`onPlay`）、音乐（`onMusic`）、投屏（`onCast`）、收藏（`onCollectToggle`）和追剧提醒。源切换组件 `CouiDetailSourceSwitcher` 在已有 `currentSourceName`、已有 `sourceChips` 或正在搜索换源 `sourcesSearching` 时显示。
  - `CouiDetailInlineHeader` 展示左侧缩略海报（`DetailInlinePosterWidth` × `DetailInlinePosterHeight`）、片名、备注/年份/地区拼成的 ` · ` 分隔 meta、最多 3 行简介，下方是 `CouiDetailSecondaryActions`（音乐、投屏、追剧提醒、收藏）。
- 选集行 `episodes`：当前线路 `info.playFlag` 下 `seriesMap` 非空时显示 `CouiDetailEpisodeRow`，提供选集列表预览、打开完整选集弹窗（`onEpisodeSheetOpen` → `CouiEpisodeSheet`）、反序排列（`onToggleReverse`）以及线路/清晰度相关操作。选集弹窗 `DetailEpisodeSheet` 的 `showQuality` 参数传 `layout.full`，全屏态展示清晰度选择。清晰度列表来自解析结果经 `PlayUrlOptions.names` 提取的 `qualityOptions`。
- TMDB 信息区 `tmdb_info`：`CouiTmdbCastSection` 展示演职员/相关条目。子项可见或需要时才按需触发加载，入口是 `DetailHost.ensureTmdbDetail` / `ensureTmdbLogo` / `ensureTmdbPerson` / `ensureTmdbPosterPath` 等方法。加载由 `DetailViewModel` 调 TMDB 加载器填充对应字段，加载态由 `DetailTmdbStates` 管理。
- 背景与氛围色：`DetailBackdropLayer` 维护页面背景模糊采样（`rememberCouiBackdrop`）与 Hero 平铺背景（`flatHeroBackdrop`）。`flatHero` 由 `flatHeroLayout(smallestScreenWidthDp, screenWidthDp, screenHeightDp)` 判定大屏平铺布局。点海报 `onPosterPicture` 更新背景大图和取色种子。

追剧提醒弹窗 `CouiFollowReminderSheet` 在打开时把本地编辑态初始化为当前 `followUpdateDays`（解码后为空则默认 `{0}`，即周日）与 `followUpdateHour`（默认 21），用户勾选星期和小时后点保存调 `host.onFollowSave(days, hour)` 并关闭弹窗。

### 换源、切线与历史写入

- 换源搜索：`DetailSourceSwitchCoordinator` 用独立的源查询对象（`DetailViewModel` 传入的 `searchCaller`）收集 `searchResult.flow`，把匹配到的同名/候选源更新到 `sourceChips`（`SourceChip(key, name)`）和 `sourcesSearching`，当前源名由 `info.sourceKey` 解析。手动换源会立即停播并把当前进度继承到新源（新源已有历史进度不覆盖），失败时回滚到换源前的 `DetailSourceStash` 并从停播处续播，`DetailSourceStash` 保留最后一次可播的片源信息。无快照可回滚时保持空态或关页。回滚与进度迁移细则见 `播放服务.md`「内核细节、换源与轨道字幕」及「恢复点与进度条门控」。
- 切线路与切集：`onFlagClick` 切线路时置 `manualLineSwitchPending` 和目标集索引，并暂时清空 `qualityOptions`。点集（`onEpisodeClick`）属于非换线操作，会清掉手动换线标记。进度键含线路名，手动换线的位置迁移由 `PlaybackStarter.play()` 前的 `migrateProgressOnLineSwitch()` 处理。点集/切线都会经 `commitVodInfo` 更新 `VodInfo` 快照驱动 UI。
- 历史写入：`DetailViewModel` 不参与历史卡片建卡，历史卡片由引擎进度统计链路的 `WatchHistoryTracker` 在有效观看满 3 秒时统一写入（见 `播放服务.md`「进度统计与存储」）。详情页的 `DetailPlaybackSyncCoordinator` 只负责同步选集、画质选项与持久化播放配置；其中 `persistedPlayerCfg` 变化同步回 `VodInfo.playerCfg` 时，经 `HistoryWriter.updateData` 只更新已存在历史行的 `dataJson`，不新建行也不改 `updateTime`。
- 自动进入音乐页：详情页在 `ON_RESUME` 时打开 `musicWatch` 监听，发出过起播信号（`playSignal > 0`）后置 `musicArmed = true`。当 `musicAutoOpenPage`（`KVKeys.MUSIC_AUTO_OPEN_PAGE`，`UiSettingsStore`）为真且播放被判定为音乐内容（`activity.musicPlaybackDetected()`）时，调 `activity.handOffToMusicPlayer()` 交接给音乐页。交接时关闭 `musicArmed`，交接失败时每隔 300ms 重试一次。用户点详情页的「音乐」按钮（`onMusic`）直接走显式交接，不需要等自动检测条件。交接时的容器与 `handedOver` 规则见 `播放服务.md`「挂摘、遮黑与内核复用」。

## 播放控制层与音乐播放页

### 视频控制层结构

`PlayContainer` 把 Compose 控制内容挂到播放器控制器上：`controller.setPlayerContent { PlayerSurfaceHost(controller) }`。`PlayerSurfaceHost`（`ui/player/PlayerSurfaceHost.kt`）包一层 `AppThemeHost(manageStatusBarIcons = false)`，在同一个全屏 `Box` 里按顺序叠放：

1. `DanmuCanvas`：用 Compose 绘制 `state.danmuItems` 弹幕。绘制时钟采样 `DanmuClockSample(positionMs, advancing, speed)` 从控制器读播放进度、是否播放中和倍速；当 `inlineMode` 或 `pipMode` 为真时 `visible = false`。
2. 外挂字幕与内嵌字幕：外挂字幕 `AndroidView`（`controller.subtitleView`）与内嵌字幕 `AndroidView`（`controller.exoSubtitleView`）用 `Modifier.videoRectLayout(controller.state.videoRect)` 对齐画面。它们按 `state.videoRect` 的像素位置和宽高精确对齐视频画面区域（`rect` 为空时铺满宿主）。挂载工厂里 `adopt(view)` 先移除旧父容器再返回同一个 View 实例，避免复用 View 时报“already has a parent”。`controller.lyricView` 也用一个全屏 `AndroidView` 挂载（歌词独立于字幕缓存，不随字幕清理销毁）。
3. PiP 精简层（`pipMode` 为真时生效，这一节是 PiP 界面收敛的唯一详细说明处）：
   - 外层播放器 `Box` 和 `AndroidView` 在同一组合槽位切 `fillMaxSize()`，不在分支间搬动 `AndroidView`，避免 SurfaceView 换父重建。同时隐藏海报、页面与浮层、控制层和手势层。
   - 只画 `PlayerTipLayer`，并在 `!tipVisible` 时画 `PlayerLoadingLayer`。
   - 上述外挂字幕、内嵌字幕和歌词三个 `AndroidView` 用 `graphicsLayer { alpha = if (pipMode) 0f else 1f }` 透明隐藏（不销毁 View、不改 `visibility`，防止重挂抖动）；弹幕已由第 1 项的 `visible = false` 停画。
4. `CouiPlayerOverlay`：完整的控制界面与手势层，`state.pipMode` 为真时内部直接返回不渲染。

所有控制界面读取同一个 `PlayerUiState`（`controller.state`，类型在 `shared/ui/src/jvmSharedMain/kotlin/com/github/avbox/osc/player/state/PlayerUiState.kt`），动作回调 `PlayerActions`（`controller.actions`）。`CouiPlayerOverlay` 各区域如下：

- 手势层 `videoGestureLayer`：当 `state.overlayPanelOpen` 为真（有选择/参数/弹幕/字幕面板打开）时不创建手势会话；普通状态由 `gestureActions.beginSession(...)` 创建会话处理点击、滑动 seek、上下滑亮度音量和长按倍速。偏好设置「禁用手势」写 `KVKeys.GESTURE_CONTROL_DISABLED`（`UiSettingsStore.gestureControlDisabled`），作为 `verticalSlidingDisabled` 禁止上下滑动手势，同时在直播 `ComposeLiveController.canHandleGesture` 中拦截手势。
- 顶栏与底栏：顶栏 `PlayerTopBar`（`ui/player/PlayerTopBar.kt`）按横屏 `showActionsInTopBar` 决定右侧动作是否放顶栏（`previewMode` 预览态只保留少量顶部区域），处理刘海/挖孔 `WindowInsets` 安全区与系统电量时间等状态。底栏 `PlayerBottomBar` 用底部黑色半透明渐变背景承托进度条与动作按钮：竖屏（`portraitActions`）把更多操作按钮放到底栏，`inlineMode` 小窗态在右下角额外画全屏进入按钮（`player_ic_fullscreen` → `actions.onFullscreenClicked`）。顶/底栏显隐用滑动动画 `PlayerSlideVisibility`，按 `topLeftVisible`/`topRightVisible`/`controlsVisible` 驱动。
- 侧按钮 `PlayerSideButtons`：只在非 `inlineMode` 且锁屏层不是 `LockVisibility.GONE` 时显示——左侧是画面方向旋转按钮（未锁定时可见，`onRotateClicked`），右侧是锁定/解锁按钮（`onLockClicked`）。
- 加载、错误与 OSD：缓冲圆环 `PlayerLoadingLayer` 只在 `loadingVisible && !tipVisible` 时淡入淡出。加载/错误遮罩 `PlayerTipLayer` 由 `state.tipVisible` 决定，提示状态由 `PlayContainerOverlays` 写入 `applyTip`，遮罩自身不拦截触摸点击。信息 OSD `PlayerInfoOsd` 按 `state.infoOsdVisible` 显隐；`CouiPlayerOverlay` 里常驻一个每秒执行一次的协程调 `actions.refreshSystemInfo()` 刷新系统状态信息。
- 提示气泡：手势滑动提示 `PlayerSlideHint`、进度跳转提示 `PlayerSeekHint`（各自在可见后延迟 1000ms 自动调隐藏回调）、长按倍速提示 `PlayerSpeedBoostHint` 和居中网速提示 `PlayerNetSpeedCenter`。
- 投屏覆盖层：不在 `CouiPlayerOverlay` 内，而是由详情页 `DetailLayout.kt` 的 `PlayerCastOverlay` 挂在页面层；设备发现与选择面板在 `CastSheet.kt` / `CastDiscovery.kt`（`DisposableEffect` 以 `discovery` 和扫描代次为 key 启停扫描，重新进入扫描时复位超时标记）。

### 播放器内弹出面板

`CouiPlayerOverlay` 统一在尾部根据 `PlayerUiState` 上的 payload 状态挂出各个面板，关闭时调对应的 `dismiss*()` 清空状态；播放器通用面板方向走 `playerSheetOrientation()`（横屏右侧、竖屏底部）。

- 通用单选 `CouiPlayerSelectSheet`：消费 `state.selectDialog`（`SelectDialogState`：标题、选项列表、默认选中下标和选中回调），用于音轨、字幕轨等简单选择列表。
- 参数面板 `CouiPlayerParamsSheet`：顶部两个 tab `ParamsTab.Playback`（播放参数）和 `ParamsTab.Picture`（画质），用 `state.paramsTab` 和 `state::selectParamsTab` 切换。
  - 播放 tab `CouiPlaybackParams`：展示倍速（`sheet.speed`）、解码方式（外部传入的 `decodeChoice`）、画面比例（`sheet.scale`）和播放内核/更多选择（`sheet.player`）。下方是信息 OSD 开关（`osdVisible` / `onToggleOsd`）和片头/片尾时间点（`timeStartText` / `timeEndText`）。
  - 画质 tab `CouiPictureParams` 调节项：调色滑条（饱和度、对比度、亮度、伽马、色相、色温、锐度、阴影等，对应 `player_picture_*` 文案，滑条拖动只改本地 `tuning` 副本）。下方还有预设风格组 `CouiPicturePresetGroup`（`PicturePreset` 各预设文案，含自定义预设）、Anime4k 参数组 `CouiPictureAnime4kGroup`（开关、去模糊与锐化选项，不可用时显示提示）以及重置按钮。
  - 「按住对比」与提示：`CouiHoldChip` 实现「按住对比」，按住期间进入对比态，松开或离开组合时恢复；离开面板时的复位兜底与效果链侧规则见 `播放服务.md`「渲染、输出尺寸与画质效果」。当 `state.unavailableReason` 非空且不是恒等无参数状态时，按优先级显示隧道模式（`player_picture_unavailable_tunnel`）、HDR（`player_picture_unavailable_hdr`）或解码器不支持（`player_picture_unavailable_decoder`）提示。
- 弹幕面板（`CouiPlayerDanmuSheets.kt`）：
  - `CouiDanmuSettingSheet`：弹幕开关与颜色随机（`randomColor`）、弹幕速度档位、字号缩放、最大行数、透明度五个参数的草稿式编辑。面板内用本地 `remember` 状态保存草稿，「重置」调 `sheet.onReset()` 后回读最新设置同步草稿。应用修改经 `sheet.onSettingsApplied(forColor)` 写回 `DanmuSettingsStore`，对应 `DANMU_OPEN`、`DANMU_MAX_LINE`、`DANMU_SPEED`、`DANMU_ALPHA`、`DANMU_SIZE_SCALE`、`DANMU_RANDOM_COLOR` 六个键。弹幕会话开关状态由播放器控制层维护，换集复位规则见 `播放服务.md`「内核细节、换源与轨道字幕」。
  - `CouiDanmuSearchSheet`：手动搜索并绑定在线弹幕源的搜索面板。
- 字幕面板（`SubtitleSheets.kt`）：
  - `CouiSubtitleSheet`：提供字幕轨选择与关闭、在线/本地字幕入口及字幕样式调节。面板通过 `SubtitleSheetState.exoInternal` 区分 EXO 内置字幕与外挂字幕：内置字幕调字号缩放 `exoScale`（百分比）和位置 `exoPosition`；外挂字幕调字号（默认参考屏幕自适应字号 `SubtitleHelper.subtitleTextAutoSize`）和延迟等。样式参数持久化到 `SubtitleSettingsStore`，键为 `SUBTITLE_TEXT_STYLE`、`SUBTITLE_TEXT_SIZE`、`SUBTITLE_TIME_DELAY`、`SUBTITLE_EXO_SCALE`、`SUBTITLE_EXO_POSITION`。
  - `CouiSubtitleSearchSheet`：在线字幕搜索与挑选。字幕决策顺序、轨道指纹记忆 `TrackMemory`、长按关闭字幕持久化为 `#off` 和异步结果代际守卫的规则都在 `播放服务.md`「内核细节、换源与轨道字幕」。

### 音乐播放页

`MusicPlayerActivity`（`ui/MusicPlayerActivity.kt`）实现 `PlaybackPage` 持有引擎挂载，UI 为 `MusicPlayerScreen`（`ui/music/MusicPlayerScreen.kt`）。状态集中在 `MusicPlayerState`（`ui/music/MusicPlayerState.kt`），由 `MusicPlayerViewModel` 维护。

- 引擎挂载与播放生命周期：音乐页只作为播放器的显示宿主，进入音乐页不中断播放；从详情页交接过来走 `PlayContainer.handOverToNextPage()`（只摘不停播）。`handedOver` 与容器挂摘归属规则见 `播放服务.md`「挂摘、遮黑与内核复用」，1×1 槽位、不搬容器与纯音频渲染切换机制见 `播放服务.md`「渲染、输出尺寸与画质效果」。
- 界面结构：外层套 `AVBoxSubTheme`（按封面取色种子 `seed` 生成局部配色），底层铺封面模糊背景 `PosterBackdrop(state.artwork)`。主体 `Column`（上下加系统栏 padding）从上到下依次是：
  - 封面 `MusicCover`：方形边长取 `min(可用宽 * 0.84, 可用高)`，居中显示并在可用时通过 `onSeed` 回调封面取色。
  - 曲目信息 `MusicInfo`：主标题与副标题（`state.title`、`state.subtitle`）。
  - 歌词 `MusicLyrics`：仅当 `state.lyrics` 非空时显示（占据一个 `weight(1f)` 区域），按 `state.positionMs` 高亮当前歌词行，点击某一行歌词回调 `onSeek` 跳转到该行时间。
  - 波形进度条 `MusicWaveProgress`：按 `waveSeed` 生成波形幅度并缓存，叠加 `positionMs / durationMs` 进度和 `playing` 状态，支持拖动 seek。
  - 主控制行 `MusicControls`：上一首、播放/暂停（区分 `playing` 和 `buffering` 缓冲态）、下一首三个大按钮，两侧按钮用 `EggShape`（椭圆参数化异形 `Shape`）绘制为圆角蛋形底座 `ScallopControlButton`。
  - 底部四个动作 `MusicBottomActions`：播放模式、收藏、投屏和播放队列。循环切换播放模式含 `MusicPlayMode.SINGLE` 单曲循环、`LIST` 列表循环、`ORDER` 顺序播放三档，按 `toggled()` 顺序轮转，由 `MusicSettingsStore` 持久化在 `KVKeys.MUSIC_PLAY_MODE`。收藏切换以 `collected` 高亮，文案为 `common_collect` / `detail_uncollect`。投屏打开投屏设备选择；播放队列打开队列 sheet（队列打开时高亮）。另有 `MusicTipOverlay(state.tip)` 覆盖显示加载/错误提示，`MusicCastOverlay` 覆盖投屏状态。
- 播放队列弹窗 `CouiMusicQueueSheet`：显示当前队列 `queue`、当前播放索引 `queueIndex` 和曲目序号文案；选中某条时先关闭弹窗再回调 `onSelectQueue(index)` 切歌。队列项指定重播或去进度时，由 `MusicPlayerViewModel` 的 `SongAction`（`None` / `Replay` / `Play(index, removeProgress)`）处理。`removeProgress` 为真时经 `WatchProgressStore.clear(owner, key, discard = true)` 清掉旧进度并让该键作废，防止起播后立即跳回旧位置。
- 进度与历史：播放中的周期进度采样由引擎 `PlaybackProgressSampler` 统一负责（含 headless 和音乐页），音乐页在手动 seek、切歌、销毁等节点调 `player.saveCurrentProgress()` 立即显式落盘。音乐播放产生的历史卡片与点播共用引擎侧的 `WatchHistoryTracker`（有效观看满 3 秒写入）和 `HistoryWriter` 队列，音乐页不再在切歌 `playAt` 或 `onDestroy` 时单独写历史，无痕由写入侧与仓库层共同拦截。

## 直播页

直播页宿主是 `LivePlayActivity`，渲染 `LiveScreens.kt` 的 `LiveScreen` 与 `CouiLiveSheets.kt` 的两个弹层。UI 状态全部集中在 `LivePlayViewModel` 的单个只读流 `state: StateFlow<LivePlayUiState>`，字段包括 `frame`、`player`、`overlay`、`channelInfo`、`passwordDialogTarget`、`epg`、`timeshift`、`channelList`、`settings`。动作回调收集在 `LivePlayActions`（含 `player`、`list`、`settings`、`epg` 等分组）交回 Activity 执行。这样 UI 只读同一份快照，频道切换、EPG 更新和弹窗显隐不会各自维护互相打架的局部状态。

### 引擎模式与页面布局

直播与点播共用 `PlaybackEngine`：`LivePlayActivity` 首次进入经 `PlaybackService.engine(this)` 取引擎并调 `enterLive()`，后台回直播前台调 `enterLiveState()`。如果 `enterLiveState()` 返回 `true` 说明中间被点播页接管过，Activity 重新起播当前频道；如果引擎已释放或 `engine.player()` 与页面持有的 `kernelView` 不一致（如预热关闭、后台期间新建了引擎），会重建引擎、绑定新视图并重播当前频道；否则复位服务保留标记、按需重建渲染视图后 `resume()` 续播。退出页面调 `exitLive()`，引擎不可用时兜底 `kernelView?.release()`。引擎侧模式切换顺序、`liveMode` 归属判断、`PLAYER_IS_LIVE` 标记、切台与换解码方式的 release 路径见 `播放服务.md`「直播接管、预载与投屏」。最近频道保存在 `KVKeys.LIVE_CHANNEL`，直播源地址和历史配置保存在 `KVKeys.LIVE_API_URL` 与 `KVKeys.LIVE_API_HISTORY`。

页面布局（`LiveReadyContent`）按 `state.frame.isFullBox` 分两态：

- 非全屏：`Column` 自上而下是播放器区域 `PlayerArea`（高度为屏幕短边的 9:16，最小 150dp、最大 `长边 / 2`，加 `statusBarsPadding`）、频道信息区 `ChannelInfoSection` 和频道列表 `ChannelListSection`（`Modifier.weight(1f)` 占满剩余高度）。播放就绪后顶部状态栏区域由 `LiveStatusScrim` 铺纯黑，与详情页小窗播放态一致；状态栏图标随底色切换，黑色区域用浅色图标，加载态与空态的页面背景按主题决定图标明暗。
- 全屏（`isFullBox`）：`PlayerArea` 直接 `fillMaxSize()`，隐藏下方频道信息和频道列表，界面只保留画面和覆盖层；覆盖层 `state.overlay.visible` 显示时提供左上角退出全屏按钮（`live_exit_fullscreen`）。

`PlayerArea` 内叠加的画面辅助层（全屏与否共用）：

- 切台快照：换台加载期间若 `player.snapshotVisible` 为真，先铺一张全屏黑底加最近画面截图 `snapshotBitmap` 的 `Image`（`ContentScale.Fit`）并叠一个小圆环，遮住 Surface 换流期间的旧台画面或黑屏。
- 加载圆环：没有快照覆盖且 `playState` 为 `PREPARING` 或 `BUFFERING` 时，在画面中心画 40dp 圆环。
- 分辨率标签：左上角 `resolutionVisible` 为真且 `resolutionText` 非空时显示半透明黑底小胶囊（12sp 白字）。
- 手势提示：中央 `gestureHintText` 非空时显示半透明圆角黑底提示（如音量、亮度、切换提示）。
- 时移回看条：处于时移回看态（`timeshift.isBackState`）且覆盖层显示时，底部显示 `TimeshiftBar`（播放/暂停按钮、回看进度拖动 `onTimeshiftSeek`）。
- 右上角角标按钮 `PlayerCornerButtons`：非全屏时常驻在画面右上角，全屏时随 `overlay.visible` 出现。包含「节目单」（`live_epg`）和「设置」（`live_settings`）两个按钮，对应弹层打开时保持激活外观。视频画面本体由 `LiveVideoLayer` 根据组合上报的 `LiveVideoRects(outer, inner)` 矩形把引擎视频容器摆到对应位置（隐藏播放器时传 `null`）。

手势与频道交互：

- 直播手势由 `ComposeLiveController` 处理（画面点击显隐覆盖层、上下滑亮度音量等，`gestureControlDisabled` 为真时 `canHandleGesture` 拒绝处理手势）。
- 频道信息区 `ChannelInfoSection`：显示当前频道名称与当前节目信息，节目处于回放时标「回放中」（`live_replaying`），普通直播标「正在直播」（`live_on_air`）。
- 频道列表 `ChannelListSection`：分组头 `GroupHeaderRow` 显示组名、展开/折叠状态和锁定图标（密码组标 `live_need_password`），分组展开后列出 `ChannelRow`（当前选中行高亮）。不在 `confirmedPasswordGroups`（当前会话已验证通过的分组集合）内的锁定分组，经 `LiveChannelRows.lockedGroups` 计算保持锁定。点击锁定目标时把目标 `(groupIndex, channelIndex)` 写进 `passwordDialogTarget`，弹出 `LivePasswordDialog`（密码输入框 + 提示 `live_password_hint`），确认输入后校验解锁并继续选台。

### EPG 与直播设置面板

`CouiLiveSheets.kt` 提供两个面板：

- `CouiEpgSheet`：标题显示「节目单」或当前频道名（`live_epg_of`），带取消/确认按钮。无节目数据时显示 `live_epg_empty`；有数据时列出节目条目，正在播出的条目高亮「正在播出」（`live_now_playing`），支持回看的条目带「回看」（`live_replaying`）标识。点击某行节目回调 `onRowClicked(index)`，由 Activity 处理直接播放/时移回看并决定是否关闭弹层。
- `CouiLiveSettingsSheet`：顶栏标题 `live_settings`。分组内容由纯快照 `LiveSettingsSnapshot.of(source, channel, sourceIndex)` 从 `LiveSettingsSource` 映射成 `LiveSettingsGroupUi` 列表，再经 `LiveSettingsRules.visibleGroups` 过滤可见分组。`LiveSettingsSnapshot` 位于 `shared/ui/src/jvmSharedMain/kotlin/com/github/avbox/osc/ui/LiveSettingsSnapshot.kt`。分组按 `groupIndex` 固定含义如下：

| `groupIndex` | 内容 | 选中/开关来源与显示条件 |
|---|---|---|
| 0 | 当前频道线路/源列表 | 选中项为当前源下标 `sourceIndex`。只有当 `LiveSettingsRules.hasChannelSource` 为真（频道 urls 非空且 `sourceIndex` 在有效范围内）时才显示。无多源可切时整组隐藏，同时隐藏分组 1、2（见 `LiveSettingsRules.visibleGroups`） |
| 1 | 画面比例 | 选中项取 `LivePlayerManager.livePlayerScale`（无多源可切时随线路组一并隐藏） |
| 2 | 解码方式 | 选中项取 `LivePlayerManager.livePlayerType`（EXO 硬解/软解等，见 `播放服务.md`「内核细节、换源与轨道字幕」） |
| 3 | 连接超时档位 | 选中项取 `LiveSettingsStore.connectTimeoutIndex`（`LIVE_CONNECT_TIMEOUT`） |
| 4 | 开关组（`switchRow = true`） | 4 个开关项依次对应 `LiveSettingsStore` 的 `showTime`（`LIVE_SHOW_TIME`）与 `showNetSpeed`（`LIVE_SHOW_NET_SPEED`）。另两项是 `channelReverse`（`LIVE_CHANNEL_REVERSE`）和 `crossGroup`（`LIVE_CROSS_GROUP`）。按勾选态显示而不按单选高亮 |
| 5 | 直播源分组 | 选中项取 `ApiConfig.liveGroupIndex`（分组列表持久化在 `LIVE_GROUP_LIST`） |
| 6 | 直播配置源/线路历史 | 选中项由 `LiveSettingsRules.currentConfigIndex(isLiveFollowVod, liveConfigUrls, currentUrl)` 计算：「跟随点播」（`liveFollow`）作为合成第 0 项，历史项下标在其后偏移 +1。非直播接口线路模式（`!isLiveApiLineMode`）时 `longPressDelete = true`。长按某项回调 `onItemLongClick(item.itemIndex - 1)` 调 `LivePlayActivity.removeLiveConfigHistory` 从历史地址列表删除 |

## 搜索页

搜索页 `SearchScreen`（`ui/SearchScreen.kt`）由 `PageRoute.SEARCH` 经 `PageContainerActivity` 打开，`initialQuery` 取自 Intent 的 `EXTRA_SEARCH_TITLE`（首页底栏直接打开时为空串）。ViewModel 是 `rememberSearchViewModel(initialQuery)` 创建的 `SearchViewModel(initialTitle)`。页面把它的多条流汇成一个 `@Immutable` 快照 `SearchUiState`，字段包括 `results: List<SearchSourceResult>`、`running`、`hotSearch`、`suggest`、`history`、`searchedTitle`、`exactMatch`、`sitesEmpty`、`resultLayout`、`incognito`。所有子区域读同一快照避免状态不同步。

- 顶栏 `SearchTopBar`：返回按钮回调 `onClose`（即关闭 `PageContainerActivity`），中间是搜索输入框（`search_field_hint`）。清空按钮调 `resetSearch` 清空输入词、重置源筛选并调 `vm.reset()`。布局切换按钮 `CouiLayoutSwitchAction` 在 `SearchLayout.Horizontal` 和 `SearchLayout.Vertical` 之间切换，写回 `vm.setResultLayout`。
- 联想与提交：输入词变化时 trim 后为空则调 `vm.clearSuggest()`，非空且长度大于 1 时先 `delay(SuggestDebounceMs)` 防抖再调 `vm.fetchSuggest(t)`。提交搜索（`submit`）在 trim 非空时才执行：收 IME、清焦点、把源筛选 `selectedSource` 重置为 `null`、更新输入框文本并调 `vm.search(t)`。初始搜索词非空时不自动抢焦点弹键盘（`searchFocusPending` 初值为 `initialQuery.isBlank()`），用户手动聚焦后清除该标记。点击内容空白处清焦点收键盘。
- 搜索源与并发规则：参与搜索的源由 `SearchSettingsStore` 的 `SOURCES_FOR_SEARCH` 和 `SEARCH_SOURCES_EMPTY`（显式选零个源的状态）决定，首页搜索设置弹层用 `SearchSourcesState` 修改同一选择。并发搜索线程数由 `SEARCH_THREADS` 决定。`SEARCH_EXACT_MATCH`（`exactMatch`）控制结果是否只保留精确匹配项，并影响无结果空态文案：精确匹配开启且无匹配时显示 `search_no_exact_result`，否则显示 `search_no_result`。
- 无源、空闲与结果三种主区状态：
  - `sitesEmpty` 为真时显示 `SearchNoSitePane`（`search_no_site` 提示无可用搜索站点）。
  - 未出结果的 `SearchIdlePane`（`CouiSearchIdleContent`）：`incognito` 为真时显示无痕提示 `search_incognito` 且不展示历史；非无痕时显示搜索历史标签（支持单条删除 `onRemoveHistory` 和清空历史 `onClearHistory`）以及热搜词 `hotSearch`。搜索提交时经 `HistoryHelper.setSearchHistory(t, UiSettingsStore.current.incognito)` 写历史，无痕下不落库。输入非空时显示联想词 `suggest` 列表供点选搜索。
  - 结果区 `SearchResultPane`（`SearchResultsSection`）：
    - 支持按源筛选：横向/竖版结果布局分别用源 chip（`CouiSearchSourceChip`）或侧栏筛选（`CouiSearchRailFilterField` 搜索站点名输入框 + `CouiSearchRailItem` 站点项，间距 12dp）设置 `selectedSource`（`null` 表示全部源）。切换 `resultLayout` 时自动把 `selectedSource` 清回 `null`。
    - 每个有结果的源区块顶部显示 `CouiSearchSourceHeader`（源名 + 「查看全部」），点「查看全部」调 `PartitionListActivity.startForSearch(context, videos, name)` 打开该源全部搜索结果列表。
    - 横版（`Horizontal`）布局以海报卡片 `CouiPosterCard` 网格展示，海报形状跟随全局 `landscapePoster`（与首页海报形状设置联动）；竖版（`Vertical`）布局用列表行 `CouiSearchResultRow` 展示（含站点名 `siteName`）。
    - 卡片/行点击统一调 `context.openVodCardOrDetail(it)`（文件夹进文件夹列表，其余直接打开 `DetailActivity`）；长按弹 `CouiVodCardMenu` 支持收藏切换和相似搜索。

## 配置管理

`ConfigManageActivity` 按 Intent 里的 `EXTRA_MODE`（`"config_mode"`）解析出本次进入的固定 `ConfigMode`（`ConfigMode.Vod` / `Live` / `Tmdb`，缺省或无法识别时回落 `Vod`），`singleTop` 复用时在 `onNewIntent` 更新模式状态。设置页第一组的三行「点播」「直播」「TMDB」分别调 `ConfigManageActivity.start(context, ConfigMode.Vod)`、`Live`、`Tmdb`，所以进页后不会在一个页面内用 tab 把三者混切。`onModeChanged` 只在编辑目标等内部状态变化时回调 VM。

宿主 `ConfigManageScreenHost`（`ui/page/ConfigManageScreenHost.kt`）通过 `viewModel(factory = ConfigManageViewModel.defaultFactory())` 拿 `ConfigManageViewModel`，收集其状态组装成 `ConfigManageUiState`。收集的流包括列表与当前项（`vodItems`、`liveItems`、`activeUrl`、`liveActiveUrl`）、模式与选中态（`liveFollow`、`selected`、`manageMode`、`editTarget`）以及事件与 TMDB（`toastEvent`、`tmdbState()` 和 `tmdbTesting()`）。动作收在 `ConfigManageUiActions`，渲染 `CouiConfigManageScreen`（`ui/page/CouiConfigManageScreen.kt`）。

界面与交互规则：

- 顶栏用 COUI `LargeTopAppBar`，标题按模式取点播、直播或 TMDB 对应文案。管理模式下（`manageMode`）顶栏切换为多选动作（选中计数、删除选中、完成/退出管理），`manageMode` 下按返回或返回键先调 `exitManageMode` 退出管理模式而不是直接关页。
- 顶栏常规动作包括进入管理/编辑模式、编辑、删除选中、换仓/添加订阅。其中编辑仅在 `selected.size == 1` 时可点，回调 `openEdit` 打开 `editTarget` 编辑对话框；删除选中走 `deleteSelected` 并弹确认提示；换仓/添加订阅受 `canSwitchRepo` 或当前模式条件控制显示。添加按钮弹 `CouiAddSourceDialog`：输入名称与订阅地址后用 `commitAdd` 提交，点播模式还可点本地文件选择按钮 `pickLocalFile`。
- 订阅行点击或单选切换当前生效源：切换请求统一走 `requestSwitch(item, vod)`，由 VM 决定是直接生效还是先弹确认对话框，避免误切源导致当前点播/直播列表失效。长按进入多选（`longPressSelect`）或切换勾选（`toggleSelected`）。编辑已有项走 `commitEdit`。`liveFollow`（直播跟随点播）开启时直播配置列表显示跟随态并提供「立即同步跟随」（`followLiveNow`）。
- TMDB 模式：列表区展示 TMDB 接口地址、密钥等配置项（`tmdb` 状态来自 `vm.tmdbState()`），支持修改保存与接口连通性测试（测试进行中 `tmdbTesting` 为真、按钮防重复触发，动作走 `vm.tmdbActions()`）。
- 本地文件选择导入：添加或导入本地爬虫脚本时用 `ActivityResultContracts.OpenDocument()`（`localConfigLauncher`）拉起系统文件选择器，选中 uri 后走本地导入流程，回调把解析出的名称和地址通过 `onPicked(pickedName, pickedApi)` 回填给添加对话框。
- 外部 `ACTION_VIEW` 导入与退出落点：外部应用（如文件管理器）以 `content` URI 发来 `.py` / `.js` 等文件时，`ConfigManageActivity` 经 `handleLocalConfigResult` 调 `importLocalSource` / `handleLocalSourceTreeResult` 导入。结果回调带 `needTree` 标志表示后续是否需要拉取分类树。`handleLocalConfigResult` 是异步回调接口，没有同步返回值，调用方不能在调用当下读取导入成败。
- 退出页面统一走 `leavePage()`：先用 `inForeignTask()` 检查当前任务栈是否不属于本应用 task（例如从外部文件管理器直接打开本页冷启动）；若是外部任务环境，先显式启动 `MainActivity`（`NEW_TASK | CLEAR_TOP | SINGLE_TOP`）把应用主界面拉回前台，再 `finish()`。这样外部点文件进来查看或导入后按返回不会退到文件管理器里找不到应用首页。

## 设置页

设置入口分两层：主壳「设置」tab（`SettingsPageHost` → `CouiSettingsPage`）和二级设置页（`CouiThemeSettingsScreen`、`CouiPlaySettingsScreen`、`CouiPreferenceSettingsScreen`）。后三者统一在 `PageContainerActivity` 里用 COUI `Scaffold` + `LargeTopAppBar`（带返回按钮和折叠滚动行为）渲染。分组卡片统一用 `CouiSettingsGroup`（有标题时带组标题）和 `CouiSettingsDivider`；单选设置行统一用弹出菜单行 `CouiSettingsOptionMenuRow`，滑条用对应 slider 行组件。

### 主设置页结构与搜索

`CouiSettingsPage`（`ui/page/CouiSettingsPage.kt`）的结构和过滤规则：

- 顶栏是 COUI `Scaffold` 加 `CollapsingTopAppBar`，内嵌设置搜索 `SearchBar`（状态 `rememberCouiSearchBarState(searchExpanded)`）。搜索关键词 `query` 和展开态 `searchExpanded` 用 `rememberSaveable` 保存，查询词先做 `trim()`；搜索展开时按系统返回先收起搜索（局部 `BackHandler(searchExpanded)`），搜索态列表使用独立的 `searchListState` 与主列表 `listState` 区分滚动位置。
- 非搜索态（`queryText` 为空）列表从上到下是：
  1. 品牌头部卡片（单独一个 `title = null` 的 `CouiSettingsGroup`）：`CouiSettingsHeaderRow` 显示 56dp 圆角应用图标/自定义头像、`App` 名称和版本名（`DefaultConfig.appVersionName` 取不到时显示 `-`）。点击弹出头像对话框 `CouiBrandAvatarDialog`，可选择本地图片裁剪更换自定义头像、恢复默认头像或丢弃未保存草稿。头像状态与保存逻辑在 `SettingsViewModel` 的 `avatar` 及 `onPickAvatar` / `onSaveAvatar` / `onResetAvatar` / `onDiscardAvatar`。
  2. 三组无标题 `CouiSettingsGroup`（由 `settingsGroups(...)` 生成，组标题传 `null`；行最小高度 52dp，行首配彩色 `SettingsIconTone` 图标）：
     - 第一组「配置与偏好」：
       - 配置入口：点播（`common_vod`）→ `openConfigPage(ConfigMode.Vod)`，直播（`common_live`）→ `openConfigPage(ConfigMode.Live)`，TMDB（`common_tmdb`）→ `openConfigPage(ConfigMode.Tmdb)`。
       - 二级设置入口：主题设置（`settings_theme`）→ `PageRoute.THEME_SETTINGS`，播放设置（`settings_play`）→ `PageRoute.PLAY_SETTINGS`，偏好设置（`settings_preference_title`）→ `PageRoute.PREFERENCE_SETTINGS`。
       - 行模型里还有可选的日志入口 `openLogs`（`settings_logs_title`），Android 的 `SettingsPageHost` 没有传该回调，所以 Android 主设置页不显示日志行。
     - 第二组「启动与系统」（仅当 `showLive` 为真时加入默认启动页行）：
       - 默认启动页：点播/直播切换，写 `KVKeys.DEFAULT_LOAD_LIVE` 对应 `defaultLoadLive`。
       - 历史条数：`historyNumIndex` 存 `KVKeys.HISTORY_NUM`，菜单 3 档由 `HistoryHelper.getHisNum(0/1/2)` 显示具体条数。
       - 清除缓存：`valueText` 显示当前缓存占用文案 `cacheSizeText`，不显示右箭头，点击弹 `SettingsClearCacheDialog` 二次确认。
       - DOH：`dohIndex` 存 `KVKeys.DOH_URL`，选项来自 `DohOptions.provider()`，首项关闭显示为 `common_off`。
     - 第三组「关于」：关于弹窗入口（点击打开 `SettingsAboutSheet`）和 GitHub 仓库外链（`SettingsLinks.GITHUB_REPO`；系统无浏览器可打开时 Toast 提示 `toast_no_app_for_link`）。
- 缓存占用与清理：`SettingsPageHost` 在 `ON_RESUME` 时调 `vm.refreshState()` 和 `vm.refreshCacheSizeIfStale()`（按 `CACHE_SIZE_REFRESH_MIN_INTERVAL_MS` 节流）。缓存大小文案来自 `FileUtils.formatCacheSize(FileUtils.cacheSize())`。确认清缓存调 `SettingsViewModel.clearCache`，在 `Dispatchers.IO` 执行 `VodImages.resetPicCache()`、`VodImages.clearDiskCache()`、`FileUtils.clearCache()`、`TmdbPoster.clearCachedPosters()`。完成后重算缓存大小更新状态并回调显示「缓存已清除」Toast（`toast_cache_cleared`）。它清的是图片与文件缓存，不清历史记录、收藏和续播进度数据库。
- 设置搜索匹配（`CouiSettingsEntries.kt` 与 `CouiSettingsSearchIndex.kt`）：
  - 正常分组的行按 `searchText`（标题 + 副标题 + 补充关键词 `extraSearchText`）是否包含查询词过滤，过滤后为空的组整组隐藏；例如点播/直播/TMDB 三行都带 `configSearchText`（配置管理标题），搜「配置管理」会同时带出三行。
  - 二级页子项由 `secondarySettingsSearchEntries` 索引（覆盖播放设置、偏好设置、主题设置里的主要选项键与关键词），生成 `SettingsDeepLinkEntry`。条目的主标题是被搜到的设置项名称；`pageLabel`（所属页面名）只用于副标题展示、不进 `searchText`，避免搜「播放」把播放设置页下每个子项都命中一遍（但搜「播放」仍会命中正常分组里的「播放设置」入口行）。`SettingsDeepLinkEntry` 单独放进一个带页面标题的 `SettingsGroup` 排在结果列表末尾，点击打开对应二级页（`PageRoute`）。

### 主题设置页

`CouiThemeSettingsScreen`（`ui/page/CouiThemeSettingsScreen.kt`）由 `ThemeSettingsViewModel` 的 `theme` 流驱动，动作走 `themeActions`：

- 顶部预览卡 `PhoneMockupPreview` 用当前配色实时渲染手机界面缩略效果。
- 「动态取色」分组（`theme_dynamic_color`）：`theme_monet` 开关行（带 `theme_monet_hint` 副标题），控制 `ThemeSettingsStore.monet`（KV `THEME_MONET`，默认 `false`）。
- 「主题模式」分组（`theme_mode`）：三个模式选项——自动（`theme_mode_auto`）、浅色（`theme_mode_light`）、深色（`theme_mode_dark`），写 `THEME_MODE`。
- 「主题颜色」分组（`theme_color`）：
  - 色卡网格为 6 列，每个色块边长 48dp，包含三类色块：首位的「动态取色」色卡（点击调 `setSource(ThemeSource.SYSTEM)`）、一排预设种子色卡，以及自定义种子色卡（当前种子不在预设中时追加显示自定义色块，标 `theme_custom_color`）。点击预设色卡把 `seedArgb` 写 `THEME_SEED` 并置 `ThemeSource.CUSTOM`。自定义色卡打开 HSV 选色弹窗（标题 `theme_custom_color`），选色确认同样写种子并设 `ThemeSource.CUSTOM`。「重置」（`theme_reset`）恢复默认并把源重置为 `ThemeSource.SYSTEM`。
  - 配色风格菜单行（`theme_palette_style` / 副标题 `theme_palette_style_hint`）写 `THEME_PALETTE_STYLE`；配色规格菜单行（`theme_color_spec` / 副标题 `theme_color_spec_hint`）写 `THEME_SPEC`（Material 配色规格名）。

### 播放设置页

`CouiPlaySettingsScreen`（`ui/page/CouiPlaySettingsScreen.kt`）由 `PlaySettingsViewModel` 驱动，分三个有标题的 `CouiSettingsGroup`：

- 画面分组（`settings_group_play_picture`）：
  - 内核（`settings_play_kernel`）：选项来自 `PlaySettingsPort.playerTypes()`，启动时在 `AppBootstrap` 注入为 `PlayerCatalog.all()`（降序排列）。当前可选内核是 EXO（`playType = 2`）和可用时的附近 TVBox 投屏/远端播放（`playType = 13`，需 `RemoteTVBox.avalible != null`）。名称由 `PlayerCatalog.name` 提供，写入 `PlaybackSettingsStore.playType`（`PLAY_TYPE`）。
  - 渲染（`settings_play_render`）：选项 `SurfaceView` / `TextureView`，对应 `playRender` 1 / 其余值（`PLAY_RENDER`，默认 1 为 Surface），名称经 `PlayerTextFormat.renderName` 格式化；换渲染方式的生效重建规则见 `播放服务.md`「渲染、输出尺寸与画质效果」。
  - 缩放（`settings_play_scale`）：`PlayerScale` 的默认、16:9、4:3、铺满（`player_scale_fill`）、原始（`player_scale_origin`）、裁剪（`player_scale_crop`）等选项，写 `playScale`（`PLAY_SCALE`）。
  - 解码方式（`settings_play_decode`）：硬解（`player_decode_hard`）/ 软解（`player_decode_soft`），落盘值为 `"硬解码"` / `"软解码"` 常量（`DecodeHard` / `DecodeSoft`，已按多语言规则标 `i18n: keep`），写 `exoDecode`（`EXO_DECODE`）。**仅当当前内核为 EXO（`currentPlayType == 2`）时可选**，其他内核下置灰。
  - Anime4k 档位（`settings_play_anime4k`）：选项来自 `Anime4kTier.entries` 的 `labelRes`，选中值写 `anime4kTier`（`ANIME4K_TIER`），同样**仅在 `currentPlayType == 2` 时可用**。Anime4k 参数在播放器画质面板里还有细调：开关、去模糊、锐化分别写 `ANIME4K_ENABLED`、`ANIME4K_DEBLUR`、`ANIME4K_SHARPEN`。
- 播放行为分组（`settings_group_play_behavior`）：
  - 内核预热（`settings_play_kernel_prewarm`）：开关写 `kernelPrewarm`（`KERNEL_PREWARM`），默认值为 `KERNEL_PREWARM_DEFAULT = true`。手动从关打开时弹确认对话框（`dialog_kernel_prewarm_title` / `message` / `confirm` / `cancel`），确认后才开启。
  - 隧道模式（`settings_play_tunnel`）：开关写 `playTunnel`（`PLAY_TUNNEL`）；开启时播放器画质效果链自动跳过。
  - AAC 优先（`settings_play_prefer_aac`）：开关写 `preferAac`（`PLAY_PREFER_AAC`）。
  - 自动打开音乐页（`settings_music_page`，副标题 `settings_music_page_subtitle`）：写 `UiSettingsStore.musicAutoOpenPage`（`MUSIC_AUTO_OPEN_PAGE`，归 `UiSettingsStore` 而非 `PlaybackSettingsStore`）。行为见「换源、切线与历史写入」中的自动进入音乐页规则。
  - 画中画（`settings_play_pip`，副标题 `settings_play_pip_subtitle`）：开关经 `PlaybackSettingsStore.setPictureInPicture` 写 `PICTURE_IN_PICTURE`（默认 `false`），设备不支持 `FEATURE_PICTURE_IN_PICTURE` 时置灰。画中画具体规则见 `播放服务.md`「画中画（PiP）」。
- 预载与缓存分组（`settings_group_preload_cache`）：
  - 下一集预载（`preload_next_episode`，副标题 `preload_next_episode_subtitle`）：开关写 `preloadNextEpisode`（`PRELOAD_NEXT_EPISODE`）。
  - 预载时长（`preload_duration`）：滑条写 `preloadDuration`（`PRELOAD_DURATION`）。
  - 边播边缓存（`preload_play_cache`，副标题 `preload_play_cache_subtitle`）：开关写 `playCache`（`PLAY_CACHE`）。
  - 缓存大小（`preload_cache_size`）：滑条写 `exoCacheSizeMb`（`EXO_CACHE_SIZE_MB`），文案按 MB 或换算成 GB（超过 1024MB 时保留小数并去掉末尾零）显示。边播缓存开关和大小对直播不适用，因为直播进页时引擎强制关闭边播磁盘缓存。

### 偏好设置页

`CouiPreferenceSettingsScreen`（`ui/page/CouiPreferenceSettingsScreen.kt`）由 `PreferenceSettingsViewModel` 驱动，分四个有标题的 `CouiSettingsGroup`：

- 语言与布局分组（`settings_group_language_layout`）：
  - 语言行 `CouiPreferenceLanguageRow`：语言选择立即写 `app_language` 并弹确认重启框，取消回滚 KV，确认后等两帧再 `restartApp`（完整顺序与坑见 `多语言.md`「切换语言与重启」）。
  - 收藏列数（`settings_collect_columns`）：2 列 / 3 列选项写 `UiSettingsStore.collectColumns`（`COLLECT_COLUMNS`），只作为收藏网格的最小列数（宽屏下 `WindowSize.gridColumns` 还会排更多列）。
  - 详情播放方式（`settings_detail_play`）：选项为全屏播放（`settings_detail_play_fullscreen`，值 0）和页内小窗（`settings_detail_play_inline`，值 1），写 `UiSettingsStore.detailPlayEntryMode`（`DETAIL_PLAY_MODE`）。该行仅在 `platformSmallestWidthDp() < 600 && !screenOrientationLandscape()` 时显示。即使绕过 UI 写入，运行时 `DetailInlineGate` 也只在最小宽度小于 600dp 且竖屏时才按 `Inline` 执行。
- 隐私与外观分组（`settings_group_privacy`，标题资源 `settings_group_privacy`）：
  - 历史合并（`settings_history_merge`）：开关写 `SearchSettingsStore.historyMerge`（`HISTORY_MERGE`），变更后通过 `UiEvents.post(UiChange.HistoryChanged)` 通知记录等页面刷新。
  - 无痕模式（`settings_incognito`）：开关写 `UiSettingsStore.incognito`（`KVKeys.INCOGNITO`）。无痕只拦新进度和新历史写入、展示侧隐藏历史，清除操作和既有数据删除照常执行（判定细则见 `播放服务.md`「存储队列、键归属与无痕」）。
  - 隐藏状态栏（`settings_hide_status_bar`，副标题 `settings_hide_status_bar_subtitle`）：写 `UiSettingsStore.hideStatusBar`（`HIDE_STATUS_BAR`），`BaseActivity` 订阅该流实时调用 `applyHideStatusBarPref()` 生效。
  - 导航栏隐藏直播（`settings_nav_live_hidden`）：写 `UiSettingsStore.navLiveHidden`（`NAV_LIVE_HIDDEN`），控制主底栏中间直播动作项显隐。
  - 禁用手势（`settings_gesture_disable`，副标题 `settings_gesture_disable_subtitle`）：写 `UiSettingsStore.gestureControlDisabled`（`GESTURE_CONTROL_DISABLED`），禁止上下滑亮度/音量并拦截直播手势。
  - 禁用导航动画（`settings_nav_animation_disable`）：写 `UiSettingsStore.navAnimationDisabled`（`NAV_ANIMATION_DISABLED`），同时关闭主壳切页动画和左右滑动翻页。
- 弹幕分组（`settings_group_danmaku`）：
  - 弹幕开关（`settings_danmu_switch`）：写 `DanmuSettingsStore.open`（`DANMU_OPEN`）。
  - 弹幕 API（`settings_danmu_api`）：右侧值文案按 `danmu.api` 是否为空显示「已设置」（`common_set`）或「未设置」（`common_not_set`），点击弹文本输入对话框（placeholder `dialog_api_url_hint`，带清空按钮）修改弹幕接口地址，写 `DANMU_API`。
- 播放与搜索分组（`settings_group_play_search`）：
  - 自动换线（`settings_auto_switch_line`）：开关写 `PlaybackSettingsStore` 的 `autoSwitchLine`（`KVKeys.AUTO_SWITCH_LINE`）。
  - 长按倍速（`settings_long_press_speed`）：滑条写 `UiSettingsStore.longPressSpeed`（`LONG_PRESS_SPEED`）。
  - 缓冲时间（`settings_buffer_time`）：滑条写 `PlaybackSettingsStore.bufferTimes`（`BUFFER_TIMES`）。
  - 搜索线程数（`settings_search_threads`）：滑条写 `SearchSettingsStore.searchThreads`（`SEARCH_THREADS`），通过 `PreferenceSettingsViewModel.setSearchThreads` 更新。
