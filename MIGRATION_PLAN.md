# Raspberry 迁移计划：ijkplayer → ExoPlayer（Media3）、Cling → jUPnP

> 编制：2026-12-30。基线 = 当前工作区（AGP 8.13.2 / Gradle 8.13 / compileSdk 36 / targetSdk 36 /
> minSdk 23 / Cling 2.1.2 + Jetty 8.1.22 / ijkplayer 0.8.8，上一轮依赖升级的未提交状态）。
> 原则：**分阶段、可独立回退**；播放器与 DLNA 两条链路互不阻塞，Phase 1 做完即可独立验证。

## 1. 目标与范围

- 播放组件：`ijkplayer 0.8.8`（2019 终版、无维护）→ **AndroidX Media3 ExoPlayer**。
- DLNA 组件：`Cling 2.1.2 + Jetty 8.1.22`（javax 时代、需 orbit 排除 hack）→ **jUPnP 4.0.0**（Cling 同作者继任者，API 同构）。
- minSdk **尽可能低**：结论见 §3——受 jUPnP 3.x/4.x 硬性 API 26 限制，终态取 **26**；若坚持 21 只能走 jUPnP 2.x 遗留分支（不推荐，理由见 §3）。

非目标（本计划不做，另立任务）：

- 不转 Kotlin、不重写 UI（`PlayerActivity` 遥控键交互、加载遮罩、底部进度条保留）。
- 不做后台播放 / `MediaSession` / 通知栏控制（Phase 3 可选）。
- 不加控制点（搜索/浏览设备）功能：本应用只做 MediaRenderer；`RenderingControl`（音量/静音）列为 Phase 3 可选。
- 不升级 AGP/Gradle（保持 8.13.2/8.13）；不升 compileSdk/targetSdk（保持 36）。

## 2. 现状盘点（代码事实）

### 2.1 播放链路

| 部件 | 现状 |
|---|---|
| `player-java/.../player/VideoPlayer.java`（346 行） | `FrameLayout` 容器，自建 `SurfaceView` + `IjkMediaPlayer`；手写 `AudioFocusHelper`（约 70 行）；`setOption` 散落：`framedrop=1`、`packet-buffering=0`、`mediacodec*` 四项（由 `setEnableMediaCodec` 控制，`PlayerActivity` 里硬编码传 `false`） |
| `player-java/.../listener/VideoListener.java` | 直接继承 7 个 `IMediaPlayer.On*Listener` 接口，`PlayerActivity` 实现它 |
| `app/.../PlayerActivity.java`（313 行） | 绑定 `VideoService` 接收 `onDestroy`；DPAD：上下键显隐控制栏、左右键加速 seek（步进 5/5/10/20/30/60 秒，500ms 后落点）、中心键暂停/继续、双击返回退出；500ms 定时器刷新 `mm:ss/mm:ss` 与 SeekBar；`onPrepared` 后自动 `start()` |
| 布局 | `activity_player.xml` 内嵌 `<com.raspberry.player.player.VideoPlayer>`；`activity_player_bottom.xml` 为时间 + SeekBar 的 `<include>` |

行为要点（迁移须保持）：HTTP URL 播放（含 `Map<String,String>` 请求头，当前调用方未传）、硬解开关语义、音频焦点抢占/恢复、seek 落点延迟、加载遮罩。

### 2.2 DLNA 链路（MediaRenderer）

| 部件 | 现状 |
|---|---|
| `upnp/UpnpService.java` | 继承 Cling `AndroidUpnpServiceImpl`，自定义配置：注册表维护间隔 7000ms、独占服务类型 AVTransport/RenderingControl/ContentDirectory（实际只注册 AVTransport） |
| `MainActivity.createDevice()` | `UDN("MediaRenderer")` **固定字符串**（所有安装同一 UDN，bug）；`AnnotationLocalServiceBinder` 读 `AVTransportService`；`LastChangeAwareServiceManager` + `AVTransportLastChangeParser`；每秒 `Handler` 循环 `fireLastChange()` |
| `upnp/MediaRenderer/*`（4 个状态 + 状态机接口） | `NoMediaPresent / Stopped / Playing / PausedPlay` 的子类；`setTransportURI` 统一写 `MediaInfo`/`PositionInfo`（**时长与位置为占位假值** `PositionInfo(1, metaData, uri)`）并调 `VideoService.getEvent().onNewMedia(uri, metaData)`；`stop()` 调 `VideoService.destroyAll()`；`play/pause/seek` 只做状态迁移，**不驱动真实播放器**（播放器由 `PlayerActivity` 自行控制） |
| `VideoService.java` + `VideoServiceEvent` | 静态事件总线：`MainActivity` 注册 `bindEvent`，收到新媒体后 `destroyAll()` + 启动 `PlayerActivity`；`PlayerActivity` 注册 `bindOnDestroy`，收到 `onDestroy` 即退出 |

