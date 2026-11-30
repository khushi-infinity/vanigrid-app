package com.vanigrid.ui.memories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.vanigrid.domain.MemoryItem
import com.vanigrid.ui.theme.VaniGridColors

@Composable
fun MemoriesScreen(
    memories: List<MemoryItem>,
    onAskByVoice: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()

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
                ListHeader {
                    Text(
                        text = "Memories",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.TextPrimary,
                    )
                }
            }

            item {
                FilledTonalButton(
                    onClick = onAskByVoice,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                    label = { Text("Ask About Notes", fontSize = 13.sp) },
                )
            }

            if (memories.isEmpty()) {
                item {
                    Text(
                        text = "No personal notes saved yet. Say 'Remember that...' to save one.",
                        fontSize = 13.sp,
                        color = VaniGridColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            items(memories, key = { it.id }) { memory ->
                Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = memory.category.replace("_", " ").uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.PrimaryTeal,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = memory.content,
                        fontSize = 14.sp,
                        color = VaniGridColors.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledIconButton(
                        onClick = { onDelete(memory.id) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete memory",
                        )
                    }
                }
            }
        }
    }
}
