# 排期与里程碑

写于 2026-10-19，技术栈转向立项时。按「先验证风险、再定型契约、一端先行、其余跟进」排序。
立项决策已于 2026-10-19 全部拍板（`ARCHITECTURE.md` D0–D14）；开发环境现状见 `ENVIRONMENT.md`。

## 总览

| 阶段 | 内容 | 产出 | 依赖 |
|---|---|---|---|
| **M0 · 地基与验证** | 仓库重组、spec 骨架、三端风险验证 | 新目录结构；`spec/api` 首批文档；`spec/fixtures/update` 等首批夹具；三端 spike 报告 | ✅ 决策已定；仓库重组已完成 |
| **M1 · Windows MVP** | 能日常浏览、阅读、下载 | 第一班 CrateStack（Windows 1.1.0） | M0 的 W1–W5 通过 |
| **M2 · Windows 对齐官方端** | 补齐 Electron 端功能面 | Windows 1.2.x | M1 |
| **M3 · Linux MVP → 对齐** | 用定型后的 spec 实现 Linux | Linux 1.1.0 起 | M0 的 L1–L5 通过；Windows M1 定型的 spec |
| **M4 · Android MVP → 对齐** | 同上 | Android 1.1.0 起 | M0 的 A1–A3 通过 |

**为什么 Windows 先行**：用户多在 Windows；UWP 平台控件最多、实现最快，能最早把 spec 与 Core 的形状定下来；
Linux 与 Android 随后照 spec 实现，少走弯路。（D14 已定为 Windows 先行。）

## 负责人下一步行动（2026-12-17）

> 负责人记录，按优先级排序；是排期输入，不改变各端既有的验收范围。

1. **PezMax-Go 功能主推**：继续补齐、打磨现有推进中的功能，让 PezMax-Go 更完善、使用更舒适；
   寒假时由负责人亲自启动大功能推进。
2. **PezMax-Go 安全测试**：安排一轮 Artex 渗透测试，验证并保证网络安全；Artex 的使用需注意尺度，
   现阶段负责人先研究，暂不轻举妄动。
3. **后端笔记接口**：PezMax-Go 后端新增笔记接口；Scratchmark 开发完整后接入。
   Scratchmark 名称疑似已被注册，后续还需处理命名问题。
4. **Agent / Skill 接入**：PezMax-Go 内部考虑加入 Agent 接入能力，辅助同学复习；
   反过来也就是把 PezMax 的 skill 提供给各 harness 使用。

## M0 · 地基与验证

### 仓库重组 ✅（2026-10-19）

| 步骤 | 状态 |
|---|---|
| egui 1.x 留档到分支 `legacy/egui-1.x`（`b83247a`），主干移除 `src/`、`Cargo.toml`、`build.rs`、`wix/`、`build/`、macOS workflow | ✅ `5d3e7d4` |
| 移除 Java / Electron 时代的 `repowiki/` | ✅ `7788b86` |
| 设计文档与 `spec/` 入库 | ✅ |
| 建 `windows/`、`linux/`、`android/` 骨架，平台文档迁为各目录 `AGENTS.md`；品牌图标移入 `assets/`，desktop 文件移入 `linux/packaging/` | ✅ |
| 重写仓根 `README.md`、`AGENTS.md`、`CLAUDE.md` | ✅ |
| 推送到 `origin` | ⏳ 本地已提交，待负责人确认后推送 |

### 下一轮（新 session 从这里开始）

> 2026-11-07 收工时的状态：真后端已经接通（`http://82.156.245.102:9033`，基线 `061a888`，1603 份资料），
> 负责人已注册测试账号并登进去看过一轮；资料页从文件树改成了条件下拉；PDF 阅读器的两个致命 bug
> （流被关掉、页图叠在一起）修完并复验。下面第 1、2、3 条都还开着，但**现在有真库可以验了**。

