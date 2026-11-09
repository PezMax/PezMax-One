# AGENTS.md —— PezMax-One for Android（Kotlin + Compose + Kanesumi-sec-a）

本文件是 `android/` 目录的权威指南。仓库级约定见仓根 `AGENTS.md`，跨端架构见 `docs/ARCHITECTURE.md`。

**状态（2026-11-08）**：M1 首版已落地。`core/` 跑通仓根 `spec/fixtures/` 的十份夹具，
`app/` 用 Kanesumi 组件接上登录、资料库（文件树 / 搜索 / 电子书 / 书签）、详情、PDF / 图片 / TXT 阅读器、
下载队列、我的（收藏 / 下载 / 上传）、通知与设置。A1（composite build）通过，A2（大 PDF）与 A3（EPUB）
**未做**；APK 只在模拟器（Pixel 10 / API 37）上冒烟过，中端真机与 100 页以上扫描件还要跑一轮。

> 样板是兄弟仓库 Ncrust 的 Android 端（`../../Ncrust/AGENTS.md`），本文没写的工程细节按 Ncrust 的做法办。

## 立项决策

| 决策 | 结论 | 原因 |
|---|---|---|
| UI | Jetpack Compose + **Kanesumi-sec-a**；**不依赖 `material3`**，Material 只允许 `material-icons-extended`（图标） | 与 Ncrust 一致；Kanesumi 组件已覆盖外壳、列表、对话框、底部表单 |
| 引用 Kanesumi | composite build：`android/settings.gradle.kts` 里 `includeBuild("../../Kanesumi-sec-a")` + 显式 `dependencySubstitution`；Kanesumi 上 Maven Central 后删除该块 | Ncrust 已验证；注意本项目 Gradle 根在 `android/`，相对路径比 Ncrust 多一层 |
| 工具链 | 与 Kanesumi-sec-a / Ncrust 对齐（compileSdk 36、Kotlin 1.9.24、Compose BOM 2024.12.01、AGP 8.5.0、Java 11），minSdk 24（D7） | composite build 要求版本相容；先跟随，不单独升级 |
| 业务核心 | `core/` 模块（纯 Kotlin/JVM，无 Android 依赖），JVM 单测读 `../../spec/fixtures/` | 与另两端对称；页面里不写协议与状态机 |
| 状态 | 无 DI 框架，单例服务定位（`ServiceLocator`）；`ViewModel + StateFlow`；高频值在叶子 composable 或 draw scope 里收集 | 同 Ncrust |
| 动画 | Kanesumi `sokuou` 预设（`SokuouTweens` / `SokuouPresets`）；单一 progress + `graphicsLayer`，不用 `animateFloatAsState` 驱动视觉 | GPU 零重组 |
| 网络 | OkHttp（不用 Retrofit）；Bearer 拦截器在 `PezMaxClient`；401 → `SessionEvents` | 信封解析在 `core/net/Envelope.kt`，一行都没写进页面 |
| i18n | 运行时 `Strings` 数据类 + `LocalStrings`；M1 只做 zh-CN | 界面文字不许写死 |

## 包名与版本

| 项 | 值 | 说明 |
|---|---|---|
| `applicationId` / `namespace` | `io.github.pezmax.one` | 首次发布后可改的空间为零，改前先与负责人确认 |
| Android 包代码根 | `io.github.pezmax.one`（app）、`io.github.pezmax.one.core`（core） | 与 Kanesumi 的 `io.github.takahashirinta.*` 区分 |
| 版本号 | `android/app/build.gradle.kts` 的 `versionName` / `versionCode` | 唯一来源（`docs/RELEASES.md`）；当前 `1.1.0` / `1` |
| 默认后端 | `android/gradle.properties` 的 `pezmax.baseUrl` → `BuildConfig.DEFAULT_BASE_URL` | D13；Kotlin 里不写死地址 |

## 布局

```
android/
├── settings.gradle.kts        # includeBuild("../../Kanesumi-sec-a")
├── gradle/libs.versions.toml  # 版本目录，模块里不散写版本号
├── core/                      # 纯 Kotlin/JVM：契约、业务、状态机；JVM 单测跑 spec 夹具
│   └── src/test/kotlin/…      # 读 ../../spec/fixtures，不复制夹具
└── app/                       # Compose + Kanesumi：页面、阅读器、平台集成
```

- 窄屏（< 600dp）：`MetroShell` + `MetroBottomNav`（首页 / 资料库 / 社区 / 我的），资料库内用 `MetroTabRow`
  切资料、电子书、书签。
- 宽屏（≥ 600dp）：尚未接 `MetroSidebar`（M2）。
- 下载进度是底部叠层：`MetroShell` 的 `bottomBar` 里 `DownloadBar` + `MetroBottomNav`；
  `DownloadBar` 用 `rememberBottomStackReservation("pezmax.downloadBar", 44.dp)` 登记高度，
  内容侧统一用 `bottomOverlayPadding()` 作 `contentPadding`，**不在列表末尾手加 Spacer**。
