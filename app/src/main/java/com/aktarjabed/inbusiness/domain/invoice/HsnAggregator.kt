package com.aktarjabed.inbusiness.domain.invoice

/** One invoice line tagged with the HSN/SAC classification needed for tax summaries. */
data class HsnEntry(
    val hsn: String,
    val uqc: String,
    val rateBps: Int,
    val quantityMilli: Long,
    val line: GstLine,
) {
    init {
        require(hsn.length in 4..8 && hsn.all { it in '0'..'9' }) {
            "HSN/SAC must be 4 to 8 digits"
        }
        require(uqc.trim().isNotBlank()) { "UQC is required" }
        require(quantityMilli >= 0L) { "Quantity must be non-negative" }
        require(rateBps in 0..GstCalculator.MAX_RATE_BPS) { "GST rate out of bounds" }
        require(line.rateBps == rateBps) { "HSN entry rate must match line rate" }
    }
}

data class HsnSummaryRow(
    val hsn: String,
    val uqc: String,
    val rateBps: Int,
    val quantityMilli: Long,
    val taxablePaise: Long,
    val taxPaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val cessPaise: Long,
    val totalPaise: Long,
)

object HsnAggregator {
    private fun normalizedUqc(uqc: String) = uqc.trim().uppercase()

    fun summarize(entries: List<HsnEntry>): List<HsnSummaryRow> =
        entries.groupBy { Triple(it.hsn, normalizedUqc(it.uqc), it.rateBps) }
            .map { (key, items) ->
                var quantity = 0L
                var taxable = 0L
                var tax = 0L
                var cgst = 0L
                var sgst = 0L
                var igst = 0L
                var cess = 0L
                var total = 0L
                for (item in items) {
                    quantity = Math.addExact(quantity, item.quantityMilli)
                    taxable = Math.addExact(taxable, item.line.taxablePaise)
                    tax = Math.addExact(tax, item.line.taxPaise)
                    cgst = Math.addExact(cgst, item.line.cgstPaise)
                    sgst = Math.addExact(sgst, item.line.sgstPaise)
                    igst = Math.addExact(igst, item.line.igstPaise)
                    cess = Math.addExact(cess, item.line.cessPaise)
                    total = Math.addExact(total, item.line.totalPaise)
                }
                HsnSummaryRow(
                    hsn = key.first,
                    uqc = key.second,
                    rateBps = key.third,
                    quantityMilli = quantity,
                    taxablePaise = taxable,
                    taxPaise = tax,
                    cgstPaise = cgst,
                    sgstPaise = sgst,
                    igstPaise = igst,
                    cessPaise = cess,
                    totalPaise = total,
                )
            }
            .sortedWith(compareBy({ it.hsn }, { it.uqc }, { it.rateBps }))
}
