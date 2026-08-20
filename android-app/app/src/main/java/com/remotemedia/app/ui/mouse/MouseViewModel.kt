package com.remotemedia.app.ui.mouse

import androidx.lifecycle.ViewModel
import com.remotemedia.app.network.ConnectionRepository

class MouseViewModel(private val repository: ConnectionRepository) : ViewModel() {
    fun onMove(dx: Int, dy: Int) = repository.sendMouseMove(dx, dy)
    fun onClick() = repository.sendMouseClick()
}
