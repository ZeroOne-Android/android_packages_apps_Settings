/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package org.zeroone.settings

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.homepage.TopLevelSettings
import com.android.settings.widget.HomepagePreference
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.UntitledPreferenceCategory
import com.android.settingslib.widget.theme.R as ThemeR

/**
 * Lightweight, recycle-safe RecyclerView styler that unifies all Settings pages (homepage rows
 * and every XML sub-page) under ZeroOne OS's visual language without modifying individual screen XMLs.
 */
object ZeroOnePreferenceStyler {
    private const val TAG_CHEVRON = "zeroone_trailing_chevron"

    private data class OrigTitleState(
        val typeface: Typeface?,
        val textColors: ColorStateList?,
        val drawablePadding: Int,
    )

    private data class OrigIconState(
        val width: Int,
        val height: Int,
        val padStart: Int,
        val padTop: Int,
        val padEnd: Int,
        val padBottom: Int,
        val background: Drawable?,
        val tint: ColorStateList?,
    )

    @JvmStatic
    fun attach(fragment: SettingsPreferenceFragment, recyclerView: RecyclerView?) {
        if (recyclerView == null) return
        val isHomepage = fragment is TopLevelSettings

        recyclerView.addOnChildAttachStateChangeListener(
            object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) {
                    styleChild(recyclerView, view, isHomepage)
                }

                override fun onChildViewDetachedFromWindow(view: View) = Unit
            },
        )
    }

    private fun styleChild(recyclerView: RecyclerView, view: View, isHomepage: Boolean) {
        val adapter = recyclerView.adapter as? PreferenceGroupAdapter ?: return
        val pos = recyclerView.getChildAdapterPosition(view)
        if (pos == RecyclerView.NO_POSITION || pos >= adapter.itemCount) return
        val pref = adapter.getItem(pos) ?: return
        val context = view.context

        if (isHomepage) {
            styleHomepageItem(context, view, pref)
        } else {
            styleSubPageItem(context, view, pref)
        }
    }

    private fun styleHomepageItem(context: Context, view: View, pref: Preference) {
        if (pref is PreferenceCategory) return

        val title = view.findViewById<TextView>(android.R.id.title)
        title?.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        // Add a subtle trailing chevron to HomepagePreference rows without active alert badges.
        if (pref is HomepagePreference && view is LinearLayout &&
            view.orientation == LinearLayout.HORIZONTAL
        ) {
            val alertFrame = view.findViewById<View>(R.id.alert_frame)
            val alertVisible = alertFrame != null && alertFrame.visibility == View.VISIBLE
            var chevron = view.findViewWithTag<ImageView>(TAG_CHEVRON)
            if (chevron == null) {
                val dp = { v: Int -> (v * context.resources.displayMetrics.density).toInt() }
                chevron = ImageView(context).apply {
                    tag = TAG_CHEVRON
                    setImageResource(R.drawable.zeroone_chevron_right)
                    alpha = 0.55f
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        marginEnd = dp(14)
                    }
                }
                view.addView(chevron)
            }
            chevron.visibility = if (alertVisible) View.GONE else View.VISIBLE
        }
    }

    private fun styleSubPageItem(context: Context, view: View, pref: Preference) {
        val title = view.findViewById<TextView>(android.R.id.title)

        // 1. Sub-page category headers: ZeroOne vertical accent bar + primary SemiBold label.
        val isTitledCategory = pref is PreferenceCategory &&
            pref !is UntitledPreferenceCategory &&
            !pref.title.isNullOrBlank()
        if (title != null) {
            if (isTitledCategory) {
                if (title.getTag(R.id.zeroone_tag_orig_title_state) == null) {
                    title.setTag(
                        R.id.zeroone_tag_orig_title_state,
                        OrigTitleState(
                            typeface = title.typeface,
                            textColors = title.textColors,
                            drawablePadding = title.compoundDrawablePadding,
                        ),
                    )
                }
                val dp = { v: Int -> (v * context.resources.displayMetrics.density).toInt() }
                title.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    R.drawable.zeroone_section_bar,
                    0,
                    0,
                    0,
                )
                title.compoundDrawablePadding = dp(8)
                title.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                title.setTextColor(
                    ContextCompat.getColor(context, ThemeR.color.settingslib_materialColorPrimary),
                )
            } else {
                val orig = title.getTag(R.id.zeroone_tag_orig_title_state) as? OrigTitleState
                if (orig != null) {
                    title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
                    title.compoundDrawablePadding = orig.drawablePadding
                    title.typeface = orig.typeface
                    if (orig.textColors != null) {
                        title.setTextColor(orig.textColors)
                    }
                    title.setTag(R.id.zeroone_tag_orig_title_state, null)
                }
            }
        }

        // 2. Sub-page system vector icons: frame inside a 38dp ZeroOne rounded-square tonal badge.
        val iconView = view.findViewById<ImageView>(android.R.id.icon) ?: return
        if (shouldBadgeIcon(context, pref, iconView)) {
            applyTonalIconBadge(context, iconView)
        } else {
            restoreIconIfNeeded(iconView)
        }
    }

    private fun shouldBadgeIcon(
        context: Context,
        pref: Preference,
        iconView: ImageView,
    ): Boolean {
        if (pref is PreferenceCategory || pref is MainSwitchPreference) return false
        if (iconView.visibility != View.VISIBLE) return false
        val drawable = iconView.drawable ?: return false
        // Skip full-color app icons / adaptive icons / bitmaps so app lists stay crisp and unclipped.
        if (drawable is BitmapDrawable || drawable is AdaptiveIconDrawable || drawable is LayerDrawable) {
            return false
        }
        val maxPx = (28 * context.resources.displayMetrics.density).toInt()
        if (drawable.intrinsicWidth > maxPx || drawable.intrinsicHeight > maxPx) {
            return false
        }
        return true
    }

    private fun applyTonalIconBadge(context: Context, iconView: ImageView) {
        if (iconView.getTag(R.id.zeroone_tag_orig_icon_state) == null) {
            val lp = iconView.layoutParams
            iconView.setTag(
                R.id.zeroone_tag_orig_icon_state,
                OrigIconState(
                    width = lp?.width ?: ViewGroup.LayoutParams.WRAP_CONTENT,
                    height = lp?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT,
                    padStart = iconView.paddingStart,
                    padTop = iconView.paddingTop,
                    padEnd = iconView.paddingEnd,
                    padBottom = iconView.paddingBottom,
                    background = iconView.background,
                    tint = iconView.imageTintList,
                ),
            )
        }
        val dp = { v: Int -> (v * context.resources.displayMetrics.density).toInt() }
        val badgeSize = dp(38)
        val pad = dp(8)
        iconView.setBackgroundResource(R.drawable.zeroone_icon_badge_bg)
        iconView.setPaddingRelative(pad, pad, pad, pad)
        iconView.scaleType = ImageView.ScaleType.FIT_CENTER
        iconView.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(context, ThemeR.color.settingslib_materialColorPrimary),
        )
        iconView.layoutParams?.let { lp ->
            if (lp.width != badgeSize || lp.height != badgeSize) {
                lp.width = badgeSize
                lp.height = badgeSize
                iconView.layoutParams = lp
            }
        }
    }

    private fun restoreIconIfNeeded(iconView: ImageView) {
        val orig = iconView.getTag(R.id.zeroone_tag_orig_icon_state) as? OrigIconState ?: return
        iconView.background = orig.background
        iconView.setPaddingRelative(orig.padStart, orig.padTop, orig.padEnd, orig.padBottom)
        iconView.imageTintList = orig.tint
        iconView.layoutParams?.let { lp ->
            lp.width = orig.width
            lp.height = orig.height
            iconView.layoutParams = lp
        }
        iconView.setTag(R.id.zeroone_tag_orig_icon_state, null)
    }
}
