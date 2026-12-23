package com.aritxonly.myhypermodifier

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.xingin.xhstheme.view.texttoken.view.TextTokenCustomView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = Application::class)
class XhsUnreadTest {
    private val context = RuntimeEnvironment.getApplication()
    private val tab = FrameLayout(context)
    private val badge = FrameLayout(context)
    private val count = TextTokenCustomView(context)
    private val title = TextView(context).apply { text = "消息" }
    private val navigation = XhsFloatingNavigation

    init {
        badge.addView(count)
        tab.addView(badge)
        tab.addView(title)
    }

    @Test fun countChangesKeepTheMessageIconTitleAndClearOnRead() {
        for (value in listOf("1", "12", "99+")) {
            count.text = value
            assertEquals("消息", navigation.nativeTitle(tab))
            assertEquals(value, navigation.xhsUnreadLabel(tab, "消息"))
        }
        for (value in listOf("0", "", "•", "1条", "+")) {
            count.text = value
            if (value == "•") assertEquals("消息", navigation.nativeTitle(tab))
            assertNull(navigation.xhsUnreadLabel(tab, "消息"))
        }
    }

    @Test fun clearingTheContainerLeavesStaleTextAndDescriptionBehind() {
        tab.contentDescription = "消息，99+条未读"
        count.text = "99+"
        assertEquals("99+", navigation.xhsUnreadLabel(tab, "消息"))
        badge.visibility = View.GONE
        assertNull(navigation.xhsUnreadLabel(tab, "消息"))
        badge.visibility = View.VISIBLE
        count.visibility = View.GONE
        tab.contentDescription = "消息，未读"
        assertNull(navigation.xhsUnreadLabel(tab, "消息"))
    }

    @Test fun hiddenCountsAndOtherTabsDoNotReplaceTheTitle() {
        tab.bringChildToFront(badge)
        count.text = "17"
        assertEquals("17", navigation.xhsUnreadLabel(tab, "消息"))
        assertNull(navigation.xhsUnreadLabel(tab, "市集"))
        badge.visibility = View.GONE
        assertNull(navigation.xhsUnreadLabel(tab, "消息"))
        badge.visibility = View.VISIBLE
        count.alpha = 0f
        assertNull(navigation.xhsUnreadLabel(tab, "消息"))
    }
}
