/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.deviceinfo.aboutphone

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemProperties
import android.provider.Settings
import android.text.BidiFormatter
import android.text.format.Formatter
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.deviceinfo.StorageDashboardFragment
import com.android.settings.deviceinfo.batteryinfo.BatteryInfoFragment
import com.android.settings.deviceinfo.firmwareversion.FirmwareVersionSettings
import com.android.settings.deviceinfo.hardwareinfo.HardwareInfoFragment
import com.android.settings.overlay.FeatureFactory
import com.android.settings.wifi.tether.WifiDeviceNameTextValidator
import com.android.settingslib.DeviceInfoUtils
import com.android.settingslib.development.DevelopmentSettingsEnabler
import java.io.BufferedReader
import java.io.FileReader
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.derpfest.customizations.compose.components.Haptic
import org.derpfest.customizations.compose.components.NavRow
import org.derpfest.customizations.compose.components.SettingsCard
import org.derpfest.customizations.compose.components.rememberHaptic
import org.derpfest.customizations.compose.components.squishable
import org.derpfest.customizations.compose.theme.DerpFestTheme

private const val PROP_DERPFEST_VERSION = "ro.derpfest.version"
private const val PROP_DERPFEST_RELEASE_TYPE = "ro.derpfest.releasetype"
private const val CHANGELOG_ACTIVITY = "org.derpfest.changelog.MainActivity"
private val CHANGELOG_PACKAGES = arrayOf("org.derpfest.changelog", "org.derpfest.changelog.dev")

/** Reactive refresh handle so [AboutDevice] can trigger instant Compose updates. */
class AboutDeviceRefreshState {
    var tick by mutableIntStateOf(0)
        private set

    fun notifyChanged() {
        tick += 1
    }
}

/** Callback bridge from Compose UI to [AboutDevice] fragment host. */
interface AboutDeviceActions {
    fun onRequestRenameDevice(newName: String)
    fun onSecurityPatchClick()
    fun onBuildNumberClick()
}

/** Creates the ComposeView hosted by [AboutDevice]. */
fun createAboutDeviceComposeView(
    context: Context,
    refreshState: AboutDeviceRefreshState,
    actions: AboutDeviceActions,
): View = ComposeView(context).apply {
    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    setContent {
        DerpFestTheme {
            AboutDeviceScreen(
                refreshTick = refreshState.tick,
                actions = actions,
            )
        }
    }
}

private data class AboutDeviceSnapshot(
    val deviceName: String,
    val maintainerLabel: String,
    val isOfficial: Boolean,
    val releaseType: String,
    val derpVersion: String,
    val androidVersion: String,
    val securityPatch: String,
    val buildNumber: String,
    val kernelShort: String,
    val kernelFull: String,
    val socLabel: String,
    val ramGb: Int,
    val romGb: String,
    val usedStorageFormatted: String,
    val storageUsedFraction: Float,
    val batteryCapacityMah: Int,
    val batteryLevelPct: Int,
    val batteryTempC: Float?,
    val screenRes: String,
    val refreshRateHz: Int,
    val devOptionsEnabled: Boolean,
    val batteryInfoSupported: Boolean,
    val canEditDeviceName: Boolean,
    val changelogComponent: ComponentName?,
)

