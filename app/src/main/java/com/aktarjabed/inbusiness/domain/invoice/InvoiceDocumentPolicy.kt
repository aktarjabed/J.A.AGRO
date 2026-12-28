package com.aktarjabed.inbusiness.domain.invoice

import java.math.BigDecimal
import java.math.RoundingMode

enum class DocumentType {
    TAX_INVOICE,
    BILL_OF_SUPPLY,
    CASH_MEMO;

    companion object {
        fun parse(raw: String): DocumentType =
            values().firstOrNull { it.name == raw }
                ?: throw IllegalArgumentException("Invalid document type")
    }
}

object InvoiceDocumentPolicy {
    fun resolve(
        requested: DocumentType?,
        sellerGstin: String?,
        taxPaise: Long,
        isCompositionDealer: Boolean = false,
    ): DocumentType {
        require(taxPaise >= 0L) { "Invalid tax amount" }
        val registered = !sellerGstin.isNullOrBlank()
        if (registered) GstinValidator.requireValid(sellerGstin)
        require(registered || taxPaise == 0L) { "GST cannot be collected without a seller GSTIN" }
        if (isCompositionDealer) {
            require(registered) { "Composition dealer requires seller GSTIN" }
            require(taxPaise == 0L) { "Composition dealer cannot collect GST" }
            val type = requested ?: DocumentType.BILL_OF_SUPPLY
            require(type != DocumentType.TAX_INVOICE) { "Composition dealer cannot issue a tax invoice" }
            return type
        }
        val type = requested ?: if (registered && taxPaise > 0L) {
            DocumentType.TAX_INVOICE
        } else {
            DocumentType.BILL_OF_SUPPLY
        }
        require(type != DocumentType.TAX_INVOICE || registered) { "Tax invoice requires seller GSTIN" }
        require(taxPaise == 0L || type == DocumentType.TAX_INVOICE) { "Taxable supplies require a tax invoice" }
        return type
    }

    @Deprecated("Use resolve(DocumentType?, String?, Long) with integer paise")
    fun resolve(requested: String?, sellerGstin: String?, taxAmount: Double): String {
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Invalid tax amount" }
        val taxPaise = BigDecimal.valueOf(taxAmount)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        val type = requested?.let { DocumentType.parse(it) }
        return resolve(type, sellerGstin, taxPaise).name
    }
}
