/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package org.zeroone.settings

import android.app.UiModeManager
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemProperties
import android.os.UserHandle
import android.provider.Settings
import android.text.format.Formatter
import android.view.Display
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.settings.DisplaySettings
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.deviceinfo.StorageDashboardFragment
import com.android.settings.deviceinfo.aboutphone.AboutDevice
import com.android.settings.fuelgauge.batteryusage.PowerUsageSummary
import org.zeroone.customizations.ZeroOneCustomizations
import org.zeroone.customizations.compose.components.Haptic
import org.zeroone.customizations.compose.components.rememberHaptic
import org.zeroone.customizations.compose.components.squishable
import org.zeroone.customizations.compose.theme.ZeroOneTheme
import kotlin.math.roundToInt

private const val PROP_ZEROONE_VERSION = "ro.zeroone.version"
private const val KEY_ZEROONE_QS_CC_STYLE = "zeroone_qs_cc_style"

private fun ccPresetShortName(id: Int): String = when (id) {
    1 -> "OxygenOS"
    2 -> "ColorOS"
    3 -> "HyperOS"
    4 -> "iOS 26"
    5 -> "OriginOS"
    else -> "ZeroOne"
}

private data class HomeTelemetry(
    val deviceName: String,
    val zeroOneVersion: String,
    val androidVersion: String,
    val batteryPct: Int,
    val batteryCharging: Boolean,
    val batteryTempC: Int?,
    val storageUsedLabel: String,
    val storageTotalLabel: String,
    val storageFraction: Float,
    val refreshRateHz: Int,
    val isDarkMode: Boolean,
    val powerSaveMode: Boolean,
    val ccPresetId: Int,
)

private fun readHomeTelemetry(context: Context): HomeTelemetry {
    val deviceName = Settings.Global.getString(
        context.contentResolver,
        Settings.Global.DEVICE_NAME,
    )?.takeIf { it.isNotBlank() } ?: Build.MODEL

    val zoVersion = SystemProperties.get(PROP_ZEROONE_VERSION, Build.VERSION.RELEASE)
        .ifBlank { Build.VERSION.RELEASE }

    // Battery snapshot from sticky broadcast (zero IPC polling, no permissions needed)
    val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val batteryPct = if (level >= 0 && scale > 0) {
        ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
    } else {
        100
    }
    val status = battIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val rawTemp = battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    val tempC = if (rawTemp > 0) (rawTemp / 10f).roundToInt() else null

    // Storage snapshot from /data StatFs
    val (usedLabel, totalLabel, storageFraction) = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes
        val free = stat.availableBytes
        val used = (total - free).coerceAtLeast(0L)
        val frac = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        Triple(
            Formatter.formatShortFileSize(context, used),
            Formatter.formatShortFileSize(context, total),
            frac,
        )
    }.getOrElse { Triple("--", "--", 0f) }

    // Active refresh rate
    val dm = context.getSystemService(DisplayManager::class.java)
    val rate = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.mode?.refreshRate?.roundToInt() ?: 60

    val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val isDark = nightMask == Configuration.UI_MODE_NIGHT_YES
    val powerSave = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    val ccPresetId = runCatching {
        Settings.Secure.getIntForUser(
            context.contentResolver,
            KEY_ZEROONE_QS_CC_STYLE,
            0,
            UserHandle.USER_CURRENT,
        )
    }.getOrDefault(0)

    return HomeTelemetry(
        deviceName = deviceName,
        zeroOneVersion = zoVersion,
        androidVersion = Build.VERSION.RELEASE,
        batteryPct = batteryPct,
        batteryCharging = charging,
        batteryTempC = tempC,
        storageUsedLabel = usedLabel,
        storageTotalLabel = totalLabel,
        storageFraction = storageFraction,
        refreshRateHz = rate,
        isDarkMode = isDark,
        powerSaveMode = powerSave,
        ccPresetId = ccPresetId,
    )
}

