package com.uniformdist.app.data.repository

import com.uniformdist.app.data.api.UniformDistApi
import com.uniformdist.app.data.model.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OutfitRepository @Inject constructor(
    private val api: UniformDistApi
) {
    suspend fun processOutfit(imageBase64: String): ProcessOutfitResponse {
        return api.processOutfit(request = ProcessOutfitRequest(image = imageBase64))
    }

    suspend fun processManualCrop(
        originalImageBase64: String,
        shirtImageBase64: String?,
        pantsImageBase64: String?
    ): ProcessOutfitResponse {
        return api.processManualCrop(
            request = ProcessManualCropRequest(
                original_image = originalImageBase64,
                shirt_image = shirtImageBase64,
                pants_image = pantsImageBase64
            )
        )
    }

    suspend fun confirmMatch(
        itemId: String,
        itemType: String,
        originalPhotoUrl: String,
        similarityScore: Double? = null,
        embedding: List<Double>? = null,
        croppedUrl: String? = null,
        wornAt: String? = null
    ): ConfirmMatchResponse {
        return api.confirmMatch(
            request = ConfirmMatchRequest(
                item_id = itemId,
                item_type = itemType,
                original_photo_url = originalPhotoUrl,
                similarity_score = similarityScore,
                embedding = embedding,
                cropped_url = croppedUrl,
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

    suspend fun addNewItem(
        itemType: String,
        croppedImageUrl: String,
        embedding: List<Double>,
        originalPhotoUrl: String,
        logWear: Boolean
    ): AddNewItemResponse {
        return api.addNewItem(
            request = AddNewItemRequest(
                item_type = itemType,
                cropped_image_url = croppedImageUrl,
                embedding = embedding,
                original_photo_url = originalPhotoUrl,
                log_wear = logWear
            )
        )
    }
}
