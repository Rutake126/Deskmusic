# Apple Music 风格方形封面模式：AI Agent 开发提示词

> 文档版本：v1.0  
> 日期：2026-11-11  
> 项目：DeskMusic Android / Jetpack Compose  目标：在“设置 → 色彩模式”中增加一个开关，控制全屏播放器和迷你播放栏是否使用 Apple Music 风格的圆角方形专辑封面。

---

## 1. 任务目标

请在 DeskMusic 中实现一个用户可配置的封面显示模式：

- 开关入口放在现有设置页的 **“色彩模式”** 分组中。
- 建议标题：`Apple Music 风格封面`。
- 建议副标题：`使用圆角方形专辑封面，应用于播放器和迷你播放栏`。
- 开启后：
  - 全屏播放器显示圆角方形专辑封面。
  - 迷你播放栏显示圆角方形封面。
- 关闭后：
  - 保持现有默认封面表现。
  - 不改变已有播放、队列、歌词、动态背景和专辑色彩提取逻辑。
- 设置必须持久化，重启 App 后保持用户选择。
- 设置变化后立即生效，不需要重启播放器或 App。

默认值建议为 `false`，以保证升级后不改变已有用户的视觉习惯。

本任务只实现封面形状/呈现模式，不复制 Apple Music 的 Logo、字体、专有图标或其他受版权保护的视觉资产。

---

## 2. 当前项目上下文

先阅读以下文件，不要直接修改代码：

```text
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\theme\AppThemeSettings.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\settings\SettingsScreen.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\components\MiniPlayer.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\player\PlayerScreen.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\components\AlbumArtVinyl.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\player\PlayerUiState.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\settings\components\SettingsSwitchItem.kt
E:\2025\Deskmusic-main\app\src\main\java\com\deckmusic\app\ui\settings\components\SettingsContainer.kt
```

现有项目已经具备：

- Jetpack Compose UI。
- `AppThemeSettings` 和 `ThemeSettingsStore`。
- 设置页中的“色彩模式”分组。
- `MiniPlayer` 迷你播放器。
- `PlayerScreen` 全屏播放器。
- `AlbumArtVinyl` 黑胶封面组件。
- Coil `SubcomposeAsyncImage` 封面加载。
- 已有圆角封面和圆形占位图的部分实现。

不要新建第二套设置存储系统、第二套播放器状态系统或第二套封面加载系统。

---

## 3. 视觉定义

### 3.1 开启状态下的方形封面

目标不是简单把圆形改成正方形，而是建立统一的 Apple Music 风格封面组件：

- 封面比例固定为 1:1。
- 使用 `RoundedCornerShape`，不能使用 `CircleShape`。
- 圆角应为封面尺寸的约 12%~15%，但需要设置上下限。
- 推荐尺寸参数：
  - 全屏播放器：`cornerRadius = 22.dp ~ 28.dp`，根据屏幕尺寸适配。
  - 迷你播放栏：`cornerRadius = 10.dp ~ 12.dp`。
- 圆角半径不能写死在多个组件中，应集中定义为设计 token。
- 封面使用 `ContentScale.Crop`，保证无变形、无留白。
- 图片、加载占位、错误占位必须使用相同的 shape，不能出现图片是圆角但占位是方角的闪烁。
- 如果有边框、阴影或玻璃效果，边框和阴影也必须遵循相同圆角。
- 不要添加厚重阴影，不要使用圆形光盘、唱针或黑胶装饰。

建议视觉 token：

```kotlin
object AlbumArtShapeTokens {
    val FullPlayerCornerRadius = 24.dp
    val MiniPlayerCornerRadius = 12.dp
    val FullPlayerElevation = 0.dp
    val MiniPlayerElevation = 0.dp
}
```

如果项目已经有尺寸资源系统，应优先将参数放进 `dimens.xml` 或现有 token 文件，而不是再创建重复 token。

### 3.2 关闭状态

关闭时必须保留当前行为：

- 全屏播放器继续显示原有黑胶/封面模式。
- 迷你播放栏继续使用当前实现。
- 不删除 `AlbumArtVinyl`。
- 不改变动态背景取色的输入封面。
- 不改变封面 URL、缓存 key、加载策略和占位图语义。

### 3.3 全屏播放器的切换

全屏播放器当前文档/注释中使用了：

```text
AlbumArtVinyl large + withTonearm = true
```

开启新模式后，推荐使用以下行为：

```text
if (appleMusicStyleCoverEnabled) {
    AppleMusicSquareArtwork(...)
} else {
    AlbumArtVinyl(...)
}
```

