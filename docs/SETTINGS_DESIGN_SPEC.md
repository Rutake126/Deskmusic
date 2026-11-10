# Deckmusic 设置界面设计规范

> Version: v1.0  
> Product: Deckmusic  
> Platform: Android  
> UI Framework: Material 3  
> Design Language: Material You / Monet + Deckmusic Music UI  
> Document Type: UI/UX Design Specification  
> Target: Cursor / Claude Code / Codex / Android Developer

---

# 1. 设计目标

Deckmusic 是一个以**本地音乐库为核心，同时整合多平台在线音源、歌词和高级播放能力**的第三方音乐客户端。

设置页面不能做成传统 Android 系统设置的复制品，也不能做成“开发者工具箱”。

核心目标：

1. 普通用户能够快速找到常用设置。
2. 高级用户可以获得完整的音频、音源、缓存和诊断能力。
3. 设置页面保持 Material 3 的一致性。
4. 与 Deckmusic 主界面的视觉语言保持统一。
5. 尽可能减少视觉噪音。
6. 不让 Cookie、VKey、Debug、Commit SHA 等技术信息干扰普通用户。
7. 所有设置项都应该有明确的用户心理模型。
8. 一级页面提供当前状态摘要，减少用户进入二级页面的次数。

---

# 2. 核心设计原则

## 2.1 不做传统 PreferenceScreen

禁止大量使用：

- 横向 Divider
- 密集的小字号
- 每一项都放 Icon
- 每一项都使用 Switch
- 大量纯文字列表
- 黑色阴影 Card
- 多层嵌套 Card

推荐：

- Material 3 Surface
- Surface Container
- 大留白
- 20dp 圆角
- Section Header
- 状态摘要
- Trailing Chevron
- Material 3 Switch
- Bottom Sheet
- Dialog
- Slider

---

# 3. 一级设置结构

最终设置页面结构：

```text
设置

├── 账户与音源
│   ├── 音源平台
│   ├── 歌词服务
│   └── 凭证管理
│
├── 播放
│   ├── 音频输出
│   │   ├── 原始采样率输出
│   │   └── 系统音效
│   │
│   ├── 播放行为
│   │   ├── 无缝播放
│   │   ├── 交叉淡化
│   │   └── 播放结束行为
│   │
│   └── 播放队列
│
├── 音乐库
│   ├── 自动扫描
│   ├── 扫描目录
│   ├── 扫描过滤
│   ├── 存储权限
│   └── 立即扫描
│
├── 网络与解析
│   ├── 网络连接
│   ├── 代理
│   ├── 解析策略
│   └── 失败重试
│
├── 存储与缓存
│   ├── 音频缓存
│   ├── 歌词缓存
│   ├── 封面缓存
│   └── 清理缓存
│
├── 外观
│   ├── 主题模式
│   ├── 动态颜色
│   ├── 主题色来源
│   └── 播放器外观
│
├── 通知与锁屏
│   ├── 锁屏播放器
│   ├── 通知样式
│   └── 通知权限
│
├── 高级
│   ├── 实验性功能
│   ├── 调试日志
│   ├── 诊断信息
│   └── 构建信息
│
└── 关于
    ├── Deckmusic
    ├── 版本
    ├── GitHub
    ├── 开源协议
    └── 检查更新
```

---

# 4. 一级设置页面

## 4.1 页面结构

使用 Edge-to-edge。

顶部不使用传统 Toolbar 高度。

推荐：

```text
┌─────────────────────────────────┐
│                                 │
│  设置                           │
│                                 │
│  账户与音源                     │
│                                 │
│  ╭───────────────────────────╮  │
│  │ 音源平台              ›   │  │
│  │ 4 个平台 · 2 个已登录     │  │
│  │                           │  │
│  │ 歌词服务              ›   │  │
│  │ LRCLIB → 网易云 → QQ      │  │
│  │                           │  │
│  │ 凭证管理              ›   │  │
│  │ 管理登录凭证              │  │
│  ╰───────────────────────────╯  │
│                                 │
│  播放                           │
│                                 │
│  ╭───────────────────────────╮  │
│  │ 原始采样率输出        ●   │  │
│  │ 尽可能保持原始采样率      │  │
│  │                           │  │
│  │ 系统音效              ›   │  │
│  │ 无                        │  │
│  │                           │  │
│  │ 无缝播放              ●   │  │
│  │                           │  │
│  │ 交叉淡化              ›   │  │
│  │ 6 秒                     │  │
│  ╰───────────────────────────╯  │
└─────────────────────────────────┘
```