@Composable
private fun AboutDeviceScreen(
    refreshTick: Int,
    actions: AboutDeviceActions,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollState = rememberScrollState()
    val nestedScrollInterop = rememberNestedScrollInteropConnection()
    val haptic = rememberHaptic()

    var resumeTick by remember { mutableIntStateOf(0) }
    var wallpaperTick by remember { mutableIntStateOf(0) }
    var wallpaperDrawable by remember { mutableStateOf<Drawable?>(null) }
    var snapshot by remember { mutableStateOf<AboutDeviceSnapshot?>(null) }
    var showFullKernel by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    // Listen to lifecycle resume and wallpaper changes
    DisposableEffect(context, lifecycleOwner) {
        val wallpaperReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                wallpaperTick += 1
            }
        }
        runCatching {
            context.registerReceiver(
                wallpaperReceiver,
                IntentFilter(Intent.ACTION_WALLPAPER_CHANGED),
                Context.RECEIVER_NOT_EXPORTED,
            )
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            runCatching { context.unregisterReceiver(wallpaperReceiver) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    // Load device snapshot off the main thread
    LaunchedEffect(context, refreshTick, resumeTick) {
        snapshot = withContext(Dispatchers.IO) { readAboutSnapshot(context) }
    }

    // Load wallpaper backdrop asynchronously (supports static, emoji, and live wallpapers)
    LaunchedEffect(context, wallpaperTick, resumeTick) {
        val source = withContext(Dispatchers.IO) {
            runCatching { AboutHeaderWallpaper.load(context) }
                .getOrElse { AboutHeaderWallpaper.Source(false, null) }
        }
        wallpaperDrawable = source.drawable
        if (source.captureLiveFrame) {
            val activity = AboutHeaderWallpaper.findActivity(context)
            if (activity != null) {
                val layer = AboutHeaderWallpaper.Layer(activity.window)
                try {
                    repeat(15) {
                        delay(150L)
                        val bitmap: Bitmap? = withContext(Dispatchers.IO) {
                            AboutHeaderWallpaper.captureFrame()
                        }
                        if (bitmap != null) {
                            wallpaperDrawable = BitmapDrawable(context.resources, bitmap)
                            return@LaunchedEffect
                        }
                    }
                } finally {
                    layer.close()
                }
            }
        }
    }

    val data = snapshot ?: remember(context) { readFastPlaceholder(context) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollInterop)
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Hero Branding Card with Frosted Wallpaper & Telemetry Strip
            AboutHeroCard(
                data = data,
                wallpaperDrawable = wallpaperDrawable,
                onOpenChangelog = {
                    data.changelogComponent?.let { component ->
                        haptic(Haptic.CLICK)
                        openChangelog(context, component)
                    }
                },
                onOpenAndroidVersion = {
                    haptic(Haptic.CLICK)
                    launchSubSetting(
                        context,
                        FirmwareVersionSettings::class.java.name,
                        R.string.firmware_version,
                    )
                },
            )

            // 2. Device Identity & Live Storage Bento Card
            DeviceIdentityStorageCard(
                data = data,
                onRenameClick = {
                    if (data.canEditDeviceName) {
                        haptic(Haptic.CLICK)
                        showRenameDialog = true
                    }
                },
                onStorageClick = {
                    haptic(Haptic.CLICK)
                    launchSubSetting(
                        context,
                        StorageDashboardFragment::class.java.name,
                        R.string.storage_settings,
                    )
                },
            )

            // 3. Hardware Spec 2x2 Bento Grid
            Text(
                text = stringResource(R.string.about_bento_section_hardware),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HardwareSpecTile(
                        title = stringResource(R.string.about_bento_spec_processor),
                        value = data.socLabel,
                        subtitle = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
                        badge = "SoC",
                        icon = Icons.Rounded.Memory,
                        accentPrimary = true,
                        onClick = {
                            haptic(Haptic.CLICK)
                            launchSubSetting(
                                context,
                                HardwareInfoFragment::class.java.name,
                                R.string.model_info,
                            )
                        },
                    )
                    HardwareSpecTile(
                        title = stringResource(R.string.about_bento_spec_memory),
                        value = stringResource(R.string.about_bento_ram_value, data.ramGb),
                        subtitle = stringResource(R.string.about_bento_rom_value, data.romGb),
                        badge = "${data.romGb}GB",
                        icon = Icons.Rounded.Dns,
                        accentPrimary = false,
                        onClick = {
                            haptic(Haptic.CLICK)
                            launchSubSetting(
                                context,
                                StorageDashboardFragment::class.java.name,
                                R.string.storage_settings,
                            )
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val tempText = data.batteryTempC?.let {
                        String.format("%.1f °C", it)
                    } ?: stringResource(R.string.about_bento_spec_battery)
                    HardwareSpecTile(
                        title = stringResource(R.string.about_bento_spec_battery),
                        value = stringResource(
                            R.string.about_bento_battery_value,
                            data.batteryCapacityMah,
                        ),
                        subtitle = tempText,
                        badge = if (data.batteryLevelPct >= 0) "${data.batteryLevelPct}%" else null,
                        icon = Icons.Rounded.BatteryChargingFull,
                        accentPrimary = false,
                        onClick = if (data.batteryInfoSupported) {
                            {
                                haptic(Haptic.CLICK)
                                launchSubSetting(
                                    context,
                                    BatteryInfoFragment::class.java.name,
                                    R.string.battery_info,
                                )
                            }
                        } else null,
                    )
                    HardwareSpecTile(
                        title = stringResource(R.string.about_bento_spec_display),
                        value = data.screenRes,
                        subtitle = stringResource(R.string.about_bento_spec_display),
                        badge = if (data.refreshRateHz > 0) {
                            stringResource(R.string.about_bento_refresh_rate, data.refreshRateHz)
                        } else null,
                        icon = Icons.Rounded.Smartphone,
                        accentPrimary = true,
                        onClick = null,
                    )
                }
            }

            // 4. Software & Security Card
            SettingsCard(
                title = stringResource(R.string.about_bento_section_software),
                icon = Icons.Rounded.SystemUpdate,
            ) {
                NavRow(
                    title = stringResource(R.string.firmware_version),
                    summary = data.androidVersion,
                    icon = Icons.Rounded.Android,
                    badgeText = data.derpVersion.takeIf { it.isNotBlank() }?.take(14),
                    onClick = {
                        launchSubSetting(
                            context,
                            FirmwareVersionSettings::class.java.name,
                            R.string.firmware_version,
                        )
                    },
                )

                if (data.securityPatch.isNotBlank()) {
                    NavRow(
                        title = stringResource(R.string.security_patch),
                        summary = data.securityPatch,
                        icon = Icons.Rounded.Security,
                        onClick = { actions.onSecurityPatchClick() },
                    )
                }

                InteractiveInfoRow(
                    title = stringResource(R.string.kernel_version),
                    summary = if (showFullKernel) data.kernelFull else data.kernelShort,
                    icon = Icons.Rounded.Terminal,
                    onClick = {
                        haptic(Haptic.CLICK)
                        showFullKernel = !showFullKernel
                    },
                    onLongClick = {
                        haptic(Haptic.CLICK)
                        copyToClipboard(
                            context,
                            context.getString(R.string.kernel_version),
                            data.kernelFull,
                        )
                    },
                )

                InteractiveInfoRow(
                    title = stringResource(R.string.build_number),
                    summary = data.buildNumber,
                    icon = Icons.Rounded.Code,
                    badgeText = if (data.devOptionsEnabled) {
                        stringResource(R.string.about_bento_dev_enabled_badge)
                    } else null,
                    onClick = {
                        haptic(Haptic.TICK)
                        actions.onBuildNumberClick()
                        resumeTick += 1
                    },
                    onLongClick = {
                        haptic(Haptic.CLICK)
                        copyToClipboard(
                            context,
                            context.getString(R.string.build_number),
                            data.buildNumber,
                        )
                    },
                )
            }

            // 5. Details & Quick Tools Card
            SettingsCard(
                title = stringResource(R.string.about_bento_section_details),
                icon = Icons.Rounded.Info,
            ) {
                NavRow(
                    title = stringResource(R.string.more_device_info),
                    summary = stringResource(R.string.about_bento_more_info_summary),
                    icon = Icons.Rounded.Info,
                    onClick = {
                        launchSubSetting(
                            context,
                            MyDeviceInfoFragment::class.java.name,
                            R.string.more_device_info,
                        )
                    },
                )
                NavRow(
                    title = stringResource(R.string.model_info),
                    summary = "${Build.MODEL} · ${stringResource(R.string.about_bento_hardware_summary)}",
                    icon = Icons.Rounded.PhoneAndroid,
                    onClick = {
                        launchSubSetting(
                            context,
                            HardwareInfoFragment::class.java.name,
                            R.string.model_info,
                        )
                    },
                )
                InteractiveInfoRow(
                    title = stringResource(R.string.about_bento_copy_summary_title),
                    summary = stringResource(R.string.about_bento_copy_summary_subtitle),
                    icon = Icons.Rounded.ContentCopy,
                    showChevron = false,
                    onClick = {
                        haptic(Haptic.CLICK)
                        val summaryText = buildString {
                            appendLine("Device: ${data.deviceName} (${Build.MODEL} / ${Build.DEVICE})")
                            appendLine("Android: ${data.androidVersion}")
                            if (data.derpVersion.isNotBlank()) {
                                appendLine("DerpFest: ${data.derpVersion}")
                            }
                            if (data.securityPatch.isNotBlank()) {
                                appendLine("Security Patch: ${data.securityPatch}")
                            }
                            appendLine("Build: ${data.buildNumber}")
                            appendLine("Kernel: ${data.kernelShort}")
                            appendLine("Hardware: ${data.socLabel} · ${data.ramGb}GB RAM · ${data.romGb}GB ROM")
                        }.trim()
                        copyToClipboard(
                            context,
                            context.getString(R.string.about_settings),
                            summaryText,
                        )
                    },
                )
            }
        }
    }

    if (showRenameDialog) {
        RenameDeviceDialog(
            currentName = data.deviceName,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                if (newName != data.deviceName) {
                    actions.onRequestRenameDevice(newName)
                }
            },
        )
    }
}