不要把方形封面强行塞进 `AlbumArtVinyl` 内部，避免让黑胶组件同时承担两种互相冲突的视觉模式。

建议新建一个轻量、可复用的组件，例如：

```text
app/src/main/java/com/deckmusic/app/ui/components/SquareAlbumArtwork.kt
```

组件职责只包括：

- 加载图片。
- 绘制方形比例。
- 应用圆角 shape。
- 加载中占位。
- 加载失败占位。
- 无障碍 contentDescription。
- 可选的内容进入动画。

组件不要负责：

- 播放状态。
- 动态背景取色。
- 收藏状态。
- 队列操作。
- 设置读取。

---

## 4. 设置数据层改造

### 4.1 `AppThemeSettings.kt`

在 `AppThemeSettings` 中增加字段：

```kotlin
val appleMusicStyleCoverEnabled: Boolean = false
```

字段命名必须清晰表达“这是封面显示模式”，不要命名为：

```text
squareMode
roundedMode
appleMode
coverStyle1
```

推荐命名：

```text
appleMusicStyleCoverEnabled
```

如果项目希望避免品牌命名，也可以使用：

```text
roundedSquareArtworkEnabled
```

但整个项目必须统一一种命名。

### 4.2 `ThemeSettingsStore`

增加 SharedPreferences key：

```kotlin
const val KEY_APPLE_MUSIC_STYLE_COVER = "apple_music_style_cover"
```

增加更新方法：

```kotlin
fun setAppleMusicStyleCoverEnabled(enabled: Boolean) {
    update { copy(appleMusicStyleCoverEnabled = enabled) }
}
```

在 `update()` 中持久化：

```kotlin
.putBoolean(KEY_APPLE_MUSIC_STYLE_COVER, next.appleMusicStyleCoverEnabled)
```

在 `readSettings()` 中读取：

```kotlin
appleMusicStyleCoverEnabled = preferences.getBoolean(
    KEY_APPLE_MUSIC_STYLE_COVER,
    false,
)
```

兼容要求：

- 老版本没有该 key 时必须读取为 `false`。
- 不得修改现有 key 的含义。
- 不得因为新增字段触发已有主题色重置。
- 不得把该字段写进播放器临时状态；它是全局主题/外观设置。

---

## 5. 设置页改造

### 5.1 放置位置

在 `SettingsScreen.kt` 当前“色彩模式”分组中，紧接在“跟随壁纸”或相关颜色模式开关之后增加：

```kotlin
SettingsSwitchCard(
    title = "Apple Music 风格封面",
    subtitle = "使用圆角方形专辑封面，应用于播放器和迷你播放栏",
    checked = themeSettings.appleMusicStyleCoverEnabled,
    onCheckedChange = onAppleMusicStyleCoverChange,
)
```

`SettingsScreen` 增加回调参数：

```kotlin
onAppleMusicStyleCoverChange: (Boolean) -> Unit,
```

然后沿着现有调用链传递到 `ThemeSettingsStore.setAppleMusicStyleCoverEnabled()`。

不要在 `SettingsScreen` 内部直接创建 `ThemeSettingsStore`，也不要直接操作 SharedPreferences。设置页只负责展示和回调。

### 5.2 设置交互

- 点击整行和 Switch 都可以切换，遵循现有 `SettingsSwitchCard` 行为。
- 切换后立即反馈，不弹确认框。
- 切换时不影响当前歌曲播放。
- 从设置页返回播放器时，封面形状应已经更新。
- 若播放器仍在屏幕上，设置变化也应该通过状态流触发重组。

### 5.3 文案要求

中文文案建议：

```text
标题：Apple Music 风格封面
副标题：使用圆角方形专辑封面，应用于播放器和迷你播放栏
```

如果产品不希望在 UI 中使用 Apple Music 商标，可改为：

```text
标题：圆角方形封面
副标题：在播放器和迷你播放栏中使用方形专辑封面
```

---

## 6. 状态传递方案

优先使用现有的 `AppThemeSettings` 状态流，避免把设置复制到 `PlayerUiState`。

推荐链路：

```text
ThemeSettingsStore.settings
        -> App 根主题/导航层
        -> SettingsScreen 展示
        -> MainContent / PlayerScreen / MiniPlayer
        -> appleMusicStyleCoverEnabled
```

如果当前 `MiniPlayer` 和 `PlayerScreen` 无法直接拿到 `AppThemeSettings`，有两种方案：

### 方案 A：通过上层参数传递（优先）

