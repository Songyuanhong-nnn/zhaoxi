# 朝夕 Zhaoxi

<div align="center">

<img src="docs/assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**ひとことを予定に変え、小さな町で集中し、毎日を自分の作品に。**  
ローカル優先の予定・習慣・集中アプリ：Android ネイティブ + クロスプラットフォーム Web PWA + Windows デスクトップ。

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**言語 / Languages:**
[简体中文](README.md) · [English](README.en.md) · **日本語** · [한국어](README.ko.md) · [Deutsch](docs/readme/de.md) · [Français](docs/readme/fr.md) · [Español](docs/readme/es.md) · [Русский](docs/readme/ru.md)

[APK をダウンロード](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [Web 版を開く](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [公式サイト](https://songyuanhong-nnn.github.io/zhaoxi/) · [更新履歴](CHANGELOG.md)

</div>

---

## これは何

朝夕（Zhaoxi）は**ローカル優先**の予定・集中アプリです。ひとことを入力すると、時間・対象・種類・リマインダーの 4 つのゲートが宿題 / 試験 / 会議 / タスクに分けて日時を割り当てます。今日・カレンダー・集中・マイページが連動し、データは端末内に保存。登録不要、オフラインでも使えます。

- **ひとことで自動分解**：時間 / 対象 / 種類 / リマインダーの 4 ゲート。話し言葉、相対日付、時間帯、締切に対応
- **今日とカレンダー**：今日の予定、週ストリップ、月カレンダー、スマート計画、独立した家計簿タブ
- **習慣とウィジェット**：習慣カレンダー + 4×4 ウィジェット。アプリを開かずにチェックイン
- **集中 · ピクセルタウン**：工房で集中してコインを獲得。8 人の生成住民が日程・記憶・会話を持つ
- **時間割と試験**：オフライン OCR で時間割の表と受験票を写真から抽出
- **ツール**：英語単語、毎日の英語ニュース、行列計算、画面翻訳、日記を 1 か所に集約
- **リモート操作とファイル転送**：同じ Wi-Fi / ホットスポット / Bluetooth でトラックパッド操作 + 写真・動画・文書の相互転送
- **AI と MCP は任意**：OpenAI 互換モデルを接続、またはスマホの AI アシスタントから MCP で予定を読み書き

## 主な機能

| モジュール | できること |
|---|---|
| スマート分解 | 時間 / 対象 / 種類 / リマインダーの 4 ゲート。話し言葉・相対日付・時間帯・締切に対応 |
| 今日 & カレンダー | 緊急度順の今日の予定、週ストリップ、月表示、スマート計画、独立した家計簿 |
| 習慣 & ウィジェット | 習慣タグとチェックインカレンダー；4×4 ウィジェットは列切替と確認後にチェックイン |
| 集中 · タウン | 工房タイマーでコイン獲得；8 人の住民に記憶・日程・会話・好感度；一緒に集中ルーム |
| 時間割 & 試験 | オフライン OCR で時間割グリッドと受験票を抽出。授業と試験がカレンダーと今日に反映 |
| ツール | スマホ遠隔操作と転送、英単語、英語ニュース、行列計算、画面翻訳、日記 |
| ファイル転送 | 専用ファイル経路（TCP 47812 / Bluetooth）、上限 2 GB、SHA-256 検証、双方向 |
| 更新 & バックアップ | アプリ内で GitHub Release を確認・インストール；JSON のエクスポート / インポート |

## v2.13.0 の主な更新

- **Android・Web・PC で共有ピクセルタウン**：LAN サーバーの開設・参加（スマホ／ブラウザ／Windows PC がサーバー可）やクラウドのルームコードで同じ町に入場。各自の NPC を操作でき、1280×820 マップには畑 12 区画・58 のインタラクション地点・誕生日 NPC・正確な季節行事が登場。Web 版の「进入共享世界」から直接遊べます。
- **GitHub Star の実検証**：公開 Star 一覧での照会（確認のみ）に加え、一時トークンで本人と Star 状態を検証（保存しない）し、GitHub ID とアカウントの二重で重複防止して +20 コインを付与。
- **集中と UI の磨き込み**：12 種のホワイトノイズを自由にミックス・タイマー付き；2048 の移動・合体・出現アニメーション、シュルテ表バリエーションとランキング；今日ページの圧縮・並び替え、秘書機能を詳細・地図・家計簿・速記へ統合；新規ユーザーは初期タスク 0 件、過去タスクは履歴へ；画面遷移とダイアログにアニメーション。
- **高德（Amap）API Key 初心者ガイド**：Web サービス Key の取得を 5 ステップで図解し、接続テストとエラーコード翻訳つき。

## ダウンロードと使い方

### ダウンロード

| 端末 | 方法 | 説明 |
|---|---|---|
| Android | [`zhaoxi-v2.13.0.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+、arm64-v8a、約 18.9 MB、オフライン OCR 内蔵 |
| Windows | `zhaoxi-pc-v2.13.0.exe`（Releases） | ダブルクリックで起動。Edge / Chrome のアプリウィンドウで同じ Web 版を開く |
| iPhone / iPad | Web 版を開く → Safari の共有 → ホーム画面に追加 | PWA でオフライン対応。ネイティブ化は iOS ソースを Xcode で署名 |
| その他 | ブラウザで Web 版を開く | クロスプラットフォーム PWA。同じ Wi-Fi で Android の「一緒に集中」と接続 |

### 3 ステップで開始

1. インストールして開き、初回の権限チェックを完了（通知 / 正確なアラーム / バックグラウンド、後でも可）
2. 下部のオレンジの「＋」を押し、ひとことを入力して結果を確認、予定に追加
3. 「マイ → ツール」から習慣カレンダー、ウィジェット、英単語、スマホ遠隔操作と転送を開く

## スクリーンショット

| 今日 | マイ · ツール | 集中 |
|---|---|---|
| <img src="docs/assets/img/shot-today.jpg" width="240" /> | <img src="docs/assets/img/shot-me.jpg" width="240" /> | <img src="docs/assets/img/shot-focus.jpg" width="240" /> |

## その他

- **データとプライバシー**：既定ではすべて端末内に保存。AI と MCP は任意。JSON バックアップで機種変更も可能。
- **プラットフォームの制限**：Web 版の強制集中はブラウザの制限を受けます（タブ離脱を記録）。iOS は PWA またはソースから署名。HarmonyOS NEXT は Android APK 非対応。
- **ビルド**：`gradle :app:testDebugUnitTest` で 250 件の単体テスト、`gradle :app:assembleRelease` で APK。Web 版は `webapp/`（Node 18+、`node webapp/server.mjs` で LAN ルーム）。
- **技術スタック**：JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose；minSdk 26、targetSdk 35。
- **更新履歴**：各版の詳細は [CHANGELOG.md](CHANGELOG.md)。現在 v2.13.0。

---

作者：Banana · [GitHub](https://github.com/Songyuanhong-nnn)
