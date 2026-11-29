package com.aktarjabed.inbusiness.domain.invoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DiscountAllocatorTest {
    @Test fun doesNotOverallocateTinyDiscount() {
        val allocated = DiscountAllocator.allocate(listOf(100L, 100L, 100L, 100L), 2L)
        assertEquals(2L, allocated.sum())
    }

    @Test fun handlesZeroAndClampedDiscount() {
        assertEquals(listOf(0L, 0L), DiscountAllocator.allocate(listOf(0L, 0L), 100L))
        assertEquals(listOf(1L, 9L), DiscountAllocator.allocate(listOf(1L, 9L), 30L))
        assertEquals(1L, DiscountAllocator.grossPaise(0.005, 1.0))
    }

    @Test fun allocationConservesPaiseAcrossRandomInputs() {
        val random = Random(42)
        repeat(10000) {
            val gross = List(random.nextInt(1, 50)) { random.nextLong(0L, 1000000L) }
            val request = random.nextLong(0L, gross.sum() + 100L)
            val allocations = DiscountAllocator.allocate(gross, request)
            assertEquals(minOf(request, gross.sum()), allocations.sum())
            assertTrue(allocations.zip(gross).all { (allocated, cap) -> allocated in 0L..cap })
        }
    }
}
