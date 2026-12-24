package com.uniformdist.app.data.model

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ModelSerializationTest {

    private lateinit var moshi: Moshi

    @Before
    fun setUp() {
        moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    @Test
    fun `ConfirmMatchRequest serializes with snake_case fields`() {
        val request = ConfirmMatchRequest(
            item_id = "abc123",
            item_type = "shirt",
            worn_at = "2026-07-10T08:00:00Z"
        )
        val adapter = moshi.adapter(ConfirmMatchRequest::class.java)
        val json = adapter.toJson(request)

        assertTrue(json.contains("\"item_id\""))
        assertTrue(json.contains("\"item_type\""))
        assertTrue(json.contains("\"worn_at\""))
    }

    @Test
    fun `ConfirmMatchResponse deserializes correctly`() {
        val json = """
        {
            "success": true,
            "item_id": "abc123",
            "wear_count": 5,
            "last_worn": "2024-01-15T10:30:00Z"
        }
        """.trimIndent()

        val adapter = moshi.adapter(ConfirmMatchResponse::class.java)
        val response = adapter.fromJson(json)

        assertNotNull(response)
        assertTrue(response!!.success)
        assertEquals("abc123", response.item_id)
        assertEquals(5, response.wear_count)
    }

    @Test
    fun `AddNewItemRequest serializes correctly`() {
        val request = AddNewItemRequest(
            item_type = "pants",
            image = "base64data"
        )
        val adapter = moshi.adapter(AddNewItemRequest::class.java)
        val json = adapter.toJson(request)

        assertTrue(json.contains("\"item_type\""))
        assertTrue(json.contains("\"image\""))
        assertTrue(json.contains("\"base64data\""))
    }

    @Test
    fun `AddNewItemResponse deserializes correctly`() {
        val json = """
        {
            "success": true,
            "item_id": "new_item_456"
        }
        """.trimIndent()

        val adapter = moshi.adapter(AddNewItemResponse::class.java)
        val response = adapter.fromJson(json)

        assertNotNull(response)
        assertTrue(response!!.success)
        assertEquals("new_item_456", response.item_id)
    }

    @Test
    fun `ItemListEntry deserializes with recent_wears`() {
        val json = """
        {
            "id": "shirt_001",
            "image_url": "https://example.com/shirt.jpg",
            "wear_count": 12,
            "last_worn": "2026-07-10T08:00:00Z",
            "days_since_worn": 3,
            "season": "summer",
            "recent_wears": 4
        }
        """.trimIndent()

        val adapter = moshi.adapter(ItemListEntry::class.java)
        val entry = adapter.fromJson(json)

        assertNotNull(entry)
        assertEquals(4, entry!!.recent_wears)
    }

    @Test
    fun `ItemListEntry without recent_wears defaults to zero`() {
        // Cached responses from before the ranking feature lack the field.
        val json = """
        {
            "id": "shirt_001",
            "image_url": "https://example.com/shirt.jpg",
            "wear_count": 12,
            "last_worn": null,
            "days_since_worn": null
        }
        """.trimIndent()

        val adapter = moshi.adapter(ItemListEntry::class.java)
        val entry = adapter.fromJson(json)

        assertNotNull(entry)
        assertEquals(0, entry!!.recent_wears)
    }
}
