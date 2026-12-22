# 更新日志 / Changelog

## 1.0.6 — 2026-12-22

- 媒体目录选择器改为层级树：按目录层级展示，未包含媒体文件的中间层级也会显示并可勾选；勾选父目录即覆盖其子目录（三态显示），同路径归并到同一节点。
- 全局表述由「相册」改为「媒体目录」：模块管理所有媒体类型（图片、视频、音频、文档等），不再局限于相册。

Media folder picker is now a hierarchical tree with selectable intermediate levels; selecting a parent covers descendants. Wording updated from albums to media folders across all locales.

## 1.0.5 — 2026-12-22

- 多模板规则改为「后者覆盖前者」的字段级叠加：同一应用匹配的模板按保存顺序依次覆盖媒体类型、路径/相册范围；未设置的字段沿用前一个模板。显式选择「不限制」会写入清除标记（`permitted_media_types: []`、`album_mode: "none"`），可撤销前面的限制。
- 模板管理页新增上移/下移按钮，可调整覆盖顺序；模板列表按保存顺序展示，不再按名称排序。
- 注意：顺序只影响同一应用上的规则叠加，不改变操作类型（查询/插入）的匹配。

Multiple templates for one app now cascade field by field in stored order (later overrides earlier); explicit "Unrestricted" clears earlier restrictions. Templates can be reordered in the template management screen.

## 1.0.4 — 2026-12-22

- 相册自动获取补全：遍历所有可用外部存储卷（含 SD 卡），取消 4000 行扫描上限（提高到 20 万行，相册数量上限仍为 200），并在 Debug 日志中打印实际枚举出的路径，便于核对遗漏。
- 注意：Android 多用户/工作资料（如 `/storage/emulated/999/`）的媒体库不在当前用户的 MediaStore 卷内，仍需在相册选择器中手动添加该路径。

Improves album enumeration across all external volumes with a much higher scan cap and logs discovered paths for diagnosis. Media belonging to other Android users/profiles must still be added manually.

## 1.0.3 — 2026-12-22

- 修复相册自动获取失败：注入端在 Binder 调用中查询 MediaProvider 时调用身份仍是管理 App UID，触发 `SecurityException`；查询前改为 `Binder.clearCallingIdentity()` / `restoreCallingIdentity()`。
- 合并「过滤路径」与「相册可见范围」为单一路径作用域：不限制 / 黑名单 / 白名单，自动发现相册并支持手动添加绝对路径。旧规则的 `filter_path` 自动按黑名单读入并在保存时迁移到 `album_paths`，后端向后兼容。
- 移除独立的过滤路径编辑器与目录选择器，避免两套入口造成重复和混淆。

Fixes album enumeration (`SecurityException` from calling identity) and merges the old Filter path editor into the single album/path visibility scope (blacklist/whitelist), with backward-compatible migration of `filter_path`.

## 1.0.2 — 2026-12-22

- 修复现代 Xposed 框架下部分 ROM（已确认小米 HyperOS / Android 16）的 MediaProvider 初始化时机问题：`ContentProvider.attachInfo` Hook 从 `onPackageReady` 提前到 `onModuleLoaded` 安装，并增加基于宿主 Application 的延迟兜底初始化。此前模块已加载但媒体服务 Hook 未安装，表现为「已激活，待重启作用域」。
- 增加关键诊断日志（进程名、Hook 安装、Provider attach、兜底初始化），Debug 构建同时把 INFO 及以上日志镜像到 `/sdcard/Android/data/<包名>/files/mpm-debug.log`，便于直接导出排查。
- CI 触发方式改为「代码推送一条构建 run + 手动运行一条构建发布 run」，不再因同时推分支和标签产生两条 run。

Fixes MediaProvider hook initialization on ROMs where `attachInfo` runs before `onPackageReady` (confirmed on Xiaomi HyperOS / Android 16): the hook is now installed in `onModuleLoaded` with a delayed fallback, plus diagnostic logs and an optional external debug log file.

## 1.0.1 — 2026-12-22

