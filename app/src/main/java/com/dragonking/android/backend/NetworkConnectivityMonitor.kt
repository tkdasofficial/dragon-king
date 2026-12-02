package com.dragonking.android.backend

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface ConnectivityChecker {
    val isConnected: StateFlow<Boolean>
    fun isNetworkAvailableNow(): Boolean
    fun startMonitoring() {}
    fun stopMonitoring() {}
}

/**
 * Monitors active device internet availability via [ConnectivityManager.NetworkCallback]
 * so Dragon King enforces strict online-only access across startup, lobby, and gameplay.
 */
class NetworkConnectivityMonitor(context: Context? = null) : ConnectivityChecker {
    private val appContext = context?.applicationContext
    private val cm: ConnectivityManager? =
        appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isConnected = MutableStateFlow(computeConnectedNow())
    override val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    private var callbackRegistered = false
    private val activeNetworks = mutableSetOf<Network>()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            synchronized(activeNetworks) { activeNetworks += network }
            _isConnected.value = true
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            synchronized(activeNetworks) {
                if (hasInternet) activeNetworks += network else activeNetworks -= network
            }
            _isConnected.value = computeConnectedNow()
        }

        override fun onLost(network: Network) {
            synchronized(activeNetworks) { activeNetworks -= network }
            _isConnected.value = computeConnectedNow()
        }

        override fun onUnavailable() {
            _isConnected.value = computeConnectedNow()
        }
    }

    override fun isNetworkAvailableNow(): Boolean {
        val now = computeConnectedNow()
        _isConnected.value = now
        return now
    }

    override fun startMonitoring() {
        val manager = cm ?: return
        if (callbackRegistered) return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            manager.registerNetworkCallback(request, networkCallback)
            callbackRegistered = true
            _isConnected.value = computeConnectedNow()
        }
    }

    override fun stopMonitoring() {
        val manager = cm ?: return
        if (!callbackRegistered) return
        runCatching {
            manager.unregisterNetworkCallback(networkCallback)
            callbackRegistered = false
        }
    }

    private fun computeConnectedNow(): Boolean {
        val manager = cm ?: return true // Unit tests without Android Context mock HTTP directly
        return runCatching {
            val network = manager.activeNetwork ?: return@runCatching false
            val caps = manager.getNetworkCapabilities(network) ?: return@runCatching false
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            hasInternet && hasTransport
        }.getOrDefault(false)
    }
}
