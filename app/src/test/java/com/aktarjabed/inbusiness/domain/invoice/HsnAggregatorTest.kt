package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HsnAggregatorTest {
    private fun line(amountPaise: Long, rateBps: Int, supply: GstSupplyType) =
        GstCalculator.calculateLine(amountPaise, rateBps, GstAmountMode.EXCLUSIVE, supply)

    @Test fun groupsByHsnUqcAndRateAndSortsDeterministically() {
        val entries = listOf(
            HsnEntry("31051000", "KGS", 500, 1_500L, line(10_000L, 500, GstSupplyType.INTRA_STATE)),
            HsnEntry("10063090", "KGS", 0, 2_000L, line(5_000L, 0, GstSupplyType.INTRA_STATE)),
            HsnEntry("31051000", "KGS", 500, 500L, line(2_500L, 500, GstSupplyType.INTRA_STATE)),
            HsnEntry("31051000", "KGS", 1200, 1_000L, line(1_000L, 1200, GstSupplyType.INTER_STATE)),
        )
        val summary = HsnAggregator.summarize(entries)
        assertEquals(3, summary.size)
        assertEquals("10063090", summary[0].hsn)
        assertEquals("31051000", summary[1].hsn)
        assertEquals(500, summary[1].rateBps)
        assertEquals(2_000L, summary[1].quantityMilli)
        assertEquals(12_500L, summary[1].taxablePaise)
        assertEquals(625L, summary[1].taxPaise)
        assertEquals(313L, summary[1].cgstPaise)
        assertEquals(312L, summary[1].sgstPaise)
        assertEquals(13_125L, summary[1].totalPaise)
        assertEquals(1200, summary[2].rateBps)
        assertEquals(120L, summary[2].igstPaise)
        assertEquals(0L, summary[2].cessPaise)
        assertEquals(1_120L, summary[2].totalPaise)
    }

    @Test fun aggregatesCessPaiseAcrossLines() {
        val entries = listOf(
            HsnEntry("31051000", "KGS", 500, 1_000L, GstCalculator.calculateLine(10_000L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE, 1000)),
            HsnEntry("31051000", "KGS", 500, 500L, GstCalculator.calculateLine(2_500L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE, 1000)),
        )
        val summary = HsnAggregator.summarize(entries)
        assertEquals(1, summary.size)
        assertEquals(12_500L, summary[0].taxablePaise)
        assertEquals(1_875L, summary[0].taxPaise)
        assertEquals(313L, summary[0].cgstPaise)
        assertEquals(312L, summary[0].sgstPaise)
        assertEquals(0L, summary[0].igstPaise)
        assertEquals(1_250L, summary[0].cessPaise)
        assertEquals(14_375L, summary[0].totalPaise)
    }

    @Test fun normalizesUqcCaseAndWhitespaceForGrouping() {
        val line = line(1_000L, 500, GstSupplyType.INTRA_STATE)
        val entries = listOf(
            HsnEntry("31051000", " KGs ", 500, 1_000L, line),
            HsnEntry("31051000", "kgs", 500, 500L, line),
            HsnEntry("31051000", "KGS", 500, 250L, line),
        )
        val summary = HsnAggregator.summarize(entries)
        assertEquals(1, summary.size)
        assertEquals("KGS", summary[0].uqc)
        assertEquals(1_750L, summary[0].quantityMilli)
    }

    @Test fun validatesEntryShapeAndRateConsistency() {
        val line = line(1_000L, 500, GstSupplyType.INTRA_STATE)
        assertTrue(runCatching { HsnEntry("123", "KGS", 500, 1L, line) }.isFailure)
        assertTrue(runCatching { HsnEntry("12345678", "KGS", 500, -1L, line) }.isFailure)
        assertTrue(runCatching { HsnEntry("12345678", " ", 500, 1L, line) }.isFailure)
        assertTrue(runCatching { HsnEntry("12345678", "KGS", 1200, 1L, line) }.isFailure)
    }
}
