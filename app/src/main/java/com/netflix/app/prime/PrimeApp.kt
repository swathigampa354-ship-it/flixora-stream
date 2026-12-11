package com.netflix.app.prime

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.DlStatus
import com.netflix.app.prime.ui.components.BrandMark
import com.netflix.app.prime.ui.details.DetailsScreen
import com.netflix.app.prime.ui.home.HomeScreen
import com.netflix.app.prime.ui.library.DownloadsScreen
import com.netflix.app.prime.ui.library.MyStuffScreen
import com.netflix.app.prime.ui.player.PrimeWebPlayer
import com.netflix.app.prime.ui.search.SearchScreen
import com.netflix.app.prime.ui.settings.SettingsScreen
import com.netflix.app.prime.ui.settings.SettingsSubScreen
import com.netflix.app.prime.ui.theme.SB
import com.netflix.app.prime.ui.theme.PrimeTheme

@Composable
fun PrimeApp(onExit: () -> Unit) {
    PrimeTheme { PrimeShell(onExit) }
}

private val tabRoutes = listOf("home", "browse", "mystuff", "downloads", "search")

@Composable
fun PrimeShell(onExit: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    androidx.activity.compose.BackHandler(enabled = route == "home") { onExit() }
    val showBar = route in tabRoutes || route?.startsWith("settings") == true

    fun open(id: String) = nav.navigate("details/$id")
    fun play(id: String, s: Int, e: Int) = nav.navigate("player/$id/$s/$e")
    fun restart(id: String) {
        com.netflix.app.prime.data.AppState.clearProgress(id)
        val t = com.netflix.app.prime.data.PrimeRepo.titleOrStub(id)
        if (t.seasons.isNotEmpty()) nav.navigate("player/$id/${t.seasons.first().number}/1?restart=true") else nav.navigate("player/$id/0/0?restart=true")
    }
    fun playDefault(id: String) {
        val t = com.netflix.app.prime.data.PrimeRepo.titleOrStub(id)
        val pr = com.netflix.app.prime.data.AppState.progressFor(id)
        when {
            pr != null && pr.season > 0 -> play(id, pr.season, pr.episode)
            t.seasons.isNotEmpty() -> play(id, t.seasons.last().number, 1)
            else -> play(id, 0, 0)
        }
    }

    Scaffold(
        containerColor = SB.Bg,
        contentWindowInsets = WindowInsets(0),
        bottomBar = { if (showBar) BottomBar(nav, route) },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            composable("home") { HomeScreen(onOpen = ::open, onPlay = ::playDefault, onRestart = ::restart) }
            composable("browse") { HomeScreen(onOpen = ::open, onPlay = ::playDefault, onRestart = ::restart, browse = true) }
            composable("search") { SearchScreen(onOpen = ::open) }
            composable("downloads") { DownloadsScreen(onPlay = ::play, onBrowse = { switchTab(nav, "home") }) }
            composable("mystuff") {
                MyStuffScreen(onOpen = ::open, onSettings = { nav.navigate("settings") }, onBrowse = { switchTab(nav, "home") })
            }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }, onPage = { nav.navigate("settings/$it") }) }
            composable("settings/{page}", arguments = listOf(navArgument("page") { type = NavType.StringType })) {
                SettingsSubScreen(
                    it.arguments!!.getString("page")!!,
                    onBack = { nav.popBackStack() },
                    onPage = { p -> nav.navigate("settings/$p") },
                )
            }
            composable("details/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                DetailsScreen(
                    id = it.arguments!!.getString("id")!!,
                    onBack = { nav.popBackStack() },
                    onOpen = ::open,
                    onPlay = ::play,
                    onRestart = ::restart,
                )
            }
            composable(
                "player/{id}/{s}/{e}?restart={restart}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("s") { type = NavType.IntType },
                    navArgument("e") { type = NavType.IntType },
                    navArgument("restart") { type = NavType.BoolType; defaultValue = false },
                ),
            ) {
                val a = it.arguments!!
                PrimeWebPlayer(a.getString("id")!!, a.getInt("s"), a.getInt("e"), onBack = { nav.popBackStack() })
            }
        }
    }
}

private fun switchTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    val activeDownloads = AppState.downloads.values.count { it.status != DlStatus.Done }
    Row(
        Modifier.fillMaxWidth().background(SB.Bg).navigationBarsPadding().height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabRoutes.forEach { r ->
            val selected = route == r || (r == "mystuff" && route?.startsWith("settings") == true)
            val tint = if (selected) Color.White else SB.TextDim
            Box(
                Modifier.weight(1f).fillMaxHeight().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) { switchTab(nav, r) },
                contentAlignment = Alignment.Center,
            ) {
                val barW by animateDpAsState(if (selected) 34.dp else 0.dp, label = "bar")
                Box(Modifier.align(Alignment.TopCenter).width(barW).height(3.dp).clip(RoundedCornerShape(2.dp)).background(SB.Accent))
                when (r) {
                    "home" -> Icon(if (selected) Icons.Filled.Home else Icons.Outlined.Home, "Home", tint = tint, modifier = Modifier.size(30.dp))
                    "browse" -> BrandMark(size = 16.sp, color = if (selected) Color.White else SB.TextDim)
                    "mystuff" -> Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF7FD6F2), SB.Accent, Color(0xFF0B5E78))))
                            .then(if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                        contentAlignment = Alignment.BottomCenter,
                    ) { Icon(Icons.Filled.Person, "My Stuff", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(32.dp)) }
                    "downloads" -> BadgedBox(badge = {
                        if (activeDownloads > 0) Badge(containerColor = SB.Accent, contentColor = Color.Black) { Text("$activeDownloads") }
                    }) { Icon(Icons.Outlined.FileDownload, "Downloads", tint = tint, modifier = Modifier.size(30.dp)) }
                    "search" -> Icon(Icons.Filled.Search, "Search", tint = tint, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}
