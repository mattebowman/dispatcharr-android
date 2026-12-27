package com.dispatcharr.android.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * Deserializes a String field that servers may send as a JSON number.
 * Dispatcharr's EPG grid returns integer program ids (e.g. 955190) even
 * though clients naturally model them as strings.
 */
object NumberOrStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("NumberOrString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String = when (val element = (decoder as? JsonDecoder)?.decodeJsonElement()) {
        is JsonPrimitive -> element.content
        null -> decoder.decodeString()
        else -> error("Unsupported id token: $element")
    }

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
}
