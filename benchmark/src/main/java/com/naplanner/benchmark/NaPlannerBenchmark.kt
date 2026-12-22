package com.naplanner.benchmark

import android.content.Intent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NaPlanner performance benchmarks — the requested regression scenarios.
 *
 * How to run (on a REAL device, screen on, English UI locale so the bottom-tab
 * content descriptions match):
 *
 *   ./gradlew :app:installRelease :benchmark:installAndroidTest
 *   ./gradlew :benchmark:connectedAndroidTest
 *
 * Results land in benchmark/build/outputs (JSON + Android Studio benchmark
 * report). Record the numbers BEFORE an optimization pass; never claim an
 * improvement without re-running these measurements.
 */
@RunWith(AndroidJUnit4::class)
class NaPlannerBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    private fun appIntent() = Intent().apply {
        setPackage("com.naplanner.app")
    }

    /** Scenario 1 — cold startup frame timing (no compilation: worst case). */
    @Test
    fun startupCold() = benchmarkRule.measureRepeated(
        packageName = "com.naplanner.app",
        metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
        iterations = 8,
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.COLD
    ) {
        startActivityIntent = appIntent()
        device.wait(Until.hasObject(By.desc("Home")), 5_000)
    }

    /** Scenarios 2–5 — tab round trip: Home → Plan → Growth → Focus → Home. */
    @Test
    fun tabSwitchRoundTrip() = benchmarkRule.measureRepeated(
        packageName = "com.naplanner.app",
        metrics = listOf(FrameTimingMetric()),
        iterations = 8,
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM
    ) {
        startActivityIntent = appIntent()
        device.wait(Until.hasObject(By.desc("Home")), 5_000)

        tapTab(device, "Plan")
        device.waitForIdle()
        tapTab(device, "Growth")
        device.waitForIdle()
        tapTab(device, "Focus")
        device.waitForIdle()
        tapTab(device, "Home")
        device.waitForIdle()
    }

    /** Scenario 6 — scroll the task list on the Plan tab. */
    @Test
    fun scrollTasksList() = benchmarkRule.measureRepeated(
        packageName = "com.naplanner.app",
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM
    ) {
        startActivityIntent = appIntent()
        device.wait(Until.hasObject(By.desc("Home")), 5_000)

        tapTab(device, "Plan")
        device.waitForIdle()
        repeat(6) {
            device.swipe(
                device.displayWidth / 2,
                device.displayHeight * 3 / 4,
                device.displayWidth / 2,
                device.displayHeight / 4,
                25
            )
        }
    }

    /** Scenario 7 — open the smart action menu + task editor, then back out. */
    @Test
    fun openTaskEditor() = benchmarkRule.measureRepeated(
        packageName = "com.naplanner.app",
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM
    ) {
        startActivityIntent = appIntent()
        device.wait(Until.hasObject(By.desc("Home")), 5_000)

        val menu = device.findObject(By.desc("Quick actions")) ?: return@measureRepeated
        menu.click()
        val addTask = device.wait(Until.hasObject(By.textContains("Add Task")), 3_000)
        if (addTask) {
            device.findObject(By.textContains("Add Task"))?.click()
            device.waitForIdle()
            device.pressBack()
        }
        device.pressBack()
    }

    /** Scenario 8/9 — complete the first checkable task row on the dashboard. */
    @Test
    fun completeTask() = benchmarkRule.measureRepeated(
        packageName = "com.naplanner.app",
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM
    ) {
        startActivityIntent = appIntent()
        device.wait(Until.hasObject(By.desc("Home")), 5_000)

        val firstRowCheckbox = device.findObjects(By.checkable(true)).firstOrNull()
            ?: return@measureRepeated
        firstRowCheckbox.click()
        device.waitForIdle()
    }

    private fun tapTab(device: UiDevice, label: String) {
        device.findObject(By.desc(label))?.click()
    }
}
