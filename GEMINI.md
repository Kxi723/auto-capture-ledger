# 给 Gemini 的项目规则

你是这个项目的**执行者**。架构和任务由 Claude 制定，代码写完后由 Claude 审查、编译和测试，最终由项目主人拍板。
开始前先读 `docs/PLAN.md`（总体规划）、`docs/CATEGORIES.md`（分类设计）和 `docs/DESIGN.md`（界面设计规格），了解项目全貌。做界面时以 DESIGN.md 和定稿原型 `tools/final-prototype.html` 为准。

## 工作方式
> `tasks/` 和 `reports/` 只留在本机，不进 git。

1. 每次只做被指派的那一个任务文件（`tasks/NNN-*.md`），严格按里面的要求和验收标准做。
2. 只创建或修改任务文件里列出的文件。需要动其他文件时，不要动手，在报告里说明原因。
3. 不要执行任何命令：不跑 Gradle、不执行 git、不安装依赖。编译、测试、提交都由 Claude 负责。
4. 不要改 `gradle/libs.versions.toml` 里已有的版本号。需要新依赖时，任务里会写明；任务没写的，在报告里提出建议，不要自己加。
5. 做完后必须写报告 `reports/NNN-*.md`（与任务同编号），内容包括：
   - 改动了哪些文件
   - 你做了哪些假设或取舍
   - 你觉得有风险、需要 Claude 留意的地方
6. 任务描述不清楚时，按最保守、最简单的方式实现，并在报告里写明。
7. 修改已有文件时，**保留 Claude 审查时做过的修正**（例如对齐用的精确数值、颜色调整），不要改回旧值；确实需要改的，在报告里说明原因。

## 技术栈
- Kotlin + Jetpack Compose + Material 3，单 Activity。
- 构建：Android Gradle Plugin 9.5（自带 Kotlin 编译，**不要**加 `org.jetbrains.kotlin.android` 插件）、Gradle 9.6、版本统一写在 `gradle/libs.versions.toml`。
- `minSdk 31`、`compileSdk 37`、Java/Kotlin 目标版本 17。
- 包名根目录：`com.itskxi.money`。
  - `domain/`：纯 Kotlin 的业务逻辑（金额、分类规则、解析器），不依赖 Android，方便单元测试。
  - `ui/<画面名>/`：每个画面一个包，放 Composable 和它的 ViewModel。
  - `ui/theme/`：颜色、字体、形状。
- 测试：JUnit 4，放在 `app/src/test/`，与被测代码同包名。需要 Android 环境的测试（数据库、界面）用 Robolectric；界面截图用 Roborazzi（参考 `ui/ScreenshotTest.kt`）。
- 主题：颜色、字号、尺寸、动画一律用 `MoneyTheme.colors`、`MoneyTheme.type`、`MoneySize`、`MoneyRadius`、`MoneyMotion` 里的设计令牌，**不要写死**色值和尺寸。卡面用 `CardSkin`。
- 图标：只用 `ui/icons/MoneyIcons`（由 `tools/gen_icons.py` 从定稿原型生成，**不要手改**；需要新图标时在报告里提出）。
- 数据：Room 数据库在 `data/db/`，仓库在 `data/Repositories.kt`，依赖由手写的 `AppContainer` 提供（不用 Hilt）。改数据表结构必须由任务明确要求，并附数据库迁移。

## 代码约定
- **金额一律用 `Long` 存整数“分”**，永远不要用 `Double` / `Float` 表示钱。界面上显示金额用 `ui/Format.kt` 的 `formatMoney`（带 `RM`、正负号，支持隐藏为 `RM ***`）；输入框文字转成分用 `domain/AmountInput.kt` 的 `parseAmountSen`。
- 画面分两层：`XxxRoute`（接 ViewModel，由 Claude 写）和 `XxxScreen`（只收 `UiState` 和回调，不碰数据库）。截图测试直接用假的 `UiState` 调用 `XxxScreen`。
- 不要写时区相关代码，时间用本地时间（`LocalDateTime`）。
- 界面上的文字放进 `res/values/strings.xml`，不要硬编码在 Composable 里。
- **App 界面语言是英文**（项目主人在练英语）：所有界面文字和示例数据都用英文。
- **不用 emoji**：图标一律用 App 自带的单色矢量图标。
- 每个公开函数和类写简短的 KDoc，说明用途、参数和返回值。
- 每个画面级 Composable 附一个 `@Preview`。
- 遵守 Kotlin 官方代码风格，4 空格缩进，多行参数保留结尾逗号。

## 安全与隐私
- 不要在代码、注释、测试数据里写任何真实的账本数据、人名、卡号或 API Key。测试数据一律用虚构的。
- API Key、签名密钥只能从运行时设置或本机未提交的文件读取，绝不写进代码。
