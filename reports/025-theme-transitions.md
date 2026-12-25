# 任务 025 报告：浅色和深色切换的三版动画

## 改动的文件
- 修改 `app/src/main/java/com/itskxi/money/ui/theme/transition/RippleTransition.kt`
- 修改 `app/src/main/java/com/itskxi/money/ui/theme/transition/HorizonTransition.kt`
- 修改 `app/src/main/java/com/itskxi/money/ui/theme/transition/DealTransition.kt`
- 新建 `app/src/test/java/com/itskxi/money/ui/theme/ThemeTransitionScreenshotTest.kt`
- 新建 `reports/025-theme-transitions.md`

未触碰其他任何文件，未新增依赖，未执行任何命令。

---

## 三版动画设计与参数

### 1. `RippleTransition`（水波柔和扩散）
- **时长**：`540 ms`
- **缓动**：`CubicBezierEasing(0.40f, 0.0f, 0.32f, 1.0f)`（从指尖自然起势、中段顺滑推进、到最远角落柔和收尾）
- **视觉与实现**：
  - 以 `origin` 为圆心，动态计算到屏幕四角的最大距离 `maxRadius = hypot(max(|x|, |W-x|), max(|y|, |H-y|))`。若 `origin` 为未指定或非有限值，则回退到屏幕中心。
  - 使用宽度为短边 `34%` 的宽柔边（`feather`），在 `saveLayer` 内用多段 smoothstep 停点的 `Brush.radialGradient` + `BlendMode.DstOut` 挖空旧画面，全程无硬边。
  - **起止无跳变**：起初 `outerRadius < feather` 时按 smoothstep 从圆心 0 不透明度平滑渐显，避免 `progress` 刚离 0 时圆心闪现一点；末尾直到 `innerRadius` 越过 `maxRadius` 才结束。
  - **蓝色前沿光晕**：在 `restore()` 之后叠加一圈极淡的径向蓝色光晕（变深用 `#6A8BBF` 最高 `24%` 不透明度，变浅用 `#8FAAD4` 最高 `22%` 不透明度），并用首尾淡入淡出包络限制在波峰附近，起止均为 `0`。
  - `placeNew` 保持默认不动，让开关在指尖下保持锚定。

### 2. `HorizonTransition`（弧形地平线过渡）
- **时长**：`580 ms`
- **缓动**：`CubicBezierEasing(0.40f, 0.0f, 0.50f, 1.0f)`（舒缓对称的 S 形曲线，贴合天幕升降的节奏）
- **视觉与实现**：
  - 不用 `Path` 描边或裁剪，而是用一个超大半径的径向渐变（圆心在屏幕中轴线上，半径取 `max(2.2 * W, 1.05 * H)`），在屏幕上自然形成向上微拱的地平线弧度，GPU 单次着色即可完成，适合 120Hz 满帧。
  - 过渡带宽度为屏高的 `34%`（`BAND_HEIGHT_FRACTION = 0.34f`），用 5 段近似 smoothstep 停点配合 `saveLayer` + `BlendMode.DstOut` 实现宽而柔和的渐变交界。
  - 精确解算起止圆心位置：`topClearCenterY = sqrt(innerR^2 - (W/2)^2)` 保证整屏四角严格落在内圆内，`bottomClearCenterY = H + outerR` 保证整屏严格落在外圆外。
    - `toDark = true`（夜幕自上而下落）：圆心从 `topClearCenterY` 移向 `bottomClearCenterY`，擦除外侧（地平线上方）。
    - `toDark = false`（晨光自下往上升）：圆心从 `bottomClearCenterY` 移向 `topClearCenterY`，擦除内侧（地平线下方）。
  - **蓝色大气光带**：在交界带中心叠加一层随 `sin(eased * PI)` 淡入淡出的微弱蓝调光晕（变深 `#4A6A9B` 最高 `18%`，变浅 `#8FAAD4` 最高 `20%`）。

### 3. `DealTransition`（账户页呼应的抽卡动画）
- **时长**：`520 ms`
- **缓动**：
  - 抬起成卡：`MoneyMotion.Standard`（前 `42%` 时间完成缩小与圆角化）
  - 飞出滑动：`CubicBezierEasing(0.42f, 0.0f, 0.78f, 0.55f)`（加速抽离，贴近真实抽牌手感）
  - 底层新画面归位：`CubicBezierEasing(0.24f, 0.0f, 0.16f, 1.0f)`
