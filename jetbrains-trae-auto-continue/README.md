# Trae Auto Continue (JetBrains Plugin)

当 Trae AI 对话中出现 **Continue / 继续** 按钮时，自动帮你点击。

适用于 JetBrains 家族 IDE（IntelliJ IDEA、PyCharm、WebStorm、GoLand、PhpStorm、Rider 等）。

## 功能

- 自动扫描 IDE Swing UI 组件树，发现 Continue 按钮后自动点击
- 支持配置：
  - 启用/禁用
  - 轮询间隔（ms）
  - 点击冷却时间（ms）
  - 按钮文本（默认：`Continue, 继续, Resume, 继续生成, 继续执行`）
  - 精确匹配（默认开启）：忽略图标前缀与快捷键提示后，要求文本完全一致，避免误点 `Discontinued`、`Continue with ...` 等
  - 可选上下文过滤（仅在看起来像 Trae/AI Chat 的 UI 上下文中点击）
  - 调试日志
- 支持 JCEF 内嵌 WebView：通过反射注入 DOM 点击脚本（兼容多种 `executeJavaScript` 重载）
- Tools 菜单提供快速开关：`Trae Auto Continue: Enable/Disable`
- 中英文支持：按系统/IDE 语言自动探测（中文/英文）切换插件文案；按钮匹配默认同时覆盖 `Continue/继续`

## 原理

插件在 IDE 进程内定时扫描 `Window.getWindows()` 的 Swing 组件树，匹配文本为 Continue/继续（可配置）的可点击组件（如 `JButton`、`ActionLink` 等），然后触发点击。

这是一种通用的 UI 自动化方式，不依赖 Trae 插件的内部 API，因此对不同版本的兼容性更好，但也意味着需要按实际 UI 文本/结构微调配置。

## 构建

### 环境要求
- JDK 17+
- Gradle 8.x（或自行生成 Gradle Wrapper）

### 构建插件包

如果你本机有 Gradle：
```bash
cd jetbrains-trae-auto-continue
gradle buildPlugin
```

如果你想使用 Wrapper（推荐）：
```bash
gradle wrapper
./gradlew buildPlugin
```

构建产物：
```
build/distributions/trae-auto-continue-0.1.3.zip
```

## 安装

1. 打开 JetBrains IDE
2. `Settings/Preferences -> Plugins -> ⚙️ -> Install Plugin from Disk...`
3. 选择 `build/distributions/trae-auto-continue-0.1.3.zip`
4. 重启 IDE

## 使用

1. 安装后默认启用（可在 Settings 中修改）
2. 打开 `Settings/Preferences -> Tools -> Trae Auto Continue`
3. 根据需要调整按钮文本和轮询间隔
4. 使用 Trae AI 聊天时，出现 Continue 按钮会自动点击

也可以通过菜单切换：
- `Tools -> Trae Auto Continue: Enable/Disable`

## 配置建议

- 如果出现误点：保持 “精确匹配” 开启，并开启 “Only click when UI context looks like Trae/AI chat...” 或缩小按钮文本列表
- 如果没点到：确认按钮文本（比如是 `Continue` 还是 `继续生成`）；必要时关闭 “精确匹配” 以允许包含匹配
- 轮询间隔建议 1000ms~2000ms；太小会增加无意义扫描

## 已知限制

- 依赖 UI 文本匹配：Trae UI 文案/结构变更后可能需要更新配置
- 理论上可能误点同名按钮（默认配置已尽量保守，但仍建议观察）
- 某些自定义渲染组件可能不是标准 Swing 按钮，需要根据实际类名/文本适配

## 开发调试

在 IDE 中运行插件（需要 IntelliJ Platform Gradle Plugin 支持）：
```bash
gradle runIde
```

这会启动一个沙箱 IDE 用于调试插件。