1. **PDF 双视图的实机验证（W2）**：代码与夹具（`spec/fixtures/reading/`）已落地，剩拿真库里的扫描件试卷跑
   首屏 < 1 s、连续滚动无白屏、内存稳定。`windows/tools/pdfcheck` 可以先离线量页数与单页渲染耗时。
2. **EPUB 阅读器的实机验证（W3）**：代码与夹具（`spec/fixtures/epub/`）已落地——解压 → Core 解析 → WebView2 虚拟主机。
   要在真机确认虚拟主机映射、离线、CJK 排版、以及 .NET Native + WebView2 下不崩；这台机器上没有 WebView2 运行时的表现也要看一眼。
3. **上传的对账**：上传页已接（批量 / 文件夹 / 逐文件结果），剩下真机上传一轮（含 docx 转档排队、200MB 边界）；
   W1 的「应用挂起后继续下载」也在这一轮一并比较 `BackgroundDownloader`。
4. **批注（等后端）**：需求已提上游 `PezMax-Go#5`（表 `ptmj_annotation` + 四个端点，`payload` 不透明）。
   接口没上之前客户端先做本地链路：`LocalCache/annotations/{fileId}/{page}`，锚点用阅读器已稳定的
   `(fileId, pageIndex)`；接口就绪只换同步层，Scratchmark 与阅读器不动。
5. **发布工具 `windows/tools/release/`**：签名证书、`.appinstaller`、`.cer`、`manifest.json`。
   没有它连「装包冒烟」都做不了——.NET Native 的 IL 布局注册上去会在激活期崩溃（见 `windows/AGENTS.md`）。
6. **观感复核**：今天把导航阈值、字号、列表行高调过一轮，但负责人是 865 DIP 的窄窗口——
   资料页三栏在这个尺寸下仍然紧。下一步不是继续加字号，而是在窄窗口把详情栏收成「点行弹出」。
7. Linux / Android spike（L1–L5、A1–A3）。Android 的 A1 已过（2026-11-08，`android/` 能编出 APK），
   A2 / A3 仍未做；Linux 全部未开始。

### spec 首批

| 项 | 内容 | 状态 |
|---|---|---|
| `spec/api/endpoints.md` | 补齐 M1 范围端点的参数与响应形状（账户、资料、下载、收藏、通知、个人资料） | 🟡 读接口已补，写接口随实现 |
| `spec/api/envelope.md` | 信封、错误、401 | ✅ |
| `spec/fixtures/update/` | 自 Ncrust 规则移植，前缀换为 `pezmax-one-`，补 `.pkg.tar.zst` 多段扩展名、`amd64` 不算 `x86_64` 等用例 | ✅ 23 例 |
| `spec/fixtures/envelope/`、`pagination/`、`auth/` | M1 必需的协议与表单夹具 | ✅ 13 + 11 + 25 例 |
| `spec/fixtures/state-cache/`、`url/`、`download/`、`notification/`、`file-tree/`、`upload/`、`reading/`、`epub/` | 哈希缓存、URL 归一、续传状态机、通知可见性、树导航、上传校验与文本编码、阅读器几何、EPUB 包解析 | ✅ 17 / 21 / 26 / 29 / 15 / 38 / 48 / 13 例 |
| `spec/tools/` | 只读契约探针（登录用测试账号，不写数据），用来给夹具取 `source` | 待写；需要测试账号 |

### 风险验证（spike）

| # | 平台 | 验证项 | 详见 |
|---|---|---|---|
| W1–W5 | Windows | 后台下载续传、`Windows.Data.Pdf` 大文件、WebView2 EPUB、内网访问、Kanesumi.Xaml 引用 | `windows/AGENTS.md` |
| L1–L5 | Linux | GNOME / Plasma 窗口与 IME、pdfium 纹理、仓外引用 Kanesumi、portal、异步唤醒 | `linux/AGENTS.md` |
| A1–A3 | Android | composite build、`PdfRenderer`、EPUB 方案 | `android/AGENTS.md` |

