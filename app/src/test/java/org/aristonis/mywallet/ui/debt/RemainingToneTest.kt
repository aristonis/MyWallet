package org.aristonis.mywallet.ui.debt

import androidx.compose.ui.graphics.Color
import org.aristonis.mywallet.domain.model.DebtState
import org.junit.Assert.assertEquals
import org.junit.Test

class RemainingToneTest {
    private val tone = Color.Green
    private val error = Color.Red

    @Test fun aSettledSideIsNeutralNotTheOweColour() {
        assertEquals(Color.Unspecified, remainingColor(DebtState.SETTLED, isBelowZero = false, tone, error))
    }

    @Test fun anOpenOrOverdueSideKeepsItsSideColour() {
        assertEquals(tone, remainingColor(DebtState.OPEN, isBelowZero = false, tone, error))
        assertEquals(tone, remainingColor(DebtState.OVERDUE, isBelowZero = false, tone, error))
    }

    @Test fun anOverpaidSideKeepsTheErrorColour() {
        assertEquals(error, remainingColor(DebtState.OPEN, isBelowZero = true, tone, error))
    }
}
