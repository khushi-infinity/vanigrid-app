package com.vanigrid.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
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
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.vanigrid.domain.ReminderItem
import com.vanigrid.ui.theme.VaniGridColors

@Composable
fun RemindersScreen(
    reminders: List<ReminderItem>,
    onMarkCompleted: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val upcoming = reminders.filter { it.status == "PENDING" }
    val completed = reminders.filter { it.status == "COMPLETED" }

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
                        text = "Reminders",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.TextPrimary,
                    )
                }
            }

            if (reminders.isEmpty()) {
                item {
                    Text(
                        text = "No reminders saved yet. Tap the microphone on Home to add one.",
                        fontSize = 13.sp,
                        color = VaniGridColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            if (upcoming.isNotEmpty()) {
                item {
                    Text(
                        text = "Upcoming (${upcoming.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.PrimaryTeal,
                    )
                }
                items(upcoming, key = { it.id }) { reminder ->
                    ReminderRowCard(
                        reminder = reminder,
                        isCompleted = false,
                        onMarkCompleted = { onMarkCompleted(reminder.id) },
                        onDelete = { onDelete(reminder.id) },
                    )
                }
            }

            if (completed.isNotEmpty()) {
                item {
                    Text(
                        text = "Completed (${completed.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VaniGridColors.SuccessGreen,
                    )
                }
                items(completed, key = { it.id }) { reminder ->
                    ReminderRowCard(
                        reminder = reminder,
                        isCompleted = true,
                        onMarkCompleted = {},
                        onDelete = { onDelete(reminder.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderRowCard(
    reminder: ReminderItem,
    isCompleted: Boolean,
    onMarkCompleted: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = reminder.title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = VaniGridColors.TextPrimary,
        )
        if (!reminder.scheduledAt.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = reminder.scheduledAt.take(16).replace("T", " "),
                fontSize = 12.sp,
                color = VaniGridColors.TextSecondary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isCompleted) {
                FilledIconButton(
                    onClick = onMarkCompleted,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = VaniGridColors.SuccessGreen,
                        contentColor = VaniGridColors.OnPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Mark ${reminder.title} complete",
                    )
                }
            }
            FilledIconButton(
                onClick = onDelete,
                colors = IconButtonDefaults.filledTonalIconButtonColors(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete ${reminder.title}",
                )
            }
        }
    }
}
