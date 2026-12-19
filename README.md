# NaPlanner

**Plan better. Grow further.**

خطّط أفضل. ونمُ أكثر.

An offline-first Android app for task management, recurring tasks, productivity analytics, daily reviews, goals and personal growth tracking. Built with Kotlin, Jetpack Compose, Material 3 and Room.

تطبيق أندرويد يعمل دون اتصال بالكامل لإدارة المهام والمهام المتكررة وتحليل الإنتاجية والمراجعات اليومية والأهداف وتتبع التطور الشخصي.

## Features | المميزات

| Area | What you get |
| --- | --- |
| Dashboard | Time-aware greeting, gradient hero ring with animated percentage counter, live stats (total/completed/remaining/overdue with semantic colors), today's tasks with one-tap animated completion, upcoming preview (next 3 scheduled), weekly overview with animated progress bar, streak, quick actions (Focus / Templates / Monthly Report), quote of the day |
| Task management | Full editor: description, start/end time, duration, priority (Low/Medium/High/Urgent), categories, colors, notes, reminders, subtasks |
| Recurring tasks | Daily / weekly (selected weekdays) / monthly / yearly / custom interval. Every occurrence is a separate record: history is never overwritten |
| Calendar | Month grid with category dots, week view, year overview with monthly rates, tap any day for its details and completion rate |
| Analytics | Day/Week/Month/Year periods, animated bar/line charts, donut by category, activity heatmap, comparisons vs previous periods, best/worst days and months |
| **Monthly Life Report** | Premium 7-section monthly report: cover with animated ring, overview stats, 6 interactive charts (daily line, weekly bars, status donut, category analytics, focus time, heatmap), data-driven insights, monthly achievements, personal reflection saved to DB, month navigation, past reports, share as text/image, export as PDF |
| **Data Export & Backup** | CSV export (tasks, history, categories, goals, focus sessions, reviews, productivity history) with UTF-8 BOM for Arabic in Excel, full JSON backup with schema versioning, PDF export of the monthly report, date-range exports, export history, backup validation + summary before restore, replace or merge (no duplicates) restore modes, automatic rolling local backup every 3 days |
| **Task Templates** | Turn any task into a reusable template, 17 prebuilt templates (study / health / productivity / personal development), routine templates (groups of timed tasks under one name, e.g. Perfect Morning Routine), apply to any date with adjustments, favorites, search, recently-used, duplicate, edit (never affects created tasks), import/export single templates as JSON |
| **Focus Mode** | Timestamp-based timer (survives app kill / screen-off / reboot via recomputation from persisted timestamps), Pomodoro (25/5/15-30, configurable), custom sessions (15/30/45/60/90 min), linked-task time tracking (estimated vs actual vs remaining), pause never counts as focus, "I got distracted" button with 6 reasons, per-session interruption counter, optional ambient sounds, foreground service with live notification, auto-complete + optional auto-start next, focus analytics (totals, avg, longest, peak hour, by category) and full session history |
| **Home Screen Widgets** | 4 Glance widgets reading live Room data: Daily Progress (ring + counts), Today's Tasks (check off from the widget), Focus Timer (running session countdown), Weekly Progress (7-day chart + best day). Refresh on every data change + a battery-safe periodic worker |
| Daily review | End-of-day report: counts, planned vs actual time, failure reasons (8 presets + custom text), best achievement, improvement note, full history |
| Goals | Daily/weekly/monthly/yearly/long-term goals, target + unit, deadline countdown, manual progress (+1) or auto-count from a linked category |
| Achievements | 8 real achievements (first task, 10/100 tasks, 7/30-day streaks, perfect day, weekly champion, monthly master), personal records, streaks |
| Notifications | Reminder before task, due-time alarm, overdue alert, daily report summary (user-set time), achievement alerts, focus session updates, Android 13+ permission handling, boot re-arming |
| Settings | Name + avatar, light/dark/system theme, Arabic/English with full RTL, notification toggles, report time, week start, JSON export/import & backup |

## Productivity rules | قواعد حساب الإنتاجية

- Completion rate = completed / due × 100, where "due" = occurrences actually scheduled in the period.
- Cancelled and postponed occurrences are excluded from the denominator; a postponed task counts on its new day.
- Future tasks never count against the current period.
- A completed occurrence is counted exactly once.
- An overdue pending task stays "due and not completed" until the user explicitly confirms late completion.
- These rules are covered by unit tests (`app/src/test/...`).

## Focus timer rules | قواعد مؤقت التركيز

