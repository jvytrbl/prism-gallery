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
 * The part up to the first frame also becomes the startup profile used for the DEX layout.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Before
    fun photos() = seedPhotos()

    @Test
    fun generate() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = true,
    ) {
        grantMediaAccess()
        pressHome()
        startActivityAndWait()
        browse()
    }
}
