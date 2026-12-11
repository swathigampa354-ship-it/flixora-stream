package com.netflix.app.prime.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Audio languages Prime offers as a second download track, as on the site. */
private val extraLanguages = listOf("हिन्दी", "తెలుగు", "ಕನ್ನಡ", "മലയാളം")

/**
 * "Additional audio language" sheet shown when Download is tapped on a Prime
 * title: the primary language is always included, one extra track can be added,
 * and the choice can be made the default for future downloads.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioLanguageSheet(
    primaryLanguage: String,
    onDismiss: () -> Unit,
    onStart: (extra: String?, setAsDefault: Boolean) -> Unit,
) {
    var extra by remember { mutableStateOf<String?>(null) }
    var asDefault by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF070A0E),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 38.dp, height = 4.dp)
                    .clip(CircleShape).background(Color(0xFF6E7A86)),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Additional audio language",
                    color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Filled.Close, "Close", tint = Color(0xFFC9D1D9),
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(4.dp).size(26.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF232A32)))
            Spacer(Modifier.height(16.dp))
            Text(
                "$primaryLanguage will be downloaded for this video. Additional languages can be included " +
                    "with your download. This can be changed anytime by going to Settings.",
                color = Color(0xFFC3CBD4), fontSize = 15.sp, lineHeight = 22.sp,
            )
            Spacer(Modifier.height(12.dp))

            LanguageRow("No additional language", extra == null) { extra = null }
            extraLanguages.forEach { language ->
                LanguageRow(language, extra == language) { extra = language }
            }

            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color.White).clickable { onStart(extra, asDefault) },
                contentAlignment = Alignment.Center,
            ) {
                Text("Start download", color = Color.Black, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(21.dp).clip(RoundedCornerShape(3.dp))
                        .border(2.dp, Color.White, RoundedCornerShape(3.dp))
                        .clickable { asDefault = !asDefault },
                    contentAlignment = Alignment.Center,
                ) {
                    if (asDefault) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(9.dp))
                Text("Set as default", color = Color.White, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun LanguageRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = Color(0xFF1F80E0),
                unselectedColor = Color(0xFFB9C2CB),
            ),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 17.sp)
    }
}
