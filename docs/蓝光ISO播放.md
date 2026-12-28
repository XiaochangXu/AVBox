# 蓝光 ISO 播放

本文说明蓝光原盘 ISO 和裸 m2ts 在 media3 上的取流、抽取与轨道链路。播放器归属与页面挂摘见 `播放服务.md`「所有权与组件职责」和「挂摘、遮黑与内核复用」，高危约束速查见 `注意事项.md`「播放与 ISO 链路」。

改动 `engine/iso/**`、`MediaSources` 的 ISO 分支、`PlayerEngine` 的 `isoSession` 语义，或新增任何 `TrackOutput` / `ExtractorOutput` 包装层前，先读本文「不变量（违反即回归）」和「已知故障与判据」，改完按「走查清单」核对。

链路在 DataSource / Extractor 层完成 UDF 解析、m2ts 192 到 188 字节转换和 `TsExtractor` 抽取，只替换 BD 私有 `stream_type` 的 reader 与主视频 PID 选择。支持多段盘拼接、RAP 起播、4K 单层 / 双层盘、ISO9660+UDF 混合盘和裸 192B BDAV。主要硬边界是设备自身的解码能力（如 4K Main10），不是选片或解析。

## 方案概述

不开 native 解码器、不 fork media3：在 `DataSource` 层把 ISO 里的 `BDMV/STREAM/*.m2ts` 当作一个可随机读的流（192 字节 ATS 剥成 188），再交给 media3 的 `TsExtractor`，只替换「BD 私有 `stream_type` 的 reader」与「主视频 PID 的选择」两处。

整体调用链如下：

```text
MediaSources.createIsoMediaSource(uri, headers, seekMs)
  └── IsoDataSource(HTTP Range + UDF 只读)
        └── M2tsDataSource(逻辑 188 ↔ 物理 192，支持多 run)
              └── ProgressiveMediaSource(IsoExtractorsFactory)
                    └── PrimaryVideoExtractor(主视频 PID 过滤 + 延迟声明门)
                          └── TsExtractor(MODE_MULTI_PMT，extractorFlags=0)
                                └── BdTsPayloadReaderFactory(LPCM / TrueHD core / AC-3 / E-AC-3 / DTS-HD / PGS)
                                      └── 自定义 reader：LpcmReader / Ac3CoreReader / PgsReader 等
```

改动架构时必须守住的几点：

- 只在 DataSource / Extractor 层扩展，不 fork media3、不加 native 解码器、不改播放内核。
- ISO 会话由 `PlayerEngine.isoSession` 标记；起播窗口 45 秒；seek 走重建 MediaSource，不走解码器复用。
- 轨道语言来自 mpls 的 STN 表，不从 PMT 读；主视频轨来自 STN 的 `videoCount` 区段。
- 选片用启发式（去重时长最长），没有 BD-J 菜单解析，也没有让用户手选播放列表的入口。
- 4K Main10 解不动是设备能力边界，按失败如实上报，不做软解兜底。

非目标：杜比视界完整效果（RPU 不解，按 HDR10 播）、TrueHD 无损（只取 AC-3 core）、BD-J 菜单、虚拟分区 / 可擦写盘 UDF、外挂字幕。

## 技术基线与边界

| 项 | 现行配置 |
|---|---|
| media3 | `1.11.1`（`gradle/libs.versions.toml`），`TsExtractor` 6 参构造，`DefaultSubtitleParserFactory` 字幕转码 |
| App 与 ABI | 包名 `com.github.avbox.osc`，APK `abiFilters` 只含 `arm64-v8a` |
| 抽取模式 | `TsExtractor.MODE_MULTI_PMT` + `extractorFlags = 0` + `TimestampAdjuster(0)` + `DEFAULT_TIMESTAMP_SEARCH_BYTES × 10` |
| 起播超时 | `PlaybackTimeouts.switchLinePlayTimeoutMs`：ISO 会话 `ISO_SWITCH_LINE_PLAY_TIMEOUT_MS = 45s`；普通源 `SWITCH_LINE_PLAY_TIMEOUT_MS = 20s`；本地代理 `PAN_SWITCH_LINE_PLAY_TIMEOUT_MS = 35s` |
| 吞吐守卫 | 门槛 = 平均码率（188 口径）× 115%；`measured <= 0` 时不判 |
| 格式开关 | `IsoSettings` 从 KV 读 `KVKeys.ISO_LPCM`（`player_iso_lpcm`）、`ISO_TRUEHD_CORE`、`ISO_PGS`，默认均为 `true`，供 `IsoExtractorsFactory` 决定 reader 映射；这三项格式偏好当前只在代码侧读写，设置页没有对应开关 |

设备解码边界：

