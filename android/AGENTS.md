# AGENTS.md —— PezMax-One for Android（Kotlin + Compose + Kanesumi-sec-a）

本文件是 `android/` 目录的权威指南。仓库级约定见仓根 `AGENTS.md`，跨端架构见 `docs/ARCHITECTURE.md`。

**状态（2026-11-29）**：团队开发的框架已搭好：按功能拆包、Kanesumi 锁定提交、CI 门禁、release 构建。
功能面与 11-08 首版相同：`core/` 跑通十份夹具，`app/` 接上登录、资料库、详情、PDF / 图片 / TXT 阅读器、
下载队列、我的、通知与设置。A1 通过，A2（大 PDF）与 A3（EPUB）**未做**。
11-29 起真机回归恢复可用：当日四项改动（Kanesumi 1.0 升级、网格跳页、数据层错误码、下载前台服务）
已在 Sony 真机（Android 16）+ devserver 上走通主链路；同日下午补完 MVP 链路剩余项
（注册 / 找回 / 401 / 搜索 / 收藏 / 图片与 TXT 阅读），**MVP 验收链路全部通过**，
详见「已知缺口 #0」与「构建与验证」。

## MVP 范围（负责人 2026-11-28 定）

**试卷阅读循环 + 账号基座；社区暂缓。** 验收按这条链路在测试服或 devserver 上手工走一遍：

1. 账号：注册（三步）→ 登录（验证码）→ 两步找回 → 登出；启动恢复会话；401 回登录页。
2. 找卷：资料库文件树 / 条件筛选 / 全库搜索 → 详情。
3. 读卷：下载（续传、串行队列、进度条）→ PDF 连续 / 网格阅读、图片、TXT。
4. 回看：我的下载、我的收藏；再次打开走本地文件。

不在 MVP：社区（排行页只维持现状、不扩展）、上传、电子书 / 书签的扩展能力、EPUB 内嵌、宽屏侧栏。
上面的链路拆分是按现有页面写的，负责人可直接改这一节。

> 样板是兄弟仓库 Ncrust 的 Android 端（`../../Ncrust/AGENTS.md`），本文没写的工程细节按 Ncrust 的做法办。

## 立项决策

| 决策 | 结论 | 原因 |
|---|---|---|
| UI | Jetpack Compose + **Kanesumi-sec-a**；**不依赖 `material3`**，Material 只允许 `material-icons-extended`（图标） | 与 Ncrust 一致；Kanesumi 组件已覆盖外壳、列表、对话框、底部表单 |
| 引用 Kanesumi | composite build：`android/settings.gradle.kts` 里 `includeBuild("../../Kanesumi-sec-a")` + 显式 `dependencySubstitution`；Kanesumi 上 Maven Central 后删除该块。**锁定提交**：构建时比对兄弟仓 HEAD 与 `gradle.properties` 的 `kanesumi.commit`，不一致即报错 | Ncrust 已验证；注意本项目 Gradle 根在 `android/`，相对路径比 Ncrust 多一层。锁定是因为 Kanesumi 版本号恒为 SNAPSHOT，`b177990` 改默认值曾让 PezMax 静默变样 |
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
├── settings.gradle.kts        # includeBuild("../../Kanesumi-sec-a") + 锁定提交检查
├── gradle.properties          # kanesumi.commit、pezmax.baseUrl
├── gradle/libs.versions.toml  # 版本目录，模块里不散写版本号
├── core/                      # 纯 Kotlin/JVM：契约、业务、状态机；JVM 单测跑 spec 夹具
│   └── src/test/kotlin/…      # 读 ../../spec/fixtures，不复制夹具
└── app/src/main/kotlin/io/github/pezmax/one/
    ├── ServiceLocator.kt      # 进程级单例：client、settings、各 Repository
    ├── data/                  # Repository：调 core + 落盘（会话、资料、下载、通知、更新）
    ├── ui/                    # 外壳，所有功能共用
    │   ├── PezMaxRoot.kt      #   会话三态切换、底部导航、页面栈 → 页面
    │   ├── AppViewModel.kt    #   只管会话生命周期、页面栈、toast
    │   ├── nav/Dest.kt        #   页面目的地
    │   ├── component/         #   通用行 / 空态 / 错误态 / apiErrorText
    │   └── i18n/ theme/
    └── feature/               # 一个功能一个包：页面 + 该功能自己的 ViewModel
        ├── auth/              #   登录 / 注册 / 找回（AuthViewModel）
        ├── home/  library/  reader/  downloads/  me/  notice/  settings/
        └── community/         #   排行；MVP 暂缓，只维持现状
