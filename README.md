# MiNotes · 小米便签（课程实践分支）

基于小米开源的 MiCode Notes（`net.micode.notes`，Apache-2.0）完成的《软件工程》课程实践仓库：
在保持原有行为不变的前提下，对同步子系统做了逐方法标注，完成两批共 8 项维护，并补齐了构建说明、报告与更新日志。

## 分支说明

| 分支 | 内容 |
| --- | --- |
| `main` | 维护前的基线，与上游一致 |
| `feature/annotated` | 对 `gtask.data`、`gtask.remote`、`model` 三个包共 12 个类添加方法级标注 |
| `feature/maintenance` | 成果分支：标注 + 两批维护 + 文档 |

## 维护内容

### 第一批（2026-11-21，1823568）

1. **回收站**：主页菜单新增入口，删除统一改为「移入回收站」，并支持一键清空与二次确认；编辑页删除也统一走回收站。
2. **AI 摘要重构**：把讯飞星火 Lite 的 WebSocket 协议从 `NoteEditActivity` 抽到 `net.micode.notes.ai.AiSummaryClient`，界面类净减少 137 行。
3. **凭证外置**：`SPARK_APP_ID` / `SPARK_API_KEY` / `SPARK_API_SECRET` 从源码常量迁移到 `local.properties`，经 `BuildConfig` 注入，源码中不再出现明文密钥。
4. **工程清理**：删除未在 `AndroidManifest` 中注册的 `MainActivity`；允许工程放在含中文的路径下构建。

### 第二批（2026-12-07，lvq0619）

5. **异步任务改造**：`GTaskASyncTask` 由继承已废弃的 `AsyncTask` 改为「单线程 `ExecutorService` + 主线程 `Handler`」，补上 `NotificationChannel`（API 26+）与 `setSmallIcon`。
6. **提醒兼容**：`AlarmInitReceiver` 开机重建提醒的 `PendingIntent` 补 `FLAG_IMMUTABLE`，修复 Android 12+ 上失效的问题。
7. **播放器与魔法数字**：`NoteEditActivity` 新增 `releasePlayer()` 统一释放 `MediaPlayer`；`0xFFE0E0E0`、`setPadding(30,20,30,20)`、`500ms` 等抽到资源与常量。
8. **回收站保留期**：新增 `net.micode.notes.tool.TrashRetention`，按 `PARENT_ID` 与 `MODIFIED_DATE` 判定过期（不新增表列），回收站菜单提供不清理 / 7 天 / 30 天 / 90 天四档选项，默认 30 天。

每项改动的提交号见 [CHANGELOG.md](CHANGELOG.md)，逐条代码量与统计口径见 `doc/` 下的报告。

## 构建

完整步骤见 [docs/构建说明.md](docs/构建说明.md)，要点：

- Android Studio + AGP 8.13.0 + Gradle 8.13，JDK 17（Android Studio 自带 JBR 即可）
- `compileSdk 34`，`minSdk 24`，`targetSdk 34`
- 在根目录创建 `local.properties`（已在 `.gitignore` 中，**不要提交**）：

```properties
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk

# 讯飞星火 Lite 凭证，可在 https://console.xfyun.cn 申请；留空则 AI 摘要不可用
SPARK_APP_ID=
SPARK_API_KEY=
SPARK_API_SECRET=
```

构建 Debug 包：

```bash
./gradlew :app:assembleDebug
```

## 目录结构

```
app/src/main/java/net/micode/notes/
  ai/          新增：星火 Lite 摘要客户端
  data/        ContentProvider 与 SQLite 存储
  gtask/       Google Tasks 同步协议（已标注）
  model/       WorkingNote / Note 领域模型（已标注）
  tool/        公共工具（含新增的 TrashRetention）
  ui/          列表、编辑、提醒、设置等界面
  widget/      2×2 / 4×4 桌面小组件
docs/          构建说明
doc/           课程报告、插图、博客草稿
```

## 文档

- `doc/开源软件泛读、标注和维护报告-小米便签.docx`：泛读、标注、两批维护与总结
- `doc/开源软件质量分析报告-小米便签.docx`：人工走查与 SonarQube 分析，以及质量问题的修复闭环
- `doc/blog/`：四篇实践博客草稿（泛读 / 标注 / 分析 / 维护）
- `doc/img/`：两份报告中的全部插图（PNG/JPEG），可供博客配图复用

## 协作与提交

- 仓库：<https://github.com/1823568/MiNotes>
- 贡献者：1823568（标注、第一批维护、文档），lvq0619（第二批维护：异步任务、提醒兼容、播放器修复、回收站保留期）
- 提交历史：第一批 7 个提交（2026-11-21），第二批 4 个提交（2026-12-07），另有标注分支的 3 个提交与文档提交

## 许可

沿用上游 Apache-2.0 许可证，见 `LICENSE`。
