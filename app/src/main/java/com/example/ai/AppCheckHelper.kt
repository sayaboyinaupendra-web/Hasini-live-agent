package com.example.ai

import android.content.Context

object AppCheckHelper {

    fun initialize(context: Context) {
        // No-op: Firebase App Check is no longer used.
    }

    fun getAppCheckToken(onResult: (String?) -> Unit) {
        onResult(null)
    }
}
