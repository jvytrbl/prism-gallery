package com.example.amoledgallery.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold start and grid scrolling, each without any ahead-of-time compilation (as a sideloaded APK runs before
 * the profile is installed) and with the bundled profile. The workflow prints the medians side by side.
 */
@RunWith(AndroidJUnit4::class)
class SpeedBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Before
    fun photos() = seedPhotos()

    @Test
    fun startupWithoutProfile() = startup(CompilationMode.None())

    @Test
    fun startupWithProfile() = startup(CompilationMode.Partial(BaselineProfileMode.Require))

    @Test
    fun scrollWithoutProfile() = scroll(CompilationMode.None())

    @Test
    fun scrollWithProfile() = scroll(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun startup(mode: CompilationMode) = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 20,
        setupBlock = {
            grantMediaAccess()
            pressHome()
        },
    ) {
        startActivityAndWait()
        waitForGrid()
    }

    private fun scroll(mode: CompilationMode) = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            grantMediaAccess()
            pressHome()
            startActivityAndWait()
            waitForGrid()
        },
    ) {
        scrollGrid(times = 4)
    }
}
