package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class WakeRetryPolicyTest {
    @Test fun delayIsBoundedAndNondecreasing() {
        val values = (0..100).map { WakeRetryPolicy.delayMs(it) }
        assertEquals(true, values.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(6000L, values.last())
    }
}
