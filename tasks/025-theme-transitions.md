# 任务 025：浅色和深色切换的三版动画

## 背景
项目主人想在 Me 页切换 Light / Dark 时有过渡动画，要在手机上试三版再选一版。底层由 Claude 写好：切换的瞬间把旧画面拍成一张和屏幕一样大的图，新主题已经画在下面，动画负责把旧图「拿走」。你负责设计三版动画，做得精致、顺滑，像高级 App 自带的效果，不要花哨。

## 只读
- `ui/theme/transition/ThemeTransition.kt`：接口 `ThemeTransition`（`durationMillis`、`drawOld`、可选的 `placeNew`）和 `AnimatedMoneyTheme`
- `ui/theme/Palette.kt`、`ui/theme/Tokens.kt`（`MoneyMotion` 的缓动可以用）

## 允许修改 / 创建的文件
替换前三个（保留 `object` 名称和接口），新建其余：
1. `ui/theme/transition/RippleTransition.kt`
2. `ui/theme/transition/HorizonTransition.kt`
3. `ui/theme/transition/DealTransition.kt`
4. `app/src/test/java/com/itskxi/money/ui/theme/ThemeTransitionScreenshotTest.kt`
5. `reports/025-theme-transitions.md`

## 三个构想（细节由你设计）
1. **Ripple**：从手指点的地方 `origin` 开始，新主题像水波一样圆形扩散到最远的角落。边缘要柔和，前沿可以有一圈很淡的蓝色光晕，不要硬边。
2. **Horizon**：变深色时像夜幕从上往下落，变浅色时像晨光从下往上升。交界是一条很宽的柔和渐变，可以带一点弧度，像地平线。
3. **Deal**：呼应账户页的「抽卡」。旧画面缩成一张圆角卡片，稍微倾斜，被抽走飞出屏幕；新画面在下面从大约 0.94 倍长到 1 倍（用 `placeNew`）。变深色和变浅色的方向相反。

## 要求
- `progress` 是线性的时间，缓动在每个动画里自己做。时长 350 至 700 毫秒。
- `progress = 0` 必须和旧画面完全一样，`progress = 1` 必须什么都不剩，`placeNew` 在 1 时必须完全归位。不能有闪一下或跳一下。
- 每一帧都会执行 `drawOld`，1080 x 2340 的屏幕、120Hz，要省：不要分配大图，不要逐像素，不要模糊滤镜；`Path`、`Brush` 尽量少建。柔和边缘用渐变加 `BlendMode.DstOut`（记得先 `saveLayer`，DstOut 才不会挖穿下面的新画面）。
- 支持 Android 12（API 31），不能用 `RuntimeShader`。不新增依赖。
- 蓝色系；动画里用的颜色在文件顶部定义成 private 常量并说明用途。
- 每个 `object` 写英文 KDoc。

## 截图测试
对三个动画各自、变深和变浅、`progress` 为 0、0.35、0.7、1 画出来：下面画新主题底色加几个色块和文字，上面用一张程序生成的旧图调用 `drawOld`（尺寸 384 x 832 dp）。拼成每个动画一张图，存 `build/outputs/roborazzi/transition-ripple.png`、`transition-horizon.png`、`transition-deal.png`。另外断言 `progress = 1` 时画面和没有旧图时一样。参考 `ui/me/MeScreenshotTest.kt` 的写法。

## 验收标准
只改上面的文件；报告写明每版的设计、时长、缓动和不确定的地方。
