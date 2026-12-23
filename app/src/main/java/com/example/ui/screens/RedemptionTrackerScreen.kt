package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.RedemptionStatus
import com.example.core.security.CryptoVault
import com.example.ui.components.ComplianceNoticeStrip
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.RadarEmptyState
import com.example.ui.components.formatShortDate
import com.example.ui.components.formatUsd
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRestricted
import com.example.ui.viewmodel.MainViewModel

@Composable
fun RedemptionTrackerScreen(viewModel: MainViewModel) {
    val records by viewModel.redemptionRecords.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }

    val totalRequested = records.sumOf { it.amountRequestedUsd }
    val totalReceived = records.sumOf { it.amountReceivedUsd ?: 0.0 }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("tracker_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Personal Payout Tracker",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = EmeraldBright, modifier = Modifier.size(13.dp))
                        Text(
                            text = "AES-256-GCM Encrypted Local Vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright
                        )
                    }
                }
                Button(
                    onClick = { showDialog = true },
                    modifier = Modifier.testTag("add_redemption_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log")
                }
            }
        }

        item {
            ComplianceNoticeStrip(
                text = "Personal records stay strictly encrypted on your device and NEVER become public verified evidence automatically. Do not store bank passwords or credentials."
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricCard("Requested", formatUsd(totalRequested), "${records.size} entries", GoldAccent, Modifier.weight(1f))
                KpiMetricCard("Received", formatUsd(totalReceived), "Completed", EmeraldBright, Modifier.weight(1f))
            }
        }

        if (records.isEmpty()) {
            item {
                RadarEmptyState(
                    title = "No Personal Redemptions Logged",
                    body = "Manually track redemption requests, processing times, received amounts, and optional screenshot attachments using the zero-permission Android Photo Picker.",
                    primaryActionLabel = "Log First Redemption",
                    onPrimaryAction = { showDialog = true }
                )
            }
        } else {
            items(records, key = { it.id }) { rec ->
                val status = RedemptionStatus.fromName(rec.status)
                val decryptedNotes = remember(rec.encryptedNotes) { CryptoVault.decrypt(rec.encryptedNotes) }
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.platformName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(rec.gameTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = status.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = when (status) {
                                    RedemptionStatus.COMPLETED, RedemptionStatus.APPROVED -> EmeraldBright
                                    RedemptionStatus.REJECTED, RedemptionStatus.DISPUTED -> StatusRestricted
                                    else -> GoldAccent
                                }
                            )
                            IconButton(onClick = { viewModel.deleteRedemptionRecord(rec.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete redemption record", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = "Req: ${formatUsd(rec.amountRequestedUsd)}  •  Recv: ${formatUsd(rec.amountReceivedUsd)}  •  ${rec.redemptionMethod}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Logged: ${formatShortDate(rec.updatedAt)}" +
                                (rec.processingTimeHours?.let { " • ${"%.1f".format(it)}h" } ?: "") +
                                (if (rec.attachmentLocalPath != null) " • Screenshot attached" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (decryptedNotes.isNotBlank()) {
                            Text(
                                text = "Encrypted note: $decryptedNotes",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldBright
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showDialog) {
        AddRedemptionDialog(
            onDismiss = { showDialog = false },
            onSave = { plat, game, won, method, reqAmt, recvAmt, hrs, status, notes, uri ->
                viewModel.saveRedemptionRecord(null, plat, game, won, method, reqAmt, recvAmt, hrs, status, notes, uri)
                showDialog = false
            }
        )
    }
}

@Composable
private fun AddRedemptionDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Double, String, Double, Double?, Double?, RedemptionStatus, String, Uri?) -> Unit
) {
    var platform by remember { mutableStateOf("") }
    var game by remember { mutableStateOf("") }
    var winnings by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("ACH Bank Transfer") }
    var reqAmount by remember { mutableStateOf("") }
    var recvAmount by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(RedemptionStatus.PENDING) }
    var notes by remember { mutableStateOf("") }
    var attachedUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Personal Redemption") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = platform, onValueChange = { platform = it }, label = { Text("Platform name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = game, onValueChange = { game = it }, label = { Text("Game title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = reqAmount, onValueChange = { reqAmount = it }, label = { Text("Req $") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = recvAmount, onValueChange = { recvAmount = it }, label = { Text("Recv $") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = winnings, onValueChange = { winnings = it }, label = { Text("Reported winnings $") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Redemption method") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Processing hours (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RedemptionStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (encrypted locally)") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachedUri != null) "Screenshot Selected" else "Attach Screenshot (Photo Picker)")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    platform, game,
                    winnings.toDoubleOrNull() ?: 0.0,
                    method,
                    reqAmount.toDoubleOrNull() ?: 0.0,
                    recvAmount.toDoubleOrNull(),
                    hours.toDoubleOrNull(),
                    status, notes, attachedUri
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
