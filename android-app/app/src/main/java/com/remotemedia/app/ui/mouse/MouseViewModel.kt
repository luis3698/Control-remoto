package com.remotemedia.app.ui.mouse

import androidx.lifecycle.ViewModel
import com.remotemedia.app.network.ConnectionRepository

class MouseViewModel(private val repository: ConnectionRepository) : ViewModel() {
    fun onMove(dx: Int, dy: Int) = repository.sendMouseMove(dx, dy)
    fun onLeftClick() = repository.sendMouseClick("left", 1)
    fun onDoubleClick() = repository.sendMouseClick("left", 2)
    fun onRightClick() = repository.sendMouseClick("right", 1)
    fun onScroll(amount: Int) = repository.sendMouseScroll(amount)
}
