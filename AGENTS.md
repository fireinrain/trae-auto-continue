# AGENTS.md

本仓库用于开发 “Trae Auto Continue” 自动化工具（VSCode 扩展 + JetBrains 插件）。

## 开发约定

- **目标明确**：当 Trae AI 对话中出现 Continue/继续 按钮时自动点击，减少手动干预。
- **安全优先**：自动点击必须可开关、可配置、可回退；避免误触发时无法停止。
- **可维护性**：匹配规则（按钮文本/命令 ID/选择器）集中在配置或常量中，方便随 Trae 版本调整。
- **最小侵入**：不修改 Trae 本体；仅通过扩展/插件 API 或 UI 扫描实现。
- **文档同步**：功能变更时同步更新 `checklist.txt` 与各项目 `README.md`。

## 项目结构

- `vscode-trae-auto-continue/`：VSCode 扩展（TypeScript）
- `jetbrains-trae-auto-continue/`：JetBrains 插件（Kotlin + Gradle）
- `checklist.txt`：实施清单与进度
- `README.md`：总览说明

## 验证建议

- VSCode：`npm install && npm run compile`
- JetBrains：`./gradlew buildPlugin`（或在 IDE 中运行 Gradle 任务）
- 手工验证：在 Trae AI 对话触发 Continue 按钮时观察是否自动点击；验证开关/配置生效。

## 变更原则

- 优先修复误点/漏点问题，再扩展功能。
- 新增匹配规则时保持向后兼容并加注释说明适用场景。
- 不引入不必要的依赖。
