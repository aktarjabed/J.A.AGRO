package com.aktarjabed.inbusiness.domain.invoice

/**
 * One invoice line input for [InvoiceCalculator.compute].
 *
 * [amountPaise] is the entered line amount: taxable value for [GstAmountMode.EXCLUSIVE]
 * and tax-inclusive grand total for [GstAmountMode.INCLUSIVE].
 *
 * [cessRateBps] optionally applies GST compensation cess on the taxable value (basis points).
 */
data class InvoiceLineInput(
    val description: String,
    val hsn: String,
    val uqc: String,
    val quantityMilli: Long,
    val amountPaise: Long,
    val rateBps: Int,
    val mode: GstAmountMode,
    val cessRateBps: Int = 0,
) {
    init {
        require(description.isNotBlank()) { "Description is required" }
        require(quantityMilli >= 0L) { "Quantity must be non-negative" }
        require(amountPaise >= 0L) { "Amount must be non-negative" }
        require(rateBps in 0..GstCalculator.MAX_RATE_BPS) { "GST rate out of bounds" }
        require(cessRateBps in 0..GstCalculator.MAX_RATE_BPS) { "Cess rate out of bounds" }
    }
}

/** Complete input for one invoice calculation. */
data class InvoiceCalculationInput(
    val lines: List<InvoiceLineInput>,
    val discountRequestedPaise: Long,
    val sellerGstin: String?,
    val placeOfSupplyStateCode: String?,
    val requestedDocumentType: DocumentType?,
    val isCompositionDealer: Boolean,
    val roundOffPaise: Long = 0L,
) {
    init {
        require(lines.isNotEmpty()) { "At least one invoice line is required" }
        require(discountRequestedPaise >= 0L) { "Discount must be non-negative" }
    }
}

/** Authoritative result of one invoice calculation, exact to the paise. */
data class InvoiceCalculationResult(
    val documentType: DocumentType,
    val lines: List<GstLine>,
    val discountAllocation: List<Long>,
    val taxablePaise: Long,
    val taxPaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val cessPaise: Long,
    val roundOffPaise: Long,
    val grandTotalPaise: Long,
    val hsnSummary: List<HsnSummaryRow>,
) {
    init {
        require(discountAllocation.size == lines.size) {
            "Discount allocation must cover every line"
        }
        require(grandTotalPaise == taxablePaise + taxPaise + roundOffPaise) {
            "Grand total must equal taxable value plus tax plus round-off"
        }
        require(taxPaise == cgstPaise + sgstPaise + igstPaise + cessPaise) {
            "Tax split must equal total tax including cess"
        }
    }
}

/**
 * Domain facade wiring discount allocation, GST calculation, HSN aggregation and document
 * policy into one deterministic invoice calculation.
 *
 * Discount is allocated against each line's taxable value and subtracted before tax, so
 * EXCLUSIVE and INCLUSIVE lines are both reduced at the taxable-value layer and tax is
 * recomputed on the adjusted amounts. GST compensation cess and optional round-off are
 * applied on top.
 */
object InvoiceCalculator {
    fun compute(input: InvoiceCalculationInput): InvoiceCalculationResult {
        val supplyType = input.placeOfSupplyStateCode?.let {
            GstinValidator.supplyType(input.sellerGstin, it)
        } ?: GstSupplyType.INTRA_STATE

        // First pass: calculate each line as entered to surface its taxable value.
        val calculated = input.lines.map { line ->
            GstCalculator.calculateLine(
                amountPaise = line.amountPaise,
                rateBps = line.rateBps,
                mode = line.mode,
                supplyType = supplyType,
                cessRateBps = line.cessRateBps,
            )
        }

        // Allocate the bill-wide discount against per-line taxable values.
        val taxableValues = calculated.map { it.taxablePaise }
        val discountAllocation =
            DiscountAllocator.allocate(taxableValues, input.discountRequestedPaise)

        // Second pass: recompute each line on its discounted taxable value (EXCLUSIVE basis).
        // With no discount, reuse the first-pass lines to avoid inclusive round-trip drift.
        val adjustedLines = if (input.discountRequestedPaise == 0L) {
            calculated
        } else {
            input.lines.indices.map { i ->
                val lineInput = input.lines[i]
                val gstLine = calculated[i]
                val allocated = discountAllocation[i]
                val discountedTaxable = (gstLine.taxablePaise - allocated).coerceAtLeast(0L)
                GstCalculator.calculateLine(
                    amountPaise = discountedTaxable,
                    rateBps = lineInput.rateBps,
                    mode = GstAmountMode.EXCLUSIVE,
                    supplyType = supplyType,
                    cessRateBps = lineInput.cessRateBps,
                )
            }
        }

        val totals = InvoiceTotals.aggregate(adjustedLines)

        val hsnEntries = input.lines.zip(adjustedLines).map { (line, gstLine) ->
            HsnEntry(line.hsn, line.uqc, line.rateBps, line.quantityMilli, gstLine)
        }
        val hsnSummary = HsnAggregator.summarize(hsnEntries)

        val documentType = InvoiceDocumentPolicy.resolve(
            input.requestedDocumentType,
            input.sellerGstin,
            totals.taxPaise,
            input.isCompositionDealer,
        )

        val grandTotalPaise = totals.totalPaise + input.roundOffPaise

        return InvoiceCalculationResult(
            documentType = documentType,
            lines = adjustedLines,
            discountAllocation = discountAllocation,
            taxablePaise = totals.taxablePaise,
            taxPaise = totals.taxPaise,
            cgstPaise = totals.cgstPaise,
            sgstPaise = totals.sgstPaise,
            igstPaise = totals.igstPaise,
            cessPaise = totals.cessPaise,
            roundOffPaise = input.roundOffPaise,
            grandTotalPaise = grandTotalPaise,
            hsnSummary = hsnSummary,
        )
    }

    /**
     * Computes round-off to the nearest unit (e.g. nearest rupee = 100 paise) so that
     * callers can pass a computed `roundOffPaise` into [InvoiceCalculationInput].
     */
    fun roundOffToNearest(computedTotalPaise: Long, nearestUnitPaise: Long = 100L): Long {
        require(nearestUnitPaise > 0L) { "Rounding unit must be positive" }
        val remainder = computedTotalPaise % nearestUnitPaise
        val half = nearestUnitPaise / 2
        return when {
            remainder >= half -> nearestUnitPaise - remainder
            remainder <= -half -> -nearestUnitPaise - remainder
            else -> -remainder
        }
    }
}
