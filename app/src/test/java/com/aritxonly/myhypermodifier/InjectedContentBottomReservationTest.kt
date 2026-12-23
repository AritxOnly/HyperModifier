package com.aritxonly.myhypermodifier

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = android.app.Application::class)
class InjectedContentBottomReservationTest {
    @Test
    fun stripsBottomMarginAndPaddingAndRestoresOriginalValues() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val marginHost = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ).apply { bottomMargin = 150 }
        }
        val paddingHost = FrameLayout(activity).apply {
            setPadding(12, 24, 36, 150)
        }
        val reservation = InjectedContentBottomReservation()

        assertTrue(reservation.apply(listOf(marginHost, paddingHost)))
        assertEquals(0, (marginHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)
        assertEquals(0, paddingHost.paddingBottom)
        assertEquals(12, paddingHost.paddingLeft)
        assertEquals(24, paddingHost.paddingTop)
        assertEquals(36, paddingHost.paddingRight)
        assertFalse(reservation.apply(listOf(marginHost, paddingHost)))

        reservation.restore()
        assertEquals(150, (marginHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)
        assertEquals(150, paddingHost.paddingBottom)
        assertEquals(12, paddingHost.paddingLeft)
    }

    @Test
    fun discoversIdlefishHomeCityAndPersonalBottomReservations() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val pagerId = View.generateViewId()
        val homeContainerId = View.generateViewId()
        val homeSwipeRefreshId = View.generateViewId()
        val pager = FrameLayout(activity).apply { id = pagerId }
        val homeRoot = FrameLayout(activity)
        val homeContainer = FrameLayout(activity).apply { id = homeContainerId }
        homeRoot.addView(homeContainer)
        val cityRoot = FrameLayout(activity)
        val citySwipe = FrameLayout(activity).apply { id = homeSwipeRefreshId }
        cityRoot.addView(citySwipe)
        val personalRoot = FrameLayout(activity).apply { setPadding(0, 0, 0, 150) }
        pager.addView(homeRoot)
        pager.addView(cityRoot)
        pager.addView(personalRoot)
        val decor = FrameLayout(activity).apply { addView(pager) }

        val resolved = findIdlefishContentBottomReservations(
            root = decor,
            pagerId = pagerId,
            homeContainerId = homeContainerId,
            homeSwipeRefreshId = homeSwipeRefreshId,
            reservationPx = 150,
        )

        assertEquals(listOf(homeContainer, citySwipe, personalRoot), resolved)
    }
}