---

# 5. 页面 Design Token

## 5.1 页面间距

```text
Screen horizontal padding: 20dp

Page top padding:
32dp ~ 40dp

Section spacing:
28dp

Section title → container:
12dp

Container → container:
24dp ~ 28dp

Container internal padding:
0dp

Setting item horizontal padding:
20dp

Setting item vertical padding:
12dp ~ 16dp
```

---

# 6. Typography

采用 Material 3 Typography。

## 页面标题

```text
fontSize: 32sp
fontWeight: Bold
lineHeight: 40sp
```

例如：

```text
设置
```

---

## Section Header

```text
fontSize: 14sp
fontWeight: Medium
lineHeight: 20sp
```

例如：

```text
账户与音源
```

颜色：

```text
onSurfaceVariant
```

---

## 设置项标题

```text
fontSize: 16sp
fontWeight: Medium
lineHeight: 24sp
```

---

## 设置项副标题

```text
fontSize: 14sp
fontWeight: Regular
lineHeight: 20sp
```

颜色：

```text
onSurfaceVariant
```

---

## 状态文字

```text
fontSize: 13sp
fontWeight: Regular
```

---

# 7. Shape

统一使用 Material 3 Shape。

推荐：

```text
Main Container:
20dp

Secondary Container:
16dp

Dialog:
28dp

Bottom Sheet:
28dp top corners

Button:
20dp

Chip:
8dp ~ 12dp
```

不要使用：

```text
40dp / 50dp / 100dp
```

这种过度胶囊化设计。

---

# 8. Surface

禁止大量使用纯白 Card。

使用 Material 3：

```text
Surface
SurfaceContainer
SurfaceContainerLow
SurfaceContainerHigh
SurfaceContainerHighest
```

一级设置容器：

```text
SurfaceContainer
```

弹窗：

```text
SurfaceContainerHigh
```

页面背景：

```text
Surface
```

---

# 9. Color System

Deckmusic 使用 Android 12+ Monet Dynamic Color。

## 主色

```text
Primary
OnPrimary
PrimaryContainer
OnPrimaryContainer
```

全部从系统 Dynamic Color 获取。

---

## 中性色

```text
Surface
SurfaceContainer
SurfaceContainerLow
SurfaceContainerHigh

OnSurface
OnSurfaceVariant

Outline
OutlineVariant
```

---

## 禁止

禁止：

```text
每个设置分类使用不同颜色
大量渐变
大面积纯黑
大面积纯白
高饱和红蓝绿
彩色 Icon 海洋
```

---

# 10. Icon 规范

一级分类可以使用 Icon。

二级设置默认不使用 Icon。

## 一级 Icon

```text
Size: 24dp
Color: OnSurfaceVariant
```

例如：

```text
账户与音源 → MusicNote
播放 → PlayCircle
音乐库 → LibraryMusic
网络与解析 → Language
存储与缓存 → Storage
外观 → Palette
通知与锁屏 → Notifications
高级 → Tune
关于 → Info
```

不要使用 Emoji 作为最终 UI Icon。

设计稿中的：

```text
🎵
▶️
📚
🌐
```

仅作为文档示意。

实际 UI 使用 Material Symbols / Material Icons。

---

# 11. Setting Row

## 普通 Row

```text
高度：
64dp ~ 72dp

左右：
20dp

标题：
16sp

副标题：
14sp
```

---

## Switch Row

```text
标题
副标题
                         Switch
```

整个 Row 可点击。

不要只有 Switch 本身可以点击。