本 fork 的首个正式版，基于现代 libxposed API 102 的 `1.1.0-dev` 代码，版本号定为 `1.0.1` 并新增以下能力：

- **模板应用范围**：模板编辑器支持多选应用与「全选所有应用」批量操作；新增「应用到所有应用」开关，勾选后对当前及后续新安装的所有应用自动生效，修复编辑模板时应用绑定被旧值覆盖的问题。
- **相册可见范围**：自动从 MediaProvider 读取设备已有相册目录供勾选，支持手动补充相册路径；支持黑名单（勾选相册不可见）与白名单（仅勾选相册可见），在查询 SQL、插入拦截与诊断采样中统一生效。白名单在缺少 `_data` 列的媒体表上采用保守拦截。
- **CI 与发布**：GitHub Actions 同时构建 Debug 与 Release APK（Debug 保留完整调试日志），校验现代 Xposed 打包并发布到 GitHub Release `v1.0.1`。未配置签名 Secrets 时，Release APK 使用标准 Android debug 密钥签名以保证可直接安装；配置签名 Secrets 后自动改用正式签名。
- 向下兼容既有规则 JSON：新增字段缺省时保持原行为；`apply_to_all_apps` 缺省为 false，`album_mode` 缺省为 null。

First formal release of this fork, based on the modern libxposed API 102 development branch:

- Template app scope: batch Select all in the app picker and an Apply-to-all-apps switch that automatically covers newly installed apps; fixed app assignments being overwritten on edit.
- Album visibility: automatic discovery of existing media albums from MediaProvider, manual album path entry, and blacklist/whitelist modes enforced consistently in SQL query filtering, insert interception, and diagnostic sampling.
- CI & release: GitHub Actions builds both Debug (full debug logging) and Release APKs, verifies modern Xposed packaging, and publishes them to GitHub Release `v1.0.1`. Without signing secrets the Release APK is signed with the standard Android debug key so it remains installable.

## 1.1.0-dev — 未发布 / Unreleased

- 迁移到现代 libxposed API 102.0.0，最低与目标 Xposed API 均为 102；需要支持 API 102 的框架。
- 使用现代模块入口与静态作用域，移除旧 API 依赖、自身 Hook 和持久化激活标记。
- 通过框架服务连接检测激活状态，核对媒体服务中的 API 与模块版本；升级后需重启作用域进程，不启用热重载。
- 查询、插入、删除记录及下载目录 Hook 改用拦截链；保留原有规则、业务 Binder 和数据库，过滤失败时用原参数重试原方法，取消与原方法异常继续向调用方传递。
- 编译 SDK 升至 37，AGP 升至 9.1.1，Gradle 升至 9.5.1；目标 SDK 36、最低 Android 10 保持不变。
- 增加查询调用约定、反射兼容和激活状态测试，并验证 Debug / R8 Release 的实际 APK 内容。
- 使用记录升级至 v4 有界存储：保留 7 天、最多 5,000 条记录、数据库上限 64 MiB，支持按分钟查询聚合与有界诊断采样、单向不可降级迁移、空闲静默休眠与安全 WAL checkpoint。
- 新增按包名查询频率熔断器：对受控应用采用故障安全策略（仅限流诊断记录而不中断 SQL 查询过滤），Release 构建常驻告警日志并采用单调时钟计时。
- 安全性与可靠性加固：支持 Direct Boot 安全加载配置，修复 SQL 注释及 `targetSdk < Q` 的 `GROUP BY` 过滤绕过，修复多用户环境下 `ManagerService` 初始化问题，并移除危险的 ProGuard `Intrinsics` 裁剪规则。
- 客户端修复与体验优化：修复使用记录中已卸载应用导致的 NPE 与 ViewModel 生命周期问题、日期选择器本地时区偏差、Binder `linkToDeath` 断连恢复、Manifest `ACTION_VIEW` 与冗余权限清理、规则备份/恢复完整性校验、关于页语言匹配与离线缓存、异步缓存应用图标、模板编辑器孤立已卸载应用清理与应用选择器、繁体中文（zh-TW）本地化补全，以及清理无用依赖并加固 CI/R8 发布流程。

