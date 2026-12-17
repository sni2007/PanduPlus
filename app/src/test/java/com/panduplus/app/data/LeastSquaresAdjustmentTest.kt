
package com.panduplus.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LeastSquaresAdjustmentTest {

    @Test
    fun linearAdjustmentCalculatesRedundancy() {

        val observations = listOf(
            LsaObservation("P1", doubleArrayOf(1.0, 0.0), 1.1),
            LsaObservation("P2", doubleArrayOf(1.0, 1.0), 2.9),
            LsaObservation("P3", doubleArrayOf(1.0, 2.0), 5.2),
            LsaObservation("P4", doubleArrayOf(1.0, 3.0), 6.8)
        )

        val result = LeastSquaresAdjustment.adjust(observations)

        assertEquals(1.09, result.adjustedParameters[0], 0.000001)
        assertEquals(1.94, result.adjustedParameters[1], 0.000001)

        assertEquals(2, result.degreesOfFreedom)

        assertEquals(
            2.0,
            result.redundancyNumbers.sum(),
            0.000001
        )

        assertEquals(0.3, result.redundancyNumbers[0], 0.000001)
        assertEquals(0.7, result.redundancyNumbers[1], 0.000001)

        assertTrue(result.varianceFactor >= 0.0)
    }

    @Test(expected = LsaException::class)
    fun rejectsInsufficientObservations() {

        LeastSquaresAdjustment.adjust(
            listOf(
                LsaObservation(
                    "P1",
                    doubleArrayOf(1.0, 0.0),
                    1.0
                ),
                LsaObservation(
                    "P2",
                    doubleArrayOf(1.0, 1.0),
                    2.0
                )
            )
        )
    }
}