任何一项不通过，回到对应平台文档重新评估方案，记录结论后再进入下一阶段。
spike 代码不进主干，结论写进平台文档（「规格是资产，跑规格的工程不是」——Kanesumi `PORT_ROADMAP.md`）。

## 功能面分档（上游 061a888 核对）

上游 `docs/pezmax-next-tasks.md` / `docs/pezmax-remaining-tasks.md` 写于后端重置之前，
**只当「意图清单」用**；凡涉及「现在到底有没有」的判断，以当时的 Go 代码为准。
逐条核对（文档说法 → 代码事实 → 结论，带 `文件:行号`）记在 `docs/research/upstream-backlog-061a888.md`——
那里是排期输入，不是契约；契约看 `spec/api/`。

M1 之外按三档排：

| 档 | 条目 | 说明 |
|---|---|---|
| **必须有** | 电子书只读版（列表 / 详情 / 预览 / 收藏 / 下载）、举报提交 + 我的举报时间线、排行（含 503 降级）、下载取消 + 串行队列 | 后端全就绪，缺的是客户端；后两项也是上游已知投诉的根源 |
| **应当有** | 启动可中断（并行 + 超时降级 + 骨架屏）、统一用户详情、书签完整能力（封面二步上传）、URL 兜底改写 | 前两项是架构件，越晚做返工越大 |
| **可以没有** | AI 助手 / 知识库、mobi / azw3 内嵌预览、多连接加速、电子书独立 QoS | 见 `ARCHITECTURE.md`「也不在范围内」 |

**顺带能捡的**（文档说没做、代码其实已经能用）：电子书全链路、年份区间 `yearFrom`/`yearTo`、
`/datum/knowledge/*`、封禁即时失效（401）、我的下载字段 `filePath` —— 不必再等后端。

**不要对外承诺的**（上游仍缺）：Redis 故障时排行 / 树 503 无降级；下载无服务端取消语义；
「TA 的公开文件列表」端点不存在；匿名用户投影里 `remark` / `status` 未收敛；举报审核**不封号**。

## M1 · Windows MVP

进度（2026-11-06）：

| 项 | 状态 |
|---|---|
| **Core 判定表**（账户 / URL / 续传 / 通知 / 树 / 缓存 / 更新 / 上传 / 阅读器） | ✅ 九份夹具各有实现，Core 测试 41 个用例全绿 |
| 账户：登录（验证码）、注册（三步）、找回密码（两步）、登出、会话失效处理 | ✅ 流程与界面已接通；待测试服务器手工回归 |
| 资料：文件树（哈希缓存）、列表、搜索、详情、PDF / 图片 / TXT 预览 | 🟡 树 / 列表 / 搜索 / 详情 / 三种预览已接；`TreeNavigator` 与 `FeedCache` 就位待接线；PDF 阅读器（网格 / 连续 + 页缓存）已接，W2 实机验证未做 |
| 收藏、个人中心、设置 | 🟡 页面已接；缓存清理未做 |
| 通知：弹窗、滚动提醒、本地已读 | ✅ 外壳已接（铃铛未读 / 滚动条 / 弹窗队列 / `notice_reads.json`），判定在 Core；待真机回归 |
| 下载：续传、串行队列、进度与取消、本地记录 +「我的下载」 | ✅ `.part` 续传 + 串行队列 + 浮层 + 目录授权（`FolderPicker` + `FutureAccessList`）+「我的下载」合并；W1 实机验证未做 |
| 上传：多选 / 文件夹、逐文件校验与结果、转档与 200MB 提示、我的上传（编辑 / 删除 / 预览） | ✅ 上传页两个页签已接，本地校验与 UTF-8 判定在 Core；待真机传一轮（含 docx 转档排队）与编辑后状态核对 |
| 更新检查：启动后异步查 + 设置里手动查 | ✅ 启动时按 24 小时节流查、顶部 InfoBar 提示；设置页可手动查、可配镜像前缀 |
| 发布：`windows/tools/release/` 与第一班 CrateStack | ⏳ 未开始；没有签名证书，装包与冒烟都还跑不了 |