- 阅读器的页码条自己让出 `bottomOverlayPadding()`：页面区域 `weight(1f)`，页码条在导航之上。
- 详情 / 设置 / 我的下载等二级页压在页签之上，用 `AppViewModel` 的页面栈 + `BackHandler`；不引 navigation-compose。

## core 的边界

`core/` 只做判定，不碰 Android API 与 UI：

| 文件 | 内容 | 夹具 |
|---|---|---|
| `net/Envelope.kt` | 信封、401、哈希缓存、文件流判定顺序 | `envelope/` |
| `net/Pagination.kt` | 参数归一、上限 100、按 total 拉全量 | `pagination/` |
| `auth/AuthValidation.kt` | 注册 / 两步找回 / 登录表单校验 | `auth/` |
| `url/UrlNormalizer.kt` | 相对路径、内网 host、`minio://` 过渡归一 | `url/` |
| `cache/HashCache.kt` | 键、可用性、落地决策、乱序丢弃 | `state-cache/` |
| `download/DownloadPlanner.kt` | `before` / `response` / `after` 与「我的下载」合并 | `download/` |
| `upload/UploadValidation.kt` | 白名单、字节 vs rune、转档上限、UTF-8 | `upload/` |
| `update/UpdateChecker.kt` | CrateStack 资产挑选、版本比较、镜像 | `update/` |
| `notification/NotificationLogic.kt` | 通道、弹窗队列、已读、feed 缓存、可关闭 | `notification/` |
| `tree/FileTree.kt` | 树 → 行、面包屑、fileId | `file-tree/` |
| `reading/PdfGeometry.kt` | 连续视图几何、渲染窗口与顺序、缩放、缓存键、网格、淘汰 | `reading/` |
| `model/Payloads.kt` | file / ebook / bookmark / user / rank / captcha / login 的显式读键 | —— |

夹具路径由 Gradle 注入：`systemProperty("pezmax.specDir", rootProject.file("../spec"))`；
从 `android/core` 出发的相对路径是 `../../spec`。**不复制夹具、不为让测试变绿改夹具。**

## 阅读器

| 格式 | 实现 |
|---|---|
| PDF | `android.graphics.pdf.PdfRenderer`（先下载到 `files/Downloads`）；连续 / 网格两视图；位图按显示宽度渲染，LRU 内存 + `cacheDir/pezmax/pdf/{fileId}/p{n}_{scale}.png` 磁盘缓存；渲染串行（`PdfRenderer` 线程不安全），几何与顺序来自 `core/reading/PdfGeometry` |
| 图片 | `BitmapFactory` 按目标宽度下采样后 `Image` |
| TXT / Markdown | 直接读本地文件（≤ 2 MB）按 `MetroText` 渲染 |
| EPUB | **未做内嵌解析**：`FileProvider` 交给系统阅读器（A3 结论前不选 Readium / WebView） |
| MOBI / AZW3 | `Intent.ACTION_VIEW` + `FileProvider` |

## 平台集成

| 需求 | 实现 |
|---|---|
| 凭据 | Android Keystore 生成的 AES-GCM 密钥加密后写 `files/credentials.bin`；`androidx.security:security-crypto` 已弃用，不引入 |
| 设置 | `SharedPreferences("pezmax.settings")`；服务器地址、强调色、主题、镜像、更新节流 |
| 网络时限 | 接口调用走 `http`（connect 15s / read 30s / **call 45s**）：整体时限是「界面不能无限转圈」的底线；下载与上传走 `streamHttp`（`callTimeout = 0`），否则大文件会被 45 秒掐断 |
| 系统栏 | `MainActivity` 里 `isAppearanceLightStatusBars = !darkTheme`：深浅由设置决定，不是系统主题，只靠 `enableEdgeToEdge()` 的 auto 会在深色界面留一排看不见的黑图标 |
| 下载 | 自管 OkHttp 流式 + `.part` + `.part.json`（只存 ETag）+ `Range` / `If-Range`；串行队列；401 保留半成品并通知会话失效 |
| 上传 | **未接**（core 的校验与 M2 页面待做） |
| 通知 | 服务端弹窗 / 滚动通知在应用内展示；本地已读 / 已弹过写 `files/notice_reads.json`。测试服 `/system/notification/user/*` 回的是 SPA 的 HTML，现网路由确认前铃铛是空的 |
| 更新 | 照搬 `docs/RELEASES.md`：GitHub Releases API → `UpdateChecker` → 下载 APK → `FileProvider` 安装；24 小时节流 |
| 外链 | 书签用 `Intent.ACTION_VIEW`；未接 Custom Tabs |

## 构建与验证

