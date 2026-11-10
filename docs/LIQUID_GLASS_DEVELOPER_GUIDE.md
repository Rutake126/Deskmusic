# PrismalAGSL 液态玻璃底部导航栏开发指南与架构手册

> **文档目标**：为 AI 与开发者提供一套完整的、可直接落地的方法论，用于深入理解、优雅集成、1:1 复刻或个性化改造基于 `PrismalAGSL` 的 iOS 级液态玻璃底部导航栏（Liquid Glass Bottom Navigation Bar）。

---

## 1. 核心原理与底层渲染管线（Mental Model）

### 1.1 什么是液态玻璃？
在传统 UI 开发中，“毛玻璃”通常指的是单纯的 **高斯模糊（Gaussian Blur）+ 半透明白底（Semi-transparent Tint）**。这种方式是静态且扁平的。

而在 iOS 18 以及 PrismalAGSL 中，“液态玻璃”（Liquid Glass）是由 **真实光学物理模拟** 驱动的动态介质，必须具备四大物理特征：
1. **凸透镜曲率折射（Lens Refraction / Convex Bulge）**：光线穿过弯曲的液体弧面时发生物理弯折，背后的内容（背景与内部图标）随水滴曲率被拉伸或放大。
2. **多光谱棱镜色散（Chromatic Dispersion）**：凸透镜边缘将不同波长的光线分离，在水滴上下弧面边缘产生极其灵动的**红黄暖光弧**与**青蓝冷光弧**（标志性的彩虹流光边缘）。
3. **双源合并采样（Merged Backdrop Lens）**：水滴膨胀超出导航栏时，能够同时将**后方真实页面背景**与**内部微缩的导航栏**无缝折射合成。
4. **流体动力学形变（Liquid Tension & Pinching）**：长按或拖拽时，水滴向上隆起张开，被水滴包裹的导航栏胶囊体在内部发生弹性向内收窄，松手后像水珠归位般弹性回弹。

```mermaid
flowchart TD
    subgraph OpticalPipeline["AGSL 液态光学合成管线"]
        B["真实底层背景 (Backdrop)"]
        N["微缩收窄的导航栏 (Shrunk Tabs)"]
        M["双源合并层 (Merged Droplet Backdrop)"]
        SDF["有向距离场计算 (SDF & Arc Lift)"]
        AGSL["AGSL 7通道色散着色器 (PrismalRectRefractionDispersion)"]
        Specular["物理高光 (Specular) + 投影 (DepthShadow)"]
        Final["最终晶莹通透水滴 (Droplet Glass)"]

        B --> M
        N --> M
        M --> AGSL
        SDF --> AGSL
        AGSL --> Specular
        Specular --> Final
    end
```

---

## 2. 核心架构：三层图元隔离与连续遮罩

PrismalAGSL 底层绝不是在一个单一的 Composable 里画完所有东西，而是采用了精密的三层图元分离架构。如果混淆这三层，会导致**图标重影、白雾过曝、文字泄漏**等灾难。

```mermaid
graph TD
    Root["Scaffold / Root Box"]
    Backdrop["Backdrop (页面滚动列表 / MiniPlayer)"]

    subgraph LayerArchitecture["导航栏三层图元分离架构"]
        L1["Layer 1: BaseNavigationLayer (基础可见层)"]
        L2["Layer 2: HiddenSamplingLayer (隐藏采样录制层)"]
        L3["Layer 3: DropletLayer (独立悬浮水滴层)"]
    end

    Backdrop -->|提供背景采样| L1
    Backdrop -->|提供背景采样| L2
    Backdrop -->|双源合并| L3

    L1 -->|显示未覆盖 Tab / 绘制长胶囊体| Screen["最终屏幕输出"]
    L2 -->|prismalGlassLayer(tabsBackdrop)| Texture["离屏纹理 (tabsBackdrop)"]
    Texture -->|scale(X, Y) 缩放| Shrunk["微缩导航栏 (shrunkTabsBackdrop)"]
    Shrunk -->|双源合并| L3
    L3 -->|drawPrismalGlass 凸透镜渲染| Screen
```

### 2.1 Layer 1：BaseNavigationLayer（基础可见层）
* **定位**：常驻在屏幕最底部的长胶囊磨砂玻璃底座。
* **职责**：
  * 绘制长胶囊半透明磨砂背景（64dp 高度，`drawRect(containerColor)`）。
  * 绘制所有未被水滴覆盖的普通 Tab 项（未选中状态灰度图标）。
