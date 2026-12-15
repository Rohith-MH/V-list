# SPEC.md

## Product
"V list" is a to-do list home-screen widget for my dad. He taps a mic button on the 
widget, speaks a short English task, and it's added to the list. Tapping a task 
toggles strike-through (done/undone). Done tasks stay visible (struck through) until 
3 AM so he can review them before sleeping. Unfinished tasks carry over to the next day.

## Stack and constraints
- Kotlin, minSdk 26, compileSdk/targetSdk 37 (fall back to 36 only if tooling 
  requires). Current test device: Samsung Galaxy A16 5G. Final target device: 
  Nothing Phone 3 (not available yet). Should work on Android 8+.
- NO INTERNET permission anywhere, including the merged manifest. Fully offline. 
  No analytics, no ads, no network libraries.
- Minimal dependencies: AndroidX core, Room (with KSP), and nothing else unless truly 
  necessary. Small APK. R8 minification and resource shrinking for release.
- No background services, no polling, no wake locks, no auto-refresh 
  (updatePeriodMillis = 0). The app only runs when tapped, plus one inexact daily alarm.
- Light theme only: fixed colors (white background, near-black text), no dark 
  resources, no DayNight theme. Set android:forceDarkAllowed="false" on themes.
- English-only UI. Icon-only buttons, each visually distinct in shape and color, all 
  with contentDescription. No vibrations. Large tap targets (min 48dp, mic much larger).
- Package visibility: declare a <queries> entry for android.speech.RecognitionService 
  so speech availability checks work on Android 11+.

## Widget (classic RemoteViews + RemoteViewsService collection list; NOT Jetpack Glance)
- Resizable in both directions with a large max size (can fill a whole page). 
  Scrollable list.
- Top bar: today's date (short, e.g. "Tue, 15 Dec"), then icons: mic (by far the 
  biggest), edit (pencil), clear-all. No counter.
- Row: checkbox icon + task text, ~18sp default, wraps to max 2 lines then ellipsis. 
  Done rows: struck through, dark grey (must stay clearly readable), checked icon. 
  Never rely on strike-through alone.
- New tasks appear at the bottom; after adding, scroll the widget so the new task is 
  visible (RemoteViews.setScrollPosition / smoothScrollToPosition as available).
- Row taps use setPendingIntentTemplate on the list plus setOnClickFillInIntent per 
  row. The template PendingIntent must be FLAG_MUTABLE (required for fill-in intents 
  to work on Android 12+).
- Tapping a row toggles done/undone. Refresh via notifyAppWidgetViewDataChanged so 
  scroll position does not jump to top on toggle. Avoid full redraws of the layout 
  when only data changed.
- Empty state text: "Tap the mic to add a task".
- Edit mode: pencil toggles it. Top bar changes color and shows "Editing". In edit 
  mode, tapping a row opens a small dialog-style Activity to edit the text (one text 
  box, big Save and Cancel), and each row shows a delete icon that deletes that task 
  immediately. Edit mode state is stored with an expiry timestamp (now + 30s, renewed 
  on each interaction). Any widget render treats an expired state as "not editing". 
  Also schedule a best-effort one-shot inexact alarm to re-render at expiry 
  (cancel it on exit). Do not use exact alarms or request SCHEDULE_EXACT_ALARM.
- Clear-all: opens a dialog Activity "Delete all N tasks?" with big Yes/No. Removes 
  everything (done and not done).
- Widgets cannot show dialogs or detect long-press, so all popups are separate 
  Activities with translucent/dialog themes (light colors).

## Mic flow
- Mic icon opens a small translucent Activity. If RECORD_AUDIO isn't granted, that 
  Activity requests it itself. It listens, shows live partial text and the hint 
  "Say a short task", with a visible Stop button.
- Speech sits behind a `SpeechEngine` interface so it can be swapped later (e.g. Vosk).
  Default implementation: on API 33+, prefer the on-device recognizer 
  (SpeechRecognizer.isOnDeviceRecognitionAvailable / createOnDeviceSpeechRecognizer); 
  otherwise standard SpeechRecognizer with EXTRA_PREFER_OFFLINE. Language en-IN, 
  partial results on. If EXTRA_SEGMENTED_SESSION is supported (API 33+), use it so 
  each pause yields a separate result; otherwise auto-restart listening after each 
  pause. Be generous with silence timeouts (he pauses mid-thought). Hard overall 
  timeout so the mic can never stay on. Always destroy the recognizer in onDestroy.
- Splitting: split final text into tasks on pauses AND on the spoken word "next" 
  (whole word, case-insensitive). Do not split on "and".
- Post-processing per task, in order: trim; apply correction list; capitalize first 
  letter; cap at ~40 chars by trimming at a word boundary and appending "…"; skip 
  empty ones.
- Correction list: a simple JSON asset (heard phrase -> replacement), case-insensitive 
  whole-phrase matching, e.g. "l i c" -> "LIC". No learning features.
- Tasks are added instantly. Show what was added with an Undo button for ~3 seconds, 
  then close. If nothing/garbage is heard or recognition errors, show a clear message 
  and a big Retry button instead of closing silently. If offline recognition isn't 
  available, say so clearly.

## Data
- Room table: id, text, createdAt, isDone, doneAt (nullable).
- Widget shows: all not-done tasks, plus done tasks whose doneAt is after the most 
  recent 3:00 AM local time. Unfinished tasks always carry over.
- Daily inexact alarm near 3 AM: refresh widget and permanently delete tasks done more 
  than 7 days ago. Reschedule on BOOT_COMPLETED, TIME_SET and TIMEZONE_CHANGED 
  (declare RECEIVE_BOOT_COMPLETED). Compute the 3 AM cutoff in a pure, unit-testable 
  function that is also used on every widget render, so the display is correct even if 
  the alarm was delayed.
- Do DB work off the main thread, and keep receivers fast (use goAsync if needed).

## Main app screen
- Setup checklist with green tick / red cross: microphone permission (button to grant), 
  offline English speech available (explain how to download the pack in system speech 
  settings), widget added to home screen.
- Text size setting: Normal / Large / Larger / Largest (default ~18sp), applied to the 
  widget. Stored in SharedPreferences.

## Engineering rules (follow in every task)
- Read SPEC.md at the start of each task. Do not re-explore the whole repo; open only 
  files you need.
- Minimal, focused diffs. Don't rewrite working files. Don't add libraries or features 
  not in this spec.
- Run the Gradle build once at the end of each stage, not after every edit. Fix errors 
  yourself before reporting.
- Unit tests only for pure logic (splitter, text cleanup, correction list, 3 AM cutoff). 
  No UI test frameworks.
- Clear, readable code with short comments explaining WHY. Keep ARCHITECTURE.md 
  updated (what each package does).
- At the end of each stage: report in under 10 lines what was done and what to test 
  manually on the phone, then make a local git commit. Never push.