```powershell
cd android
.\gradlew.bat :core:test          # 十份夹具，全部读 ../../spec
.\gradlew.bat :app:assembleDebug  # APK 在 app/build/outputs/apk/debug/
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

- 本机验证（2026-11-08）：`:core:test` 全绿；`:app:assembleDebug` 通过；模拟器 Pixel 10（API 37）
  上跑过登录（devserver `demo/demo1234`）、树导航、TXT / PDF 阅读、下载与「我的下载」、我的、设置。
- **devserver 联调**：`spec/tools/devserver` 起在 `127.0.0.1:9033`，模拟器里服务器填 `http://10.0.2.2:9033`；
  登录页底部「服务器」可改（登录前也能改）。devserver 现生成的 PDF 没有中文字体，页面里的中文显示为 `?`，
  这是镜像的取巧实现，不是客户端问题。
- 默认后端 `http://82.156.245.102:9033` 是测试服，明文 HTTP 靠 `usesCleartextTraffic="true"`；上生产前改 HTTPS 并收掉该开关。

## M0 验证项（Android）

| # | 验证项 | 状态 |
|---|---|---|
| A1 | composite build：`android/` 下 `./gradlew assembleDebug` 引用兄弟 `Kanesumi-sec-a` 编过 | ✅ 2026-11-08，`app-debug.apk` 16.5 MB |
| A2 | `PdfRenderer` 大文件：100 页以上连续视图滚动流畅、无 OOM | ⏳ 未做；阅读器已按 ±2 页窗口 + 页缓存调度，`core/reading` 有 48 例几何判据 |
| A3 | EPUB 方案：离线打开、翻页 / 目录 / CJK 排版、APK 增量 | ⏳ 未做；当前交给系统阅读器 |

## 已知缺口（按优先级）

0. **依赖 Kanesumi 的一处控件修复**：`MetroTextField` 原先只有文字宽度可点，实机上「用户名 / 密码点不进去」。
  已在 Kanesumi-sec-a `b8e51a5`（`fix(controls): MetroTextField 整块底板可聚焦`）修掉；组合构建取的是本地源码，
   拉 Kanesumi 时不要回退到该提交之前，否则死区复现。
1. **上传**：SAF 多选 / 文件夹、multipart 流式、转档排队提示、我的上传的编辑与删除。
2. **EPUB**：A3 选型前只做外链；选型后阅读器与 Windows 共用同一套前端资产。
3. **宽屏**：≥ 600dp 的 `MetroSidebar` 与 `ResponsiveContent` 居中限宽。
4. **下载体验**：前台服务 / 通知栏进度、SAF 或 MediaStore 落盘、服务端记录合并的 ebook 分支。
5. **通知**：铃铛未读只在应用内；`POST_NOTIFICATIONS` 运行时请求未做（当前不用系统通知）。
6. **观感**：登录 / 首页 / 设置已按 2026-11-09 的构图收过一轮；详情页封面位仍是占位块，
   资料库树行与各页空态还可以再收，图标族尚未统一。
7. **测试**：`app/` 只有 JVM 单测位（`core`），没有 instrumentation；界面回归靠手工。

## 本端纪律

- 协议、状态机、几何、校验一律进 `core/`；页面只做「取值 → 摆放 → 触发」。
- 先改 `spec/`，再改实现；夹具红了先看 spec 与上游源码，确认实现错在哪。
- Kanesumi 铁律：零 M3、直角、无阴影、无边框、`SokuouTweens`；组件优先用 `Metro*`，不自己造轮子。
- 不写死版本号与后端地址；版本读 `BuildConfig.VERSION_NAME`，地址读 `AppSettings.baseUrl`。
- **不手写 `Accept-Encoding`**：OkHttp 只有在自己添加该头时才透明解压 gzip；手写会把压缩体交给 JSON
  解析器，表现为「请求有误」。下载要 `identity` 是例外（避免 Range 偏移错位）。
- **认证类提交必须有终局**：`AppViewModel.attempt()` 统一接异常，`errorText()` 给空消息兜底，
  登录页常驻「已等待 N 秒」并在 20 秒后给出检查提示，debug 构建多一行「诊断：code / 耗时」。
  任何一条路径都不许把用户留在转圈里——实机上「按了登录一直转、什么都不说」比报错更难查。
- 登录页构图：3dp 强调色条 → 字标（`pageHeading` + 大字距英文）→ 三个内容色块 → 页签 → 表单 →
  底部服务器区。键盘弹起时收起字标 / 内容块与服务器区，保证「登录」按钮始终在可视区。
- 设置页构图：分组标题（`label` + 字距）→ 一块连着的 `surface` 行，行间 1dp 分隔线，动作贴右；
  不在左侧堆大小不一的按钮。
- 文档与提交信息用中文；`android/` 的 commit scope 写 `(android)`。
