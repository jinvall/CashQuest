package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.AnswerState
import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.core.model.GameCategory
import com.example.core.model.GeoStatus
import com.example.data.database.EligibilityRuleEntity
import com.example.engine.eligibility.EligibilityEngine
import com.example.ui.components.ComplianceNoticeStrip
import com.example.ui.components.EligibilityBadge
import com.example.ui.components.ScoreMetricChip
import com.example.ui.components.VerificationPill
import com.example.ui.components.formatShortDate
import com.example.ui.components.formatUsd
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRestricted
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun PlatformProfileScreen(
    platformId: String,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val platform by remember(platformId) { viewModel.observePlatform(platformId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val rules by remember(platformId) { viewModel.observeRules(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val evidence by remember(platformId) { viewModel.observePlatformEvidence(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reports by remember(platformId) { viewModel.observePlatformReports(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val methods by remember(platformId) { viewModel.observePlatformMethods(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val geos by remember(platformId) { viewModel.observePlatformGeo(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val promos by remember(platformId) { viewModel.observePlatformPromos(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val sources by remember(platformId) { viewModel.observePlatformSources(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val history by remember(platformId) { viewModel.observePlatformHistory(platformId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var sectionTab by remember { mutableIntStateOf(0) }
    val sections = listOf("Overview", "Free Entry", "Redemption", "Terms & Geo", "Reputation", "History")

    var editingRule by remember { mutableStateOf<EligibilityRuleEntity?>(null) }
    var showAddEvidenceDialog by remember { mutableStateOf(false) }
    var showAddReportDialog by remember { mutableStateOf(false) }
    var showAddMethodDialog by remember { mutableStateOf(false) }

    val p = platform
    if (p == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(16.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Platform record not found.", color = MaterialTheme.colorScheme.onSurface)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p.brandName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = p.canonicalDomain,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldBright
                )
            }
            IconButton(onClick = { viewModel.crawlUrl(p.termsUrl ?: p.officialWebsite) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Re-crawl public source", tint = EmeraldBright)
            }
            IconButton(onClick = {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Platform URL", p.termsUrl ?: p.officialWebsite))
                viewModel.postMessage("Copied URL to clipboard.")
            }) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.ContentCopy,
                    contentDescription = "Copy official URL",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { openExternalHttpsUrl(context, p.officialWebsite) }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open official site", tint = MaterialTheme.colorScheme.onSurface)
            }
        }

        // Badge strip & 3 separate scores
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EligibilityBadge(p.eligibilityClass)
            VerificationPill(p.verificationStatus)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScoreMetricChip("Overall", "%.1f".format(Locale.US, p.overallScore), EmeraldBright, Modifier.weight(1f))
            ScoreMetricChip("Payout Rel.", "%.1f".format(Locale.US, p.payoutReliabilityScore), GoldAccent, Modifier.weight(1f))
            ScoreMetricChip("Confidence", "${"%.0f".format(Locale.US, p.evidenceConfidence)}%", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            ScoreMetricChip("Free Score", "%.0f".format(Locale.US, p.freeEntryAccessibilityScore), EmeraldBright, Modifier.weight(1f))
        }

        ScrollableTabRow(
            selectedTabIndex = sectionTab,
            containerColor = ObsidianBg,
            edgePadding = 16.dp
        ) {
            sections.forEachIndexed { idx, label ->
                Tab(selected = sectionTab == idx, onClick = { sectionTab = idx }, text = { Text(label) })
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("profile_content_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (sectionTab) {
                0 -> { // Overview
                    item {
                        DossierCard("Eligibility Determination") {
                            Text(p.eligibilityReason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    item {
                        DossierCard("Operator Metadata") {
                            KeyValueRow("Operating Company", p.operatingCompany ?: "Unknown")
                            KeyValueRow("Ownership Info", p.ownershipInfo ?: "Unknown")
                            KeyValueRow("Country", p.countryOfOperation ?: "Unknown")
                            KeyValueRow("Launch Date", p.launchDate ?: "Unknown")
                            val cats = p.gameCategoriesCsv.split(",").filter { it.isNotBlank() }
                                .joinToString(" • ") { GameCategory.fromName(it).label }
                            KeyValueRow("Game Categories", cats.ifEmpty { "Unknown" })
                        }
                    }
                    item {
                        DossierCard("Winning Odds vs. Payment Credibility") {
                            Text(
                                text = "Winning Probability: ${p.winningOddsNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Payment Credibility (${"%.1f".format(Locale.US, p.payoutReliabilityScore)}/100 at ${"%.0f".format(Locale.US, p.evidenceConfidence)}% confidence) is measured solely from documented withdrawal evidence and transparency — never combined with gameplay odds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                1 -> { // Free Entry + 14 Mandatory Questions
                    item {
                        DossierCard("Free Participation Summary") {
                            KeyValueRow("Methods", p.freeEntryMethodsSummary ?: "Unknown")
                            KeyValueRow("Daily Credits", p.dailyCreditsSummary ?: "Unknown")
                            KeyValueRow("Mail-in (AMOE)", p.mailInEntryAvailable)
                            KeyValueRow("Active Promotions", "${promos.count { !it.isExpired }} active / ${promos.count { it.isExpired }} expired")
                        }
                    }
                    item {
                        Text(
                            text = "14 Mandatory Eligibility Audit Questions (Tap to edit evidence)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    val effectiveRules = rules.ifEmpty { EligibilityEngine.buildDefaultUnknownRules(p.id, p.termsUrl) }
                    items(effectiveRules, key = { it.questionNumber }) { rule ->
                        val ans = AnswerState.fromName(rule.answerState)
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Q${rule.questionNumber}. ${rule.questionText}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { editingRule = rule }) {
                                        Text(
                                            text = ans.label.uppercase(Locale.US),
                                            fontFamily = MonoFontFamily,
                                            color = when (ans) {
                                                AnswerState.YES -> EmeraldBright
                                                AnswerState.NO -> StatusRestricted
                                                AnswerState.CONDITIONAL -> GoldAccent
                                                AnswerState.UNKNOWN -> MaterialTheme.colorScheme.tertiary
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = rule.evidenceSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                2 -> { // Redemption
                    item {
                        DossierCard("Redemption Overview") {
                            KeyValueRow("Minimum Cashout", formatUsd(p.minCashoutUsd))
                            KeyValueRow("Published Processing", p.publishedProcessingEstimate ?: "Unknown")
                            KeyValueRow("Confirmed Processing", p.confirmedProcessingSummary ?: "Insufficient independent reports")
                            KeyValueRow("KYC Verification", p.kycRequired)
                            KeyValueRow("Playthrough", p.playthroughRequirement ?: "Unknown")
                            KeyValueRow("Fees", p.withdrawalFeesInfo ?: "Unknown")
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { showAddMethodDialog = true }) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Redemption Method")
                            }
                        }
                    }
                    items(methods, key = { it.id }) { m ->
                        DossierCard(m.methodName) {
                            KeyValueRow("Minimum", formatUsd(m.minCashoutUsd))
                            KeyValueRow("Published Time", m.publishedProcessingTime ?: "Unknown")
                            KeyValueRow("Confirmed Time", m.confirmedProcessingTime ?: "Unconfirmed")
                            KeyValueRow("Fees", m.feeDescription ?: "Unknown")
                        }
                    }
                }

                3 -> { // Terms & Geo
                    item {
                        DossierCard("Official Terms & Sources") {
                            p.termsUrl?.let { url ->
                                TextButton(onClick = { openExternalHttpsUrl(context, url) }) {
                                    Text("Open Terms & Conditions")
                                }
                            } ?: Text("Terms URL not yet discovered.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            p.sweepstakesRulesUrl?.let { url ->
                                TextButton(onClick = { openExternalHttpsUrl(context, url) }) {
                                    Text("Open Sweepstakes Official Rules")
                                }
                            }
                            Text(
                                text = "Documents archived: ${sources.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        DossierCard("Geographic Eligibility (${settings.userStateCode} selected)") {
                            val currentGeo = geos.firstOrNull { it.stateCode.equals(settings.userStateCode, true) }
                            KeyValueRow("Status in ${settings.userStateCode}", currentGeo?.let { GeoStatus.fromName(it.participationStatus).label } ?: "Unknown — verify official rules")
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Set ${settings.userStateCode} status from official terms:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(GeoStatus.PERMITTED, GeoStatus.RESTRICTED, GeoStatus.ENTRY_ONLY, GeoStatus.UNCERTAIN).forEach { st ->
                                    FilterChip(
                                        selected = currentGeo?.participationStatus == st.name,
                                        onClick = {
                                            viewModel.saveGeoStatus(p.id, settings.userStateCode, st, st, null, p.termsUrl)
                                        },
                                        label = { Text(st.label) }
                                    )
                                }
                            }
                        }
                    }
                    items(geos, key = { it.id }) { g ->
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                KeyValueRow("${g.stateName} (${g.stateCode})", GeoStatus.fromName(g.participationStatus).label)
                                g.legalUncertaintyNote?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = GoldAccent)
                                }
                            }
                        }
                    }
                }

                4 -> { // Reputation & Evidence
                    item {
                        ComplianceNoticeStrip("Independent corroborated evidence carries higher weight than promotional claims. Syndicated duplicates are flagged automatically.")
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showAddEvidenceDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Log Evidence")
                            }
                            OutlinedButton(
                                onClick = { showAddReportDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Add Complaint")
                            }
                        }
                    }
                    if (evidence.isEmpty()) {
                        item {
                            Text("No payout evidence documented yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        items(evidence, key = { it.id }) { ev ->
                            DossierCard(ev.title + if (ev.isSyndicatedDuplicate) " [DUP]" else "") {
                                Text(
                                    text = "${EvidenceClassification.fromName(ev.evidenceClassification).label} • ${EvidenceCategory.fromName(ev.evidenceCategory).label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ev.isPositive == false) StatusRestricted else EmeraldBright
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(ev.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                TextButton(onClick = { openExternalHttpsUrl(context, ev.sourceUrl) }) {
                                    Text("Open Source")
                                }
                            }
                        }
                    }
                    if (reports.isNotEmpty()) {
                        item {
                            Text("Consumer Reports & Complaints", style = MaterialTheme.typography.titleSmall, color = StatusRestricted)
                        }
                        items(reports, key = { it.id }) { r ->
                            DossierCard("${r.reportType} • ${r.severity}") {
                                Text(r.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                TextButton(onClick = { openExternalHttpsUrl(context, r.sourceUrl) }) {
                                    Text("Source: ${r.sourceName}")
                                }
                            }
                        }
                    }
                }

                5 -> { // History & Score Snapshots
                    item {
                        DossierCard("Audit Timeline") {
                            KeyValueRow("First Discovered", formatShortDate(p.firstDiscoveredAt))
                            KeyValueRow("Last Verified", formatShortDate(p.lastVerifiedAt))
                            KeyValueRow("Last Updated", formatShortDate(p.lastUpdatedAt))
                            KeyValueRow("Content Hash", p.contentFingerprint?.take(16) ?: "None")
                        }
                    }
                    items(history, key = { it.id }) { snap ->
                        DossierCard("Snapshot • ${formatShortDate(snap.capturedAt)}") {
                            KeyValueRow("Class / Overall", "${snap.eligibilityClass} • ${"%.1f".format(Locale.US, snap.overallScore)}")
                            KeyValueRow("Payout Rel. / Conf.", "${"%.1f".format(Locale.US, snap.payoutReliabilityScore)} / ${"%.0f".format(Locale.US, snap.evidenceConfidence)}%")
                            KeyValueRow("Min Cashout", formatUsd(snap.minCashoutUsd))
                            Text(
                                text = "Weights: ${snap.methodologyWeightsJson}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingRule?.let { rule ->
        EditRuleDialog(
            rule = rule,
            onDismiss = { editingRule = null },
            onSave = { ans, summary, url ->
                viewModel.updateEligibilityRule(p.id, rule.questionNumber, ans, summary, url)
                editingRule = null
            }
        )
    }

    if (showAddEvidenceDialog) {
        AddEvidenceDialog(
            onDismiss = { showAddEvidenceDialog = false },
            onSave = { title, summary, url, cls, cat, pos, amount ->
                viewModel.addEvidence(p.id, title, summary, url, cls, cat, pos, amount, null)
                showAddEvidenceDialog = false
            }
        )
    }

    if (showAddReportDialog) {
        AddReportDialog(
            onDismiss = { showAddReportDialog = false },
            onSave = { type, summary, name, url, sev ->
                viewModel.addConsumerReport(p.id, type, summary, name, url, sev)
                showAddReportDialog = false
            }
        )
    }

    if (showAddMethodDialog) {
        AddMethodDialog(
            onDismiss = { showAddMethodDialog = false },
            onSave = { method, minAmt, time, fees ->
                viewModel.addRedemptionMethod(p.id, method, minAmt, time, fees)
                showAddMethodDialog = false
            }
        )
    }
}

@Composable
private fun DossierCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = EmeraldBright, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun EditRuleDialog(
    rule: EligibilityRuleEntity,
    onDismiss: () -> Unit,
    onSave: (AnswerState, String, String?) -> Unit
) {
    var selected by remember { mutableStateOf(AnswerState.fromName(rule.answerState)) }
    var summary by remember { mutableStateOf(rule.evidenceSummary) }
    var sourceUrl by remember { mutableStateOf(rule.sourceUrl.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Q${rule.questionNumber}: Audit Answer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(rule.questionText, style = MaterialTheme.typography.bodySmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnswerState.entries.forEach { state ->
                        FilterChip(selected = selected == state, onClick = { selected = state }, label = { Text(state.label) })
                    }
                }
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Evidence summary") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sourceUrl, onValueChange = { sourceUrl = it }, label = { Text("Source HTTPS URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(selected, summary, sourceUrl) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddEvidenceDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, EvidenceClassification, EvidenceCategory, Boolean?, Double?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var cls by remember { mutableStateOf(EvidenceClassification.INDEPENDENT_REPORTED) }
    var cat by remember { mutableStateOf(EvidenceCategory.SUCCESSFUL_WITHDRAWAL) }
    var isPositive by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Payout Evidence") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Public HTTPS Source URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Summary") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount USD (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EvidenceClassification.entries.forEach { c ->
                        FilterChip(selected = cls == c, onClick = { cls = c }, label = { Text(c.label) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = isPositive, onClick = { isPositive = true; cat = EvidenceCategory.SUCCESSFUL_WITHDRAWAL }, label = { Text("Positive") })
                    FilterChip(selected = !isPositive, onClick = { isPositive = false; cat = EvidenceCategory.REJECTED_WITHDRAWAL }, label = { Text("Negative") })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, summary, url, cls, cat, isPositive, amount.toDoubleOrNull()) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddReportDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var reportType by remember { mutableStateOf("Withdrawal Delay") }
    var summary by remember { mutableStateOf("") }
    var sourceName by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("MEDIUM") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Consumer Report") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = reportType, onValueChange = { reportType = it }, label = { Text("Report type") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sourceName, onValueChange = { sourceName = it }, label = { Text("Source name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Source HTTPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Summary") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("LOW", "MEDIUM", "HIGH").forEach { sev ->
                        FilterChip(selected = severity == sev, onClick = { severity = sev }, label = { Text(sev) })
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(reportType, summary, sourceName, url, severity) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddMethodDialog(
    onDismiss: () -> Unit,
    onSave: (String, Double?, String?, String?) -> Unit
) {
    var method by remember { mutableStateOf("") }
    var minCash by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var fees by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Redemption Method") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Method (e.g., Bank ACH, Gift Card)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minCash, onValueChange = { minCash = it }, label = { Text("Min cashout USD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Published processing estimate") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = fees, onValueChange = { fees = it }, label = { Text("Fees (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(method, minCash.toDoubleOrNull(), time, fees) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
