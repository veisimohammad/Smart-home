package com.example.network

import com.example.config.ServerConfig
import com.example.model.ConnectionStatus
import java.util.concurrent.TimeUnit
import kotlin.math.min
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
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Manages a single persistent OkHttp WebSocket connection to the Raspberry Pi server.
 * Guarantees no duplicate connections, exponential-backoff auto-reconnection,
 * stale-callback filtering, and clean resource shutdown.
 */
class WebSocketManager(
    private val serverUrl: String = ServerConfig.WS_URL,
) {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(ServerConfig.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(ServerConfig.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .pingInterval(ServerConfig.PING_INTERVAL_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private var activeSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var shouldStayConnected: Boolean = false
    private var reconnectAttempt: Int = 0
    private var isShutDown: Boolean = false

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<String> = _incomingMessages.asSharedFlow()

    private val _onConnected = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val onConnected: SharedFlow<Unit> = _onConnected.asSharedFlow()

    fun connect() {
        synchronized(lock) {
            if (isShutDown) return
            shouldStayConnected = true
            if (activeSocket != null) return
            reconnectJob?.cancel()
            reconnectJob = null
            openSocketLocked(isReconnect = reconnectAttempt > 0)
        }
    }

    fun reconnectNow() {
        synchronized(lock) {
            if (isShutDown) return
            shouldStayConnected = true
            reconnectJob?.cancel()
            reconnectJob = null
            val existing = activeSocket
            activeSocket = null
            existing?.close(NORMAL_CLOSURE_CODE, "Manual reconnect")
            reconnectAttempt = 0
            openSocketLocked(isReconnect = false)
        }
    }

    fun send(message: String): Boolean {
        val socket = synchronized(lock) { activeSocket } ?: return false
        if (_connectionStatus.value != ConnectionStatus.CONNECTED) return false
        return socket.send(message)
    }

    fun disconnect() {
        synchronized(lock) {
            shouldStayConnected = false
            reconnectJob?.cancel()
            reconnectJob = null
            val existing = activeSocket
            activeSocket = null
            existing?.close(NORMAL_CLOSURE_CODE, "Client disconnect")
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
        }
    }

    fun shutdown() {
        synchronized(lock) {
            if (isShutDown) return
            isShutDown = true
            shouldStayConnected = false
            reconnectJob?.cancel()
            reconnectJob = null
            val existing = activeSocket
            activeSocket = null
            existing?.close(NORMAL_CLOSURE_CODE, "Shutdown")
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
        }
        scope.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    private fun openSocketLocked(isReconnect: Boolean) {
        _connectionStatus.value = if (isReconnect) {
            ConnectionStatus.RECONNECTING
        } else {
            ConnectionStatus.CONNECTING
        }

        val request = Request.Builder()
            .url(serverUrl)
            .build()

        val socket = client.newWebSocket(request, SocketListener())
        activeSocket = socket
    }

    private fun handleSocketDropped(socket: WebSocket) {
        val delayMs: Long? = synchronized(lock) {
            if (activeSocket !== socket) return
            activeSocket = null
            if (!shouldStayConnected || isShutDown) {
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                return
            }
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            val backoff = calculateBackoffMs(reconnectAttempt)
            reconnectAttempt += 1
            backoff
        }

        if (delayMs != null) {
            scheduleReconnect(delayMs)
        }
    }

    private fun scheduleReconnect(delayMs: Long) {
        synchronized(lock) {
            if (!shouldStayConnected || isShutDown) return
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                // Keep DISCONNECTED visible briefly before switching status to RECONNECTING
                val disconnectedHoldMs = min(1_200L, delayMs / 2)
                delay(disconnectedHoldMs)
                synchronized(lock) {
                    if (!shouldStayConnected || isShutDown || activeSocket != null) return@launch
                    _connectionStatus.value = ConnectionStatus.RECONNECTING
                }
                delay(delayMs - disconnectedHoldMs)
                synchronized(lock) {
                    if (!shouldStayConnected || isShutDown || activeSocket != null) return@launch
                    openSocketLocked(isReconnect = true)
                }
            }
        }
    }

    private fun calculateBackoffMs(attempt: Int): Long {
        val shift = min(attempt, 4)
        val raw = ServerConfig.RECONNECT_INITIAL_DELAY_MS shl shift
        return min(raw, ServerConfig.RECONNECT_MAX_DELAY_MS)
    }

    private inner class SocketListener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            val isCurrent = synchronized(lock) {
                if (activeSocket !== webSocket) {
                    webSocket.close(NORMAL_CLOSURE_CODE, "Stale socket")
                    false
                } else {
                    reconnectAttempt = 0
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                    true
                }
            }
            if (isCurrent) {
                _onConnected.tryEmit(Unit)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val isCurrent = synchronized(lock) { activeSocket === webSocket }
            if (isCurrent) {
                _incomingMessages.tryEmit(text)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE_CODE, null)
            handleSocketDropped(webSocket)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            handleSocketDropped(webSocket)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            handleSocketDropped(webSocket)
        }
    }

    private companion object {
        const val NORMAL_CLOSURE_CODE = 1000
    }
}
