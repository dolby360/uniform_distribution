package com.uniformdist.app.data.repository

import com.uniformdist.app.data.api.UniformDistApi
import com.uniformdist.app.data.model.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OutfitRepository @Inject constructor(
    private val api: UniformDistApi
) {
    suspend fun confirmMatch(
        itemId: String,
        itemType: String,
        wornAt: String? = null
    ): ConfirmMatchResponse {
        return api.confirmMatch(
            request = ConfirmMatchRequest(
                item_id = itemId,
                item_type = itemType,
                worn_at = wornAt
            )
        )
    }

    suspend fun listItems(): ListItemsResponse {
        return api.listItems()
    }

    suspend fun deleteItem(itemId: String): DeleteItemResponse {
        return api.deleteItem(request = DeleteItemRequest(item_id = itemId))
    }

    suspend fun addNewItem(itemType: String, imageBase64: String): AddNewItemResponse {
        return api.addNewItem(
            request = AddNewItemRequest(item_type = itemType, image = imageBase64)
        )
    }
}
