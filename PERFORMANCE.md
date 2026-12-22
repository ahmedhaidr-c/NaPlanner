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
| 4 | Ephemeral debug signing on CI | CI runner | Every CI run generated a fresh `~/.android/debug.keystore` → each APK had a different signature → Android refuses updates ("App not installed") | Committed dev keystore (base64, decoded by Gradle) + `signingConfigs.napdev`; BOTH debug and release builds now sign with the SAME stable key — every new APK installs over the previous one |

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
task editor, and completing a task. The module is OPT-IN — enable it with a
Gradle property so normal builds stay untouched:

```
# on a real device, screen on, app in English locale
./gradlew -PincludeBenchmarks=true :app:installRelease :benchmark:installAndroidTest
./gradlew -PincludeBenchmarks=true :benchmark:connectedAndroidTest
```

FrameTimingMetric reports janky-frame counts and over-run frame durations.
Record baseline numbers, apply a change, re-run, then compare. No improvement
may be claimed without these runs — benchmark results depend on the device.

## 4. Signing policy

`app/signing/naplanner-dev.jks.b64` (decoded by Gradle at configuration time)
is a **dev-distribution key committed on purpose**: it guarantees every
dev-build APK installs over the previous one. It must NOT be used for a Play
Store release — generate a separate, privately stored key for that.

## 5. CI note

CI (`.github/workflows/android-build.yml`) currently publishes the DEBUG
variant APK — since v3.1.0 the debug build is signed with the stable napdev
key too, so updates install over each other. To switch CI to the slimmer
signed RELEASE APK, edit the workflow: `gradle :app:assembleRelease
:app:testDebugUnitTest` and publish `app/build/outputs/apk/release/*.apk`
(the bot connection cannot modify workflow files itself — GitHub Apps need
the "workflows" permission for that).

## 6. Build repair log (2026-12-22 — how v3.1.0 actually got green)

The v3.1.0 code had never compiled when the signing commit landed: three
infrastructure bugs turned every CI run red. Each cause below was read from
the actual `build_log.txt` (published to the `ci-failure` release), never
guessed:

| # | CI error observed | Root cause | Fix |
|---|-------------------|-----------|-----|
| 1 | `ScriptCompilationException: Unresolved reference: util` — build died in 18 s | `java.util.Base64` does not resolve inside the Kotlin DSL script scope | top-level `import java.util.Base64` in `app/build.gradle.kts` |
| 2 | `IllegalArgumentException: Illegal base64 character a` | `Base64.getDecoder()` (strict RFC 4648) rejects the line breaks inside the 48-line keystore blob | `Base64.getMimeDecoder()` |
| 3 | the committed keystore decoded to an unusable keystore | `app/signing/naplanner-dev.jks.b64` had been corrupted in transit on push | restored the pristine local copy (byte-identical; decodes to the napdev key, alias `naplanner`) |
| 4 | 29 Kotlin compile errors on the first real compilation | missing `androidx.compose.ui.unit.dp` import in `NaInteractions.kt`; `.flowOn(…)` chained on the `UiState(…)` expression INSIDE three `combine` lambdas (compiler reads it as `flowOn` on a non-Flow receiver); `SwipeToDismissBox` has no `gesturesEnabled` parameter in this material3 version; missing `fillMaxWidth` import in `TasksScreen` | imports added; `flowOn` moved outside the lambdas so it applies to the combine flow; swipe pause during multi-selection now lives in `confirmValueChange` returning false |

Final state: CI green on commit `a735b26` — `compileDebugKotlin`, the 50
unit tests and `assembleDebug` all pass; APK auto-published to the
`dev-build` release (66.15 MB, `versionName` 3.1.0 verified in the merged
manifest, v2 signature block present = napdev-signed).

Install note: APKs signed before the napdev key existed (v3.0.0 and older
dev builds) used ephemeral CI keys, so Android will refuse an in-place
update — export a JSON backup from the old app first (Profile → Data →
Backup), uninstall, install this build, then restore.
