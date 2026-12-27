package com.example.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide live connectivity monitor backed by [ConnectivityManager.NetworkCallback].
 *
 * Exposes [isOnline] so the Agent screen, Floating Bubble, and Foreground notification
 * switch immediately between `ONLINE` and `OFFLINE` with zero polling overhead, and so
 * cloud AI calls are skipped instantaneously when offline.
 */
object NetworkStatusMonitor {
    private const val TAG = "NetworkStatusMonitor"

    private val started = AtomicBoolean(false)
    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var connectivityManager: ConnectivityManager? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshNow()
        }

        override fun onLost(network: Network) {
            refreshNow()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            _isOnline.value = validated
        }

        override fun onUnavailable() {
            _isOnline.value = false
        }
    }

    /**
     * Starts observing default network transitions idempotently using the application context.
     */
    fun start(context: Context) {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: run {
                _isOnline.value = false
                return
            }
        connectivityManager = cm
        _isOnline.value = checkCapabilities(cm)

        if (!started.compareAndSet(false, true)) return
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
            Log.i(TAG, "Started live network monitor (isOnline=${_isOnline.value})")
        }.onFailure { e ->
            started.set(false)
            Log.w(TAG, "registerDefaultNetworkCallback failed: ${e.localizedMessage}")
        }
    }

    /**
     * Returns the cached live connectivity value when started, or `null` if [start] has not run yet.
     */
    fun peekIsOnline(): Boolean? = if (started.get()) _isOnline.value else null

    /**
     * Performs an immediate synchronous capability check and updates [isOnline].
     */
    fun refreshNow(context: Context? = null): Boolean {
        val cm = connectivityManager
            ?: (context?.applicationContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)
        if (cm == null) {
            _isOnline.value = false
            return false
        }
        connectivityManager = cm
        val online = checkCapabilities(cm)
        _isOnline.value = online
        return online
    }

    private fun checkCapabilities(cm: ConnectivityManager): Boolean = runCatching {
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)
}
