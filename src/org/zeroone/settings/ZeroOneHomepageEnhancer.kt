/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package org.zeroone.settings

import android.app.settings.SettingsEnums
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.SystemProperties
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.deviceinfo.aboutphone.AboutDevice
import com.android.settings.homepage.SettingsHomepageActivity
import com.android.settingslib.widget.theme.R as ThemeR
import com.google.android.material.card.MaterialCardView

/**
 * Enhances SettingsHomepageActivity with ZeroOne OS's editorial top header, frosted search pill,
 * and interactive Bento quick-hub while leaving upstream XMLs and SearchFeatureProvider untouched.
 */
object ZeroOneHomepageEnhancer {
    private const val TAG_HEADER_ROW = "zeroone_editorial_header"
    private const val TAG_BENTO_DASHBOARD = "zeroone_bento_dashboard"
    private const val PROP_ZEROONE_VERSION = "ro.zeroone.version"

    @JvmStatic
    fun attach(activity: SettingsHomepageActivity) {
        restyleTopAppBar(activity)
        injectBentoDashboard(activity)
    }

    private fun restyleTopAppBar(activity: SettingsHomepageActivity) {
        val appBarContainer = activity.findViewById<LinearLayout>(R.id.app_bar_container) ?: return
        val density = activity.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        // Switch container to vertical so our editorial header sits cleanly above the search pill.
        appBarContainer.orientation = LinearLayout.VERTICAL

        if (appBarContainer.findViewWithTag<View>(TAG_HEADER_ROW) == null) {
            val headerRow = LinearLayout(activity).apply {
                tag = TAG_HEADER_ROW
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    bottomMargin = dp(12)
                }
                setPadding(dp(4), dp(4), dp(4), 0)
            }

            val titleView = TextView(activity).apply {
                text = activity.getString(R.string.settings_label)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                letterSpacing = -0.02f
                setTextColor(
                    ContextCompat.getColor(activity, ThemeR.color.settingslib_materialColorOnSurface),
                )
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f,
                )
            }

            val version = SystemProperties.get(PROP_ZEROONE_VERSION, Build.VERSION.RELEASE)
                .ifBlank { Build.VERSION.RELEASE }
            val badgeView = TextView(activity).apply {
                text = activity.getString(R.string.zeroone_home_badge, version)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                letterSpacing = 0.08f
                setTextColor(
                    ContextCompat.getColor(
                        activity,
                        ThemeR.color.settingslib_materialColorOnPrimaryContainer,
                    ),
                )
                setBackgroundResource(R.drawable.zeroone_category_chip_background)
                backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(
                        activity,
                        ThemeR.color.settingslib_materialColorPrimaryContainer,
                    ),
                )
                setPadding(dp(12), dp(6), dp(12), dp(6))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    SubSettingLauncher(activity)
                        .setDestination(AboutDevice::class.java.name)
                        .setSourceMetricsCategory(SettingsEnums.SETTINGS_HOMEPAGE)
                        .setIsSecondLayerPage(true)
                        .launch()
                }
            }

            headerRow.addView(titleView)
            headerRow.addView(badgeView)
            appBarContainer.addView(headerRow, 0)
        }

        // Transform the pitch-black stock search pill into a frosted tonal ZeroOne search pill.
        val searchActionBar = activity.findViewById<View>(R.id.search_action_bar) ?: return
        searchActionBar.minimumHeight = dp(52)
        searchActionBar.setPaddingRelative(dp(18), dp(0), dp(18), dp(0))
        searchActionBar.setBackgroundResource(R.drawable.zeroone_search_pill_bg)

        val cardParent = searchActionBar.parent as? MaterialCardView
        cardParent?.apply {
            setCardBackgroundColor(Color.TRANSPARENT)
            strokeWidth = 0
            cardElevation = 0f
            radius = dp(26).toFloat()
        }

        activity.findViewById<ImageView>(R.id.imageView)?.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(activity, ThemeR.color.settingslib_materialColorPrimary),
        )
        activity.findViewById<TextView>(R.id.search_bar_title)?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(
                ContextCompat.getColor(activity, ThemeR.color.settingslib_materialColorOnSurfaceVariant),
            )
        }
    }

    private fun injectBentoDashboard(activity: SettingsHomepageActivity) {
        val homepageContainer = activity.findViewById<LinearLayout>(R.id.homepage_container) ?: return
        if (homepageContainer.findViewWithTag<View>(TAG_BENTO_DASHBOARD) != null) return

        // Reset the upstream -8dp top margin so our Bento header sits cleanly below the search bar.
        (homepageContainer.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            if (lp.topMargin < 0) {
                lp.topMargin = 0
                homepageContainer.layoutParams = lp
            }
        }

        val composeView = ComposeView(activity).apply {
            tag = TAG_BENTO_DASHBOARD
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            setContent {
                ZeroOneHomepageDashboard()
            }
        }

        homepageContainer.addView(composeView, 0)
    }
}
