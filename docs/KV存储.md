# KV 存储

全项目的键值存储统一经过 `KV` 门面（`shared/core/src/jvmSharedMain/kotlin/com/github/avbox/osc/util/KV.kt`），不直接在业务代码里用 SharedPreferences。门面底下对接的是 `KeyValueStore` 接口，具体用哪个存储后端由平台启动时注入；未安装后端就调用 `KV`，会直接抛异常。

## 双端后端与持久化特点

Android 端在 `App.attachBaseContext` 中先安装 `AndroidPlatformEnv` 再执行 `KV.install(PlatformEnv.current().store)`。后端是 MMKV（实例 id 为 `avbox_kv`，单进程模式，明文不加密），文件位于应用私有目录。MMKV 依赖 mmap 异步刷盘，不能保证进程暴死或断电瞬间最后一次写入已落到物理磁盘；对崩溃级持久化有硬要求的数据不要只靠 KV。

桌面端在 `main` 里安装 `DesktopPlatformEnv` 并同样调用 `KV.install`。后端是 `PropertiesStore`，数据默认保存在用户目录的 `~/.avbox/kv.properties`。它的 `put`（对应 `encode`）每次都同步重写整个 properties 文件，循环里逐条写就是写 N 次全盘；删除（包括 `KV.put(key, null)`）则合并延迟落盘，并在进程退出钩子里兜底刷盘。桌面端批量修改键值要合并写、减少 `put` 次数。

## 门面接口与判存在

`KV.put(key, value)` 的值为 `null` 时等价于删除。编码或写入失败会返回 `false` 并打 `echo-kv` 错误日志，一般业务调用不用逐个检查返回值，但关键写入失败需要补偿时应看返回值。

读取分两种：`KV.get(key, defaultValue)` 返回非空，键不存在、解码失败或类型不匹配时回落 `defaultValue`；`KV.get(key)` 返回可空值。判断键是否存在一律用 `KV.contains(key)`，不要用带默认值的 `get` 去猜——它分不清“键不存在”和“存的恰好就是默认值”，也不要把默认值当成缺失数据顺手写回 KV。MMKV 的 `getValueSize` 对不存在的键也返回 0，同样不能用来判存在。

`KV.keys(prefix)` 每次都会拉取全部键再按前缀过滤，只用于进度索引清理、批量删除这类冷路径，不要放进列表绑定或高频读写里。

## 值编码与类型恢复

所有值在进后端前都会编码成字符串：普通 `String` 原样写入；数值、布尔、集合、Map、`JsonArray` 和自定义对象由 Gson 序列化为 JSON，并加上 `\u0001json:` 前缀。只有带这个前缀的字符串才按 JSON 解析，普通字符串内容长得像 `{...}` 也不会被误当成 JSON 对象。

解码时的目标类型按以下顺序决定。调用方给了非空默认值（且不是 `Any`）时，优先按默认值的运行时类解析，不查登记表。默认值为 `null`（例如 `KV.get<HashMap<String, String>>(key)` 或 `KV.get(key, null)`）时，才查 `util/kv/KVKeySpec` 登记表。登记表也没命中时，如果不是带前缀 JSON，就判解析失败返回 `null`。因此业务里常见的两种稳妥写法是：平铺字符串列表用 `KV.get(key, ArrayList())` 读，嵌套泛型或依赖精确类型的结构用 `KV.get<具体类型>(key) ?: 默认值` 走登记表。

这里有个容易踩的坑：非空默认值提供的是默认值的裸 `javaClass`，拿不到泛型参数。比如给嵌套 Map 传一个 `HashMap()` 默认值，内层 JSON 对象会被解成 `LinkedTreeMap` 而不是 `HashMap`，`NestedMapDefaultValueTest` 专门锁了这个差异。`HashMap<String, String>` 这类平铺值不受影响。涉及嵌套结构时优先走登记表。

