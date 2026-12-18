# NaPlanner

**Plan your day. Complete your tasks. Track your growth. Become better every day.**

خطّط يومك. أنجز مهامك. تابع تطوّرك. وكن أفضل كل يوم.

An offline-first Android app for task management, recurring tasks, productivity analytics, daily reviews, goals and personal growth tracking. Built with Kotlin, Jetpack Compose, Material 3 and Room.

تطبيق أندرويد يعمل دون اتصال بالكامل لإدارة المهام والمهام المتكررة وتحليل الإنتاجية والمراجعات اليومية والأهداف وتتبع التطور الشخصي.

## Features | المميزات

| Area | What you get |
| --- | --- |
| Dashboard | Time-aware greeting, animated completion ring, live stats (total/completed/remaining/overdue), today's tasks with one-tap completion, weekly progress, streak, rotating motivational quote |
| Task management | Full editor: description, start/end time, duration, priority (Low/Medium/High/Urgent), categories, colors, notes, reminders, subtasks |
| Recurring tasks | Daily / weekly (selected weekdays) / monthly / yearly / custom interval. Every occurrence is a separate record: history is never overwritten |
| Calendar | Month grid with category dots, week view, year overview with monthly rates, tap any day for its details and completion rate |
| Analytics | Day/Week/Month/Year periods, animated bar/line charts, donut by category, activity heatmap, comparisons vs previous periods, best/worst days and months |
| Daily review | End-of-day report: counts, planned vs actual time, failure reasons (8 presets + custom text), best achievement, improvement note, full history |
| Goals | Daily/weekly/monthly/yearly/long-term goals, target + unit, deadline countdown, manual progress (+1) or auto-count from a linked category |
| Achievements | 8 real achievements (first task, 10/100 tasks, 7/30-day streaks, perfect day, weekly champion, monthly master), personal records, streaks |
| Notifications | Reminder before task, due-time alarm, overdue alert, daily report summary (user-set time), achievement alerts, Android 13+ permission handling, boot re-arming |
| Settings | Name + avatar, light/dark/system theme, Arabic/English with full RTL, notification toggles, report time, week start, JSON export/import & backup |

## Productivity rules | قواعد حساب الإنتاجية

- Completion rate = completed / due × 100, where "due" = occurrences actually scheduled in the period.
- Cancelled and postponed occurrences are excluded from the denominator; a postponed task counts on its new day.
- Future tasks never count against the current period.
- A completed occurrence is counted exactly once.
- An overdue pending task stays "due and not completed" until the user explicitly confirms late completion.
- These rules are covered by unit tests (`app/src/test/...`).

## Architecture | البنية

Clean-ish architecture with MVVM, manual DI (no Hilt for faster builds):

```
app/src/main/java/com/naplanner/app/
├── data/           # Room DB, DAOs, repositories, notifications, backup, settings
├── domain/         # Pure models + productivity/recurrence/streak engines (unit-tested)
├── presentation/   # Compose screens, charts, theme, navigation
└── di/AppContainer.kt
```

Tables: `tasks`, `occurrences`, `subtasks`, `categories`, `goals`, `daily_reviews`, `review_items`, `achievements`, `productivity_history`. User settings live in DataStore Preferences. Notifications are scheduled through `AlarmManager` from occurrence data (documented engineering decision).

## Build | البناء

- CI builds the APK on every push to `main` and publishes it to the **Releases** page (`dev-build` prerelease) — no local setup needed.
- To build locally: open the project in Android Studio (the Gradle wrapper is committed by CI), or run `gradle assembleDebug` with JDK 17.

يتولى سير العمل في GitHub بناء ملف APK تلقائياً مع كل دفعة إلى الفرع الرئيسي ونشره في صفحة Releases — افتح تبويب Releases ونزّل آخر إصدار `dev-build` وثبّته مباشرة على جهازك (أندرويد 10 أو أحدث).

## License

Provided as-is for the project owner.