```kotlin
MiniPlayer(
    state = state,
    appleMusicStyleCoverEnabled = themeSettings.appleMusicStyleCoverEnabled,
)
```

```kotlin
PlayerScreen(
    appleMusicStyleCoverEnabled = themeSettings.appleMusicStyleCoverEnabled,
)
```

优点：依赖明确、容易测试。

### 方案 B：通过 CompositionLocal

仅当当前应用已经使用 CompositionLocal 管理全局主题设置时采用。不要为了这个功能新建一个全局单例或静态变量。

无论采用哪种方案，必须保证：

- 设置单一来源。
- `MiniPlayer` 和 `PlayerScreen` 读取同一个值。
- 切换后不需要重启 Activity。
- 预览和测试可以显式传入开关状态。

---

## 7. 组件实现要求

### 7.1 新建 `SquareAlbumArtwork`

推荐 API：

```kotlin
@Composable
fun SquareAlbumArtwork(
    albumArtUri: Uri?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp,
    placeholderBackground: Color = MaterialTheme.colorScheme.surfaceVariant,
    placeholderForeground: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentScale: ContentScale = ContentScale.Crop,
)
```

实现要求：

1. 外层 `Box` 使用 `aspectRatio(1f)`，除非调用方已经明确传入固定尺寸。
2. 外层统一 `.clip(RoundedCornerShape(cornerRadius))`。
3. 图片、loading、error、empty 都在同一个 clipped container 内绘制。
4. `SubcomposeAsyncImage` 继续复用现有 Coil 配置。
5. 图片 URI 为 null 时显示现有音乐符号占位。
6. 不要在组件中读取主题设置；形状由调用方决定。
7. `cornerRadius` 需要限制在合理范围，避免传入超过半边的值。
8. 图片切换时不要先显示白色背景；优先保持当前图片，或者使用主题色占位。
9. 不要使用 `CircleShape`。

### 7.2 全屏封面尺寸

在 `PlayerScreen` 中：

- 保留当前播放器整体布局和可用空间计算。
- 方形封面必须保持 1:1。
- 不要因为圆角封面增加固定高度，导致标题、进度条或控制按钮被挤出屏幕。
- 小屏设备、横屏设备、平板设备必须使用现有 `maxWidth` 和尺寸约束。
- 如果原黑胶组件有旋转动画，方形封面模式下不要旋转专辑封面。
- 不显示唱针、唱片沟槽、中心圆孔等黑胶装饰。
- 封面切换可使用淡入/交叉淡化，但不要增加明显缩放弹跳。

### 7.3 迷你播放栏

当前 `MiniPlayer.kt` 已经存在 `thumbnailShape` 和 `SubcomposeAsyncImage`。改造要求：

- 开启模式：将封面 shape 固定为圆角方形。
- 关闭模式：保持现有 `thumbnailShape` 行为。
- 进度条、玻璃容器、按钮位置和点击区域不变。
- 封面仍然保持当前尺寸，不要为了方形而改变迷你播放栏高度。
- 圆角封面不能被 Prismal 玻璃背景覆盖或裁剪错误。
- 封面边缘不能出现黑色圆洞、白边或未裁剪的直角。
- 占位图和错误图也必须使用圆角方形。

建议：

```kotlin
val thumbnailShape = if (appleMusicStyleCoverEnabled) {
    RoundedCornerShape(12.dp)
} else {
    existingThumbnailShape
}
```

但不要直接在多个地方重复这个判断；应由统一的封面组件或 token 提供。

---

## 8. 与动态背景取色的关系

本功能只改变封面视觉形状，不改变背景取色逻辑：

- 取色输入仍然使用原始专辑封面 Bitmap。
- 圆角裁剪只发生在 UI 绘制阶段。
- 不要把带圆角透明区域的截图传给 Palette。
- 不要因为开启方形封面而重新计算主题颜色。
- 动态背景主题仍由 `PlayerThemeGenerator` 和 `PlayerDynamicTheme` 负责。
- 主题开关切换不应清空封面颜色缓存。

如果方形封面模式下需要增加轻微边缘层次，使用当前播放器主题中的 `surface` 或 `controlTint`，不要重新提取第二套颜色。

---

## 9. 动画要求

设置切换时：

- 不要重建播放器状态。
- 不要重新加载图片资源。
- 不要让封面闪白。
- 允许使用 180~240ms 的 shape/clip 过渡，但 Compose 中 shape 动画实现复杂时可以直接瞬时切换。
- 图片本身不应旋转或缩放跳动。
- 如果使用 `AnimatedContent`，必须设置稳定 key，并避免导致播放按钮、进度条和文本一起重新进入动画。

