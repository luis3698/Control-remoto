package com.remotemedia.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.remotemedia.app.RemoteMediaApp
import com.remotemedia.app.ui.mouse.MouseViewModel
import com.remotemedia.app.ui.pairing.PairingViewModel
import com.remotemedia.app.ui.remote.RemoteControlViewModel

class AppViewModelFactory(private val app: RemoteMediaApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return when (modelClass) {
            PairingViewModel::class.java ->
                PairingViewModel(app.connectionRepository, app.discoveryClient) as T
            RemoteControlViewModel::class.java ->
                RemoteControlViewModel(app.connectionRepository) as T
            MouseViewModel::class.java ->
                MouseViewModel(app.connectionRepository) as T
            else -> throw IllegalArgumentException("ViewModel desconocido: $modelClass")
        }
    }
}
