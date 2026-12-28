package com.dispatcharr.android.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A server-side DVR recording (GET/POST /api/channels/recordings/).
 *
 * `custom_properties.status` tracks pipeline state ("recording",
 * "completed", "stopped", "interrupted", "failed"); the rest are written by
 * the Dispatcharr DVR pipeline and are read-only for clients.
 */
@Serializable
data class Recording(
    val id: Int,
    val channel: Int,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String,
    @SerialName("task_id") val taskId: String? = null,
    @SerialName("custom_properties") val customProperties: JsonObject? = null,
) {
    val status: String?
        get() = (customProperties?.get("status") as? JsonPrimitive)?.content
}

/** Body for POST /channels/recordings/. */
@Serializable
data class NewRecording(
    val channel: Int,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String,
)