Modern libxposed API 102 migration for the development branch. Requires an API 102 framework; restart the scoped processes after updating. Rules, the module's Binder interface, and its database are retained. The app no longer hooks itself or persists an activation flag. Compile SDK 37, AGP 9.1.1, and Gradle 9.5.1 are required; target SDK remains 36 and minimum Android remains 10.

- **v4 bounded usage record storage**: 7-day retention, 5,000-row and 64 MiB caps, per-minute query aggregation and bounded diagnostic sampling, one-way non-downgradable migration, idle quiescence, and safe WAL checkpointing.
- **Per-package query rate circuit breaker**: fail-safe for regulated apps (throttles diagnostics while preserving SQL query filtering), always-on Release warnings, and monotonic clock timing.
- **Security & reliability hardening**: Direct Boot safe preference loading, SQL comment and `targetSdk < Q` `GROUP BY` bypass fixes, multi-user safe `ManagerService` initialization, and preservation of Kotlin `Intrinsics` checks under R8/ProGuard.
- **Client fixes & UX improvements**: uninstalled-app NPE and ViewModel lifecycle fixes in usage records, local timezone date picker fix, Binder `linkToDeath` recovery, Manifest `ACTION_VIEW` and redundant permission cleanup, backup/restore integrity checks, About screen locale and offline cache fix, async cached app icons, orphan uninstalled app cleanup and app picker in template editor, zh-TW localization completeness, unused dependency pruning, and CI/R8 hardening.

## 1.0.0 — 2026-10-03

这是 **Mzdyl/Media-Provider-Manager 分支的首个正式版**。本次汇总相对上游的功能调整和稳定性修复，不仅包含上一版 `625` 之后的改动。

