package com.example.amoledgallery.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code that runs while the app starts and while it is used, and writes it to
 * app/src/release/generated/baselineProfiles (`./gradlew :app:generateBaselineProfile` on a connected emulator).
 *
 * [startup] covers only the way to the first screen of photos; it also becomes the startup profile, which decides
 * the DEX layout, so it is kept to just that. [browsing] adds the everyday path through the app to the baseline
 * profile only.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Before
    fun photos() = seedPhotos()

    @Test
    fun startup() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = true,
    ) {
        grantMediaAccess()
        pressHome()
        startActivityAndWait()
        waitForGrid()
    }

    @Test
    fun browsing() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = false,
    ) {
        grantMediaAccess()
        pressHome()
        startActivityAndWait()
        browse()
    }
}
