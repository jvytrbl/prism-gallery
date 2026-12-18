package com.example.amoledgallery.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.amoledgallery.ui.theme.AppStyle
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.ThemeState

/**
 * Keeps the home-screen icon in step with the chosen design.
 *
 * The manifest has one launcher entry (an activity-alias of MainActivity) per design, each with that
 * design's take on the Prism rosette; only the chosen design's entry is enabled. Switching enables the
 * new entry before disabling the old one, so the app never briefly has no launcher entry, and uses
 * DONT_KILL_APP so the running app is not closed. Some launchers drop a home-screen shortcut when its
 * entry is disabled; the icon in the app drawer always follows. Called when the app goes to the
 * background (MainActivity.onStop): disabling the entry a task was started from closes that task.
 */
object LauncherIcon {

    internal fun aliasFor(style: AppStyle): String = when (style) {
        AppStyle.SAMSUNG_ONEUI -> "LauncherOneUi"
        AppStyle.GOOGLE_EXPRESSIVE -> "LauncherGemini"
        AppStyle.IOS_LIQUID_GLASS -> "LauncherIos"
        AppStyle.XIAOMI_HYPEROS -> "LauncherHyperOs"
        AppStyle.GLASSMORPHISM -> "LauncherGlass"
    }

    /** The One UI entry is the one enabled in the manifest (One UI is the default design). */
    private val MANIFEST_DEFAULT = AppStyle.SAMSUNG_ONEUI

    /** Glassmorphism has its own icon; it is layered on [DesignLanguage.IOS_LIQUID_GLASS]. */
    fun apply(context: Context, language: DesignLanguage) {
        val current = AppStyle.of(language, ThemeState.glassmorphism)
        val pm = context.packageManager
        fun component(design: AppStyle) =
            ComponentName(context.packageName, "com.example.amoledgallery.${aliasFor(design)}")
        fun isEnabled(design: AppStyle): Boolean =
            when (runCatching { pm.getComponentEnabledSetting(component(design)) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> design == MANIFEST_DEFAULT
                else -> false
            }
        fun set(design: AppStyle, enabled: Boolean) {
            if (isEnabled(design) == enabled) return
            runCatching {
                pm.setComponentEnabledSetting(
                    component(design),
                    if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        set(current, true)
        AppStyle.entries.filter { it != current }.forEach { set(it, false) }
    }
}
