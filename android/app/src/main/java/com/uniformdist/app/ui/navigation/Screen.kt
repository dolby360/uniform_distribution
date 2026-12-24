package com.uniformdist.app.ui.navigation

sealed class Screen(val route: String) {
    /** itemType is "shirt" or "pants". */
    data object Camera : Screen("camera/{itemType}") {
        fun createRoute(itemType: String): String = "camera/$itemType"
    }
    data object Crop : Screen("crop/{itemType}/{imageUri}") {
        fun createRoute(itemType: String, imageUri: String): String = "crop/$itemType/$imageUri"
    }
    data object ItemDetail : Screen("item_detail/{itemId}") {
        fun createRoute(itemId: String): String = "item_detail/$itemId"
    }
    data object ItemsList : Screen("items_list")
}