已识别缺陷（迁移时一并修，Phase 2/3）：固定 UDN；`PositionInfo`/`MediaInfo` 不反映真实播放进度；状态机与播放器双轨（控制点调 Play/Pause/Seek 不影响真实播放）；`MainActivity` 的 `fireLastChange` Handler 永不移除；`RenderingControl` 未注册。

## 3. 选型与版本钉版（2026-12-30 实测核实）

### 3.1 依赖版本

| 依赖 | 钉版 | 依据 |
|---|---|---|
| Media3 `media3-exoplayer` / `media3-ui` / `media3-datasource` | **1.11.2** | 最新稳定版（1.12.0 仍为 rc）；minSdk 23（见 §3.2） |
| jUPnP `org.jupnp:org.jupnp.android` + `org.jupnp:org.jupnp.support` | **4.0.0** | 最新版；`org.jupnp.android` 已捆绑 Jetty 9.4 transport（`org.jupnp.transport.jetty9`），**不再手写 Jetty 依赖**；需补 `runtimeOnly org.slf4j:slf4j-jdk14`（版本取 jUPnP 4.0.0 BOM 一致值，官方 Android 示例做法） |
| appcompat / annotation | 1.8.0 / 1.11.0 | 维持现状（minSdk 23/21，均 ≤ 终态 26） |
| AGP / Gradle / compileSdk / targetSdk | 8.13.2 / 8.13 / 36 / 36 | 维持现状；jUPnP 为 Java 11 字节码，D8 正常处理，官方称 AGP 默认 desugaring 够用，无需 coreLibraryDesugaring |

### 3.2 minSdk 决策：终态 26（不可再低，除非走遗留分支）

实测下限：

- **Media3**：minSdk 21 上限是 **1.8.0**；**1.9.0 起升至 23**（已逐版解 AAR `AndroidManifest.xml` 核实：1.6.1/1.7.0/1.8.0 = 21，1.9.0/1.10.0/1.11.2 = 23）。
- **jUPnP**：官方 Android 文档明确——**3.x 与 4.x 要求 Android 8.0（API 26）+**，低于 26 只能用 jUPnP 2.x（最新 2.7.1，已停滞）。
- appcompat 1.8.0 要求 minSdk 23；1.7.1 才是 21。

推论：

| 目标 minSdk | 代价 |
|---|---|
| **26（推荐）** | 全部最新版（Media3 1.11.2 + jUPnP 4.0.0）；仅损失 Android 5.1–7.1（API 22–25）设备，对 2026 年的 TV 投屏应用可忽略 |
| 23 | **死区**：Media3 1.11.2 可以，但 jUPnP 3/4 不支持——当前 minSdk 23 恰好落在不可行的区间 |
| 21 | 需同时降级三处：jUPnP 2.7.1（遗留）、Media3 ≤ 1.8.0、appcompat ≤ 1.7.1；不推荐 |

**执行口径**：Phase 1（播放器）minSdk 可暂留 23（Media3 1.11.2 兼容）；Phase 2（jUPnP）时升至 26，一次到位。

## 4. 目标架构

### 4.1 播放器：`VideoPlayer` 保持门面，内部换 ExoPlayer

- `player-java` 模块保留（不合并到 app，Phase 3 再议）；`VideoPlayer` 仍为 `FrameLayout` 容器，但内部改为托管 `androidx.media3.ui.PlayerView`，删除自建 `SurfaceView`。
- 播放器：`androidx.media3.exoplayer.ExoPlayer`；数据源：`DefaultHttpDataSourceFactory`（`setDefaultRequestProperties(mHeader)` 承接原请求头）；`AudioAttributes` 设 `CONTENT_TYPE_MOVIE` + `setHandleAudioFocus(true)`，**删除手写 `AudioFocusHelper`**。
- 对外 API 保持不变（`setPath` / `setPath(path, header)` / `load()` / `start()` / `pause()` / `stop()` / `reset()` / `release()` / `seekTo` / `getDuration` / `getCurrentPosition` / `isPlaying` / `setVideoListener`），`PlayerActivity` 主体代码几乎不动。
- `VideoListener` 改为不带 `IMediaPlayer` 参数的自有接口（`onPrepared()` / `onCompletion()` / `onError(Exception)` / `onBufferingUpdate(int percent)` / `onVideoSizeChanged(int, int)` / `onSeekComplete()`），由 `Player.Listener` 适配。`PlayerActivity` 的 7 个回调签名随之简化。
- ijk `setOption` 映射：

  | ijkplayer | Media3 |
  |---|---|
  | `framedrop=1` | 无直接对应（接受损失；ExoPlayer 自带渲染节奏） |
  | `packet-buffering=0` | `DefaultLoadControl.Builder().setBufferDurationsMs(...)` 调小预缓冲，实测调参 |
  | `mediacodec*`（硬解开关，当前传 `false`） | `DefaultRenderersFactory` 的 `MediaCodecSelector`（偏好硬解/软解）；默认改回硬解并实测，保留 `setEnableMediaCodec` 入口 |
  | `setVolume` | `Player.setVolume(float)`（焦点 duck 时 0.1f 逻辑保留在焦点回调内，或改由 ExoPlayer 焦点处理后删除） |
  | `setDisplay(SurfaceHolder)` | `PlayerView` 内部管理（`setVideoTextureViewType` 保持默认 SurfaceView） |

