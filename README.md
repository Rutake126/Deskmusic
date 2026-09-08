# Deckmusic

> **致谢**：
> 本项目的开发离不开开源社区的灵感与技术积累，在此特别致谢以下优秀的开源项目：
> - [FuoEvolve](https://github.com/feeluown/FuoEvolve)：提供了优秀的在线音源接口契约设计与加解密参考。
> - [NeriPlayer](https://github.com/cwuom/NeriPlayer)：提供了精致优雅的播放器交互体验与架构设计参考。

Deckmusic 是一款 Android 本地音乐播放器，使用 Kotlin、Jetpack Compose、Media3、Room、DataStore 与 Hilt 构建。它聚焦本地音乐扫描、沉浸式播放、歌词匹配和 Material You 风格的个性化设置。

注：还有一些小Bug没有修复和功能暂时没有做好，目前算是基本能用。

## 功能亮点

- 本地音乐库扫描，支持歌曲、专辑、文件夹、艺术家等分类浏览。
- 迷你播放器与全屏播放器联动，支持播放队列、上一曲、下一曲、循环与随机播放。
- 黑胶风格封面展示、播放进度拖动、睡眠定时和歌词导入。
- 歌词来源管理，支持 LRCLIB、网易云匹配和 QQ 音乐匹配的候选版本选择。
- 主题、主色调、Monet 动态取色、锁屏和通知栏样式设置。


## 构建与打包

- **打包 Release 标准版（推荐，约 3.17 MB）**：
  ```powershell
  .\gradlew.bat assembleRelease
  ```
  生成的 APK 位于：`app/build/outputs/apk/release/app-release.apk`


## 技术栈

- Kotlin
- Jetpack Compose + Material 3
- Android Media3
- Hilt
- Room
- DataStore
- Coil
- AndroidX Palette
