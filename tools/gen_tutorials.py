"""Generate the 8-language tutorial page and Markdown sources."""
import os, json, html

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOCS = os.path.join(ROOT, "docs")
TUT = os.path.join(DOCS, "tutorials")
os.makedirs(TUT, exist_ok=True)

LANGS = [
    ("zh", "zh-CN", "简体中文", "ZH-CN", "README.zh-CN.md"),
    ("en", "en", "English", "EN", "README.en.md"),
    ("ja", "ja", "日本語", "JA", "README.ja.md"),
    ("ko", "ko", "한국어", "KO", "README.ko.md"),
    ("es", "es", "Español", "ES", "README.es.md"),
    ("fr", "fr", "Français", "FR", "README.fr.md"),
    ("de", "de", "Deutsch", "DE", "README.de.md"),
    ("ru", "ru", "Русский", "RU", "README.ru.md"),
]

T = {}

T["zh"] = {
 "title": "朝夕 Zhaoxi v{{VERSION}} 使用教程",
 "lede": "朝夕是一款离线优先的个人日程与习惯工具：一句话拆成事项，习惯用日历打卡，4×4 组件放在桌面；AI 只在你点击时调用你自己配置的 API。",
 "sections": [
  ("1. 安装与首次启动", [
    "下载 APK（约 {{APK_SIZE}}），系统要求 Android 8.0 及以上。在文件管理器中点开安装包，按提示允许「安装未知来源应用」。",
    "首次打开会进入权限体检页；页面只给出一条拆解示例，不会预置任何任务。点「进入朝夕」后，「今天」页是空白的，只有 3 个可编辑的习惯项目：签到学习、运动锻炼、戒烟戒酒。"
  ]),
  ("2. 权限体检：通知、精确闹钟、后台运行", [
    "在首启页或「我的 → 权限体检」中，可以逐项检测并前往开启：",
    "• 通知权限：任务提醒、作业截止与每日签到提醒；",
    "• 精确闹钟：准点触发提醒，未开启时系统可能延迟 1–3 分钟；",
    "• 后台运行：关闭电池优化，重启手机后仍能恢复已排期的提醒。",
    "小米 HyperOS / MIUI 请另外在系统设置中允许朝夕「自启动」并关闭省电限制；HarmonyOS 2–4 请在电池/应用启动管理中允许后台活动。"
  ]),
  ("3. 智能拆解：一句话变成事项卡片", [
    "点底部中央的「+」，输入一段话，例如：「我需要在明天之前完成高数作业；这周六要开一个会议；周天要把这个任务告知某某人。」然后点「开始拆解」。",
    "离线四道逻辑门会依次处理：时间门（明天 / 这周六 / 周天 / 下下周 / 月底 / 几点）、对象门（告知某某人 / 和导师讨论）、类型门（会议 / 作业 / 任务）与提醒门（会议提前 30 分钟、作业 60 分钟、任务 30 分钟；全天事项当天 09:00）。",
    "每张结果卡片都会显示命中的原始词句、日期、时间、对象与置信度；点「调整」可改标题、类型、日期、时刻、对象与备注。确认后点「上传全部」写入日历：含今天事项会回到今天页，否则跳到日历对应日期。",
    "没有写时间的任务默认排在今天；「之前 / 前」按截止时间处理（默认 23:59）。"
  ]),
  ("4. 习惯日历与 4×4 桌面组件", [
    "在首页右上角点靶心图标，或从「我的 → 习惯日历」进入。顶部标签切换习惯项目，点「+」可新建自定义习惯并选择图标与配色。",
    "在月历上点日期选中，再点底部「打卡」写入或取消；今天与过去日期可以打卡/补卡，未来日期会被拦截。连续天数按历史记录实时计算。",
    "添加桌面组件：在 App 的「桌面组件」页点「一键添加到桌面」，系统确认框会显示 4×4 预览，点「Add to home screen / 添加」即可；若桌面不支持一键添加，可长按桌面空白 → 小部件 / 桌面小部件 / 窗口小工具 → 搜索「朝夕」→ 拖到桌面。",
    "组件内操作：左上角标签切换项目；点日历上的日期直接打卡或取消；底部按钮针对选中日期（默认今天）；点「›」或月份文字会打开 App 的习惯日历页。",
    "兼容范围：Android 8.0+（已在 Android 16 模拟器 + Pixel Launcher 实测 4×4 添加、切标签、日期打卡与 App 同步）；小米 HyperOS / MIUI 与 HarmonyOS 2–4 使用同一套标准 AppWidget，预期可用但未做真机实测；HarmonyOS NEXT（5.x）不再兼容 APK，需要单独的鸿蒙原生版本。"
  ]),
  ("5. AI Agent：接入你自己的模型", [
    "在「我的 → AI Agent」中填写：Base URL（例如 https://api.openai.com/v1，或任意兼容 OpenAI Chat Completions 协议的服务地址）、API Key 与模型名称；点「测试连接」，成功后点「保存配置」。",
    "打开任意事项 → 事项详情 → 在「AI 助手」卡片选择「详细拆解」「作业教学」或「设计计划」。结果会按该模式输出：行动步骤与时间安排、概念讲解与分步演示、阶段里程碑与风险预案。",
    "隐私说明：只在你点击时发送当前事项的标题、类型、时间、对象、备注与原始表达；API Key 仅保存在本机，不写入导出文件，也不会经过任何第三方服务器。仅允许 https；本机调试可用 http://10.0.2.2、http://localhost 或 http://127.0.0.1。"
  ]),
  ("6. 徽章、数据导出与清空", [
    "「我的 → 坚持徽章」按历史最长连续签到永久点亮 12 枚徽章：起步 1 / 3 / 7 天；习惯 15 / 30 / 60 天；长期 100 / 180 / 365 天；终身 3 / 5 / 10 年。",
    "「我的 → 一键导出数据」会生成 JSON 备份并保存到「下载/朝夕备份/朝夕备份-YYYYMMDD-HHmm.json」，包含事项、签到、习惯打卡、昵称与每日提醒偏好，不包含 API Key。",
    "「清空全部数据」会清除事项、签到、习惯记录、昵称、提醒与 AI 配置，并恢复初始 3 个习惯项目。此操作不可撤销，建议先导出。"
  ]),
  ("7. 长按应用图标快捷方式", [
    "长按应用图标（应用抽屉或桌面）会出现 4 个快捷方式：智能拆解一段话、今日签到打卡、打开习惯日历、查看节奏与徽章。",
    "「今日签到打卡」会直接完成当天签到并撒礼花；「智能拆解一段话」直接打开输入页；另外两个分别打开习惯日历与节奏页。"
  ]),
  ("8. 常见问题", [
    "• 在系统小部件列表里找不到朝夕？请在 App 内「桌面组件」页点「一键添加到桌面」；部分厂商桌面会把小部件收在「桌面小工具 / 服务卡片 / 窗口小工具」里，搜索「朝夕」更快。HarmonyOS NEXT 不支持 APK。",
    "• 提醒不准时？请确认通知、精确闹钟、后台运行三项已开启，并在小米 / 华为系统中允许自启动、关闭省电限制。",
    "• AI 调用失败？检查 Base URL 是否以 https:// 开头（或为本机调试地址）、API Key 与模型名是否正确、网络是否可用。",
    "• 数据保存在哪里？全部在本机应用私有存储中，卸载会清除，请先「一键导出数据」。",
    "• 从旧版本覆盖安装后仍有旧演示任务？正式版不会自动删除手机里的旧数据，请在「我的」里执行一次「清空全部数据」。",
    "• 有 iOS 版本吗？本次仅交付 Android APK；iOS 需要单独使用 Swift 原生开发。"
  ])
 ]
}