---

## Navigation Row

```text
标题
副标题
                         ChevronRight
```

整个 Row 可点击。

---

# 12. 状态摘要

一级设置必须尽可能展示当前状态。

例如：

```text
音源平台
4 个平台 · 2 个已登录
```

而不是：

```text
音源平台
```

---

## 状态摘要示例

### 音源平台

```text
4 个平台 · 2 个已登录
```

### 歌词服务

```text
LRCLIB → 网易云 → QQ音乐
```

### 音频输出

```text
44.1 kHz · AudioTrack
```

### 音乐库

```text
1,283 首歌曲 · 124 张专辑
```

### 缓存

```text
1.42 GB
```

---

# 13. 账户与音源

## 页面标题

```text
账户与音源
```

---

## 音源平台

显示：

```text
音源平台
4 个平台 · 2 个已登录
```

进入后：

```text
音源平台

Bilibili
已登录
用户名

YouTube Music
已登录
账号

网易云音乐
未登录

QQ音乐
未登录
```

---

# 14. 音源平台列表

每个平台：

```text
高度：72dp

Logo：
24dp

平台名称：
16sp

状态：
14sp
```

状态：

```text
已登录
未登录
登录异常
```

不使用大面积彩色状态背景。

---

# 15. Bilibili 页面

```text
Bilibili

账户

昵称
UID
登录时间

────────────────

音源

启用 Bilibili
搜索
在线播放
高质量音频

────────────────

登录

重新登录
退出登录
```

高级凭证操作：

```text
导出凭证
粘贴 Cookie
```

放入：

```text
高级 → 凭证管理
```

普通账户页面不要突出 Cookie。

---

# 16. YouTube Music

```text
YouTube Music

账户

账号
登录时间

────────────────

音源

启用
搜索
在线播放
全球曲库

────────────────

登录凭证

重新登录
退出登录
```

---

# 17. 网易云音乐

支持：

```text
扫码登录
网页登录
```

登录后显示：

```text
昵称
UID
VIP 状态
登录时间
```

音源：

```text
搜索
在线播放
高品质音频
收藏同步
歌单同步
```

---

# 18. QQ 音乐

显示：

```text
账号
昵称
QQ / UID
登录时间
```

音源：

```text
标准音质
高品质
无损
```

VKey / MediaMid 等技术字段：

**不得放在普通设置页面。**

放：

```text
高级 → 凭证管理 → QQ 音乐
```

---

# 19. 歌词服务

页面：

```text
歌词服务

歌词来源

自动选择
●

LRCLIB
●

网易云音乐
○

QQ音乐
○
```

建议提供：

```text
歌词搜索顺序
```

例如：

```text
1. LRCLIB
2. 网易云音乐
3. QQ音乐
```

---

## 歌词高级设置

```text
优先逐字歌词
自动匹配不同版本
允许纯文本歌词
```

---

# 20. 凭证管理

这是高风险页面。

顶部显示警告：

```text
凭证管理

登录凭证可能包含 Cookie、Token
或其他会话信息。

请勿将凭证分享给他人。
```

提供：

```text
导出全部凭证
导入凭证
```

---

## 推荐导出流程

```text
导出凭证
        ↓
选择是否加密
        ↓
设置密码
        ↓
deckmusic-credentials.enc
```

默认推荐：

```text
加密导出
```

禁止默认生成裸 Cookie JSON。

---

# 21. 播放

页面：

```text
播放

音频输出

原始采样率输出
尽可能保持音频文件原始采样率

系统音效
使用设备提供的系统音效


播放行为

无缝播放

交叉淡化
6 秒

播放结束行为
播放下一首
```

---

# 22. 原始采样率输出

标题：

```text
原始采样率输出
```

说明：

```text
尽可能保持音频文件的原始采样率。
部分设备或输出设备可能仍进行系统重采样。
```

不要写：

```text
绕过系统重采样
```

作为绝对承诺。

---

# 23. 当前音频输出信息

建议增加：

```text
当前输出
```

进入：

