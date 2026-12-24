package com.uniformdist.app.data.repository

import com.uniformdist.app.data.api.UniformDistApi
import com.uniformdist.app.data.model.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class OutfitRepositoryTest {

    private lateinit var api: UniformDistApi
    private lateinit var repository: OutfitRepository

    @Before
    fun setUp() {
        api = mock()
        repository = OutfitRepository(api)
    }

    @Test
    fun `confirmMatch returns updated wear count`() = runTest {
        val expectedResponse = ConfirmMatchResponse(
            success = true,
            item_id = "abc123",
            wear_count = 5,
            last_worn = "2024-01-15T10:30:00Z"
        )

        whenever(api.confirmMatch(any(), any())).thenReturn(expectedResponse)

        val result = repository.confirmMatch(
            itemId = "abc123",
            itemType = "shirt"
        )

        assertTrue(result.success)
        assertEquals(5, result.wear_count)
    }

    @Test
    fun `addNewItem sends type and photo and returns new item id`() = runTest {
        whenever(api.addNewItem(any(), any())).thenReturn(
            AddNewItemResponse(success = true, item_id = "new_item_456")
        )

        val result = repository.addNewItem(itemType = "pants", imageBase64 = "base64Photo")

        assertTrue(result.success)
        assertEquals("new_item_456", result.item_id)
        val requestCaptor = argumentCaptor<AddNewItemRequest>()
        verify(api).addNewItem(any(), requestCaptor.capture())
        assertEquals(AddNewItemRequest("pants", "base64Photo"), requestCaptor.firstValue)
    }

    @Test(expected = Exception::class)
    fun `addNewItem throws on api error`() = runTest {
        whenever(api.addNewItem(any(), any())).thenThrow(RuntimeException("Server error"))
        repository.addNewItem("shirt", "base64Photo")
    }
}
