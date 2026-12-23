package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val RADAR = "radar_dashboard"
    const val RANKINGS = "top_opportunities"
    const val EXPLORER = "game_explorer"
    const val RESEARCH = "research_workspace"
    const val TRACKER = "redemption_tracker"
    const val SETTINGS = "settings"
    const val PROFILE = "platform_profile/{platformId}"

    fun profile(platformId: String): String = "platform_profile/$platformId"
}

data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val PRIMARY_DESTINATIONS: List<NavDestination> = listOf(
    NavDestination(Routes.RADAR, "Radar", Icons.Filled.Radar, Icons.Outlined.Radar, "nav_radar"),
    NavDestination(Routes.RANKINGS, "Rankings", Icons.Filled.Leaderboard, Icons.Outlined.Leaderboard, "nav_rankings"),
    NavDestination(Routes.EXPLORER, "Explorer", Icons.Filled.TravelExplore, Icons.Outlined.TravelExplore, "nav_explorer"),
    NavDestination(Routes.RESEARCH, "Research", Icons.Filled.Science, Icons.Outlined.Science, "nav_research"),
    NavDestination(Routes.TRACKER, "Tracker", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_tracker")
)
