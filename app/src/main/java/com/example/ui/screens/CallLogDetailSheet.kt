package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CallLogEntity
import com.example.data.CallOutcome
import com.example.data.CallUrgency
import com.example.data.decodeTranscript
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.TranscriptBubble
import com.example.ui.components.UrgencyBadge
import com.example.ui.components.formatCallDuration
import com.example.ui.components.formatFullTimestamp
import com.example.ui.theme.BlockCrimson
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.PhoneNumberTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallLogDetailSheet(
    log: CallLogEntity,
    onDismiss: () -> Unit,
    onSpeakSummary: (String) -> Unit,
    onBlockNumber: (CallLogEntity) -> Unit,
    onDeleteLog: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val transcript = remember(log.transcriptJson) { decodeTranscript(log.transcriptJson) }
    val outcome = CallOutcome.fromString(log.outcome)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutcomeBadge(outcome = outcome)
                UrgencyBadge(urgency = CallUrgency.fromString(log.urgency))
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = log.callerName.ifBlank { "Unknown Caller" },
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = log.phoneNumber,
                    style = PhoneNumberTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = buildString {
                        append(formatFullTimestamp(log.timestamp))
                        if (log.durationSeconds > 0) {
                            append(" · ${formatCallDuration(log.durationSeconds)}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = log.reason,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            FilledTonalButton(
                onClick = {
                    onSpeakSummary("${log.callerName} called regarding ${log.reason}. ${log.aiSummary}")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("call_log_speak_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play Voice Summary")
            }

            if (transcript.isNotEmpty()) {
                Text(
                    text = "Transcript",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(transcript) { msg ->
                        TranscriptBubble(message = msg)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onDeleteLog(log.id) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("call_log_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete")
                }

                if (outcome != CallOutcome.BLOCKED) {
                    Button(
                        onClick = { onBlockNumber(log) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlockCrimson,
                            contentColor = CrispWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("call_log_block_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Block")
                    }
                }
            }
        }
    }
}