- **视觉与实现**：
  - 方向对称：`toDark = true` 向左飞出（逆时针最大倾斜 `-11°`），`toDark = false` 向右飞出（顺时针最大倾斜 `+11°`），并带 `28dp` 轻微上扬弧度。
  - 旧画面平滑缩至 `0.85x`，圆角从 `0dp` 长到 `MoneyRadius.Hero`（`22dp`）。为避免每帧建 `Path` 和使用模糊滤镜：
    - 阴影由 3 层同心半透明圆角矩形近似（`4 / 11 / 20dp` 外扩，颜色 `#060A10` / `#1C2636`），零模糊开销。
    - 圆角裁切在 `saveLayer` 内用 `drawRoundRect` + `drawImage(..., blendMode = BlendMode.SrcIn)` 完成，零 `Path` 分配；并在最后 `15%` 轻柔淡出卡片不透明度，防止离开边缘时阴影跳变。
    - 外沿加 `1dp` 淡蓝细描边（`#8FAAD4` / `#4E6FA3`），增强卡片在同色系舞台上的层次感。
  - `maxTravelX` 按旋转后外接包围盒实时计算，确保任意屏幕比例下 `progress = 1` 前整张卡和阴影已完全移出视口。
  - **`placeNew`**：新画面从 `0.94x` 放大到 `1.00x`，并伴随 `8dp` 反向视差微移和 `0.86 -> 1.00` 亮度浮现；`progress >= 1f` 时显式归零/归 `1`。

---

## 截图测试说明（`ThemeTransitionScreenshotTest.kt`）
- 三个测试分别生成拼图：`build/outputs/roborazzi/transition-ripple.png`、`transition-horizon.png`、`transition-deal.png`。
- 每张拼图包含 `Light -> Dark` 和 `Dark -> Light` 两行、`progress = 0, 0.35, 0.7, 1` 四列；每格按 `384 x 832 dp` 渲染，底层用 `MoneyTheme` 画新主题界面并调用 `placeNew`，顶层用程序生成的 `384 x 832` 旧主题位图调用 `drawOld`（`origin` 对齐到 General 组里的 Theme 按钮位置）。
- `progressOneMatchesScreenWithoutOldImage` 针对三版动画的双向切换做像素级断言：
  - `progress = 1f` 时渲染结果与不画旧图完全一致；
  - `placeNew(toDark, 1f)` 后 `GraphicsLayerScope` 各项变换严格归位；
  - `progress = 0f` 时渲染结果与旧图完全一致。

---

## 取舍与需要 Claude 留意的地方
1. **未实际编译运行**：按规则未执行 Gradle，请 Claude 编译并跑 `recordRoborazziDebug` / 单元测试，确认所有 API 和截图输出无误。
2. **截图密度选择**：单张拼图含 4×2 格 `384 x 832 dp`，测试类使用 `@Config(qualifiers = "w1640dp-h1880dp-mdpi")` 使输出 PNG 约 `1640 x 1880 px`（避免 `xxhdpi` 下 4920×5460 大图导致内存开销过高）。若希望更精细的拼图，可改为 `hdpi`（并相应确认内存）。
3. **手机真机手感微调点**：
   - `Ripple` 和 `Horizon` 的蓝色光晕不透明度（`0.18–0.24`）偏克制，如果在 S24 OLED 屏幕上觉得太淡或略显明显，只改文件顶部的 `HALO_ALPHA_*` / `HORIZON_GLOW_ALPHA_*` 常量即可。
   - `DealTransition` 在 `placeNew` 里加了 `0.86 -> 1.0` 的淡入和 `8dp` 反向视差微移，如果真机觉得纯缩放（`alpha = 1f, translationX = 0f`）更干脆，可直接把 `NEW_START_ALPHA` 改成 `1f`、`NEW_DRIFT_DP` 改成 `0f`。
   - `AnimatedMoneyTheme` 里未点击过屏幕时 `touch` 默认是 `(0f, 0f)`，因此 `RippleTransition` 没有把 `Offset.Zero` 当无效值覆盖（仅覆盖 `Offset.Unspecified` 或非有限值）。实际在 Me 页点开关切换时都会记录真实触摸点。
4. **`LayerPaint` 复用**：三个动画文件各自在顶层缓存一个只读的默认 `Paint()` 供 `saveLayer` 复用，避免 120Hz 每帧分配；它从未被修改，仅在主线程/测试线程绘制路径读取。