```

**功能包的规矩**（多人并行不撞车靠这几条）：

- 功能状态放 `feature/<功能>/<功能>ViewModel`，订阅 `ServiceLocator.session.state`：登录时自己加载，
  登出时自己清空。**不要往 `AppViewModel` 里加功能状态**。
- 需要在登录那一刻就开始工作的 ViewModel（弹窗、更新检查），在 `PezMaxRoot` 里先 `viewModel<…>()` 取一次；
  页面里再取到的是同一个 Activity 作用域实例。
- 页面签名 `XxxScreen(app: AppViewModel, vm: XxxViewModel = viewModel())`：`app` 只用来导航和 toast。
- 新增页面：`ui/nav/Dest.kt` 加一项 → `PezMaxRoot` 的 `when` 接上 → 文案加进 `ui/i18n/Strings.kt`，挨着同功能的已有字段放，减少合并冲突。
- 功能之间不互相 import 页面；共用的行 / 态放 `ui/component/`。接口错误一律 `apiErrorText(result)`。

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
| 下载 | 自管 OkHttp 流式 + `.part` + `.part.json`（只存 ETag）+ `Range` / `If-Range`；串行队列；401 保留半成品并通知会话失效；前台服务 `data/DownloadService`（dataSync）钉住进程，通知栏报进度、观察驱动自停（API 35+ 系统对 dataSync 有 6 小时上限，试卷量级远够） |
| 上传 | **未接**（core 的校验与 M2 页面待做） |
| 通知 | 服务端弹窗 / 滚动通知在应用内展示；本地已读 / 已弹过写 `files/notice_reads.json`。测试服 `/system/notification/user/*` 回的是 SPA 的 HTML，现网路由确认前铃铛是空的 |
| 更新 | 照搬 `docs/RELEASES.md`：GitHub Releases API → `UpdateChecker` → 下载 APK → `FileProvider` 安装；24 小时节流 |
| 外链 | 书签用 `Intent.ACTION_VIEW`；未接 Custom Tabs |

## 构建与验证

**新人第一次上手**：

```powershell
# 两个仓必须同级，组合构建按 ../../Kanesumi-sec-a 找
git clone https://github.com/PezMax/PezMax-One.git
git clone https://github.com/GuitaristRin/Kanesumi-sec-a.git
cd Kanesumi-sec-a; git checkout <android/gradle.properties 里的 kanesumi.commit>; cd ..
# JDK 17 + 21、Android SDK platform 36；android/local.properties 写 sdk.dir（不入库），见 docs/ENVIRONMENT.md
```

```powershell
cd android
.\gradlew.bat :core:test            # 十份夹具，全部读 ../../spec；改了夹具会自动重跑
.\gradlew.bat :app:assembleDebug    # APK 在 app/build/outputs/apk/debug/
.\gradlew.bat :app:assembleRelease  # R8；无 keystore.properties 时出 app-release-unsigned.apk
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

- **提交前门禁** = CI（`.github/workflows/android.yml`）跑的那三条：`:core:test`、`assembleDebug`、`assembleRelease`，
  且不新增编译告警。当前故意保留 1 条告警：`DownloadManager` 的 `lastPersist`（疑似编译器误报，实际用于持久化节流）。
- **升级 Kanesumi**：改 `gradle.properties` 的 `kanesumi.commit`，单独一个 `build(android)` 提交，正文列出
  这段区间里 Kanesumi 的破坏性变更与 PezMax 的跟进；跟进改动出图确认后再提交。
  正在同时改 Kanesumi 本身时，构建加 `-Pkanesumi.allowUnpinned=true`，把不一致降为警告——
  **PowerShell 里要整体加引号**（`"-Pkanesumi.allowUnpinned=true"`）：裸写会被 shell 拆改，
  降级不生效，表现为仍然报锁定错误。
- **release 签名**：`android/keystore.properties`（已 gitignore）写 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`，
  `storeFile` 相对 `android/`。正式密钥由负责人保管，不进仓、不进 CI。
- 本机验证（2026-11-28）：`:core:test` 全绿（56 例）；`assembleDebug` 通过；`assembleRelease` 出 1.5 MB unsigned 包，
  临时密钥走过签名分支（`apksigner verify` 通过）。**没装机**：模拟器缺 hypervisor 驱动，release 包从未运行过。
- 2026-11-08 曾在模拟器 Pixel 10（API 37）上跑过登录（devserver `demo/demo1234`）、树导航、TXT / PDF 阅读、
  下载与「我的下载」、我的、设置；那之后的改动都没有上机。
- **真机回归（2026-11-29）**：Sony XQ-ES72（Android 16）+ devserver（`adb reverse tcp:9033`，应用内服务器填
  `http://127.0.0.1:9033`）。主链路（登录 / 找卷 / 下载阅读 / 我的下载 / 会话恢复 / 登出）通过、无崩溃；
  前台服务的启动、通道创建与自停经 `dumpsys activity services` / `dumpsys notification` 确认。
   adb 驱动输入的坑（Gboard 中文模式）：`input text` 进普通文本框会停在拼音组合区，
   合法拼音段会被转成候选汉字（`regtest2` → 「热工test2」）；密码框与纯数字内容不受影响。
   实测可靠的用法：**账号、答案、关键词一律用纯数字**，字母只进密码框；
   `input keyevent 66` 是 IME action，在多字段表单上会跳到下一字段，别当「提交组合区」用；
   URL 一类字母+符号的串会被全角化，服务器地址框要人工填；
   候选条选词（拼音→中文）依赖 Gboard 候选条坐标，每轮都要重新 dump，尽量避开。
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

**MVP 链路内**（先做这些）：

0. **上机回归**：✅ MVP 链路全部走通（2026-11-29，真机 Sony XQ-ES72 / Android 16，devserver 经
   `adb reverse tcp:9033`）。上午：登录（验证码）→ 树钻取（科目 / 学校 / 类型 / 年份）→ 详情 →
   下载（前台服务启动、通道创建、观察自停）→ PDF 连续 / 网格阅读与跳页 → 我的下载 →
   重启会话恢复 → 登出。下午补完剩余项，全程无崩溃：
   注册三步 → 登出 → 登录（新号）、两步找回（密保三答 → 重置密码 → 新密码登录）、
   全库搜索（devserver 按 fileId 精确匹配，纯数字关键词绕开输入法）、
   收藏 → 我的收藏可见 → 取消收藏（列表随之变空）、图片阅读（devserver 现画 PNG 种子 107）、
   TXT 阅读（105，命中本地缓存文件直接读、不发请求——顺带验证「再次打开走本地文件」）、
   401 会话失效回登录页（devserver 重启清掉 session 后 getInfo 401，客户端回登录页并刷新验证码）。
   「我的」页的收藏计数仍显示 0 是 devserver stats 未接收藏数据，非客户端问题。
1. **网格视图点缩略图不跳页**：✅ 已修（2026-11-29，`662389e`）——点缩略图切回连续视图并用
   `requestScrollToItem` 定位到该页（不要求列表已挂载，正适合先切模式的时序）；
   `PdfGrid` 的 `listState` 与 `ContinuousPages` 的 `fileId` 两个无用参数已删，3 条告警清零。
2. **键盘动作收尾**：`MetroTextField` 已透传 `keyboardOptions`（Kanesumi `3e22c7b`），auth 各表单与
   服务器 / 镜像地址框已补 keyboardType / imeAction（密码框 `KeyboardType.Password`，末字段 `Done`）；
   `keyboardActions`（回车直接提交）仍未接，无真实用例驱动，有需要再走「升级 Kanesumi」流程。
3. **下载落盘在应用私有目录**：前台服务与通知栏进度已接（2026-11-29，`data/DownloadService`：
   dataSync、观察驱动自停、完成通知、400ms 节流）；`POST_NOTIFICATIONS` 在用户主动发起下载时问一次
   （拒绝不影响下载，前台服务照跑）。未做：SAF / MediaStore 落盘到公共目录——
   「我的下载」只看得到应用私有文件，卸载即失。
4. **数据层文案写死**：✅ 已收口（2026-11-29）——`DownloadManager` 失败原因改报 `Failure` 稳定代码
   （页面用 `ui/component` 的 `downloadFailureText` 翻译）、`SessionRepository` 合成错误改负数 code
   （`ClientErrors`，登录页按码翻译）、`AppViewModel` 的 toast 改 `AppToast` 事件码（`ToastHost` 翻译）。
   页面层仍有零散写死（`ApiErrorText` 兜底、`AuthViewModel` 诊断行、`LibraryViewModel` /
   `DetailScreens` / `NoticeScreens` 等），扩语言时再一并收。
5. **测试**：`app/` 没有 instrumentation，界面回归靠手工；`core` 的夹具是唯一的自动化真值。

**MVP 之后**：

6. **上传**：SAF 多选 / 文件夹、multipart 流式、转档排队提示、我的上传的编辑与删除。
7. **EPUB**：A3 选型前只做外链；选型后阅读器与 Windows 共用同一套前端资产。
8. **宽屏**：≥ 600dp 的 `MetroSidebar` 与 `ResponsiveContent` 居中限宽。
9. **通知**：铃铛未读只在应用内。`POST_NOTIFICATIONS` 运行时请求已接（2026-11-29，
   `ui/component` 的 `rememberNotificationPermissionAsk`：用户主动发起下载时问一次，
   拒绝不影响下载）；系统通知目前只有下载进度与完成。
10. **观感**：详情页封面位仍是占位块，资料库树行与各页空态还可以再收，图标族尚未统一；
    按钮目前全部按 Kanesumi 旧默认补了 `Accent`，要不要按新规范分 Standard / Accent 两层，是一次设计决定。
11. **动态色映射可读性**（负责人 11-28 真机反馈）：「跟随系统」的逐槽映射
    「基本是把 M3 改成直角」，没抓住 Metro 可读性强的核心——m3 中间调直接进正文层级，
    观感发闷。整改方向与证据链在 Kanesumi-sec-a
    `docs/research/2026-11-28-material-you-mapping.md`「负责人反馈」节；映射定稿前，
    追求可读性的用户可在设置里选 5 色预设。
    库层已按「Kanesumi 明度 + 壁纸色相」重做（Kanesumi `b39a923`、`c89259e`，随 1.0 锁定提交带入），
    待真机复核观感。
12. **字号过小**（负责人 11-28 反馈：「有些字小的可怜」）：部分页面的 caption / label 级
    文字在真机上小到影响阅读。库层已整改：Kanesumi `12432d7` 字号阶梯收敛为一套语义命名并整体放大
    （正文 16sp、下限 13sp），PezMax 已迁到新命名（`titleMedium` → `bodyStrong`），
    各级字号随主题自动放大；剩余观感问题待真机复核后按页收。

**Kanesumi 依赖备忘**：`MetroTextField` 整块可聚焦的修复在 Kanesumi `b8e51a5`，锁定提交不能早于它，否则「点不进输入框」复现。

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
