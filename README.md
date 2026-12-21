# Money Manager（个人记账 App）

一个替代 Money Manager 的个人原生 Android 记账 App：卡片式账户、通知自动记账、拍收据和语音记账、马币 / 新币切换。

**状态**：阶段 0（地基）进行中。工程骨架已建立，可以编译出空白的测试版 App；UI 设计已定案（2026-12-21）。

## 文档

| 文件 | 内容 |
|---|---|
| [docs/PLAN.md](docs/PLAN.md) | 总体规划：范围、架构、数据模型、自动记账设计、分阶段计划 |
| [docs/CATEGORIES.md](docs/CATEGORIES.md) | 分类体系设计 |
| [docs/DESIGN.md](docs/DESIGN.md) | 界面设计规格（配色、尺寸、交互、Compose 对应做法） |
| [design/prototypes/](design/prototypes/) | 可交互的网页原型（`i-blue.html` 为定稿，其余为迭代历史） |
| [GEMINI.md](GEMINI.md) | 给执行者 Gemini 的规则 |
| `tasks/` | Claude 写的任务说明 |
| `reports/` | Gemini 交回的工作报告 |

## 技术栈

Kotlin、Jetpack Compose、Material 3；Android Gradle Plugin 9.5、Gradle 9.6.1（Wrapper）；`minSdk 31`、`compileSdk 37`。依赖版本统一在 [gradle/libs.versions.toml](gradle/libs.versions.toml)。

| 目录 | 内容 |
|---|---|
| `app/src/main/java/com/itskxi/money/domain/` | 纯 Kotlin 业务逻辑：记录类型、默认分类、餐段标签、余额计算、金额格式 |
| `…/data/` | Room 数据库（`db/`）与仓库；`app/schemas/` 保存每个数据库版本的结构 |
| `…/ui/theme/` | 设计令牌：Dusty Blue 等三套配色、字号、尺寸、动画、卡面（取自 docs/DESIGN.md） |
| `…/ui/icons/` | 55 个线条图标，由 `tools/gen_icons.py` 从定稿原型生成 |
| `…/AppContainer.kt` | 手写的依赖容器（不用 Hilt） |

## 编译

需要 Android Studio 2026.2.3 或更新版本（自带 JDK）。Android SDK 放在 `C:\Tool\android-sdk`，由 `local.properties`（不进 git）里的 `sdk.dir` 指定。用 Android Studio 打开本文件夹即可；命令行编译：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat assembleDebug testDebugUnitTest
```

测试版 APK 输出在 `app/build/outputs/apk/debug/`。测试版的包名带 `.dev` 后缀、名称是「Money Dev」（正式名称未定），可以和正式版同时装在手机上，互不影响数据。

装到手机（S24 已配对过，只要在开发者选项里打开「无线调试」，手机和电脑连同一个 Wi‑Fi）：

```powershell
$adb = 'C:\Tool\android-sdk\platform-tools\adb.exe'
& $adb devices
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
& $adb shell am start -n com.itskxi.money.dev/com.itskxi.money.MainActivity
```

界面截图测试（不需要手机，图片输出到 `app/build/outputs/roborazzi/`）：

```powershell
.\gradlew.bat recordRoborazziDebug
```

更新图标（原型里的图标改了之后）：

```powershell
C:\Tool\python\python.exe -I tools\gen_icons.py
```

## 协作方式

Claude 负责规划、架构、写任务和审查；Gemini 负责执行；项目主人最终定案。

## 隐私

真实账本数据（Money Manager 导出的 Excel、数据库、备份）、密钥和签名文件一律不进这个仓库，`.gitignore` 已排除。

## 备注

`tasks/000` 和 `reports/000` 是 2026-12-20 验证 Claude 与 Gemini 联动时的记录，当时的 JavaScript 测试代码已在建立 Android 工程时移除。
