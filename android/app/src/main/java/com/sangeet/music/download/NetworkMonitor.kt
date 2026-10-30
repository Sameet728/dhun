package com.sangeet.music.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One shared connectivity signal. Search and discovery need the network, but
 * downloaded songs must keep playing without it, so both the download worker
 * and the player consult this instead of guessing from a failed request.
 */
object NetworkMonitor {
    private val _isOnline = MutableStateFlow(true)
    val isOnline = _isOnline.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            val app = context.applicationContext
            appContext = app
            val manager = app.getSystemService(ConnectivityManager::class.java)
            if (manager == null) {
                _isOnline.value = true
                return
            }
            _isOnline.value = currentState(manager)
            try {
                manager.registerNetworkCallback(
                    NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build(),
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            _isOnline.value = currentState(manager)
                        }

                        override fun onLost(network: Network) {
                            _isOnline.value = currentState(manager)
                        }

                        override fun onCapabilitiesChanged(
                            network: Network,
                            networkCapabilities: NetworkCapabilities
                        ) {
                            _isOnline.value = currentState(manager)
                        }
                    }
                )
            } catch (_: Exception) {
                // Callback registration is an enhancement; the direct check below
                // still answers correctly when it is unavailable.
            }
        }
    }

    fun isOnlineNow(): Boolean {
        val manager = appContext?.getSystemService(ConnectivityManager::class.java)
            ?: return true
        return currentState(manager)
    }

    /**
     * Wi-fi or ethernet. Jobs that move a bulk payload consult this so a scroll can't
     * quietly spend mobile data; anything the listener tapped runs regardless.
     */
    fun isUnmeteredNow(): Boolean {
        val manager = appContext?.getSystemService(ConnectivityManager::class.java)
            ?: return true
        val capabilities = runCatching {
            manager.getNetworkCapabilities(manager.activeNetwork)
        }.getOrNull() ?: return true
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun currentState(manager: ConnectivityManager): Boolean {
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