- 模拟器只提供 `OMX.google.hevc.decoder`（ProfileMain、最大 4096×4096），播 4K Main10 盘必然报 `NO_EXCEEDS_CAPABILITIES`，这是真实能力不足，不是误报。
- 真机硬解（如 `c2.qti.hevc.decoder`）能否解 4K Main10 取决于具体设备的解码器能力，失败时同样按设备上报能力处理。
- 播放配置里的「软解码」（`preferSoft = true`）会强制走软解，4K 同样会撞这条能力线；「软解超能力时自动回退硬解」未实现。
- 4K 多段盘、PGS 跨段延续等组合场景同时依赖设备解码能力与源侧稳定性，改动相关链路时需按「走查清单」用对应样本核对。

## 配置与入口判定

| 判定点 | 位置 | 规则 |
|---|---|---|
| 是否走 ISO 通道 | `MediaSources.getMediaSource` | 请求头带 `TVBox-Iso`（`isoHeaders`）或 `contentType == TYPE_ISO` |
| 内容类型推断 | `MediaSources.inferContentType` / `PlayerEngine` | 看 `info.format` 或 URL 后缀 `.iso`；`.m2ts` 走 BDAV 探测 |
| ISO 会话标记 | `PlayerEngine.setDataSource` | 命中 ISO 后跳过磁盘缓存与预载，打 `echo-iso-play-skip-cache` |
| 裸 192B BDAV | `BdavDataSource` + `retryAsBdav` | 首轮解析失败后按 64KB 结构判据（192 对齐 + PMT/PES）探测，命中即调 `IsoSessionSignal.markEscalated()` |
| 音乐页拦截 | `MusicPlayerActivity.isIsoSession` / `bailIsoSession` | ISO / BDAV 内容不进音乐页：打 `echo-iso-music-bail`，Toast 后回详情页 |
| 45 秒窗口续期 | `PlaybackRetryDelegate` | 迟到升级的 ISO 会话（`IsoSessionSignal.escalated()`）首次超时把窗口重算为 45 秒 |
| 源能力闸门 | `IsoResolver.readProbe` | `Accept-Ranges: none` 时 `markStub` 并判 `range unsupported`，不进入解析（UI 提示「该线路返回的资源不完整」）；其余只记 `mode=206/200` |

## 模块地图

ISO 核心代码在 `app/src/main/kotlin/com/github/avbox/osc/player/engine/iso/`：

| 类或文件 | 职责 | 维护要点 |
|---|---|---|
| `UdfVolume` | 卷识别、分区映射、目录遍历、读文件 | 卷识别按 ECMA-167 扫描述符序列；`physical` / `metadata` 两种映射；目录项 FE 串行读，避免并发触发上游限速 |
| `UdfParser` / `UdfFormat` | File Entry、`short_ad` / `long_ad`、`decodeDString` | 派生缓存带解析器版本；span 缓存设总字节上限 |
| `IsoLocator` | 定位 `BDMV/STREAM`、选 m2ts、合并相邻 run、批量读并解析 mpls | 碎片文件有多 run；mpls 经 `IsoMplsFetch` 预取复用连接；内联条目与单条 mpls 走调用线程；`bdmvEntry` 懒定位允许 BDMV 外多套一层包装目录，`locateSelection` 与 `loadClipIndex` 共用 |
| `MplPlaylist` | mpls `STN_table` 与 play item 解析、选片、流去重 | 选片按去重时长，语言在 STN |
| `IsoDataSource` | ISO 层 DataSource（HTTP Range 之上）与探测编排 | 会话开始时调 `IsoThroughput.beginSession()` |
| `M2tsDataSource` | 192→188 剥 ATS、逻辑与物理偏移映射、多 run | 映射规则由 `M2tsDataSourceTest` 锁定 |
| `IsoExtractorsFactory` | 组装 `TsExtractor`、reader 工厂与 `PrimaryVideoExtractor` | 6 参构造，`extractorFlags = 0` |
| `BdTsPayloadReaderFactory` | BD 私有 `stream_type` 到 reader 的映射与临时 Format 注入 | 映射见「不变量（违反即回归）」中的 stream_type 规则 |
| `ProvisionalFormatReader` | `createTracks` 时给音频轨先发预设 Format（固定 48kHz；AC-3 / E-AC-3 / DTS 预设 6ch，LPCM 预设 2ch） | 真实 Format 到达后覆盖预设 |
| `PrimaryVideoExtractor` | 主视频 PID 过滤与延迟声明门 | 见「不变量（违反即回归）」中 Format 声明、数据扣留与主视频轨三条规则 |
| `LpcmReader` | LPCM 4B 头解析、声道重排、24 转 16bit | 样本必带 `BUFFER_FLAG_KEY_FRAME` |
| `Ac3CoreReader` | `0x83` TrueHD 只取 PES 起始的 AC-3 core | 不能直接接 `Ac3Reader`，假同步会崩 |
| `DtsCoreReader` | `0x85` / `0x86` 只取 DTS core 帧，丢掉 EXTSS | mime 固定为 `audio/vnd.dts` |
| `PgsReader` | PGS 按 END 拼完整 display set 再产 sample | `createTracks` 时立即发 Format |
| `LanguageOverrideReader` | 按 PID 覆盖语言 | 语言来源是 STN |
| `IsoPlaylistState` | 跨阶段共享 mpls 选中结果、片段表、主视频 PID 与语言 | `reset()` 必须覆盖全部字段；语言表由 `IsoResolver.resolve()` 每次重新发布，不只放在 locate 里发 |
| `IsoSeekRebuild` | seek 落点重建 MediaSource 与 RAP 起播判定 | 纯判定 `IsoSeekAction`，配 `IsoSeekRapTest` / `IsoSeekRebuildTest` |
| `IsoThroughput` / `IsoBandwidthGuard` | 4 秒窗口吞吐与带宽判定 | 门槛见「技术基线与边界」 |
| `ClpiIndex` | `*.clpi` RAP 索引 | 供 seek 与 RAP 起播使用 |
| `BdavDataSource` | 裸 192B BDAV 探测并复用 `M2tsStream` | stub 小于 1MB 快速失败 |
| `IsoSessionSignal` | 引擎到控制器的迟到会话信号 | 一次性信号 |
| `IsoFileSource` / `IsoResolver` / `IsoSettings` / `RangeBlockReader` | 源解析、解析编排、开关、测试接缝 | `RangeBlockReader` 是主要测试替身；probe 的镜像总长只认 `Content-Range` |

