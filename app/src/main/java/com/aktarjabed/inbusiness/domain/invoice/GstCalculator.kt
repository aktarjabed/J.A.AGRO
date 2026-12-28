package com.aktarjabed.inbusiness.domain.invoice

import java.math.BigDecimal
import java.math.RoundingMode

enum class GstSupplyType {
    INTRA_STATE,
    INTER_STATE,
}

enum class GstAmountMode {
    EXCLUSIVE,
    INCLUSIVE,
}

/**
 * Result of one invoice line calculation in integer paise.
 *
 * [amountPaise] is the caller-entered line amount: taxable value for [GstAmountMode.EXCLUSIVE]
 * and tax-inclusive total for [GstAmountMode.INCLUSIVE].
 */
data class GstLine(
    val amountPaise: Long,
    val rateBps: Int,
    val mode: GstAmountMode,
    val supplyType: GstSupplyType,
    val taxablePaise: Long,
    val taxPaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val totalPaise: Long,
) {
    init {
        require(amountPaise >= 0L && taxablePaise >= 0L && taxPaise >= 0L) { "Amounts must be non-negative" }
        require(cgstPaise >= 0L && sgstPaise >= 0L && igstPaise >= 0L) { "Tax splits must be non-negative" }
        require(rateBps in 0..GstCalculator.MAX_RATE_BPS) { "GST rate out of bounds" }
        require(taxPaise == Math.addExact(cgstPaise, Math.addExact(sgstPaise, igstPaise))) {
            "Tax split must equal total tax"
        }
        require(totalPaise == Math.addExact(taxablePaise, taxPaise)) {
            "Total must equal taxable value plus tax"
        }
        require(supplyType == GstSupplyType.INTER_STATE || igstPaise == 0L) {
            "Intra-state supply must have zero IGST"
        }
        require(supplyType == GstSupplyType.INTRA_STATE || (cgstPaise == 0L && sgstPaise == 0L)) {
            "Inter-state supply must have zero CGST and SGST"
        }
        when (mode) {
            GstAmountMode.EXCLUSIVE -> require(amountPaise == taxablePaise) {
                "Exclusive amount must equal taxable value"
            }
            GstAmountMode.INCLUSIVE -> require(amountPaise == totalPaise) {
                "Inclusive amount must equal grand total"
            }
        }
    }
}

object GstCalculator {
    const val MAX_RATE_BPS = 10_000
    private const val BPS_DENOMINATOR = 10_000L

    /**
     * Calculates GST for one line using integer paise and basis-point rates (500 = 5%).
     *
     * Tax is rounded HALF_UP. Intra-state tax is split into CGST and SGST using HALF_UP
     * for CGST and assigning the remainder to SGST so their sum always equals total tax.
     */
    fun calculateLine(
        amountPaise: Long,
        rateBps: Int,
        mode: GstAmountMode,
        supplyType: GstSupplyType,
    ): GstLine {
        require(amountPaise >= 0L) { "Amount must be non-negative" }
        require(rateBps in 0..MAX_RATE_BPS) { "GST rate out of bounds" }

        val taxablePaise = when (mode) {
            GstAmountMode.EXCLUSIVE -> amountPaise
            GstAmountMode.INCLUSIVE -> if (rateBps == 0) {
                amountPaise
            } else {
                BigDecimal.valueOf(amountPaise)
                    .multiply(BigDecimal.valueOf(BPS_DENOMINATOR))
                    .divide(BigDecimal.valueOf(BPS_DENOMINATOR + rateBps), 0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
        }
        val taxPaise = when (mode) {
            GstAmountMode.EXCLUSIVE -> BigDecimal.valueOf(amountPaise)
                .multiply(BigDecimal.valueOf(rateBps.toLong()))
                .divide(BigDecimal.valueOf(BPS_DENOMINATOR), 0, RoundingMode.HALF_UP)
                .longValueExact()
            GstAmountMode.INCLUSIVE -> amountPaise - taxablePaise
        }
        val totalPaise = when (mode) {
            GstAmountMode.EXCLUSIVE -> Math.addExact(amountPaise, taxPaise)
            GstAmountMode.INCLUSIVE -> amountPaise
        }
        val cgstPaise: Long
        val sgstPaise: Long
        val igstPaise: Long
        when (supplyType) {
            GstSupplyType.INTRA_STATE -> {
                cgstPaise = BigDecimal.valueOf(taxPaise)
                    .divide(BigDecimal.valueOf(2L), 0, RoundingMode.HALF_UP)
                    .longValueExact()
                sgstPaise = taxPaise - cgstPaise
                igstPaise = 0L
            }
            GstSupplyType.INTER_STATE -> {
                cgstPaise = 0L
                sgstPaise = 0L
                igstPaise = taxPaise
            }
        }
        return GstLine(
            amountPaise = amountPaise,
            rateBps = rateBps,
            mode = mode,
            supplyType = supplyType,
            taxablePaise = taxablePaise,
            taxPaise = taxPaise,
            cgstPaise = cgstPaise,
            sgstPaise = sgstPaise,
            igstPaise = igstPaise,
            totalPaise = totalPaise,
        )
    }
}

data class InvoiceTaxTotals(
    val taxablePaise: Long,
    val taxPaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val totalPaise: Long,
) {
    init {
        require(taxPaise == Math.addExact(cgstPaise, Math.addExact(sgstPaise, igstPaise))) {
            "Tax split must equal total tax"
        }
        require(totalPaise == Math.addExact(taxablePaise, taxPaise)) {
            "Total must equal taxable value plus tax"
        }
    }
}

object InvoiceTotals {
    fun aggregate(lines: List<GstLine>): InvoiceTaxTotals {
        var taxable = 0L
        var tax = 0L
        var cgst = 0L
        var sgst = 0L
        var igst = 0L
        var total = 0L
        for (line in lines) {
            taxable = Math.addExact(taxable, line.taxablePaise)
            tax = Math.addExact(tax, line.taxPaise)
            cgst = Math.addExact(cgst, line.cgstPaise)
            sgst = Math.addExact(sgst, line.sgstPaise)
            igst = Math.addExact(igst, line.igstPaise)
            total = Math.addExact(total, line.totalPaise)
        }
        return InvoiceTaxTotals(taxable, tax, cgst, sgst, igst, total)
    }
}