@Composable
private fun AboutHeroCard(
    data: AboutDeviceSnapshot,
    wallpaperDrawable: Drawable?,
    onOpenChangelog: () -> Unit,
    onOpenAndroidVersion: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    val hasWallpaper = wallpaperDrawable != null
    val fgColor = if (hasWallpaper) Color.White else colors.onPrimaryContainer
    val subFgColor = if (hasWallpaper) Color.White.copy(alpha = 0.82f) else colors.onPrimaryContainer.copy(alpha = 0.8f)
    val glassBg = if (hasWallpaper) Color.White.copy(alpha = 0.16f) else colors.onPrimaryContainer.copy(alpha = 0.12f)
    val glassStrongBg = if (hasWallpaper) Color.White.copy(alpha = 0.24f) else colors.primary.copy(alpha = 0.22f)
    val rimColor = if (hasWallpaper) Color.White.copy(alpha = 0.18f) else colors.outlineVariant.copy(alpha = 0.35f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(
                    listOf(
                        colors.primaryContainer,
                        colors.secondaryContainer,
                        colors.tertiaryContainer,
                    ),
                ),
            )
            .border(1.dp, rimColor, MaterialTheme.shapes.extraLarge),
    ) {
        if (wallpaperDrawable != null) {
            val painter = remember(wallpaperDrawable) { DrawablePainter(wallpaperDrawable) }
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(20.dp),
            )
            // Contrast-safe tonal scrim over blurred wallpaper
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.38f),
                                Color.Black.copy(alpha = 0.62f),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Crisp vector DerpFest branding logo
            Image(
                painter = painterResource(R.drawable.derp_branding_image),
                contentDescription = stringResource(R.string.about_settings),
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(fgColor),
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(46.dp)
                    .squishable(enabled = true, scaleDown = 0.96f),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Maintainer + Official + What's new glass pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroGlassPill(
                    label = data.maintainerLabel,
                    icon = if (data.isOfficial) Icons.Rounded.Verified else Icons.Rounded.Build,
                    containerColor = glassBg,
                    contentColor = fgColor,
                    onClick = null,
                )

                if (data.changelogComponent != null) {
                    HeroGlassPill(
                        label = stringResource(R.string.derpfest_whats_new),
                        icon = Icons.Rounded.NewReleases,
                        trailingArrow = true,
                        containerColor = glassStrongBg,
                        contentColor = fgColor,
                        onClick = onOpenChangelog,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 3-column Glass Telemetry Strip (ZeroEngine Hero metric strip)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroMetricTile(
                    label = stringResource(R.string.about_bento_metric_android),
                    value = Build.VERSION.RELEASE_OR_PREVIEW_DISPLAY,
                    containerColor = glassBg,
                    valueColor = fgColor,
                    labelColor = subFgColor,
                    onClick = onOpenAndroidVersion,
                )
                HeroMetricTile(
                    label = stringResource(R.string.about_bento_metric_codename),
                    value = Build.DEVICE,
                    containerColor = glassBg,
                    valueColor = fgColor,
                    labelColor = subFgColor,
                    onClick = { haptic(Haptic.TICK) },
                )
                HeroMetricTile(
                    label = stringResource(R.string.about_bento_metric_build_type),
                    value = if (data.isOfficial) {
                        stringResource(R.string.about_bento_official_badge)
                    } else {
                        data.releaseType
                    },
                    containerColor = glassBg,
                    valueColor = fgColor,
                    labelColor = subFgColor,
                    onClick = if (data.changelogComponent != null) onOpenChangelog else null,
                )
            }
        }
    }
}

