# Apple Music 风格背景取色：DeskMusic 实施文档

> 文档版本：v1.0  
> 编写日期：2026-11-11  适用分支：`Deskmusic-main`  
> 目标：将全屏播放器改造成“专辑封面驱动的沉浸式背景”，保留 DeskMusic 现有 Compose、Coil、Palette 与动态主题架构。

---

## 1. 结论先行

Apple Music 的观感并不是“取一颗主色然后铺满屏幕”，而是一个**受控的、低对比度的环境色系统**：

1. 从封面提取的是“画面基调”，不是最鲜艳的小色块。
2. 背景颜色会被压暗、去饱和、向中性方向调和，避免大面积荧光色。
3. 背景通常是同一色相的上下渐变，而不是纯色或明显彩色渐变。
4. 文字、图标、进度条使用统一的高亮前景色；次级信息使用同一前景色降低 alpha，而不是重新选一组灰色。
5. 封面是视觉主体，背景只承担“延展封面氛围”的作用，所以背景不能比封面更抢眼。
6. 切歌时颜色以 300~500ms 平滑过渡，旧颜色在新封面加载期间继续显示，避免闪白、闪黑和跳色。
7. 状态栏、导航栏、底部手势区必须作为同一个背景系统处理，不能只给内容区域上色。

当前项目已经具备基础链路：

- `app/src/main/java/com/deckmusic/app/ui/player/PlayerThemeGenerator.kt`
- `app/src/main/java/com/deckmusic/app/ui/player/PlayerDynamicTheme.kt`
- `app/src/main/java/com/deckmusic/app/ui/player/PlayerArtworkColor.kt`
- `app/src/main/java/com/deckmusic/app/ui/player/PlayerScreen.kt`
- `app/build.gradle.kts` 已引入 `androidx.palette`

因此不建议引入新的大型取色框架；应优先重构现有主题生成器和渲染层。

---

## 2. 截图分析：Apple Music 的真实特征

### 2.1 三张截图中的共同规律

用户提供的三张图分别呈现：暖金棕、深棕、绿色背景。尽管封面内容和颜色不同，界面仍然保持一致：

- 背景覆盖整张播放页，包括顶部状态栏区域和底部控制区域。
- 背景颜色接近封面中的大面积低频颜色，而非文字、人物衣服、Logo 等高频小区域。
- 颜色整体偏暗、偏灰、低饱和；这使白色文字和图标始终有足够对比度。
- 上下区域不是强烈的双色渐变，而是轻微的亮度变化：通常顶部略亮或略偏暖，底部更暗。
- 进度条、时间、控制图标、标题/艺术家文字共享同一套前景色，只通过 alpha 区分层级。
- 播放按钮不是另一个品牌色按钮，整体仍然属于当前封面的色彩环境。
- 背景没有明显的玻璃卡片、阴影、边框和高饱和光晕；视觉重点是封面和排版。

### 2.2 与“普通取主色”的区别

常见实现通常是：`Palette.dominantSwatch -> background = color`。这会产生以下问题：

- 小面积高饱和色（红色 Logo、人物衣服、文字）可能成为 dominant，导致背景跳成刺眼红色。
- 黑白封面得到纯黑或纯白背景，页面失去层次或文字失去对比度。
- 直接使用 RGB 混合会让渐变出现脏灰、发荧光或色相漂移。
- 每首歌的背景亮度不同，导致文字颜色和控件可读性不稳定。
- 封面切换时直接替换颜色，用户会感到“界面闪烁”，而不是“环境光变化”。

Apple Music 的核心是：**选择稳定的基调 + 约束颜色空间 + 统一前景层级 + 平滑时间过渡**。

---

## 3. 建议的颜色处理管线

```text
封面 Uri
  -> Coil/Bitmap 获取
  -> 缩略图降采样（建议最长边 64~96 px）
  -> Palette 提取多个候选色
  -> 过滤黑白、透明、极小面积、极端饱和色
  -> 候选色评分：面积 > 空间位置 > 稳定性 > 饱和度
  -> HSL/OKLCH 调和
  -> 生成 Background / Foreground / Progress / Surface
  -> 主题缓存
  -> Compose animateColorAsState 平滑切换
```

