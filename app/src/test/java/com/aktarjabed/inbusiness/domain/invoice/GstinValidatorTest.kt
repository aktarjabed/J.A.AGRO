package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GstinValidatorTest {
    @Test fun acceptsValidChecksumAndNormalizesInput() {
        assertTrue(GstinValidator.isValid("29ABCDE1234F1ZW"))
        assertTrue(GstinValidator.isValid(" 29abcde1234f1zw "))
        assertEquals("29ABCDE1234F1ZW", GstinValidator.normalize(" 29abcde1234f1zw "))
    }

    @Test fun rejectsMalformedAndWrongChecksumValues() {
        assertFalse(GstinValidator.isValid(""))
        assertFalse(GstinValidator.isValid("29ABCDE1234F1ZX"))
        assertFalse(GstinValidator.isValid("29ABCDE1234F1Z"))
        assertFalse(GstinValidator.isValid("29ABCDE1234F1Z!"))
        assertFalse(GstinValidator.isValid("29ABCDE1234F0ZW"))
    }

    @Test fun extractsStateCodeFromValidGstin() {
        assertEquals("29", GstinValidator.stateCode("29ABCDE1234F1ZW"))
        assertEquals("29", GstinValidator.stateCode(" 29ABCDE1234F1ZW "))
        assertTrue(runCatching { GstinValidator.stateCode("29ABCDE1234F1ZX") }.isFailure)
    }

    @Test fun resolvesSupplyTypeFromStateCodes() {
        val seller = "29ABCDE1234F1ZW"
        assertEquals(GstSupplyType.INTRA_STATE, GstinValidator.supplyType(seller, "29"))
        assertEquals(GstSupplyType.INTER_STATE, GstinValidator.supplyType(seller, "07"))
        assertEquals(GstSupplyType.INTRA_STATE, GstinValidator.supplyType(null, "29"))
        assertTrue(runCatching { GstinValidator.supplyType(seller, "AB") }.isFailure)
        assertTrue(runCatching { GstinValidator.supplyType(seller, "290") }.isFailure)
    }
}
