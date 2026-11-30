package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceDocumentPolicyTest {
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
}