接线点：

- `player/engine/MediaSources.kt`：`createIsoMediaSource`（多段时用 `ConcatenatingMediaSource` 追加）、`bdavMediaSource`、`isIsoUri` / `isoHeaders` / `inferContentType`。
- `player/engine/PlayerEngine.kt`：`isoSession` 标记、`prepare()` 里的 RAP 起播、`seekTo` 三态（`ALLOW` / `BLOCK` / `REBUILD`）、`retryAsBdav`。
- `player/PlaybackRetryDelegate.kt`：带宽三处入口（中段、耗尽、超时探测）与 45 秒窗口续期。
- `ui/DetailActivity.kt` 与 `MusicPlayerActivity.kt`：ISO 内容禁进音乐页，判定必须限定「引擎装的就是本页内容」。

## 不变量（违反即回归）

以下每条都对应过真实故障，破坏任何一条都会回归。

**声明过的轨必须拿到 Format。** media3 `ProgressiveMediaPeriod.maybeFinishPrepare()` 要求每条已声明轨的 `SampleQueue.getUpstreamFormat() != null`。少一条就不返回完成，播放停在 `BUFFERING`，最后被 `ExoPlayerImplInternal.PLAYBACK_STUCK_AFTER_MS`（4 秒，硬编码无 API）掐死。因此不得声明一条可能永远没有 Format 的轨，手段只有两种：临时 Format（`ProvisionalFormatReader`）或延迟声明门（`PrimaryVideoExtractor`）。

**包装 `TrackOutput` 时一个字节都不能扣。** `H264Reader.consume()` 在发 Format 之前就调用 `output.sampleData(data, data.bytesLeft())`，并用自己累计的 `totalBytesWritten` 计算后续 `sampleMetadata` 的绝对位置（`absoluteOffset = totalBytesWritten - size - offset`）。扣掉任何字节都会让位置记账错位，表现为 `IndexOutOfBoundsException: off=... out of bounds`。可以延迟声明，不能扣数据。

**`endTracks()` 是声明窗口关闭，延迟声明必须扣住它。** `TsExtractor` 在 PMT 解析完就调 `output.endTracks()`；之后 `ProgressiveMediaPeriod.prepareTrackOutput()` 对新 TrackId 直接返回 `DiscardingTrackOutput`（只打一条 `Extractor added new track ... after finishing tracks.`）。所以等轨到了再声明等于把整轨丢掉。

**BD 的 `stream_type` 与 MPEG-TS 撞号，必须自己映射。**

| `stream_type` | 真身 | media3 默认行为 |
|---|---|---|
| `0x80` | LPCM | 当 DC2 / H.262 |
| `0x82` | DTS | 需 `FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS` |
| `0x83` | TrueHD | 不认（无 reader） |
| `0x84` | E-AC-3 | 与 DTS-HD 冲突 |
| `0x85` | DTS-HD HRA | 丢轨 |
| `0x86` | DTS-HD MA | 当 SCTE-35，会崩抽取器 |
| `0x90` | PGS | 未注册 |
| `0x24` / `0x1b` / `0x02` | HEVC / AVC / MPEG-2 | 走默认 |

