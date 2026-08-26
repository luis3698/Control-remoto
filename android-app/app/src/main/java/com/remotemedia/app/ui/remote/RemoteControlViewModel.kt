package com.remotemedia.app.ui.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remotemedia.app.network.ConnectionRepository
import com.remotemedia.app.network.ConnectionState
import com.remotemedia.app.network.SessionInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

class RemoteControlViewModel(private val repository: ConnectionRepository) : ViewModel() {
    val sessions: StateFlow<List<SessionInfo>> = repository.sessions
    val connectionState: StateFlow<ConnectionState> = repository.connectionState

    private val _selectedSessionId = MutableStateFlow<String?>(null)

    // Session ids can be reassigned by the PC when unrelated sessions elsewhere
    // come and go, so if the exact id disappears we fall back to matching by
    // (app_id, title) before giving up and returning to the picker.
    private var lastKnownSelected: SessionInfo? = null

    val selectedSession: StateFlow<SessionInfo?> = combine(sessions, _selectedSessionId) { list, selectedId ->
        list.find { it.session_id == selectedId }
            ?: lastKnownSelected?.let { prev -> list.find { it.app_id == prev.app_id && it.title == prev.title } }
            ?: list.singleOrNull()
    }.onEach { resolved ->
        lastKnownSelected = resolved
        if (resolved?.session_id != _selectedSessionId.value) {
            _selectedSessionId.value = resolved?.session_id
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun select(sessionId: String) {
        _selectedSessionId.value = sessionId
    }

    fun onPlayPause(session: SessionInfo) = repository.sendCommand("play_pause", session.session_id)
    fun onNext(session: SessionInfo) = repository.sendCommand("next", session.session_id)
    fun onPrevious(session: SessionInfo) = repository.sendCommand("previous", session.session_id)
    fun onFastForward(session: SessionInfo) = repository.sendCommand("fast_forward", session.session_id)
    fun onRewind(session: SessionInfo) = repository.sendCommand("rewind", session.session_id)
    fun onVolumeUp() = repository.sendCommand("volume_up")
    fun onVolumeDown() = repository.sendCommand("volume_down")
    fun onMute() = repository.sendCommand("mute")
}
