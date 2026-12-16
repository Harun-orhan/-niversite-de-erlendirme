package com.harun.universite_degerlendirme

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

class ConnectivityMonitor(
    context: Context,
    private val onConnectionChanged: (Boolean) -> Unit
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = dispatchCurrentState()
        override fun onLost(network: Network) = dispatchCurrentState()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
            dispatchCurrentState()
    }

    fun start() {
        if (registered) return
        registered = true
        connectivityManager.registerDefaultNetworkCallback(callback)
        dispatchCurrentState()
    }

    fun stop() {
        if (!registered) return
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        registered = false
    }

    fun isOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun refresh() = dispatchCurrentState()

    private fun dispatchCurrentState() = onConnectionChanged(isOnline())
}

internal object OfflineUiPolicy {
    fun shouldRefresh(previousOnline: Boolean?, currentOnline: Boolean): Boolean =
        previousOnline == false && currentOnline

    fun canOpenOnlineFeature(online: Boolean): Boolean = online
}