* **关键法则（连续遮罩）**：
  * **严禁二值硬切（`selected == tabIndex`）**！
  * 必须基于连续浮点位置 `visualIndex` 计算覆盖度：
    ```kotlin
    val distance = abs(visualIndex - tabIndex)
    val t = ((distance - 0.35f) / 0.50f).coerceIn(0f, 1f)
    val dropletCoverage = 1f - (t * t * (3f - 2f * t)) // Smoothstep 曲线
    val contentAlpha = (1f - dropletCoverage).coerceIn(0f, 1f)
    ```
  * 当水滴滑过 Tab 时，底层的图标平滑淡出，绝无重影与临界跳变。

### 2.2 Layer 2：HiddenSamplingLayer（隐藏录制采样层）
* **定位**：对用户**完全不可见**，但专门为水滴提供图像采样的“影分身”图层。
* **职责**：
  * 通过 `.clearAndSetSemantics {}` 和 `.alpha(0f)` 隐藏自身，不接受任何无障碍与屏幕主绘制。
  * 挂载 `.prismalGlassLayer(tabsBackdrop)`，将该层内部完整的高亮 Tab、选中品牌色图标录制为离屏纹理。
  * **必须包含完整毛玻璃模糊**（`blurRadiusPx = blurRadius.toPx()`），确保透镜看到的胶囊内部具备纯正磨砂质感。

### 2.3 Layer 3：DropletLayer（独立悬浮水滴层）
* **定位**：搭载 AGSL 着色器的浮动透镜，是液态质感的核心载体。
* **职责**：
  * 水平位移 `translationX` 由弹簧物理系统 `PrismalSpringMotion` 驱动，随手指滑动产生果冻般的速度形变（Velocity Skew）。
  * 采样双源合并的 `dropletBackdrop`。
  * 运行 `prismalLens` 实现边缘弧形拉伸和棱镜彩光色散。

---

## 3. AGSL 着色器数学机理（Shader Deep Dive）

水滴透镜主要由 `rect_refraction_dispersion.agsl` 驱动。了解其内部数学原理是改造和修复各种异常的前提。

### 3.1 SDF 与曲率提升函数（Arc Lift）
着色器通过带圆角的有向距离场（Signed Distance Field, SDF）计算当前像素距离水滴边缘的归一化距离 `normDist`，并通过余弦球面公式计算折射高度：
```glsl
float prismalArcLift(float x) {
    x = clamp(x, -1.0, 1.0);
    return 1.0 - sqrt(max(0.0, 1.0 - x * x)); // 球面曲率方程
}
```
* **物理意义**：越靠近水滴边缘，法线弯曲越大，背景位移 `d` 呈非线性剧烈增大，形成真实水滴表面的凸透镜折射效果。

### 3.2 7 通道多光谱色散（Prism Spectrum Dispersion）
为了消除计算高斯光谱的庞大开销，Prismal 采用了离散 7 通道光谱采样，将可见光从红到紫逐级分离：
```glsl
half4 red    = content.eval(clamp(refractedCoord + dispersedCoord, float2(0.0), maxCoord));
half4 orange = content.eval(clamp(refractedCoord + dispersedCoord * (2.0 / 3.0), float2(0.0), maxCoord));
half4 yellow = content.eval(clamp(refractedCoord + dispersedCoord * (1.0 / 3.0), float2(0.0), maxCoord));
half4 green  = content.eval(refractedCoord);
half4 cyan   = content.eval(clamp(refractedCoord - dispersedCoord * (1.0 / 3.0), float2(0.0), maxCoord));
half4 blue   = content.eval(clamp(refractedCoord - dispersedCoord * (2.0 / 3.0), float2(0.0), maxCoord));
half4 purple = content.eval(clamp(refractedCoord - dispersedCoord, float2(0.0), maxCoord));

// 加权能量平衡合成（确保整体亮度和色彩不偏色）
color.r = (red.r + orange.r + yellow.r) / 3.5 + purple.r / 7.0;
color.g = (orange.g + yellow.g + green.g + cyan.g) / 3.5;
color.b = (cyan.b + blue.b + purple.b) / 3.0;
```
* **关键效果**：光线在水滴顶端产生红黄色暖弧，在底端产生青蓝色冷弧，呈现纯正的苹果发布会级液态玻璃彩虹边缘。

---

## 4. 常见深坑与实战避坑经验（Hard-won Lessons）

在本项目实战排查中总结出的一线避坑指南，二次开发或迁移时**必须牢记**：

### 坑 1：黑色圆洞/黑球问题（DepthInset 与驱动冲突）
* **现象**：开启长按后，水滴中心出现一个深不见底的黑色不透明实心球。
* **原因**：`PrismalDepthInsetModifier` 内部使用了离屏图层 `BlendMode.Clear` 配合 `BlurEffect(Decal)`。部分手机 GPU（如 Mali 或部分高通 Adreno 驱动）对清除区域的透明度与模糊边界混合解析错误，导致 Alpha 通道反转为不透明黑。
* **解决方案**：
  ```kotlin
  depthInset = null // 禁用危险的离屏 BlendMode.Clear 合成
  ```
  改用柔和的浮动投影：
  ```kotlin
  depthShadow = {
      val progress = pressProgress
      PrismalDepthShadow(
          radius = 6.dp * progress,
          offset = DpOffset(0.dp, 2.dp * progress),
          color = Color.Black.copy(alpha = 0.12f * progress)
      )
  }
  ```

