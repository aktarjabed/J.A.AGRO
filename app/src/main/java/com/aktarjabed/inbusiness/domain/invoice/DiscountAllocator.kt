package com.aktarjabed.inbusiness.domain.invoice

import java.math.BigDecimal
import java.math.RoundingMode

/** Allocate a bill-wide discount in paise using cumulative proportional rounding. */
object DiscountAllocator {
    fun grossPaise(price: BigDecimal, quantity: BigDecimal): Long {
        require(price.signum() >= 0 && quantity.signum() >= 0) {
            "Price and quantity must be non-negative"
        }
        return price.multiply(quantity)
            .movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    fun grossPaise(price: Double, quantity: Double): Long {
        require(price.isFinite() && price >= 0.0) { "Price must be finite and non-negative" }
        require(quantity.isFinite() && quantity >= 0.0) { "Quantity must be finite and non-negative" }
        return grossPaise(BigDecimal.valueOf(price), BigDecimal.valueOf(quantity))
    }

    fun allocate(gross: List<Long>, requested: Long): List<Long> {
        require(requested >= 0L && gross.all { it >= 0L })
        val total = gross.fold(0L) { sum, amount -> Math.addExact(sum, amount) }
        val discount = requested.coerceAtMost(total)
        if (total == 0L || discount == 0L) return List(gross.size) { 0L }
        var cumulativeGross = 0L
        var cumulativeDiscount = 0L
        return gross.map { line ->
            cumulativeGross = Math.addExact(cumulativeGross, line)
            val target = BigDecimal.valueOf(cumulativeGross).multiply(BigDecimal.valueOf(discount))
                .divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP).longValueExact()
            val allocation = target - cumulativeDiscount
            check(allocation in 0L..line)
            cumulativeDiscount = target
            allocation
        }
    }
}
