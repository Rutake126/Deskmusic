# Deckmusic APK 打包与瘦身构建方案指南

本文档详细说明 Deckmusic 项目的 APK 打包流程、体积优化原理、构建配置以及相关命令。

---

## 1. 版本对比与瘦身体积指标

| 构建类型 | 代码与资源裁剪 (R8) | 签名状态 | 安装包体积 | 主要用途 |
| :--- | :--- | :--- | :--- | :--- |
| **Debug 开发版** | ❌ 未启用 (`minifyEnabled = false`) | Debug 签名 | **~22.4 MB** | 日常编码、断点排错、极速增量编译 |
| **Release 标准版 (推荐)** | ✅ **已启用 (`isMinifyEnabled = true`, `isShrinkResources = true`)** | **自动签名** | **~3.17 MB** | **正式发布、真机安装、极致轻量分发** |

> **体积缩减幅度**：从 22.4 MB 骤降至 **3.17 MB**（瘦身 **85.8%**）。

---

## 2. 为什么会有 20MB+ 到 3MB 的差异？

### 2.1 Debug 包偏大的原因
1. **调试符号完整保留**：包含全量 Java/Kotlin 调试行号表、变量名元数据。
2. **现代 Jetpack 库全量打包**：项目使用了 Jetpack Compose (BOM 2024.06.00)、Material 3、Media3 ExoPlayer、Coroutines、Room、Hilt 等库。Debug 模式不进行 Tree-shaking，库中包含的数千个未使用的类、扩展图标均被原样打入 DEX 中。

### 2.2 Release 瘦身的核心技术
1. **R8 深度死代码剥离（Dead Code Elimination & Tree-shaking）**：静态分析代码调用链，彻底剔除所有未调用的类、方法和属性。
2. **资源压缩（Resource Shrinking）**：自动移除项目中未被代码引用的 `drawable`、`layout`、`values` 等静态资源。
3. **类名与方法名混淆短化**：将长包名、类名压缩为 1~2 个字符，大幅缩小 `classes.dex` 尺寸。

---

## 3. 构建配置说明

项目构建配置位于 [`app/build.gradle.kts`](file:///e:/2025/Deskmusic-main/app/build.gradle.kts)：

```kotlin
android {
    ...
    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true          // 开启 R8 代码混淆与裁剪
            isShrinkResources = true        // 开启无用资源精简
            signingConfig = signingConfigs.getByName("debug") // 默认附带通用签名，可直接安装
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}
```

### ProGuard 混淆规则保障
配置文件位于 [`app/proguard-rules.pro`](file:///e:/2025/Deskmusic-main/app/proguard-rules.pro)，确保依赖注入与后台媒体服务在混淆后正常运行：

```proguard
# 保护 Hilt 依赖注入类
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }

# 保护 Media3 媒体会话与播放器回调
-keep class androidx.media3.session.** { *; }
```

---

## 4. 常用打包命令

在项目根目录下打开终端（PowerShell 或 CMD），运行以下命令：

### 4.1 打包 Release 标准精简版 APK（推荐）
```powershell
# 执行打包
./gradlew assembleRelease

# 生成文件位置
app/build/outputs/apk/release/app-release.apk (约 3.17 MB)
```

### 4.2 打包 Debug 调试版 APK
```powershell
# 执行打包
./gradlew assembleDebug

# 生成文件位置
app/build/outputs/apk/debug/app-debug.apk (约 22.4 MB)
```

### 4.3 执行项目完整单元测试
```powershell
./gradlew testDebugUnitTest
```

### 4.4 清理构建缓存（如遇异常时）
```powershell
./gradlew clean
```

---

## 5. 产物交付与安装说明

1. **项目根目录快速访问产物**：
   - [`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（即 3.17 MB 的标准版 APK）。
2. **系统兼容性**：
   - 最低兼容：Android 8.0 (API 26)
   - 目标适配：Android 14 (API 34)
   - 架构支持：全架构通用包（arm64-v8a / armeabi-v7a / x86 / x86_64）。
3. **安装方式**：
   - 通过 USB 数据线、微信/QQ 发送至手机后直接点击安装。
   - 或通过 ADB 命令行直接安装：
     ```powershell
     adb install -r Deckmusic-v0.1.0.apk
     ```