T["en"] = {
 "title": "Zhaoxi v{{VERSION}} User Guide",
 "lede": "Zhaoxi is an offline-first personal planner and habit tracker: one sentence becomes scheduled tasks, habits live on a calendar, a 4×4 widget sits on your home screen, and AI runs only when you tap, using your own API.",
 "sections": [
  ("1. Install and first launch", [
    "Download the APK (about {{APK_SIZE}}). Android 8.0 or later is required. Open the file in your file manager and allow \"Install unknown apps\" when prompted.",
    "The first launch opens a permission check. It shows only one example sentence and preloads no tasks. After tapping \"Enter Zhaoxi\", Today is empty and you start with three editable habits: Study Check-in, Exercise, and Quit Smoking & Drinking."
  ]),
  ("2. Permission check: notifications, exact alarms, background", [
    "On the first-run page or under Me → Permission Check, review and enable each item:",
    "• Notifications: task reminders, homework deadlines and the daily check-in reminder.",
    "• Exact alarms: fires reminders on time; without it Android may delay them by 1–3 minutes.",
    "• Background: disables battery optimisation so scheduled reminders are restored after a reboot.",
    "On Xiaomi HyperOS / MIUI, also allow auto-start and disable battery saver for Zhaoxi. On HarmonyOS 2–4, allow background activity in battery / app launch settings."
  ]),
  ("3. Smart capture: one sentence into task cards", [
    "Tap the central \"+\" button, type a paragraph such as \"I need to finish my calculus homework before tomorrow; there is a meeting this Saturday; on Sunday I need to tell someone about this task\", then tap \"Start breakdown\".",
    "Four on-device gates run in order: time (tomorrow / this Saturday / Sunday / next-next week / end of month / 3 pm), people (tell someone / discuss with advisor), type (meeting / homework / task) and reminder (meetings 30 min ahead, homework 60 min, tasks 30 min; all-day items at 09:00 on the day).",
    "Each result card shows the matched phrase, date, time, person, type and confidence. Tap \"Adjust\" to edit title, type, date, time, person and notes. Tap \"Upload all\" to add them to the calendar: items due today return you to Today, otherwise the calendar jumps to that date.",
    "Items without a time are placed today by default. \"Before / by\" is treated as a deadline (23:59 by default)."
  ]),
  ("4. Habit calendar and the 4×4 home screen widget", [
    "Tap the target icon at the top-right of Today, or open Me → Habit Calendar. Switch habits with the tabs at the top; tap \"+\" to create a custom habit with its own icon and colour.",
    "Tap a date in the month grid to select it, then tap \"Check in\" to toggle it. Today and past dates can be checked or back-filled; future dates are blocked. Streaks update instantly from your history.",
    "To add the widget: open the in-app \"Widget\" page and tap \"Add to home screen\". The system dialog shows a 4×4 preview; confirm to place it. If your launcher does not support one-tap pinning, long-press an empty area → Widgets (or Desktop widgets / Window widgets on HarmonyOS) → search \"Zhaoxi\" → drag it out.",
    "Inside the widget: tap a tab to switch habit, tap a date to check in or undo directly, tap the bottom button to check in the selected date (today by default), and tap \"›\" or the month label to open the habit calendar.",
    "Compatibility: Android 8.0+ (4×4 placement, tab switching, date check-in and sync were tested on Android 16 with Pixel Launcher). Xiaomi HyperOS / MIUI and HarmonyOS 2–4 use the same standard AppWidget and are expected to work, but were not tested on physical devices. HarmonyOS NEXT (5.x) no longer runs APKs and needs a separate native HAP."
  ]),
  ("5. AI Agent: bring your own model", [
    "Open Me → AI Agent and enter a Base URL (for example https://api.openai.com/v1 or any OpenAI Chat Completions compatible endpoint), an API Key and a model name. Tap \"Test connection\", then \"Save\".",
    "Open any task → task details → choose \"Detailed breakdown\", \"Homework tutoring\" or \"Design a plan\" in the AI Assistant card. The result follows that mode: action steps and timing, concept explanation and worked steps, or milestones and risk plans.",
    "Privacy: only when you tap, the app sends the current task's title, type, time, person, notes and original phrase. The API Key stays on this device, is never written into exports, and is never sent to us. Only https is allowed; for local debugging http://10.0.2.2, http://localhost and http://127.0.0.1 are accepted."
  ]),
  ("6. Badges, export and reset", [
    "Me → Persistence badges unlocks 12 badges permanently from your longest streak: Beginner 1 / 3 / 7 days; Habit 15 / 30 / 60 days; Long-term 100 / 180 / 365 days; Lifetime 3 / 5 / 10 years.",
    "Me → One-tap export writes a JSON backup to Download/ZhaoxiBackup (folder 朝夕备份): tasks, check-ins, habit records, nickname and daily reminder preferences, but never the API key.",
    "Clear all data removes tasks, check-ins, habit records, nickname, reminder settings and AI configuration, and restores the three starter habits. This cannot be undone, so export first."
  ]),
  ("7. Long-press shortcuts", [
    "Long-press the app icon (in the app drawer or on the home screen) to reveal four shortcuts: Smart capture, Today's check-in, Open habit calendar, and View rhythm & badges.",
    "Today's check-in completes the daily check-in immediately with confetti; Smart capture opens the input screen directly; the other two open the habit calendar and rhythm pages."
  ]),
  ("8. FAQ", [
    "• Cannot find the widget? Use \"Add to home screen\" inside the app's Widget page. Some launchers group widgets under Desktop widgets / Service widgets / Window widgets; searching \"Zhaoxi\" is faster. HarmonyOS NEXT does not support APKs.",
    "• Reminders are late? Enable notifications, exact alarms and background, and allow auto-start while disabling battery saver on Xiaomi / Huawei.",
    "• AI call fails? Check that the Base URL starts with https:// (or is a local debug address), that the API key and model name are correct, and that the network works.",
    "• Where is my data? Everything is stored privately on this device. Uninstalling removes it, so export first.",
    "• Old demo tasks remain after an over-install? The release build does not delete old local data automatically; run \"Clear all data\" once under Me.",
    "• Is there an iOS version? This release ships an Android APK only; iOS would require a separate native Swift app."
  ])
 ]
}

T["ja"] = {
 "title": "朝夕 Zhaoxi v{{VERSION}} 使い方ガイド",
 "lede": "朝夕はオフラインファーストの予定・習慣管理アプリです。ひとことから予定を作成し、習慣はカレンダーで記録し、4×4 ウィジェットをホーム画面に置けます。AI はタップしたときだけ、あなた自身の API を呼び出します。",
 "sections": [
  ("1. インストールと初回起動", [
    "APK（約 {{APK_SIZE}}）をダウンロードします。Android 8.0 以上が必要です。ファイル管理アプリで開き、「提供元不明のアプリのインストール」を許可してください。",
    "初回起動時は権限チェック画面が開きます。例文が 1 つ表示されるだけで、タスクは一切登録されていません。「朝夕をはじめる」をタップすると「今日」は空で、編集可能な習慣が 3 つ（学習チェックイン、運動、禁煙・禁酒）用意されます。"
  ]),
  ("2. 権限チェック：通知・正確なアラーム・バックグラウンド", [
    "初回画面または「マイ → 権限チェック」で、次の 3 項目を確認・有効化できます。",
    "• 通知：タスクのリマインダー、宿題の締切、毎日のチェックイン通知に使用します。",
    "• 正確なアラーム：リマインダーを時刻どおりに通知します。未許可の場合、1〜3 分遅れることがあります。",
    "• バックグラウンド：バッテリー最適化を解除し、再起動後も予約済みリマインダーを復元します。",
    "Xiaomi HyperOS / MIUI では「自動起動」を許可し、省電力制限をオフにしてください。HarmonyOS 2〜4 ではバッテリー／アプリ起動設定でバックグラウンド動作を許可してください。"
  ]),
  ("3. スマート分解：ひとことをカードに", [
    "画面下中央の「+」をタップし、「明日までに数学の宿題を終わらせる；今週土曜に会議；日曜にこのタスクを〇〇さんに伝える」のような文章を入力して「分解を開始」をタップします。",
    "オフラインの 4 つの判定（時間・相手・種類・リマインダー）が順に働きます。時間は「明日／今週土曜／日曜／再来週／月末／15 時」など、相手は「〇〇さんに伝える／指導教員と相談」など、種類は会議／宿題／タスクを判定し、リマインダーは会議 30 分前、宿題 60 分前、タスク 30 分前、終日項目は当日 09:00 に設定します。",
    "結果カードには一致した語句・日付・時刻・相手・種類・信頼度が表示されます。「調整」でタイトル、種類、日付、時刻、相手、メモを修正できます。「すべてアップロード」でカレンダーに登録され、今日の項目があれば「今日」へ、なければカレンダーの該当日へ移動します。",
    "時刻の指定がない項目は今日に入ります。「まで／以前」は締切として扱い、既定は 23:59 です。"
  ]),
  ("4. 習慣カレンダーと 4×4 ホームウィジェット", [
    "「今日」右上のターゲットアイコン、または「マイ → 習慣カレンダー」から開きます。上部のタブで習慣を切り替え、「+」でアイコンと色を選んで新しい習慣を作成できます。",
    "月カレンダーで日付を選び、下部の「チェックイン」で記録・取消します。今日と過去日は記録・補記可能で、未来日はブロックされます。連続日数は履歴から即時計算されます。",
    "ウィジェットの追加：アプリ内「ウィジェット」ページの「ホーム画面に追加」をタップすると、4×4 のプレビュー付き確認ダイアログが出ます。「追加」で配置されます。ワンタップ追加に非対応の場合は、ホーム画面の空白を長押し → ウィジェット（HarmonyOS ではウィンドウウィジェット／サービスカード）→「朝夕」を検索 → ドラッグします。",
    "ウィジェット内：タブで習慣切替、日付をタップで直接チェックイン／取消、下部ボタンで選択日（既定は今日）をチェックイン、「›」または月表示をタップでアプリの習慣カレンダーを開きます。",
    "対応範囲：Android 8.0 以上（Android 16 エミュレーター＋Pixel Launcher で 4×4 追加、タブ切替、日付チェックイン、アプリ同期を実測済み）。Xiaomi HyperOS / MIUI と HarmonyOS 2〜4 は同じ標準 AppWidget を使用するため動作が見込まれますが、実機検証は未実施です。HarmonyOS NEXT（5.x）は APK 非対応で、別途ネイティブ HAP が必要です。"
  ]),
  ("5. AI Agent：自分のモデルを接続", [
    "「マイ → AI Agent」で Base URL（例：https://api.openai.com/v1、または OpenAI Chat Completions 互換の任意のエンドポイント）、API Key、モデル名を入力し、「接続テスト」→「設定を保存」をタップします。",
    "任意のタスク → 詳細 → 「AI アシスタント」カードで「詳細分解」「宿題の解説」「計画を作成」を選びます。モードに応じて、行動手順と時間配分、概念解説と解法手順、マイルストーンとリスク対策を出力します。",
    "プライバシー：タップしたときだけ、現在のタスクのタイトル・種類・日時・相手・メモ・元の表現を送信します。API Key は端末内のみに保存され、エクスポートに含まれず、第三者サーバーも経由しません。https のみ許可し、ローカル検証用に http://10.0.2.2、http://localhost、http://127.0.0.1 のみ例外です。"
  ]),
  ("6. バッジ・データのエクスポート・初期化", [
    "「マイ → 継続バッジ」では、過去最長の連続チェックインに応じて 12 個のバッジが永続的に解放されます：初級 1 / 3 / 7 日、習慣 15 / 30 / 60 日、長期 100 / 180 / 365 日、生涯 3 / 5 / 10 年。",
    "「マイ → データをワンクリック書き出し」は JSON バックアップを「Download/朝夕备份/朝夕备份-YYYYMMDD-HHmm.json」に保存します。タスク、チェックイン、習慣記録、ニックネーム、毎日のリマインダー設定を含み、API Key は含みません。",
    "「すべてのデータを消去」はタスク、チェックイン、習慣記録、ニックネーム、リマインダー、AI 設定を消去し、初期の 3 習慣に戻します。元に戻せないため、先にエクスポートしてください。"
  ]),
  ("7. アイコン長押しショートカット", [
    "アプリアイコンを長押しすると 4 つのショートカットが表示されます：スマート分解、今日のチェックイン、習慣カレンダーを開く、リズムとバッジを見る。",
    "「今日のチェックイン」はその場でチェックインを完了して紙吹雪を表示します。「スマート分解」は入力画面を直接開きます。"
  ]),
  ("8. よくある質問", [
    "• ウィジェット一覧で見つからない場合は、アプリ内「ウィジェット」ページの「ホーム画面に追加」を使ってください。ランチャーによっては「デスクトップウィジェット／サービスカード／ウィンドウウィジェット」にまとめられています。「朝夕」で検索すると早いです。HarmonyOS NEXT は APK 非対応です。",
    "• リマインダーが遅れる場合は、通知・正確なアラーム・バックグラウンドの 3 項目を有効にし、Xiaomi／Huawei では自動起動を許可して省電力制限を解除してください。",
    "• AI が失敗する場合は、Base URL が https:// で始まるか（またはローカル検証用アドレスか）、API Key とモデル名、通信環境を確認してください。",
    "• データの保存先は端末内のプライベート領域です。アンインストールで消えるため、事前にエクスポートしてください。",
    "• 旧バージョンを上書きしたらデモ用タスクが残っている場合は、「マイ」で一度「すべてのデータを消去」を実行してください。",
    "• iOS 版はありますか？今回は Android APK のみの提供です。iOS は別途 Swift によるネイティブ開発が必要です。"
  ])
 ]
}

