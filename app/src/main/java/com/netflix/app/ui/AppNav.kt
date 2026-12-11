package com.netflix.app.ui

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
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.netflix.app.BuildConfig
import com.netflix.app.data.Updater
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import com.netflix.app.data.NetMirrorSession
import com.netflix.app.prime.PrimeApp
import com.netflix.app.ui.components.BottomSection
import com.netflix.app.ui.components.NetflixBottomBar
import com.netflix.app.ui.screens.*

object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val PROFILES = "profiles"
    const val PROFILES_EDIT = "profiles?edit={edit}"
    const val MAIN = "main"
    const val MY = "my"
    const val DETAIL = "detail/{id}?download={download}"
    const val PLAYER = "player/{id}?ep={ep}&download={download}"
    const val WEB = "web?url={url}"
    const val SEARCH = "search"
    const val BROWSE = "browse/{kind}/{genre}"
    const val MY_LIST = "mylist"
    const val NEW_HOT = "newhot"
    const val PRIME = "prime"
    const val DOWNLOADS = "downloads"
    const val OFFLINE = "offline/{id}"
    fun detail(id: String, download: Boolean = false) = "detail/$id?download=${if (download) 1 else 0}"
    fun player(id: String, ep: String? = null, download: Boolean = false) =
        "player/$id?ep=${ep.orEmpty()}&download=${if (download) 1 else 0}"
    fun web(url: String? = null) = "web?url=" + android.net.Uri.encode(url ?: "")
    fun browse(kind: String, genre: String) = "browse/$kind/${android.net.Uri.encode(genre)}"
    fun offline(id: String) = "offline/" + android.net.Uri.encode(id)
    fun profiles(edit: Boolean = false) = if (edit) "profiles?edit=true" else PROFILES
}

class Nav(val c: NavHostController) {
    fun detail(id: String, download: Boolean = false) = c.navigate(Routes.detail(id, download))
    fun play(id: String, ep: String? = null, download: Boolean = false) = c.navigate(Routes.player(id, ep, download))
    fun web(url: String? = null) = c.navigate(Routes.web(url))
    fun search() = c.navigate(Routes.SEARCH) { launchSingleTop = true }
    fun browse(kind: String, genre: String = "all") = c.navigate(Routes.browse(kind, genre))
    fun myList() = c.navigate(Routes.MY_LIST)
    fun newHot() = c.navigate(Routes.NEW_HOT) { launchSingleTop = true }
    fun prime() = c.navigate(Routes.PRIME)
    fun downloads() = c.navigate(Routes.DOWNLOADS)
    fun offline(id: String) = c.navigate(Routes.offline(id))
    fun home() = c.navigate(Routes.MAIN) {
        popUpTo(Routes.MAIN) { inclusive = false }
        launchSingleTop = true
    }
    fun my() = c.navigate(Routes.MY) { launchSingleTop = true }
    fun profiles(edit: Boolean = false) = c.navigate(Routes.profiles(edit)) { popUpTo(Routes.MAIN) { inclusive = true } }

    /** Drops the signed-in stack and opens the NetMirror sign-in WebView. */
    fun signIn() = c.navigate(Routes.LOGIN) { popUpTo(Routes.MAIN) { inclusive = true } }

    fun back() = c.popBackStack()
}

@Composable
fun AppNav() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }

    fun openBrowser(release: Updater.Release) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))) }
    }

    fun launchInstaller(apk: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun startUpdate(release: Updater.Release) {
        val url = release.apkUrl
        if (url == null) {
            openBrowser(release)
            update = null
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "Allow installs from this app, then tap Update again.", Toast.LENGTH_LONG).show()
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                )
            }
            return
        }
        downloading = true
        progress = -1
        scope.launch {
            val apk = Updater.downloadApk(context, url) { progress = it }
            downloading = false
            if (apk != null) {
                update = null
                launchInstaller(apk)
            } else {
                Toast.makeText(context, "Update download failed. Check your connection.", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun cleanNotes(raw: String): String = raw
        .replace("\uFEFF", "")
        .replace("**", "")
        .replace("###", "")
        .replace("##", "")
        .replace("#", "")
        .replace("`", "")
        .trim()
    LaunchedEffect(Unit) {
        val release = Updater.latest() ?: return@LaunchedEffect
        if (Updater.isNewer(release.version, BuildConfig.VERSION_NAME)) update = release
    }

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
                    // A stale signed_in flag with an empty cookie jar means the site
                    // session is gone; send the operator back through sign-in.
                    val next = if (NetMirrorSession.signedIn && NetMirrorSession.hasCookies()) {
                        Routes.PROFILES
                    } else {
                        Routes.LOGIN
                    }
                    controller.navigate(next) { popUpTo(Routes.SPLASH) { inclusive = true } }
                }
            }
            composable(Routes.LOGIN) {
                LoginScreen(
                    onDone = {
                        controller.navigate(Routes.PROFILES) { popUpTo(Routes.LOGIN) { inclusive = true } }
                    },
                    onSkip = {
                        controller.navigate(Routes.PROFILES) { popUpTo(Routes.LOGIN) { inclusive = true } }
                    },
                )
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
            composable(
                Routes.WEB,
                enterTransition = { fadeIn(tween(200)) },
            ) { WebPlayerScreen(it.arguments?.getString("url"), nav) }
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
            composable(Routes.PRIME) { PrimeApp(onExit = { nav.back() }) }
            composable(Routes.DOWNLOADS) { DownloadsScreen(nav) }
            composable(
                Routes.OFFLINE,
                enterTransition = { fadeIn(tween(200)) },
            ) {
                OfflinePlayerScreen(
                    downloadId = android.net.Uri.decode(it.arguments?.getString("id")!!),
                    nav = nav,
                )
            }
        }

        update?.let { release ->
            AlertDialog(
                onDismissRequest = { if (!downloading) update = null },
                containerColor = Color(0xFF1F1F1F),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFB3B3B3),
                title = { Text("Update available", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            "Version ${release.version} is available. You're on ${BuildConfig.VERSION_NAME}.",
                            fontSize = 14.sp,
                            color = Color(0xFFB3B3B3),
                        )
                        val notes = cleanNotes(release.notes)
                        if (notes.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                notes,
                                fontSize = 13.sp,
                                color = Color(0xFFD0D0D0),
                                modifier = Modifier
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                        }
                        if (downloading) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                if (progress >= 0) "Downloading $progress%" else "Starting download?",
                                fontSize = 13.sp,
                                color = Color(0xFFE50914),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !downloading,
                        onClick = { startUpdate(release) },
                    ) {
                        Text(
                            when {
                                !downloading -> "Update"
                                progress >= 0 -> "$progress%"
                                else -> "Downloading?"
                            },
                            color = Color(0xFFE50914),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(enabled = !downloading, onClick = { update = null }) {
                        Text("Later", color = Color.White)
                    }
                },
            )
        }

        if (showBottomBar) {
            NetflixBottomBar(
                selected = section,
                onHome = { nav.home() },
                onSearch = { nav.search() },
                onMy = { nav.my() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
