# 更新日志

本文件记录 `feature/maintenance` 分支相对 `main` 基线的全部代码改动，与 git 提交一一对应。
统计口径与课程报告表 5 一致（受影响代码行数 = 插入 + 删除，含注释与空行）。

## 第二批维护（2026-12-07，lvq0619）

### 新增
- **回收站支持保留期与过期自动清理**（`5071fea`，254 行 / 5 个文件）
  - 新增 `net.micode.notes.tool.TrashRetention`（168 行），按 `note` 表已有的 `PARENT_ID` 与 `MODIFIED_DATE` 判定过期，不新增表列，老数据无需迁移；
  - 清理复用 `DataUtils.batchDeleteNotes`，删除仍走 `ContentProvider`，`data` 表级联与文件夹计数由触发器维护；
  - 回收站菜单新增「保留期」四档单选（不清理 / 7 天 / 30 天 / 90 天，默认 30 天），列表启动时后台执行一次，只在真正删除时提示。

### 修复
- **用 ExecutorService + Handler 替换废弃的 AsyncTask，并补通知渠道**（`c3524b9`，193 行 / 1 个文件）
  - 对外方法签名保持不变，`GTaskSyncService` 与 `GTaskManager` 无需改动；
  - 补 `NotificationChannel`（API 26+ 必需）、`setSmallIcon`，`PendingIntent` 统一带 `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`。
- **开机重建提醒时补 `PendingIntent.FLAG_IMMUTABLE`**（`cb0eae6`，5 行 / 1 个文件）
  - 修复 Android 12+ 重启后已设置的提醒全部失效的问题。
- **修复语音播放器泄漏，并把魔法数字/硬编码颜色抽成资源**（`a6452da`，61 行 / 3 个文件）
  - 新增 `releasePlayer()` 统一 `reset + release`，异常与 `onDestroy` 时也会释放；
  - `0xFFE0E0E0`、`setPadding(30,20,30,20)`、`500ms` 等迁移到 `colors.xml`、`dimens.xml` 与常量。

## 第一批维护（2026-11-21，1823568）

### 新增
- **回收站增加入口并统一删除为移入回收站**（`d249975`）
- **回收站支持一键清空，并加二次确认**（`4ed8dc2`，129 行）
- **编辑页删除也改为移入回收站**（`0e00159`）

### 重构
- **抽取 `AiSummaryClient`，剥离 `NoteEditActivity` 中的星火协议实现**（`27b7941`，570 行）
  - 鉴权、WebSocket 建连、JSON 组包与流式解析抽到 `net.micode.notes.ai.AiSummaryClient`，界面类只保留「取正文—显示进度—展示结果」。

### 修复 / 安全
- **星火凭证外置到 `local.properties`，经 `BuildConfig` 注入**（`264a800`，36 行）
  - 源码中不再出现明文密钥，`local.properties` 已在 `.gitignore` 中。
- **删除残留且未注册的 `MainActivity`**（`d394217`，24 行）

### 构建
- **允许工程放在含中文的路径下**（`14a23d3`）
  - `gradle.properties` 增加 `android.overridePathCheck=true`。

## 基线（`main`）

- `d7bddee chore(build): 适配本地构建环境（SDK 34 / Maven httpclient / Gradle 镜像）`：已在 `main` 基线中，属于维护前置环境准备。

## 文档与标注提交（不计入代码统计）

- 标注分支 `feature/annotated`：`cebead7`、`e1fd298`、`47b0307`（`gtask.data` / `gtask.remote` / `model` 共 12 个类、+374 行注释）
- 合并：`251df79`（标注并入 `feature/maintenance`）
- 文档：`395fae9`（课程报告）、`a041f34`～`00d7bd6`（博客四篇与发布说明）、`e3b9bc0`（README）
