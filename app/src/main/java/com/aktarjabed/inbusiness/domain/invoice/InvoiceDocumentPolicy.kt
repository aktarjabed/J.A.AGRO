package com.aktarjabed.inbusiness.domain.invoice

object InvoiceDocumentPolicy {
    fun resolve(requested: String?, sellerGstin: String?, taxAmount: Double): String {
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Invalid tax amount" }
        val registered = !sellerGstin.isNullOrBlank()
        require(registered || taxAmount == 0.0) { "GST cannot be collected without a seller GSTIN" }
        val type = requested ?: if (registered && taxAmount > 0.0) "TAX_INVOICE" else "BILL_OF_SUPPLY"
        require(type in setOf("TAX_INVOICE", "BILL_OF_SUPPLY", "CASH_MEMO")) { "Invalid document type" }
        require(type != "TAX_INVOICE" || registered) { "Tax invoice requires seller GSTIN" }
        require(taxAmount == 0.0 || type == "TAX_INVOICE") { "Taxable supplies require a tax invoice" }
        return type
    }
}