- The timer is **timestamp-based**: remaining time is recomputed from `System.currentTimeMillis()` and persisted values, never from an in-memory counter — closing the app, turning the screen off or rebooting does not stop or skew the session.
- Pause time never counts as focus time; focus ends are clamped to the planned duration.
- Distraction logging never pauses the timer unless the user chooses to.
- Pomodoro long breaks fire after a configurable number of completed sessions.
- These rules are covered by unit tests (`FocusEngineTest`).

## Design system & motion | نظام التصميم والحركة

- **Modern Premium identity**: exact brand palettes — light (#2563EB primary, #F7F9FC background, #16A36A success, #D99013 warning, #DC4C64 error) and a designed dark scheme (#60A5FA, #0B1220, #34D399, #FBBF24, #FB7185) that is NOT a simple inversion: surfaces step up in brightness so layered cards stay readable.
- **Typography**: bundled **Inter** (Latin) + **IBM Plex Sans Arabic** (Arabic), 4 weights each, offline from the APK. The family switches with the app locale; statistics use tabular figures so animated counters never jitter.
- **Tokens**: one source of truth for spacing (4/8/12/16/20/24/32), corner radii (14dp buttons, 18dp cards, 24dp sheets), strokes, elevations, touch targets (`NaDimens`) and animation durations per interaction class (`NaMotion`) — no per-screen magic numbers.
- **Component library** (`NaComponents.kt`): PrimaryButton (with loading state), SecondaryButton, NaFab, PriorityChip, CategoryChip, TimeChip, StatisticCard (gradient tiles), ProgressCard, NaSectionHeader, TaskRowCard (the one task row used everywhere), SearchField, SegmentedControl (RTL-safe), WeekDateSelector (reference-image week strip), skeleton loading rows, ErrorState, SettingGroupCard/SettingRow, NaDivider.
- **Navigation IA**: 5 product tabs — Home / Plan / Growth / Focus / Profile. Plan merges the interactive calendar and the task list under one segmented control. Focus is immersive (no bottom bar). Tablets (≥600dp) get a NavigationRail.
- **Semantic colors**: `MaterialTheme.extended` provides success / warning / info pairs with light AND dark variants, so completed items, streak flames and warnings keep contrast in every theme.
- **Task completion**: shared `AnimatedCheckbox` (border + fill cross-fade, springy check pop) used identically on Dashboard and Tasks.
- **Lists**: `animateItemPlacement` on task rows — completing/postponing moves cards smoothly instead of teleporting.
- **Counters**: `AnimatedNumber` eases percentages/scores; the hero ring can paint with a sweep-gradient brush.
- **Navigation**: fade + gentle vertical slide screen transitions (RTL-safe by design).
- **Reduce Motion**: when the user disables system animations, key animations (checkbox, ring fill, counters, screen transitions) collapse to their final state instead of playing.
- **Safety net**: Snackbar + Undo restores a deleted task with its subtasks in one Room transaction.

## Architecture | البنية

Clean-ish architecture with MVVM, manual DI (no Hilt for faster builds):

```
app/src/main/java/com/naplanner/app/
├── data/           # Room DB, DAOs, repositories, notifications, backup, settings
├── domain/         # Pure models + productivity/recurrence/streak engines (unit-tested)
├── presentation/   # Compose screens, charts, theme, navigation
└── di/AppContainer.kt
```

Tables (v2, Room migration 1→2 preserves all user data): `tasks`, `occurrences`, `subtasks`, `categories`, `goals`, `daily_reviews`, `review_items`, `achievements`, `productivity_history`, `monthly_reflections`, `export_history`, `task_templates`, `template_tasks`, `focus_sessions`, `focus_interruptions`. User settings live in DataStore Preferences. Notifications are scheduled through `AlarmManager` from occurrence data (documented engineering decision).

## Build | البناء

Current version: **3.0.0** (versionCode 5) — Complete Premium Design System & Full UI/UX Redesign.


- CI builds the APK on every push to `main` and publishes it to the **Releases** page (`dev-build` prerelease) — no local setup needed.
- To build locally: open the project in Android Studio (the Gradle wrapper is committed by CI), or run `gradle assembleDebug` with JDK 17.

يتولى سير العمل في GitHub بناء ملف APK تلقائياً مع كل دفعة إلى الفرع الرئيسي ونشره في صفحة Releases — افتح تبويب Releases ونزّل آخر إصدار `dev-build` وثبّته مباشرة على جهازك (أندرويد 10 أو أحدث).

## License

Provided as-is for the project owner.
