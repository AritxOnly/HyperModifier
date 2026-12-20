package com.aritxonly.myhypermodifier

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable

@Composable
internal fun XiaohongshuSettingsPage(
    padding: PaddingValues,
    settings: ModifierSettings,
    update: (ModifierSettings) -> Unit,
    onScroll: (Float) -> Unit,
) = SettingsScrollPage(padding, onScroll) {
    SettingsSection(topLabel = "小红书") {
        SettingsSwitchItem(
            "柔光玻璃悬浮底栏",
            "保留原生 tab 顺序、点击路由与选中状态",
            settings.xhsFloatingNavigationEnabled,
            { update(settings.copy(xhsFloatingNavigationEnabled = it)) },
        )
    }
    SettingsSection(topLabel = "兼容性") {
        SettingItem("小红书适配版本", "9.59.3")
        SettingItem("首次使用", "在 LSPosed 中勾选小红书，保存后强行停止并重新打开。")
    }
}