**语言只在 mpls 的 `STN_table`。** 音频语言在 `attrStart + 2`，PG 在 `attrStart + 1`，PMT 里没有；读错会得到 `0jp` 这类垃圾值。`IsoPlaylistState.publishStreams` 是唯一来源，`LanguageOverrideReader` 按 PID 覆盖。

**只保留 STN 指定的主视频轨。** DV 双层盘的 PMT 同时有主层（3840×2160）和增强层（1920×1088），`PrimaryVideoExtractor` 按 `STN_table` 的 `videoCount` 区段丢掉增强层。安全闸是主 PID 已声明后才丢；拿不到主 PID 时全留，绝不出现零视频轨。

**选片按去重时长，时间轴用声明时长。** 同一 `(clip, in, out)` 只计一次得到 `uniqueDurationMs`，`pickLongestPlaylist` 用它排序；`IsoPlaylist.durationMs` 保持原值进时间轴。两个数不等往往就是重复段诱饵。

**轨道表按 `(pid, language)` 去重。** 重复段会把同一条音轨加 N 次，脏表会污染语言标注与音轨菜单。

**UDF 卷识别看扇区序列，不是 sector 16 的 magic。** `CD001`（ISO9660 主卷描述符、补充卷描述符、结束符）是合法成员，跳过；`BEA01` 空操作；`NSR02` / `NSR03` 记版本；`TEA01` 或全零扇区结束；扫满 16 个扇区仍无版本才报错。

**一个 m2ts 可以有多个物理 run。** `long_ad` / `short_ad` 拼出的 extent 首尾相接要合并成一个 run；跨 run 读取不能假设物理连续。

**新增日志前缀必须进 `AppLog.FILE_LOG_PREFIXES`。** 现有 `echo-iso` 前缀已覆盖 ISO 日志。代码遵循仓库约定不写解释性注释，设计说明集中在本文。

**解码失败必须分清是音频轨还是视频轨。** `ERROR_CODE_DECOD...` 只说明某个渲染器解码失败，不含轨类型。把它一律当成「视频硬解失败」会弹错误的提示（`player_decode_fallback_tip`）、把视频切成软解（4K 上反而更糟），并掩盖音频 `FfmpegAudioRenderer` 解不了 `audio/vnd.dts.hd` 这类真正原因。失败的是音频轨时只换音轨（`echo-autoRetry audio track fallback:<pid>` 与 `echo-iso-audio-skip:<pid>`），视频解码设置不动。

**`DataSource.open()` 返回的是本次可读字节数，不是镜像总长。** 镜像总长只能从 `Content-Range: bytes a-b/total` 的 `total` 取；只有 `200` 且 `Content-Length` 为完整长度时，`open()` 的返回值才等于总长。分块代理（对不带 Range 的请求也回 `206`，body 只给 1024 字节）会让这个值缩小几个数量级，直接撞 `UdfVolume` 的 64KB 闸门，表现为 `echo-iso-error:image too small`。判据是看 `echo-iso-probe` 里 `open != total`。

## 已知故障与判据

每条按「现象、根因、判据与日志」对照排查。

