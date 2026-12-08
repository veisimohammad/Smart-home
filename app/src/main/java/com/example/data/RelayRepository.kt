package com.example.data

import com.example.config.ServerConfig
import com.example.model.ConnectionStatus
import com.example.model.FeedbackMessage
import com.example.model.FeedbackMessageKey
import com.example.model.FeedbackType
import com.example.model.RelayAccent
import com.example.model.RelayAction
import com.example.model.RelayChannelUi
import com.example.model.RelayProtocol
import com.example.model.RelayState
import com.example.model.ServerMessage
import com.example.network.WebSocketManager
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates the four independent relay channels over [WebSocketManager].
 *
 * Guarantees:
 * - No optimistic UI updates: channel states change only upon confirmed server response/event.
 * - Independent per-channel command tracking with unique command IDs.
 * - Duplicate commands for the same channel are blocked while pending.
 * - Disconnection marks all relay states as UNKNOWN until re-confirmed by the server.
 */
class RelayRepository(
    private val webSocketManager: WebSocketManager = WebSocketManager(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val stateLock = Any()
    private val feedbackIdGenerator = AtomicLong(0L)

    private val pendingCommandsById = mutableMapOf<String, PendingCommand>()
    private val pendingChannelIds = mutableSetOf<Int>()
    private var pendingStatusId: String? = null
    private var pendingStatusJob: Job? = null

    private val _relays = MutableStateFlow(defaultRelays())
    val relays: StateFlow<List<RelayChannelUi>> = _relays.asStateFlow()

    val connectionStatus: StateFlow<ConnectionStatus> = webSocketManager.connectionStatus

    private val _feedback = MutableSharedFlow<FeedbackMessage>(extraBufferCapacity = 16)
    val feedback: SharedFlow<FeedbackMessage> = _feedback.asSharedFlow()

    private var started = false

    fun start() {
        synchronized(stateLock) {
            if (started) return
            started = true
        }
        observeIncomingMessages()
        observeConnectionOpen()
        observeConnectionStatus()
        webSocketManager.connect()
    }

    fun reconnect() {
        webSocketManager.reconnectNow()
    }

    fun requestAllRelayStates() {
        if (connectionStatus.value != ConnectionStatus.CONNECTED) return
        val statusId = "status-${UUID.randomUUID()}"
        val payload = RelayProtocol.encodeStatusRequest(statusId)

        synchronized(stateLock) {
            pendingStatusJob?.cancel()
            pendingStatusId = statusId
            pendingStatusJob = scope.launch {
                delay(ServerConfig.STATUS_TIMEOUT_MS)
                val timedOut = synchronized(stateLock) {
                    if (pendingStatusId == statusId) {
                        pendingStatusId = null
                        pendingStatusJob = null
                        true
                    } else {
                        false
                    }
                }
                if (timedOut) {
                    emitFeedback(FeedbackMessageKey.STATUS_FAILED, FeedbackType.ERROR)
                }
            }
        }

        if (!webSocketManager.send(payload)) {
            synchronized(stateLock) {
                if (pendingStatusId == statusId) {
                    pendingStatusJob?.cancel()
                    pendingStatusId = null
                    pendingStatusJob = null
                }
            }
            emitFeedback(FeedbackMessageKey.STATUS_FAILED, FeedbackType.ERROR)
        }
    }

    fun sendRelayCommand(channel: Int, action: RelayAction) {
        if (channel !in ServerConfig.RELAY_CHANNELS) return

        if (connectionStatus.value != ConnectionStatus.CONNECTED) {
            emitFeedback(FeedbackMessageKey.NOT_CONNECTED, FeedbackType.ERROR)
            return
        }

        val commandId = "cmd-${UUID.randomUUID()}"
        val accepted = synchronized(stateLock) {
            if (channel in pendingChannelIds) {
                false
            } else {
                pendingChannelIds.add(channel)
                val timeoutJob = scope.launch {
                    delay(ServerConfig.COMMAND_TIMEOUT_MS)
                    handleCommandTimeout(commandId)
                }
                pendingCommandsById[commandId] = PendingCommand(
                    id = commandId,
                    channel = channel,
                    timeoutJob = timeoutJob,
                )
                true
            }
        }

        if (!accepted) return

        updateRelay(channel) { it.copy(isPending = true, pendingAction = action) }

        val payload = RelayProtocol.encodeRelayCommand(
            id = commandId,
            channel = channel,
            action = action,
        )

        if (!webSocketManager.send(payload)) {
            clearPendingCommand(commandId)
            updateRelay(channel) { it.copy(isPending = false, pendingAction = null) }
            emitFeedback(FeedbackMessageKey.NOT_CONNECTED, FeedbackType.ERROR)
        }
    }

    fun stop() {
        clearAllPendingAndMarkUnknown()
        webSocketManager.shutdown()
        scope.cancel()
    }

    private fun observeIncomingMessages() {
        scope.launch {
            webSocketManager.incomingMessages.collect { raw ->
                when (val msg = RelayProtocol.decodeServerMessage(raw)) {
                    is ServerMessage.CommandResponse -> handleCommandResponse(msg)
                    is ServerMessage.StatusResponse -> handleStatusResponse(msg)
                    is ServerMessage.RelayStateChangedEvent -> handleRelayEvent(msg)
                    ServerMessage.Ignored -> Unit
                }
            }
        }
    }

    private fun observeConnectionOpen() {
        scope.launch {
            webSocketManager.onConnected.collect {
                requestAllRelayStates()
            }
        }
    }

    private fun observeConnectionStatus() {
        scope.launch {
            webSocketManager.connectionStatus.collect { status ->
                if (status != ConnectionStatus.CONNECTED) {
                    clearAllPendingAndMarkUnknown()
                }
            }
        }
    }

    private fun handleCommandResponse(response: ServerMessage.CommandResponse) {
        val pending = clearPendingCommand(response.id)

        // Check if this error/empty response actually corresponds to a pending status request
        if (pending == null) {
            val matchedStatus = synchronized(stateLock) {
                if (pendingStatusId == response.id) {
                    pendingStatusJob?.cancel()
                    pendingStatusId = null
                    pendingStatusJob = null
                    true
                } else {
                    false
                }
            }
            if (matchedStatus && !response.success) {
                emitFeedback(FeedbackMessageKey.STATUS_FAILED, FeedbackType.ERROR)
            }
            return
        }

        val targetChannel = pending.channel
        val confirmedState = response.state
        val channelMatches = response.channel == null || response.channel == targetChannel

        if (response.success && channelMatches && confirmedState != null && confirmedState != RelayState.UNKNOWN) {
            updateRelay(targetChannel) {
                it.copy(
                    confirmedState = confirmedState,
                    isPending = false,
                    pendingAction = null,
                )
            }
            emitFeedback(FeedbackMessageKey.COMMAND_SUCCESS, FeedbackType.SUCCESS)
        } else {
            updateRelay(targetChannel) { current ->
                current.copy(
                    confirmedState = if (channelMatches && confirmedState != null) {
                        confirmedState
                    } else {
                        current.confirmedState
                    },
                    isPending = false,
                    pendingAction = null,
                )
            }
            emitFeedback(FeedbackMessageKey.COMMAND_FAILED, FeedbackType.ERROR)
        }
    }

    private fun handleStatusResponse(response: ServerMessage.StatusResponse) {
        synchronized(stateLock) {
            if (response.id == null || pendingStatusId == response.id) {
                pendingStatusJob?.cancel()
                pendingStatusId = null
                pendingStatusJob = null
            }
        }

        if (!response.success) {
            emitFeedback(FeedbackMessageKey.STATUS_FAILED, FeedbackType.ERROR)
            return
        }

        _relays.update { currentList ->
            currentList.map { relay ->
                val confirmed = response.states[relay.channel]
                if (confirmed != null) {
                    relay.copy(confirmedState = confirmed)
                } else {
                    relay.copy(confirmedState = RelayState.UNKNOWN)
                }
            }
        }
    }

    private fun handleRelayEvent(event: ServerMessage.RelayStateChangedEvent) {
        if (event.state == RelayState.UNKNOWN) return
        updateRelay(event.channel) { current ->
            current.copy(confirmedState = event.state)
        }
    }

    private fun handleCommandTimeout(commandId: String) {
        val pending = clearPendingCommand(commandId) ?: return
        updateRelay(pending.channel) {
            it.copy(isPending = false, pendingAction = null)
        }
        emitFeedback(FeedbackMessageKey.COMMAND_FAILED, FeedbackType.ERROR)
    }

    private fun clearPendingCommand(commandId: String): PendingCommand? {
        return synchronized(stateLock) {
            val removed = pendingCommandsById.remove(commandId)
            if (removed != null) {
                removed.timeoutJob.cancel()
                pendingChannelIds.remove(removed.channel)
            }
            removed
        }
    }

    private fun clearAllPendingAndMarkUnknown() {
        synchronized(stateLock) {
            pendingCommandsById.values.forEach { it.timeoutJob.cancel() }
            pendingCommandsById.clear()
            pendingChannelIds.clear()
            pendingStatusJob?.cancel()
            pendingStatusId = null
            pendingStatusJob = null
        }
        _relays.update { list ->
            list.map {
                it.copy(
                    confirmedState = RelayState.UNKNOWN,
                    isPending = false,
                    pendingAction = null,
                )
            }
        }
    }

    private fun updateRelay(channel: Int, transform: (RelayChannelUi) -> RelayChannelUi) {
        _relays.update { list ->
            list.map { relay ->
                if (relay.channel == channel) transform(relay) else relay
            }
        }
    }

    private fun emitFeedback(key: FeedbackMessageKey, type: FeedbackType) {
        _feedback.tryEmit(
            FeedbackMessage(
                id = feedbackIdGenerator.incrementAndGet(),
                key = key,
                type = type,
            ),
        )
    }

    private data class PendingCommand(
        val id: String,
        val channel: Int,
        val timeoutJob: Job,
    )

    companion object {
        fun defaultRelays(): List<RelayChannelUi> = listOf(
            RelayChannelUi(channel = 1, accent = RelayAccent.AMBER),
            RelayChannelUi(channel = 2, accent = RelayAccent.ELECTRIC_BLUE),
            RelayChannelUi(channel = 3, accent = RelayAccent.VIOLET),
            RelayChannelUi(channel = 4, accent = RelayAccent.EMERALD),
        )
    }
}
