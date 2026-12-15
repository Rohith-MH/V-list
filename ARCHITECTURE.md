# ARCHITECTURE.md

"V list" is a fully offline Android home-screen widget to-do list app built with Kotlin, classic RemoteViews, Room, and on-device speech recognition for quick voice task entry and daily 3:00 AM review and cleanup.

## Packages

- `com.vlist.app` — Launcher `MainActivity` displaying the setup checklist (mic permission, offline English speech availability, widget placement) and widget text-size preference.
- `com.vlist.app.data` — Room persistence (`TaskEntity`, `TaskDao`, `VListDatabase`), off-main-thread `TaskRepository`, and `VListPrefs` (`SharedPreferences` for text size and edit-mode expiry).
- `com.vlist.app.domain` — Pure Kotlin logic for 3:00 AM visibility cutoffs (`CutoffCalculator`), spoken task splitting (`TaskSplitter`), JSON correction replacements (`CorrectionList`), and task text cleanup (`TaskTextProcessor`).
