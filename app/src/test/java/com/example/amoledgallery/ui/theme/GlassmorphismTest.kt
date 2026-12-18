package com.example.amoledgallery.ui.theme

import com.example.amoledgallery.util.LauncherIcon
import androidx.compose.ui.graphics.luminance
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Glassmorphism style: how it maps onto the design languages, its palettes, shapes and launcher icon. */
class GlassmorphismTest {

    @After fun resetFlag() { ThemeState.glassmorphism = false }

    @Test fun styleMappingRoundTrips() {
        AppStyle.entries.forEach { style ->
            assertEquals(style, AppStyle.of(style.language, style.glass))
        }
        assertEquals(AppStyle.GLASSMORPHISM, AppStyle.of(DesignLanguage.IOS_LIQUID_GLASS, glass = true))
        assertEquals(AppStyle.IOS_LIQUID_GLASS, AppStyle.of(DesignLanguage.IOS_LIQUID_GLASS, glass = false))
        // The flag only means something on top of iOS; a stale flag never turns another design into glass.
        assertEquals(AppStyle.SAMSUNG_ONEUI, AppStyle.of(DesignLanguage.SAMSUNG_ONEUI, glass = true))
        assertEquals(AppStyle.XIAOMI_HYPEROS, AppStyle.of(DesignLanguage.XIAOMI_HYPEROS, glass = true))
        assertEquals(5, AppStyle.entries.size)
    }

    @Test fun glassPalettesOnlyWhileGlassIsOn() {
        ThemeState.glassmorphism = false
        assertTrue(presetsFor(DesignLanguage.IOS_LIQUID_GLASS).none { it.id.startsWith("glassm_") })
        ThemeState.glassmorphism = true
        assertEquals(glassmorphismPresets, presetsFor(DesignLanguage.IOS_LIQUID_GLASS))
        // The other designs keep their own palettes whatever the flag says.
        assertTrue(presetsFor(DesignLanguage.SAMSUNG_ONEUI).none { it.id.startsWith("glassm_") })
    }

    @Test fun fourAccentsInDarkAndInLight() {
        val dark = glassmorphismPresets.filter { !it.isLight }
        val light = glassmorphismPresets.filter { it.isLight }
        assertEquals(listOf("glassm_mono", "glassm_lilac", "glassm_aqua", "glassm_pink"), dark.map { it.id })
        assertEquals(listOf("glassm_light_mono", "glassm_light_lilac", "glassm_light_aqua", "glassm_light_pink"), light.map { it.id })
        assertEquals(glassmorphismPresets.size, glassmorphismPresets.map { it.id }.toSet().size)
    }

    @Test fun accentsStayReadableOnTheirBackground() {
        glassmorphismPresets.forEach { palette ->
            val ratio = contrast(palette.accent.luminance(), palette.background.luminance())
            assertTrue("${palette.id} accent contrast $ratio", ratio >= 4.5f)
            val text = contrast(palette.onBackground.luminance(), palette.background.luminance())
            assertTrue("${palette.id} text contrast $text", text >= 7f)
        }
    }

    @Test fun glassShapesOnlyForGlass() {
        assertEquals(glassmorphismShapes, shapeTokensFor(DesignLanguage.IOS_LIQUID_GLASS, glass = true))
        assertEquals(shapeTokensFor(DesignLanguage.IOS_LIQUID_GLASS), shapeTokensFor(DesignLanguage.IOS_LIQUID_GLASS, glass = false))
        assertEquals(shapeTokensFor(DesignLanguage.SAMSUNG_ONEUI), shapeTokensFor(DesignLanguage.SAMSUNG_ONEUI, glass = true))
        assertEquals(14f, glassmorphismShapes.gridItemCornerRadius.value)
    }

    @Test fun everyStyleHasItsOwnLauncherEntry() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.exists() }.readText()
        val aliases = AppStyle.entries.map { LauncherIcon.aliasFor(it) }
        assertEquals(aliases.size, aliases.toSet().size)
        aliases.forEach { alias ->
            val block = Regex("""<activity-alias\s+android:name="\.$alias"(.*?)</activity-alias>""", RegexOption.DOT_MATCHES_ALL)
                .find(manifest)?.groupValues?.get(1)
            assertTrue("missing alias $alias", block != null)
            assertTrue("$alias needs a launcher intent filter", block!!.contains("android.intent.category.LAUNCHER"))
        }
        val glass = Regex("""<activity-alias\s+android:name="\.LauncherGlass"(.*?)>""", RegexOption.DOT_MATCHES_ALL).find(manifest)!!.groupValues[1]
        assertTrue(glass.contains("@mipmap/ic_launcher_glass"))
        // Only the One UI entry starts enabled.
        assertTrue(glass.contains("""android:enabled="false""""))
        assertFalse(manifest.contains("android.permission.INTERNET"))
    }

    private fun contrast(a: Float, b: Float): Float = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}
