package com.example.config

/**
 * Centralized, fixed server configuration for local Raspberry Pi testing.
 * Supports Raspberry Pi 3 Model B and Raspberry Pi 3 Model B+ over the same WebSocket protocol.
 *
 * Security notice: Unauthenticated ws:// mode is strictly for isolated, trusted local networks.
 */
object ServerConfig {
    const val HOST: String = "192.168.1.100"
    const val PORT: Int = 8765
    const val PROTOCOL: String = "ws"
    const val WS_PATH: String = "/ws"
    const val WS_URL: String = "$PROTOCOL://$HOST:$PORT$WS_PATH"

    const val CONNECT_TIMEOUT_MS: Long = 8_000L
    const val PING_INTERVAL_MS: Long = 20_000L
    const val COMMAND_TIMEOUT_MS: Long = 6_000L
    const val STATUS_TIMEOUT_MS: Long = 6_000L

    const val RECONNECT_INITIAL_DELAY_MS: Long = 2_000L
    const val RECONNECT_MAX_DELAY_MS: Long = 15_000L

    val RELAY_CHANNELS: List<Int> = listOf(1, 2, 3, 4)
}