T["ko"] = {
 "title": "Zhaoxi v{{VERSION}} 사용 가이드",
 "lede": "Zhaoxi는 오프라인 우선 개인 일정·습관 관리 앱입니다. 한 문장이 일정 카드가 되고, 습관은 달력으로 기록하며, 4×4 위젯을 홈 화면에 둘 수 있습니다. AI는 탭할 때만 사용자가 설정한 API를 호출합니다.",
 "sections": [
  ("1. 설치 및 첫 실행", [
    "APK(약 {{APK_SIZE}})를 다운로드합니다. Android 8.0 이상이 필요합니다. 파일 관리자에서 설치 파일을 열고 '출처를 알 수 없는 앱 설치'를 허용하세요.",
    "첫 실행 시 권한 점검 화면이 열립니다. 예시 문장 하나만 보여 주며 어떤 할 일도 미리 넣지 않습니다. 'Zhaoxi 시작하기'를 누르면 오늘 화면은 비어 있고, 편집 가능한 습관 3개(학습 체크인, 운동, 금연·금주)가 기본으로 있습니다."
  ]),
  ("2. 권한 점검: 알림, 정확한 알람, 백그라운드", [
    "첫 실행 화면 또는 '내 정보 → 권한 점검'에서 항목별로 확인하고 켤 수 있습니다.",
    "• 알림: 할 일 알림, 과제 마감, 매일 체크인 알림에 사용합니다.",
    "• 정확한 알람: 알림을 제시간에 보냅니다. 꺼져 있으면 시스템이 1~3분 늦출 수 있습니다.",
    "• 백그라운드: 배터리 최적화를 해제해 재부팅 후에도 예약된 알림을 복원합니다.",
    "Xiaomi HyperOS / MIUI에서는 '자동 시작'을 허용하고 절전 제한을 끄세요. HarmonyOS 2~4에서는 배터리/앱 시작 관리에서 백그라운드 활동을 허용하세요."
  ]),
  ("3. 스마트 분해: 한 문장을 카드로", [
    "하단 가운데 '+'를 누르고 '내일 전까지 미적분 과제를 끝내야 해; 이번 토요일에 회의가 있어; 일요일에 이 일을 누군가에게 알려야 해' 같은 문단을 입력한 뒤 '분해 시작'을 누릅니다.",
    "오프라인 4단계 규칙이 차례로 작동합니다. 시간(내일/이번 토요일/일요일/다다음 주/월말/오후 3시), 대상(누군가에게 알리기/지도 교수와 상의), 유형(회의/과제/할 일), 알림(회의 30분 전, 과제 60분 전, 할 일 30분 전, 종일 항목은 당일 09:00).",
    "결과 카드에는 일치한 원문 표현, 날짜, 시간, 대상, 유형, 신뢰도가 표시됩니다. '조정'을 눌러 제목, 유형, 날짜, 시간, 대상, 메모를 고칠 수 있습니다. '모두 업로드'를 누르면 달력에 저장되고, 오늘 항목이 있으면 오늘로, 없으면 달력의 해당 날짜로 이동합니다.",
    "시간을 쓰지 않은 항목은 오늘로 기본 설정됩니다. '이전/까지'는 마감으로 처리하며 기본값은 23:59입니다."
  ]),
  ("4. 습관 달력과 4×4 홈 화면 위젯", [
    "'오늘' 오른쪽 위 과녁 아이콘 또는 '내 정보 → 습관 달력'으로 들어갑니다. 상단 탭으로 습관을 바꾸고 '+'로 아이콘과 색상을 골라 새 습관을 만들 수 있습니다.",
    "달력에서 날짜를 선택한 뒤 아래 '체크인'을 눌러 기록하거나 취소합니다. 오늘과 과거 날짜는 체크인/소급 기록이 가능하고 미래 날짜는 막힙니다. 연속 일수는 기록에서 즉시 계산됩니다.",
    "위젯 추가: 앱의 '위젯' 화면에서 '홈 화면에 추가'를 누르면 4×4 미리보기가 있는 시스템 확인창이 뜹니다. '추가'를 누르면 배치됩니다. 원터치 추가가 지원되지 않는 런처라면 홈 화면 빈 곳을 길게 눌러 → 위젯(또는 데스크톱 위젯/윈도우 위젯) → 'Zhaoxi' 검색 → 드래그하세요.",
    "위젯 안에서: 탭으로 습관 전환, 날짜를 눌러 바로 체크인/취소, 아래 버튼으로 선택한 날짜(기본 오늘) 체크인, '›' 또는 월 표시를 눌러 앱의 습관 달력 열기.",
    "호환 범위: Android 8.0+ (Android 16 에뮬레이터 + Pixel Launcher에서 4×4 추가, 탭 전환, 날짜 체크인, 앱 동기화 실측). Xiaomi HyperOS / MIUI와 HarmonyOS 2~4는 같은 표준 AppWidget을 사용하므로 동작할 것으로 예상하지만 실기기 검증은 하지 않았습니다. HarmonyOS NEXT(5.x)는 APK를 지원하지 않아 별도 네이티브 HAP가 필요합니다."
  ]),
  ("5. AI Agent: 내 모델 연결", [
    "'내 정보 → AI Agent'에서 Base URL(예: https://api.openai.com/v1 또는 OpenAI Chat Completions 호환 엔드포인트), API Key, 모델 이름을 입력하고 '연결 테스트' 후 '설정 저장'을 누릅니다.",
    "아무 할 일이나 열어 → 상세 → 'AI 어시스턴트' 카드에서 '상세 분해', '과제 학습', '계획 설계'를 선택합니다. 모드에 따라 실행 단계와 시간 배분, 개념 설명과 풀이 과정, 단계별 마일스톤과 위험 대응을 출력합니다.",
    "개인정보: 탭할 때만 현재 항목의 제목, 유형, 시간, 대상, 메모, 원문 표현을 전송합니다. API Key는 기기에만 저장되고 내보내기 파일에 포함되지 않으며 제3자 서버를 거치지 않습니다. https만 허용하며 로컬 디버깅용 http://10.0.2.2, http://localhost, http://127.0.0.1만 예외입니다."
  ]),
  ("6. 배지, 데이터 내보내기, 초기화", [
    "'내 정보 → 지속 배지'는 역대 최장 연속 체크인에 따라 12개 배지를 영구히 해금합니다: 입문 1/3/7일, 습관 15/30/60일, 장기 100/180/365일, 평생 3/5/10년.",
    "'내 정보 → 원클릭 데이터 내보내기'는 JSON 백업을 'Download/朝夕备份/朝夕备份-YYYYMMDD-HHmm.json'에 저장합니다. 할 일, 체크인, 습관 기록, 닉네임, 매일 알림 설정이 포함되며 API Key는 포함되지 않습니다.",
    "'모든 데이터 지우기'는 할 일, 체크인, 습관 기록, 닉네임, 알림, AI 설정을 지우고 기본 습관 3개로 되돌립니다. 되돌릴 수 없으니 먼저 내보내세요."
  ]),
  ("7. 앱 아이콘 길게 눌러 바로가기", [
    "앱 아이콘을 길게 누르면 바로가기 4개가 나타납니다: 스마트 분해, 오늘 체크인, 습관 달력 열기, 리듬과 배지 보기.",
    "'오늘 체크인'은 즉시 체크인을 완료하고 색종이를 띄웁니다. '스마트 분해'는 입력 화면을 바로 엽니다."
  ]),
  ("8. 자주 묻는 질문", [
    "• 위젯 목록에서 Zhaoxi를 찾을 수 없나요? 앱의 '위젯' 화면에서 '홈 화면에 추가'를 사용하세요. 일부 런처는 '데스크톱 위젯/서비스 카드/윈도우 위젯'에 모아 두므로 'Zhaoxi' 검색이 빠릅니다. HarmonyOS NEXT는 APK를 지원하지 않습니다.",
    "• 알림이 늦나요? 알림, 정확한 알람, 백그라운드 3가지를 켜고 Xiaomi/화웨이에서 자동 시작 허용 및 절전 제한 해제를 확인하세요.",
    "• AI 호출이 실패하나요? Base URL이 https://로 시작하는지(또는 로컬 주소인지), API Key와 모델 이름, 네트워크를 확인하세요.",
    "• 데이터는 어디에 저장되나요? 기기 내부 비공개 저장소에만 저장됩니다. 앱을 삭제하면 사라지므로 먼저 내보내세요.",
    "• 구버전 위에 설치했더니 예전 데모 할 일이 남아 있나요? 정식 버전은 기존 로컬 데이터를 자동 삭제하지 않습니다. '내 정보'에서 '모든 데이터 지우기'를 한 번 실행하세요.",
    "• iOS 버전이 있나요? 이번에는 Android APK만 제공합니다. iOS는 별도 Swift 네이티브 개발이 필요합니다."
  ])
 ]
}

