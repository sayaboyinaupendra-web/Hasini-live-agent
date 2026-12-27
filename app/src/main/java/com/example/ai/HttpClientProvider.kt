package com.example.ai

import android.util.Log
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Single shared OkHttpClient across all AI and search clients with warm HTTP keep-alive
 * connection pooling (`ConnectionPool(6, 5, TimeUnit.MINUTES)`), 5s connect timeout,
 * and 12s read timeout.
 */
object HttpClientProvider {
    private const val TAG = "HttpClientProvider"

    val sharedClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Lightweight TLS & DNS warm-up ping on a background thread so the first voice command
     * reuses an already-established socket in the shared connection pool.
     */
    fun warmTlsConnection(url: String) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .head()
                .build()
            sharedClient.newCall(request).execute().use { /* ignore status; socket stays pooled */ }
            Log.d(TAG, "Warmed TLS connection for $url")
        }.onFailure { e ->
            Log.d(TAG, "TLS warm-up skipped for $url: ${e.javaClass.simpleName}")
        }
    }
}
