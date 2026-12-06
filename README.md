# Trae Auto Continue

在使用 Trae AI 进行 Vibe Coding 时，当对话框出现 **Continue / 继续** 按钮，自动帮你点击。

本仓库包含两个独立项目：

- [`vscode-trae-auto-continue/`](./vscode-trae-auto-continue/)：VSCode / Trae IDE（VSCode 扩展生态）插件
- [`jetbrains-trae-auto-continue/`](./jetbrains-trae-auto-continue/)：JetBrains 家族 IDE 插件（IntelliJ IDEA、PyCharm、WebStorm、GoLand 等）

## 背景

Trae AI 在长对话或分步生成时经常会暂停并显示 Continue 按钮，需要手动点击才能继续。本项目的目标是把这个重复动作自动化。

## 实现策略

### VSCode 侧
VSCode 扩展 API **无法直接访问其他扩展 WebView 内部 DOM**，因此采用组合方案：
- **命令轮询（best-effort）**：周期性尝试执行可配置的候选命令（如 Trae/Chat/Continue 相关命令）。
- **命令发现**：提供命令查看/筛选，方便用户把实际的 Continue 命令 ID 配置进来。
- **DevTools 兜底脚本**：提供可在开发者工具 Console 运行的脚本，通过 DOM 检测并点击 Continue 按钮（适用于 Trae IDE / VSCode 桌面端）。

### JetBrains 侧
JetBrains 插件可在 IDE 进程内扫描 Swing UI 组件树，因此采用：
- 定时扫描窗口中的按钮/可点击组件
- 匹配文本（默认 `Continue` / `继续`，可配置）
- 命中后自动点击，并带冷却时间避免重复触发
- 提供设置页与开关 Action

## 快速开始

### VSCode
```bash
cd vscode-trae-auto-continue
npm install
npm run compile
```
然后在 VSCode 中按 `F5` 启动 Extension Development Host 进行调试，或自行打包安装。

详见：[vscode-trae-auto-continue/README.md](./vscode-trae-auto-continue/README.md)

### JetBrains
```bash
cd jetbrains-trae-auto-continue
./gradlew buildPlugin
```
生成的插件包位于 `build/distributions/`，在 IDE 中通过 “Install Plugin from Disk...” 安装。

详见：[jetbrains-trae-auto-continue/README.md](./jetbrains-trae-auto-continue/README.md)

## 已知限制

- Trae 的 UI 结构/命令 ID 可能随版本变化；需要通过配置调整匹配规则。
- 自动点击存在误点风险：请使用开关、冷却时间和精确的按钮文本配置。
- VSCode WebView DOM 无法被其他扩展直接操作，命令轮询模式依赖 Trae 暴露可调用命令；必要时使用 DevTools 兜底脚本。

## 开发清单

见 [checklist.txt](./checklist.txt)。
