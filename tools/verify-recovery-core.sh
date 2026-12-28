#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=app/src/main/java/com/aktarjabed/inbusiness/domain/invoice
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/Main.kt" <<'KT'
import com.aktarjabed.inbusiness.domain.invoice.DiscountAllocator
import com.aktarjabed.inbusiness.domain.invoice.DocumentType
import com.aktarjabed.inbusiness.domain.invoice.GstAmountMode
import com.aktarjabed.inbusiness.domain.invoice.GstCalculator
import com.aktarjabed.inbusiness.domain.invoice.GstSupplyType
import com.aktarjabed.inbusiness.domain.invoice.GstinValidator
import com.aktarjabed.inbusiness.domain.invoice.HsnAggregator
import com.aktarjabed.inbusiness.domain.invoice.HsnEntry
import com.aktarjabed.inbusiness.domain.invoice.InvoiceDocumentPolicy
import com.aktarjabed.inbusiness.domain.invoice.InvoiceTotals
import java.math.BigDecimal
import kotlin.random.Random
fun main() {
    val random = Random(42)
    repeat(10000) {
        val gross = List(random.nextInt(1, 50)) { random.nextLong(0L, 1000000L) }
        val discount = random.nextLong(0L, gross.sum() + 100L)
        val allocation = DiscountAllocator.allocate(gross, discount)
        check(allocation.sum() == minOf(discount, gross.sum()))
        check(allocation.zip(gross).all { (a, g) -> a in 0L..g })
    }
    check(DiscountAllocator.allocate(listOf(100L, 100L, 100L, 100L), 2L).sum() == 2L)
    check(DiscountAllocator.grossPaise(BigDecimal("123.45"), BigDecimal("10.005")) == 123512L)
    val seller = "29ABCDE1234F1ZW"
    check(GstinValidator.isValid(seller))
    check(!GstinValidator.isValid("29ABCDE1234F1ZX"))
    check(InvoiceDocumentPolicy.resolve(null, seller, 5.0) == "TAX_INVOICE")
    check(InvoiceDocumentPolicy.resolve(null, null, 0.0) == "BILL_OF_SUPPLY")
    check(InvoiceDocumentPolicy.resolve("TAX_INVOICE", seller, 0.0) == "TAX_INVOICE")
    check(InvoiceDocumentPolicy.resolve(null, seller, 500L) == DocumentType.TAX_INVOICE)
    for (type in listOf("BILL_OF_SUPPLY", "CASH_MEMO", "UNKNOWN")) {
        check(runCatching { InvoiceDocumentPolicy.resolve(type, seller, 5.0) }.isFailure)
    }
    check(runCatching { InvoiceDocumentPolicy.resolve(null, null, 5.0) }.isFailure)
    check(runCatching { InvoiceDocumentPolicy.resolve("TAX_INVOICE", null, 0.0) }.isFailure)
    check(runCatching { InvoiceDocumentPolicy.resolve(null, seller, Double.NaN) }.isFailure)
    check(runCatching { InvoiceDocumentPolicy.resolve(null, "29ABCDE1234F1ZX", 0L) }.isFailure)
    check(InvoiceDocumentPolicy.resolve(null, seller, 0L, isCompositionDealer = true) == DocumentType.BILL_OF_SUPPLY)
    check(runCatching { InvoiceDocumentPolicy.resolve(DocumentType.TAX_INVOICE, seller, 0L, isCompositionDealer = true) }.isFailure)
    check(runCatching { InvoiceDocumentPolicy.resolve(null, seller, 1L, isCompositionDealer = true) }.isFailure)
    check(GstinValidator.stateCode(seller) == "29")
    check(GstinValidator.supplyType(seller, "29") == GstSupplyType.INTRA_STATE)
    check(GstinValidator.supplyType(seller, "07") == GstSupplyType.INTER_STATE)
    check(runCatching { GstinValidator.supplyType(seller, "AB") }.isFailure)
    check(runCatching {
        com.aktarjabed.inbusiness.domain.invoice.GstLine(
            amountPaise = 1000L, rateBps = 500, mode = GstAmountMode.EXCLUSIVE,
            supplyType = GstSupplyType.INTER_STATE,
            taxablePaise = 1000L, taxPaise = 50L, cgstPaise = 25L, sgstPaise = 25L, igstPaise = 0L,
            totalPaise = 1050L,
        )
    }.isFailure)
    check(runCatching {
        com.aktarjabed.inbusiness.domain.invoice.GstLine(
            amountPaise = 1000L, rateBps = 500, mode = GstAmountMode.EXCLUSIVE,
            supplyType = GstSupplyType.INTRA_STATE,
            taxablePaise = 1000L, taxPaise = 50L, cgstPaise = 0L, sgstPaise = 0L, igstPaise = 50L,
            totalPaise = 1050L,
        )
    }.isFailure)
    val normEntries = listOf(
        HsnEntry("31051000", " KGs ", 500, 1000L, GstCalculator.calculateLine(10000L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE)),
        HsnEntry("31051000", "kgs", 500, 500L, GstCalculator.calculateLine(2500L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE)),
    )
    val normHsn = HsnAggregator.summarize(normEntries)
    check(normHsn.size == 1 && normHsn[0].uqc == "KGS" && normHsn[0].quantityMilli == 1500L)
    check(runCatching { GstCalculator.calculateLine(100L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE, 10_001) }.isFailure)
    val cessLine = GstCalculator.calculateLine(10_000L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE, 1000)
    check(cessLine.cessPaise == 1000L && cessLine.taxPaise == 1500L && cessLine.totalPaise == 11_500L)
    val calcInput = com.aktarjabed.inbusiness.domain.invoice.InvoiceCalculationInput(
        lines = listOf(
            com.aktarjabed.inbusiness.domain.invoice.InvoiceLineInput("Input", "31051000", "KGS", 1000L, 10000L, 500, GstAmountMode.EXCLUSIVE),
        ),
        discountRequestedPaise = 500L,
        sellerGstin = seller,
        placeOfSupplyStateCode = "29",
        requestedDocumentType = null,
        isCompositionDealer = false,
    )
    val calc = com.aktarjabed.inbusiness.domain.invoice.InvoiceCalculator.compute(calcInput)
    check(calc.documentType == DocumentType.TAX_INVOICE)
    check(calc.taxablePaise + calc.taxPaise == calc.grandTotalPaise)
    check(calc.taxPaise == calc.cgstPaise + calc.sgstPaise + calc.igstPaise + calc.cessPaise)
    check(calc.discountAllocation.sum() == 500L)
    val roundInput = calcInput.copy(roundOffPaise = 1L)
    val roundCalc = com.aktarjabed.inbusiness.domain.invoice.InvoiceCalculator.compute(roundInput)
    check(roundCalc.roundOffPaise == 1L)
    check(roundCalc.grandTotalPaise == calc.grandTotalPaise + 1L)
    check(com.aktarjabed.inbusiness.domain.invoice.InvoiceCalculator.roundOffToNearest(10_023L, 100L) == -23L)
    repeat(2000) {
        val amount = random.nextLong(0L, 10000000L)
        val rate = listOf(0, 25, 300, 500, 1200, 1800, 2800)[random.nextInt(7)]
        for (mode in GstAmountMode.values()) {
            for (supply in GstSupplyType.values()) {
                val line = GstCalculator.calculateLine(amount, rate, mode, supply)
                check(line.taxablePaise + line.taxPaise == line.totalPaise)
                check(line.taxPaise == line.cgstPaise + line.sgstPaise + line.igstPaise + line.cessPaise)
            }
        }
    }
    val intra = GstCalculator.calculateLine(10000L, 1800, GstAmountMode.INCLUSIVE, GstSupplyType.INTRA_STATE)
    check(intra.taxablePaise == 8475L && intra.taxPaise == 1525L && intra.totalPaise == 10000L)
    val inter = GstCalculator.calculateLine(12345L, 1800, GstAmountMode.EXCLUSIVE, GstSupplyType.INTER_STATE)
    check(inter.igstPaise == 2222L && inter.cgstPaise == 0L && inter.sgstPaise == 0L)
    val entries = listOf(
        HsnEntry("31051000", "KGS", 500, 1500L, GstCalculator.calculateLine(10000L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE)),
        HsnEntry("31051000", "KGS", 500, 500L, GstCalculator.calculateLine(2500L, 500, GstAmountMode.EXCLUSIVE, GstSupplyType.INTRA_STATE)),
    )
    val hsn = HsnAggregator.summarize(entries)
    check(hsn.size == 1 && hsn[0].quantityMilli == 2000L && hsn[0].taxablePaise == 12500L && hsn[0].taxPaise == 625L && hsn[0].cessPaise == 0L && hsn[0].cgstPaise == 313L && hsn[0].sgstPaise == 312L)
    val totals = InvoiceTotals.aggregate(listOf(intra, inter))
    check(totals.totalPaise == 24567L && totals.cessPaise == 0L)
    println("PASS: discount, GSTIN, document policy incl. composition, GST line/invoice w/ cess, HSN, supply-type invariants, InvoiceCalculator facade + round-off")
}
KT
kotlinc "$root"/*.kt "$work/Main.kt" -include-runtime -d "$work/core.jar"
java -jar "$work/core.jar"
