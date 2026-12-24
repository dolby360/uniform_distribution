package com.uniformdist.app.data.api

import com.uniformdist.app.data.model.*
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

interface UniformDistApi {

    /** Logs a wear (the endpoint name dates from the removed photo matching). */
    @POST
    suspend fun confirmMatch(
        @Url url: String = ApiConfig.CONFIRM_MATCH_URL,
        @Body request: ConfirmMatchRequest
    ): ConfirmMatchResponse

    @POST
    suspend fun addNewItem(
        @Url url: String = ApiConfig.ADD_NEW_ITEM_URL,
        @Body request: AddNewItemRequest
    ): AddNewItemResponse

    @GET
    suspend fun getStatistics(
        @Url url: String = ApiConfig.STATISTICS_URL
    ): StatisticsResponse

    @GET
    suspend fun getItemImages(
        @Url url: String = ApiConfig.GET_ITEM_IMAGES_URL,
        @Query("item_id") itemId: String
    ): ItemImagesResponse

    @POST
    suspend fun deleteItemImage(
        @Url url: String = ApiConfig.DELETE_ITEM_IMAGE_URL,
        @Body request: DeleteItemImageRequest
    ): DeleteItemImageResponse

    @POST
    suspend fun deleteItem(
        @Url url: String = ApiConfig.DELETE_ITEM_URL,
        @Body request: DeleteItemRequest
    ): DeleteItemResponse

    @GET
    suspend fun listItems(
        @Url url: String = ApiConfig.LIST_ITEMS_URL
    ): ListItemsResponse

    @POST
    suspend fun setItemSeason(
        @Url url: String = ApiConfig.SET_ITEM_SEASON_URL,
        @Body request: SetItemSeasonRequest
    ): SetItemSeasonResponse
}
