# Zhaoxi v2.5.2 User Guide

Zhaoxi is an offline-first personal planner and habit tracker: one sentence becomes scheduled tasks, habits live on a calendar, a 4×4 widget sits on your home screen, and AI runs only when you tap, using your own API.

## 1. Install and first launch

Download the APK (about 3.5 MB). Android 8.0 or later is required. Open the file in your file manager and allow "Install unknown apps" when prompted.

The first launch opens a permission check. It shows only one example sentence and preloads no tasks. After tapping "Enter Zhaoxi", Today is empty and you start with three editable habits: Study Check-in, Exercise, and Quit Smoking & Drinking.


## 2. Permission check: notifications, exact alarms, background

On the first-run page or under Me → Permission Check, review and enable each item:

- Notifications: task reminders, homework deadlines and the daily check-in reminder.
- Exact alarms: fires reminders on time; without it Android may delay them by 1–3 minutes.
- Background: disables battery optimisation so scheduled reminders are restored after a reboot.
On Xiaomi HyperOS / MIUI, also allow auto-start and disable battery saver for Zhaoxi. On HarmonyOS 2–4, allow background activity in battery / app launch settings.


## 3. Smart capture: one sentence into task cards

Tap the central "+" button, type a paragraph such as "I need to finish my calculus homework before tomorrow; there is a meeting this Saturday; on Sunday I need to tell someone about this task", then tap "Start breakdown".

Four on-device gates run in order: time (tomorrow / this Saturday / Sunday / next-next week / end of month / 3 pm), people (tell someone / discuss with advisor), type (meeting / homework / task) and reminder (meetings 30 min ahead, homework 60 min, tasks 30 min; all-day items at 09:00 on the day).

Each result card shows the matched phrase, date, time, person, type and confidence. Tap "Adjust" to edit title, type, date, time, person and notes. Tap "Upload all" to add them to the calendar: items due today return you to Today, otherwise the calendar jumps to that date.

Items without a time are placed today by default. "Before / by" is treated as a deadline (23:59 by default).


## 4. Habit calendar and the 4×4 home screen widget

Tap the target icon at the top-right of Today, or open Me → Habit Calendar. Switch habits with the tabs at the top; tap "+" to create a custom habit with its own icon and colour.

Tap a date in the month grid to select it, then tap "Check in" to toggle it. Today and past dates can be checked or back-filled; future dates are blocked. Streaks update instantly from your history.

To add the widget: open the in-app "Widget" page and tap "Add to home screen". The system dialog shows a 4×4 preview; confirm to place it. If your launcher does not support one-tap pinning, long-press an empty area → Widgets (or Desktop widgets / Window widgets on HarmonyOS) → search "Zhaoxi" → drag it out.

Inside the widget: tap a tab to switch habit, tap a date to check in or undo directly, tap the bottom button to check in the selected date (today by default), and tap "›" or the month label to open the habit calendar.

Compatibility: Android 8.0+ (4×4 placement, tab switching, date check-in and sync were tested on Android 16 with Pixel Launcher). Xiaomi HyperOS / MIUI and HarmonyOS 2–4 use the same standard AppWidget and are expected to work, but were not tested on physical devices. HarmonyOS NEXT (5.x) no longer runs APKs and needs a separate native HAP.


## 5. AI Agent: bring your own model

Open Me → AI Agent and enter a Base URL (for example https://api.openai.com/v1 or any OpenAI Chat Completions compatible endpoint), an API Key and a model name. Tap "Test connection", then "Save".

Open any task → task details → choose "Detailed breakdown", "Homework tutoring" or "Design a plan" in the AI Assistant card. The result follows that mode: action steps and timing, concept explanation and worked steps, or milestones and risk plans.

Privacy: only when you tap, the app sends the current task's title, type, time, person, notes and original phrase. The API Key stays on this device, is never written into exports, and is never sent to us. Only https is allowed; for local debugging http://10.0.2.2, http://localhost and http://127.0.0.1 are accepted.


## 6. Badges, export and reset

Me → Persistence badges unlocks 12 badges permanently from your longest streak: Beginner 1 / 3 / 7 days; Habit 15 / 30 / 60 days; Long-term 100 / 180 / 365 days; Lifetime 3 / 5 / 10 years.

Me → One-tap export writes a JSON backup to Download/ZhaoxiBackup (folder 朝夕备份): tasks, check-ins, habit records, nickname and daily reminder preferences, but never the API key.

Clear all data removes tasks, check-ins, habit records, nickname, reminder settings and AI configuration, and restores the three starter habits. This cannot be undone, so export first.


## 7. Long-press shortcuts

Long-press the app icon (in the app drawer or on the home screen) to reveal four shortcuts: Smart capture, Today's check-in, Open habit calendar, and View rhythm & badges.

Today's check-in completes the daily check-in immediately with confetti; Smart capture opens the input screen directly; the other two open the habit calendar and rhythm pages.



## 8. FAQ

- Cannot find the widget? Use "Add to home screen" inside the app's Widget page. Some launchers group widgets under Desktop widgets / Service widgets / Window widgets; searching "Zhaoxi" is faster. HarmonyOS NEXT does not support APKs.
- Reminders are late? Enable notifications, exact alarms and background, and allow auto-start while disabling battery saver on Xiaomi / Huawei.
- AI call fails? Check that the Base URL starts with https:// (or is a local debug address), that the API key and model name are correct, and that the network works.
- Where is my data? Everything is stored privately on this device. Uninstalling removes it, so export first.
- Old demo tasks remain after an over-install? The release build does not delete old local data automatically; run "Clear all data" once under Me.
- Is there an iOS version? This release ships an Android APK only; iOS would require a separate native Swift app.
