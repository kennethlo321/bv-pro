<div align="center">

<img src="icon.png" width="160" alt="BV Pro 图标"/>

# BV Pro

**Android TV 上的哔哩哔哩第三方客户端**

简体中文 | [繁體中文](README.zh-TW.md)

</div>

---

BV Pro 基于 [newBV](https://github.com/Frost819/newBV)（[BV](https://github.com/aaa1115910/bv) 的架构重构版）修改，
使用 Jetpack Compose 开发，支持 Android 5.0 以上（minSdk 21）的电视和电视棒。

BV Pro 与哔哩哔哩官方无关，不支持在中国大陆地区使用。

## 功能

- **视频与番剧**：推荐、热门、分区、番剧与影视、搜索、历史、稍后再看、收藏、UP 主空间
- **直播**：直播首页、HLS / FLV 播放与线路切换、实时弹幕与人气
- **评论**：详情页评论预览、楼中楼、点赞，播放中也能看评论
- **弹幕**：分段加载、大小 / 显示区域 / 防遮挡 / 合并重复弹幕可调
- **播放器**：点赞、投币、收藏快捷键（长按一键三连），可自定义按键，起播自动降档
- **界面**：深色玻璃风格，繁体 / 简体中文切换（所有 Android 版本）
- **缓存**：缓存上限可调，超出后自动清理
- **自动更新**：每天第一次打开时在后台检查 GitHub Release，有新版本就弹窗，一键下载安装

## 相比 newBV 1.2.2 的改进

### 播放更稳定

- 网络超时或断线时，先在同一条线路等 1 秒重试，再切换到备用线路
- 播放地址过期（约 2 小时失效）时自动重新获取，从原来的位置继续播放
- 卡住的线路约 12 秒就放弃并切换（原来约 43 秒）
- 点播视频按 16 MB 分段读取，避免 Akamai 线路返回 403
- 即使关闭「自动选择 CDN」，网络出错时也会尝试备用线路
- 错误画面按 OK 即可重试
- 主 API、直播 API、登录 API 统一重试：连接失败最多重试 2 次；超时和服务器错误只重试读取类请求，点赞、投币、发弹幕不会重复发送

### 玻璃风格界面

- 玻璃焦点框、玻璃顶部标签、文字侧栏（按 OK 自动隐藏）
- 设置页、播放器菜单、详情页、评论、搜索页统一使用玻璃焦点
- 播放器按钮图标大小统一，控制栏下方加深色遮罩
- 只提供深色主题，可切换繁体 / 简体中文：界面文字全部抽成独立的繁体、简体翻译，简体用内地用语（视频、设置、网络等），所有 Android 版本都可用

### 更流畅

- 重写视频卡片，减少每帧的 GPU 工作和重复绘制
- 只开启按键类辅助功能（例如 Glass Pro Launcher 的主页键）时，跳过 Compose 的无障碍处理
- 分类页首次加载只显示一个居中的「载入中」

### 设置

- 左右两栏对称布局，「关于」合并到装置资讯
- 新默认值：AV1 编码、弹幕大小 0.8、显示区域 15%、防遮挡和合并重复弹幕开启、缓存上限 50 MB、简体中文
- 「显示影片详情」默认关闭

### 其他

- 每天自动检查更新，有新版本弹窗提示
- 修复原有约 600 个在 JDK 25 / Windows 上失败的单元测试，现在 1,787 个测试全部通过

## 安装

在 [Releases](../../releases) 下载 APK，用 adb 安装到电视：

```powershell
adb connect <电视 IP>:5555
adb install -r BV-Pro.apk
```

安装包名为 `com.bvpro`。

## 自动更新

- App 读取本仓库最新 Release 的 tag（例如 `v2.1`），比当前版本新，并附有 `.apk` 就弹窗提示。
- 不需要任何 token，App 直接读取本仓库公开的 Release。
- 第一次在 App 内更新时，系统会要求允许 BV Pro「安装未知应用」。

## 构建

需要 JDK 17 以上和 Android SDK（compileSdk 36）。

1. 把 `local.properties.template` 复制为 `local.properties`，填好 `sdk.dir`。
2. 构建：

```powershell
.\gradlew.bat :app:assembleRelease
```

APK 在 `app\build\outputs\apk\release\`。

## 推荐：Glass Pro Launcher

<a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="https://raw.githubusercontent.com/kennethlo321/glass-pro-launcher/main/docs/banner.png" alt="Glass Pro Launcher" width="240"></a>

[Glass Pro Launcher](https://github.com/kennethlo321/glass-pro-launcher) 是同一作者的电视主屏幕：Apple TV 风格的简洁界面，没有广告，可以隐藏应用、自定义图标和名称，安装后不需要电脑。界面和 BV Pro 一样是玻璃风格。

## 致谢

- [aaa1115910/bv](https://github.com/aaa1115910/bv)：原版 BV
- [Frost819/newBV](https://github.com/Frost819/newBV)：BV 的架构重构版，BV Pro 的直接上游
- [cat3399/blbl](https://github.com/cat3399/blbl)：部分实现（弹幕分段加载等）参考自该项目
- [Frost819/AkDanmaku](https://github.com/Frost819/AkDanmaku)：弹幕渲染引擎

## 许可证

[MIT](LICENSE) © aaa1115910, Frost819
