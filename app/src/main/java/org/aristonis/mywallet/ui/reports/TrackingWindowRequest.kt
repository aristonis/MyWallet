package org.aristonis.mywallet.ui.reports

import android.os.SystemClock
import org.aristonis.mywallet.domain.model.TrackingWindow
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A one-shot ask from another screen to open Tracking on a given window, such as Home's report card
 * asking for last month. It is a hand-off rather than a route argument because Tracking is a tab:
 * switching to it restores whatever it showed before, so an argument would be ignored on every visit
 * but the first, while this is read each time the screen comes into view and then cleared.
 */
@Singleton
class TrackingWindowRequest(private val now: () -> Long) {
    @Inject constructor() : this(SystemClock::elapsedRealtime)

    private class Posted(val window: TrackingWindow, val at: Long)

    private val pending = AtomicReference<Posted?>(null)

    fun post(window: TrackingWindow) = pending.set(Posted(window, now()))

    /**
     * The requested window, or null when none is waiting; asking clears it. A request older than
     * [MAX_AGE_MS] is dropped: the switch to Tracking it was posted for never happened, and acting on it
     * days later would throw away the window the user left Tracking on.
     */
    fun take(): TrackingWindow? = pending.getAndSet(null)?.takeIf { now() - it.at <= MAX_AGE_MS }?.window

    companion object {
        const val MAX_AGE_MS = 10_000L
    }
}