复杂键在 `shared/core` 的 `util/kv/KVKeySpec.kt` 里登记 `键 → Type`，目前标量与复杂键都有登记。登记与动态键规则如下：
- 用 `TypeToken` 明确写出完整泛型，禁止用匿名 `TypeToken` 捕获类型变量去推元素类型。
- 登记类型必须等于实际写入的类型。例如 `LIVE_WEB_HEADER` 写 `HashMap<String, String>` 就登记 `HashMap<String, String>`，`live_group_list` 是 Gson 树节点就登记为 `JsonArray`；类型不符会让解析失败并静默回落默认值。
- 除固定键外，`KVKeySpec.typeOfDynamic` 还按前缀处理三类动态键：`LIVE_GROUP_INDEX` 前缀沿用其整型登记类型，`jsRuntime_` 和 `cache_` 前缀按字符串类型处理。

其余未登记的动态键（如 `progress_index_<源>|<片id>`、`track_mem_...`）不依赖类型推断：键值存普通 JSON 文本字符串，由业务自己的解析器读写（如 `WatchProgressIndex`），或者调用方给出明确的非空默认值。数值方面，Gson 会把 JSON 裸数字读成 `Double`，解码器在目标类型是顶层数值类时会做 `coerceNumber` 收敛到 Int/Long/Short/Byte/Float/Double，整型越界不截断，而是按失败回落默认值。

## 设置键的写入口边界

已收口的设置项读写集中在 `shared/core` 的 `osc/data/settings/` 下各 `*SettingsStore`，已收口键名单在 `SettingsKeys.ALL`（定义在 `SettingsKeys.kt`），键常量定义在 `KVKeys.kt`。界面只订阅 Store 暴露的状态，不引用设置 Store 或直接读写这批键。新增设置项写入对应 `*SettingsStore` 时，须把键登记进 `SettingsKeys.ALL`，复杂类型同时在 `KVKeySpec` 登记。

`SettingsKeys.ALL` 不是全部 KV 键的清单。点播接口地址 `API_URL`（由 `ConfigRepository` 等写）、`TMDB_*` 与订阅列表（由 `ConfigManageViewModel` 等处写）、ISO 格式开关 `ISO_LPCM`（由 `IsoSettings` 写）、应用语言 `app_language`（由 `LanguageManager` 与桌面端 `DesktopLanguage` 写）以及桌面端 `DesktopConfig` 管理的键等尚未纳入该名单，由各自现有入口直接读写。改动这些存量键时沿用现有入口；如需迁入 Store 收口，须迁完所有读写点，使其他业务代码改为经 Store 读写而不再引用该 `KVKeys` 常量，并把键登记进 `SettingsKeys.ALL`。

`.tools/settings_gate.py` 检查已收口键的写入口边界与复杂类型登记，名单外键的直写不受该门禁拦截；具体判定规则与豁免范围见该脚本顶部的 docstring。

## 日志与单测注意

正常读写不打日志。出错时打 `echo-kv` 前缀错误日志，覆盖编码失败、写入失败、类型解不出、Gson 解析异常和类型不匹配，打印原始值的日志最多截取前 60 个字符。带非空默认值读取失败时会记日志再回落默认值；无默认值（`KV.get(key)`）的读取走静默解码，失败直接返回 `null` 不刷日志。

`echo-kv` 在 `AppLog` 的文件日志前缀里，debug 包会把这类日志异步写到应用 `filesDir/preload_debug.log`（超过 8MB 轮转为 `.1`）。Android 设备上可执行 `adb shell run-as <applicationId> cat files/preload_debug.log` 拉取；桌面端错误日志同时按日志开关写入用户目录 `.avbox/logs/desktop.log`。

单测里不要用 `android.text.TextUtils` 判空：工程开了 `unitTests.isReturnDefaultValues = true`，它在 JVM 测试里会返回默认假值，判空用 Kotlin 标准函数。需要 KV 的单测用内存 `KeyValueStore`（参考 `data/settings/InMemoryKeyValueStore`），或给 `DesktopPlatformEnv.install(root)` 传独立临时目录，别污染本机真实配置。观看进度相关键（`playback_progress`、`episode_totals`、`progress_index_*`）的读写与线程规则见 `播放服务.md`「进度统计与存储」。
