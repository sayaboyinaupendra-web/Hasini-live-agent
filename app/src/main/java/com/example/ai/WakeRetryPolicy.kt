package com.example.ai

/** Bounded exponential delay for recognizer infrastructure failures; silence stays responsive. */
object WakeRetryPolicy {
    fun delayMs(failures: Int): Long = when (failures) {
        in Int.MIN_VALUE..1 -> 750L
        2 -> 1500L
        3 -> 3000L
        else -> 6000L
    }
}
