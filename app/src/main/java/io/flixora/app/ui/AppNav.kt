package io.flixora.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.runtime.LaunchedEffect
import io.flixora.app.ui.components.BottomSection
import io.flixora.app.ui.components.FlixoraBottomBar
import io.flixora.app.ui.screens.*

object Routes {
    const val SPLASH = "splash"
    const val PROFILES = "profiles"
    const val PROFILES_EDIT = "profiles?edit={edit}"
    const val MAIN = "main"
    const val MY = "my"
    const val DETAIL = "detail/{id}?download={download}"
    const val PLAYER = "player/{id}?ep={ep}&download={download}"
    const val SEARCH = "search"
    const val BROWSE = "browse/{kind}/{genre}"
    const val MY_LIST = "mylist"
    const val NEW_HOT = "newhot"
    const val DOWNLOADS = "downloads"
    const val BACKEND = "backend"
    fun detail(id: String, download: Boolean = false) = "detail/$id?download=${if (download) 1 else 0}"
    fun player(id: String, ep: String? = null, download: Boolean = false) =
        "player/$id?ep=${ep.orEmpty()}&download=${if (download) 1 else 0}"
    fun browse(kind: String, genre: String) = "browse/$kind/${android.net.Uri.encode(genre)}"

    fun profiles(edit: Boolean = false) = if (edit) "profiles?edit=true" else PROFILES
}

class Nav(val c: NavHostController) {
    fun detail(id: String, download: Boolean = false) = c.navigate(Routes.detail(id, download))
    fun play(id: String, ep: String? = null, download: Boolean = false) = c.navigate(Routes.player(id, ep, download))
    fun search() = c.navigate(Routes.SEARCH) { launchSingleTop = true }
    fun browse(kind: String, genre: String = "all") = c.navigate(Routes.browse(kind, genre))
    fun myList() = c.navigate(Routes.MY_LIST)
    fun newHot() = c.navigate(Routes.NEW_HOT) { launchSingleTop = true }
    fun downloads() = c.navigate(Routes.DOWNLOADS)
    fun backend() = c.navigate(Routes.BACKEND) { launchSingleTop = true }
    fun home() = c.navigate(Routes.MAIN) {
        popUpTo(Routes.MAIN) { inclusive = false }
        launchSingleTop = true
    }
    fun my() = c.navigate(Routes.MY) { launchSingleTop = true }
    fun profiles(edit: Boolean = false) = c.navigate(Routes.profiles(edit)) { popUpTo(Routes.MAIN) { inclusive = true } }


    fun back() = c.popBackStack()
}

@Composable
fun AppNav() {
    // The self-updater (GitHub Release polling + APK install) was removed with
    // the NetMirror backend: it required REQUEST_INSTALL_PACKAGES and shipped an
    // unsigned download path. Distribution now goes through the store/CI only.

    val controller = rememberNavController()
    val nav = Nav(controller)
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBottomBar = route in setOf(
        Routes.MAIN,
        Routes.MY,
        Routes.SEARCH,
        Routes.DETAIL,
        Routes.BROWSE,
        Routes.MY_LIST,
        Routes.DOWNLOADS,
    )
    val section = when (route) {
        Routes.SEARCH -> BottomSection.SEARCH
        Routes.MY, Routes.MY_LIST, Routes.DOWNLOADS -> BottomSection.MY
        else -> BottomSection.HOME
    }
    Box(Modifier.fillMaxSize().background(Color.Black).imePadding()) {
        NavHost(
            controller, startDestination = Routes.SPLASH,
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 6 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) },
        ) {
            composable(Routes.SPLASH) {
                SplashScreen {
                    // No sign-in: go straight to local profile selection.
                    controller.navigate(Routes.PROFILES) { popUpTo(Routes.SPLASH) { inclusive = true } }
                }
            }
            composable(Routes.PROFILES) {
                ProfilesScreen {
                    controller.navigate(Routes.MAIN) { popUpTo(Routes.PROFILES) { inclusive = true } }
                }
            }
            composable(
                Routes.PROFILES_EDIT,
                arguments = listOf(navArgument("edit") { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
                ProfilesScreen(startEditing = entry.arguments?.getBoolean("edit") == true) {
                    controller.navigate(Routes.MAIN) { popUpTo(Routes.PROFILES) { inclusive = true } }
                }
            }
            composable(Routes.MAIN) { HomeScreen(nav) }
            composable(Routes.MY) { MyScreen(nav) }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument("download") { type = NavType.StringType; defaultValue = "0" }),
                enterTransition = { slideInVertically(tween(300)) { it / 3 } + fadeIn(tween(250)) },
                popExitTransition = { slideOutVertically(tween(250)) { it / 3 } + fadeOut(tween(200)) },
            ) {
                DetailScreen(
                    id = it.arguments?.getString("id")!!,
                    nav = nav,
                    autoDownload = it.arguments?.getString("download") == "1",
                )
            }
            composable(
                Routes.PLAYER,
                enterTransition = { fadeIn(tween(200)) },
            ) {
                PlayerScreen(
                    id = it.arguments?.getString("id")!!,
                    episodeId = it.arguments?.getString("ep")?.takeIf { ep -> ep.isNotBlank() },
                    startDownload = it.arguments?.getString("download") == "1",
                    nav = nav,
                )
            }
            composable(Routes.SEARCH) { SearchScreen(nav) }
            composable(Routes.BROWSE) {
                BrowseScreen(
                    it.arguments?.getString("kind")!!,
                    android.net.Uri.decode(it.arguments?.getString("genre")!!),
                    nav,
                )
            }
            composable(Routes.MY_LIST) { MyListScreen(nav) }
            composable(Routes.NEW_HOT) { NewHotScreen(nav) }
            composable(Routes.DOWNLOADS) { DownloadsScreen(nav) }
            composable(Routes.BACKEND) { BackendScreen(nav) }
        }

        if (showBottomBar) {
            FlixoraBottomBar(
                selected = section,
                onHome = { nav.home() },
                onSearch = { nav.search() },
                onMy = { nav.my() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