### 3.1 候选色采样

使用当前 `Palette` 依赖即可：

- `maximumColorCount(16~24)`：避免候选过多。
- `resizeBitmapArea(64 * 64)`：降低 CPU 和内存成本。
- 先读取 `dominantSwatch`、`vibrantSwatch`、`mutedSwatch` 以及 `swatches`。
- 候选色必须记录：RGB、HSL、population、populationRatio、位置（如果采用自定义采样）。

建议后续加入**分区采样**，因为 Apple Music 更像是判断“封面整体气质”：

- 采样封面四边和中心，中心权重 1.0，边缘权重 0.8。
- 忽略封面最外侧 3%~5% 的像素，减少圆角背景或边框影响。
- 如果封面带大面积纯黑边框，先检测并裁切边框后再取色。

### 3.2 候选色过滤

伪代码：

```kotlin
fun isUsableCandidate(hsl: FloatArray, populationRatio: Float): Boolean {
    val saturation = hsl[1]
    val lightness = hsl[2]

    return populationRatio >= 0.025f &&
        lightness in 0.08f..0.90f &&
        !(saturation > 0.92f && lightness > 0.72f) &&
        !(saturation < 0.02f && lightness > 0.94f)
}
```

注意：不要完全排除黑白，而是把它们作为“基调参考”后再用调和算法抬高/压低亮度。纯黑白封面必须有合理的 fallback。

### 3.3 候选色评分

建议替换当前只使用 `population * 0.75 + lightness + saturation` 的单一评分，改为：

```text
score =
  0.55 * populationScore
+ 0.20 * usableLightnessScore
+ 0.15 * moderateSaturationScore
+ 0.10 * neutralStabilityScore
```

其中：

- `populationScore`：populationRatio 开平方，防止大面积颜色绝对碾压其他候选。
- `usableLightnessScore`：HSL lightness 在 0.20~0.72 时最高。
- `moderateSaturationScore`：饱和度在 0.12~0.68 时最高，避免荧光色。
- `neutralStabilityScore`：过度接近灰色时降低，但不直接淘汰。

如果多个候选得分差距小于 8%，优先选择更低饱和度的候选，原因是它更适合铺满整页。

---

## 4. Apple Music 风格的调和算法

### 4.1 不要直接使用原始色作为背景

假设选中的原始颜色为 `raw`，需要生成四个颜色层：

- `backgroundTop`
- `backgroundBottom`
- `ambientGlow`
- `accent`

推荐在 HSL 中先实现，后续可切换到 OKLCH。因为项目当前已有 HSL 工具，先不要为了颜色空间重写大量代码。

### 4.2 暗色背景策略

播放器全屏页默认使用深色沉浸式背景。目标区间：

```text
backgroundTop:    L = 0.18 ~ 0.30, S = 0.18 ~ 0.48
backgroundBottom: L = top - 0.04 ~ top - 0.10
accent:           L = 0.72 ~ 0.94, S = 0.08 ~ 0.35
```

算法：

```text
h = raw.h
s = clamp(raw.s * 0.55, 0.18, 0.48)
l = clamp(raw.l * 0.58 + 0.04, 0.18, 0.30)

top    = HSL(h, s, l)
bottom = HSL(h + smallHueShift, s * 0.90, clamp(l - 0.07, 0.10, 0.24))
```

`smallHueShift` 不应超过 6°，否则会产生明显双色渐变。

### 4.3 暖色、绿色、蓝色的特殊约束

- 暖黄/橙：降低饱和度并稍微压暗，否则会像金属黄或橙色警告页。
- 绿色：限制亮度和饱和度，避免整页变成荧光绿；绿色背景应偏森林绿/鼠尾草绿。
- 蓝色/紫色：允许稍高饱和度，但仍需保证白色文字对比度。
- 红色：必须明显压暗并降低饱和度，红色大面积背景容易造成视觉疲劳。

### 4.4 前景色策略

不要在每个组件中重新计算文本颜色。统一生成：

