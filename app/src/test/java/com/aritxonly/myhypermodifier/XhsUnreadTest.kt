package com.aritxonly.myhypermodifier

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.xingin.xhstheme.view.texttoken.view.TextTokenCustomView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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

    @Test fun fallsBackToGenericNumericBadgeWhenBadgeClassIsRenamed() {
        val renamedTab = FrameLayout(context)
        renamedTab.addView(TextView(context).apply { text = "消息" })
        renamedTab.addView(TextView(context).apply { text = "23" })
        assertEquals("消息", navigation.nativeTitle(renamedTab))
        assertEquals("23", navigation.xhsUnreadLabel(renamedTab, "消息"))
    }

    @Test fun fallsBackToSemanticTabsAndCenterPublishWhenGettersAndTabViewAreRenamed() {
        val bar = FrameLayout(context)
        fun makeTab(label: String, left: Int, right: Int): FrameLayout = FrameLayout(context).apply {
            isClickable = true
            addView(TextView(context).apply { text = label })
            layout(left, 0, right, 140)
        }
        val home = makeTab("首页", 0, 200)
        val store = makeTab("市集", 200, 400)
        val publish = FrameLayout(context).apply {
            isClickable = true
            layout(400, 0, 600, 140)
        }
        val message = makeTab("消息", 600, 800)
        val me = makeTab("我", 800, 1000)
        listOf(home, store, publish, message, me).forEach(bar::addView)
        bar.layout(0, 2200, 1000, 2340)

        val resolved = navigation.resolveXhsTabs(bar)
        assertEquals(5, resolved.size)
        assertSame(home, resolved[0])
        assertSame(store, resolved[1])
        assertSame(publish, resolved[2])
        assertSame(message, resolved[3])
        assertSame(me, resolved[4])
        assertFalse(navigation.isXhsPublishAction(home))
        assertTrue(navigation.isXhsPublishAction(publish))
    }

    @Test fun fallsBackToSiblingContentHostWithBottomMarginWhenPagerClassIsRenamed() {
        val root = FrameLayout(context)
        val contentHost = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(1080, 2400).apply { bottomMargin = 144 }
        }
        val bar = FrameLayout(context)
        root.addView(contentHost)
        root.addView(bar)
        assertNotNull(navigation.findXhsContentHost(bar))
        assertSame(contentHost, navigation.findXhsContentHost(bar))
    }
}
