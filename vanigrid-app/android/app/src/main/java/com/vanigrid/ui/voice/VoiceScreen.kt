package com.vanigrid.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.vanigrid.BuildConfig
import com.vanigrid.R
import com.vanigrid.domain.VoiceLanguage
import com.vanigrid.domain.VoiceStage
import com.vanigrid.ui.VaniGridUiState
import com.vanigrid.ui.theme.VaniGridColors

@Composable
fun VoiceScreen(
    uiState: VaniGridUiState,
    onRequestMicPermission: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onCancel: () -> Unit,
    onStopSpeaking: () -> Unit,
    onFallbackToEnglish: () -> Unit,
    onRunDevFixture: (String) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val stage = uiState.voiceStage
    val isBusy = stage == VoiceStage.RECOGNIZING ||
        stage == VoiceStage.UNDERSTANDING ||
        stage == VoiceStage.SAVING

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
            if (!uiState.hasMicPermission) {
                item {
                    Text(
                        text = "Microphone Access",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.mic_permission_rationale),
                        fontSize = 13.sp,
                        color = VaniGridColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                item {
                    Button(
                        onClick = onRequestMicPermission,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Allow Microphone", fontSize = 14.sp) },
                    )
                }
            } else {
                item {
                    Text(
                        text = stage.label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when (stage) {
                            VoiceStage.LISTENING -> VaniGridColors.ListeningRed
                            VoiceStage.ERROR -> VaniGridColors.ListeningRed
                            VoiceStage.SPEAKING -> VaniGridColors.SuccessGreen
                            else -> VaniGridColors.PrimaryTeal
                        },
                        textAlign = TextAlign.Center,
                    )
                }

                item {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(64.dp))
                    } else if (stage == VoiceStage.LISTENING) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledIconButton(
                                onClick = onStopListening,
                                modifier = Modifier.size(80.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = VaniGridColors.ListeningRed,
                                    contentColor = VaniGridColors.TextPrimary,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop listening and process speech",
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Speak naturally in ${uiState.selectedLanguage.displayName}",
                                fontSize = 12.sp,
                                color = VaniGridColors.TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        FilledIconButton(
                            onClick = onStartListening,
                            modifier = Modifier.size(76.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = VaniGridColors.PrimaryTeal,
                                contentColor = VaniGridColors.OnPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Start speaking",
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                }
            }

            // Live partial transcript while Android SpeechRecognizer is listening
            if (uiState.partialTranscript.isNotBlank()) {
                item {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Hearing...",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VaniGridColors.PrimaryTeal,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "\"${uiState.partialTranscript}\"",
                            fontSize = 14.sp,
                            color = VaniGridColors.TextSecondary,
                        )
                    }
                }
            }

            // Final transcript card
            if (uiState.transcript.isNotBlank()) {
                item {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = uiState.transcriptProviderLabel.ifBlank { "Transcript" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (uiState.isSimulatedTranscript) {
                                VaniGridColors.DevAmber
                            } else {
                                VaniGridColors.PrimaryTeal
                            },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "\"${uiState.transcript}\"",
                            fontSize = 14.sp,
                            color = VaniGridColors.TextPrimary,
                        )
                    }
                }
            }

            // Assistant spoken/visible response
            if (uiState.assistantResponse.isNotBlank()) {
                item {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "VaniGrid",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VaniGridColors.SuccessGreen,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = uiState.assistantResponse,
                            fontSize = 15.sp,
                            color = VaniGridColors.TextPrimary,
                        )
                    }
                }
            }

            if (uiState.ttsNotice != null) {
                item {
                    Text(
                        text = uiState.ttsNotice,
                        fontSize = 11.sp,
                        color = VaniGridColors.DevAmber,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Explicit error card + user-controlled fallback for unsupported languages
            if (uiState.errorMessage != null) {
                item {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = uiState.errorMessage,
                            fontSize = 13.sp,
                            color = VaniGridColors.ListeningRed,
                        )
                    }
                }
            }

            if (uiState.isSelectedLanguageUnsupported && uiState.selectedLanguage != VoiceLanguage.ENGLISH) {
                item {
                    Button(
                        onClick = onFallbackToEnglish,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        label = { Text("Switch to English (en-IN)", fontSize = 13.sp) },
                    )
                }
            }

            if (stage == VoiceStage.SPEAKING) {
                item {
                    FilledTonalButton(
                        onClick = onStopSpeaking,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(Icons.Rounded.VolumeOff, contentDescription = null) },
                        label = { Text("Stop Speaking", fontSize = 14.sp) },
                    )
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledIconButton(
                        onClick = onCancel,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                    }
                    if (uiState.hasMicPermission && !isBusy) {
                        FilledIconButton(
                            onClick = onStartListening,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry voice request")
                        }
                    }
                }
            }

            // Debug-only simulated fixtures when speech recognition service is unavailable on an emulator
            if (BuildConfig.ALLOW_DEV_FIXTURES && !uiState.isSpeechServiceAvailable && !isBusy) {
                item {
                    Text(
                        text = "DEV FIXTURES (SIMULATED — NOT LIVE SPEECH)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = VaniGridColors.DevAmber,
                        textAlign = TextAlign.Center,
                    )
                }
                item {
                    Button(
                        onClick = {
                            onRunDevFixture("Remind me to call my granddaughter tomorrow morning.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        label = { Text("Test: Call granddaughter", fontSize = 12.sp) },
                    )
                }
                item {
                    Button(
                        onClick = { onRunDevFixture("What do I need to do tomorrow?") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        label = { Text("Test: Tomorrow schedule", fontSize = 12.sp) },
                    )
                }
                item {
                    Button(
                        onClick = {
                            onRunDevFixture("Remember that I promised Ravi I would visit him on Sunday.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        label = { Text("Test: Save Ravi promise", fontSize = 12.sp) },
                    )
                }
            }
        }
    }
}
