package com.uniformdist.app.data.model

import com.squareup.moshi.JsonClass

// --- Process Outfit ---

@JsonClass(generateAdapter = true)
data class ProcessOutfitRequest(
    val image: String  // base64-encoded JPEG
)

@JsonClass(generateAdapter = true)
data class ItemMatchResult(
    val matched: Boolean,
    val item_id: String? = null,
    val similarity: Double? = null,
    val image_url: String? = null,
    val cropped_url: String? = null,
    val embedding: List<Double>? = null
)

@JsonClass(generateAdapter = true)
data class ProcessOutfitResponse(
    val success: Boolean,
    val shirt: ItemMatchResult? = null,
    val pants: ItemMatchResult? = null,
    val original_photo_url: String? = null,
    val error: String? = null
)

// --- Process Manual Crop ---

@JsonClass(generateAdapter = true)
data class ProcessManualCropRequest(
    val original_image: String,
    val shirt_image: String? = null,
    val pants_image: String? = null
)

// --- Confirm Match ---

@JsonClass(generateAdapter = true)
data class ConfirmMatchRequest(
    val item_id: String,
    val item_type: String,
    val original_photo_url: String,
    val similarity_score: Double? = null,
    val embedding: List<Double>? = null,
    val cropped_url: String? = null,
    val worn_at: String? = null
)

@JsonClass(generateAdapter = true)
data class ConfirmMatchResponse(
    val success: Boolean,
    val item_id: String,
    val wear_count: Int,
    val last_worn: String? = null
)

// --- Add New Item ---

@JsonClass(generateAdapter = true)
data class AddNewItemRequest(
    val item_type: String,
    val cropped_image_url: String,
    val embedding: List<Double>,
    val original_photo_url: String,
    val log_wear: Boolean
)

@JsonClass(generateAdapter = true)
data class AddNewItemResponse(
    val success: Boolean,
    val item_id: String
)

// --- Statistics ---

@JsonClass(generateAdapter = true)
data class ItemStats(
    val id: String,
    val type: String,
    val image_url: String,
    val wear_count: Int,
    val last_worn: String?,
    val days_since_worn: Int?
)

@JsonClass(generateAdapter = true)
data class Totals(
    val total_shirts: Int,
    val total_pants: Int,
    val total_items: Int,
    val total_wears: Int
)

@JsonClass(generateAdapter = true)
data class StatisticsResponse(
    val most_worn: List<ItemStats>,
    val least_worn: List<ItemStats>,
    val not_worn_30_days: List<ItemStats>,
    val totals: Totals,
    val wear_frequency: Map<String, Int>
)

// --- Item Detail ---

@JsonClass(generateAdapter = true)
data class ItemImagesResponse(
    val success: Boolean,
    val item_id: String? = null,
    val type: String? = null,
    val image_urls: List<String>? = null,
    val image_count: Int? = null,
    val wear_count: Int? = null,
    val last_worn: String? = null,
    val season: String? = null,
    val error: String? = null
)

// --- Item Season ---

/** Season tag a garment can carry; ALL means year-round (the backend default). */
enum class Season(val backendValue: String, val label: String) {
    ALL("all", "All year"),
    SUMMER("summer", "Summer"),
    WINTER("winter", "Winter");

    companion object {
        fun fromBackend(value: String?): Season =
            entries.firstOrNull { it.backendValue == value } ?: ALL
    }
}

@JsonClass(generateAdapter = true)
data class SetItemSeasonRequest(
    val item_id: String,
    val season: String  // "winter" | "summer" | "all"
)

@JsonClass(generateAdapter = true)
data class SetItemSeasonResponse(
    val success: Boolean,
    val item_id: String? = null,
    val season: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class DeleteItemImageRequest(
    val item_id: String,
    val image_index: Int
)

@JsonClass(generateAdapter = true)
data class DeleteItemImageResponse(
    val success: Boolean,
    val item_deleted: Boolean? = null,
    val item_id: String? = null,
    val remaining_images: Int? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class DeleteItemRequest(
    val item_id: String
)

@JsonClass(generateAdapter = true)
data class DeleteItemResponse(
    val success: Boolean,
    val item_deleted: Boolean? = null,
    val item_id: String? = null,
    val error: String? = null
)

// --- List Items ---

@JsonClass(generateAdapter = true)
data class ItemListEntry(
    val id: String,
    val image_url: String,
    val image_hash: String? = null,
    val wear_count: Int,
    val last_worn: String?,
    val days_since_worn: Int?,
    val season: String? = null,
    // Wears inside the backend's ranking window (last 6 weeks). Defaults so
    // cached responses from before this field existed still deserialize.
    val recent_wears: Int = 0
)

@JsonClass(generateAdapter = true)
data class ListItemsResponse(
    val shirts: List<ItemListEntry>,
    val pants: List<ItemListEntry>,
    // Season inferred from the last week's wear logs; null when it can't be
    // determined (mixed or no season-tagged wears).
    val current_season: String? = null
)