```text
采样率
44.1 kHz

位深
24 bit

输出方式
AudioTrack

输出设备
手机扬声器
```

如果无法获取：

```text
未知
```

不要伪造数据。

---

# 24. 系统音效

标题：

```text
系统音效
```

副标题：

```text
使用设备提供的均衡器和音效。
```

点击后尝试跳转：

```text
Dolby Atmos
Dirac
系统均衡器
厂商音效
```

具体名称根据设备能力动态显示。

---

# 25. 无缝播放

Switch。

副标题：

```text
消除相邻歌曲之间的静音间隙。
```

---

# 26. 交叉淡化

使用 Navigation Row。

```text
交叉淡化
6 秒
```

点击：

Bottom Sheet。

范围：

```text
0 ～ 12 秒
```

Slider：

```text
0s ─────────────── 12s
        ●
```

底部实时显示：

```text
6 秒
```

---

# 27. 播放结束行为

Bottom Sheet：

```text
播放结束行为

○ 停止播放
● 播放下一首
○ 重复当前歌曲
○ 播放队列结束后停止
```

---

# 28. 播放队列

建议：

```text
自动播放下一首
播放结束后移除
重复模式
随机播放
```

如果功能尚未实现，不要提前暴露。

---

# 29. 音乐库

一级摘要：

```text
音乐库
1,283 首歌曲 · 124 张专辑
```

页面：

```text
自动扫描
系统媒体库发生变化时自动更新

扫描目录
所有音乐

扫描过滤
3 条过滤规则

存储权限
已允许

立即扫描
```

---

# 30. 自动扫描

Switch。

副标题：

```text
音乐文件发生变化时自动更新媒体库。
```

---

# 31. 扫描目录

不要使用：

```text
恢复全盘扫描
```

改成：

```text
扫描范围

所有音乐
指定目录
```

指定目录显示：

```text
/ Music
/ Download/Music
```

提供：

```text
添加目录
删除目录
```

---

# 32. 扫描过滤

页面：

```text
扫描过滤

最短歌曲时长
60 秒

最小文件大小
1 MB

忽略系统目录
开启

忽略隐藏文件
开启
```

最短歌曲时长使用 Slider 或数字选择。

---

# 33. 存储权限

状态：

```text
✓ 音乐访问权限
```

如果未授权：

```text
需要访问音乐文件
```

按钮：

```text
授予权限
```

MANAGE_EXTERNAL_STORAGE 不作为默认功能宣传。

只有涉及：

```text
直接删除
重命名
文件管理
```

等功能时才提示需要更高权限。

---

# 34. 立即扫描

使用 Primary Button：

```text
立即扫描
```

点击后显示：

```text
正在扫描音乐…

342 / 1283

发现 17 首新歌曲
```

完成：

```text
扫描完成

新增 17 首
更新 4 首
移除 2 首

完成
```

---

# 35. 网络与解析

页面：

```text
网络与解析

网络连接
自动

代理
跟随系统

解析策略
自动选择

失败重试
2 次
```

---

# 36. 网络连接

提供：

```text
自动
Wi-Fi
移动网络
```

如果没有必要，不建议让用户手动限制网络。

---

# 37. 代理

默认：

```text
跟随系统
```

高级选项：

```text
不使用代理
跟随系统代理
自定义代理
```

自定义：

```text
HTTP
HTTPS
SOCKS5
```

---

# 38. 解析策略

建议：

```text
自动选择
```

高级：

```text
音源优先级

Bilibili
YouTube Music
网易云音乐
QQ音乐
```

支持拖动排序。

---

# 39. 失败重试

提供：

```text
0
1
2
3
5
```

推荐默认：

```text
2 次
```

---

# 40. 存储与缓存

一级摘要：

```text
存储与缓存
1.42 GB
```

页面：

```text
音频缓存
1.2 GB

歌词缓存
32 MB

封面缓存
186 MB

其他
12 MB

────────────────

总计
1.42 GB

清理缓存
```

---

# 41. 缓存清理

点击：

Bottom Sheet。