### 4.2 DLNA：包名迁移 + 内置服务，状态机 1:1 移植

- 包名映射（jUPnP 由 Cling 派生，类名/方法基本同构，编译期逐个确认）：

  | Cling | jUPnP |
  |---|---|
  | `org.fourthline.cling.*` | `org.jupnp.*` |
  | `org.fourthline.cling.android.AndroidUpnpServiceImpl` | `org.jupnp.android.AndroidUpnpServiceImpl`（内置实现，见下） |
  | `org.fourthline.cling.support.avtransport.*` | `org.jupnp.support.avtransport.*`（已实测 4.0.0 support jar 含状态机/LastChange/callback 全套） |
  | `org.seamless.statemachine.States` | 仍为 seamless 状态机（编译期确认；若 4.0 已替换则按新 API 适配） |

- `UpnpService` 自定义类**删除**：改在 `AndroidManifest.xml` 声明内置 `org.jupnp.android.AndroidUpnpServiceImpl`（官方 Android 示例做法）。原自定义配置（7000ms 维护间隔、独占服务类型）评估后丢弃：独占类型无意义（只注册 AVTransport 设备）。
- `MediaRenderer/*` 4 个状态类与 `MediaRendererStateMachine` 1:1 移植（仅改 import）；`LastChangeAwareServiceManager` / `AVTransportLastChangeParser` 保留。
- `MainActivity.createDevice()` 移植：`UDN.uniqueSystemIdentifier("Raspberry")` 替代固定 `new UDN("MediaRenderer")`；`fireLastChange` 的每秒 Handler 从 `MainActivity` 移入播放器状态管理侧（Phase 2 先放 `VideoService`/`RendererController`，Phase 3 收敛）。
- 删除：`cling-core` / `cling-support`、`jetty-*` 三件套、`javax.servlet-api`、orbit `configurations.all exclude` hack、`http://4thline.org/m2` 仓库、`System.exit(1)` 等 Cling 时代遗留。
- `VideoService` 静态事件总线在 Phase 2 **暂保留**（行为等价：`setTransportURI` → `onNewMedia` → 启动 `PlayerActivity`；`stop()` → `destroyAll()` → 退出），Phase 3 再统一为状态机直接驱动播放器。

## 5. 分阶段执行

### Phase 0 — 基线冻结（0.5 天）

1. 先提交当前工作区的依赖升级（AGP 8.13.2 / Cling 2.1.2 / minSdk 23 等）与 README，建分支 `migrate/media3-jupnp`，打基线 tag。
2. 录制当前行为清单（验收对照表）：控制端投屏播放、暂停/继续、Seek（控制端与遥控键）、Stop 退出、双击返回退出、加载遮罩、友好名显示。
3. 明确测试设备与控制端（手机 UPnPCast / PC 客户端）、测试 URL 样本（HTTP 直链、带请求头、HEVC、高码率）。

### Phase 1 — 播放器：ijkplayer → Media3（2–3 天）

改动文件：`player-java/build.gradle`、`VideoPlayer.java`、`VideoListener.java`、`app/build.gradle`（移除 `project(':player-java')` 的 ijk 传递依赖影响评估）、`PlayerActivity.java`（回调签名）、`activity_player.xml`（若布局改为直接放 `PlayerView` 则同步）。

步骤：

1. 依赖：`player-java` 换 `media3-exoplayer` / `media3-ui` / `media3-datasource` 1.11.2，删 5 个 `ijkplayer-*`；minSdk 暂留 23。
2. `VideoPlayer` 重写为 `PlayerView` 门面（§4.1），保留全部公开 API；`load()` 内部 `setMediaItem` + `prepare()`，`start()`/`pause()` 映射 `play()`/`pause()`（不再依赖 `onPrepared` 才起播——ExoPlayer 可在 prepare 前调用 `play()`）。
3. `PlayerActivity` 回调改写；`onPrepared` 后自动起播逻辑改为 `load()` 后直接 `start()`（保留加载遮罩至 `STATE_READY`）。
4. `./gradlew :app:assembleDebug` + 真机验证：直链播放、请求头、seek 精度、缓冲恢复、音频焦点（来电/切 App）、DPAD 全键位、播放结束、后台切走再回。