T["es"] = {
 "title": "Guía de usuario de Zhaoxi v{{VERSION}}",
 "lede": "Zhaoxi es una app de planificación y hábitos que funciona primero sin conexión: una frase se convierte en tareas programadas, los hábitos viven en un calendario, un widget 4×4 se queda en tu pantalla de inicio y la IA solo se ejecuta cuando pulsas, usando tu propia API.",
 "sections": [
  ("1. Instalación y primera apertura", [
    "Descarga el APK (unos {{APK_SIZE}}). Requiere Android 8.0 o superior. Ábrelo desde el gestor de archivos y permite «Instalar apps desconocidas».",
    "En el primer inicio se muestra una revisión de permisos. Solo incluye una frase de ejemplo y no precarga ninguna tarea. Al pulsar «Entrar en Zhaoxi», Hoy aparece vacío y empiezas con tres hábitos editables: Estudio, Ejercicio y Dejar de fumar y beber."
  ]),
  ("2. Revisión de permisos: notificaciones, alarmas exactas, segundo plano", [
    "En la pantalla inicial o en Yo → Revisión de permisos puedes comprobar y activar cada punto:",
    "• Notificaciones: recordatorios de tareas, entregas y aviso diario de registro.",
    "• Alarmas exactas: dispara los recordatorios a tiempo; sin permisos Android puede retrasarlos 1–3 minutos.",
    "• Segundo plano: desactiva la optimización de batería para restaurar los recordatorios tras reiniciar.",
    "En Xiaomi HyperOS / MIUI permite también el inicio automático y desactiva el ahorro de batería. En HarmonyOS 2–4 permite la actividad en segundo plano en los ajustes de batería/inicio de apps."
  ]),
  ("3. Desglose inteligente: una frase en tarjetas", [
    "Pulsa el botón central «+», escribe un párrafo como «Tengo que terminar los deberes de cálculo antes de mañana; este sábado hay una reunión; el domingo debo avisar a alguien de esta tarea» y pulsa «Empezar desglose».",
    "Cuatro filtros locales actúan en orden: tiempo (mañana / este sábado / domingo / en dos semanas / fin de mes / 15:00), persona (avisar a alguien / hablar con el tutor), tipo (reunión / deberes / tarea) y recordatorio (reunión 30 min antes, deberes 60 min, tareas 30 min; todo el día a las 09:00).",
    "Cada tarjeta muestra la frase detectada, fecha, hora, persona, tipo y confianza. Pulsa «Ajustar» para cambiar título, tipo, fecha, hora, persona y notas. Al pulsar «Subir todo» se guardan en el calendario: si hay algo para hoy vuelves a Hoy; si no, el calendario salta a esa fecha.",
    "Las tareas sin hora se colocan hoy. «Antes de / para» se trata como fecha límite (23:59 por defecto)."
  ]),
  ("4. Calendario de hábitos y widget 4×4", [
    "Pulsa el icono de diana arriba a la derecha en Hoy o abre Yo → Calendario de hábitos. Cambia de hábito con las pestañas; pulsa «+» para crear uno propio con icono y color.",
    "Toca una fecha en la cuadrícula y pulsa «Registrar» abajo para marcarla o desmarcarla. Hoy y fechas pasadas se pueden marcar o rellenar; las futuras se bloquean. La racha se calcula al instante.",
    "Para añadir el widget: en la página «Widget» de la app pulsa «Añadir a la pantalla de inicio». El diálogo del sistema muestra una vista previa 4×4; confirma. Si tu launcher no permite fijarlo con un toque, mantén pulsado un hueco → Widgets (o Widgets de escritorio / Widgets de ventana en HarmonyOS) → busca «Zhaoxi» → arrastra.",
    "Dentro del widget: toca una pestaña para cambiar de hábito; toca una fecha para registrar o deshacer directamente; el botón inferior registra la fecha seleccionada (hoy por defecto); pulsa «›» o el mes para abrir el calendario de hábitos.",
    "Compatibilidad: Android 8.0+ (colocación 4×4, cambio de pestañas, registro por fecha y sincronización probados en Android 16 con Pixel Launcher). Xiaomi HyperOS / MIUI y HarmonyOS 2–4 usan el mismo AppWidget estándar y deberían funcionar, aunque no se probaron en dispositivos físicos. HarmonyOS NEXT (5.x) ya no ejecuta APK y necesita un HAP nativo aparte."
  ]),
  ("5. Agente de IA: trae tu propio modelo", [
    "En Yo → AI Agent introduce una Base URL (por ejemplo https://api.openai.com/v1 o cualquier endpoint compatible con OpenAI Chat Completions), la API Key y el nombre del modelo. Pulsa «Probar conexión» y luego «Guardar».",
    "Abre cualquier tarea → detalle → elige «Desglose detallado», «Tutoría de deberes» o «Diseñar un plan» en la tarjeta AI Assistant. El resultado sigue ese modo: pasos y tiempos, explicación con resolución guiada o hitos y planes de riesgo.",
    "Privacidad: solo al pulsar se envían el título, tipo, hora, persona, notas y frase original de la tarea actual. La API Key permanece en el dispositivo, nunca se incluye en las exportaciones ni pasa por servidores nuestros. Solo se permite https; para depuración local se aceptan http://10.0.2.2, http://localhost y http://127.0.0.1."
  ]),
  ("6. Insignias, exportación y borrado", [
    "Yo → Insignias desbloquea de forma permanente 12 insignias según tu racha más larga: Inicio 1 / 3 / 7 días; Hábito 15 / 30 / 60 días; Largo plazo 100 / 180 / 365 días; Toda la vida 3 / 5 / 10 años.",
    "Yo → Exportar datos con un toque guarda una copia JSON en Download/朝夕备份 (carpeta 朝夕备份) con tareas, registros, hábitos, apodo y preferencias de recordatorio diario; nunca incluye la API Key.",
    "Borrar todos los datos elimina tareas, registros, hábitos, apodo, recordatorios y configuración de IA, y restaura los tres hábitos iniciales. No se puede deshacer: exporta antes."
  ]),
  ("7. Atajos al mantener pulsado el icono", [
    "Mantén pulsado el icono de la app para ver cuatro atajos: Desglose inteligente, Registro de hoy, Abrir calendario de hábitos y Ver ritmo e insignias.",
    "«Registro de hoy» completa el registro diario al instante con confeti; «Desglose inteligente» abre directamente la pantalla de entrada."
  ]),
  ("8. Preguntas frecuentes", [
    "• ¿No encuentras el widget? Usa «Añadir a la pantalla de inicio» dentro de la página Widget. Algunos launchers agrupan los widgets en «Widgets de escritorio / Widgets de servicio / Widgets de ventana»; buscar «Zhaoxi» es más rápido. HarmonyOS NEXT no admite APK.",
    "• ¿Los recordatorios llegan tarde? Activa notificaciones, alarmas exactas y segundo plano; en Xiaomi/Huawei permite el inicio automático y desactiva el ahorro de batería.",
    "• ¿Falla la IA? Comprueba que la Base URL empiece por https:// (o sea una dirección local de depuración), que la clave y el modelo sean correctos y que haya red.",
    "• ¿Dónde están mis datos? Solo en el almacenamiento privado del dispositivo. Desinstalar los borra; exporta antes.",
    "• ¿Quedan tareas de demostración tras instalar encima? La versión estable no borra los datos locales antiguos; ejecuta una vez «Borrar todos los datos» en Yo.",
    "• ¿Hay versión para iOS? Esta entrega es solo un APK de Android; iOS requeriría una app nativa en Swift."
  ])
 ]
}

