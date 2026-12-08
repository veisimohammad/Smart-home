package com.example.model

import com.example.config.ServerConfig
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class RelayAction(val wireValue: String) {
    ON("ON"),
    OFF("OFF"),
}

enum class RelayState {
    ON,
    OFF,
    UNKNOWN;

    companion object {
        fun fromWireValue(raw: String?): RelayState? = when (raw?.trim()?.uppercase()) {
            "ON" -> ON
            "OFF" -> OFF
            else -> null
        }
    }
}

enum class ConnectionStatus {
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    RECONNECTING,
}

enum class RelayAccent {
    AMBER,
    ELECTRIC_BLUE,
    VIOLET,
    EMERALD,
}

data class RelayChannelUi(
    val channel: Int,
    val accent: RelayAccent,
    val confirmedState: RelayState = RelayState.UNKNOWN,
    val isPending: Boolean = false,
    val pendingAction: RelayAction? = null,
) {
    val isConfirmedOn: Boolean get() = confirmedState == RelayState.ON
    val isConfirmedOff: Boolean get() = confirmedState == RelayState.OFF
    val isUnknown: Boolean get() = confirmedState == RelayState.UNKNOWN
}

enum class FeedbackType {
    SUCCESS,
    ERROR,
    INFO,
}

enum class FeedbackMessageKey {
    COMMAND_SUCCESS,
    COMMAND_FAILED,
    NOT_CONNECTED,
    STATUS_FAILED,
}

data class FeedbackMessage(
    val id: Long,
    val key: FeedbackMessageKey,
    val type: FeedbackType,
)

sealed interface ServerMessage {
    data class CommandResponse(
        val id: String,
        val success: Boolean,
        val device: String?,
        val channel: Int?,
        val state: RelayState?,
    ) : ServerMessage

    data class StatusResponse(
        val id: String?,
        val success: Boolean,
        val states: Map<Int, RelayState>,
    ) : ServerMessage

    data class RelayStateChangedEvent(
        val channel: Int,
        val state: RelayState,
        val timestamp: String?,
    ) : ServerMessage

    data object Ignored : ServerMessage
}

/**
 * Pure JSON encoder/decoder for the Raspberry Pi four-relay WebSocket protocol.
 * No authentication messages are generated or expected in this local test mode.
 */
object RelayProtocol {
    private const val DEVICE_RELAY = "relay"
    private const val TYPE_COMMAND = "command"
    private const val TYPE_RESPONSE = "response"
    private const val TYPE_EVENT = "event"
    private const val EVENT_RELAY_STATE_CHANGED = "RELAY_STATE_CHANGED"
    private const val ACTION_STATUS = "STATUS"

    fun encodeRelayCommand(id: String, channel: Int, action: RelayAction): String {
        return JSONObject().apply {
            put("type", TYPE_COMMAND)
            put("id", id)
            put("device", DEVICE_RELAY)
            put("channel", channel)
            put("action", action.wireValue)
        }.toString()
    }

    fun encodeStatusRequest(id: String): String {
        return JSONObject().apply {
            put("type", TYPE_COMMAND)
            put("id", id)
            put("device", DEVICE_RELAY)
            put("action", ACTION_STATUS)
        }.toString()
    }

    fun decodeServerMessage(rawJson: String): ServerMessage {
        val json = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return ServerMessage.Ignored
        }

        val type = json.optString("type", "").trim().lowercase()
        return when (type) {
            TYPE_RESPONSE -> parseResponse(json)
            TYPE_EVENT -> parseEvent(json)
            else -> ServerMessage.Ignored
        }
    }

    private fun parseResponse(json: JSONObject): ServerMessage {
        val id = json.optString("id", "").trim()
        val success = json.optBoolean("success", false)
        val device = json.optString("device", "").trim().lowercase().ifEmpty { null }

        if (device != null && device != DEVICE_RELAY) {
            return ServerMessage.Ignored
        }

        // Batch status response using "states": {"1": "ON", "2": "OFF", ...}
        val statesObj = json.optJSONObject("states")
        if (statesObj != null) {
            val map = parseStatesObject(statesObj)
            return ServerMessage.StatusResponse(
                id = id.ifEmpty { null },
                success = success,
                states = map,
            )
        }

        // Batch status response using "channels": [{"channel": 1, "state": "ON"}, ...]
        val channelsArr = json.optJSONArray("channels")
        if (channelsArr != null) {
            val map = parseChannelsArray(channelsArr)
            return ServerMessage.StatusResponse(
                id = id.ifEmpty { null },
                success = success,
                states = map,
            )
        }

        if (id.isEmpty()) {
            return ServerMessage.Ignored
        }

        val channel = if (json.has("channel") && !json.isNull("channel")) {
            json.optInt("channel", -1).takeIf { it in ServerConfig.RELAY_CHANNELS }
        } else {
            null
        }
        val state = if (json.has("state") && !json.isNull("state")) {
            RelayState.fromWireValue(json.optString("state"))
        } else {
            null
        }

        return ServerMessage.CommandResponse(
            id = id,
            success = success,
            device = device,
            channel = channel,
            state = state,
        )
    }

    private fun parseEvent(json: JSONObject): ServerMessage {
        val eventName = json.optString("event", "").trim().uppercase()
        if (eventName != EVENT_RELAY_STATE_CHANGED) {
            return ServerMessage.Ignored
        }

        val device = json.optString("device", "").trim().lowercase()
        if (device != DEVICE_RELAY) {
            return ServerMessage.Ignored
        }

        val channel = json.optInt("channel", -1)
        if (channel !in ServerConfig.RELAY_CHANNELS) {
            return ServerMessage.Ignored
        }

        val state = RelayState.fromWireValue(json.optString("state")) ?: return ServerMessage.Ignored
        val timestamp = json.optString("timestamp", "").ifEmpty { null }

        return ServerMessage.RelayStateChangedEvent(
            channel = channel,
            state = state,
            timestamp = timestamp,
        )
    }

    private fun parseStatesObject(obj: JSONObject): Map<Int, RelayState> {
        val result = mutableMapOf<Int, RelayState>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val channel = key.toIntOrNull() ?: continue
            if (channel !in ServerConfig.RELAY_CHANNELS) continue
            val state = RelayState.fromWireValue(obj.optString(key)) ?: continue
            result[channel] = state
        }
        return result
    }

    private fun parseChannelsArray(array: JSONArray): Map<Int, RelayState> {
        val result = mutableMapOf<Int, RelayState>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val channel = item.optInt("channel", -1)
            if (channel !in ServerConfig.RELAY_CHANNELS) continue
            val state = RelayState.fromWireValue(item.optString("state")) ?: continue
            result[channel] = state
        }
        return result
    }
}

fun Int.toPersianDigits(): String {
    val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    return toString().map { ch ->
        if (ch in '0'..'9') persianDigits[ch - '0'] else ch
    }.joinToString("")
}

fun String.toPersianDigits(): String {
    val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    return map { ch ->
        if (ch in '0'..'9') persianDigits[ch - '0'] else ch
    }.joinToString("")
}