范围：

- 账户：登录（验证码）、注册（三步）、找回密码（两步）、登出、会话失效处理。
- 资料：文件树（哈希缓存）、列表、搜索、详情、PDF / 图片 / TXT 预览。
- 下载：续传、串行队列、进度与取消、本地记录 + 「我的下载」。
- 收藏：资料收藏与「我的收藏」。
- 通知：弹窗、滚动提醒、本地已读。
- 个人中心：资料、头像、统计。
- 设置：外观、下载目录、缓存、服务器地址、关于 + 检查更新。
- 发布：`windows/tools/release/`（编译 + 签名 + `.appinstaller` + `.cer` + `manifest.json`），第一班 CrateStack。

验收：注册 → 登录 → 浏览 → 预览 → 下载（断网续传）→ 收藏 → 我的下载 / 收藏可见 → 登出 → 401 恢复，全链路在测试服务器上手工回归一遍；
Core 测试全绿，且全部读 `spec/`。

## M2 · Windows 对齐官方端

电子书（列表、学科、PDF / EPUB 在线阅读、下载、收藏、举报）、书签（CRUD、封面、收藏、举报、外链）、
上传（多文件 / 文件夹、元信息表单、待审提示）、举报与处理时间线、我的上传 / 举报、社区排行、密保三问三答与改密、
Markdown 预览、快捷键补全、开机启动、ARM64 包（D9）。

## M3 / M4

Linux 与 Android 各自按「MVP（同 Windows M1 范围）→ 对齐（同 Windows M2 范围）」两段推进；
开工时以当时的 `spec/` 为准，发现 spec 缺口先补 spec 再写实现。Linux 的 EPUB 原生阅读器不在 M3 范围内。

### Android 首版（2026-11-08）

在 Windows M1 收尾前先起了一版 Android，用来验证「spec 夹具换一端照样成立」：

| 项 | 状态 |
|---|---|
| 工程 | ✅ `android/` 独立 Gradle 根，composite build 引用 `../../Kanesumi-sec-a`（A1 过） |
| core | ✅ 十份夹具（信封 / 分页 / 账户校验 / URL / 缓存 / 续传 / 上传 / 更新 / 通知 / 树 / 阅读器）逐条实现，JVM 单测全绿 |
| 账户 | ✅ 登录（验证码）、注册三步、两步找回、登出、401 回登录层 |
| 资料 | ✅ 文件树（面包屑 + 条件下拉）、全库搜索、电子书 / 书签列表、详情、收藏 |
| 阅读 | ✅ PDF（`PdfRenderer`，连续 / 网格）、图片、TXT / Markdown；EPUB / MOBI / AZW3 交给系统阅读器（A3 未做） |
| 下载 | ✅ 串行队列、`.part` 续传、进度叠层、我的下载（服务端行 + 本地记录合并） |
| 我的 / 设置 / 通知 | ✅ 资料与统计、收藏 / 下载 / 上传入口、强调色（跟随系统 + 五色预设，见 D11）、深浅色、服务器地址、缓存清理、更新检查；通知弹窗 / 滚动 / 已读 |
| 未做 | 上传页、宽屏侧栏、EPUB 内嵌、前台服务下载、A2 大文件实机验证 |

排期含义：Android 已能当「spec 的第二读者」使用——夹具改动先在 `android/core` 上跑一遍，比等 Linux 起步更快暴露歧义。

### Android MVP（2026-11-28 负责人定）

Android 交给一个小团队快速出 MVP。**范围：试卷阅读循环 + 账号基座，社区暂缓**；链路与验收写在
`android/AGENTS.md`「MVP 范围」。这意味着 Android 不再等 Windows M1 收尾，与 M4 的「MVP → 对齐」两段式里的第一段对应，
但范围比 Windows M1 窄：上传、电子书 / 书签扩展、EPUB 内嵌、宽屏都在 MVP 之外。