T["fr"] = {
 "title": "Guide d'utilisation de Zhaoxi v{{VERSION}}",
 "lede": "Zhaoxi est une application de planning et d'habitudes qui fonctionne d'abord hors ligne : une phrase devient des tâches planifiées, les habitudes vivent dans un calendrier, un widget 4×4 reste sur l'écran d'accueil et l'IA ne s'exécute que lorsque vous appuyez, avec votre propre API.",
 "sections": [
  ("1. Installation et premier lancement", [
    "Téléchargez l'APK (environ {{APK_SIZE}}). Android 8.0 ou plus est requis. Ouvrez le fichier depuis le gestionnaire de fichiers et autorisez « Installer des applications inconnues ».",
    "Au premier lancement, un contrôle des autorisations s'affiche. Il ne contient qu'une phrase d'exemple et ne précharge aucune tâche. Après « Entrer dans Zhaoxi », Aujourd'hui est vide et trois habitudes modifiables sont créées : Étude, Sport et Arrêter de fumer et boire."
  ]),
  ("2. Contrôle des autorisations : notifications, alarmes exactes, arrière-plan", [
    "Sur l'écran initial ou dans Moi → Contrôle des autorisations, vérifiez et activez chaque élément :",
    "• Notifications : rappels de tâches, échéances de devoirs et rappel quotidien de pointage.",
    "• Alarmes exactes : déclenche les rappels à l'heure ; sans elles, Android peut les retarder de 1 à 3 minutes.",
    "• Arrière-plan : désactive l'optimisation de la batterie pour restaurer les rappels après un redémarrage.",
    "Sur Xiaomi HyperOS / MIUI, autorisez aussi le démarrage automatique et désactivez l'économie de batterie. Sur HarmonyOS 2–4, autorisez l'activité en arrière-plan dans les réglages batterie/démarrage des applis."
  ]),
  ("3. Décomposition intelligente : une phrase en cartes", [
    "Appuyez sur le « + » central, saisissez un paragraphe comme « Je dois finir mes devoirs de maths avant demain ; il y a une réunion ce samedi ; dimanche je dois prévenir quelqu'un de cette tâche », puis « Lancer l'analyse ».",
    "Quatre filtres hors ligne s'enchaînent : temps (demain / ce samedi / dimanche / dans deux semaines / fin du mois / 15 h), personne (prévenir quelqu'un / en parler au tuteur), type (réunion / devoirs / tâche) et rappel (réunion 30 min avant, devoirs 60 min, tâches 30 min ; journée entière à 09:00).",
    "Chaque carte affiche l'expression reconnue, la date, l'heure, la personne, le type et la confiance. « Ajuster » permet de modifier titre, type, date, heure, personne et notes. « Tout envoyer » les ajoute au calendrier : retour à Aujourd'hui s'il y a des tâches du jour, sinon le calendrier saute à la date concernée.",
    "Les tâches sans heure sont placées aujourd'hui. « Avant / d'ici » est traité comme une échéance (23:59 par défaut)."
  ]),
  ("4. Calendrier d'habitudes et widget 4×4", [
    "Appuyez sur l'icône cible en haut à droite d'Aujourd'hui ou ouvrez Moi → Calendrier d'habitudes. Changez d'habitude avec les onglets ; « + » crée une habitude personnalisée avec icône et couleur.",
    "Touchez une date dans le mois puis « Pointer » en bas pour l'activer ou l'annuler. Aujourd'hui et le passé sont autorisés, le futur est bloqué. La série est recalculée instantanément.",
    "Ajouter le widget : dans la page « Widget » de l'app, appuyez sur « Ajouter à l'écran d'accueil ». La boîte système affiche un aperçu 4×4 ; confirmez. Si votre lanceur ne permet pas l'ajout en un geste, appuyez longuement sur un espace vide → Widgets (ou Widgets de bureau / Widgets de fenêtre sur HarmonyOS) → cherchez « Zhaoxi » → faites glisser.",
    "Dans le widget : un onglet change d'habitude, toucher une date pointe ou annule directement, le bouton du bas pointe la date sélectionnée (aujourd'hui par défaut), « › » ou le mois ouvre le calendrier d'habitudes de l'app.",
    "Compatibilité : Android 8.0+ (ajout 4×4, changement d'onglet, pointage par date et synchronisation testés sur Android 16 avec Pixel Launcher). Xiaomi HyperOS / MIUI et HarmonyOS 2–4 utilisent le même AppWidget standard et devraient fonctionner, sans test sur appareil réel. HarmonyOS NEXT (5.x) n'exécute plus les APK et exige un HAP natif distinct."
  ]),
  ("5. Agent IA : apportez votre propre modèle", [
    "Dans Moi → AI Agent, saisissez une Base URL (par exemple https://api.openai.com/v1 ou tout point de terminaison compatible OpenAI Chat Completions), une clé API et un nom de modèle. Appuyez sur « Tester la connexion » puis « Enregistrer ».",
    "Ouvrez une tâche → détails → choisissez « Décomposition détaillée », « Aide aux devoirs » ou « Concevoir un plan » dans la carte AI Assistant. Le résultat suit ce mode : étapes et timing, explication et résolution guidée, ou jalons et plans de risque.",
    "Confidentialité : uniquement sur appui, l'app envoie le titre, le type, l'heure, la personne, les notes et la phrase d'origine de la tâche en cours. La clé API reste sur l'appareil, n'est jamais incluse dans les exports et ne transite par aucun serveur tiers. Seul https est autorisé ; pour le débogage local, http://10.0.2.2, http://localhost et http://127.0.0.1 sont acceptés."
  ]),
  ("6. Badges, export et réinitialisation", [
    "Moi → Badges débloque définitivement 12 badges selon votre plus longue série : Début 1 / 3 / 7 jours ; Habitude 15 / 30 / 60 jours ; Long terme 100 / 180 / 365 jours ; Toute une vie 3 / 5 / 10 ans.",
    "Moi → Exporter les données en un geste écrit une sauvegarde JSON dans Download/朝夕备份 (dossier 朝夕备份) : tâches, pointages, habitudes, pseudo et préférences de rappel quotidien, sans la clé API.",
    "Effacer toutes les données supprime tâches, pointages, habitudes, pseudo, rappels et configuration IA, et restaure les trois habitudes initiales. Action irréversible : exportez d'abord."
  ]),
  ("7. Raccourcis par appui long sur l'icône", [
    "Un appui long sur l'icône affiche quatre raccourcis : Décomposition intelligente, Pointage du jour, Ouvrir le calendrier d'habitudes et Voir rythme et badges.",
    "« Pointage du jour » valide immédiatement le pointage avec des confettis ; « Décomposition intelligente » ouvre directement la saisie."
  ]),
  ("8. FAQ", [
    "• Widget introuvable ? Utilisez « Ajouter à l'écran d'accueil » dans la page Widget. Certains lanceurs regroupent les widgets sous Widgets de bureau / Widgets de service / Widgets de fenêtre ; chercher « Zhaoxi » est plus rapide. HarmonyOS NEXT ne prend pas en charge les APK.",
    "• Rappels en retard ? Activez notifications, alarmes exactes et arrière-plan ; sur Xiaomi/Huawei autorisez le démarrage automatique et désactivez l'économie de batterie.",
    "• L'IA échoue ? Vérifiez que la Base URL commence par https:// (ou est une adresse locale de débogage), que la clé et le modèle sont corrects et que le réseau fonctionne.",
    "• Où sont mes données ? Uniquement dans le stockage privé de l'appareil. La désinstallation les efface : exportez d'abord.",
    "• D'anciennes tâches de démo restent après une réinstallation ? La version stable ne supprime pas les anciennes données locales ; exécutez une fois « Effacer toutes les données » dans Moi.",
    "• Version iOS ? Cette livraison est un APK Android uniquement ; iOS nécessiterait une app native en Swift."
  ])
 ]
}

T["de"] = {
 "title": "Zhaoxi v{{VERSION}} Benutzerhandbuch",
 "lede": "Zhaoxi ist eine offline-first Planungs- und Gewohnheits-App: Ein Satz wird zu geplanten Aufgaben, Gewohnheiten leben in einem Kalender, ein 4×4-Widget bleibt auf dem Startbildschirm und KI läuft nur auf Tippen mit deiner eigenen API.",
 "sections": [
  ("1. Installation und erster Start", [
    "Lade die APK herunter (ca. {{APK_SIZE}}). Erforderlich ist Android 8.0 oder neuer. Öffne die Datei im Dateimanager und erlaube „Unbekannte Apps installieren“.",
    "Beim ersten Start erscheint eine Berechtigungsprüfung. Sie zeigt nur einen Beispielsatz und legt keine Aufgaben an. Nach „Zhaoxi starten“ ist Heute leer, und drei bearbeitbare Gewohnheiten stehen bereit: Lernen, Sport und Rauchen & Trinken aufhören."
  ]),
  ("2. Berechtigungsprüfung: Benachrichtigungen, exakte Alarme, Hintergrund", [
    "Auf dem Startbildschirm oder unter Ich → Berechtigungsprüfung kannst du jeden Punkt prüfen und aktivieren:",
    "• Benachrichtigungen: Aufgaben-Erinnerungen, Hausaufgaben-Fristen und tägliche Check-in-Erinnerung.",
    "• Exakte Alarme: erinnert pünktlich; ohne Freigabe kann Android um 1–3 Minuten verzögern.",
    "• Hintergrund: deaktiviert die Akku-Optimierung, damit geplante Erinnerungen nach einem Neustart wiederhergestellt werden.",
    "Erlaube bei Xiaomi HyperOS / MIUI zusätzlich den Autostart und deaktiviere den Energiesparmodus. Erlaube bei HarmonyOS 2–4 Hintergrundaktivität in den Akku-/App-Start-Einstellungen."
  ]),
  ("3. Smart Capture: ein Satz wird zu Aufgabenkarten", [
    "Tippe auf „+“ in der Mitte, gib einen Absatz ein, z. B. „Ich muss die Mathe-Hausaufgaben bis morgen fertig haben; diesen Samstag ist eine Besprechung; am Sonntag muss ich jemandem diese Aufgabe mitteilen“, und tippe auf „Analyse starten“.",
    "Vier Offline-Regeln laufen nacheinander: Zeit (morgen / diesen Samstag / Sonntag / übernächste Woche / Monatsende / 15 Uhr), Person (jemandem mitteilen / mit Betreuer sprechen), Typ (Besprechung / Hausaufgabe / Aufgabe) und Erinnerung (Besprechung 30 Min. vorher, Hausaufgaben 60 Min., Aufgaben 30 Min.; ganztägig um 09:00).",
    "Jede Karte zeigt die erkannte Formulierung, Datum, Uhrzeit, Person, Typ und Konfidenz. „Anpassen“ ändert Titel, Typ, Datum, Uhrzeit, Person und Notizen. „Alle hochladen“ schreibt sie in den Kalender: Aufgaben für heute führen zu Heute zurück, sonst springt der Kalender zum Datum.",
    "Aufgaben ohne Uhrzeit landen heute. „Vor / bis“ gilt als Frist (standardmäßig 23:59)."
  ]),
  ("4. Gewohnheitskalender und 4×4-Widget", [
    "Tippe oben rechts in Heute auf das Ziel-Symbol oder öffne Ich → Gewohnheitskalender. Wechsle Gewohnheiten über die Reiter; „+“ legt eine eigene Gewohnheit mit Symbol und Farbe an.",
    "Tippe im Monatsraster auf ein Datum und dann unten auf „Einchecken“, um es zu setzen oder zu entfernen. Heute und Vergangenheit sind erlaubt, Zukunft wird blockiert. Serien werden sofort neu berechnet.",
    "Widget hinzufügen: Öffne in der App die Seite „Widget“ und tippe auf „Zum Startbildschirm hinzufügen“. Der Systemdialog zeigt eine 4×4-Vorschau; bestätige. Wenn dein Launcher kein Ein-Tipp-Anheften unterstützt, halte eine leere Stelle gedrückt → Widgets (oder Desktop-Widgets / Fenster-Widgets unter HarmonyOS) → suche „Zhaoxi“ → ziehe es heraus.",
    "Im Widget: Reiter wechselt die Gewohnheit, Tippen auf ein Datum schaltet es direkt um, die untere Taste checkt das gewählte Datum ein (standardmäßig heute), „›“ oder der Monat öffnet den Gewohnheitskalender der App.",
    "Kompatibilität: Android 8.0+ (4×4-Platzierung, Reiterwechsel, Datums-Check-in und Sync auf Android 16 mit Pixel Launcher getestet). Xiaomi HyperOS / MIUI und HarmonyOS 2–4 nutzen dasselbe Standard-AppWidget und sollten funktionieren, wurden aber nicht auf echten Geräten getestet. HarmonyOS NEXT (5.x) führt keine APKs mehr aus und benötigt eine eigene native HAP."
  ]),
  ("5. KI-Agent: eigenes Modell einbinden", [
    "Unter Ich → AI Agent gibst du Base URL (z. B. https://api.openai.com/v1 oder einen beliebigen OpenAI-Chat-Completions-kompatiblen Endpunkt), API-Key und Modellnamen ein. Tippe auf „Verbindung testen“ und dann „Speichern“.",
    "Öffne eine Aufgabe → Details → wähle in der AI-Assistant-Karte „Ausführliche Zerlegung“, „Hausaufgaben-Hilfe“ oder „Plan entwerfen“. Das Ergebnis folgt dem Modus: Handlungsschritte und Zeitplan, Konzepterklärung mit Musterlösung oder Meilensteine und Risikopläne.",
    "Datenschutz: Nur beim Tippen werden Titel, Typ, Zeit, Person, Notizen und Originaltext der aktuellen Aufgabe gesendet. Der API-Key bleibt auf dem Gerät, wird nie in Exporte geschrieben und läuft über keine fremden Server. Nur https ist erlaubt; für lokale Tests werden http://10.0.2.2, http://localhost und http://127.0.0.1 akzeptiert."
  ]),
  ("6. Abzeichen, Export und Zurücksetzen", [
    "Ich → Abzeichen schaltet dauerhaft 12 Abzeichen nach deiner längsten Serie frei: Einstieg 1 / 3 / 7 Tage; Gewohnheit 15 / 30 / 60 Tage; Langzeit 100 / 180 / 365 Tage; Lebenslang 3 / 5 / 10 Jahre.",
    "Ich → Daten mit einem Tipp exportieren schreibt ein JSON-Backup nach Download/朝夕备份 (Ordner 朝夕备份) mit Aufgaben, Check-ins, Gewohnheiten, Spitzname und täglichen Erinnerungseinstellungen – ohne API-Key.",
    "Alle Daten löschen entfernt Aufgaben, Check-ins, Gewohnheiten, Spitzname, Erinnerungen und KI-Konfiguration und stellt die drei Startgewohnheiten wieder her. Nicht umkehrbar – vorher exportieren."
  ]),
  ("7. Schnellaktionen per Langdruck auf das App-Symbol", [
    "Ein langer Druck auf das App-Symbol zeigt vier Schnellaktionen: Intelligente Zerlegung, Heutiger Check-in, Gewohnheitskalender öffnen, Rhythmus & Abzeichen ansehen.",
    "„Heutiger Check-in“ schließt den Tages-Check-in sofort mit Konfetti ab; „Intelligente Zerlegung“ öffnet direkt die Eingabe."
  ]),
  ("8. FAQ", [
    "• Widget nicht zu finden? Nutze „Zum Startbildschirm hinzufügen“ auf der Widget-Seite der App. Manche Launcher bündeln Widgets unter Desktop-Widgets / Dienst-Widgets / Fenster-Widgets; die Suche nach „Zhaoxi“ ist schneller. HarmonyOS NEXT unterstützt keine APKs.",
    "• Erinnerungen sind verspätet? Aktiviere Benachrichtigungen, exakte Alarme und Hintergrund; erlaube bei Xiaomi/Huawei Autostart und deaktiviere den Energiesparmodus.",
    "• KI-Aufruf schlägt fehl? Prüfe, ob die Base URL mit https:// beginnt (oder eine lokale Debug-Adresse ist), Key und Modell stimmen und das Netz verfügbar ist.",
    "• Wo liegen meine Daten? Nur im privaten Speicher des Geräts. Deinstallieren löscht sie – vorher exportieren.",
    "• Alte Demo-Aufgaben nach Überinstallation? Die Release-Version löscht alte lokale Daten nicht automatisch; führe einmal „Alle Daten löschen“ unter Ich aus.",
    "• Gibt es eine iOS-Version? Dies ist nur eine Android-APK; iOS bräuchte eine eigene native Swift-App."
  ])
 ]
}

