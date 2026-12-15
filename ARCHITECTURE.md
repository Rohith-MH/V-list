# ARCHITECTURE.md

"V list" is a fully offline Android home-screen widget to-do list app built with Kotlin, classic RemoteViews, Room, and on-device speech recognition for quick voice task entry and daily 3:00 AM review and cleanup.

## Packages

- `com.vlist.app` — Launcher `MainActivity` (7-day completed history segregated by date with Settings action), `SettingsActivity` (setup checklist, widget pin, text size, history time, listening timeout, maintenance), `AddTaskActivity` (manual keyboard task entry), `EditTaskActivity`, `ClearAllActivity`, and translucent `MicActivity` (runtime mic permission, live captions, instant add with 3s Undo, and Retry/error handling).
- `com.vlist.app.data` — Room persistence (`TaskEntity`, `TaskDao`, `VListDatabase`), off-main-thread `TaskRepository`, and `VListPrefs` (`SharedPreferences` for text size, history time display, listening timeout, and edit-mode expiry).
- `com.vlist.app.domain` — Pure Kotlin logic for 3:00 AM visibility cutoffs (`CutoffCalculator`), spoken task splitting (`TaskSplitter`), JSON correction replacements (`CorrectionList`), task text cleanup (`TaskTextProcessor`), and date-grouped history (`HistoryGrouper`).
- `com.vlist.app.speech` — `SpeechEngine` interface, `OfflineSpeechChecker` (API 33+ on-device English pack verification and model download trigger), and `AndroidSpeechEngine` preferring API 33+ on-device segmented recognition with installed-English and `EXTRA_PREFER_OFFLINE` fallback.
- `com.vlist.app.widget` — Classic home-screen widget (`VListWidgetProvider`), non-exported `WidgetActionReceiver`, scrollable collection `RemoteViewsService` (`VListWidgetService`), and `WidgetUpdater` for data-only vs full layout refreshes.
- `com.vlist.app.alarm` — Non-waking inexact alarm scheduling (`AlarmScheduler`), non-exported `InternalAlarmReceiver` for 3:00 AM widget refresh/7-day cleanup and edit-mode expiry, and `DailyRefreshReceiver` for boot/time rescheduling.
