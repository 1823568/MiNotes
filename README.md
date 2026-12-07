# MiNotes · 小米便签（课程实践分支）

基于小米开源的 MiCode Notes（`net.micode.notes`，Apache-2.0）完成的《软件工程》课程实践仓库：
在保持原有行为不变的前提下，对同步子系统做了逐方法标注，并完成 4 项维护，同时补齐了构建说明与文档。

## 分支说明

| 分支 | 内容 |
| --- | --- |
| `main` | 维护前的基线，与上游一致 |
| `feature/annotated` | 对 `gtask.data`、`gtask.remote`、`model` 三个包共 12 个类添加方法级标注 |
| `feature/maintenance` | 成果分支：标注 + 4 项维护 + 文档 |

## 维护内容

1. **回收站**：主页菜单新增入口，删除统一改为「移入回收站」，并支持一键清空与二次确认。
2. **AI 摘要重构**：把讯飞星火 Lite 的 WebSocket 协议从 `NoteEditActivity` 抽到 `net.micode.notes.ai.AiSummaryClient`，界面类净减少 137 行。
3. **凭证外置**：`SPARK_APP_ID` / `SPARK_API_KEY` / `SPARK_API_SECRET` 从源码常量迁移到 `local.properties`，经 `BuildConfig` 注入，源码中不再出现明文密钥。
4. **工程清理**：删除未在 `AndroidManifest` 中注册的 `MainActivity`；允许工程放在含中文的路径下构建。

## 构建

- Android Studio + AGP 8.13.0 + Gradle 8.13，JDK 17
- `compileSdk 34`，`minSdk 24`，`targetSdk 34`

在根目录创建 `local.properties`（该文件已在 `.gitignore` 中，**不要提交**）：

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

> 工程路径含中文时，`gradle.properties` 中的 `android.overridePathCheck=true` 已关闭 AGP 的路径检查；
> 仍建议把工程放在纯英文路径下，避免 Gradle 临时目录出现乱码。

## 目录结构

```
app/src/main/java/net/micode/notes/
  ai/          新增：星火 Lite 摘要客户端
  data/        ContentProvider 与 SQLite 存储
  gtask/       Google Tasks 同步协议（已标注）
  model/       WorkingNote / Note 领域模型（已标注）
  ui/          列表、编辑、设置等界面
  widget/      2×2 / 4×4 桌面小组件
  tool/        备份、时间格式化等工具
doc/           课程报告与博客草稿
```

## 文档

- `doc/开源软件泛读、标注和维护报告-小米便签.docx`：泛读、标注、维护与总结
- `doc/blog/`：四篇实践博客草稿（泛读 / 标注 / 分析 / 维护）

## 许可

沿用上游 Apache-2.0 许可证，见 `LICENSE`。
