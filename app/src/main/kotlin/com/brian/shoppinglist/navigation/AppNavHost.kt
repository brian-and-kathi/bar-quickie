package com.brian.shoppinglist.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.brian.shoppinglist.ui.screens.ShoppingScreen
import com.brian.shoppinglist.viewmodel.ShoppingViewModel

@Composable
fun AppNavHost(
    navController: NavHostController,
    viewModel: ShoppingViewModel,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = NavRoutes.LIST,
        modifier = modifier
    ) {
        composable(NavRoutes.LIST) {
            ShoppingScreen(viewModel = viewModel)
        }
    }
}
