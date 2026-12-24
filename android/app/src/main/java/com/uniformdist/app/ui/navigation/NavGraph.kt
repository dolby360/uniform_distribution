package com.uniformdist.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.uniformdist.app.ui.screens.camera.CameraScreen
import com.uniformdist.app.ui.screens.crop.CropScreen
import com.uniformdist.app.ui.screens.itemdetail.ItemDetailScreen
import com.uniformdist.app.ui.screens.itemslist.ItemsListScreen

@Composable
fun NavGraph(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Screen.ItemsList.route) {
        composable(Screen.ItemsList.route) {
            ItemsListScreen(
                onAddItem = { itemType ->
                    navController.navigate(Screen.Camera.createRoute(itemType))
                },
                onItemDetail = { itemId ->
                    navController.navigate(Screen.ItemDetail.createRoute(itemId))
                }
            )
        }
        composable(
            route = Screen.Camera.route,
            arguments = listOf(navArgument("itemType") { type = NavType.StringType })
        ) {
            val itemType = it.arguments?.getString("itemType") ?: ""
            CameraScreen(
                itemType = itemType,
                onNavigateBack = { navController.popBackStack() },
                onPhotoReady = { imageUri ->
                    navController.navigate(Screen.Crop.createRoute(itemType, imageUri))
                }
            )
        }
        composable(
            route = Screen.Crop.route,
            arguments = listOf(
                navArgument("itemType") { type = NavType.StringType },
                navArgument("imageUri") { type = NavType.StringType }
            )
        ) {
            CropScreen(
                itemType = it.arguments?.getString("itemType") ?: "",
                imageUri = it.arguments?.getString("imageUri") ?: "",
                onSaved = {
                    navController.popBackStack(Screen.ItemsList.route, inclusive = false)
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.ItemDetail.route,
            arguments = listOf(navArgument("itemId") { type = NavType.StringType })
        ) {
            ItemDetailScreen(
                onBack = { navController.popBackStack() },
                onItemDeleted = { navController.popBackStack() }
            )
        }
    }
}