| 现象 | 根因 | 判据与日志 |
|---|---|---|
| 起播约 4 秒报 `StuckPlayerException` | 声明了永远没有 Format 的音轨 | `echo-iso-track-defer` 后出现 `track-drop`；正常盘不应有 |
| `IndexOutOfBoundsException` 且 `off` 为负值 | 包装层扣了 Format 之前的数据 | 日志里任何负的 `off=` |
| 全片无声、音轨菜单只剩一条 | 用时间窗丢轨误伤了「晚到但真实」的主音轨 | `track-drop:<pid>` 紧跟 `track-late:<pid>` |
| 起不来并报 `physical discontinuity` | 碎片 m2ts 多 run 未合并 | `echo-iso-target-runs` 里 `n > 1` |
| 静默丢轨或抽取器崩溃 | `stream_type` 撞号走了默认 reader | `echo-iso-dts-hd`，或零音轨 |
| 音量或语言标错、字幕语言怪 | 语言读了 PMT 而非 STN | `echo-iso-streams` 出现 `0jp` 这类值 |
| 字幕轨名显示 `APPLICATION/PGS` | 名字取错了字段 | 轨名格式看 `echo-setTrack` 的 `codecs=` 字段（源格式） |
| PGS 画面横向拉伸约 1.25 倍 | 字幕层没贴视频矩形 | 看 `echo-render-rect` |
| 打开就报 `volume recognition missing` | 混合盘 VRS 不在 sector 16 | 日志里没有 `echo-iso-udf-vrs` |
| 几百段正片被判 `segment-missing` | UDF 目录 FID 跨逻辑块，目录被截断 | `echo-iso-m2ts:count` 与 `echo-iso-mpls:count` 同时偏小 |
| 播到增强层（1080p 残差）或出灰块 | DV 增强层被当成主视频轨 | `echo-iso-video-skip`；解码 Format 的尺寸不是 4K |
| 时长异常短、周期性跳回开头、无字幕无 TrueHD，或黑屏有声音但进度条正常且 `mime=video/mpeg2` `count=0` | 选中重复段诱饵 mpls 或指向 MPEG-2 菜单素材的 mpls，设备没有对应解码器 | `echo-iso-mpls` 里选中项 `duration` 远大于 `unique`（正常正片应相等）；`echo-exo-selector` 出现 `mime=video/mpeg2` 且 `count=0` |
| mpls 数很多（如 ≥200）的盘按文件大小取 top N 漏掉正片 | 单段长片正片 `items = 1`、mpls 文件极小，按大小排序排在最后；诱饵 `items` 多、文件大，排在前面 | `echo-iso-mpls:count=…:scanned=…` 的候选集必须包含正片（`chosen` 落在正片 mpls，如 `00800/00801.mpls`）；`pickLongestPlaylist` 按 `uniqueDurationMs` 选的前提是先扫进候选集 |
| 4K 盘报 `NO_EXCEEDS_CAPABILITIES` | 模拟器只支持到 ProfileMain，或设备硬解能力不足 | `echo-exo-codec-init` 显示 `kind=SOFTWARE` 结合 Format 尺寸判断 |
| 弹「硬解失败，已切换软解」但视频其实是硬解 | 音频轨解码失败被当成视频硬解失败 | `echo-exo-player-error` 的 `msg` 为 `FfmpegAudioRenderer error` 且 `format` 含 `audio/vnd.dts.hd` |
| 大体积盘 0.7 秒左右就报「视频播放出错」，日志只有 `image too small` | probe 把 `open()` 返回的短块长度当成了镜像总长 | `echo-iso-probe:open=1024:total=45098467328`；正常盘 `open == total`（完整长度响应） |
| 一直缓冲后报「视频播放出错」，日志只有 `BDMV directory missing` | 打包时把 BDMV 连同海报塞进片名文件夹，BDMV 不在 ISO 根目录下 | `echo-iso-root:count=…` 里第一项是目录、没有 `BDMV`；命中嵌套时打 `echo-iso-bdmv:nested=<dir>` |
| 起播几十秒内弹「网盘限速，带宽不足」、`unexpected end of stream` 或在固定 position 反复 `recover` | 连接不复用：`IsoMplsFetch` 并发抓大量 mpls 时每请求一条短连接，OkHttp 池无空闲连接可复用，被上游判异常流量限速。开放结尾 `bytes=X-` 也会破坏复用（读到窗口末尾就 close，响应体没读完导致连接被丢弃），必须用固定长度范围 | 抓包算 `dst port <上游端口>` 的 SYN 数 ÷ Range 数，比值接近 1 即连接不复用（复用时应明显大于 1）。`echo-iso-bps` 从高位衰减到低位。应能看到 `echo-iso-eof:<idx>:<windowRemaining>:<bytesRemaining>` 吞掉截断，且 `echo-exo-player-error` 消失 |
| 多段盘播到某段末尾连续 `echo-iso-truncated`，换连接重试全败后 `Source error` | 请求范围正好停在 segment 末尾：`m2tsReadLength` 返回段内剩余，截断了 `span` 和 `isoReadWindows` 的 `available`，请求永远正好到段尾，上游对该形态返回短响应。固定 4MB 块读取应始终对齐块大小、不停在段尾 | `echo-iso-span` 的 `spanLen` 应为块大小 `M2TS_MAX_READ`（4283544），`availableLength` 为整条 playlist 总长 |
| 画面冻结在固定 position 而进度条继续走，`open` 的 position 每次只前进固定差值 | 把 `DataSource.open()` 的返回值截断成窗口大小，media3 误以为整段只有窗口那么大，读满即 `END_OF_INPUT` 并判定该段播完 | `echo-iso-open` 的 position 恒为 0 或每次只前进「窗口 − 常量」，`rawPosition` 停住不动，最终 `StuckPlayerException: no progress` |
| 给流式读取加了 `read <= 0` 重连容错但零命中 | `unexpected end of stream` 是 `ProtocolException` 从 `read()` 抛出，不会返回 `-1`，只挂在 `read <= 0` 上的重连逻辑不会执行 | `echo-iso-recover` 为 0 命中，同时 `echo-exo-player-error` 照旧出现 |
| 「按 HDMV 导航只读 1 个 mpls」对某盘无效 | 该盘是 BD-J 盘：`index.bdmv` 里 first_play / top_menu 的 `object_type` 为 2（BD-J），主片选择在 Java 菜单里，静态解析拿不到，任何 HDMV 快路径都会回落全量扫描 | 读 `index.bdmv`：偏移 8 为 IndexesStartAddress，偏移 40 为 AppInfo length（应为 34），偏移 78 起为 index 项，其中 `object_type` 2 bit 为 2 即 BD-J |

