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

<p align="center"><img src="docs/screenshots/home.jpg" width="100%" alt="首页推荐"></p>

## 界面一览

<table>
<tr>
<td width="50%"><img src="docs/screenshots/rail.jpg" alt="左侧栏"><br><sub><b>左侧栏</b>：在内容最左边再按一下左键就会滑出，选好按 OK 自动收起</sub></td>
<td width="50%"><img src="docs/screenshots/category.jpg" alt="分类"><br><sub><b>分类</b>：顶部玻璃标签切换分区，焦点卡片放大并加玻璃边框</sub></td>
</tr>
<tr>
<td><img src="docs/screenshots/player.jpg" alt="播放器"><br><sub><b>播放器</b>：按下键显示进度条和控制栏，下方加深色遮罩，图标大小统一</sub></td>
<td><img src="docs/screenshots/menu.jpg" alt="播放菜单"><br><sub><b>播放菜单</b>：按菜单键或长按 OK，调倍速、画质、弹幕、字幕</sub></td>
</tr>
<tr>
<td><img src="docs/screenshots/language.jpg" alt="界面设置"><br><sub><b>界面设置</b>：「语言」可切换繁体 / 简体中文，切换后 App 自动重新启动</sub></td>
<td><img src="docs/screenshots/traditional.jpg" alt="繁体界面"><br><sub><b>繁体界面</b>：切换成繁体中文后的设备信息页，全部文字都有独立翻译</sub></td>
</tr>
</table>

## 遥控器操作

| 位置 | 按键 | 作用 |
| --- | --- | --- |
| 主页 | 在内容最左边按左键 | 打开左侧栏（账户、搜索、足迹、主页、分类、节目、直播、设置） |
| 左侧栏 | OK | 打开所选页面，侧栏自动收起 |
| 主页 | 返回键按两次 | 退出 App |
| 播放中 | OK | 暂停 / 继续 |
| 播放中 | 下键 | 显示进度条和控制栏 |
| 播放中 | 左 / 右键 | 快退 / 快进 |
| 播放中 | 上键 | 选集和相关视频 |
| 播放中 | 菜单键，或长按 OK | 播放菜单（倍速、画质、弹幕、字幕） |
| 播放中 | 返回键按两次 | 退出播放 |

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
- 直播弹幕自动维持连接，不再每 60 秒断线一次
- 直播中按主页键马上停止声音，回来后自动继续；离开前已暂停的保持暂停
- 视频缓冲时按主页键或暂停会真正停下，不会在后台自己播放
- 修复观看进度记错、突然跳到旧进度、自选视频后被「下一集」抢走、详情页播错视频
- 番剧观看记录按番剧上报（哪一季、哪一集、看到几分几秒），看过其他集再回来也从上次的位置继续
- 会员影视可以播放试看片段；无法播放时显示服务器给出的原因（例如地区限制）
- 退出账号时清除全部登录状态；删除账号前先确认，删除其他账号不影响当前登录
- 登录信息不再写入日志

### 玻璃风格界面

- 玻璃焦点框、玻璃顶部标签、文字侧栏（按 OK 自动隐藏）
- 设置页、播放器菜单、详情页、评论、搜索页统一使用玻璃焦点
- 播放器按钮图标大小统一，控制栏下方加深色遮罩
- 修复「节目 › 电影」列表空白，以及「加载中」「加载失败」提示看不见
- 搜索只加载当前标签页，没有结果或需要验证时显示说明；筛选按钮文字更清晰
- 视频卡片高度统一，选中框不再遮住标题
- 选集窗口选中的集数范围（例如「1-50」）文字清晰可见
- 只提供深色主题，可切换繁体 / 简体中文：界面文字全部抽成独立的繁体、简体翻译，简体用内地用语（视频、设置、网络等），所有 Android 版本都可用

### 更流畅