### 坑 2：水滴泛白、发灰、起白雾（死白遮挡）
* **现象**：长按时水滴不是透明的，而是一坨发白的塑料圆盘（白白一层雾，看不到背后背景）。
* **三大根因**：
  1. **使用了 `BlendMode.Plus` 加法高光**：在深色背景下加法是微光，但在浅色/白底界面下，任何白色像素做加法混合会直接达到 `255, 255, 255` 饱和过曝，形成纯白遮罩！
  2. **水滴内部多层白底叠加**：导航栏本身是白底（0.45f），采样层又画了白底（0.45f），两层重叠透明度逼近 80%+。
  3. **丢失底层背景采样**：水滴没有接入 `mergedDropletBackdrop`，超出导航栏的球体采不到外部背景，四周发虚死白。
* **解决方案**：
  1. 膨胀状态下水滴表面**绝对不要用 `BlendMode.Plus` 画任何白光**，保持内部 100% 水晶透光：
     ```kotlin
     onDrawSurface = {
         val progress = pressProgress
         // 静止时极浅蓝/暗色垫底，按压膨胀时完全透明 (alpha = 1f - progress)
         drawRect(
             if (isLightTheme) Color(0xFF0455E5).copy(alpha = 0.08f) else Color.White.copy(0.08f),
             alpha = 1f - progress
         )
         // 膨胀时只保留极微弱暗角 (2%) 强化液体体积感
         if (progress > 0f) {
             drawRect(Color.Black.copy(alpha = 0.02f * progress))
         }
     }
     ```
  2. 必须使用双源合并采样 `rememberPrismalMergedSource(backdrop, shrunkTabsBackdrop)`。

### 坑 3：静止状态过度折射与糊白彩圈
* **现象**：用户根本没有碰屏幕，选中的 Tab 也是一团带彩虹圈的糊白圆块。
* **原因**：折射与色散参数常驻开启，未与按压进度联动。
* **黄金法则（零到一动态联动）**：
  所有透镜效应必须乘以 `pressProgress`（0 到 1）：
  ```kotlin
  effects = {
      val progress = pressProgress
      prismalLens(
          refractionHeight = with(density) { dropletRefractionHeight.toPx() } * effectScale * progress,
          refractionAmount = with(density) { dropletRefractionAmount.toPx() } * effectScale * progress,
          depthEffect = true,
          chromaticAberration = (dropletChromaticAberration * progress).coerceAtLeast(0f)
      )
  }
  specular = {
      val progress = pressProgress
      PrismalSpecular.Default.copy(alpha = progress) // 静止时无高光
  }
  ```

### 坑 4：底层列表文字穿透泄漏（如歌名清晰漏出）
* **现象**：拖拽水滴时，底层滚动的歌名单曲文字（如 "Remember..."）清晰未经模糊地印在水滴里。
* **原因**：水滴直接采样了 raw backdrop（未模糊的全局图层），且未将录制图层（`HiddenSamplingLayer`）的模糊传递给水滴。
* **解决方案**：确保 `HiddenSamplingLayer` 内的 `applyPrismalGlassEffects` 携带完整的 `blurRadiusPx = blurRadius.toPx()`，透镜只折射已磨砂后的图层。

### 坑 5：变形过度捏扁与生硬人工描边
* **现象**：长按时胶囊上下被压缩成一条很细的缝隙，并且上下出现两条又粗又黑的线条。
* **原因**：
  1. 人工在 `onDrawSurface` 绘制了 `1.25.dp` 的描边线，在透镜折射和过度压缩后被放大成粗黑线。
  2. 垂直缩放 `dropletContentScaleY` 设得太低（如 0.80f）。
* **解决方案**：
  * 彻底移除人工硬描边线，依靠原版的 `PrismalSpecular`（0.5dp 物理流光）自然勾勒胶囊流线。
  * 将收窄参数设为温和的黄金比例：`dropletContentScaleY = 0.90f`，`dropletContentScaleX = 0.92f`。

---

## 5. 生产级调优黄金参数速查表

经过多轮真机视觉调校与实机验证，以下为在 Android 4-Tab 布局下表现最为舒适、通透、自然的黄金参数配置：

