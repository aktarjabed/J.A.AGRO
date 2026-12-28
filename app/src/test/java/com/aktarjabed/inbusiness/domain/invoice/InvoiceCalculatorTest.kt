package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceCalculatorTest {
    private val seller = "29ABCDE1234F1ZW"

    private fun line(amountPaise: Long, rateBps: Int, mode: GstAmountMode = GstAmountMode.EXCLUSIVE) =
        InvoiceLineInput("Agro input", "31051000", "KGS", 1_000L, amountPaise, rateBps, mode)

    @Test fun exclusiveLinesWithDiscountComputeExactTotals() {
        val input = InvoiceCalculationInput(
            lines = listOf(line(10_000L, 500), line(5_000L, 1800)),
            discountRequestedPaise = 1_000L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "29",
            requestedDocumentType = null,
            isCompositionDealer = false,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(DocumentType.TAX_INVOICE, result.documentType)
        assertEquals(result.lines.map { it.taxablePaise }.sum(), result.taxablePaise)
        assertEquals(result.lines.map { it.taxPaise }.sum(), result.taxPaise)
        assertEquals(result.taxablePaise + result.taxPaise, result.grandTotalPaise)
        assertEquals(result.lines.map { it.cessPaise }.sum(), result.cessPaise)
        assertEquals(result.discountAllocation.sum(), input.discountRequestedPaise.coerceAtMost(15_000L))
        assertTrue(result.discountAllocation.zip(result.lines).all { (d, l) -> d in 0L..l.taxablePaise })
    }

    @Test fun inclusiveLinesComputeGrandTotalMatchingInput() {
        val input = InvoiceCalculationInput(
            lines = listOf(line(10_000L, 1800, GstAmountMode.INCLUSIVE)),
            discountRequestedPaise = 0L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "29",
            requestedDocumentType = null,
            isCompositionDealer = false,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(10_000L, result.grandTotalPaise)
        assertEquals(10_000L, result.lines[0].totalPaise)
    }

    @Test fun interStateSupplyUsesIgstOnly() {
        val input = InvoiceCalculationInput(
            lines = listOf(line(12_345L, 1800)),
            discountRequestedPaise = 0L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "07",
            requestedDocumentType = null,
            isCompositionDealer = false,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(result.lines[0].igstPaise, result.igstPaise)
        assertEquals(0L, result.cgstPaise)
        assertEquals(0L, result.sgstPaise)
    }

    @Test fun compositionDealerDefaultsToBillOfSupplyAndRejectsTax() {
        val input = InvoiceCalculationInput(
            lines = listOf(line(10_000L, 0)),
            discountRequestedPaise = 0L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "29",
            requestedDocumentType = null,
            isCompositionDealer = true,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(DocumentType.BILL_OF_SUPPLY, result.documentType)
        assertEquals(0L, result.taxPaise)
    }

    @Test fun hsnSummaryMatchesLineTotals() {
        val input = InvoiceCalculationInput(
            lines = listOf(
                line(10_000L, 500),
                InvoiceLineInput("Second input", "31051000", "KGS", 500L, 2_500L, 500, GstAmountMode.EXCLUSIVE),
            ),
            discountRequestedPaise = 0L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "29",
            requestedDocumentType = null,
            isCompositionDealer = false,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(1, result.hsnSummary.size)
        assertEquals("31051000", result.hsnSummary[0].hsn)
        assertEquals(1_500L, result.hsnSummary[0].quantityMilli)
        assertEquals(0L, result.hsnSummary[0].cessPaise)
        assertEquals(result.hsnSummary[0].taxablePaise + result.hsnSummary[0].taxPaise, result.hsnSummary[0].totalPaise)
    }

    @Test fun cessLinesAggregateIntoResult() {
        val input = InvoiceCalculationInput(
            lines = listOf(
                InvoiceLineInput("Cess item", "31051000", "KGS", 1_000L, 10_000L, 500, GstAmountMode.EXCLUSIVE, 1000),
            ),
            discountRequestedPaise = 0L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "29",
            requestedDocumentType = null,
            isCompositionDealer = false,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(1000L, result.lines[0].cessPaise)
        assertEquals(1000L, result.cessPaise)
        assertEquals(11_500L, result.grandTotalPaise)
    }

    @Test fun roundOffAdjustsGrandTotal() {
        val input = InvoiceCalculationInput(
            lines = listOf(line(10_000L, 1800, GstAmountMode.INCLUSIVE)),
            discountRequestedPaise = 0L,
            sellerGstin = seller,
            placeOfSupplyStateCode = "29",
            requestedDocumentType = null,
            isCompositionDealer = false,
            roundOffPaise = 1L,
        )
        val result = InvoiceCalculator.compute(input)
        assertEquals(10_001L, result.grandTotalPaise)
        assertEquals(1L, result.roundOffPaise)
    }

    @Test fun roundOffToNearestHelperWorks() {
        assertEquals(0L, InvoiceCalculator.roundOffToNearest(10_000L, 100L))
        assertEquals(50L, InvoiceCalculator.roundOffToNearest(10_050L, 100L))
        assertEquals(50L, InvoiceCalculator.roundOffToNearest(9_950L, 100L))
        assertEquals(-23L, InvoiceCalculator.roundOffToNearest(10_023L, 100L))
    }

    @Test fun rejectsEmptyLinesAndInvalidStateCode() {
        assertTrue(
            runCatching {
                InvoiceCalculator.compute(
                    InvoiceCalculationInput(
                        lines = emptyList(),
                        discountRequestedPaise = 0L,
                        sellerGstin = seller,
                        placeOfSupplyStateCode = "29",
                        requestedDocumentType = null,
                        isCompositionDealer = false,
                    ),
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                InvoiceCalculator.compute(
                    InvoiceCalculationInput(
                        lines = listOf(line(1_000L, 500)),
                        discountRequestedPaise = 0L,
                        sellerGstin = seller,
                        placeOfSupplyStateCode = "AB",
                        requestedDocumentType = null,
                        isCompositionDealer = false,
                    ),
                )
            }.isFailure,
        )
    }
}
