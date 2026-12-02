# Eightfold 遊戲懸浮求解器（Android APK）

針對 Android 手機／平板製作的 Messenger 風格懸浮圓圈版本，直接載入線上網站 `https://ericchen1121.github.io/tft84-planner/#solver`（自動同步網頁版更新），隱藏「匯出 CSV」功能，保留完整求解器、棋子圖鑑、強化符文、裝備圖鑑與陣容模擬器介面，並支援一鍵複製陣容代碼。

## 安裝方式

1. 直接下載最新版本 APK：`https://github.com/ericchen1121/tft84-planner/releases/download/android-latest/Eightfold-TFT-Android.apk`（或到 GitHub Actions 下載 `Eightfold-TFT-Android-APK` artifact）。
2. 傳到 Android 手機並安裝（若系統提示未知來源應用程式，允許即可）。
3. 首次開啟 App 時，點選「**前往開啟懸浮視窗權限**」，允許 Eightfold **顯示在其他應用程式上層**。
4. 返回 App 點選「**啟動懸浮球（並縮至背景）**」，即可切換到《聯盟戰棋》手遊使用。

## 操作方式（Messenger 圓圈縮放）

- **點擊金色 `8✦` 懸浮圓圈**：展開完整網頁版求解器介面；再點左上角 `8✦` 圓圈、右上角 `−`、外部暗色背景或手機返回鍵即可縮回圓圈。
- **狀態保留**：縮回圓圈時 WebView 不會關閉，先前的搜尋條件、正在執行的搜尋、分頁位置與陣容模擬器都會完整保留。
- **自由拖曳與貼邊**：拖曳圓圈可移動至畫面任意位置，放開會自動吸附螢幕左右邊緣（可在設定開關），並分別記住直向與橫向位置。
- **拖曳關閉**：拖曳圓圈時螢幕下方會出現紅色 `×` 圓圈，拖進去放開即可快速關閉懸浮球。
- **半透明切換**：點擊展開介面標題列的 `100%` 按鈕，可在 `100%` / `90%` / `78%` 間切換，方便在橫屏遊戲中對照畫面。
- **通知列快速控制**：若找不到圓圈，下拉通知列點擊 Eightfold 通知即可展開／收合或關閉。
- **全螢幕模式**：若不想開啟懸浮球，也可在主畫面選「全螢幕模式開啟」。

## 技術與開發者說明

- 最低支援：Android 8.0（API 26），目標 SDK：Android 15（API 35）。
- 僅以一般 Android 懸浮視窗顯示網頁，不讀取遊戲記憶體、不注入遊戲、不自動操作遊戲。
- 本機建置需要 JDK 17、Android SDK（API 35）與 Gradle 8.9：

```bash
cd android
gradle testDebugUnitTest
gradle assembleRelease
```

輸出位置：`android/app/build/outputs/apk/release/app-release.apk`。