推荐优先级：

1. 先保证形状正确和状态稳定。
2. 再添加轻量淡入或圆角过渡。
3. 不要为了动画引入新的动画框架。

---

## 10. 测试要求

### 10.1 设置持久化测试

必须覆盖：

```text
首次安装默认 false
开启后 settings 流发出 true
关闭后 settings 流发出 false
重建 ThemeSettingsStore 后仍能读取之前的值
旧版本没有 key 时读取 false
```

### 10.2 组件测试

至少覆盖：

- 有效封面 URI 显示图片。
- URI 为 null 显示占位。
- 加载失败显示占位。
- 开启模式使用 `RoundedCornerShape`。
- 关闭模式保留旧 shape。
- 图片容器比例为 1:1。
- contentDescription 正确传递。

### 10.3 UI 回归测试

至少验证：

- 设置页“色彩模式”中出现新开关。
- 开关状态与持久化值一致。
- 全屏播放器开启时显示方形圆角封面。
- 全屏播放器关闭时显示现有黑胶封面。
- 迷你播放栏开启时显示方形圆角封面。
- 迷你播放栏关闭时保持原样。
- 切换歌曲后封面 shape 不丢失。
- 无封面、加载失败、快速切歌不出现直角或白色闪帧。
- 播放、暂停、上一曲、下一曲、打开队列等行为不受影响。

### 10.4 设备矩阵

至少检查：

- 小屏手机。
- 大屏手机。
- 横屏。
- 平板或宽屏窗口。
- 深色主题。
- 浅色主题。
- 动态背景开启。
- 动态背景关闭。
。

---

## 11. 不允许的实现方式

不要：

- 新建第二个 `ThemeSettingsStore`。
- 把开关状态写进 `PlayerUiState` 并由播放器自行保存。
- 在 `MiniPlayer` 和 `PlayerScreen` 中分别创建 SharedPreferences。
- 删除或破坏 `AlbumArtVinyl`。
- 把所有封面全局改成圆角方形，除非调用方明确使用该模式。
- 把封面裁成圆形后再套圆角。
- 修改封面 URL 或缓存 key。
- 在每个 `SubcomposeAsyncImage` 调用点重复实现 loading/error 占位。
- 用白色背景作为加载过渡背景。
- 为了这个开关引入新的图片加载库。
- 把圆角值散落成多个魔法数字。
- 让设置页直接依赖播放器内部状态。
- 只修改图片本身，不修改占位图、错误图和外层裁剪容器。

---

## 12. 推荐实施顺序

### Phase 0：基线确认

1. 阅读并理解上述文件。
2. 运行：

```powershell
./gradlew test
./gradlew assembleDebug
```

3. 记录当前：
   - 全屏播放器封面样式。
   - 迷你播放栏封面样式。
   - 设置页色彩模式布局。
   - ThemeSettingsStore 的调用链。
4. 不修改业务逻辑。

### Phase 1：设置存储

1. 在 `AppThemeSettings` 添加字段。
2. 在 `ThemeSettingsStore` 添加 key、读取和更新方法。
3. 补充默认值和持久化测试。
4. 编译验证。

### Phase 2：设置页接入

1. 为 `SettingsScreen` 增加回调参数。
2. 在“色彩模式”分组中添加开关。
3. 在上层调用处接入 `ThemeSettingsStore`。
4. 验证设置变化能实时反映到状态流。

### Phase 3：可复用方形封面组件

1. 新建 `SquareAlbumArtwork.kt`。
2. 统一加载、错误、空状态和 shape。
3. 增加组件预览或测试。
4. 暂时只在一个调用点替换，确认视觉正确。

### Phase 4：接入全屏播放器

1. 在 `PlayerScreen` 接收开关状态。
2. 开启时显示方形封面。
3. 关闭时保持 `AlbumArtVinyl`。
4. 确认布局、滚动、进度和播放控制不变。

### Phase 5：接入迷你播放栏

1. 在 `MiniPlayer` 接收同一个开关状态。
2. 开启时复用方形封面组件或统一 shape token。
3. 保持迷你播放栏高度、按钮和进度条不变。
4. 检查 Prismal 玻璃裁剪和边缘效果。

### Phase 6：回归和视觉验收

1. 运行完整测试。
2. 构建 debug APK。
3. 在真实设备上切换开关并反复进入/退出全屏播放器。
4. 测试快速切歌、无封面、加载失败和深浅色主题。
5. 记录截图和未解决问题。

---

## 13. 验收标准

