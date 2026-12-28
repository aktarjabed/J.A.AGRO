package com.aktarjabed.inbusiness.domain.invoice

/**
 * One invoice line input for [InvoiceCalculator.compute].
 *
 * [amountPaise] is the entered line amount: taxable value for [GstAmountMode.EXCLUSIVE]
 * and tax-inclusive grand total for [GstAmountMode.INCLUSIVE].
 */
data class InvoiceLineInput(
    val description: String,
    val hsn: String,
    val uqc: String,
    val quantityMilli: Long,
    val amountPaise: Long,
    val rateBps: Int,
    val mode: GstAmountMode,
) {
    init {
        require(description.isNotBlank()) { "Description is required" }
        require(quantityMilli >= 0L) { "Quantity must be non-negative" }
        require(amountPaise >= 0L) { "Amount must be non-negative" }
        require(rateBps in 0..GstCalculator.MAX_RATE_BPS) { "GST rate out of bounds" }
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
    val grandTotalPaise: Long,
    val hsnSummary: List<HsnSummaryRow>,
) {
    init {
        require(discountAllocation.size == lines.size) {
            "Discount allocation must cover every line"
        }
        require(taxablePaise + taxPaise == grandTotalPaise) {
            "Grand total must equal taxable value plus tax"
        }
        require(taxPaise == cgstPaise + sgstPaise + igstPaise) {
            "Tax split must equal total tax"
        }
    }
}

/**
 * Domain facade wiring discount allocation, GST calculation, HSN aggregation and document
 * policy into one deterministic invoice calculation.
 *
 * Discount is allocated against each line's taxable value and subtracted before tax, so
 * EXCLUSIVE and INCLUSIVE lines are both reduced at the taxable-value layer and tax is
 * recomputed on the adjusted amounts.
 */
object InvoiceCalculator {
    fun compute(input: InvoiceCalculationInput): InvoiceCalculationResult {
        val supplyType = input.placeOfSupplyStateCode?.let {
            GstinValidator.supplyType(input.sellerGstin, it)
        } ?: GstSupplyType.INTRA_STATE

        // First pass: calculate each line as entered to surface its taxable value.
        val calculated = input.lines.map { line ->
            GstCalculator.calculateLine(line.amountPaise, line.rateBps, line.mode, supplyType)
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
            calculated.zip(discountAllocation).map { (line, allocated) ->
                val discountedTaxable = (line.taxablePaise - allocated).coerceAtLeast(0L)
                GstCalculator.calculateLine(discountedTaxable, line.rateBps, GstAmountMode.EXCLUSIVE, supplyType)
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

        return InvoiceCalculationResult(
            documentType = documentType,
            lines = adjustedLines,
            discountAllocation = discountAllocation,
            taxablePaise = totals.taxablePaise,
            taxPaise = totals.taxPaise,
            cgstPaise = totals.cgstPaise,
            sgstPaise = totals.sgstPaise,
            igstPaise = totals.igstPaise,
            grandTotalPaise = totals.totalPaise,
            hsnSummary = hsnSummary,
        )
    }
}
