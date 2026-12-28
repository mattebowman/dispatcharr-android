package com.dispatcharr.android.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.compose.runtime.LaunchedEffect
import com.dispatcharr.android.ui.player.PlayerScreen
import com.dispatcharr.android.ui.player.PlayerViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dispatcharr.android.AppContainer
import com.dispatcharr.android.ui.channels.ChannelsRoute
import com.dispatcharr.android.ui.channels.ChannelsViewModel
import com.dispatcharr.android.ui.favorites.FavoritesRoute
import com.dispatcharr.android.ui.favorites.FavoritesViewModel
import com.dispatcharr.android.ui.guide.GuideRoute
import com.dispatcharr.android.ui.guide.GuideViewModel
import com.dispatcharr.android.ui.search.SearchRoute
import com.dispatcharr.android.ui.search.SearchViewModel
import com.dispatcharr.android.ui.servers.ServerForm
import com.dispatcharr.android.ui.servers.ServersViewModel
import com.dispatcharr.android.ui.settings.SettingsRoute

object Dest {
    const val SERVER_SETUP = "server_setup"
    const val CHANNELS = "channels"
    const val GUIDE = "guide"
    const val SEARCH = "search"
    const val FAVORITES = "favorites"
    const val SETTINGS = "settings"

    /** In-app player. Args are URL-encoded channel name and stream URL. */
    const val PLAYER = "player/{channelId}/{channelNameEnc}/{streamUrlEnc}"
}

private val bottomTabs = listOf(
    Dest.CHANNELS to "Channels",
    Dest.GUIDE to "Guide",
    Dest.SEARCH to "Search",
    Dest.FAVORITES to "Favorites",
    Dest.SETTINGS to "Settings",
)

/**
 * Root navigation. Five tabs plus a server-setup screen reachable from
 * Settings (and shown automatically when no server is configured — handled
 * by the Channels tab's "no server" error state pointing at Settings).
 */
@Composable
fun DispatcharrNavHost(container: AppContainer) {
    val navController = rememberNavController()

    val serversViewModel = rememberViewModel {
        ServersViewModel(container.sessionManager, container.serverStore)
    }
    val channelsViewModel = rememberViewModel {
        ChannelsViewModel(
            clientProvider = { container.sessionManager.client() },
            favoritesStore = container.favoritesStore,
            serverIdProvider = { container.serverStore.currentActiveServerId() },
        )
    }
    val guideViewModel = rememberViewModel {
        GuideViewModel(
            clientProvider = { container.sessionManager.client() },
            favoritesStore = container.favoritesStore,
            serverIdProvider = { container.serverStore.currentActiveServerId() },
        )
    }
    val searchViewModel = rememberViewModel {
        SearchViewModel(
            clientProvider = { container.sessionManager.client() },
            favoritesStore = container.favoritesStore,
            serverIdProvider = { container.serverStore.currentActiveServerId() },
        )
    }
    val playerViewModel = rememberViewModel {
        PlayerViewModel(clientProvider = { container.sessionManager.client() })
    }
    val favoritesViewModel = rememberViewModel {
        FavoritesViewModel(
            clientProvider = { container.sessionManager.client() },
            favoritesStore = container.favoritesStore,
            serverStore = container.serverStore,
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.hierarchy?.any { it.route?.startsWith("player/") != true } == true &&
        bottomTabs.any { (route, _) ->
            currentDestination?.hierarchy?.any { it.route == route } == true
        }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { (route, label) ->
                        NavigationBarItem(
                            selected = currentDestination?.hierarchy?.any { it.route == route } == true,
                            onClick = {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tabIcon(route), contentDescription = label) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Dest.CHANNELS,
            modifier = Modifier.padding(padding),
        ) {
            composable(Dest.CHANNELS) {
                ChannelsRoute(
                    viewModel = channelsViewModel,
                    onPlayStream = { channel, stream ->
                        val name = java.net.URLEncoder.encode(channel.name, "UTF-8")
                        val url = java.net.URLEncoder.encode(stream.url.orEmpty(), "UTF-8")
                        navController.navigate("player/${channel.id}/$name/$url")
                    },
                )
            }
            composable(Dest.GUIDE) {
                GuideRoute(
                    viewModel = guideViewModel,
                    onPlayStream = { channel, stream ->
                        val name = java.net.URLEncoder.encode(channel.name, "UTF-8")
                        val url = java.net.URLEncoder.encode(stream.url.orEmpty(), "UTF-8")
                        navController.navigate("player/${channel.id}/$name/$url")
                    },
                )
            }
            composable(Dest.SEARCH) { SearchRoute(searchViewModel) }
            composable(Dest.FAVORITES) { FavoritesRoute(favoritesViewModel) }
            composable(Dest.SETTINGS) {
                SettingsRoute(serversViewModel) { /* server activated; user stays in Settings */ }
            }
            composable(
                route = Dest.PLAYER,
                arguments = listOf(
                    navArgument("channelId") { type = NavType.IntType },
                    navArgument("channelNameEnc") { type = NavType.StringType },
                    navArgument("streamUrlEnc") { type = NavType.StringType },
                ),
            ) { entry ->
                val channelId = entry.arguments?.getInt("channelId") ?: -1
                val channelName = entry.arguments?.getString("channelNameEnc").orEmpty()
                val streamUrl = entry.arguments?.getString("streamUrlEnc").orEmpty()
                LaunchedEffect(entry) {
                    playerViewModel.configure(
                        channelId = channelId.takeIf { it > 0 },
                        channelName = channelName,
                        streamUrl = streamUrl,
                    )
                }
                PlayerScreen(playerViewModel, onBack = { navController.popBackStack() })
            }
        }
    }
}

private fun tabIcon(route: String) = when (route) {
    Dest.CHANNELS -> Icons.Outlined.ViewList
    Dest.GUIDE -> Icons.Default.LiveTv
    Dest.SEARCH -> Icons.Default.Search
    Dest.FAVORITES -> Icons.Default.Star
    else -> Icons.Default.Settings
}