```text
清理缓存

音频缓存       1.2 GB   □
歌词缓存       32 MB    □
封面缓存       186 MB   □

保留最近播放
☑

[取消]       [清理]
```

不要默认清除所有内容。

---

# 42. 外观

页面：

```text
外观

主题模式
跟随系统

动态颜色
开启

主题色来源
系统动态颜色

播放器外观
默认
```

---

# 43. 主题模式

Bottom Sheet：

```text
主题模式

● 跟随系统
○ 浅色
○ 深色
```

---

# 44. 动态颜色

Switch。

副标题：

```text
使用 Android 系统动态颜色。
```

Android 12 以下：

```text
Android 12 及以上设备可用。
```

---

# 45. 主题色来源

选项：

```text
系统动态颜色
当前歌曲封面
自定义颜色
```

推荐默认：

```text
系统动态颜色
```

---

# 46. 当前歌曲封面取色

如果开启：

```text
当前播放歌曲封面
        ↓
提取主色
        ↓
播放器主题色
```

提供：

```text
动态变化
```

避免颜色每秒变化。

建议只在：

```text
切歌
```

时更新。

---

# 47. 播放器外观

可以预留：

```text
默认
大封面
紧凑
```

如果目前只有一种播放器，不要提前暴露。

---

# 48. 通知与锁屏

页面：

```text
通知与锁屏

锁屏播放器
开启

通知样式
完整

通知权限
已允许
```

---

# 49. 锁屏播放器

Switch。

副标题：

```text
在系统锁屏界面显示播放控制。
```

---

# 50. 通知样式

Bottom Sheet：

```text
通知样式

● 完整
   封面、曲目信息、进度和完整控制

○ 紧凑
   仅显示核心播放控制
```

---

# 51. 通知权限

使用 Navigation Row。

状态：

```text
已允许
```

或者：

```text
需要授权
```

点击：

直接进入系统通知设置。

---

# 52. 高级

页面必须明显降低视觉权重。

顶部：

```text
高级

面向高级用户和问题排查。
```

内容：

```text
实验性功能
调试日志
诊断信息
构建信息
```

---

# 53. 实验性功能

所有实验功能必须显示：

```text
实验性
```

例如：

```text
实验性功能

启用新音频后端
实验性

新的歌词匹配算法
实验性

新的播放器 UI
实验性
```

实验性功能默认关闭。

---

# 54. Debug Logs

页面：

```text
调试日志

● 正在记录

过滤
全部
播放器
网络
音源
歌词

────────────────

21:42:31
Coordinator
Playback started

21:42:32
ExoPlayer
AudioTrack initialized

21:42:33
Bilibili
Resolving media URL...

────────────────

清空日志
导出日志
```

日志字体：

```text
12sp
Monospace
```

普通设置页面不要显示日志。

---

# 55. 诊断信息

提供：

```text
应用版本
Android 版本
设备型号
CPU ABI
播放器引擎
当前音频输出
网络状态
音源状态
```

注意：

不要自动上传。

只允许：

```text
复制
导出
```

---

# 56. 构建信息

开发者信息：

```text
Build Type
Release

Version
0.1.0

Build Number
1

Commit SHA
xxxxxxxx

Build Time
2026-11-02

Architecture
arm64-v8a
```

使用：

```text
12sp Monospace
```

---

# 57. 关于

页面保持极简。

```text
Deckmusic

v0.1.0

一个专注于本地音乐体验的第三方音乐客户端。

────────────────

GitHub
开源许可证
检查更新
```

---

# 58. Logo

如果使用 Deckmusic Logo：

```text
Size:
72dp ~ 96dp
```

不要使用巨大 Logo。

推荐：

```text
Logo

Deckmusic
v0.1.0
```

---

# 59. 开源许可证

显示：

```text
GNU General Public License v3.0
```

进入后显示完整 License。

使用：

```text
Monospace / selectable text
```

或者 WebView / Markdown Viewer。

---

# 60. 检查更新

点击：

```text
正在检查更新…
```

结果：

