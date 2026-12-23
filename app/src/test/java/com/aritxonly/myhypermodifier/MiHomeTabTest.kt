package com.aritxonly.myhypermodifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MiHomeTabTest {
    @Test fun hostIdentityWinsOverChangingTitlesAndUnknownTabsStayAvailable() {
        assertEquals(MiHomeTab.HOME, MiHomeTab.resolve("DeviceMain", "回到顶部"))
        assertEquals(MiHomeTab.PRODUCT, MiHomeTab.resolve("Brand", "Products"))
        assertEquals(MiHomeTab.PRODUCT, MiHomeTab.resolve(null, "产品"))
        assertEquals(MiHomeTab.SHOP, MiHomeTab.resolve("ShopYouPin", ""))
        assertEquals(MiHomeTab.SHOP, MiHomeTab.resolve("ShopGlobal", ""))
        assertEquals(MiHomeTab.MINE, MiHomeTab.resolve("Setting", "Profile"))
        assertNull(MiHomeTab.resolve("BBS", "社区"))
    }

    @Test fun fourAndFiveTabLayoutsKeepAtLeastTwoDestinations() {
        val hidden = MiHomeTab.PRODUCT.bit or MiHomeTab.SCENE.bit or MiHomeTab.MINE.bit
        assertEquals(hidden, MiHomeTab.effectiveMask(hidden, MiHomeTab.entries) { it })
        val four = MiHomeTab.entries.filter { it != MiHomeTab.SHOP }
        assertEquals(MiHomeTab.PRODUCT.bit or MiHomeTab.MINE.bit,
            MiHomeTab.effectiveMask(hidden, four) { it })
        assertEquals(0, MiHomeTab.effectiveMask(0, four) { error("No filtering needed") })
    }
}