对比基线为 [MaterialCleaner/Media-Provider-Manager 的 main 分支提交 `76254c0`](https://github.com/MaterialCleaner/Media-Provider-Manager/commit/76254c04c2643fedc2f65e3a3736fea8a297dbe5)（2024-05-15），也是本次发布准备时上游 main 的最新提交。上游最后一个公开 Release 为 `beta11`。感谢上游作者与贡献者，本分支继续遵循 Apache-2.0 协议。

### 界面与规则管理

- 将管理界面迁移到 Jetpack Compose，重新设计应用列表、应用详情、模板、设置和使用记录页面，延续 Material 3 风格并支持动态配色、深色模式。
- 改进应用搜索、系统应用筛选、规则数量展示及模板绑定操作。
- 模板编辑改为显式保存；退出前提示未保存的更改，保存失败时保留草稿，旋转屏幕后保留编辑状态。
- 修复新建、重命名和重复名称处理，编辑模板时保留已有应用绑定。
- 支持目录选择和手动编辑路径，将隐藏空格、格式控制字符显示为 `[U+XXXX]`，方便排查“路径看起来正确但规则不生效”的情况。
- 新增规则的剪贴板备份与恢复。
- 使用新的“媒体卡片 + 盾牌”图标，支持自适应桌面图标和 Android 单色主题图标。

### 媒体过滤与系统兼容性

- 更新 Android 16 的 MediaProvider 适配，兼容多种内部方法签名；最低系统版本仍为 Android 10（API 29），编译和目标 SDK 更新为 36。
- 在系统查询分页前应用过滤条件，修复过滤后分页出现空洞、后续媒体无法正常加载的问题，并保留调用方的查询列和排序等参数。
- 根据 files、images、video、audio 等不同媒体表选择过滤方式，避免向不支持的表注入无效字段；跳过不适用的聚合查询。
- 修复路径边界、尾部分隔符以及 SQL 通配符转义，避免将相似名称的其他目录一并过滤。
- 修复并发请求共享模板匹配状态的问题，并为规则缓存设置容量上限。
- 无法识别的系统接口、无法应用的查询过滤和损坏规则会记录日志并放行原操作，避免影响系统媒体服务。

### 稳定性与使用记录

- 修复未激活模块、服务尚未就绪或 Binder 断连时的界面异常，区分“未激活”“需要重启作用域”和“已激活”状态。
- 将 Binder 和数据库工作移出界面主线程，使用后台批量写入、有限长度队列和通知合并，减少阻塞与重复刷新。
- 为使用记录数据库增加索引和迁移，自动清理超过 90 天的记录，支持手动清空。
- 对管理接口进行调用方 UID 校验；规则文件使用原子写入并在写入前校验内容。
- 修复 R8 优化后的数据库实现和反射依赖保留问题，避免只在 Release 构建中出现的初始化异常。
- 增加规则匹配、查询条件、路径边界、数据转换和模板编辑测试，CI 执行单元测试、Android Lint 和 APK 构建。

### 与上游不同的行为

- 本分支专注规则管理与访问记录，移除了上游内置的媒体浏览器、图片查看器、视频播放器及 Playground。
- 单个模板的允许媒体类型“不选”或“全选”表示不增加类型限制；目录过滤仍然有效。多个绑定模板的有限类型列表按**并集**合并，例如一个允许图片、另一个允许视频，则允许图片和视频；不限制类型的模板不会取消其他模板的类型限制。任一模板命中的过滤目录仍会被过滤。升级后请核对原有多模板规则。
- 媒体类型无法可靠判断的查询会放行类型检查；downloads 查询保留目录过滤，不强行按媒体类型过滤。聚合查询及不支持的系统实现可能不应用过滤。

### 安装与升级

1. 安装附件 `Media-Provider-Manager-1.0.0.apk`。同包名、同签名的本分支版本可以覆盖升级；上游或其他来源的安装包可能因签名不同而无法直接覆盖。
2. 在 LSPosed 中启用模块，按推荐勾选媒体存储、下载管理器及模块自身作用域，然后重启相关作用域或设备。
3. 检查模块状态、模板绑定、目录路径和媒体类型设置。建议升级前备份规则；本分支可从设置页复制规则备份，请将其保存到持久位置。

主要兼容目标为 Android 10–16；已有 Samsung Android 16 的媒体查询与模板编辑实机回归记录，不代表所有系统版本和厂商 ROM 均已逐一验证。模块过滤的是 MediaStore 访问，不会清除相册的历史缓存、缩略图或云端副本，也不提供文件系统访问隔离。

[相对上游的完整差异](https://github.com/Mzdyl/Media-Provider-Manager/compare/76254c04c2643fedc2f65e3a3736fea8a297dbe5...v1.0.0) · [相对本分支上一版的差异](https://github.com/Mzdyl/Media-Provider-Manager/compare/625...v1.0.0)

### English summary

The first stable release of the **Mzdyl fork**, compared with upstream MaterialCleaner `main` at `76254c0` (2024-05-15), rather than only the previous fork release.

- Rebuilt management screens with Jetpack Compose, explicit template saving, recoverable drafts, invisible path-character hints, clipboard rule backup/restore, and adaptive/themed app icons.
- Improved Android 16 MediaProvider compatibility, moved filtering before pagination, preserved caller query behavior, and handled different media tables and path boundaries correctly.
- Improved Binder recovery, background record writes, bounded queues/caches, database migration/indexes, 90-day record retention, atomic rule writes, caller checks, and R8 release initialization.
- Removed the upstream media browser, image viewer, video player, and playground to focus on rule management and usage records.
- **Rule behavior change:** empty/all media-type selections add no type restriction; finite allowlists from multiple templates are combined as a union. Unrestricted templates do not override restricted ones. Matching directory exclusions still apply. Review existing multi-template rules after upgrading.
- Requires Android 10 or newer and an enabled Xposed/LSPosed environment. Android 10–16 is the compatibility target; device regression evidence currently covers Samsung Android 16, not every Android version or ROM. Unsupported operations fail open. Existing app caches, cloud copies, and direct filesystem access are outside the filtering scope.
- Install the attached release APK, enable the suggested scopes, and restart them or reboot. In-place upgrades require the same package name and signing certificate. Back up rules before upgrading.