```text
已是最新版本

v0.1.0
```

有新版本：

```text
发现新版本

v0.2.0

[查看更新]
```

---

# 61. Loading

所有网络操作使用局部 Loading。

不要整个页面白屏。

例如：

```text
检查更新
       ⟳
```

---

# 62. Error State

错误不要使用巨大红色页面。

例如：

```text
无法检查更新

请检查网络连接。

重试
```

颜色使用：

```text
Error
OnError
ErrorContainer
```

---

# 63. Empty State

例如：

```text
还没有登录任何音源

登录音源后，
可以搜索并播放更多音乐。

[添加音源]
```

---

# 64. Bottom Sheet

所有简单选择优先使用 Bottom Sheet。

适合：

```text
主题模式
通知样式
播放结束行为
交叉淡化
音源优先级
缓存清理
```

不要每个选择都打开新页面。

---

# 65. Dialog

Dialog 仅用于：

```text
危险操作
确认删除
凭证导出
清理缓存
退出登录
```

不要用 Dialog 做普通设置选择。

---

# 66. Snackbar

用于轻量反馈：

```text
设置已保存
```

```text
缓存已清理
```

```text
日志已复制
```

显示：

```text
2～4 秒
```

---

# 67. 动效规范

Deckmusic 的动效应该：

```text
短
轻
自然
```

推荐：

```text
普通状态变化：
150～200ms

页面进入：
250～300ms

Bottom Sheet：
300ms

主题切换：
300～400ms
```

使用 Material 3 Motion。

---

# 68. 禁止的动效

不要：

```text
弹跳
过度缩放
长时间渐变
彩色闪烁
大幅旋转
```

音乐播放器应该让用户感觉稳定。

---

# 69. 设置页面滚动

使用：

```text
LazyColumn / LazyList
```

而不是一次性构建全部 View。

每个 Section：

```text
Section Header
+
Surface Container
```

---

# 70. 点击反馈

整个 Row 都应该支持点击。

使用：

```text
Ripple
```

但不要有明显的大面积水波纹。

---

# 71. 无障碍

所有可交互控件：

```text
Minimum touch target:
48dp × 48dp
```

Switch：

必须提供：

```text
contentDescription
```

Icon Button：

必须提供：

```text
contentDescription
```

颜色不能作为唯一状态判断依据。

---

# 72. 横屏

设置页面支持横屏。

平板 / 横屏：

```text
最大内容宽度：
720dp ~ 840dp
```

不要让内容无限拉宽。

---

# 73. 大屏

如果设备宽度较大：

```text
┌──────────┬──────────────────────┐
│          │                      │
│ 设置分类 │      当前页面         │
│          │                      │
│ 播放     │      播放设置         │
│ 音乐库   │                      │
│ 外观     │                      │
└──────────┴──────────────────────┘
```

可以使用 Navigation Rail / Two-pane。

手机保持单列。

---

# 74. 小屏适配

屏幕较小时：

```text
horizontal padding:
16dp
```

而不是强制 20dp。

文字允许：

```text
2 行
```

不要强制单行导致溢出。

---

# 75. 设置项排序原则

一级页面：

```text
高频
↓
常用
↓
高级
↓
开发
```

因此：

```text
账户与音源
播放
音乐库
网络与解析
存储与缓存
外观
通知与锁屏
高级
关于
```

这个排序保持不变。

---

# 76. 不要把“权限”当成核心功能

权限属于功能的一部分。

例如：

```text
音乐库
  └── 存储权限
```

而不是：

```text
权限
  ├── 通知权限
  ├── 存储权限
  └── ...
```

这样用户更容易理解权限为什么存在。

---

# 77. 不要把“登录”做成独立一级分类

不要：

```text
账户
音源
```

而应该：

```text
账户与音源
```

因为登录账号只是音源功能的一部分。

---

# 78. 设置首页视觉层级

最终优先级：

```text
一级：
设置

二级：
账户与音源
播放
音乐库
...

三级：
音源平台
原始采样率输出
自动扫描
...

四级：
具体说明文字
```

