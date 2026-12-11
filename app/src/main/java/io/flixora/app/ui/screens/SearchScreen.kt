package io.flixora.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.flixora.app.data.AppState
import io.flixora.app.data.Catalogue
import io.flixora.app.data.toTitle
import io.flixora.app.data.Title
import io.flixora.app.ui.Nav
import io.flixora.app.ui.components.AppIcons
import io.flixora.app.ui.components.PlayCircleButton
import io.flixora.app.ui.components.Poster
import io.flixora.app.ui.components.PosterCard
import io.flixora.app.ui.theme.FxColors
import io.flixora.app.util.runCatchingCancellable
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(nav: Nav) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Title>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }

    BackHandler { nav.back() }

    // The mic opens the system voice recogniser; no recording permission is
    // needed because the recogniser app owns the microphone.
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) q = spoken
        }
    }
    fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Search shows and movies")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }
        runCatching { voice.launch(intent) }
    }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        Catalogue.home()
    }

    LaunchedEffect(q, retry) {
        val query = q.trim()
        if (query.isBlank()) {
            results = emptyList()
            searching = false
            error = null
            return@LaunchedEffect
        }
        searching = false
        delay(350)
        searching = true
        error = null
        runCatchingCancellable { Catalogue.search(query).results.map { item -> item.toTitle() } }
            .onSuccess { results = it }
            .onFailure {
                results = emptyList()
                error = it.message ?: "Search failed"
            }
        searching = false
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                AppIcons.Back, "Back", tint = Color.White,
                modifier = Modifier.size(42.dp).clip(CircleShape).clickable { nav.back() }.padding(8.dp),
            )
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier.weight(1f).height(46.dp).clip(CircleShape).background(Color(0xFF1F1F1F))
                    .padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Search, null, tint = Color(0xFF9C9C9C), modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) {
                        Text("Search shows and movies", color = Color(0xFF9C9C9C), fontSize = 15.sp, maxLines = 1)
                    }
                    BasicTextField(
                        q, { q = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (q.isNotEmpty()) {
                    Icon(
                        AppIcons.Close, "Clear", tint = Color(0xFF9C9C9C),
                        modifier = Modifier.size(30.dp).clip(CircleShape).clickable { q = "" }.padding(6.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                AppIcons.Mic, "Voice search", tint = Color.White,
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable { startVoiceSearch() }.padding(7.dp),
            )
        }

        when {
            searching -> Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = FxColors.Red)
            }
            error != null -> Column(
                Modifier.fillMaxWidth().padding(top = 80.dp, start = 32.dp, end = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Search failed", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(error.orEmpty(), color = FxColors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                Text(
                    "Retry",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(Color.White).clickable { retry++ }
                        .padding(horizontal = 28.dp, vertical = 10.dp),
                )
            }
            q.isBlank() -> {
                val recommended = Catalogue.rows.firstOrNull { it.title == "Top Searches" }?.items
                    ?.takeIf { it.isNotEmpty() } ?: Catalogue.catalog.take(20)
                Text(
                    "Recommended Shows & Movies",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp),
                )
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 110.dp)) {
                    items(recommended, key = { it.id }) { t -> SearchRow(t, nav) }
                }
            }
            results.isEmpty() -> Column(
                Modifier.fillMaxWidth().padding(top = 80.dp, start = 32.dp, end = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No results on NetMirror.", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Try the exact title.", color = FxColors.TextSecondary, fontSize = 14.sp)
            }
            else -> {
                Text(
                    "${results.size} results",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp),
                )
                LazyVerticalGrid(
                    GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(results, key = { it.id }) { t -> PosterCard(t, width = 200.dp) { nav.detail(t.id) } }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(t: Title, nav: Nav) {
    Row(
        Modifier.fillMaxWidth().clickable { nav.detail(t.id) }.padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(
            t.backdrop.ifBlank { t.poster },
            Modifier.width(132.dp).aspectRatio(16f / 9f),
            4.dp,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            t.name,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        PlayCircleButton { nav.play(t.id, AppState.resumePlayId(t.id)) }
    }
}