T["ru"] = {
 "title": "Руководство пользователя Zhaoxi v{{VERSION}}",
 "lede": "Zhaoxi — приложение для планирования и привычек, работающее в первую очередь офлайн: одна фраза превращается в задачи с датами, привычки живут в календаре, виджет 4×4 остаётся на главном экране, а ИИ запускается только по нажатию и использует ваш собственный API.",
 "sections": [
  ("1. Установка и первый запуск", [
    "Скачайте APK (около {{APK_SIZE}}). Требуется Android 8.0 или новее. Откройте файл в проводнике и разрешите «Установка из неизвестных источников».",
    "При первом запуске открывается проверка разрешений. На экране только один пример фразы, задачи не предзаполнены. После «Войти в Zhaoxi» раздел «Сегодня» пуст, а в списке три редактируемые привычки: Учёба, Спорт и Отказ от курения и алкоголя."
  ]),
  ("2. Проверка разрешений: уведомления, точные будильники, фон", [
    "На стартовом экране или в «Моё → Проверка разрешений» можно проверить и включить каждый пункт:",
    "• Уведомления: напоминания о задачах, сроках заданий и ежедневном чек-ине.",
    "• Точные будильники: напоминания срабатывают вовремя; без них Android может задержать их на 1–3 минуты.",
    "• Фоновый режим: отключает оптимизацию батареи, чтобы запланированные напоминания восстанавливались после перезагрузки.",
    "На Xiaomi HyperOS / MIUI также разрешите автозапуск и отключите экономию батареи. На HarmonyOS 2–4 разрешите фоновую активность в настройках батареи/запуска приложений."
  ]),
  ("3. Умная разбивка: одна фраза — карточки задач", [
    "Нажмите «+» внизу по центру, введите абзац, например «Мне нужно закончить контрольную по математике до завтра; в эту субботу встреча; в воскресенье нужно сообщить об этой задаче кое-кому», и нажмите «Начать разбор».",
    "Четыре офлайн-фильтра работают по порядку: время (завтра / в эту субботу / в воскресенье / через две недели / конец месяца / 15:00), человек (сообщить кое-кому / обсудить с научным руководителем), тип (встреча / задание / задача) и напоминание (встреча за 30 мин, задания за 60 мин, задачи за 30 мин; событие на весь день в 09:00).",
    "В каждой карточке видны распознанная фраза, дата, время, человек, тип и уверенность. «Настроить» меняет название, тип, дату, время, человека и заметки. «Загрузить все» добавляет в календарь: при наличии задач на сегодня откроется «Сегодня», иначе календарь перейдёт к нужной дате.",
    "Задачи без времени ставятся на сегодня. «До / ранее» считается сроком (по умолчанию 23:59)."
  ]),
  ("4. Календарь привычек и виджет 4×4", [
    "Нажмите значок мишени справа вверху в «Сегодня» или откройте «Моё → Календарь привычек». Переключайте привычки вкладками; «+» создаёт свою привычку с иконкой и цветом.",
    "Нажмите дату в сетке месяца и затем «Отметить» внизу, чтобы поставить или снять отметку. Сегодня и прошедшие даты доступны, будущие блокируются. Серия пересчитывается сразу.",
    "Добавление виджета: на странице «Виджет» в приложении нажмите «Добавить на главный экран». Системный диалог покажет превью 4×4; подтвердите. Если лаунчер не поддерживает закрепление в одно касание, удерживайте пустое место → Виджеты (или «Виджеты рабочего стола» / «Оконные виджеты» на HarmonyOS) → найдите «Zhaoxi» → перетащите.",
    "В виджете: вкладки переключают привычку, нажатие на дату сразу ставит или снимает отметку, нижняя кнопка отмечает выбранную дату (по умолчанию сегодня), «›» или месяц открывают календарь привычек в приложении.",
    "Совместимость: Android 8.0+ (размещение 4×4, переключение вкладок, отметка по дате и синхронизация проверены на Android 16 с Pixel Launcher). Xiaomi HyperOS / MIUI и HarmonyOS 2–4 используют тот же стандартный AppWidget и должны работать, но на физических устройствах не проверялись. HarmonyOS NEXT (5.x) больше не запускает APK — нужен отдельный нативный HAP."
  ]),
  ("5. ИИ-агент: подключите свою модель", [
    "В «Моё → AI Agent» укажите Base URL (например, https://api.openai.com/v1 или любой совместимый с OpenAI Chat Completions адрес), API Key и название модели. Нажмите «Проверить подключение», затем «Сохранить».",
    "Откройте любую задачу → подробности → в карточке «AI-помощник» выберите «Подробная разбивка», «Помощь с заданием» или «Составить план». Ответ следует режиму: шаги и время, объяснение с пошаговым решением или этапы и план на случай рисков.",
    "Приватность: только по нажатию отправляются название, тип, время, человек, заметки и исходная фраза текущей задачи. API Key хранится только на устройстве, не попадает в экспорт и не проходит через сторонние серверы. Разрешён только https; для локальной отладки — http://10.0.2.2, http://localhost и http://127.0.0.1."
  ]),
  ("6. Значки, экспорт и очистка", [
    "«Моё → Значки» навсегда открывает 12 значков по самой длинной серии отметок: Старт 1 / 3 / 7 дней; Привычка 15 / 30 / 60 дней; Долгосрок 100 / 180 / 365 дней; На всю жизнь 3 / 5 / 10 лет.",
    "«Моё → Экспорт данных в одно касание» создаёт JSON-резервную копию в Download/朝夕备份 (папка 朝夕备份): задачи, отметки, привычки, никнейм и настройки ежедневных напоминаний, без API Key.",
    "«Очистить все данные» удаляет задачи, отметки, привычки, никнейм, напоминания и настройки ИИ и возвращает три стартовые привычки. Отменить нельзя — сначала сделайте экспорт."
  ]),
  ("7. Быстрые действия по долгому нажатию на значок", [
    "Долгое нажатие на значок приложения показывает четыре действия: Умная разбивка, Отметка за сегодня, Открыть календарь привычек, Ритм и значки.",
    "«Отметка за сегодня» сразу завершает ежедневную отметку с конфетти; «Умная разбивка» открывает экран ввода."
  ]),
  ("8. Частые вопросы", [
    "• Не нахожу виджет? Используйте «Добавить на главный экран» на странице «Виджет» в приложении. Некоторые лаунчеры прячут виджеты в «Виджеты рабочего стола / Сервисные виджеты / Оконные виджеты»; проще искать «Zhaoxi». HarmonyOS NEXT не поддерживает APK.",
    "• Напоминания опаздывают? Включите уведомления, точные будильники и фоновый режим; на Xiaomi/Huawei разрешите автозапуск и отключите экономию батареи.",
    "• ИИ не отвечает? Проверьте, что Base URL начинается с https:// (или это локальный отладочный адрес), верны ли API Key и модель, есть ли сеть.",
    "• Где хранятся данные? Только в приватном хранилище устройства. При удалении приложения они стираются — сделайте экспорт заранее.",
    "• После установки поверх остались старые демо-задачи? Релиз не удаляет старые локальные данные автоматически; один раз выполните «Очистить все данные» в «Моё».",
    "• Есть версия для iOS? Это только Android APK; для iOS потребуется отдельное нативное приложение на Swift."
  ])
 ]
}

