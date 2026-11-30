#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=app/src/main/java/com/aktarjabed/inbusiness/domain/invoice
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/Main.kt" <<'KT'
import com.aktarjabed.inbusiness.domain.invoice.DiscountAllocator
import com.aktarjabed.inbusiness.domain.invoice.InvoiceDocumentPolicy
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
    val seller = "29ABCDE1234F1ZW"
    check(InvoiceDocumentPolicy.resolve(null, seller, 5.0) == "TAX_INVOICE")
    check(InvoiceDocumentPolicy.resolve(null, null, 0.0) == "BILL_OF_SUPPLY")
    check(InvoiceDocumentPolicy.resolve("TAX_INVOICE", seller, 0.0) == "TAX_INVOICE")
    for (type in listOf("BILL_OF_SUPPLY", "CASH_MEMO", "UNKNOWN")) {
        check(runCatching { InvoiceDocumentPolicy.resolve(type, seller, 5.0) }.isFailure)
    }
    check(runCatching { InvoiceDocumentPolicy.resolve(null, null, 5.0) }.isFailure)
    check(runCatching { InvoiceDocumentPolicy.resolve("TAX_INVOICE", null, 0.0) }.isFailure)
    check(runCatching { InvoiceDocumentPolicy.resolve(null, seller, Double.NaN) }.isFailure)
    println("PASS: 10000 discount cases, rounding regression and 9 invoice document policy checks")
}
KT
kotlinc "$root/DiscountAllocator.kt" "$root/InvoiceDocumentPolicy.kt" "$work/Main.kt" -include-runtime -d "$work/core.jar"
java -jar "$work/core.jar"