- 重写视频卡片，减少每帧的 GPU 工作和重复绘制
- 只开启按键类辅助功能（例如 Glass Pro Launcher 的主页键）时，跳过 Compose 的无障碍处理
- 分类页首次加载只显示一个居中的「加载中」
- 暂停或没有弹幕时停止重绘，暂停时 CPU 占用由约 16% 降至 1% 以下
- 进度条预览图按需加载，弹幕、防遮挡和播放缓冲占用更少内存
- 设置合并写入，合集只查询附近视频的分 P，减少磁盘和网络请求
- 修复 2.2 版在 Android 5、6 上打开视频时闪退
- 修复直播分区、关注列表和 UP 主空间因重复内容而闪退

### 设置

- 左右两栏对称布局，「关于」合并到设备信息
- 视频编码默认「自动」：优先选用本机有硬件解码的编码（AV1 → H.265 → H.264），没有 AV1 芯片的电视不再用 CPU 勉强解码 AV1；也可以手动指定
- 新默认值：自动选择编码、弹幕大小 0.8、显示区域 15%、防遮挡和合并重复弹幕开启、缓存上限 50 MB、简体中文
- 「显示视频详情」默认关闭

### 其他

- 每天自动检查更新，有新版本弹窗提示
- 只信任系统证书，用户自行安装的证书不再生效
- 登录信息和设置不再进入系统备份；重新安装或更换设备后需要重新登录和设置，正常更新不受影响
- 日志网页的网址加入随机码，每次打开都不同，同一网络内的其他人无法读取
- 修复原有约 600 个在 JDK 25 / Windows 上失败的单元测试，现在共有 2,279 个测试，在 JDK 21 上全部通过

## 安装

在电视上打开 **Downloader**，输入代码 **7109675**，就会下载最新版。

也可以在 [Releases](../../releases) 下载 APK，用 adb 安装到电视：

```powershell
adb connect <电视 IP>:5555
adb install -r BV-Pro.apk
```

安装包名为 `com.bvpro`。

## 自动更新

- App 读取本仓库最新 Release 的 tag（例如 `v2.2.4`），比当前版本新，并附有 `.apk` 就弹窗提示。
- 不需要任何 token，App 直接读取本仓库公开的 Release。
- 第一次在 App 内更新时，系统会要求允许 BV Pro「安装未知应用」。

## 构建

需要 JDK 17 以上和 Android SDK（compileSdk 36）。构建时 Gradle 会使用 JDK 21，没有安装会自动下载。

1. 把 `local.properties.template` 复制为 `local.properties`，填好 `sdk.dir`。
2. 构建：

```powershell
.\gradlew.bat :app:assembleRelease
```

APK 在 `app\build\outputs\apk\release\`。

## ☕ 支持 BV Pro

BV Pro 完全免费，没有广告，也没有跟踪，是我用自己的时间修改和维护的。如果你喜欢，请我喝杯咖啡，可以帮助我继续改进它。谢谢！

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 同作者其他作品

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="https://raw.githubusercontent.com/kennethlo321/suboverlay/main/docs/icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 风格毛玻璃 Android TV / Fire TV 桌面，零广告、全程免电脑。</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/suboverlay"><img src="https://raw.githubusercontent.com/kennethlo321/suboverlay/main/docs/icons/suboverlay.png" alt="SubOverlay" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/suboverlay"><b>SubOverlay</b></a><br>适用于 Android 手机、平板和电视（含 Fire TV）的零延迟双语悬浮字幕助手。</td>
</tr>
</table>

## 致谢

- [aaa1115910/bv](https://github.com/aaa1115910/bv)：原版 BV
- [Frost819/newBV](https://github.com/Frost819/newBV)：BV 的架构重构版，BV Pro 的直接上游
- [cat3399/blbl](https://github.com/cat3399/blbl)：部分实现（弹幕分段加载等）参考自该项目
- [Frost819/AkDanmaku](https://github.com/Frost819/AkDanmaku)：弹幕渲染引擎

## 许可证

[MIT](LICENSE) © aaa1115910, Frost819