```text
textPrimary   = 白色或接近白色，alpha 0.96~1.00
textSecondary = textPrimary，alpha 0.70~0.82
textTertiary  = textPrimary，alpha 0.42~0.60
controlTint   = textPrimary
progressTrack = textPrimary，alpha 0.26~0.38
progressActive= textPrimary，alpha 0.90~1.00
```

若背景过亮，使用深色前景；但切换阈值要有滞回：

- 从浅到深：背景相对亮度低于 0.42 才切换。
- 从深到浅：背景相对亮度高于 0.52 才切换。

这样可以避免颜色在临界值附近反复跳变。

---

## 5. 与其它软件取色方案的差异

| 方案 | 典型做法 | 优点 | 常见问题 | DeskMusic 建议 |
|---|---|---|---|---|
| Material You | 从壁纸生成 tonal palette | 体系完整、无障碍较好 | 更偏系统主题，不一定贴合封面 | 借鉴 tonal 层级，不直接套用 |
| Spotify 类方案 | 主色 + 深色渐变/模糊 | 氛围强、封面存在感高 | 容易变成明显的“彩色背景” | 保留低对比渐变，减少强 blur |
| 网易云/QQ 类方案 | dominant color 或多色背景 | 实现简单、反馈快 | 高饱和、跳色、文字适配不稳定 | 不采用直接铺色 |
| Android Palette 原生用法 | dominant/vibrant/muted | API 成熟、成本低 | 只是取色，不负责设计调和 | 作为候选色来源 |
| Apple Music 风格 | 基调色 + 低饱和暗化 + 统一前景 | 稳定、耐看、适合长时间播放 | 需要较多约束和测试 | 作为目标方案 |

Apple Music 更好看的原因不是算法“更聪明”这一点，而是它把取色结果限制在**适合大面积 UI 的安全区间**，并且把颜色视为设计 token，而不是一个单独的背景属性。

---

## 6. 针对当前项目的改造范围

### 6.1 保留的代码

- `PlayerDynamicTheme`：保留作为主题 token 容器。
- `animatePlayerDynamicTheme()`：保留，但默认动画从 400ms 调整为 360ms~460ms，并避免对 `isDark` 单独动画。
- `rememberPlayerDynamicTheme()`：保留 Compose 入口。
- `PlayerScreen` 的 `MaterialTheme` 局部 colorScheme：保留。
- `Palette` 依赖：保留。

### 6.2 重点修改的代码

#### A. `PlayerThemeGenerator.kt`

需要完成：

1. 把候选色抽取、过滤、评分拆成私有纯函数。
2. 将 `extractThemeFromBitmap()` 改为“候选色 -> 调和主题”的两阶段流程。
3. 为主题缓存增加稳定 key：优先使用 `Song` 的封面 Uri 或本地文件路径，避免使用临时 Coil 内存 Uri。
4. 统一处理空图、解码失败、无 swatch、纯黑白封面。
5. 对主题生成增加 `schemaVersion`，以后调整算法时可以让缓存自然失效。

建议数据结构：

```kotlin
data class ArtworkPalette(
    val sourceColor: Color,
    val populationRatio: Float,
    val isFallback: Boolean,
)
```

#### B. `PlayerDynamicTheme.kt`

建议新增：

```kotlin
val backgroundScrim: Color
val statusBarColor: Color
val navigationBarColor: Color
val contentContrast: Float
```

如果不想扩大模型，也可以先将状态栏/导航栏直接使用 `backgroundTop/backgroundBottom`，但必须在 `PlayerScreen` 中明确处理 WindowInsets。

#### C. `PlayerArtworkColor.kt`

增加状态管理：

- 新封面开始分析时继续返回旧主题。
- 分析完成后更新目标主题。
- Uri 为 null 时只回退一次，不要因为重组重复触发分析。
- 使用 `produceState` 或 `LaunchedEffect(key1 = cacheKey)`，避免以 `Color` 对象作为不稳定 key。

#### D. `PlayerScreen.kt`

必须确认：