private fun launchSubSetting(context: Context, destinationClassName: String) {
    SubSettingLauncher(context)
        .setDestination(destinationClassName)
        .setSourceMetricsCategory(SettingsEnums.SETTINGS_HOMEPAGE)
        .setIsSecondLayerPage(true)
        .launch()
}

@Composable
fun ZeroOneHomepageDashboard(modifier: Modifier = Modifier) {
    ZeroOneTheme {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val haptic = rememberHaptic()
        var telemetry by remember { mutableStateOf(readHomeTelemetry(context)) }

        // Refresh telemetry cleanly once whenever the user returns to Settings (zero background polling).
        DisposableEffect(lifecycleOwner, context) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    telemetry = readHomeTelemetry(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DeviceSpotlightCard(
                telemetry = telemetry,
                onClick = {
                    haptic(Haptic.CLICK)
                    launchSubSetting(context, AboutDevice::class.java.name)
                },
            )

            // 2x2 Flagship Quick-Jump Bento Grid
            val batterySubtitle = when {
                telemetry.batteryCharging -> stringResource(
                    R.string.zeroone_home_tile_battery_charging,
                    telemetry.batteryPct,
                )
                telemetry.batteryTempC != null -> stringResource(
                    R.string.zeroone_home_tile_battery_stats,
                    telemetry.batteryPct,
                    telemetry.batteryTempC!!,
                )
                else -> stringResource(R.string.zeroone_home_tile_battery_pct, telemetry.batteryPct)
            }
            val storageSubtitle = stringResource(
                R.string.zeroone_home_tile_storage_stats,
                telemetry.storageUsedLabel,
                telemetry.storageTotalLabel,
            )
            val displaySubtitle = stringResource(
                if (telemetry.isDarkMode) R.string.zeroone_home_tile_display_dark
                else R.string.zeroone_home_tile_display_light,
                telemetry.refreshRateHz,
            )

            val colors = MaterialTheme.colorScheme

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickBentoTile(
                    icon = Icons.Rounded.AutoAwesome,
                    badgeColor = colors.primaryContainer,
                    iconTint = colors.onPrimaryContainer,
                    title = stringResource(R.string.zeroone_home_tile_zeroone),
                    subtitle = if (telemetry.ccPresetId != 0) {
                        ccPresetShortName(telemetry.ccPresetId)
                    } else {
                        stringResource(R.string.zeroone_home_tile_zeroone_sub)
                    },
                    progress = null,
                    progressColor = colors.primary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        launchSubSetting(context, ZeroOneCustomizations::class.java.name)
                    },
                )
                QuickBentoTile(
                    icon = if (telemetry.batteryCharging) {
                        Icons.Rounded.BatteryChargingFull
                    } else {
                        Icons.Rounded.BatteryFull
                    },
                    badgeColor = colors.secondaryContainer,
                    iconTint = colors.onSecondaryContainer,
                    title = stringResource(R.string.power_usage_summary_title),
                    subtitle = batterySubtitle,
                    progress = telemetry.batteryPct / 100f,
                    progressColor = colors.primary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        launchSubSetting(context, PowerUsageSummary::class.java.name)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickBentoTile(
                    icon = Icons.Rounded.Storage,
                    badgeColor = colors.tertiaryContainer,
                    iconTint = colors.onTertiaryContainer,
                    title = stringResource(R.string.storage_settings),
                    subtitle = storageSubtitle,
                    progress = telemetry.storageFraction,
                    progressColor = colors.tertiary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        launchSubSetting(context, StorageDashboardFragment::class.java.name)
                    },
                )
                QuickBentoTile(
                    icon = Icons.Rounded.Brightness6,
                    badgeColor = colors.surfaceContainerHighest,
                    iconTint = colors.primary,
                    title = stringResource(R.string.display_settings),
                    subtitle = displaySubtitle,
                    progress = null,
                    progressColor = colors.primary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        launchSubSetting(context, DisplaySettings::class.java.name)
                    },
                )
            }

            // Quick Action Pill Strip: 1-tap QS Control Center Studio, Dark/Light Mode, Monet Colors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionPill(
                    icon = Icons.Rounded.DashboardCustomize,
                    label = stringResource(
                        R.string.zeroone_home_chip_qs,
                        ccPresetShortName(telemetry.ccPresetId),
                    ),
                    highlighted = telemetry.ccPresetId != 0,
                    modifier = Modifier.weight(1.35f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        launchSubSetting(context, "org.zeroone.customizations.fragment.QS")
                    },
                )
                QuickActionPill(
                    icon = if (telemetry.isDarkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    label = stringResource(
                        if (telemetry.isDarkMode) R.string.zeroone_home_chip_dark
                        else R.string.zeroone_home_chip_light,
                    ),
                    highlighted = telemetry.isDarkMode,
                    enabled = !telemetry.powerSaveMode,
                    modifier = Modifier.weight(0.95f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        val uiModeManager = context.getSystemService(UiModeManager::class.java)
                        uiModeManager?.nightMode = if (telemetry.isDarkMode) {
                            UiModeManager.MODE_NIGHT_NO
                        } else {
                            UiModeManager.MODE_NIGHT_YES
                        }
                    },
                )
                QuickActionPill(
                    icon = Icons.Rounded.Palette,
                    label = stringResource(R.string.zeroone_home_chip_colors),
                    highlighted = false,
                    modifier = Modifier.weight(0.95f),
                    onClick = {
                        haptic(Haptic.CLICK)
                        launchSubSetting(context, "org.zeroone.customizations.fragment.MonetSettings")
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (highlighted) colors.primaryContainer.copy(alpha = 0.72f)
    else colors.surfaceContainerLow
    val content = if (highlighted) colors.onPrimaryContainer else colors.onSurface
    val borderColor = if (highlighted) colors.primary.copy(alpha = 0.36f)
    else colors.outlineVariant.copy(alpha = 0.34f)

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(40.dp)
            .squishable(scaleDown = 0.95f),
        shape = CircleShape,
        color = container,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content.copy(alpha = if (enabled) 1f else 0.42f),
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = content.copy(alpha = if (enabled) 1f else 0.42f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeviceSpotlightCard(
    telemetry: HomeTelemetry,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val brandCyan = colorResource(R.color.zeroone_brand_cyan)
    val brandViolet = colorResource(R.color.zeroone_brand_violet)
    val glowStart = lerp(colors.primary, brandCyan, 0.35f).copy(alpha = 0.22f)
    val glowEnd = lerp(colors.tertiary, brandViolet, 0.35f).copy(alpha = 0.20f)
    val ringTint = colors.onSurface

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .squishable(scaleDown = 0.97f),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.42f)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle ZeroOne aurora wash + orbital corner rings (static, zero frame-loop overhead)
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(glowStart, Color.Transparent, glowEnd),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
                val center = Offset(size.width * 0.94f, size.height * 0.14f)
                val stroke = 1.dp.toPx()
                drawCircle(
                    color = ringTint.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.62f,
                    center = center,
                    style = Stroke(width = stroke),
                )
                drawCircle(
                    color = ringTint.copy(alpha = 0.05f),
                    radius = size.minDimension * 0.96f,
                    center = center,
                    style = Stroke(width = stroke),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // ZeroOne 01. Emblem
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_settings_derpfest_expressive),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colors.onPrimaryContainer),
                        modifier = Modifier.size(28.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = telemetry.deviceName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.zeroone_home_os_subtitle,
                            telemetry.zeroOneVersion,
                            telemetry.androidVersion,
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.15.sp,
                        ),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickBentoTile(
    icon: ImageVector,
    badgeColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    progress: Float?,
    progressColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.squishable(scaleDown = 0.96f),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.36f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (progress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.surfaceContainerHighest),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                            .clip(RoundedCornerShape(2.dp))
                            .background(progressColor),
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
