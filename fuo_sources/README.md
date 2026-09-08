# FuoEvolve 多音源整理与提取归档

本项目子目录整理自 `FuoEvolve` 开源项目，针对 **网易云音乐 (NetEase)**、**QQ音乐 (QQ Music)**、**哔哩哔哩 (Bilibili)** 与 **YouTube Music (YTMusic)** 四大在线音源及其核心契约、运行时和加解密工具链进行了系统化提取与归档。

---

## 目录结构

```
fuo_sources/
├── README.md                      # 本说明文档
├── api/                           # 统一音源契约与接口定义
│   ├── ProviderContracts.kt       # 基础模型：ProviderInfo, Feature, Playlist, Video, Comment 等
│   ├── ProviderRepositoryContracts.kt # 仓储接口：Catalog, Search, Library, Auth
│   ├── ProviderFailureContracts.kt    # 统一错误分类与业务异常
│   ├── ProviderFeatureFilterSpec.kt   # 标签过滤规格
│   ├── ProviderVideoContracts.kt      # 视频流与播放 Payload
│   ├── ProviderAvailability.kt        # 音源可用性与状态
│   └── PlaybackContracts.kt           # 音质策略 (AudioQualityPolicy) 与播放 Payload
├── model/                         # 领域实体模型
│   ├── MediaModels.kt             # 媒体引用 MediaRef (艺术家、专辑详情) 与扫描配置
│   ├── MusicTrack.kt              # 跨平台统一曲目 MusicTrack 实体
│   ├── RichLyrics.kt              # 翻译与富文本歌词模型
│   ├── TrackSourceType.kt         # 音源类别 (NetEase, QQ, Bilibili, YouTube 等)
│   ├── TrackRef.kt                # 曲目轻量引用
│   └── ListeningHistoryContracts.kt
├── runtime/                       # 核心引擎与网络套件
│   ├── KotlinMusicProvider.kt     # 音源标准 SPI 接口
│   ├── BaseKotlinProvider.kt      # 基础提供者抽象类
│   ├── ProviderSupport.kt         # JSON 操作拓展、通用辅助工具
│   ├── Hashing.kt                 # MD5, SHA1, AES, DES, Base64 等哈希与对称加密
│   ├── ProviderNetwork.kt         # 支持重试、多级缓存 (内存/持久化) 的 HTTP Client
│   ├── ProviderNetwork.android.kt # Android 平台特定网络适配
│   ├── CapabilityDelegatingProvider.kt
│   ├── ProviderDeviceAuthorizationCapability.kt
│   ├── ProviderFailureMapping.kt
│   └── ProviderResultFailureCompatibility.kt
├── bilibili/                      # 哔哩哔哩音源 (Bilibili)
│   ├── BilibiliProvider.kt        # 核心：WBI 签名、DASH/MP4 音频流提取、BGM 反查
│   ├── BilibiliContentProvider.kt # 视频分区、排行榜、收藏夹与歌单
│   ├── BilibiliProtocolSupport.kt # BV 号与分 P 解析逻辑
│   ├── BilibiliComprehensiveSearchProvider.kt # 综合视频/音频搜索
│   ├── BilibiliProviderDefinition.kt
│   └── BilibiliProviderFactory.kt
├── netease/                       # 网易云音乐 (NetEase Cloud Music)
│   ├── NeteaseProvider.kt         # 核心：曲目详情、VIP/试听识别、歌词与音质选择
│   ├── NeteaseWeApi.kt            # 纯 Kotlin 实现的双层 AES-CBC + RSA WeAPI 加密
│   ├── NeteaseFeatureLoader.kt    # 每日推荐、歌单广场、排行榜
│   ├── NeteaseExplore.kt          # 发现与分类浏览
│   ├── NeteaseComprehensiveSearchProvider.kt # 综合搜索
│   ├── NeteaseSecureRandom.kt     # 安全随机数
│   └── NeteaseSecureRandom.android.kt
├── qqmusic/                       # QQ音乐 (Tencent QQ Music)
│   ├── QQMusicProvider.kt         # 核心：CgiGetVkey 真实播放直链、qqSign 签名、曲目详情
│   ├── QQMusicContentProvider.kt  # 歌单广场、分类榜单、歌手与专辑详情
│   ├── QQMusicQrcCodec.kt         # QRC 逐字逐句加密歌词解密器
│   ├── QQMusicQrcDes.kt           # 3DES 轮密钥解密算法
│   ├── QQMusicQrcInflater.android.kt # Android 原生 zlib Inflater 解压
│   ├── QQMusicUserLibrary.kt      # 用户歌单与收藏操作
│   ├── QQMusicProtocolSupport.kt  # 资源标识与协议转换
│   └── ProviderFailurePresentationCompat.kt
└── ytmusic/                       # YouTube Music
    ├── YtMusicProvider.kt         # 核心：InnerTube 客户端、自适应流过滤、格式提取
    ├── YtMusicContentProvider.kt  # 歌单、专辑、艺人页与相关曲目
    ├── YtMusicOAuth.kt            # 设备授权码流程 (OAuth Device Code)
    ├── YtMusicProviderDefinition.kt
    └── YtMusicProviderFactory.kt
```

---

## 各音源核心机制与接口

### 1. 网易云音乐 (NetEase)
- **协议入口**：WeAPI（双重 AES-CBC 128 位加密，再通过固定 RSA 公钥加密第二层 AES 密钥），端点如 `https://music.163.com/weapi/...`。
- **流媒体解析**：支持根据 `AudioQualityPolicy`（Low, Standard, High, Highest）请求 `song/enhance/player/url/v1` 或 fallback outer url。
- **歌词支持**：支持原生歌词以及翻译歌词（双语歌词）。

### 2. QQ音乐 (QQ Music)
- **协议入口**：`https://u.y.qq.com/cgi-bin/musicu.fcg`，通过 `qqSign` 计算请求数据签名。
- **直链获取**：构造 `vkey.GetVkeyServer.CgiGetVkey` 请求包，获取指定音质的 `purl` 与 SIP 节点。
- **QRC 逐字歌词**：密文为 Hex 串，先做 3DES 解密后，通过 zlib Inflater 解压出原始带逐字时间戳的 XML，再转换为 LRC/YRC。

### 3. 哔哩哔哩 (Bilibili)
- **搜索与数据**：使用 WBI 签名（从 `nav` 接口实时提取 `img_key` 与 `sub_key` 进行重排与 MD5 盐混淆）。
- **音频流抽取**：调用 `x/player/wbi/playurl` 请求 `fnval=16`（DASH 格式），剥离出独立的音频音轨（192k/128k/64k），支持分 P 提取。
- **防盗链要求**：流媒体播放时 HTTP 请求必须携带 `Referer: https://www.bilibili.com/` 和移动端/桌面端 User-Agent。

### 4. YouTube Music
- **协议入口**：YouTube InnerTube API (`https://music.youtube.com/youtubei/v1/...`)。
- **自适应音轨**：从 `streamingData.adaptiveFormats` 过滤 `audio/mp4` 和 `audio/webm` 高码率音频流，支持 signatureCipher 解密。