1. 根容器使用 `Modifier.fillMaxSize()` 并绘制背景。
2. 内容绘制到 system bars 背后，背景覆盖状态栏和底部手势区。
3. `WindowCompat.setDecorFitsSystemWindows(window, false)` 只设置一次，不要在每次重组中反复设置。
4. 顶部与底部使用 `WindowInsets.safeDrawing` 进行 padding，不把颜色切断。
5. 所有标题、时间、进度、图标使用 `playerTheme` token，不再散落硬编码颜色。
6. `MaterialTheme.colorScheme` 的局部覆盖只覆盖播放器需要的字段，避免影响 bottom sheet 的默认语义。

---

## 7. 分阶段实施计划（给 AI agent 的执行顺序）

### Phase 0：建立基线

1. 运行现有单元测试：`./gradlew test`。
2. 编译 debug：`./gradlew assembleDebug`。
3. 记录当前三张截图对应的主题颜色、动画表现和状态栏颜色。
4. 不要在本阶段修改业务逻辑。

完成标准：基线构建通过，播放器可正常播放、切歌、拖动进度。

### Phase 1：重构取色器，不改变 UI 布局

1. 在 `PlayerThemeGenerator.kt` 中拆分候选色过滤和评分函数。
2. 增加纯黑、纯白、低对比度封面测试。
3. 保留旧方法名，减少调用方改动。
4. 增加主题生成日志开关，仅 debug 可用，输出 raw 色、选中色、最终背景色。

完成标准：已有播放器布局不变；主题颜色比旧实现更稳定；测试可重复。

### Phase 2：实现 Apple Music 风格调和

1. 约束背景 HSL 的亮度和饱和度。
2. 生成轻微同色相上下渐变。
3. 前景色统一由主题 token 提供。
4. 删除组件内部与动态主题冲突的硬编码颜色。
5. 将切歌过渡设置为 360~460ms。

完成标准：三类截图（暖色、棕色、绿色）都能生成低饱和、可读的整页背景。

### Phase 3：处理系统栏与动画体验

1. 背景延伸到状态栏/导航栏。
2. 确认横竖屏、手势导航、三键导航均不出现色块断层。
3. 封面加载失败时保持旧主题或默认主题，不闪白。
4. 快速连续切歌时只应用最后一次主题结果。
5. 主题缓存命中时首帧直接显示缓存主题。

完成标准：连续切换 20 首歌曲无明显闪烁、卡顿或错误主题串台。

### Phase 4：性能和回归

1. 对 100 张封面批量生成主题，检查耗时和内存。
2. 确认 Palette 运行在 IO/Default 线程，不阻塞主线程。
3. 检查 Bitmap 是否及时 recycle/释放（现代 Bitmap 不要手动 recycle 正在使用的对象）。
4. 检查缓存大小，建议主题缓存 40~80 条。
5. 执行 `./gradlew test` 和 `./gradlew assembleDebug`。

完成标准：主题生成不影响播放音频线程；构建和测试通过。

---

## 8. 测试矩阵与验收指标

### 8.1 封面类型

- 大面积暖黄色、棕色、绿色、蓝色、紫色、红色。
- 黑白封面。
- 纯色封面。
- 有黑边/白边的封面。
- 文字占比很高的封面。
- 小图、损坏图、网络图加载失败。

### 8.2 视觉验收

- 背景不能比封面更鲜艳。
- 标题和控制图标在任意封面上均可读。
- 背景不得出现明显纯黑、纯白闪帧。
- 切歌时色相变化连续，不能出现突然跳红/跳绿。
- 顶部、内容、底部的背景不能断层。
- 进度条 active/track 的差异应清楚但不刺眼。

### 8.3 工程验收

- 主题计算不在 Main dispatcher 执行。
- 同一封面重复进入播放器时命中缓存。
- 快速切歌不会出现旧任务覆盖新歌曲主题。
- 无网络时本地封面仍可取色。
- 无封面时有稳定默认主题。
- `PlayerThemeGenerator` 的纯函数可使用 JVM 单元测试覆盖。

---

## 9. 推荐测试用例

```kotlin
class PlayerThemeGeneratorTest {
    @Test
    fun `warm artwork produces restrained dark warm background`() { }

    @Test
    fun `neon green candidate is reduced before becoming full screen background`() { }

    @Test
    fun `black and white artwork never produces unreadable foreground`() { }

    @Test
    fun `same bitmap produces deterministic theme`() { }

    @Test
    fun `cache key includes algorithm schema`() { }
}
```