## 日志与离线诊断

`ADB` 环境变量指向 `adb`（默认直接用 PATH 里的 `adb`），`ANDROID_SERIAL` 填目标设备序列号（`adb devices` 可查，模拟器通常是 `127.0.0.1:<端口>`）。下面命令在仓库根目录执行：

```bash
export MSYS_NO_PATHCONV=1
ADB="${ADB:-adb}"

"$ADB" devices
"$ADB" -s "$ANDROID_SERIAL" exec-out run-as com.github.avbox.osc cat files/preload_debug.log > cur.log
"$ADB" -s "$ANDROID_SERIAL" logcat -d -v time > logcat.txt
"$ADB" -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/debug/AVBox_debug.apk
```

日志与诊断规则：

- 应用日志是前缀白名单（`AppLog.FILE_LOG_PREFIXES`），不在名单里的日志不落文件。长 URL 可用 `awk 'length($0)>200'` 过滤着看。
- 日志文件为应用私有目录下 `files/preload_debug.log`，单线程追加。超过 8MB 轮转成 `preload_debug.log.1`（覆盖旧 `.1`），要拉完整上下文需两个文件都拉。
- 落盘只在 debug 包开启（`AppLog.FILE_LOG = BuildConfig.DEBUG`）；release 只走系统 Log。
- 往热路径加日志前先想清楚频率：现有进度类日志约 1 秒一条，ISO 相关较密的是 `echo-iso-seek`（每次 DataSource 重开一条）与每 10 秒一条的 `echo-iso-bps`。禁止加 per-sample 或 per-frame 日志。
- 离线复现用单测 harness：`IsoSliceHarnessTest` 读环境变量 `ISO_SLICE`（指向真实盘的 192B 切片文件），只做诊断输出、不断言；`PgsParseProbeTest` 读环境变量 `PGS_SETS`。
- 取证顺序是先用 `Range` 直读盘头（sector 16 起的卷识别序列、PMT、STN），再对照应用日志；单看应用日志容易把解析 bug 误判成盘本身有问题。

**ISO 日志速查（按链路出现顺序）：**

