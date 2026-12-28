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
}
