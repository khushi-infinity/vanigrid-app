package com.vanigrid.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.vanigrid.ui.VaniGridUiState
import com.vanigrid.ui.theme.VaniGridColors
import java.util.Calendar

private fun greetingForCurrentHour(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
fun HomeScreen(
    uiState: VaniGridUiState,
    onMicClick: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenMemories: () -> Unit,
    onOpenLanguage: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val statusColor = when {
        !uiState.backendConnected -> VaniGridColors.ListeningRed
        !uiState.isSpeechServiceAvailable -> VaniGridColors.DevAmber
        else -> VaniGridColors.SuccessGreen
    }

    ScreenScaffold(
        scrollState = listState,
        timeText = { TimeText() },
    ) {
        TransformingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = greetingForCurrentHour(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = VaniGridColors.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                        Text(
                            text = "${uiState.selectedLanguage.nativeLabel} · ${uiState.statusSummary}",
                            fontSize = 11.sp,
                            color = VaniGridColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Primary large circular microphone control
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FilledIconButton(
                        onClick = onMicClick,
                        modifier = Modifier.size(84.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = VaniGridColors.PrimaryTeal,
                            contentColor = VaniGridColors.OnPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Tap to speak to VaniGrid",
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap to Speak",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.TextPrimary,
                    )
                }
            }

            // Next upcoming reminder preview
            item {
                val upcoming = uiState.upcomingReminder
                Card(
                    onClick = onOpenReminders,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Next Reminder",
                        fontSize = 11.sp,
                        color = VaniGridColors.PrimaryTeal,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = upcoming?.title ?: "No upcoming reminders",
                        fontSize = 14.sp,
                        color = VaniGridColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Clear, large watch navigation actions
            item {
                FilledTonalButton(
                    onClick = onOpenReminders,
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                        )
                    },
                    label = {
                        val pendingCount = uiState.reminders.count { it.status == "PENDING" }
                        Text("Reminders ($pendingCount)", fontSize = 14.sp)
                    },
                )
            }

            item {
                FilledTonalButton(
                    onClick = onOpenMemories,
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text("Memories (${uiState.memories.size})", fontSize = 14.sp)
                    },
                )
            }

            item {
                Button(
                    onClick = onOpenLanguage,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text("Language: ${uiState.selectedLanguage.displayName}", fontSize = 13.sp)
                    },
                )
            }
        }
    }
}