测试不要只断言 RGB 完全相等，更应该断言设计约束：

```text
background luminance ∈ [0.03, 0.30]
background saturation ≤ 0.55
primary foreground contrast ≥ 4.5:1（正文目标）
accent 不等于 rawColor（除非 rawColor 本身已在安全区间）
```

---

## 10. 可参考的资料与开源方向

实现时优先阅读以下资料，不要直接复制第三方项目的 UI：

- AndroidX Palette API：`https://developer.android.com/reference/androidx/palette/graphics/Palette`
- Android Palette guide：`https://developer.android.com/develop/ui/views/graphics/palette-colors`
- Material 3 color roles 与动态颜色：`https://m3.material.io/styles/color/roles`
- Material Color Utilities（HCT/色彩调和思路）：`https://github.com/material-foundation/material-color-utilities`
- AndroidX Compose Material 3：`https://developer.android.com/develop/ui/compose/designsystems/material3`
- Coil Compose 图片加载：`https://coil-kt.github.io/coil/compose/`
- RetroMusicPlayer（开源 Android 音乐播放器，可参考播放器主题组织方式）：`https://github.com/RetroMusicPlayer/RetroMusicPlayer`
- Vinyl Music Player（开源音乐播放器，可参考封面与播放页交互）：`https://github.com/AdrienPoupa/VinylMusicPlayer`
- Music Player GO（开源 Android 音乐播放器，可参考轻量播放器架构）：`https://github.com/enricocid/MusicPlayerGO`

资料的使用边界：

- Palette 负责“从图像找颜色”，不负责“怎样铺满播放器”。
- Material Color Utilities 适合借鉴颜色角色和对比度约束，不代表必须把整个播放器改造成 Material You。
- 开源音乐播放器适合参考缓存、状态管理和切歌时机，不应照搬它们的具体视觉参数。
- Apple Music 的内部算法没有公开，本方案是基于截图表现和公开颜色工具做的可复现工程推断，不声称复刻 Apple 私有实现。

---

## 11. 最终推荐参数

作为第一版默认值，建议使用：

```text
Palette maximumColorCount = 20
Palette resize area       = 4096 px
主题缓存                  = 60 条
主题切换动画              = 420 ms
背景 top lightness        = 0.20~0.28
背景 bottom lightness     = top - 0.06
背景 saturation            = 0.18~0.46
环境光 alpha               = 0.06~0.12
主文字 alpha               = 0.96
次文字 alpha               = 0.72
进度条轨道 alpha           = 0.28
主题生成线程               = Dispatchers.Default 或 IO
```

先用这些参数完成可用版本，再根据真机截图调整，不要一开始引入复杂模糊、实时频谱驱动背景或多层玻璃效果。Apple Music 的高级感主要来自克制，而不是效果数量。

---

## 12. 给后续 AI agent 的执行指令模板

> 你正在修改 DeskMusic Android 项目。先阅读本文件、`PlayerThemeGenerator.kt`、`PlayerDynamicTheme.kt`、`PlayerArtworkColor.kt`、`PlayerScreen.kt`。不要新建第二套主题系统，不要删除现有 Palette 依赖。先完成 Phase 0 基线，再按 Phase 1~4 顺序推进。每个阶段都要：
>
> 1. 只修改该阶段所需文件；
> 2. 保持播放、队列、进度拖动和歌词功能不变；
> 3. 增加或更新对应测试；
> 4. 执行 `./gradlew test` 和 `./gradlew assembleDebug`；
> 5. 汇报修改文件、关键参数、测试结果和未解决风险；
> 6. 不使用网络图片作为测试输入，优先使用本地 fixture；
> 7. 若发现现有动态主题逻辑与本文档冲突，以本文档的“背景克制、前景统一、异步计算、平滑切换”为优先级。

---

**本文档的目标不是复制 Apple Music 的内部实现，而是将截图中可观察、可验证的设计规律转化为 DeskMusic 可以逐步实现和测试的工程方案。**