功能完成必须同时满足：

- [ ] 设置页“色彩模式”出现新开关。
- [ ] 新开关默认关闭。
- [ ] 开关状态可以持久化。
- [ ] 开关变化立即生效。
- [ ] 全屏播放器开启时显示 1:1 圆角方形封面。
- [ ] 全屏播放器关闭时保留现有黑胶模式。
- [ ] 迷你播放栏开启时显示圆角方形封面。
- [ ] 迷你播放栏关闭时保持现有样式。
- [ ] 图片、加载、失败、空状态的圆角一致。
- [ ] 全屏和迷你播放栏使用统一设计参数。
- [ ] 不影响动态背景取色。
- [ ] 不影响播放和队列功能。
- [ ] 不出现白色闪屏、直角占位、黑色圆洞或裁剪断层。
- [ ] `./gradlew test` 通过。
- [ ] `./gradlew assembleDebug` 通过。

---

## 14. 可直接发送给后续 AI agent 的执行提示词

```text
你正在修改 E:\2025\Deskmusic-main 中的 DeskMusic Android 项目。

目标：在“设置 -> 色彩模式”中新增一个默认关闭的“Apple Music 风格封面”开关。开启后，全屏播放器和迷你播放栏都使用 1:1 的圆角方形专辑封面；关闭后保持当前视觉行为。全屏播放器关闭时必须继续使用现有 AlbumArtVinyl 黑胶模式。

开始前必须先阅读：
- app/src/main/java/com/deckmusic/app/ui/theme/AppThemeSettings.kt
- app/src/main/java/com/deckmusic/app/ui/settings/SettingsScreen.kt
- app/src/main/java/com/deckmusic/app/ui/components/MiniPlayer.kt
- app/src/main/java/com/deckmusic/app/ui/player/PlayerScreen.kt
- app/src/main/java/com/deckmusic/app/ui/components/AlbumArtVinyl.kt
- app/src/main/java/com/deckmusic/app/ui/settings/components/SettingsSwitchItem.kt
- app/src/main/java/com/deckmusic/app/ui/settings/components/SettingsContainer.kt

必须遵守：
1. 不新建第二套设置存储，不在播放器内部直接读写 SharedPreferences。
2. 在 AppThemeSettings 增加 appleMusicStyleCoverEnabled:Boolean = false。
3. 在 ThemeSettingsStore 增加对应 key、读取和 set 方法，并保持旧版本兼容。
4. 在 SettingsScreen 的“色彩模式”分组增加开关，使用现有 SettingsSwitchCard 样式。
5. 新建可复用的 SquareAlbumArtwork 组件，统一处理图片、加载、错误、空状态和 RoundedCornerShape。
6. 圆角尺寸集中管理，不能在多个组件中散落魔法数字；全屏建议 24.dp，迷你播放栏建议 12.dp，但先检查项目现有尺寸 token。
7. 开启时全屏播放器使用方形封面，关闭时保留 AlbumArtVinyl；不要删除黑胶组件。
8. 开启时 MiniPlayer 使用相同的方形圆角封面，关闭时保持旧 shape 和布局。
9. 不修改封面 URI、Coil 配置、缓存 key、动态背景取色和播放状态。
10. 不改变迷你播放栏高度、控制按钮、进度条、队列入口和点击行为。
11. 不使用 CircleShape；图片、loading、error、placeholder 必须使用同一个圆角裁剪容器。
12. 不出现白色加载闪帧、直角占位、黑色圆洞或 Prismal 玻璃裁剪断层。
13. 设置变化必须实时生效，不需要重启 App 或播放器。
14. 为设置持久化、新组件和关键 UI 行为增加测试。
15. 按 Phase 0 到 Phase 6 顺序执行，每个阶段完成后运行 ./gradlew test 和 ./gradlew assembleDebug。
16. 不要顺手重构无关代码，不要覆盖工作区已有的未提交修改。

每个阶段结束时汇报：
- 修改的绝对文件路径；
- 新增/修改的状态链路；
- 方形封面的尺寸和圆角参数；
- 测试与构建结果；
- 尚未解决的视觉或兼容性风险。
```

---

## 15. 设计原则总结

这个功能的核心不是简单地把圆形换成方形，而是：

> 用一个全局可持久化的外观设置，控制播放器中所有专辑封面的几何语言；图片、占位图、错误图、阴影和容器裁剪必须保持一致，同时不破坏原有黑胶模式和动态背景系统。

优先保证状态链路清晰、形状一致、布局稳定，再考虑圆角动画和细节装饰。

