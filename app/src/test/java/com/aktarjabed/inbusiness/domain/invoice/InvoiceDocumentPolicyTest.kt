package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceDocumentPolicyTest {
    @Suppress("DEPRECATION")
    @Test fun enforcesTaxDocumentConsistency() {
        val seller = "29ABCDE1234F1ZW"
        assertEquals("TAX_INVOICE", InvoiceDocumentPolicy.resolve(null, seller, 5.0))
        assertEquals("BILL_OF_SUPPLY", InvoiceDocumentPolicy.resolve(null, null, 0.0))
        assertEquals("TAX_INVOICE", InvoiceDocumentPolicy.resolve("TAX_INVOICE", seller, 0.0))
        for (type in listOf("BILL_OF_SUPPLY", "CASH_MEMO", "UNKNOWN")) {
            assertTrue(runCatching { InvoiceDocumentPolicy.resolve(type, seller, 5.0) }.isFailure)
        }
        assertTrue(runCatching { InvoiceDocumentPolicy.resolve(null, null, 5.0) }.isFailure)
        assertTrue(runCatching { InvoiceDocumentPolicy.resolve("TAX_INVOICE", null, 0.0) }.isFailure)
        assertTrue(runCatching { InvoiceDocumentPolicy.resolve(null, seller, Double.NaN) }.isFailure)
    }

    @Test fun resolvesTypedDocumentsFromPaiseAndValidatesGstin() {
        val seller = "29ABCDE1234F1ZW"
        assertEquals(
            DocumentType.TAX_INVOICE,
            InvoiceDocumentPolicy.resolve(null, seller, 500L),
        )
        assertEquals(
            DocumentType.BILL_OF_SUPPLY,
            InvoiceDocumentPolicy.resolve(null, null, 0L),
        )
        assertEquals(
            DocumentType.CASH_MEMO,
            InvoiceDocumentPolicy.resolve(DocumentType.CASH_MEMO, null, 0L),
        )
        assertTrue(runCatching { InvoiceDocumentPolicy.resolve(null, "29ABCDE1234F1ZX", 0L) }.isFailure)
        assertTrue(runCatching { InvoiceDocumentPolicy.resolve(null, seller, -1L) }.isFailure)
        assertTrue(runCatching { InvoiceDocumentPolicy.resolve(DocumentType.BILL_OF_SUPPLY, seller, 1L) }.isFailure)
    }

    @Test fun enforcesCompositionDealerRules() {
        val seller = "29ABCDE1234F1ZW"
        assertEquals(
            DocumentType.BILL_OF_SUPPLY,
            InvoiceDocumentPolicy.resolve(null, seller, 0L, isCompositionDealer = true),
        )
        assertEquals(
            DocumentType.CASH_MEMO,
            InvoiceDocumentPolicy.resolve(DocumentType.CASH_MEMO, seller, 0L, isCompositionDealer = true),
        )
        assertTrue(
            runCatching {
                InvoiceDocumentPolicy.resolve(DocumentType.TAX_INVOICE, seller, 0L, isCompositionDealer = true)
            }.isFailure,
        )
        assertTrue(
            runCatching {
                InvoiceDocumentPolicy.resolve(DocumentType.BILL_OF_SUPPLY, seller, 1L, isCompositionDealer = true)
            }.isFailure,
        )
        assertTrue(
            runCatching {
                InvoiceDocumentPolicy.resolve(null, null, 0L, isCompositionDealer = true)
            }.isFailure,
        )
    }
}
