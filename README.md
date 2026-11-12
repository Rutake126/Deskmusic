# Deckmusic

> **致谢**：
> 本项目的开发离不开开源社区的灵感与技术积累，在此特别致谢以下优秀的开源项目：
> - [PrismalAGSL](https://github.com/styropyr0/PrismalAGSL)：Jetpack Compose 的液体玻璃——在旧版安卓上支持背景采样、模糊、边缘折射、镜面高光和交互式玻璃控制，并可自动降解。
> - [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)：提供了精致的液态玻璃材质物理交互与凸透镜折射渲染参考。
> - [FuoEvolve](https://github.com/feeluown/FuoEvolve)：提供了优秀的在线音源接口契约设计与加解密参考。
> - [NeriPlayer](https://github.com/cwuom/NeriPlayer)：提供了精致优雅的播放器交互体验与架构设计参考。

Deckmusic 是一款现代风格的 Android 本地音乐播放器，使用 Kotlin、Jetpack Compose、Media3、Room、DataStore 与 Hilt 构建。它聚焦本地音乐扫描、沉浸式黑胶播放、歌词匹配、Prismal 液态玻璃质感交互和高度模块化的个性化设置。

## 功能亮点

- **本地音乐库扫描**：支持歌曲、专辑、文件夹、艺术家等分类浏览与快速定位。
- **Prismal 液态玻璃交互**：底部导航栏采用高保真液态玻璃折射材质，具备物理阻尼拖拽与高光动态反馈。
- **沉浸式播放体验**：迷你播放器与全屏播放器无缝联动，支持黑胶唱片旋转封面、播放进度精准控制、睡眠定时与波形交互。
- **多样化封面与背景模式**：全屏播放器与迷你播放栏支持经典黑胶唱片与 1:1 圆角方形封面自由切换；背景风格新增 220% 级深度高斯模糊背景模式与低对比度沉浸式环境渐变，并配有自适应前景对比度保护层。
- **歌词同步与匹配**：支持本地歌词解析、LRCLIB 开放数据库与 QQ 音乐平台在线同步歌词。
- **全新模块化设置中心**：二级分类卡片式设计；规范组件 `DeskSwitch` 解决原生开关跳变缺陷（默认优雅灰色，开启对齐科技蓝）；QQ 音乐登录账号直观显示。
- **个性化视觉体系**：支持浅色/深色主题、强调色自定义、Material You / Monet 动态取色、锁屏控制及系统通知栏样式自适应。

## 下载体验

- 可以在 GitHub 的 [Releases 发行页面](https://github.com/Rutake126/Deskmusic/releases) 下载最新发布的开箱即用安装包：[`Deckmusic-v0.1.2.apk`](https://github.com/Rutake126/Deskmusic/releases/latest)。
- 最低兼容：Android 8.0 (API 26) 及以上版本。

## 构建与打包

- **打包 Release 标准版（推荐，约 4.27 MB）**：
  ```powershell
  .\gradlew.bat assembleRelease
  ```
  生成的 APK 位于：`app/build/outputs/apk/release/app-release.apk`

- **执行单元测试**：
  ```powershell
  .\gradlew.bat testDebugUnitTest
  ```

## 技术栈

- Kotlin 2.2 + Kotlin Compose Compiler Plugin
- Jetpack Compose + Material 3 (BOM 2025.10)
- Prismal (液态玻璃物理折射渲染引擎)
- Android Media3 (ExoPlayer)
- Hilt (依赖注入)
- Room (本地元数据存储)
- DataStore (键值与状态持久化)
- Coil (图片加载与黑胶封面渲染)
- AndroidX Palette (封面动态提取调色)