开工前先搭了团队框架（同日）：按功能拆包、Kanesumi 锁定提交、CI 门禁、release 构建。

2026-11-29：升级 Kanesumi 1.0 定型提交（字号 / 动态色两条真机反馈的库层整改随之带入）、修网格跳页、
数据层文案改错误码、接入下载前台服务；四项经真机（Sony / Android 16 + devserver）主链路回归：
登录 → 找卷 → 下载阅读（含网格跳页）→ 我的下载 → 会话恢复 → 登出。同日下午把 MVP 链路剩余项
也在真机走完：注册三步、两步找回（密保重置密码）、全库搜索、收藏 → 我的收藏 → 取消、
图片与 TXT 阅读、401 失效回登录页——**MVP 验收链路全部通过**，见 `android/AGENTS.md` 已知缺口 #0。
为此给 devserver 补了资料收藏的内存实现、图片种子（107，现画 PNG）与 search 的 fileId 精确匹配
（后者专为纯数字关键词绕开真机输入法的组合区问题）。


## 等负责人提供

- 生产后端地址与测试服务器访问方式（测试服务器在内网 `10.*`，UWP 需 `privateNetworkClientServer`）。
- Windows 包身份 `Publisher`（首次发布前必须定，之后永不改变）。
- 只读测试账号（用于 spec 探针取证，不在上游产生垃圾数据）。
- 是否在上游 PezMax-Go 登记本项目为第三方客户端，以及契约变更的通知渠道（建议关注上游 `k_admin/internal/kadmin/docs/swagger.json` 的变更）。
- Linux 构建机：本机未装 WSL，见 `ENVIRONMENT.md`。

## 风险验证（spike）

| # | 平台 | 验证项 | 详见 |
|---|---|---|---|
| W1–W5 | Windows | 后台下载续传、`Windows.Data.Pdf` 大文件、WebView2 EPUB、内网访问、Kanesumi.Xaml 引用 | `windows/AGENTS.md` |
| L1–L5 | Linux | GNOME / Plasma 窗口与 IME、pdfium 纹理、仓外引用 Kanesumi、portal、异步唤醒 | `linux/AGENTS.md` |
| A1–A3 | Android | composite build、`PdfRenderer`、EPUB 方案 | `android/AGENTS.md` |

任何一项不通过，回到对应平台文档重新评估方案，记录结论后再进入下一阶段。
spike 代码不进主干，结论写进平台文档（「规格是资产，跑规格的工程不是」——Kanesumi `PORT_ROADMAP.md`）。

## 风险

| 风险 | 影响 | 应对 |
|---|---|---|
| 上游契约变动频繁（PezMax-Go 仍在第二阶段开发，见其 `docs/pezmax-next-tasks.md`） | 三端反复返工 | spec 锁定上游基线 commit；每次升级基线是独立的 `docs(spec)` 提交并跑全部夹具 |
| 存量文件 URL 指向内网 host（上游任务四未完成） | 预览 / 下载失败 | 客户端过渡改写规则进 `spec/fixtures/url`，写明撤除条件 |
| EPUB 渲染三端方案不一 | 体验差异、维护三套 | Windows / Android 尽量共用同一套 WebView 阅读器页面；Linux 先交给系统阅读器 |
| GNOME 无服务端装饰 | Linux 窗口无标题栏 | L1 验证；自绘标题栏 |
| Kanesumi.Xaml 抽仓涉及 Ncrust | 跨仓改动、节奏耦合 | D3 定案后单独排一轮，Ncrust 侧改引用作为独立提交 |
| edge 每 IP 1 个下载连接 | 并发下载被拒、用户以为失败 | 客户端默认串行队列；错误码明确映射为「排队中」而非失败 |
