# Deckmusic

![Deckmusic store showcase](docs/store-showcase.svg)

Deckmusic 是一款 Android 本地音乐播放器，使用 Kotlin、Jetpack Compose、Media3、Room、DataStore 与 Hilt 构建。它聚焦本地音乐扫描、沉浸式播放、歌词匹配和 Material You 风格的个性化设置。

## 功能亮点

- 本地音乐库扫描，支持歌曲、专辑、文件夹、艺术家等分类浏览。
- 迷你播放器与全屏播放器联动，支持播放队列、上一曲、下一曲、循环与随机播放。
- 黑胶风格封面展示、播放进度拖动、睡眠定时和歌词导入。
- 歌词来源管理，支持 LRCLIB、网易云匹配和 QQ 音乐匹配的候选版本选择。
- 主题、主色调、Monet 动态取色、锁屏和通知栏样式设置。

## 源码范围

本仓库应提交的源码主要包括：

- `app/src/main/java`：Kotlin 应用代码。
- `app/src/main/res`：Android 资源、图标、文案和主题配置。
- `app/build.gradle.kts`、`build.gradle.kts`、`settings.gradle.kts`、`gradle.properties`：Gradle 构建配置。
- `gradle/wrapper`、`gradlew`、`gradlew.bat`：Gradle Wrapper。
- `gradle/libs.versions.toml`：依赖版本目录。
- `docs/store-showcase.svg`：README 使用的商店风格展示图。

以下内容属于本地环境或构建产物，不应上传：

- `.gradle/`、`build/`、`app/build/`
- `.idea/`、`*.iml`
- `local.properties`
- `window*.xml`
- keystore、captures、native build 缓存等本地文件

## 构建

```powershell
.\gradlew.bat assembleDebug
```

生成的 APK 位于：

```text
app/build/outputs/apk/debug/
```

## 技术栈

- Kotlin
- Jetpack Compose + Material 3
- Android Media3
- Hilt
- Room
- DataStore
- Coil
- AndroidX Palette
