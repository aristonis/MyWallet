package org.aristonis.mywallet.ui.reports

import org.aristonis.mywallet.domain.model.TrackingPeriod
import org.aristonis.mywallet.domain.model.TrackingWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TrackingWindowRequestTest {
    private val march = TrackingWindow.Period(TrackingPeriod.MONTH, LocalDate.of(2026, 3, 1))
    private var now = 1_000L

    @Test
    fun aPostedWindowIsTakenOnce() {
        val request = TrackingWindowRequest { now }
        request.post(march)

        assertEquals(march, request.take())
        assertNull(request.take())
    }

    @Test
    fun theNewestPostWins() {
        val request = TrackingWindowRequest { now }
        request.post(march)
        val april = TrackingWindow.Period(TrackingPeriod.MONTH, LocalDate.of(2026, 4, 1))
        request.post(april)

        assertEquals(april, request.take())
    }

    @Test
    fun aRequestNobodyTookInTimeIsDropped() {
        val request = TrackingWindowRequest { now }
        request.post(march)
        now += TrackingWindowRequest.MAX_AGE_MS + 1

        assertNull(request.take())
    }

    @Test
    fun aRequestTakenRightAwayIsKept() {
        val request = TrackingWindowRequest { now }
        request.post(march)
        now += TrackingWindowRequest.MAX_AGE_MS

        assertEquals(march, request.take())
    }
}
