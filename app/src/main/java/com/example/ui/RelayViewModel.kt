package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RelayRepository
import com.example.model.ConnectionStatus
import com.example.model.FeedbackMessage
import com.example.model.RelayAction
import com.example.model.RelayChannelUi
import com.example.model.RelayState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class RelayScreenUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val relays: List<RelayChannelUi> = RelayRepository.defaultRelays(),
) {
    val isConnected: Boolean get() = connectionStatus == ConnectionStatus.CONNECTED
    val hasAnyConfirmedState: Boolean get() = relays.any { it.confirmedState != RelayState.UNKNOWN }
    val activeConfirmedCount: Int get() = relays.count { it.confirmedState == RelayState.ON }
}

class RelayViewModel(
    private val repository: RelayRepository = RelayRepository(),
) : ViewModel() {

    val uiState: StateFlow<RelayScreenUiState> = combine(
        repository.connectionStatus,
        repository.relays,
    ) { status, relays ->
        RelayScreenUiState(
            connectionStatus = status,
            relays = relays,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RelayScreenUiState(),
    )

    val feedback: SharedFlow<FeedbackMessage> = repository.feedback

    init {
        repository.start()
    }

    fun onSetRelay(channel: Int, turnOn: Boolean) {
        val action = if (turnOn) RelayAction.ON else RelayAction.OFF
        repository.sendRelayCommand(channel = channel, action = action)
    }

    fun onToggleRelay(channel: Int) {
        val current = uiState.value.relays.firstOrNull { it.channel == channel } ?: return
        val turnOn = current.confirmedState != RelayState.ON
        onSetRelay(channel = channel, turnOn = turnOn)
    }

    fun onReconnectClick() {
        repository.reconnect()
    }

    override fun onCleared() {
        repository.stop()
        super.onCleared()
    }
}