@Composable
private fun HeroGlassPill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    trailingArrow: Boolean = false,
    onClick: (() -> Unit)?,
) {
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier.squishable(enabled = onClick != null, scaleDown = 0.94f),
    ) {
        Row(
            modifier = Modifier.padding(
                start = 12.dp,
                end = if (trailingArrow) 8.dp else 12.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingArrow) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.HeroMetricTile(
    label: String,
    value: String,
    containerColor: Color,
    valueColor: Color,
    labelColor: Color,
    onClick: (() -> Unit)?,
) {
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier = Modifier
            .weight(1f)
            .squishable(enabled = onClick != null, scaleDown = 0.95f),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeviceIdentityStorageCard(
    data: AboutDeviceSnapshot,
    onRenameClick: () -> Unit,
    onStorageClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val animatedStorage by animateFloatAsState(
        targetValue = data.storageUsedFraction.coerceIn(0.04f, 1f),
        animationSpec = tween(durationMillis = 650),
        label = "storage_bar",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceBright,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Editable Device Name Row
            Surface(
                onClick = onRenameClick,
                enabled = data.canEditDeviceName,
                shape = MaterialTheme.shapes.large,
                color = colors.surfaceContainerHigh.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .squishable(enabled = data.canEditDeviceName, scaleDown = 0.97f),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colors.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = data.deviceName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (data.canEditDeviceName) {
                                "${Build.MODEL} · ${stringResource(R.string.about_bento_tap_to_rename)}"
                            } else {
                                Build.MODEL
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (data.canEditDeviceName) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = colors.secondaryContainer,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(
                                        R.string.my_device_info_device_name_preference_title,
                                    ),
                                    tint = colors.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Live Storage Usage Bar
            Surface(
                onClick = onStorageClick,
                shape = MaterialTheme.shapes.large,
                color = colors.surfaceContainerHigh.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .squishable(enabled = true, scaleDown = 0.97f),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.about_bento_storage_used,
                                data.usedStorageFormatted,
                                data.romGb,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer,
                        ) {
                            Text(
                                text = "${(data.storageUsedFraction * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHighest),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedStorage)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.primary, colors.tertiary),
                                    ),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.HardwareSpecTile(
    title: String,
    value: String,
    subtitle: String,
    badge: String?,
    icon: ImageVector,
    accentPrimary: Boolean,
    onClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val iconBg = if (accentPrimary) colors.primaryContainer else colors.secondaryContainer
    val iconFg = if (accentPrimary) colors.onPrimaryContainer else colors.onSecondaryContainer

    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier = Modifier
            .weight(1f)
            .height(124.dp)
            .squishable(enabled = onClick != null, scaleDown = 0.94f),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceBright,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = iconBg,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconFg,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                badge?.let {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh,
                    ) {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InteractiveInfoRow(
    title: String,
    summary: String,
    icon: ImageVector,
    badgeText: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .squishable(enabled = true, scaleDown = 0.97f),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerHigh.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = colors.secondaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    badgeText?.let {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer,
                        ) {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (showChevron) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun RenameDeviceDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val validator = remember { WifiDeviceNameTextValidator() }
    var text by remember(currentName) { mutableStateOf(currentName) }
    val trimmed = text.trim()
    val valid = trimmed.isNotEmpty() && validator.isTextValid(trimmed)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.my_device_info_device_name_preference_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = !valid,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!valid) {
                    Text(
                        text = stringResource(R.string.about_bento_rename_error),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onConfirm(trimmed) },
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

private class DrawablePainter(private val drawable: Drawable) : Painter() {
    override val intrinsicSize: Size
        get() = if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        } else {
            Size.Unspecified
        }

    override fun DrawScope.onDraw() {
        drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawable.draw(drawContext.canvas.nativeCanvas)
    }
}

private fun readFastPlaceholder(context: Context): AboutDeviceSnapshot {
    val deviceName = Settings.Global.getString(
        context.contentResolver,
        Settings.Global.DEVICE_NAME,
    ) ?: Build.MODEL
    val releaseType = SystemProperties.get(PROP_DERPFEST_RELEASE_TYPE, "").ifBlank { "Custom" }
    val maintainerRaw = context.getString(R.string.derpfest_maintainer)
    val maintainer = maintainerRaw.ifBlank {
        context.getString(R.string.derpfest_maintainer_unofficial)
    }
    return AboutDeviceSnapshot(
        deviceName = deviceName,
        maintainerLabel = String.format(context.getString(R.string.derpfest_summary), maintainer),
        isOfficial = releaseType.equals("Official", ignoreCase = true) && maintainerRaw.isNotBlank(),
        releaseType = releaseType,
        derpVersion = SystemProperties.get(PROP_DERPFEST_VERSION, ""),
        androidVersion = context.getString(R.string.about_device_firmware_version),
        securityPatch = DeviceInfoUtils.getSecurityPatch().orEmpty(),
        buildNumber = BidiFormatter.getInstance().unicodeWrap(Build.ID),
        kernelShort = DeviceInfoUtils.getFormattedKernelVersion(context),
        kernelFull = DeviceInfoUtils.getFormattedKernelVersion(context),
        socLabel = readSocLabel(),
        ramGb = SpecUtils.getTotalRAM(),
        romGb = SpecUtils.getTotalInternalMemorySize(),
        usedStorageFormatted = "--",
        storageUsedFraction = 0.35f,
        batteryCapacityMah = SpecUtils.getBatteryCapacity(context),
        batteryLevelPct = -1,
        batteryTempC = null,
        screenRes = SpecUtils.getScreenRes(context),
        refreshRateHz = readRefreshRateHz(context),
        devOptionsEnabled = DevelopmentSettingsEnabler.isDevelopmentSettingsEnabled(context),
        batteryInfoSupported = runCatching {
            FeatureFactory.featureFactory.batterySettingsFeatureProvider.isBatteryInfoEnabled(context)
        }.getOrDefault(false),
        canEditDeviceName = runCatching {
            context.resources.getBoolean(R.bool.config_show_device_name)
        }.getOrDefault(true),
        changelogComponent = findChangelogActivity(context),
    )
}

private fun readAboutSnapshot(context: Context): AboutDeviceSnapshot {
    val base = readFastPlaceholder(context)
    val (usedText, usedFraction) = readStorageUsage(context)
    val (battPct, battTemp) = readBatteryLive(context)
    val fullKernel = readFullKernelVersion(base.kernelShort)
    return base.copy(
        kernelFull = fullKernel,
        usedStorageFormatted = usedText,
        storageUsedFraction = usedFraction,
        batteryLevelPct = battPct,
        batteryTempC = battTemp,
    )
}

private fun readSocLabel(): String {
    val model = Build.SOC_MODEL
    if (model != Build.UNKNOWN && model.isNotBlank()) {
        val mfg = Build.SOC_MANUFACTURER
        return if (mfg != Build.UNKNOWN && mfg.isNotBlank() && !model.contains(mfg, ignoreCase = true)) {
            "$mfg $model"
        } else {
            model
        }
    }
    return Build.HARDWARE
}

private fun readStorageUsage(context: Context): Pair<String, Float> =
    runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes.coerceAtLeast(1L)
        val avail = stat.availableBytes.coerceIn(0L, total)
        val used = total - avail
        val formatted = Formatter.formatShortFileSize(context, used)
        val fraction = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        formatted to fraction
    }.getOrDefault("--" to 0f)

private fun readBatteryLive(context: Context): Pair<Int, Float?> =
    runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else -1
        val tenthsC = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tenthsC > -500 && tenthsC < 1500) tenthsC / 10f else null
        pct to tempC
    }.getOrDefault(-1 to null)

private fun readRefreshRateHz(context: Context): Int =
    runCatching {
        val wm = context.getSystemService(WindowManager::class.java)
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.mode?.refreshRate?.roundToInt() ?: 0
    }.getOrDefault(0)

private fun readFullKernelVersion(fallback: String): String =
    runCatching {
        BufferedReader(FileReader("/proc/version"), 256).use { it.readLine() }
            ?.takeIf { it.isNotBlank() } ?: fallback
    }.getOrDefault(fallback)

private fun findChangelogActivity(context: Context): ComponentName? {
    val pm = context.packageManager
    for (pkg in CHANGELOG_PACKAGES) {
        val component = ComponentName(pkg, CHANGELOG_ACTIVITY)
        try {
            pm.getActivityInfo(component, 0)
            return component
        } catch (_: PackageManager.NameNotFoundException) {
            // Try next package
        }
    }
    return null
}

private fun openChangelog(context: Context, component: ComponentName) {
    val intent = Intent().setComponent(component)
    val activity: Activity? = AboutHeaderWallpaper.findActivity(context)
    if (activity != null) {
        activity.startActivity(intent)
    } else {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

private fun launchSubSetting(context: Context, destination: String, titleRes: Int) {
    SubSettingLauncher(context)
        .setDestination(destination)
        .setTitleRes(titleRes)
        .setSourceMetricsCategory(MetricsEvent.DEVICEINFO)
        .launch()
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
}