| 变量名 | 推荐参数值 | 作用与视觉表现 |
| :--- | :--- | :--- |
| `DropletPressedScale` | **`1.30f`** (约 72.8dp) | 水滴长按膨胀倍率。比 1.35 更克制收敛，比 1.25 更有凸透镜包裹感 |
| `dropletContentScaleY` | **`0.90f`** | 内部导航栏垂直收窄 10%，维持胶囊圆润舒展，绝不捏扁 |
| `dropletContentScaleX` | **`0.92f`** | 内部导航栏水平微缩 8%，等比柔和契合水滴张力 |
| `dropletRefractionHeight` | **`14.dp`** | 透镜弯曲弧面高度，控制边缘折射影响范围 |
| `dropletRefractionAmount` | **`14.dp`** | 透镜弯曲折射位移量，拉伸背景与图标产生物理放大感 |
| `dropletChromaticAberration` | **`0.45f`** | 棱镜色散强度，在水滴上下边缘产生纯正自然的彩虹流光 |
| `containerColor` | `Color.White.copy(0.45f)` | 浅色底座透明度，保证透光度的同时维持清晰的毛玻璃边界 |
| `accentColor` / `Tint` | **`Color(0xFF0455E5)`** | 经典科技深蓝，高亮选中图标与水滴指示色浑然一体 |
| `blurRadius` | **`6.dp`** | 底座与水滴内背景的毛玻璃模糊半径 |

---

## 6. 开发者集成实操代码模板

### 6.1 根容器挂载（以 App 顶层容器为例）
```kotlin
@Composable
fun AppRoot() {
    val glassBackdrop = rememberPrismalGlassLayer()

    Box(Modifier.fillMaxSize()) {
        // 1. 业务内容层：必须挂载 prismalGlassLayer 供导航栏采样
        AppNavHost(
            modifier = Modifier
                .fillMaxSize()
                .prismalGlassLayer(glassBackdrop)
        )

        // 2. 悬浮浮窗/MiniPlayer（如有）：同样进入共同采样域
        MiniPlayer(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .prismalGlassLayer(glassBackdrop)
        )

        // 3. 液态玻璃底部导航栏
        LiquidGlassBottomBar(
            backdrop = glassBackdrop,
            accentColor = Color(0xFF0455E5),
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
```

### 6.2 导航栏组件封装（`LiquidGlassBottomBar.kt`）
```kotlin
@Composable
fun LiquidGlassBottomBar(
    backdrop: PrismalBackdrop,
    selectedIndex: () -> Int,
    onTabSelected: (Int) -> Unit,
    accentColor: Color = Color(0xFF0455E5),
    modifier: Modifier = Modifier
) {
    PrismalGlassBottomTabs(
        selectedTabIndex = selectedIndex,
        onTabSelected = onTabSelected,
        backdrop = backdrop,
        tabsCount = 4,
        blurRadius = 6.dp,
        refractionHeight = 16.dp,
        refractionAmount = 24.dp,
        dropletBlurRadius = 6.dp,
        dropletContentScaleY = 0.90f,
        dropletContentScaleX = 0.92f,
        dropletChromaticAberration = 0.45f,
        dropletRefractionHeight = 14.dp,
        dropletRefractionAmount = 14.dp,
        tintDropletContent = true,
        dropletContentTint = accentColor,
        specular = { PrismalSpecular.Default },
        renderWithLowOverhead = true,
        modifier = modifier
    ) {
        // Tab 项定义（使用 PrismalGlassBottomTab 配合 Smoothstep 遮罩）
    }
}
```

---

## 7. AI 二次开发与功能扩展 Checklist

当后续需要为该导航栏新增功能（如徽标 Badge、自定义 Tab 动效、动态自适应主题色等）时，请务必执行以下检查清单：

* [ ] **单一视觉来源原则**：添加 Badge 或小红点时，Badge 必须与 Icon 一样，根据 `LocalPrismalTabRenderMode` 分离处理，被水滴覆盖时平滑淡出，禁止在 Base 层与 Droplet 层同时渲染两份。
* [ ] **严禁使用 `BlendMode.Plus` 做浅色主题高光**：如果需要增强光感，应使用 `PrismalSpecular`（通过法线着色的边缘描光）或极细微的垂直透明度渐变（Alpha $\le 0.08$）。
* [ ] **不要随意增加人工描边**：玻璃边缘优先使用 Shader 内部的 SDF Specular 描光，人工加粗 `Stroke` 会在透镜弯曲与缩放下变形失真。
* [ ] **保持采样层尺寸对齐**：`HiddenSamplingLayer` 的高宽、Padding 必须与 `BaseNavigationLayer` 保持绝对一致，否则缩放中心不对称会导致透镜内的图标偏心漂移。
* [ ] **手势联动归零检查**：任何新加入的水滴特效，在 `pressProgress == 0` 时必须严格归零或处于静止基础值，杜绝静态页面下的异常色散与形变。