验收：无 ijk 依赖残留；行为清单全部通过；APK 体积与启动时间不劣于基线（记录对比）。

回退：单分支单提交，可整体 revert，基线 tag 随时可恢复。

### Phase 2 — DLNA：Cling → jUPnP 4.0.0（2–3 天）

改动文件：`app/build.gradle`、`build.gradle`（删 4thline 仓库）、`MainActivity.java`、`upnp/*`（6 个文件）、`AndroidManifest.xml`、`VideoService.java`（仅 `fireLastChange` 归属调整，如有）。

步骤：

1. 依赖：`org.jupnp:org.jupnp.android` + `org.jupnp:org.jupnp.support` 4.0.0，`runtimeOnly slf4j-jdk14`；删 Cling/Jetty/servlet-api/orbit 排除；**minSdk 23 → 26**。
2. Manifest：删自定义 `UpnpService`，加 `org.jupnp.android.AndroidUpnpServiceImpl`；权限复核（`CHANGE_WIFI_MULTICAST_STATE` 保留，`READ_PHONE_STATE`/`WAKE_LOCK` 无代码引用时清理）。
3. 机械移植：`MediaRenderer/*`、`MainActivity.createDevice()` 包名替换；UDN 改 `uniqueSystemIdentifier`；`System.exit(1)` 改异常日志。
4. `./gradlew :app:assembleDebug` + 控制端验证：发现设备、SetAVTransportURI、Play/Pause/Stop/Seek、GENA 事件（TransportState 变化）、多控制端切换、关屏/休眠后重新发现。

验收：无 cling/jetty8 残留；控制端行为清单与基线等价；`assembleRelease`（minify 开启）构建通过（jUPnP 自带 R8 keep rules，实测确认）。

回退：Phase 1 与 Phase 2 分支/提交独立，jUPnP 失败时可单独回退 Phase 2 而保留新播放器。

### Phase 3（可选，另行决策）— 状态机与播放器统一

- 废除 `VideoService` 静态事件总线，状态机直接驱动 ExoPlayer；`PlayerActivity` 降为纯 UI 观察者。
- `GetPositionInfo`/`GetMediaInfo` 返回真实时长/位置；`Playing.seek()` 保持 Playing（当前错误地转 PausedPlay）；`stop()` 统一停播并回到 Stopped。
- 可选：注册 `RenderingControl`（音量/静音）、`MediaSession` 后台播放、`player-java` 模块合并入 app。
- 本计划不承诺 Phase 3；Phase 1+2 完成后即视为迁移完成。

## 6. 风险清单

| 风险 | 等级 | 对策 |
|---|---|---|
| jUPnP 4.0 与 Cling API 漂移（seamless 状态机、LastChange 签名） | 中 | Phase 2 先只做包名替换编译，报错逐个适配；support jar 已实测含全套 AVTransport 类 |
| Jetty 9.4（jUPnP 内置）替代 Jetty 8 的 Android 行为差异 | 中 | 控制端实测发现/描述文档拉取；必要时在 `AndroidUpnpServiceConfiguration` 子类中调整（保留内置服务时通过配置注入） |
| Media3 码流覆盖不如 ijk/ffmpeg（冷门封装/编码） | 中 | Phase 1 测试矩阵含 HEVC/高码率/带头 URL；记录不支持样本，必要时 `media3-exoplayer` 增补 extractor 依赖 |
| minSdk 26 损失 API 22–25 设备 | 低（已决策） | §3.2 已论证；如未来必须支持低版本，另行评估 jUPnP 2.7.1 分支（Media3 1.8.0 + appcompat 1.7.1） |
| TV WiFi 组播发现不稳定 | 中 | 保留 `CHANGE_WIFI_MULTICAST_STATE`；真机多场景测试（休眠唤醒、AP 切换） |
| R8/minify 下 jUPnP 反射问题 | 低 | 官方称 android/support jar 自带 keep rules；Phase 2 强制跑一次 `assembleRelease` 验证 |
| SLF4J 版本与 jUPnP BOM 不一致 | 低 | 构建期取 BOM 一致版本；`slf4j-jdk14` 为官方示例做法 |

## 7. 验证清单（每阶段）

- [ ] `./gradlew :app:assembleDebug` 通过（走华为云/阿里云镜像，见 `~/.gradle/init.d/mirrors.gradle`）
- [ ] `./gradlew :app:assembleRelease` 通过（Phase 2 强制）
- [ ] `./gradlew :app:dependencies --configuration debugRuntimeClasspath` 无 `cling` / `jetty 8` / `ijkplayer` 残留
- [ ] 真机行为清单（§5 Phase 0）逐项通过
- [ ] `git diff` 只含本阶段文件；构建产物 `.gradle/`、`*/build/` 噪音不入库
