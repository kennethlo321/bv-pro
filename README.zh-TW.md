<div align="center">

<img src="icon.png" width="160" alt="BV Pro 圖示"/>

# BV Pro

**Android TV 上的嗶哩嗶哩第三方用戶端**

[简体中文](README.md) | 繁體中文

</div>

---

BV Pro 基於 [newBV](https://github.com/Frost819/newBV)（[BV](https://github.com/aaa1115910/bv) 的架構重構版）修改，
使用 Jetpack Compose 開發，支援 Android 5.0 以上（minSdk 21）的電視和電視棒。

BV Pro 與嗶哩嗶哩官方無關，不支援在中國大陸地區使用。

<p align="center"><img src="docs/screenshots/home.jpg" width="100%" alt="首頁推薦"></p>

## 介面一覽

<table>
<tr>
<td width="50%"><img src="docs/screenshots/rail.jpg" alt="左側欄"><br><sub><b>左側欄</b>：在內容最左邊再按一下左鍵就會滑出，選好按 OK 自動收起</sub></td>
<td width="50%"><img src="docs/screenshots/category.jpg" alt="分類"><br><sub><b>分類</b>：頂部玻璃標籤切換分區，焦點卡片放大並加玻璃邊框</sub></td>
</tr>
<tr>
<td><img src="docs/screenshots/player.jpg" alt="播放器"><br><sub><b>播放器</b>：按下鍵顯示進度條和控制列，下方加深色遮罩，圖示大小統一</sub></td>
<td><img src="docs/screenshots/menu.jpg" alt="播放選單"><br><sub><b>播放選單</b>：按選單鍵或長按 OK，調倍速、畫質、彈幕、字幕</sub></td>
</tr>
<tr>
<td><img src="docs/screenshots/language.jpg" alt="介面設定"><br><sub><b>介面設定</b>：「語言」可切換繁體 / 簡體中文，切換後 App 自動重新啟動</sub></td>
<td><img src="docs/screenshots/traditional.jpg" alt="繁體介面"><br><sub><b>繁體介面</b>：切換成繁體中文後的裝置資訊頁，全部文字都有獨立翻譯</sub></td>
</tr>
</table>

## 遙控器操作

| 位置 | 按鍵 | 作用 |
| --- | --- | --- |
| 主頁 | 在內容最左邊按左鍵 | 打開左側欄（帳戶、搜尋、足跡、主頁、分類、節目、直播、設定） |
| 左側欄 | OK | 打開所選頁面，側欄自動收起 |
| 主頁 | 返回鍵按兩次 | 退出 App |
| 播放中 | OK | 暫停 / 繼續 |
| 播放中 | 下鍵 | 顯示進度條和控制列 |
| 播放中 | 左 / 右鍵 | 快退 / 快進 |
| 播放中 | 上鍵 | 選集和相關影片 |
| 播放中 | 選單鍵，或長按 OK | 播放選單（倍速、畫質、彈幕、字幕） |
| 播放中 | 返回鍵按兩次 | 退出播放 |

## 功能

- **影片與番劇**：推薦、熱門、分區、番劇與影視、搜尋、歷史、稍後再看、收藏、UP 主空間
- **直播**：直播首頁、HLS / FLV 播放與線路切換、即時彈幕與人氣
- **評論**：詳情頁評論預覽、樓中樓、按讚，播放中也能看評論
- **彈幕**：分段載入、大小 / 顯示區域 / 防遮擋 / 合併重複彈幕可調
- **播放器**：按讚、投幣、收藏快捷鍵（長按一鍵三連），可自訂按鍵，起播自動降檔
- **介面**：深色玻璃風格，繁體 / 簡體中文切換（所有 Android 版本）
- **快取**：快取上限可調，超出後自動清理
- **自動更新**：每天第一次開啟時在背景檢查 GitHub Release，有新版本就彈窗，一鍵下載安裝

## 相比 newBV 1.2.2 的改進

### 播放更穩定

- 網路逾時或斷線時，先在同一條線路等 1 秒重試，再切換到備用線路
- 播放網址過期（約 2 小時失效）時自動重新取得，從原來的位置繼續播放
- 卡住的線路約 12 秒就放棄並切換（原來約 43 秒）
- 點播影片按 16 MB 分段讀取，避免 Akamai 線路回傳 403
- 即使關閉「自動選擇 CDN」，網路出錯時也會嘗試備用線路
- 錯誤畫面按 OK 即可重試
- 主 API、直播 API、登入 API 統一重試：連線失敗最多重試 2 次；逾時和伺服器錯誤只重試讀取類請求，按讚、投幣、發彈幕不會重複送出
- 直播彈幕自動維持連線，不再每 60 秒斷線一次
- 直播中按主頁鍵馬上停止聲音，回來後自動繼續；離開前已暫停的保持暫停
- 影片緩衝時按主頁鍵或暫停會真正停下，不會在背景自己播放
- 修復觀看進度記錯、突然跳到舊進度、自選影片後被「下一集」搶走、詳情頁播錯影片
- 番劇觀看記錄按番劇回報（哪一季、哪一集、看到幾分幾秒），看過其他集再回來也從上次的位置繼續
- 會員影視可以播放試看片段；無法播放時顯示伺服器給出的原因（例如地區限制）
- 登出帳號時清除全部登入狀態；刪除帳號前先確認，刪除其他帳號不影響目前登入
- 登入資訊不再寫入記錄檔

### 玻璃風格介面

- 玻璃焦點框、玻璃頂部標籤、文字側欄（按 OK 自動隱藏）
- 設定頁、播放器選單、詳情頁、評論、搜尋頁統一使用玻璃焦點
- 播放器按鈕圖示大小統一，控制列下方加深色遮罩
- 修復「節目 › 電影」列表空白，以及「載入中」「載入失敗」提示看不見
- 搜尋只載入目前分頁，沒有結果或需要驗證時顯示說明；篩選按鈕文字更清楚
- 影片卡片高度統一，選取框不再遮住標題
- 選集視窗選取的集數範圍（例如「1-50」）文字清晰可見
- 只提供深色主題，可切換繁體 / 簡體中文：介面文字全部抽成獨立的繁體、簡體翻譯，簡體用內地用語（视频、设置、网络等），所有 Android 版本都可用

### 更流暢

- 重寫影片卡片，減少每幀的 GPU 工作和重複繪製
- 只開啟按鍵類輔助功能（例如 Glass Pro Launcher 的主頁鍵）時，略過 Compose 的無障礙處理
- 分類頁首次載入只顯示一個置中的「載入中」
- 暫停或沒有彈幕時停止重繪，暫停時 CPU 使用率由約 16% 降至 1% 以下
- 進度列預覽圖按需載入，彈幕、防遮擋和播放緩衝占用更少記憶體
- 設定合併寫入，合集只查詢附近影片的分 P，減少磁碟和網路請求
- 修復 2.2 版在 Android 5、6 上開啟影片時閃退
- 修復直播分區、追蹤列表和 UP 主空間因重複內容而閃退

### 設定

- 左右兩欄對稱版面，「關於」合併到裝置資訊
- 影片編碼預設「自動」：優先選用本機有硬體解碼的編碼（AV1 → H.265 → H.264），沒有 AV1 晶片的電視不再用 CPU 勉強解碼 AV1；也可以手動指定
- 新預設值：自動選擇編碼、彈幕大小 0.8、顯示區域 15%、防遮擋和合併重複彈幕開啟、快取上限 50 MB、簡體中文
- 「顯示影片詳情」預設關閉

### 其他

- 每天自動檢查更新，有新版本彈窗提示
- 只信任系統憑證，使用者自行安裝的憑證不再生效
- 登入資訊和設定不再進入系統備份；重新安裝或更換裝置後需要重新登入和設定，正常更新不受影響
- 記錄檔網頁的網址加入隨機碼，每次開啟都不同，同一網路內的其他人無法讀取
- 修復原有約 600 個在 JDK 25 / Windows 上失敗的單元測試，現在共有 2,279 個測試，在 JDK 21 上全部通過

## 安裝

在電視上開啟 **Downloader**，輸入代碼 **7109675**，就會下載最新版。

也可以在 [Releases](../../releases) 下載 APK，用 adb 安裝到電視：

```powershell
adb connect <電視 IP>:5555
adb install -r BV-Pro.apk
```

安裝套件名稱為 `com.bvpro`。

## 自動更新

- App 讀取本倉庫最新 Release 的 tag（例如 `v2.2.4`），比目前版本新，並附有 `.apk` 就彈窗提示。
- 不需要任何 token，App 直接讀取本倉庫公開的 Release。
- 第一次在 App 內更新時，系統會要求允許 BV Pro「安裝不明應用程式」。

## 建置

需要 JDK 17 以上和 Android SDK（compileSdk 36）。建置時 Gradle 會使用 JDK 21，沒有安裝會自動下載。

1. 把 `local.properties.template` 複製為 `local.properties`，填好 `sdk.dir`。
2. 建置：

```powershell
.\gradlew.bat :app:assembleRelease
```

APK 在 `app\build\outputs\apk\release\`。

## ☕ 支持 BV Pro

BV Pro 完全免費，沒有廣告，也沒有追蹤，是我用自己的時間修改和維護的。如果你喜歡，請我喝杯咖啡，可以幫助我繼續改進它。謝謝！

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 同作者其他作品

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="https://raw.githubusercontent.com/kennethlo321/suboverlay/main/docs/icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 風格毛玻璃 Android TV / Fire TV 桌面，零廣告、全程免電腦。</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/suboverlay"><img src="https://raw.githubusercontent.com/kennethlo321/suboverlay/main/docs/icons/suboverlay.png" alt="SubOverlay" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/suboverlay"><b>SubOverlay</b></a><br>適用於 Android 手機、平板和電視（含 Fire TV）的零延遲雙語懸浮字幕助手。</td>
</tr>
</table>

## 致謝

- [aaa1115910/bv](https://github.com/aaa1115910/bv)：原版 BV
- [Frost819/newBV](https://github.com/Frost819/newBV)：BV 的架構重構版，BV Pro 的直接上游
- [cat3399/blbl](https://github.com/cat3399/blbl)：部分實作（彈幕分段載入等）參考自該專案
- [Frost819/AkDanmaku](https://github.com/Frost819/AkDanmaku)：彈幕渲染引擎

## 授權

[MIT](LICENSE) © aaa1115910, Frost819
