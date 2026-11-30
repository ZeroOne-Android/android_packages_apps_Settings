/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package org.zeroone.settings

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageButton
import android.widget.Toolbar
import androidx.core.content.ContextCompat
import com.android.settings.R
import com.android.settings.core.SettingsBaseActivity
import com.android.settingslib.widget.theme.R as ThemeR
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.CollapsingToolbarLayout

/**
 * Applies the ZeroOne OS header visual language to every sub-page inside SettingsBaseActivity
 * (circular tonal back navigation pill and crisp title typography) with a single hook call.
 */
object ZeroOneSubPageStyler {

    @JvmStatic
    fun attach(
        activity: SettingsBaseActivity,
        toolbar: Toolbar?,
        collapsingToolbar: CollapsingToolbarLayout?,
        appBarLayout: AppBarLayout?,
    ) {
        val density = activity.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        collapsingToolbar?.apply {
            setExpandedTitleTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
            setCollapsedTitleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            expandedTitleMarginStart = dp(20)
            expandedTitleMarginEnd = dp(20)
        }

        appBarLayout?.elevation = 0f

        if (toolbar != null) {
            // Try immediately on next frame, and also catch late setDisplayHomeAsUpEnabled(true) calls.
            val listener = object : ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    if (styleNavigationButton(activity, toolbar, dp)) {
                        if (toolbar.viewTreeObserver.isAlive) {
                            toolbar.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        }
                    }
                }
            }
            toolbar.viewTreeObserver.addOnGlobalLayoutListener(listener)
            toolbar.post { styleNavigationButton(activity, toolbar, dp) }
        }
    }

    private fun styleNavigationButton(
        activity: SettingsBaseActivity,
        toolbar: Toolbar,
        dp: (Int) -> Int,
    ): Boolean {
        val navButton = findNavigationButton(toolbar) ?: return false
        if (navButton.getTag(R.id.zeroone_tag_nav_styled) == true) return true
        navButton.setTag(R.id.zeroone_tag_nav_styled, true)

        val size = dp(40)
        navButton.setBackgroundResource(R.drawable.zeroone_circle_nav_bg)
        navButton.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(activity, ThemeR.color.settingslib_materialColorOnSurface),
        )
        navButton.setPadding(dp(8), dp(8), dp(8), dp(8))
        (navButton.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            lp.width = size
            lp.height = size
            lp.marginStart = dp(12)
            lp.marginEnd = dp(8)
            navButton.layoutParams = lp
        }
        return true
    }

    private fun findNavigationButton(toolbar: Toolbar): ImageButton? {
        for (i in 0 until toolbar.childCount) {
            val child: View = toolbar.getChildAt(i)
            if (child is ImageButton) {
                return child
            }
        }
        return null
    }
}
