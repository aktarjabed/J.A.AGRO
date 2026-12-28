package com.aktarjabed.inbusiness.domain.invoice

/**
 * Validates Indian GSTINs.
 *
 * A GSTIN is 15 characters: 2-digit state code, 10-character PAN, 1-digit entity number,
 * literal 'Z', and a Mod-36 check digit. Input is normalized by trimming and upper-casing.
 */
object GstinValidator {
    private val FORMAT = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")

    fun normalize(gstin: String): String = gstin.trim().uppercase()

    fun isValid(gstin: String): Boolean {
        val normalized = normalize(gstin)
        if (!FORMAT.matches(normalized)) return false
        return expectedCheckDigit(normalized.substring(0, 14)) == normalized[14]
    }

    fun requireValid(gstin: String): String {
        val normalized = normalize(gstin)
        require(isValid(normalized)) { "Invalid GSTIN" }
        return normalized
    }

    private fun expectedCheckDigit(first14: String): Char {
        var sum = 0
        for (index in first14.indices) {
            val value = charValue(first14[index])
            val weighted = value * if (index % 2 == 0) 1 else 2
            sum += weighted / 36 + weighted % 36
        }
        return valueToChar((36 - sum % 36) % 36)
    }

    private fun charValue(character: Char): Int = when (character) {
        in '0'..'9' -> character - '0'
        in 'A'..'Z' -> character - 'A' + 10
        else -> error("Unexpected GSTIN character")
    }

    private fun valueToChar(value: Int): Char =
        if (value < 10) '0' + value else 'A' + (value - 10)

    /** Two-digit state code from a validated GSTIN (e.g. `"29"` for Karnataka). */
    fun stateCode(gstin: String): String {
        val normalized = normalize(gstin)
        require(isValid(normalized)) { "Invalid GSTIN" }
        return normalized.substring(0, 2)
    }

    /**
     * Resolves the [GstSupplyType] by comparing the seller GSTIN state code with the
     * place-of-supply state code. Missing seller GSTIN or place-of-supply defaults to
     * INTRA_STATE; differing state codes resolve to INTER_STATE.
     */
    fun supplyType(sellerGstin: String?, placeOfSupplyStateCode: String): GstSupplyType {
        require(placeOfSupplyStateCode.length == 2 && placeOfSupplyStateCode.all { it in '0'..'9' }) {
            "Invalid place-of-supply state code"
        }
        val sellerState = sellerGstin?.let { stateCode(it) }
        return if (sellerState != null && sellerState != placeOfSupplyStateCode) {
            GstSupplyType.INTER_STATE
        } else {
            GstSupplyType.INTRA_STATE
        }
    }
}
