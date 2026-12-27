package com.dispatcharr.android

import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.ChannelGroup
import com.dispatcharr.android.data.model.GridProgram
import com.dispatcharr.android.data.model.GridResponse
import com.dispatcharr.android.data.model.Page
import com.dispatcharr.android.data.model.Stream
import com.dispatcharr.android.data.model.TokenResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Wire-format tests: the fixtures mirror real Dispatcharr API responses
 * (verified against dispatcharr v0.35.x serializers). Unknown-field
 * tolerance is part of the contract we rely on for server upgrades.
 */
class ModelsTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Test
    fun parsesChannelPageWithUnknownFields() {
        val payload = """
        {
          "count": 2,
          "next": null,
          "previous": null,
          "results": [
            {
              "id": 1,
              "name": "Example HD",
              "channel_number": 101.0,
              "channel_group": 3,
              "channel_group_name": "Entertainment",
              "epg_data_id": 7,
              "uuid": "2b2cdd5e-0000-4000-8000-000000000000",
              "logo": 5,
              "logo_url": "https://example.com/logo.png",
              "some_future_field": {"nested": true},
              "streams": [2, 3]
            },
            {
              "id": 2,
              "name": "Radio One",
              "channel_number": null,
              "channel_group": null,
              "epg_data_id": null
            }
          ]
        }
        """.trimIndent()

        val page = json.decodeFromString(Page.serializer(Channel.serializer()), payload)
        assertEquals(2, page.count)
        assertEquals("Example HD", page.results[0].name)
        assertEquals(101.0, page.results[0].channel_number!!, 0.0)
        assertEquals(7, page.results[0].epgDataId)
        assertNull(page.results[1].epgDataId)
    }

    @Test
    fun parsesChannelGroups() {
        val payload = """
        [
          {"id": 1, "name": "US Networks", "sort_order": 1, "channel_count": 42, "is_custom": false},
          {"id": 2, "name": "Sports", "sort_order": null, "channel_count": null}
        ]
        """.trimIndent()
        val groups = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(ChannelGroup.serializer()),
            payload,
        )
        assertEquals(2, groups.size)
        assertEquals("US Networks", groups[0].name)
        assertEquals(42, groups[0].channel_count)
    }

    @Test
    fun parsesGridPrograms() {
        val payload = """
        {"data": [
          {
            "id": 955190,
            "start_time": "2026-12-25T20:00:00Z",
            "end_time": "2026-12-25T21:00:00Z",
            "title": "Evening News",
            "sub_title": null,
            "description": "The news at eight.",
            "tvg_id": "example.us",
            "season": 2026,
            "episode": 340,
            "is_new": true,
            "is_live": true,
            "is_premiere": false,
            "is_finale": false
          }
        ]}
        """.trimIndent()
        val grid = json.decodeFromString(GridResponse.serializer(), payload)
        assertEquals(1, grid.data.size)
        assertEquals("955190", grid.data[0].id)
        assertEquals("Evening News", grid.data[0].title)
        assertEquals("example.us", grid.data[0].tvg_id)
        assertEquals(true, grid.data[0].is_new)
    }

    @Test
    fun parsesStreams() {
        val payload = """
        [
          {"id": 9, "name": "Primary", "url": "http://example.com/stream/ts", "is_stale": false,
           "current_viewers": 1, "is_radio": false, "future": "x"}
        ]
        """.trimIndent()
        val streams = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(Stream.serializer()),
            payload,
        )
        assertEquals("http://example.com/stream/ts", streams[0].url)
    }

    @Test
    fun parsesTokenResponse() {
        val payload = """{"access": "eyJhbGciOi.test", "refresh": "eyJyZWYiOnRlc3Q"}"""
        val token = json.decodeFromString(TokenResponse.serializer(), payload)
        assertEquals("eyJhbGciOi.test", token.access)
    }
}
