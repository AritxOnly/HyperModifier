package com.aritxonly.myhypermodifier

import android.content.Context
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aritxonly.deadliner.ui.material.glass.DeadlinerGlassRecipes
import com.aritxonly.deadliner.ui.material.glass.LocalImmersiveTopBarEnabled
import com.aritxonly.deadliner.ui.material.glass.LocalTopBarButtonMaterialProgress
import com.aritxonly.deadliner.ui.material.glass.SoftGlassIconButton
import com.aritxonly.deadliner.ui.material.glass.SoftGlassSurface
import com.aritxonly.deadliner.ui.navigation.MiuixFloatingTabBar
import com.aritxonly.deadliner.ui.navigation.MiuixFloatingTabItem
import com.aritxonly.deadliner.ui.navigation.MiuixFloatingTabLayout
import com.aritxonly.deadliner.ui.navigation.floatingNavigationShadow
import com.aritxonly.deadliner.ui.theme.LocalAdvancedMaterialBackdrop
import com.aritxonly.deadliner.ui.theme.LocalAdvancedMaterialSpec
import com.kyant.shapes.Capsule
import java.util.concurrent.TimeUnit
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.core.graphics.ColorUtils
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference

@Composable internal fun MediaSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, onOpenConstraintEditor: (String) -> Unit, onScroll: (Float) -> Unit) = SettingsScrollPage(padding, onScroll) {
    SettingsSection(topLabel = "修改开关") {
        SettingsSwitchItem(
            "停用媒体与超级岛修改",
            "保留系统效果，重启系统界面生效；白名单需同时重启小米服务框架",
            settings.disableMediaIslandHooks,
            { update(settings.copy(disableMediaIslandHooks = it)) },
        )
    }
    if (settings.disableMediaIslandHooks) return@SettingsScrollPage
    val context = LocalContext.current
    listOf(false, true).forEach { island ->
        val selectedPreset = MediaLayoutPresets.selected(settings, island)
        SettingsSection(topLabel = if (island) "超级岛布局预设" else "媒体通知布局预设") {
            Text(
                if (island) "独立控制超级岛媒体，标准布局保留五个动作槽。"
                else "用于锁屏和通知中心；大封面使用三键布局，息屏时恢复系统紧凑排版。",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            MediaLayoutPresets.all.forEach { preset ->
                NavigationSettingItem(
                    title = MediaLayoutPresets.label(preset),
                    summary = "${settingNumber(MediaLayoutPresets.height(settings, preset, island))} dp · 点击编辑布局",
                    onClick = { onOpenConstraintEditor(preset) },
                    leadingContent = {
                        DeadlinerCheckbox(
                            checked = selectedPreset == preset,
                            onCheckedChange = { update(MediaLayoutPresets.select(settings, preset, context, island)) },
                        )
                    },
                )
            }
            SettingsSliderItemWithLabel(
                "${MediaLayoutPresets.label(selectedPreset)}高度",
                MediaLayoutPresets.height(settings, selectedPreset, island),
                80f..240f,
                { update(MediaLayoutPresets.withHeight(
                    MediaLayoutPresets.select(settings, selectedPreset, context, island), selectedPreset, it, island)) },
                steps = 159,
            )
        }
    }
    SettingsSection(topLabel = "锁屏媒体") {
        SettingsSwitchItem("媒体通知底部浮光", "复用超级岛原生光效；播放且可见时运行，息屏时停止",
            settings.mediaNotificationGlowEnabled, { update(settings.copy(mediaNotificationGlowEnabled = it)) })
        SettingsSliderItemWithLabel("息屏收起高度", settings.collapsedHeight, 80f..160f, { update(settings.copy(collapsedHeight = it)) }, steps = 19, enabled = settings.mediaEnabled)
        SettingsSliderItemWithLabel("息屏常显高度", settings.fullAodHeight, 56f..120f, { update(settings.copy(fullAodHeight = it)) }, steps = 15, enabled = settings.mediaEnabled)
        SettingsSwitchItem("息屏时隐藏操作按钮", "", settings.hideAodActions, { update(settings.copy(hideAodActions = it)) })
        SettingsSwitchItem("息屏时隐藏设备切换", "", settings.hideAodSeamless, { update(settings.copy(hideAodSeamless = it)) })
    }
    SettingsSection(topLabel = "超级岛背景") {
        SettingsSwitchItem(
            "自定义展开背景",
            "包含下拉小窗",
            settings.dynamicIslandOpacityEnabled,
            { update(settings.copy(dynamicIslandOpacityEnabled = it)) },
            enabled = !settings.disableShadeGlassHooks,
        )
        SettingsSliderItemWithLabel(
            label = "展开背景不透明度",
            value = settings.dynamicIslandExpandedOpacity,
            valueRange = 0f..100f,
            onValueChange = { update(settings.copy(dynamicIslandExpandedOpacity = it)) },
            steps = 99,
            enabled = settings.dynamicIslandOpacityEnabled && !settings.disableShadeGlassHooks,
            valueText = { "${it.toInt()}%" },
        )
        SettingsSwitchItem(
            "自定义通知背景",
            "通知中心、锁屏与息屏生效",
            settings.dynamicIslandNotificationOpacityEnabled,
            { update(settings.copy(dynamicIslandNotificationOpacityEnabled = it)) },
            enabled = !settings.disableShadeGlassHooks,
        )
        SettingsSliderItemWithLabel(
            label = "通知背景不透明度",
            value = settings.dynamicIslandNotificationOpacity,
            valueRange = 0f..100f,
            onValueChange = { update(settings.copy(dynamicIslandNotificationOpacity = it)) },
            steps = 99,
            enabled = settings.dynamicIslandNotificationOpacityEnabled && !settings.disableShadeGlassHooks,
            valueText = { "${it.toInt()}%" },
        )
        if (settings.disableShadeGlassHooks) Text(
            "玻璃材质修改已停用，可在通知/控制中心开启。",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
    SettingsSection(topLabel = "超级岛媒体") {
        SettingsSwitchItem(
            "进度条光效",
            "普通媒体组件也使用超级岛的进度条样式",
            settings.islandProgressBar,
            { update(settings.copy(islandProgressBar = it)) },
            enabled = settings.islandEnabled,
        )
    }
    SettingsSection(topLabel = "超级岛") {
        SettingsSwitchItem(
            "关闭超级岛白名单",
            "需系统界面与小米服务框架作用域，首次启用后重启手机",
            settings.superIslandWhitelistDisabled,
            { update(settings.copy(superIslandWhitelistDisabled = it)) },
        )
        SettingsSwitchItem(
            "隐藏下拉横条",
            "",
            settings.superIslandHidePullBar,
            { update(settings.copy(superIslandHidePullBar = it)) },
        )
        SettingsSwitchItem(
            "自定义内容底边距",
            "",
            settings.superIslandContentBottomMarginEnabled,
            { update(settings.copy(superIslandContentBottomMarginEnabled = it)) },
        )
        SettingsSliderItemWithLabel(
            "内容底边距",
            settings.superIslandContentBottomMarginDp,
            0f..48f,
            { update(settings.copy(superIslandContentBottomMarginDp = it)) },
            steps = 47,
            valueText = { "${settingNumber(it)} dp" },
            enabled = settings.superIslandContentBottomMarginEnabled,
        )
    }
}

@Composable internal fun DesktopSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, onOpenWidgetGlassApps: () -> Unit, onScroll: (Float) -> Unit) = SettingsScrollPage(padding, onScroll) {
    SettingsSection {
        WindowDropdownPreference(
            title = "桌面状态栏图标颜色",
            summary = "需系统界面作用域",
            items = listOf("跟随系统", "浅色图标", "深色图标"),
            selectedIndex = DesktopStatusBarPolicy.normalize(settings.desktopStatusBarIconMode),
            onSelectedIndexChange = { update(settings.copy(desktopStatusBarIconMode = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 36,
        )
        SettingsSwitchItem(
            "4×7 布局保留桌面搜索",
            "需桌面与系统界面作用域；重启两者后开启桌面搜索",
            settings.desktopSearch4x7Enabled,
            { update(settings.copy(desktopSearch4x7Enabled = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 36,
        )
        SettingsSwitchItem(
            "24 小时制隐藏小时前导零",
            "09:03 → 9:03；需系统桌面与系统界面作用域",
            settings.hideDesktopClockLeadingZero,
            { update(settings.copy(hideDesktopClockLeadingZero = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 36,
        )
        WindowDropdownPreference(
            title = "桌面时钟材质（实验）",
            summary = if (settings.desktopClockMaterial == 2) "尚未接通，保留系统效果"
                else "仅经典时钟；无背景纹理时保留原样",
            items = listOf("默认", "模糊", "柔光玻璃"),
            selectedIndex = settings.desktopClockMaterial.let { if (it in 0..2) it else 0 },
            onSelectedIndexChange = { update(settings.copy(desktopClockMaterial = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 36,
        )
        if (settings.desktopClockMaterial == 1) {
            SettingsSliderItemWithLabel(
                label = "模糊半径",
                value = settings.desktopClockBlurRadius.toFloat(),
                valueRange = 2f..40f,
                onValueChange = { update(settings.copy(desktopClockBlurRadius = kotlin.math.round(it).toInt().coerceIn(2, 40))) },
                steps = 37,
                valueText = { "${kotlin.math.round(it).toInt()} px" },
                enabled = android.os.Build.VERSION.SDK_INT >= 36,
            )
            SettingsSliderItemWithLabel(
                label = "文字显色强度",
                value = settings.desktopClockTintStrength.toFloat(),
                valueRange = 0f..80f,
                onValueChange = { update(settings.copy(desktopClockTintStrength = kotlin.math.round(it).toInt().coerceIn(0, 80))) },
                steps = 79,
                valueText = { "${kotlin.math.round(it).toInt()}%" },
                enabled = android.os.Build.VERSION.SDK_INT >= 36,
            )
        }
    }
    SettingsSection(topLabel = "安卓小组件") {
        DesktopWidgetCompatibilitySetting(settings.androidWidgetStackEnabled || settings.androidWidgetGlassEnabled)
        SettingsSwitchItem(
            "允许安卓小组件堆叠",
            "需桌面与智能助理作用域；重启生效，关闭前移出堆叠",
            settings.androidWidgetStackEnabled,
            { update(settings.copy(androidWidgetStackEnabled = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 36,
        )
        SettingsSwitchItem(
            "玻璃背景",
            "需系统桌面及小组件应用作用域",
            settings.androidWidgetGlassEnabled,
            { update(settings.copy(androidWidgetGlassEnabled = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 36,
        )
        NavigationSettingItem(
            title = "小组件材质",
            summary = "按应用或桌面实例设置",
            onClick = onOpenWidgetGlassApps,
        )
    }
}

@Composable internal fun LockscreenSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, onOpenHyperMusicCover: () -> Unit, onScroll: (Float) -> Unit) = SettingsScrollPage(padding, onScroll) {
    SettingsSection(topLabel = "锁屏时钟") {
        SettingsSwitchItem(
            "24 小时制隐藏小时前导零",
            "适用于 AllInOne 时钟，09:03 显示为 9:03；分钟仍保留两位",
            settings.hideLockscreenClockLeadingZero,
            { update(settings.copy(hideLockscreenClockLeadingZero = it)) },
        )
        SettingsSwitchItem(
            "24 小时制显示时钟冒号",
            "",
            settings.forceLockscreenClockColon,
            { update(settings.copy(forceLockscreenClockColon = it)) },
        )
        SettingsSwitchItem(
            "时钟渐进避让通知",
            "适用于 AllInOne 时钟，保留音乐封面模式",
            settings.progressiveLockscreenClockAvoidance,
            { update(settings.copy(progressiveLockscreenClockAvoidance = it)) },
            enabled = android.os.Build.VERSION.SDK_INT >= 34,
        )
    }
    SettingsSection {
        NavigationSettingItem("HyperMusicCover 扩展", "", onClick = onOpenHyperMusicCover)
    }
    SettingsSection(topLabel = "息屏时钟") {
        SettingsSwitchItem(
            "自定义息屏时钟字重",
            "",
            settings.aodClockWeightEnabled,
            { update(settings.copy(aodClockWeightEnabled = it)) },
        )
        SettingsSliderItemWithLabel(
            label = "息屏时钟字重",
            value = settings.aodClockWeight,
            valueRange = 100f..700f,
            onValueChange = { update(settings.copy(aodClockWeight = it)) },
            steps = 23,
            valueText = { it.toInt().toString() },
            enabled = settings.aodClockWeightEnabled,
        )
    }
    SettingsSection(topLabel = "锁屏快捷方式") {
        SettingsSwitchItem(
            "锁屏快捷方式柔光玻璃",
            "54dp 外框保留原始图标大小，其他尺寸等比缩放",
            settings.lockscreenShortcutSoftGlassEnabled,
            { update(settings.copy(lockscreenShortcutSoftGlassEnabled = it)) },
        )
        SettingsSliderItemWithLabel("玻璃直径", settings.lockscreenShortcutGlassSize, 32f..96f, { update(settings.copy(lockscreenShortcutGlassSize = it)) }, steps = 63, enabled = settings.lockscreenShortcutSoftGlassEnabled)
    }
    SettingsSection(topLabel = "锁屏通知") {
        SettingsSwitchItem("自定义通知底部距离", "调整通知堆叠与滚动边界，受系统容器可用范围限制", settings.lockscreenNotificationBottomEnabled, { update(settings.copy(lockscreenNotificationBottomEnabled = it)) })
        WindowDropdownPreference(
            title = "底部距离基准",
            summary = if (settings.lockscreenNotificationBottomAnchor == LockscreenBottomPolicy.SHORTCUTS && !settings.lockscreenShortcutSoftGlassEnabled) "快捷方式玻璃未开启，当前保留系统边界" else "",
            items = listOf("屏幕底边", "快捷方式玻璃上沿"),
            selectedIndex = LockscreenBottomPolicy.anchor(settings.lockscreenNotificationBottomAnchor),
            onSelectedIndexChange = { update(settings.copy(lockscreenNotificationBottomAnchor = it)) },
            enabled = settings.lockscreenNotificationBottomEnabled,
        )
        SettingsSliderItemWithLabel("底部间距", settings.lockscreenNotificationBottomGap, 0f..480f, { update(settings.copy(lockscreenNotificationBottomGap = it)) }, steps = 95, enabled = settings.lockscreenNotificationBottomEnabled)

        NotificationWidthSettings(
            enabled = settings.lockscreenNotificationMaxWidthEnabled,
            mode = settings.lockscreenNotificationWidthMode,
            width = settings.lockscreenNotificationMaxWidth,
            margin = settings.lockscreenNotificationSideMargin,
            onEnabled = { update(settings.copy(lockscreenNotificationMaxWidthEnabled = it)) },
            onMode = { update(settings.copy(lockscreenNotificationWidthMode = it)) },
            onWidth = { update(settings.copy(lockscreenNotificationMaxWidth = it)) },
            onMargin = { update(settings.copy(lockscreenNotificationSideMargin = it)) },
        )
        SettingsSwitchItem(
            "锁屏通知下沉",
            "移至指纹图标下方",
            settings.sinkLockscreenNotificationsForFingerprint,
            { update(settings.copy(sinkLockscreenNotificationsForFingerprint = it)) },
        )
    }
    SettingsSection(topLabel = "锁屏指纹") {
        SettingsSwitchItem(
            "隐藏锁屏指纹图标",
            "保留指纹解锁，不影响支付与应用锁",
            settings.hideLockscreenFingerprintIcon,
            { update(settings.copy(hideLockscreenFingerprintIcon = it)) },
        )
        SettingsSwitchItem(
            "息屏时显示指纹图标",
            "",
            settings.showLockscreenFingerprintIconOnAod,
            { update(settings.copy(showLockscreenFingerprintIconOnAod = it)) },
            enabled = settings.hideLockscreenFingerprintIcon,
        )
    }
    SettingsSection(topLabel = "密码输入界面") {
        SettingsSwitchItem(
            "密码页下沉与指纹切换",
            "密码页与指纹页可通过底部按钮或滑动切换",
            settings.lowerLockscreenPasswordPage,
            { update(settings.copy(lowerLockscreenPasswordPage = it)) },
        )
        SettingsSwitchItem(
            "数字按钮柔光玻璃",
            "",
            settings.lockscreenPinKeySoftGlassEnabled,
            { update(settings.copy(lockscreenPinKeySoftGlassEnabled = it)) },
        )
        SettingsSliderItemWithLabel(
            label = "按钮额外半径",
            value = settings.lockscreenPinKeyGlassExtraRadius,
            valueRange = 0f..16f,
            onValueChange = {
                update(settings.copy(lockscreenPinKeyGlassExtraRadius = it))
            },
            steps = 15,
            valueText = { "${it.toInt()} dp" },
            enabled = settings.lockscreenPinKeySoftGlassEnabled,
        )
        SettingsSliderItemWithLabel(
            label = "按钮上下间距",
            value = settings.lockscreenPinKeyGlassVerticalGap,
            valueRange = 0f..32f,
            onValueChange = {
                update(settings.copy(lockscreenPinKeyGlassVerticalGap = it))
            },
            steps = 31,
            valueText = { "${it.toInt()} dp" },
            enabled = settings.lockscreenPinKeySoftGlassEnabled,
        )
    }
}

@Composable internal fun StatusBarSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, onScroll: (Float) -> Unit) = SettingsScrollPage(padding, onScroll) {
    SettingsSection(topLabel = "系统栏兼容处理") {
        SettingsSwitchItem(
            "移除系统栏半透明遮罩",
            "允许旧版应用的状态栏和导航栏完全透明。需系统框架作用域，首次安装后重启手机。",
            settings.systemBarCompatibilityScrimDisabled,
            { update(settings.copy(systemBarCompatibilityScrimDisabled = it)) },
            enabled = settings.moduleHooksEnabled,
        )
        SettingsSwitchItem(
            "移除横屏状态栏及小白条灰色遮罩",
            "横屏应用时状态栏与手势条后面那层 40% 黑遮罩不再绘制；只影响半透明态，控制中心与锁屏保持原生。",
            settings.barScrimRemoved,
            { update(settings.copy(barScrimRemoved = it)) },
            enabled = settings.moduleHooksEnabled,
        )
    }

    SettingsSection(topLabel = "状态栏电池") {
        SettingsSwitchItem(
            "无数字电池使用实心框",
            "不显示数字，充电与性能标识保留在框内",
            settings.statusBarSolidBatteryFrame,
            { update(settings.copy(statusBarSolidBatteryFrame = it)) },
        )
        BatteryIconScaleSetting(settings.statusBarBatteryIconScale) {
            update(settings.copy(statusBarBatteryIconScale = it))
        }
        SettingsSwitchItem(
            "控制中心展开时显示电量",
            "收起后自动隐藏",
            settings.controlCenterShowBatteryPercent,
            { update(settings.copy(controlCenterShowBatteryPercent = it)) },
        )
        WindowDropdownPreference(
            title = "控制中心电量位置",
            summary = when (
                ControlCenterBatteryPercentPolicy.normalizePlacement(
                    settings.controlCenterBatteryPercentPlacement,
                )
            ) {
                ControlCenterBatteryPercentPolicy.PLACEMENT_INSIDE ->
                    "数字显示在实心电池框内部"
                else -> "数字显示在电池框右侧并垂直居中"
            },
            items = listOf("电池框外", "电池框内"),
            selectedIndex = ControlCenterBatteryPercentPolicy.normalizePlacement(
                settings.controlCenterBatteryPercentPlacement,
            ),
            onSelectedIndexChange = {
                update(
                    settings.copy(
                        controlCenterBatteryPercentPlacement =
                            ControlCenterBatteryPercentPolicy.normalizePlacement(it),
                    ),
                )
            },
            enabled = settings.statusBarSolidBatteryFrame &&
                settings.controlCenterShowBatteryPercent,
        )
    }
    SettingsSection(topLabel = "状态栏时间") {
        SettingsSwitchItem(
            "24 小时制隐藏小时前导零",
            "08:05 → 8:05，通知中心同步",
            settings.statusBarHideClockLeadingZero,
            { update(settings.copy(statusBarHideClockLeadingZero = it)) },
        )
        SettingsSwitchItem(
            "时间显示秒数",
            "",
            settings.statusBarShowSeconds,
            { update(settings.copy(statusBarShowSeconds = it)) },
        )
    }
    SettingsSection(topLabel = "状态栏信号") {
        SettingsSwitchItem(
            "圆润信号和 WLAN 图标",
            "",
            settings.roundedNetworkIcons,
            { update(settings.copy(roundedNetworkIcons = it)) },
        )
        SettingsSwitchItem(
            "Wi-Fi 下隐藏信号角标",
            "隐藏移动信号左上角的 4G/5G 标识",
            settings.statusBarHideMobileTypeOnWifi,
            { update(settings.copy(statusBarHideMobileTypeOnWifi = it)) },
        )
        SettingsSwitchItem(
            "隐藏移动网络上下行箭头",
            "",
            settings.statusBarHideMobileActivity,
            { update(settings.copy(statusBarHideMobileActivity = it)) },
        )
        SettingsSwitchItem(
            "隐藏 Wi-Fi 上下行箭头",
            "",
            settings.statusBarHideWifiActivity,
            { update(settings.copy(statusBarHideWifiActivity = it)) },
        )
        SettingsSwitchItem(
            "隐藏 Wi-Fi 网络制式",
            "隐藏 Wi-Fi 图标旁的制式数字，例如 Wi-Fi 7 的 7",
            settings.statusBarHideWifiStandard,
            { update(settings.copy(statusBarHideWifiStandard = it)) },
        )
    }
    SettingsSection(topLabel = "移动网络上下行箭头位置") {
        NetworkActivityOffsetSetting(
            "水平偏移（正值向右）",
            settings.statusBarMobileActivityOffsetX,
            { update(settings.copy(statusBarMobileActivityOffsetX = it)) },
            enabled = !settings.statusBarHideMobileActivity,
        )
        NetworkActivityOffsetSetting(
            "垂直偏移（正值向下）",
            settings.statusBarMobileActivityOffsetY,
            { update(settings.copy(statusBarMobileActivityOffsetY = it)) },
            enabled = !settings.statusBarHideMobileActivity,
        )
    }
    SettingsSection(topLabel = "Wi-Fi上下行箭头位置") {
        NetworkActivityOffsetSetting(
            "水平偏移（正值向右）",
            settings.statusBarWifiActivityOffsetX,
            { update(settings.copy(statusBarWifiActivityOffsetX = it)) },
            enabled = !settings.statusBarHideWifiActivity,
        )
        NetworkActivityOffsetSetting(
            "垂直偏移（正值向下）",
            settings.statusBarWifiActivityOffsetY,
            { update(settings.copy(statusBarWifiActivityOffsetY = it)) },
            enabled = !settings.statusBarHideWifiActivity,
        )
    }
    SettingsSection(topLabel = "移动信号左右边距") {
        NetworkActivityOffsetSetting(
            label = "左边距（正值增加）",
            value = settings.statusBarMobileMarginLeft,
            onValueChange = { update(settings.copy(statusBarMobileMarginLeft = it)) },
            limit = 2f,
            step = 0.1f,
        )
        NetworkActivityOffsetSetting(
            label = "右边距（正值增加）",
            value = settings.statusBarMobileMarginRight,
            onValueChange = { update(settings.copy(statusBarMobileMarginRight = it)) },
            limit = 2f,
            step = 0.1f,
        )
    }
    SettingsSection(topLabel = "WLAN 左右边距") {
        NetworkActivityOffsetSetting("左边距", settings.statusBarWifiMarginLeft,
            { update(settings.copy(statusBarWifiMarginLeft = it)) }, limit = 2f, step = 0.1f)
        NetworkActivityOffsetSetting("右边距", settings.statusBarWifiMarginRight,
            { update(settings.copy(statusBarWifiMarginRight = it)) }, limit = 2f, step = 0.1f)
    }
    SettingsSection(topLabel = "实时网速左右边距") {
        NetworkActivityOffsetSetting(
            label = "左边距（正值增加）",
            value = settings.statusBarNetworkSpeedMarginLeft,
            onValueChange = { update(settings.copy(statusBarNetworkSpeedMarginLeft = it)) },
            limit = 2f,
            step = 0.1f,
        )
        NetworkActivityOffsetSetting(
            label = "右边距（正值增加）",
            value = settings.statusBarNetworkSpeedMarginRight,
            onValueChange = { update(settings.copy(statusBarNetworkSpeedMarginRight = it)) },
            limit = 2f,
            step = 0.1f,
        )
    }
    SettingsSection(topLabel = "状态栏网络类型") {
        SettingsSwitchItem(
            "独立 4G/5G 标识",
            "",
            settings.statusBarNetworkTypeEnabled,
            { update(settings.copy(statusBarNetworkTypeEnabled = it)) },
        )
        if (settings.statusBarNetworkTypeEnabled) {
            SettingsSliderItemWithLabel(
                "文字大小",
                settings.statusBarNetworkTypeSize,
                10f..20f,
                { update(settings.copy(statusBarNetworkTypeSize = it)) },
                steps = 19,
                valueText = { "${settingNumber(it)} sp" },
            )
            SettingsSwitchItem(
                "加粗文字",
                "",
                settings.statusBarNetworkTypeBold,
                { update(settings.copy(statusBarNetworkTypeBold = it)) },
            )
            SettingsSliderItemWithLabel(
                "水平偏移",
                settings.statusBarNetworkTypeOffset,
                -24f..24f,
                { update(settings.copy(statusBarNetworkTypeOffset = it)) },
                steps = 47,
                valueText = { "${settingNumber(it)} dp" },
            )
        }
    }
}

@Composable internal fun VolumeSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, onScroll: (Float) -> Unit) = SettingsScrollPage(padding, onScroll) {
    SettingsSection(topLabel = "音量键弹出面板") {
        SettingsSliderItemWithLabel(
            "外层圆角",
            settings.volumePanelRadius,
            0f..64f,
            { update(settings.copy(volumePanelRadius = it)) },
            steps = 63,
            valueText = { if (it == 0f) "系统默认" else "${settingNumber(it)} dp" },
        )
    }
}

@Composable
internal fun MediaConstraintSetSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, onScroll: (Float) -> Unit) = SettingsScrollPage(padding, onScroll) {
    val context = LocalContext.current
    val requestedPreset = (context as? Activity)?.intent
        ?.getStringExtra(DetailSettingsActivity.EXTRA_MEDIA_PRESET)
    val preset = requestedPreset?.takeIf { it in MediaLayoutPresets.all }
        ?: MediaLayoutPresets.selected(settings)
    val normalSaved = MediaLayoutPresets.xml(settings, preset, island = false)
    val islandSaved = MediaLayoutPresets.xml(settings, preset, island = true)
    val bundledNormal = remember(preset) { MediaLayoutPresets.bundledXml(preset, island = false) }
    val bundledIsland = remember(preset) { MediaLayoutPresets.bundledXml(preset, island = true) }
    val normalTemplate = when (preset) {
        MediaLayoutPresets.COMPACT, MediaLayoutPresets.LARGE_COVER -> bundledNormal
        MediaLayoutPresets.SYSTEM -> MEDIA_SYSTEM_NORMAL_TEMPLATE
        else -> MEDIA_CONSTRAINT_SET_TEMPLATE
    }
    val islandTemplate = when (preset) {
        MediaLayoutPresets.COMPACT, MediaLayoutPresets.LARGE_COVER -> bundledIsland
        else -> MEDIA_ISLAND_CONSTRAINT_SET_TEMPLATE
    }
    var xml by remember(preset, normalSaved) {
        mutableStateOf(normalSaved.ifBlank { normalTemplate })
    }
    var islandXml by remember(preset, islandSaved) {
        mutableStateOf(islandSaved.ifBlank { islandTemplate })
    }
    Text(
        "正在编辑：${MediaLayoutPresets.label(preset)}。保存只修改这个预设；勾选该预设后才会生效。两种表面分别选择预设和高度。",
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
    )
    MediaConstraintSetPreview(
        xml = xml,
        defaultCardHeight = MediaLayoutPresets.height(settings, preset),
        notificationRadius = if (settings.notificationsEnabled) settings.notificationRadius else 28f,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    SettingsSection(topLabel = "媒体通知布局 XML") {
        Text("支持 Constraint / android:layout_* / app:layout_constraint* 属性。未写出的属性保持系统原值。", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
        TextField(
            value = xml,
            onValueChange = { xml = it },
            modifier = Modifier.fillMaxWidth().height(360.dp).padding(horizontal = 16.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            singleLine = false,
            maxLines = Int.MAX_VALUE,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(
            "恢复该预设",
            {
                xml = normalTemplate
                update(MediaLayoutPresets.withXml(settings, preset, island = false,
                    ""))
            },
            modifier = Modifier.weight(1f),
        )
        Button(
            { update(MediaLayoutPresets.withXml(settings, preset, island = false,
                if (bundledNormal.isNotBlank() && xml == normalTemplate) "" else xml)) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) { Text("保存 XML") }
    }
    MediaConstraintSetPreview(
        xml = islandXml,
        defaultCardHeight = MediaLayoutPresets.height(settings, preset, true),
        notificationRadius = if (settings.notificationsEnabled) settings.notificationRadius else 28f,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    SettingsSection(topLabel = "超级岛媒体布局") {
        Text(
            "对应 miui_media_session_island_normal。背景 ID 为 @id/media_bg_view；最终高度以预设高度为准。",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        TextField(
            value = islandXml,
            onValueChange = { islandXml = it },
            modifier = Modifier.fillMaxWidth().height(360.dp).padding(horizontal = 16.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            singleLine = false,
            maxLines = Int.MAX_VALUE,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(
            "恢复该预设",
            {
                islandXml = islandTemplate
                update(MediaLayoutPresets.withXml(settings, preset, island = true,
                    ""))
            },
            modifier = Modifier.weight(1f),
        )
        Button(
            { update(MediaLayoutPresets.withXml(settings, preset, island = true,
                if (bundledIsland.isNotBlank() && islandXml == islandTemplate) "" else islandXml)) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) { Text("保存 XML") }
    }
}

private val MEDIA_SYSTEM_NORMAL_TEMPLATE = """
    <ConstraintSet xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto">
      <Constraint android:id="@id/media_bg" android:layout_width="0dp" android:layout_height="0dp" app:layout_constraintBottom_toBottomOf="parent" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toTopOf="parent" />
    </ConstraintSet>
""".trimIndent()

private val MEDIA_CONSTRAINT_SET_TEMPLATE = """
    <ConstraintSet xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto">
      <Constraint android:id="@id/media_bg" android:layout_width="0dp" android:layout_height="@dimen/qs_media_session_height_expanded" app:layout_constraintBottom_toBottomOf="parent" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toTopOf="parent" />
      <Constraint android:id="@id/album_art" android:layout_width="@dimen/album_art_width" android:layout_height="@dimen/album_art_width" android:layout_marginTop="@dimen/media_margin_left" android:layout_marginStart="@dimen/media_margin_left" app:layout_constraintEnd_toStartOf="@id/header_title" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toTopOf="parent" />
      <Constraint android:id="@id/media_seamless" android:layout_width="@dimen/media_control_seamless" android:layout_height="@dimen/media_control_seamless" android:layout_marginTop="18dp" android:layout_marginEnd="12dp" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintTop_toTopOf="parent" />
      <Constraint android:id="@id/header_title" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_marginTop="18dp" android:layout_marginStart="@dimen/album_art_margin_right" android:layout_marginEnd="@dimen/media_header_title_margin_end" app:layout_constraintEnd_toStartOf="@id/media_seamless" app:layout_constraintHorizontal_bias="0.0" app:layout_constraintStart_toEndOf="@id/album_art" app:layout_constraintTop_toTopOf="parent" />
      <Constraint android:id="@id/header_artist" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_marginTop="@dimen/header_artist_margin_top" android:layout_marginStart="@dimen/album_art_margin_right" android:layout_marginEnd="@dimen/media_header_title_margin_end" app:layout_constraintEnd_toStartOf="@id/media_seamless" app:layout_constraintHorizontal_bias="0.0" app:layout_constraintStart_toEndOf="@id/album_art" app:layout_constraintTop_toBottomOf="@id/header_title" />
      <Constraint android:id="@id/media_elapsed_time" android:layout_width="@dimen/media_time_width" android:layout_height="wrap_content" android:layout_marginStart="8dp" app:layout_constraintBottom_toBottomOf="@id/media_progress_bar" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toTopOf="@id/media_progress_bar" />
      <Constraint android:id="@id/media_progress_bar" android:layout_width="0dp" android:layout_height="@dimen/media_hyper_seekbar_height" android:layout_marginTop="@dimen/media_progressbar_margin_top" android:layout_marginStart="46dp" android:layout_marginEnd="46dp" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toBottomOf="@id/album_art" />
      <Constraint android:id="@id/media_total_time" android:layout_width="@dimen/media_time_width" android:layout_height="wrap_content" android:layout_marginEnd="8dp" app:layout_constraintBottom_toBottomOf="@id/media_progress_bar" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintTop_toTopOf="@id/media_progress_bar" />
      <Constraint android:id="@id/actions" android:layout_width="fill_parent" android:layout_height="wrap_content" android:layout_marginTop="14dp" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toBottomOf="@id/media_progress_bar" />
      <Constraint android:id="@id/action0" android:layout_width="@dimen/media_action_width" android:layout_height="@dimen/media_action_height" app:layout_constraintBottom_toBottomOf="@id/actions" app:layout_constraintLeft_toLeftOf="@id/actions" app:layout_constraintRight_toLeftOf="@id/action1" app:layout_constraintTop_toTopOf="@id/actions" />
      <Constraint android:id="@id/action1" android:layout_width="@dimen/media_action_width" android:layout_height="@dimen/media_action_height" android:layout_marginEnd="5dp" app:layout_constraintBottom_toBottomOf="@id/action0" app:layout_constraintLeft_toRightOf="@id/action0" app:layout_constraintRight_toLeftOf="@id/action2" app:layout_constraintTop_toTopOf="@id/action0" />
      <Constraint android:id="@id/action2" android:layout_width="@dimen/media_action_width" android:layout_height="@dimen/media_action_height" app:layout_constraintBottom_toBottomOf="@id/action0" app:layout_constraintLeft_toRightOf="@id/action1" app:layout_constraintRight_toLeftOf="@id/action3" app:layout_constraintTop_toTopOf="@id/action0" />
      <Constraint android:id="@id/action3" android:layout_width="@dimen/media_action_width" android:layout_height="@dimen/media_action_height" android:layout_marginStart="5dp" app:layout_constraintBottom_toBottomOf="@id/action0" app:layout_constraintLeft_toRightOf="@id/action2" app:layout_constraintRight_toLeftOf="@id/action4" app:layout_constraintTop_toTopOf="@id/action0" />
      <Constraint android:id="@id/action4" android:layout_width="@dimen/media_action_width" android:layout_height="@dimen/media_action_height" app:layout_constraintBottom_toBottomOf="@id/action0" app:layout_constraintLeft_toRightOf="@id/action3" app:layout_constraintRight_toRightOf="@id/actions" app:layout_constraintTop_toTopOf="@id/action0" />
    </ConstraintSet>
""".trimIndent()

private val MEDIA_ISLAND_CONSTRAINT_SET_TEMPLATE = """
    <ConstraintSet xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto">
      <Constraint android:id="@id/media_bg_view" android:layout_width="0dp" android:layout_height="0dp" app:layout_constraintBottom_toBottomOf="parent" app:layout_constraintEnd_toEndOf="parent" app:layout_constraintStart_toStartOf="parent" app:layout_constraintTop_toTopOf="parent" />
    </ConstraintSet>
""".trimIndent()

@Composable
internal fun AboutSettingsPage(padding: PaddingValues, settings: ModifierSettings, update: (ModifierSettings) -> Unit, checkForUpdate: () -> Unit, checkingForUpdate: Boolean, onSettingsRestored: () -> Unit, onScroll: (Float) -> Unit) {
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val scroll = rememberScrollState()
    val wide = com.aritxonly.myhypermodifier.adaptive.isWideSettingsLayout()
    var powerAnalysisVisible by rememberSaveable { mutableStateOf(false) }
    var apiTapCount by remember { mutableStateOf(0) }
    var lastApiTapAt by remember { mutableStateOf(0L) }
    fun onApiTap() {
        if (powerAnalysisVisible) return
        val now = SystemClock.elapsedRealtime()
        apiTapCount = if (now - lastApiTapAt > 2_000L) 1 else apiTapCount + 1
        lastApiTapAt = now
        if (apiTapCount >= 5) {
            powerAnalysisVisible = true
            Toast.makeText(context, "性能分析已显示", Toast.LENGTH_SHORT).show()
        }
    }
    val progress by remember(scroll) { derivedStateOf { (scroll.value / 320f).coerceIn(0f, 1f) } }
    LaunchedEffect(progress) { onScroll(progress) }
    val information: @Composable () -> Unit = {
            AboutAppHeader(checkForUpdate, checkingForUpdate, compact = wide)
            SettingsSection(topLabel = "关于与致谢", containerAlpha = 0.5f + progress * 0.5f) {
                AuthorRow("AritxOnly", "authors/aritxonly.jpg", "https://github.com/AritxOnly")
                AuthorRow("TerryMiFan", "authors/terrymifan.jpg", "https://github.com/TerryMifan0406")
            }
            SettingsSection(containerAlpha = 0.5f + progress * 0.5f) {
                SettingItem("HyperBlackScreen", "功能参考与适配贡献 · 酷安@不愧是小睦")
            }
    }
    val moduleContent: @Composable () -> Unit = {
            ModuleSettingsSection(containerAlpha = 0.5f + progress * 0.5f, onSettingsRestored = onSettingsRestored) {
                DeviceModeStatusCard(settings, update)
            }
            ScopeStatusSection(settings, containerAlpha = 0.5f + progress * 0.5f)
            if (powerAnalysisVisible) PowerAnalysisSection(containerAlpha = 0.5f + progress * 0.5f)
            SettingsSection(topLabel = "使用的库", containerAlpha = 0.5f + progress * 0.5f) {
                SettingItem("LSPosed API", "模块运行时 API 102", onClick = ::onApiTap)
                SettingItem("MIUIX Compose", "HyperOS 风格组件、图标与模糊效果")
                SettingItem("Jetpack Compose", "Android 声明式界面")
                SettingItem("Material Kolor", "预设色与 HyperOS 背景配色")
            }
    }
    Box(Modifier.fillMaxSize()) {
        AboutFloatingBackground(Modifier.fillMaxSize(), alpha = 1f - progress)
        if (wide) {
            Row(Modifier.fillMaxSize().verticalScroll(scroll).padding(padding).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)
                    .padding(horizontal = 16.dp).padding(bottom = 82.dp)) { information() }
                Column(Modifier.weight(1f)
                    .padding(horizontal = 16.dp).padding(bottom = 82.dp)) { moduleContent() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(
                start = padding.calculateLeftPadding(layoutDirection),
                end = padding.calculateRightPadding(layoutDirection),
                bottom = padding.calculateBottomPadding(),
            ).padding(horizontal = 16.dp).padding(bottom = 82.dp)) {
                information()
                moduleContent()
            }
        }
    }
}

@Composable
internal fun UpdateCheckDialog(
    result: UpdateCheckResult,
    onDismiss: () -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    val title = when (result) {
        is UpdateCheckResult.Available -> "发现新版本"
        UpdateCheckResult.Latest -> "已是最新版本"
        UpdateCheckResult.Unavailable -> "暂时无法检查更新"
    }
    val summary = when (result) {
        is UpdateCheckResult.Available -> "HyperModifier v${result.versionName} 已发布。"
        UpdateCheckResult.Latest -> "当前使用的是 v${BuildConfig.VERSION_NAME}。"
        UpdateCheckResult.Unavailable -> "请检查网络连接，或稍后在 GitHub Release 页面重试。"
    }
    DeadlinerMiuixDialog(true, title, summary, onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton("关闭", onDismiss, modifier = Modifier.weight(1f))
            if (result is UpdateCheckResult.Available) {
                Button(
                    onClick = { onOpenRelease(result.releaseUrl) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text("查看发布") }
            }
        }
    }
}

@Composable internal fun SettingsScrollPage(
    padding: PaddingValues,
    onScroll: (Float) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable () -> Unit,
) {
    val progress by remember(scrollState) { derivedStateOf { (scrollState.value / 32f).coerceIn(0f, 1f) } }
    LaunchedEffect(progress) { onScroll(progress) }
    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(padding).padding(horizontal = 16.dp).padding(bottom = 82.dp)) { content() }
}

@Composable private fun AboutAppHeader(onCheckUpdate: () -> Unit, checking: Boolean, compact: Boolean = false) = Column(Modifier.fillMaxWidth().height(if (compact) 260.dp else 404.dp).padding(top = if (compact) 36.dp else 180.dp, bottom = 28.dp).clickable(enabled = !checking, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "检查更新", onClick = onCheckUpdate), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Compose's painterResource cannot load the launcher's v26 adaptive-icon variant.
    Image(
        painter = painterResource(R.drawable.ic_about_hypermodifier),
        contentDescription = null,
        modifier = Modifier.size(96.dp),
        contentScale = ContentScale.Fit,
    )
    Text("HyperModifier", style = MiuixTheme.textStyles.title1, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(if (checking) "正在检查更新…" else "v${BuildConfig.VERSION_NAME} · 点击检查更新", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
}

private fun settingNumber(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString()
    else String.format(Locale.US, "%.1f", value)

internal fun formatGlassParameter(value: Float): String =
    String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }

internal fun Context.openDetailSettings(destination: SettingsDestination, mediaPreset: String? = null) {
    if (destination.isTopLevel) return
    val intent = Intent(this, DetailSettingsActivity::class.java)
        .putExtra(DetailSettingsActivity.EXTRA_DESTINATION, destination.key)
    if (mediaPreset != null) intent.putExtra(DetailSettingsActivity.EXTRA_MEDIA_PRESET, mediaPreset)
    startActivity(intent)
}

@Composable
internal fun RestartScopeDialogContent(
    state: ScopeRestartState,
    restartSystemUi: Boolean,
    restartLauncher: Boolean,
    restartPlugin: Boolean,
    restartMiLink: Boolean,
    restartXiaomiHealth: Boolean,
    restartMusic: Boolean,
    restartMarket: Boolean,
    restartMiHome: Boolean,
    restartAmap: Boolean,
    restartXiaomiCommunity: Boolean,
    restartBilibili: Boolean,
    restartNio: Boolean,
    restartAlipay: Boolean,
    restartDouyin: Boolean,
    restartKuaishou: Boolean,
    restartXiaohongshu: Boolean,
    restartSocialApps: Boolean,
    restartQQMusic: Boolean,
    restartEcommerceApps: Boolean,
    restartSpotify: Boolean,
    restartSettings: Boolean,
    restartSystem: Boolean,
    onSystemUiChange: (Boolean) -> Unit,
    onLauncherChange: (Boolean) -> Unit,
    onPluginChange: (Boolean) -> Unit,
    onMiLinkChange: (Boolean) -> Unit,
    onXiaomiHealthChange: (Boolean) -> Unit,
    onMusicChange: (Boolean) -> Unit,
    onMarketChange: (Boolean) -> Unit,
    onMiHomeChange: (Boolean) -> Unit,
    onAmapChange: (Boolean) -> Unit,
    onXiaomiCommunityChange: (Boolean) -> Unit,
    onBilibiliChange: (Boolean) -> Unit,
    onNioChange: (Boolean) -> Unit,
    onAlipayChange: (Boolean) -> Unit,
    onDouyinChange: (Boolean) -> Unit,
    onKuaishouChange: (Boolean) -> Unit,
    onXiaohongshuChange: (Boolean) -> Unit,
    onSocialAppsChange: (Boolean) -> Unit,
    onQQMusicChange: (Boolean) -> Unit,
    onEcommerceAppsChange: (Boolean) -> Unit,
    onSpotifyChange: (Boolean) -> Unit,
    onSettingsChange: (Boolean) -> Unit,
    onSystemChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val choicesScroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 328.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(choicesScroll),
        ) {
            RestartScopeChoices(
                state = state,
                restartSystemUi = restartSystemUi,
                restartLauncher = restartLauncher,
                restartPlugin = restartPlugin,
                restartMiLink = restartMiLink,
                restartXiaomiHealth = restartXiaomiHealth,
                restartMusic = restartMusic,
                restartMarket = restartMarket,
                restartMiHome = restartMiHome,
                restartAmap = restartAmap,
                restartXiaomiCommunity = restartXiaomiCommunity,
                restartBilibili = restartBilibili,
                restartNio = restartNio,
                restartAlipay = restartAlipay,
                restartDouyin = restartDouyin,
                restartKuaishou = restartKuaishou,
                restartXiaohongshu = restartXiaohongshu,
                restartSocialApps = restartSocialApps,
                restartQQMusic = restartQQMusic,
                restartEcommerceApps = restartEcommerceApps,
                restartSpotify = restartSpotify,
                restartSettings = restartSettings,
                restartSystem = restartSystem,
                onSystemUiChange = onSystemUiChange,
                onLauncherChange = onLauncherChange,
                onPluginChange = onPluginChange,
                onMiLinkChange = onMiLinkChange,
                onXiaomiHealthChange = onXiaomiHealthChange,
                onMusicChange = onMusicChange,
                onMarketChange = onMarketChange,
                onMiHomeChange = onMiHomeChange,
                onAmapChange = onAmapChange,
                onXiaomiCommunityChange = onXiaomiCommunityChange,
                onBilibiliChange = onBilibiliChange,
                onNioChange = onNioChange,
                onAlipayChange = onAlipayChange,
                onDouyinChange = onDouyinChange,
                onKuaishouChange = onKuaishouChange,
                onXiaohongshuChange = onXiaohongshuChange,
                onSocialAppsChange = onSocialAppsChange,
                onQQMusicChange = onQQMusicChange,
                onEcommerceAppsChange = onEcommerceAppsChange,
                onSpotifyChange = onSpotifyChange,
                onSettingsChange = onSettingsChange,
                onSystemChange = onSystemChange,
            )
        }
        DialogActions(state, onDismiss, onConfirm)
    }
}

@Composable private fun RestartScopeChoices(
    state: ScopeRestartState,
    restartSystemUi: Boolean,
    restartLauncher: Boolean,
    restartPlugin: Boolean,
    restartMiLink: Boolean,
    restartXiaomiHealth: Boolean,
    restartMusic: Boolean,
    restartMarket: Boolean,
    restartMiHome: Boolean,
    restartAmap: Boolean,
    restartXiaomiCommunity: Boolean,
    restartBilibili: Boolean,
    restartNio: Boolean,
    restartAlipay: Boolean,
    restartDouyin: Boolean,
    restartKuaishou: Boolean,
    restartXiaohongshu: Boolean,
    restartSocialApps: Boolean,
    restartQQMusic: Boolean,
    restartEcommerceApps: Boolean,
    restartSpotify: Boolean,
    restartSettings: Boolean,
    restartSystem: Boolean,
    onSystemUiChange: (Boolean) -> Unit,
    onLauncherChange: (Boolean) -> Unit,
    onPluginChange: (Boolean) -> Unit,
    onMiLinkChange: (Boolean) -> Unit,
    onXiaomiHealthChange: (Boolean) -> Unit,
    onMusicChange: (Boolean) -> Unit,
    onMarketChange: (Boolean) -> Unit,
    onMiHomeChange: (Boolean) -> Unit,
    onAmapChange: (Boolean) -> Unit,
    onXiaomiCommunityChange: (Boolean) -> Unit,
    onBilibiliChange: (Boolean) -> Unit,
    onNioChange: (Boolean) -> Unit,
    onAlipayChange: (Boolean) -> Unit,
    onDouyinChange: (Boolean) -> Unit,
    onKuaishouChange: (Boolean) -> Unit,
    onXiaohongshuChange: (Boolean) -> Unit,
    onSocialAppsChange: (Boolean) -> Unit,
    onQQMusicChange: (Boolean) -> Unit,
    onEcommerceAppsChange: (Boolean) -> Unit,
    onSpotifyChange: (Boolean) -> Unit,
    onSettingsChange: (Boolean) -> Unit,
    onSystemChange: (Boolean) -> Unit,
) = Column(Modifier.padding(top = 8.dp)) {
    val editable = state == ScopeRestartState.Ready
    SettingItem(
        "系统设置", "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartSettings, onSettingsChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "系统界面",
        "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartSystemUi, onSystemUiChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "系统桌面", "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartLauncher, onLauncherChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "控制中心组件",
        "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartPlugin, onPluginChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "小米互联服务",
        "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartMiLink, onMiLinkChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "小米运动健康",
        "",
        enabled = editable && !restartSystem,
        trailingContent = {
            DeadlinerCheckbox(
                restartXiaomiHealth,
                onXiaomiHealthChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "小米音乐手机版",
        "",
        enabled = editable && !restartSystem,
        trailingContent = {
            DeadlinerCheckbox(
                restartMusic,
                onMusicChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "应用商店",
        "",
        enabled = editable && !restartSystem,
        trailingContent = {
            DeadlinerCheckbox(
                restartMarket,
                onMarketChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "米家",
        "",
        enabled = editable && !restartSystem,
        trailingContent = {
            DeadlinerCheckbox(
                restartMiHome,
                onMiHomeChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "高德地图",
        "",
        enabled = editable && !restartSystem,
        trailingContent = {
            DeadlinerCheckbox(
                restartAmap,
                onAmapChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "Spotify",
        "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartSpotify, onSpotifyChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "蔚来汽车", "", enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartNio, onNioChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "支付宝",
        "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartAlipay, onAlipayChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "抖音", "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartDouyin, onDouyinChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "快手", "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartKuaishou, onKuaishouChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "小红书", "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartXiaohongshu, onXiaohongshuChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "微信 / QQ",
        "",
        enabled = editable && !restartSystem,
        onClick = {
            if (editable && !restartSystem) onSocialAppsChange(!restartSocialApps)
        },
        trailingContent = {
            DeadlinerCheckbox(
                restartSocialApps,
                onSocialAppsChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "QQ音乐", "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartQQMusic, onQQMusicChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "电商应用",
        "拼多多、淘宝、京东、闲鱼、抖音商城、菜鸟",
        enabled = editable && !restartSystem,
        onClick = {
            if (editable && !restartSystem) {
                onEcommerceAppsChange(!restartEcommerceApps)
            }
        },
        trailingContent = {
            DeadlinerCheckbox(
                restartEcommerceApps,
                onEcommerceAppsChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingItem(
        "哔哩哔哩",
        "",
        enabled = editable && !restartSystem,
        trailingContent = { DeadlinerCheckbox(restartBilibili, onBilibiliChange, enabled = editable && !restartSystem) },
    )
    SettingItem(
        "小米社区",
        "",
        enabled = editable && !restartSystem,
        trailingContent = {
            DeadlinerCheckbox(
                restartXiaomiCommunity,
                onXiaomiCommunityChange,
                enabled = editable && !restartSystem,
            )
        },
    )
    SettingsSectionDivider()
    SettingItem(
        "重启系统",
        "完整重启设备",
        enabled = editable,
        trailingContent = { DeadlinerCheckbox(restartSystem, onSystemChange, enabled = editable) },
    )
}

@Composable private fun DialogActions(state: ScopeRestartState, onDismiss: () -> Unit, onConfirm: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (state == ScopeRestartState.Ready) {
        TextButton("取消", onDismiss, modifier = Modifier.weight(1f))
        Button(onConfirm, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColorsPrimary()) { Text("立即重启") }
    } else {
        TextButton("关闭", onDismiss, modifier = Modifier.fillMaxWidth(), enabled = state != ScopeRestartState.Restarting)
    }
}
internal fun restartSummary(state: ScopeRestartState) = when (state) { ScopeRestartState.Ready -> "选择要重新启动的界面或应用。"; ScopeRestartState.Restarting -> "正在重启…"; ScopeRestartState.Succeeded -> "重启完成。"; ScopeRestartState.Failed -> "重启失败，请检查授权。" }
internal fun restartSelectedScope(
    systemUi: Boolean,
    plugin: Boolean,
    miLink: Boolean,
    xiaomiHealth: Boolean,
    music: Boolean,
    market: Boolean,
    miHome: Boolean,
    amap: Boolean,
    xiaomiCommunity: Boolean,
    bilibili: Boolean,
    spotify: Boolean,
    system: Boolean,
    systemSettings: Boolean = false,
    launcher: Boolean = false,
    nio: Boolean = false,
    alipay: Boolean = false,
    douyin: Boolean = false,
    kuaishou: Boolean = false,
    xiaohongshu: Boolean = false,
    socialApps: Boolean = false,
    qqMusic: Boolean = false,
    ecommerceApps: Boolean = false,
    piliPlus: Boolean = false,
    onCompleted: (Boolean) -> Unit,
) {
    Thread {
        // `am force-stop` merely marks the package stopped, and it does not recreate the control
        // centre plugin views.  Killing the SystemUI host lets system_server immediately start it
        // again and rebuilds both MIUISystemUI and MIUISystemUIPlugin content.
        val command = when {
            system -> "reboot"
            systemUi || plugin || miLink || xiaomiHealth || music || market || miHome || amap ||
                xiaomiCommunity || bilibili || piliPlus || spotify || douyin || kuaishou || xiaohongshu ||
                alipay || nio || socialApps || qqMusic || ecommerceApps ||
                systemSettings || launcher -> buildList {
                if (systemUi || plugin) add("killall com.android.systemui")
                if (launcher) add("killall com.miui.home")
                if (miLink) add("am force-stop com.milink.service")
                if (xiaomiHealth) add("am force-stop com.mi.health")
                if (music) add("am force-stop com.miui.player")
                if (market) add("am force-stop com.xiaomi.market")
                if (miHome) add("am force-stop com.xiaomi.smarthome")
                if (amap) add("am force-stop com.autonavi.minimap")
                if (xiaomiCommunity) add("am force-stop com.xiaomi.vipaccount")
                if (nio) add("am force-stop cn.com.weilaihui3")
                if (alipay) add("am force-stop com.eg.android.AlipayGphone")
                if (douyin) add("am force-stop com.ss.android.ugc.aweme")
                if (douyin) add("am force-stop com.ss.android.ugc.aweme.lite")
                if (kuaishou) {
                    add("am force-stop com.smile.gifmaker")
                    add("am force-stop com.kuaishou.nebula")
                }
                if (xiaohongshu) add("am force-stop com.xingin.xhs")
                if (socialApps) {
                    add("am force-stop com.tencent.mm")
                    add("am force-stop com.tencent.mobileqq")
                }
                if (qqMusic) add("am force-stop com.tencent.qqmusic")
                if (ecommerceApps) {
                    add("am force-stop com.xunmeng.pinduoduo")
                    add("am force-stop com.taobao.taobao")
                    add("am force-stop com.jingdong.app.mall")
                    add("am force-stop com.taobao.idlefish")
                    add("am force-stop com.ss.android.ugc.livelite")
                    add("am force-stop com.cainiao.wireless")
                    add("am force-stop com.sankuai.meituan")
                }
                if (bilibili) add("am force-stop tv.danmaku.bili")
                if (piliPlus) add("am force-stop com.example.piliplus")
                if (spotify) add("am force-stop com.spotify.music")
                if (systemSettings) add("am force-stop com.android.settings")
            }.joinToString("; ")
            else -> ""
        }
        val completed = try {
            if (command.isBlank() || !ModifierSettingsStore.flushRemotePreferencesSync()) false else {
                val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
                val finished = process.waitFor(12, TimeUnit.SECONDS)
                if (!finished) process.destroyForcibly()
                finished && process.exitValue() == 0
            }
        } catch (_: Exception) {
            false
        }
        Handler(Looper.getMainLooper()).post { onCompleted(completed) }
    }.start()
}

internal fun Context.openWebPage(url: String) {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

/** Directly adapted from Deadliner's AboutSettings floating-glow backdrop. */
@Composable
private fun AboutFloatingBackground(modifier: Modifier = Modifier, alpha: Float) {
    val transition = rememberInfiniteTransition(label = "aboutFloatingBackground")
    val horizontalOffset = transition.animateFloat(-0.12f, 0.12f, infiniteRepeatable(tween(7_500, easing = LinearEasing), RepeatMode.Reverse), label = "aboutBackgroundHorizontalOffset")
    val verticalOffset = transition.animateFloat(0.08f, -0.08f, infiniteRepeatable(tween(5_600, easing = LinearEasing), RepeatMode.Reverse), label = "aboutBackgroundVerticalOffset")
    val accentOffset = transition.animateFloat(-0.08f, 0.1f, infiniteRepeatable(tween(6_400, easing = LinearEasing), RepeatMode.Reverse), label = "aboutBackgroundAccentOffset")
    val primary = MaterialTheme.colorScheme.primary.toVividGlowColor()
    val secondary = MaterialTheme.colorScheme.secondary.toVividGlowColor()
    val tertiary = MaterialTheme.colorScheme.tertiary.toVividGlowColor()
    val surface = MaterialTheme.colorScheme.surface
    Canvas(modifier) {
        drawRect(surface)
        if (alpha <= 0f) return@Canvas
        val radius = maxOf(size.width, size.height) * 0.9f
        fun center(x: Float, y: Float) = Offset(size.width * x, size.height * y)
        val first = center(0.18f + horizontalOffset.value, 0.22f + verticalOffset.value)
        val second = center(0.86f - horizontalOffset.value, 0.66f - verticalOffset.value)
        val third = center(0.52f + accentOffset.value, 0.96f - accentOffset.value)
        drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.22f * alpha), Color.Transparent), first, radius), radius, first)
        drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha = 0.18f * alpha), Color.Transparent), second, radius), radius * 0.86f, second)
        drawCircle(Brush.radialGradient(listOf(tertiary.copy(alpha = 0.16f * alpha), Color.Transparent), third, radius * 0.7f), radius * 0.72f, third)
    }
}

private fun Color.toVividGlowColor(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.55f).coerceIn(0.56f, 0.92f)
    hsl[2] = if (hsl[2] < 0.5f) (hsl[2] + 0.14f).coerceAtMost(0.68f) else (hsl[2] - 0.06f).coerceAtLeast(0.36f)
    return Color(ColorUtils.HSLToColor(hsl))
}