| 标记 | 含义 |
|---|---|
| `echo-iso-play` / `echo-iso-play-skip-cache` | 命中 ISO 分流 / 跳过磁盘缓存 |
| `echo-iso-udf-vrs` → `echo-iso-udf-avdp` → `echo-iso-udf-lvd` → `echo-iso-udf-fsd` → `echo-iso-udf-ok` | UDF 各阶段日志链；`vrs` 里的 `NSR02` 表示 UDF 1.02（混合盘常态，不是异常） |
| `echo-iso-audio-format:<id>:<mime>:ch=` | 实际选中并送解码的音轨格式（每条变更一次），音频问题先看它 |
| `echo-iso-audio-skip:<pid>` | 该音轨被拉黑后不再声明（`IsoAudioFallback` 自动切音轨落地） |
| `echo-iso-m2ts` 与 `chosen` | 盘内 m2ts 数量与选中项（多段盘判据） |
| `echo-iso-mpls:…:chosen=…:duration=…:unique=…:top=…` | 播放列表盘点；`duration != unique` 说明有重复段；末尾 `:fetch=<ms>` 是这批 mpls 的读加解析耗时 |
| `echo-iso-mpls-prefetch:<windows>:<bytes>:<payload>:<ok>:<reason>` | mpls 聚合预取结果。`windows>0` 时 `bytes` 是窗口总长；`windows=0` 时 `bytes` 是所有 extent 的 union span，此时退回逐文件。`reason` 为 `ok` / `empty` / `span`（单窗超 4MB）/ `sparse`（密度低于 50%）/ `many`（窗口数大于 4）；`prefetch-fail` 表示窗口抛错；`-timeout:<n>` 表示超出 3 秒预算的窗口数，超时后不再试后续窗口 |
| `echo-iso-playlist` / `playlist-append` | 选片结果（`segments` / `unique` / `total`）与跨段追加 |
| `echo-iso-streams` | STN 读到的 `pid` 与语言表 |
| `echo-iso-stream-lang:<n>` | 本次会话发布的语言条数；每次 `IsoResolver.resolve()`（含命中 `IsoVolumeCache`）都会打，缺失说明语言表没重建 |
| `echo-setTrack subtitle-list` | 内置字幕列表的最终条数与名字，语言类问题与音轨列表对齐看 |
| `echo-iso-pgs-format` / `echo-iso-pgs:first` | PGS 轨注册与首条 display set；`lang=-` 表示 PMT 没带语言描述符（BD 常态，靠 STN 覆盖） |
| `echo-iso-truehd-core` / `echo-iso-lpcm-format` / `echo-iso-dts-hd` | 对应自定义音频链路就绪 |
| `echo-iso-track-defer:declared=N` | 扣住 `endTracks()`，N 条轨等 Format，正常盘随后放行 |
| `echo-iso-track-drop` / `-late` / `-end` | 超时无格式无数据被丢 / 丢弃后才来格式 / 汇总；`drop` 说明盘里有「不说话」的轨 |
| `echo-iso-video-skip` | 非主视频轨被丢弃（DV 增强层或其他视频流） |
| `echo-iso-seek` | ISO 内随机读；打开后紧跟的长度差约 1,128,000 字节是 media3 尾读，不是应用 seek |
| `echo-iso-seek-rap` / `echo-iso-seek-inperiod` / `-blocked` | RAP 起播 / 段内 seek / 被闸门挡下 |
| `echo-iso-bps:<window>:<avg>:<required>` | 吞吐与需求对比（低于需求太多才怀疑带宽） |
| `echo-iso-bandwidth*` / `echo-iso-bdav-*` | 带宽判定 / BDAV 探测与升级 |
| `echo-exo-selector` / `echo-exo-codec-init` | 解码器候选与实选；`kind=SOFTWARE` 播 4K Main10 必失败 |
| `echo-iso-error:<msg>` | 解析或定位失败；`volume recognition missing` 不等于文件不是 ISO |
| `echo-iso-probe:open=…:total=…:mode=…` | 起播探测：本次可读与真实总长对比。探测固定请求 `Range: bytes=0-4095`（4KB），所以 `open=4096` 是常态。总长只认 `Content-Range` 的 `total`（`mode=200` 时才回落 `Content-Length`）。`mode` 为 `206` / `200` / `range-none`，其中 `range-none` 直接失败并提示资源不完整 |
| `echo-iso-probe-head` | 探测到的首 16 字节 hex；BD 盘前 4KB 常为全零，不代表盘坏 |
| `echo-iso-truncated:<pos>:<remaining>` | 上游提前 EOF（不是本次读长度用尽），表现为播到一半停住或直接结束，指向源侧截断 |
| `echo-iso-stream-unmapped` | PMT 声明了但自定义与 media3 reader 都不支持的流（如 `0xA1` 从属音频、`0xEA` VC-1），该轨被静默丢弃、不进菜单 |
| `echo-iso-root` | BDMV 找不到时打印根目录前 12 项，区分「盘里真没有」与「套了一层文件夹」 |
| `echo-iso-bdmv:nested=<dir>` | 命中的 BDMV 在一个包装目录里（解析已支持） |
| `echo-iso-volume-key` | 每次会话算出的内存缓存指纹（`IsoVolumeCache`），`firstBytes` 长度应为 4096 |

## 走查清单

每次改动 `engine/iso/**` 或 `PrimaryVideoExtractor` / `BdTsPayloadReaderFactory` 后按下面各项核对。真机点播放等设备操作按仓库红线由人工或经明确授权执行。

1. **单段 ISO**：日志依次走通 `udf-vrs` → `m2ts` → `mpls`（`duration == unique`）→ `playlist` → `pgs-format` → `track-defer` → `echo-exo-selector` → `codec-init` → `bps`，进度约 1 秒每秒推进，无 `echo-iso-error`。
2. **多段 ISO**：`playlist:segments` 为对应段数且出现 `playlist-append`；跨段无黑屏、无 `codec-init` 重建。
3. **音轨**：菜单条数等于 STN 音轨数；主音轨正常出声（如 48kHz / 5.1 声道）；不出现 `track-drop` 紧跟 `track-late` 的组合。
4. **字幕**：PGS 轨都能切，轨名带语言且显示 `PGS`（不是 `APPLICATION/PGS`），位图不拉伸。退出播放页后 10 分钟内重新进同一集，让 `IsoVolumeCache` 与磁盘快照两条路径各命中一次，轨名语言必须仍在（原因见「设计取舍」中的「语言表每次 resolve 重新发布」一行）。这条比「能不能播」更容易回归。
5. **4K 单层**：送解码的 Format 是 3840×2160；若失败，失败码必须是 `NO_EXCEEDS_CAPABILITIES`（设备能力边界），不能是零视频轨。
6. **4K 双层 DV**：`video-skip` 只出现一次，解码对象是主层。
7. **诱饵盘**：`chosen` 是正片且 `duration == unique`；诱饵可以仍在 `top=` 里，但要排在正片后面。
8. **混合盘（ISO9660 + UDF 1.02）**：`udf-vrs:NSR02` 之后全链路走通。
9. **碎片盘**：`target-runs` 为多 run 也能正常播放。
10. **裸 192B m2ts**：`bdav-probe` 识别 192 对齐后起播；空壳源在十几秒内快速失败并提示资源不完整。
11. **音乐页拦截**：ISO 内容被拦下（`echo-iso-music-bail`），不进音乐页、不在后台静音播放。
12. **seek 与续播**：ISO 内拖动或 RAP 起播后出现新的 `codec-init` 且画面正确，连续拖动三次均成立。
13. **多段大盘加网盘源（连接风暴回归）**：mpls 数 ≥100 的盘在网盘源上起播，连续播 2 分钟不出现 `echo-exo-player-error`，`echo-iso-bps` 不持续低于需求的 50%。抓包统计 SYN ÷ Range 比值应明显大于 1（连接在复用），起播窗口 SYN 不出现每秒数百的尖峰。这是「能解析但播不动」的核心判据。

