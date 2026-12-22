# NaPlanner — Performance Engineering Notes (v3.1.0)

This document records the performance audit behind the v3.1.0 release, the
fixes actually applied, and how to measure further changes with the bundled
Macrobenchmark module. It exists so that future optimizations are made from
measurements, not guesses.

## 1. Audit findings (what caused tab-switch lag)

| # | Finding | Where | Why it janks | Fix applied |
|---|---------|-------|--------------|-------------|
| 1 | All statistics pipelines ran on the **main thread** | `DashboardViewModel`, `TasksViewModel`, `CalendarViewModel`, `GoalsViewModel`, `AchievementsViewModel`, `DailyReviewViewModel`, `TemplatesViewModel` | `stateIn(viewModelScope…)` collects on `Dispatchers.Main`; every combine/map (filtering 21-day occurrences, `ProductivityCalculator` day/period stats, streaks, sorting, grouping) executed between frames, exactly when a tab re-subscribes its flows | Added `.flowOn(Dispatchers.Default)` to every heavy upstream — only the final `UiState` value lands on the main thread |
| 2 | Quadratic row building | `TasksViewModel` | `tasks.firstOrNull { it.id == occ.taskId }` inside `occs.mapNotNull` — O(tasks × occurrences) on main thread | Precomputed `associateBy` map → linear |
| 3 | Unstable list-item models | `domain/model/Models.kt` + nested `TaskRow`/`UiState` classes | `Task.weeklyDays: Set`, `UiState: List` properties make the Compose compiler infer the classes unstable → row composables can't be skipped on unrelated recomposition | `@Immutable` on all 24 domain models + the per-screen row/state classes |
| 4 | Ephemeral debug signing on CI | `.github/workflows/android-build.yml` | Every CI run generated a fresh `~/.android/debug.keystore` → each APK had a different signature → Android refuses updates ("App not installed") | Committed dev keystore (base64) + `signingConfigs.napdev`; CI builds a **signed release APK** — all future builds install over each other |

Navigation itself was already correct (`popUpTo(start){saveState=true}`,
`launchSingleTop`, `restoreState=true`), and ViewModels survive tab switches, so
no data reload was happening — the lag came from findings 1–3 landing on the
same frame as the new screen's first composition.

## 2. Interaction & motion system (v3.1.0)

- `Modifier.pressFeedback()` — 0.97 press scale + light haptic tick, 120 ms;
  wired into `PrimaryButton`, `SecondaryButton`, `SecondaryCompactButton`,
  `NaIconButton`, `DestructiveButton`.
- `NaSpeedDial` — smart FAB menu (Add Task / New goal / Start focus / Daily
  review) with scrim, back-press dismissal, staggered scale-in, plus→close
  icon morph. RTL-safe and screen-reader labeled.
- `NaConfirmDialog` — unified confirmation dialog (icon chip, destructive
  tint) used for task deletion.
- Tasks: swipe End-to-Start = complete (late tasks raise the confirm dialog),
  swipe Start-to-End = delete with Undo snackbar; long-press multi-selection
  with a contextual toolbar (complete / delete / clear) and batch Undo.
- Durations follow the token scale in `theme/Design.kt` (`NaMotion`).

## 3. How to benchmark (REQUIRED before claiming any future speedup)

The `:benchmark` module contains the requested scenarios: cold startup, tab
round trip (Home→Plan→Growth→Focus→Home), task-list scrolling, opening the
task editor, and completing a task.

```
# on a real device, screen on, app in English locale
./gradlew :app:installRelease :benchmark:installAndroidTest
./gradlew :benchmark:connectedAndroidTest
```

FrameTimingMetric reports janky-frame counts and over-run frame durations.
Record baseline numbers, apply a change, re-run, then compare. No improvement
may be claimed without these runs — benchmark results depend on the device.

## 4. Signing policy

`app/signing/naplanner-dev.jks.b64` (decoded by Gradle at configuration time)
is a **dev-distribution key committed on purpose**: it guarantees every
dev-build APK installs over the previous one. It must NOT be used for a Play
Store release — generate a separate, privately stored key for that.