VERSION = "1.0.1"
APK_SIZE = "3.5 MB"

# Localized release notes appended to the eight guides.
_V101 = {
"zh": ("9. v1.0.1 新功能", [
 "• 全新日环图标：暖色圆环围住一个勾号，已同步到启动器图标、应用内页首、封面与网站。",
 "• 冷启动动画：晨光背景下，圆环顺时针描出，勾号随后写入，字标与「把今天，安顿好。」依次浮现后淡入应用。",
 "• 坚持徽章可收起 / 展开：在「我的」点坚持徽章卡片切换；收起时只看总数与四个区间进度，展开后显示 12 枚徽章与点亮状态。",
 "• GitHub Releases 应用内更新：启动及回到前台时自动检查（约 6 小时一次），也可在「我的 → 检查更新」手动检查；发现更高版本后在应用内下载 APK，校验文件大小与 SHA-256，再交给系统安装器确认安装，原有数据保留。检查失败不会打断使用，系统安装确认仍需手动点一次。",
 "• 本版 24 项 JUnit 测试全部通过，Release APK 约 {{APK_SIZE}}（Android 8.0+）。"
]),
"en": ("9. What's new in v1.0.1", [
 "• New Solar Loop icon: a warm, awake ring around a check mark, applied to the launcher icon, in-app header, covers and website.",
 "• Cold-start animation: on a dawn-lit pine background the ring draws clockwise, the check mark follows, then the wordmark and tagline settle in before the app fades up.",
 "• Persistence badges collapse and expand: tap the badge card in Me to toggle. Collapsed shows the total and four tiers; expanded reveals all 12 badges and their lit state.",
 "• In-app updates from GitHub Releases: Zhaoxi checks automatically on launch and when returning to the foreground (about every six hours), or manually via Me → Check for updates. A newer stable release is downloaded inside the app, its size and SHA-256 are verified, and Android's system installer asks for confirmation; existing data is kept. Failed checks never block the app, and the final system confirmation remains one manual tap.",
 "• This release passes 24 JUnit tests in total; the signed release APK is about {{APK_SIZE}} (Android 8.0+)."
]),
"ja": ("9. v1.0.1 の新機能", [
 "• 新しい「日環（Solar Loop）」アイコン：暖かな円環がチェックマークを包みます。ランチャー、アプリ内ヘッダー、カバー、サイトに反映しました。",
 "• コールドスタートアニメーション：夜明けの松緑を背景に、円環が時計回りに描かれ、次にチェックマークが入り、ワードマークとタグラインが浮かび上がってからアプリ画面へフェードインします。",
 "• 継続バッジの折りたたみ／展開：「マイ」ページのバッジカードをタップして切り替えます。折りたたむと合計と4区分の進捗、展開すると12枚のバッジと点灯状態を表示します。",
 "• GitHub Releases によるアプリ内更新：起動時と前面復帰時に約6時間ごとに自動確認し、「マイ → 更新を確認」から手動確認も可能です。新しい正式版があるとアプリ内でAPKをダウンロードし、サイズとSHA-256を検証してからAndroidのシステムインストーラーに渡します。既存データは保持されます。確認に失敗しても操作を妨げません。最後のシステム確認は手動で1回タップしてください。",
 "• 本版はJUnit 24件すべて成功、署名済みRelease APKは約{{APK_SIZE}}（Android 8.0以上）。"
]),
"ko": ("9. v1.0.1의 새로운 기능", [
 "• 새로운 솔라 루프 아이콘: 따뜻한 원형 고리가 체크 표시를 감쌉니다. 런처 아이콘, 앱 헤더, 표지, 웹사이트에 적용했습니다.",
 "• 콜드 스타트 애니메이션: 새벽빛 짙은 솔숲 배경에서 원형 고리가 시계 방향으로 그려지고 체크 표시가 이어지며, 워드마크와 슬로건이 나타난 뒤 앱 화면으로 전환됩니다.",
 "• 연속 배지 접기/펼치기: '나의' 화면의 배지 카드를 눌러 전환합니다. 접으면 총 개수와 4개 구간 진행률을, 펼치면 12개 배지와 점등 상태를 보여 줍니다.",
 "• GitHub Releases 앱 내 업데이트: 실행 시와 포그라운드 복귀 시 약 6시간마다 자동 확인하며 '나의 → 업데이트 확인'에서 수동으로 확인할 수 있습니다. 새 정식 버전이 있으면 앱에서 APK를 내려받아 크기와 SHA-256을 검증한 뒤 Android 시스템 설치 관리자에 넘깁니다. 기존 데이터는 유지됩니다. 확인 실패는 사용을 방해하지 않으며 마지막 시스템 설치 확인은 직접 한 번 눌러야 합니다.",
 "• 이번 버전은 JUnit 테스트 24개가 모두 통과했으며 서명된 Release APK는 약 {{APK_SIZE}}(Android 8.0+)입니다."
]),
"es": ("9. Novedades de v1.0.1", [
 "• Nuevo icono Solar Loop: un anillo cálido y despierto rodea una marca de verificación; se ha aplicado al icono del lanzador, la cabecera de la app, las portadas y el sitio web.",
 "• Animación de arranque en frío: sobre un fondo de pino con luz de amanecer, el anillo se dibuja en sentido horario, le sigue la marca de verificación y luego aparecen el logotipo y la frase «Un lugar para hoy.» antes de fundirse con la app.",
 "• Insignias de constancia plegables: toca la tarjeta de insignias en «Mí» para contraerla o expandirla. Plegada muestra el total y el avance de cuatro niveles; expandida revela las 12 insignias y cuáles están iluminadas.",
 "• Actualizaciones dentro de la app desde GitHub Releases: Zhaoxi comprueba al iniciar y al volver al primer plano (cada seis horas aprox.), o manualmente en «Mí → Buscar actualizaciones». Si hay una versión estable más nueva, descarga el APK en la app, verifica tamaño y SHA-256 y lo entrega al instalador de Android; tus datos se conservan. Un fallo de comprobación no bloquea la app y la confirmación final del sistema requiere un toque manual.",
 "• Esta versión supera 24 pruebas JUnit; el APK de lanzamiento firmado ocupa unos {{APK_SIZE}} (Android 8.0+)."
]),
"fr": ("9. Nouveautés de la v1.0.1", [
 "• Nouvelle icône Solar Loop : un anneau chaleureux entoure une coche ; elle est reprise dans l'icône du lanceur, l'en-tête de l'app, les couvertures et le site.",
 "• Animation de démarrage à froid : sur un fond vert pin éclairé par l'aube, l'anneau se dessine dans le sens horaire, la coche apparaît, puis le nom et la signature se posent avant la transition vers l'app.",
 "• Badges de régularité repliables : touchez la carte des badges dans « Moi » pour la réduire ou l'étendre. Repliée, elle montre le total et la progression des quatre paliers ; dépliée, elle révèle les 12 badges et ceux qui sont allumés.",
 "• Mises à jour intégrées depuis GitHub Releases : Zhaoxi vérifie au lancement et au retour au premier plan (environ toutes les six heures), ou manuellement via « Moi → Vérifier les mises à jour ». Une version stable plus récente est téléchargée dans l'app, sa taille et son SHA-256 sont contrôlés, puis Android demande la confirmation d'installation ; vos données sont conservées. Un échec de vérification ne bloque rien et la confirmation finale du système reste un appui manuel.",
 "• Cette version réussit 24 tests JUnit ; l'APK Release signé pèse environ {{APK_SIZE}} (Android 8.0+)."
]),
"de": ("9. Neu in v1.0.1", [
 "• Neues Solar-Loop-Icon: Ein warmer, wacher Ring umschließt ein Häkchen – verwendet im Launcher, App-Kopf, auf Covern und der Website.",
 "• Kaltstart-Animation: Auf morgendlich beleuchtetem Tannengrün zeichnet sich der Ring im Uhrzeigersinn, danach entsteht das Häkchen; Wortmarke und Leitsatz erscheinen, bevor die App eingeblendet wird.",
 "• Beständigkeitsabzeichen ein- und ausklappbar: Tippe in „Ich“ auf die Abzeichenkarte. Eingeklappt siehst du Gesamtzahl und Fortschritt der vier Stufen, ausgeklappt alle zwölf Abzeichen mit ihrem Leuchtstatus.",
 "• In-App-Updates über GitHub Releases: Zhaoxi prüft beim Start und bei Rückkehr in den Vordergrund (etwa alle sechs Stunden) oder manuell unter „Ich → Auf Updates prüfen“. Eine neuere stabile Version wird in der App heruntergeladen, Größe und SHA-256 werden geprüft, danach bestätigst du die Installation im Android-Systemdialog; deine Daten bleiben erhalten. Fehlgeschlagene Prüfungen stören nicht, und die letzte Systembestätigung bleibt ein manueller Tipp.",
 "• Diese Version besteht 24 JUnit-Tests; die signierte Release-APK ist etwa {{APK_SIZE}} groß (Android 8.0+)."
]),
"ru": ("9. Что нового в v1.0.1", [
 "• Новая иконка Solar Loop: тёплое кольцо окружает галочку; она применена в иконке лаунчера, шапке приложения, обложках и на сайте.",
 "• Анимация холодного запуска: на фоне рассветного соснового леса кольцо рисуется по часовой стрелке, затем появляется галочка, после чего надпись и слоган проявляются перед переходом в приложение.",
 "• Сворачиваемые значки постоянства: нажмите на карточку значков в разделе «Мой», чтобы свернуть или развернуть её. В свёрнутом виде видны общий счётчик и прогресс четырёх ступеней, в развёрнутом — все 12 значков и их статус.",
 "• Обновления внутри приложения через GitHub Releases: Zhaoxi проверяет обновления при запуске и при возврате на передний план (примерно раз в шесть часов) либо вручную в «Мой → Проверить обновления». Новый стабильный выпуск скачивается в приложении, проверяются его размер и SHA-256, после чего открывается системный установщик Android; ваши данные сохраняются. Ошибка проверки не мешает работе, а последнее подтверждение установки по-прежнему требует одного нажатия.",
 "• В этой версии успешно пройдено 24 теста JUnit; размер подписанного Release APK — около {{APK_SIZE}} (Android 8.0+)."
]),
}
for _key, (_title, _paras) in _V101.items():
    T[_key]["sections"].insert(-1, (_title, _paras))