视觉权重必须逐级下降。

---

# 79. 设置首页禁止出现

禁止：

```text
Build SHA
Cookie
VKey
MediaMid
ExoPlayer
AudioTrack
Debug
JSON
MANAGE_EXTERNAL_STORAGE
```

这些全部进入：

```text
高级
```

或者：

```text
对应功能的二级页面
```

---

# 80. 最终视觉模型

Deckmusic Settings 应该形成：

```text
                    设置

               Section Header

        ╭────────────────────────╮
        │ Setting                │
        │ Supporting information │
        │                        │
        │ Setting            ›   │
        │ Supporting information │
        ╰────────────────────────╯

               Section Header

        ╭────────────────────────╮
        │ Setting            ●   │
        │ Supporting information │
        │                        │
        │ Setting            ›   │
        │ Current state          │
        ╰────────────────────────╯
```

整体视觉关键词：

```text
Material 3
Monet
Surface
20dp
Large Typography
Clean
Rounded
Low Contrast
High Readability
```

---

# 81. Deckmusic 与普通 Material App 的区别

Deckmusic 不应该只是：

```text
Android Settings + 音乐功能
```

而应该体现：

```text
Material You
        +
音乐播放器
        +
动态封面颜色
        +
音源状态
        +
音乐库状态
```

例如：

```text
音乐库
1,283 首 · 124 张专辑

播放
44.1 kHz · AudioTrack

歌词
LRCLIB → 网易云 → QQ

缓存
1.42 GB
```

这些状态摘要就是 Deckmusic 自己的产品特色。

---

# 82. 开发实现原则

开发时不要为每个页面单独写完全不同的 UI。

建立统一组件：

```text
SettingsScreen
SettingsSection
SettingsContainer
SettingsItem
SettingsSwitchItem
SettingsNavigationItem
SettingsValueItem
SettingsSliderItem
SettingsStatusItem
SettingsDangerItem
SettingsDivider
SettingsBottomSheet
```

推荐结构：

```text
SettingsScreen
 ├── SettingsSection
 │    └── SettingsContainer
 │         ├── SettingsItem
 │         ├── SettingsItem
 │         └── SettingsSwitchItem
 │
 ├── SettingsSection
 │    └── SettingsContainer
 │         ├── SettingsNavigationItem
 │         └── SettingsSwitchItem
```

---

# 83. 设置状态管理

所有设置必须有统一的数据源。

不要：

```text
页面 A 自己保存
页面 B 自己保存
页面 C 自己保存
```

应该：

```text
SettingsRepository
        ↓
SettingsState
        ↓
ViewModel / StateFlow
        ↓
Settings UI
```

例如：

```text
themeMode
dynamicColor
crossfadeDuration
gaplessPlayback
autoScan
scanDirectories
minimumTrackDuration
minimumFileSize
notificationStyle
lockScreenPlayer
audioPassthrough
```

统一管理。

---

# 84. 设置变更原则

立即生效：

```text
主题
动态颜色
通知样式
无缝播放
交叉淡化
自动扫描
```

需要确认：

```text
清理全部缓存
退出所有账号
删除扫描目录
导入凭证
```

---

# 85. 危险操作

危险操作必须使用：

```text
Error / ErrorContainer
```

例如：

```text
退出所有账号
清除所有缓存
删除所有本地索引
```

确认 Dialog：

```text
确定要退出所有账号吗？

这将清除所有已保存的登录状态。

取消
退出
```

---

# 86. 性能要求

设置页面不能因为音源平台数量增加而明显变慢。

要求：

```text
页面打开：
< 100ms

设置状态读取：
本地同步读取优先

网络信息：
异步加载

日志：
分页 / LazyList

缓存大小：
后台计算
```

不要在设置页面启动大量网络请求。

---

# 87. 网络状态

网络状态应该是：

```text
异步
可选
非阻塞
```

不要进入设置页面后：

```text
等待所有平台测速
```

设置页面应该立即出现。

---

# 88. 最重要的 UX 原则

