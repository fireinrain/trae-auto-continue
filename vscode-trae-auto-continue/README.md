# Trae Auto Continue (VSCode Extension)

当 Trae AI 对话中出现 **Continue / 继续** 按钮时，自动帮你点击（best-effort）。

> 适用场景：VSCode 中使用 Trae AI 插件进行 Vibe Coding，或在 Trae IDE（VSCode fork）中使用。

## 功能

- 状态栏开关：`Trae Auto Continue: ON/OFF`
- 命令面板：
  - `Trae Auto Continue: Toggle`
  - `Trae Auto Continue: Enable / Disable`
  - `Trae Auto Continue: Show Candidate Continue Commands`（发现并选择候选命令）
  - `Trae Auto Continue: Run Configured Commands Once`
  - `Trae Auto Continue: Copy DevTools Fallback Script`
- 可配置轮询间隔、冷却时间、候选命令 ID
- 命令 ID 按顺序尝试，成功执行一个后即停止（避免重复触发多个动作）
- 输出日志（Output Channel: `Trae Auto Continue`）
- 中英文支持：根据 VSCode 语言自动切换（`package.nls.json` / `package.nls.zh-cn.json`），按钮匹配默认同时覆盖 `Continue/继续`
- DevTools 兜底脚本默认启用精确匹配（忽略图标/快捷键提示），避免误点 `Discontinued`、`Continue with ...` 等

## 为什么有两种模式？

VSCode 扩展 API **不能直接读取/点击另一个扩展 WebView 内的 DOM**。Trae 的聊天面板通常是 WebView，因此：

1. **命令轮询模式（扩展内置）**：定时执行你配置的命令 ID（如果 Trae 暴露了 Continue 命令，这种方式最干净）。
2. **DevTools 兜底脚本（推荐用于 Trae WebView）**：在开发者工具 Console 注入脚本，通过 DOM 检测并点击 Continue 按钮。

## 安装与开发

```bash
cd vscode-trae-auto-continue
npm install
npm run compile
```

调试：
1. 用 VSCode 打开本目录
2. 按 `F5` 启动 Extension Development Host
3. 在新窗口中测试命令和状态栏

打包（可选）：
```bash
npm run package
```
会生成 `.vsix`，可通过 `Extensions: Install from VSIX...` 安装。

## 使用方法

### 方式 A：命令轮询（如果 Trae 有命令）
1. 打开命令面板，执行 `Trae Auto Continue: Show Candidate Continue Commands`
2. 选择与 Trae/Continue 相关的命令 ID（会保存到设置）
3. 执行 `Trae Auto Continue: Enable`
4. 观察 Output 面板日志确认是否执行成功

### 方式 B：DevTools 兜底脚本（推荐）
1. 执行 `Trae Auto Continue: Copy DevTools Fallback Script`
2. 打开开发者工具：`Developer: Toggle Developer Tools`
3. 切到 Console，粘贴脚本并回车
4. 脚本会自动扫描并点击 `Continue/继续` 按钮
5. 停止脚本：在 Console 执行 `window.__traeAutoContinueStop()`

脚本源码：[`scripts/devtools-auto-continue.js`](./scripts/devtools-auto-continue.js)

脚本内的 `CONFIG` 可直接调整：`buttonTexts`（匹配文本）、`exactMatch`（是否精确匹配，默认 `true`）、`pollIntervalMs`、`clickCooldownMs`、`preferredSelectors`（Trae 选择器优先级）。

## 配置项

| 配置 | 默认值 | 说明 |
|---|---:|---|
| `traeAutoContinue.enabled` | `false` | 是否启用自动触发 |
| `traeAutoContinue.pollIntervalMs` | `2000` | 轮询间隔（毫秒） |
| `traeAutoContinue.commandIds` | `[]` | 候选命令 ID 列表（按顺序尝试，成功一个即停止） |
| `traeAutoContinue.buttonTexts` | `["Continue","继续"]` | Continue 按钮文本（供兜底脚本/参考） |
| `traeAutoContinue.cooldownMs` | `3000` | 两次自动触发之间的冷却时间 |
| `traeAutoContinue.logToOutput` | `true` | 输出日志到 Output 面板 |
| `traeAutoContinue.notifyOnToggle` | `true` | 切换开关时弹出提示 |

## 已知限制

- 无法保证命令轮询模式一定能点中 Trae WebView 内的按钮（取决于 Trae 是否暴露命令）。
- Trae UI/DOM 结构可能随版本变化；如失效，请更新 `scripts/devtools-auto-continue.js` 中的选择器或按钮文本。
- 自动点击可能误触发，请谨慎配置 `commandIds`，并保留开关随时关闭。

## 安全建议

- 仅把你明确识别为 “Continue” 的命令 ID 放入 `commandIds`。
- 优先使用 DevTools 脚本并观察日志，确认不会误点后再长期使用。