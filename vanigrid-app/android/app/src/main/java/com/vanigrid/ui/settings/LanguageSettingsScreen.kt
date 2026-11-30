package com.vanigrid.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.vanigrid.R
import com.vanigrid.domain.VoiceLanguage
import com.vanigrid.ui.theme.VaniGridColors

@Composable
fun LanguageSettingsScreen(
    selectedLanguage: VoiceLanguage,
    languageNotice: String?,
    onSelectLanguage: (VoiceLanguage) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()

    ScreenScaffold(
        scrollState = listState,
        timeText = { TimeText() },
    ) {
        TransformingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ListHeader {
                    Text(
                        text = "Select Language",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.TextPrimary,
                    )
                }
            }

            if (!languageNotice.isNullOrBlank()) {
                item {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = languageNotice,
                            fontSize = 12.sp,
                            color = VaniGridColors.DevAmber,
                        )
                    }
                }
            }

            items(VoiceLanguage.entries, key = { it.bcp47 }) { lang ->
                val isSelected = lang == selectedLanguage
                Button(
                    onClick = { onSelectLanguage(lang) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (isSelected) {
                        ButtonDefaults.buttonColors(
                            containerColor = VaniGridColors.PrimaryTeal,
                            contentColor = VaniGridColors.OnPrimary,
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    icon = if (isSelected) {
                        { Icon(Icons.Rounded.Check, contentDescription = "Selected") }
                    } else {
                        null
                    },
                    label = {
                        Text(
                            text = "${lang.nativeLabel} (${lang.displayName})",
                            fontSize = 14.sp,
                        )
                    },
                )
            }

            item {
                Text(
                    text = stringResource(R.string.speech_processing_notice),
                    fontSize = 11.sp,
                    color = VaniGridColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