def _render(value):
    if isinstance(value, str):
        return value.replace("{{VERSION}}", VERSION).replace("{{APK_SIZE}}", APK_SIZE)
    if isinstance(value, list):
        return [_render(v) for v in value]
    if isinstance(value, tuple):
        return tuple(_render(v) for v in value)
    if isinstance(value, dict):
        return {k: _render(v) for k, v in value.items()}
    return value

T = _render(T)

JS_LANG = json.dumps({k:v["title"] for k,v in T.items()}, ensure_ascii=False)


def esc(s):
    return html.escape(s, quote=False)


def build_article(key, data):
    out = [f'<article class="tut-article" data-lang="{key}" id="lang-{key}">']
    out.append(f'<h1>{esc(data["title"])}</h1>')
    out.append(f'<p class="tut-lede">{esc(data["lede"])}</p>')
    for h, paras in data["sections"]:
        out.append(f'<h2>{esc(h)}</h2>')
        lis = []
        for p in paras:
            if p.startswith("• "):
                lis.append(f'<li>{esc(p[2:])}</li>')
            else:
                if lis:
                    out.append("<ul>" + "".join(lis) + "</ul>"); lis = []
                out.append(f'<p>{esc(p)}</p>')
        if lis:
            out.append("<ul>" + "".join(lis) + "</ul>")
    out.append("</article>")
    return "\n".join(out)


def build_md(key, data, filename):
    lines = [f"# {data['title']}", "", data["lede"], ""]
    for h, paras in data["sections"]:
        lines.append(f"## {h}")
        lines.append("")
        for p in paras:
            if p.startswith("• "):
                lines.append(f"- {p[2:]}")
            else:
                lines.append(p)
                lines.append("")
        lines.append("")
    md = "\n".join(lines)
    open(os.path.join(TUT, filename), "w", encoding="utf-8").write(md)
    return md


articles_html = "\n".join(build_article(k, T[k]) for k, *_ in LANGS)
md_links = {}
for k, bcp, native, short, fn in LANGS:
    build_md(k, T[k], fn)
    md_links[k] = f"tutorials/{fn}"

tabs_html = "".join(
    f'<button class="lang-pill" type="button" data-lang="{k}">{native}<span>{short}</span></button>'
    for k, bcp, native, short, fn in LANGS
)

page = f'''<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>使用教程 · 朝夕 Zhaoxi</title>
<meta name="description" content="朝夕 Zhaoxi v{{{{VERSION}}}} 八国语言使用教程：安装、权限体检、智能拆解、习惯日历与 4×4 桌面组件、AI Agent、徽章、导出与快捷方式。">
<link rel="icon" href="assets/img/icon-512.png">
<style>
:root{{--ink:#14231D;--pine:#102E2C;--paper:#F7F4EC;--paper2:#EFEADF;--lime:#DDF26B;--coral:#FF6B4A;--teal:#0E9B82;--line:rgba(20,35,29,.12);--sans:"Microsoft YaHei","PingFang SC","Noto Sans SC",system-ui,sans-serif;--num:"Times New Roman",serif}}
*{{box-sizing:border-box}}
html{{scroll-behavior:smooth}}
body{{margin:0;background:var(--paper);color:var(--ink);font-family:var(--sans);line-height:1.85;-webkit-font-smoothing:antialiased}}
a{{color:inherit;text-decoration:none}}
button{{font-family:inherit;cursor:pointer}}
.top{{background:radial-gradient(700px 380px at 86% -10%,rgba(255,150,96,.4),transparent 62%),linear-gradient(160deg,#17444A,#102E2C 52%,#081E22);color:#fff;padding:24px 0 42px}}
.wrap{{width:min(1000px,92vw);margin:0 auto}}
.nav{{display:flex;align-items:center;justify-content:space-between;gap:16px}}
.brand{{display:flex;align-items:center;gap:10px;font-weight:800;font-size:17px}}
.brand img{{width:34px;height:34px;border-radius:10px}}
.back{{font-size:12.5px;font-weight:700;color:rgba(247,244,236,.72);border:1px solid rgba(247,244,236,.2);padding:8px 15px;border-radius:999px;background:rgba(247,244,236,.06)}}
.back:hover{{color:var(--lime)}}
.top h1{{font-size:clamp(28px,4vw,42px);margin:34px 0 8px;letter-spacing:-.02em}}
.top p{{font-size:13.5px;color:rgba(247,244,236,.72);max-width:680px;margin:0}}
.lang-bar{{display:flex;flex-wrap:wrap;gap:8px;margin-top:26px}}
.lang-pill{{border:1px solid rgba(247,244,236,.18);background:rgba(247,244,236,.07);color:#F7F4EC;border-radius:999px;padding:8px 14px;font-size:12.5px;font-weight:700;display:inline-flex;align-items:center;gap:7px;transition:all .2s}}
.lang-pill span{{font-family:var(--num);font-size:10.5px;opacity:.6;letter-spacing:.08em}}
.lang-pill:hover{{background:rgba(247,244,236,.14)}}
.lang-pill.on{{background:var(--lime);color:var(--ink);border-color:var(--lime)}}
.lang-pill.on span{{opacity:.65}}
.main{{padding:44px 0 80px}}
.card{{background:#fff;border:1px solid var(--line);border-radius:32px;padding:clamp(24px,4vw,52px);box-shadow:0 24px 60px rgba(20,35,29,.07)}}
.tut-article{{display:none}}
.tut-article.on{{display:block;animation:fade .35s ease}}
@keyframes fade{{from{{opacity:0;transform:translateY(8px)}}to{{opacity:1;transform:none}}}}
.tut-article h1{{font-size:clamp(26px,3.4vw,36px);line-height:1.3;margin:0 0 14px;letter-spacing:-.02em}}
.tut-lede{{font-size:15px;line-height:1.95;color:rgba(20,35,29,.68);padding-bottom:22px;border-bottom:1px solid var(--line);margin-bottom:8px!important}}
.tut-article h2{{font-size:19px;margin:30px 0 10px;letter-spacing:-.01em;display:flex;gap:9px;align-items:baseline}}
.tut-article h2::before{{content:"";width:8px;height:8px;border-radius:50%;background:var(--coral);flex-shrink:0;transform:translateY(-2px)}}
.tut-article p{{font-size:14px;line-height:2;color:rgba(20,35,29,.78);margin:0 0 12px}}
.tut-article ul{{margin:0 0 14px;padding-left:20px}}
.tut-article li{{font-size:14px;line-height:1.95;color:rgba(20,35,29,.78);margin-bottom:7px}}
.tut-actions{{display:flex;flex-wrap:wrap;gap:10px;justify-content:space-between;align-items:center;margin-top:34px;padding-top:22px;border-top:1px solid var(--line)}}
.dl{{display:inline-flex;align-items:center;gap:8px;background:var(--ink);color:#fff;padding:12px 20px;border-radius:999px;font-size:13px;font-weight:700}}
.dl:hover{{background:#1d342b}}
.note{{font-size:11.5px;color:rgba(20,35,29,.5)}}
footer{{padding:26px 0 40px;text-align:center;font-size:11.5px;color:rgba(20,35,29,.45);font-family:var(--num)}}
@media(max-width:640px){{.card{{border-radius:24px;padding:22px 18px}}.top{{padding-bottom:30px}}.tut-article p,.tut-article li{{font-size:13.5px}}}}
</style>
</head>
<body>
<header class="top">
  <div class="wrap">
    <div class="nav">
      <a class="brand" href="index.html"><img src="assets/img/icon-512.png" alt="">朝夕 Zhaoxi</a>
      <a class="back" href="index.html">← 返回首页</a>
    </div>
    <h1>使用教程 · User Guide</h1>
    <p>八国语言完整教程：安装、权限体检、智能拆解、习惯日历与 4×4 组件、AI Agent、徽章、导出与快捷方式。</p>
    <div class="lang-bar" id="langBar">{tabs_html}</div>
  </div>
</header>
<main class="main">
  <div class="wrap">
    <div class="card">
      {articles_html}
      <div class="tut-actions">
        <a class="dl" id="mdDownload" href="tutorials/README.zh-CN.md" download>下载本语言 Markdown 原稿</a>
        <span class="note">文档版本 v{{{{VERSION}}}} · 对应 Android APK v{{{{VERSION}}}}</span>
      </div>
    </div>
  </div>
</main>
<footer>© 2026 Zhaoxi · Version {{{{VERSION}}}} · <a href="index.html" style="color:inherit;text-decoration:underline">zhaoxi</a></footer>
<script>
const MD={json.dumps(md_links, ensure_ascii=False)};
const TITLES={JS_LANG};
const params=new URLSearchParams(location.search);
let current=params.get('lang')||'zh';
if(!TITLES[current]) current='zh';
function select(lang){{
  current=lang;
  document.querySelectorAll('.tut-article').forEach(el=>el.classList.toggle('on', el.dataset.lang===lang));
  document.querySelectorAll('.lang-pill').forEach(el=>el.classList.toggle('on', el.dataset.lang===lang));
  document.getElementById('mdDownload').href=MD[lang];
  document.getElementById('mdDownload').setAttribute('download', MD[lang].split('/').pop());
  const bcp={{zh:'zh-CN',en:'en',ja:'ja',ko:'ko',es:'es',fr:'fr',de:'de',ru:'ru'}}[lang]||'zh-CN';
  document.documentElement.lang=bcp;
  document.title=TITLES[lang]+' · Zhaoxi';
  history.replaceState(null,'','?lang='+lang);
  window.scrollTo({{top:0,behavior:'smooth'}});
}}
document.querySelectorAll('.lang-pill').forEach(btn=>btn.addEventListener('click',()=>select(btn.dataset.lang)));
select(current);
</script>
</body>
</html>
'''
page = page.replace("{{VERSION}}", VERSION).replace("{{APK_SIZE}}", APK_SIZE)
open(os.path.join(DOCS, "tutorials.html"), "w", encoding="utf-8").write(page)
print("tutorials page + md generated:", len(LANGS), "languages", "v" + VERSION)