## 设计取舍

| 决策 | 理由与代价 |
|---|---|
| 只用 media3 扩展点（`DataSource` / `TsPayloadReader.Factory` / `ExtractorOutput`），不 fork | 便于跟随上游升级；代价是个别行为要在包装层绕（对应「不变量（违反即回归）」中的 Format 声明、数据不扣留与 `endTracks()` 三条规则） |
| 不加 native，TrueHD 只取 AC-3 core | 有损码率约 640kbps；纯 TrueHD 无 core 的盘不产音轨，而不是「有轨无声」 |
| 选片用去重时长启发式，不做 BD-J 解析 | 挡得住重复段诱饵，挡不住「每段微调 in/out」的精细结构；暂不提供用户手选播放列表入口 |
| 4K Main10 解不动如实上报，不做软解兜底 | 软解回退本身未实现，且 4K 软解在多数设备上也不可用 |
| seek 走「重建 MediaSource + RAP 起播」，不做解码器复用 | 重建路径按 CLPI 访问点算精确字节偏移、直接开新 period |
| 音轨「晚到」用临时 Format，不用时间窗丢轨 | 时间窗会误伤晚到的真实主音轨 |
| 延迟声明门保留，作为兜底保险 | 有了临时 Format 后它通常不参与，留着兜住「既无格式又无数据且未覆盖的类型」 |
| 多段盘用 `ConcatenatingMediaSource` 逐段追加 | 段首必带参数集，跨段可复用解码器；代价是 seek 更容易触发 MediaSource 重建 |
| 音频解码失败只换音轨，不碰解码方式 | 落地由 `IsoAudioFallback` 按内容（VOD URL）记录被拉黑 PID，重建 MediaSource 时 `PrimaryVideoExtractor` 不再声明它（打 `echo-iso-audio-skip`），track selector 自然落到下一条。提示用 `player_audio_track_fallback_tip`（「音轨无法解码，自动切换」）。不做自动切软解，也不改 `exo` 解码设置，音频分支在 `autoRetry` 里直接 return。同 URL 再次播放时拉黑仍然生效，因为解码器能力不会因重播改变 |
| 语言表每次 resolve 重新发布 | `pid` 到语言的映射表随 `IsoVolumeInfo` 携带，并由 `IsoResolver.resolve()` 每次重新发布（含命中卷缓存）。语言表是会话态，`MediaSources.createIsoMediaSource` 每次都会执行 `IsoPlaylistState.reset()`。若只在 locate 里发布语言表，命中 `IsoVolumeCache`（进程内 LRU 4 条、TTL 10 分钟）时 locate 不会跑，表被清空却没重建，所有轨就会失去语言、字幕菜单退化成「字幕1/2/3…」。代价是 `IsoVolumeInfo` 多两个字段，加每次 resolve 一次 O(n) 映射重建。 |
| 起播解析只减少请求条数、不加并发 | mpls 读前按 extent 合并成 1 到 4 个窗口一次预取（`mplPrefetchPlan`，单窗上限 4MB、间隙上限 256KB、密度下限 50%），失败回落逐文件。每个窗口跑在 `IsoMplsFetch` 的独立预取线程上，`Future.get(3s)` 超时即放弃（后台跑完仍会填 cache），超时后不再试后续窗口。解析段耗时取决于请求条数乘冷首字节延迟，`IsoMplsFetch` 主抓取保持串行（`THREADS = 1`）以避免连接风暴（见「已知故障与判据」中根因为“连接不复用”的表格行）。窗口守卫不满足时直接退回原路径。配套约束是 `UdfParser` 的 span 缓存加总字节上限 8MB：fast 路径预取成功才把条目计入 `covered`，未覆盖的条目仍走二次预取（`mplPrefetchCandidates`）。 |
