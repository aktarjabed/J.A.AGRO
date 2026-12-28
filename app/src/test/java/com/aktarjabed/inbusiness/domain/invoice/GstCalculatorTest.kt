package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GstCalculatorTest {
    @Test fun exclusiveIntraStateSplitsTaxWithRemainderInSgst() {
        val line = GstCalculator.calculateLine(
            amountPaise = 10_001L,
            rateBps = 500,
            mode = GstAmountMode.EXCLUSIVE,
            supplyType = GstSupplyType.INTRA_STATE,
        )
        assertEquals(10_001L, line.taxablePaise)
        assertEquals(500L, line.taxPaise)
        assertEquals(250L, line.cgstPaise)
        assertEquals(250L, line.sgstPaise)
        assertEquals(0L, line.igstPaise)
        assertEquals(10_501L, line.totalPaise)

        val oddTax = GstCalculator.calculateLine(15L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE)
        assertEquals(1L, oddTax.taxPaise)
        assertEquals(1L, oddTax.cgstPaise)
        assertEquals(0L, oddTax.sgstPaise)
        assertEquals(16L, oddTax.totalPaise)
    }

    @Test fun exclusiveInterStateUsesIgstOnly() {
        val line = GstCalculator.calculateLine(
            amountPaise = 12_345L,
            rateBps = 1800,
            mode = GstAmountMode.EXCLUSIVE,
            supplyType = GstSupplyType.INTER_STATE,
        )
        assertEquals(12_345L, line.taxablePaise)
        assertEquals(2_222L, line.taxPaise)
        assertEquals(0L, line.cgstPaise)
        assertEquals(0L, line.sgstPaise)
        assertEquals(2_222L, line.igstPaise)
        assertEquals(14_567L, line.totalPaise)
    }

    @Test fun inclusiveRoundingPreservesExactGrandTotal() {
        val line = GstCalculator.calculateLine(
            amountPaise = 10_000L,
            rateBps = 1800,
            mode = GstAmountMode.INCLUSIVE,
            supplyType = GstSupplyType.INTRA_STATE,
        )
        assertEquals(8_475L, line.taxablePaise)
        assertEquals(1_525L, line.taxPaise)
        assertEquals(10_000L, line.totalPaise)
        assertEquals(line.taxPaise, line.cgstPaise + line.sgstPaise + line.igstPaise + line.cessPaise)

        val zeroRate = GstCalculator.calculateLine(
            999L, 0, GstAmountMode.INCLUSIVE, GstSupplyType.INTER_STATE,
        )
        assertEquals(999L, zeroRate.taxablePaise)
        assertEquals(0L, zeroRate.taxPaise)
        assertEquals(999L, zeroRate.totalPaise)
    }

    @Test fun randomInclusiveAndExclusiveCasesConservePaise() {
        val random = Random(7)
        repeat(2000) {
            val amount = random.nextLong(0L, 10_000_000L)
            val rate = listOf(0, 25, 300, 500, 1200, 1800, 2800)[random.nextInt(7)]
            for (mode in GstAmountMode.values()) {
                for (supply in GstSupplyType.values()) {
                    val line = GstCalculator.calculateLine(amount, rate, mode, supply)
                    assertEquals(line.taxablePaise + line.taxPaise, line.totalPaise)
                    assertEquals(line.taxPaise, line.cgstPaise + line.sgstPaise + line.igstPaise + line.cessPaise)
                    when (supply) {
                        GstSupplyType.INTRA_STATE -> {
                            assertEquals(0L, line.igstPaise)
                            assertTrue(kotlin.math.abs(line.cgstPaise - line.sgstPaise) <= 1L)
                        }
                        GstSupplyType.INTER_STATE -> {
                            assertEquals(0L, line.cgstPaise)
                            assertEquals(0L, line.sgstPaise)
                            assertEquals(line.taxPaise, line.igstPaise + line.cessPaise)
                        }
                    }
                    when (mode) {
                        GstAmountMode.EXCLUSIVE -> assertEquals(amount, line.taxablePaise)
                        GstAmountMode.INCLUSIVE -> assertEquals(amount, line.totalPaise)
                    }
                }
            }
        }
    }

    @Test fun invoiceTotalsAggregateLinesExactly() {
        val first = GstCalculator.calculateLine(1_000L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE)
        val second = GstCalculator.calculateLine(2_360L, 1800, GstAmountMode.INCLUSIVE, GstSupplyType.INTRA_STATE)
        val totals = InvoiceTotals.aggregate(listOf(first, second))
        assertEquals(first.taxablePaise + second.taxablePaise, totals.taxablePaise)
        assertEquals(first.taxPaise + second.taxPaise, totals.taxPaise)
        assertEquals(first.cgstPaise + second.cgstPaise, totals.cgstPaise)
        assertEquals(first.sgstPaise + second.sgstPaise, totals.sgstPaise)
        assertEquals(first.igstPaise + second.igstPaise, totals.igstPaise)
        assertEquals(first.cessPaise + second.cessPaise, totals.cessPaise)
        assertEquals(first.totalPaise + second.totalPaise, totals.totalPaise)
    }

    @Test fun exclusiveCessIsSeparateFromGst() {
        val line = GstCalculator.calculateLine(
            amountPaise = 10_000L,
            rateBps = 1800,
            mode = GstAmountMode.EXCLUSIVE,
            supplyType = GstSupplyType.INTRA_STATE,
            cessRateBps = 1000,
        )
        assertEquals(1800L, line.cgstPaise + line.sgstPaise)
        assertEquals(1000L, line.cessPaise)
        assertEquals(2800L, line.taxPaise)
        assertEquals(2800L, line.cgstPaise + line.sgstPaise + line.igstPaise + line.cessPaise)
        assertEquals(12_800L, line.totalPaise)
    }

    @Test fun inclusiveCessBackCalculatesTaxableValue() {
        val line = GstCalculator.calculateLine(
            amountPaise = 11_200L,
            rateBps = 1800,
            mode = GstAmountMode.INCLUSIVE,
            supplyType = GstSupplyType.INTER_STATE,
            cessRateBps = 1000,
        )
        assertEquals(8_750L, line.taxablePaise)
        assertEquals(2_450L, line.taxPaise)
        assertEquals(11_200L, line.totalPaise)
        assertEquals(0L, line.cessPaise) // cess not applied on inclusive mode
    }

    @Test fun rejectsOutOfRangeCessRate() {
        assertTrue(runCatching { GstCalculator.calculateLine(100L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE, 10_001) }.isFailure)
    }

    @Test fun rejectsNonFiniteOrOutOfRangeInputs() {
        assertTrue(runCatching { GstCalculator.calculateLine(-1L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE) }.isFailure)
        assertTrue(runCatching { GstCalculator.calculateLine(100L, -1, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE) }.isFailure)
        assertTrue(runCatching { GstCalculator.calculateLine(100L, 10_001, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE) }.isFailure)
    }
}
