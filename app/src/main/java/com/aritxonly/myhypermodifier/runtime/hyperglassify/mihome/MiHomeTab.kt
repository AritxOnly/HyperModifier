package com.aritxonly.myhypermodifier

import java.lang.reflect.Field

/** Persist explicit bits, independent of the order or number of tabs in the host. */
internal enum class MiHomeTab(val bit: Int, val title: String) {
    HOME(1, "米家"),
    SCENE(2, "智能"),
    PRODUCT(4, "产品"),
    SHOP(8, "商城"),
    MINE(16, "我的");

    companion object {
        // Regional builds can omit a tab that the settings page counted as visible.
        inline fun <T> effectiveMask(hidden: Int, tabs: List<T>, resolve: (T) -> MiHomeTab?): Int {
            if (hidden == 0) return 0
            var visible = 0
            var mask = hidden
            for (i in tabs.indices) {
                if ((resolve(tabs[i])?.bit ?: 0) and mask == 0 && ++visible == 2) return mask
            }
            for (i in tabs.indices) {
                val bit = resolve(tabs[i])?.bit ?: continue
                if (mask and bit == 0) continue
                mask = mask and bit.inv()
                if (++visible == 2) break
            }
            return mask
        }

        fun resolve(id: String?, label: String): MiHomeTab? = when (id) {
            "DeviceMain" -> HOME
            "Scene" -> SCENE
            "Brand" -> PRODUCT
            "ShopYouPin", "ShopGlobal" -> SHOP
            "Setting" -> MINE
            else -> when (label) {
                "米家", "设备", "首页", "回到顶部" -> HOME
                "智能", "场景" -> SCENE
                "产品" -> PRODUCT
                "商城", "发现" -> SHOP
                "我的" -> MINE
                else -> null
            }
        }
    }
}

/** Cache the access path per host class, never the mutable tab object or its View. */
internal class MiHomeTabIdentity(type: Class<*>) {
    private val tab = generateSequence<Class<*>>(type) { it.superclass }
        .flatMap { it.declaredFields.asSequence() }
        .firstOrNull { it.name == "tab" }?.apply { isAccessible = true }
    private val id: Field? = tab?.type?.declaredFields?.firstOrNull {
        it.type.name == "com.xiaomi.smarthome.tab.TabId"
    }?.apply { isAccessible = true }

    fun read(view: Any): String? {
        val info = tab?.get(view) ?: return null
        return (id?.get(info) as? Enum<*>)?.name
    }
}