用户进入设置后：

**3 秒以内应该知道：**

1. 自己登录了哪些音源。
2. 当前播放模式是什么。
3. 音乐库有没有正常工作。
4. 当前主题是什么。
5. 是否存在明显权限问题。

而不是让用户自己点 8 个页面寻找。

---

# 89. 最终页面层级

```text
设置
│
├── 账户与音源
│   ├── 音源平台
│   │   ├── Bilibili
│   │   ├── YouTube Music
│   │   ├── 网易云音乐
│   │   └── QQ音乐
│   ├── 歌词服务
│   └── 凭证管理
│
├── 播放
│   ├── 音频输出
│   ├── 播放行为
│   └── 播放队列
│
├── 音乐库
│   ├── 自动扫描
│   ├── 扫描目录
│   ├── 扫描过滤
│   ├── 存储权限
│   └── 立即扫描
│
├── 网络与解析
│   ├── 网络连接
│   ├── 代理
│   ├── 解析策略
│   └── 失败重试
│
├── 存储与缓存
│   ├── 音频缓存
│   ├── 歌词缓存
│   ├── 封面缓存
│   └── 清理缓存
│
├── 外观
│   ├── 主题模式
│   ├── 动态颜色
│   ├── 主题色来源
│   └── 播放器外观
│
├── 通知与锁屏
│   ├── 锁屏播放器
│   ├── 通知样式
│   └── 通知权限
│
├── 高级
│   ├── 实验性功能
│   ├── 调试日志
│   ├── 诊断信息
│   └── 构建信息
│
└── 关于
    ├── Deckmusic
    ├── GitHub
    ├── 开源许可证
    └── 检查更新
```

---

# 90. 实现检查清单

开发完成后逐项检查：

## Layout

- [ ] Edge-to-edge
- [ ] 20dp 默认水平边距
- [ ] 28dp Section 间距
- [ ] 20dp Container 圆角
- [ ] 不使用大量 Divider
- [ ] 不使用大量阴影
- [ ] 不出现横向溢出

## Typography

- [ ] 页面标题 32sp
- [ ] Section 14sp
- [ ] Item 16sp
- [ ] Supporting text 14sp
- [ ] Debug 12sp Monospace

## Color

- [ ] 支持 Monet
- [ ] 不使用分类彩色
- [ ] 支持深色模式
- [ ] 支持浅色模式
- [ ] 支持系统模式

## Interaction

- [ ] Row 最小点击区域 48dp
- [ ] Switch 整行可点击
- [ ] Navigation Row 使用 Chevron
- [ ] 简单选择使用 Bottom Sheet
- [ ] 危险操作使用 Dialog
- [ ] 操作结果使用 Snackbar

## Accessibility

- [ ] Icon 有 contentDescription
- [ ] 文字不会过度截断
- [ ] 状态不能只依赖颜色
- [ ] 支持系统字体缩放
- [ ] 支持 TalkBack

## Performance

- [ ] 设置页面打开不等待网络
- [ ] Debug Log 使用 LazyList
- [ ] 缓存大小异步计算
- [ ] 音源状态异步加载
- [ ] 页面切换无明显卡顿

---

# 91. 最终设计结论

Deckmusic 设置页面最终应该遵循：

> **Material 3 的结构 + Monet 的颜色 + 音乐播放器的信息表达 + Deckmusic 自己的品牌语言。**

而不是简单复制 Android Settings。

最核心的视觉特征：

```text
大标题
+
Section Header
+
Surface Container
+
20dp 圆角
+
大留白
+
状态摘要
+
少量 Icon
+
Material 3 控件
+
Monet Dynamic Color
```

最核心的产品特征：

```text
音源状态
音乐库状态
播放状态
歌词来源
缓存状态
```

最核心的工程原则：

```text
统一 Settings Repository
统一 Settings Components
统一 Design Tokens
统一 State Management
```

最终目标是让用户感觉：

> **这是一个真正的音乐 App 的设置页面，而不是一个把开发者功能堆在一起的设置页面。**
