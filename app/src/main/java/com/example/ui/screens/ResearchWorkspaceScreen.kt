package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.core.model.AlertType
import com.example.core.model.EvidenceCategory
import com.example.core.model.EvidenceClassification
import com.example.ui.components.RadarEmptyState
import com.example.ui.components.formatShortDate
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRestricted
import com.example.ui.viewmodel.MainViewModel

@Composable
fun ResearchWorkspaceScreen(
    viewModel: MainViewModel,
    onOpenPlatform: (String) -> Unit
) {
    val context = LocalContext.current
    val evidence by viewModel.evidence.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    val queue by viewModel.discoveryQueue.collectAsStateWithLifecycle()
    val defaultUrl = remember(queue) {
        queue.firstOrNull { it.status == "PENDING" }?.targetUrl
            ?: com.example.engine.discovery.SeedDirectory.DEFAULT_PUBLIC_URLS.first().url
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Evidence", "Sources", "Alerts (${alerts.count { !it.isRead }})", "Export")

    var crawlUrl by remember(defaultUrl) { mutableStateOf(defaultUrl) }
    var searchEvidence by remember { mutableStateOf("") }
    var showAddPlatformDialog by remember { mutableStateOf(false) }

    val platformNameById = remember(platforms) { platforms.associate { it.id to it.brandName } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Research Workspace",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Evidence timeline, URL audits, alerts & exports",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldBright
                )
            }
            Button(
                onClick = { showAddPlatformDialog = true },
                modifier = Modifier.testTag("add_manual_platform_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = ObsidianBg,
            edgePadding = 16.dp
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> { // Evidence Timeline
                    item {
                        OutlinedTextField(
                            value = searchEvidence,
                            onValueChange = { searchEvidence = it },
                            label = { Text("Filter evidence by text, URL, or platform...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val filtered = evidence.filter { ev ->
                        val q = searchEvidence.trim().lowercase()
                        q.isEmpty() || ev.title.lowercase().contains(q) ||
                            ev.summary.lowercase().contains(q) ||
                            ev.sourceUrl.lowercase().contains(q) ||
                            (platformNameById[ev.platformId]?.lowercase()?.contains(q) == true)
                    }
                    if (filtered.isEmpty()) {
                        item {
                            RadarEmptyState(
                                title = "No Collected Evidence Yet",
                                body = "Run a Discovery Scan, crawl a public terms URL, or add a platform and log independent payout reports."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { ev ->
                            Surface(
                                color = CharcoalCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlatform(ev.platformId) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = platformNameById[ev.platformId] ?: "Unknown Platform",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GoldAccent
                                        )
                                        Text(
                                            text = formatShortDate(ev.collectedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = ev.title + if (ev.isSyndicatedDuplicate) " [Syndicated Duplicate]" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${EvidenceClassification.fromName(ev.evidenceClassification).label} • ${EvidenceCategory.fromName(ev.evidenceCategory).label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ev.isPositive == false) StatusRestricted else EmeraldBright
                                    )
                                    Text(ev.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick = { openExternalHttpsUrl(context, ev.sourceUrl) }) {
                                        Text("Open Original Source")
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> { // Sources & URL Crawler
                    item {
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Ingest Public HTTPS Source, RSS Feed, or Sitemap", style = MaterialTheme.typography.titleSmall, color = EmeraldBright)
                                OutlinedTextField(
                                    value = crawlUrl,
                                    onValueChange = { crawlUrl = it },
                                    label = { Text("Auto-populated public HTTPS URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Tap any source to auto-fill (${queue.count { it.status == "PENDING" }} pending in queue):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.example.engine.discovery.SeedDirectory.DEFAULT_PUBLIC_URLS.forEach { seed ->
                                        FilterChip(
                                            selected = crawlUrl == seed.url,
                                            onClick = { crawlUrl = seed.url },
                                            label = { Text(seed.label, maxLines = 1) }
                                        )
                                    }
                                    com.example.engine.discovery.SeedDirectory.DEFAULT_RSS_FEEDS.forEach { feed ->
                                        FilterChip(
                                            selected = crawlUrl == feed,
                                            onClick = { crawlUrl = feed },
                                            label = { Text(feed.substringAfter("r/").substringBefore("/") + " RSS", maxLines = 1) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.loadSweepstakesCatalog() },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Load Catalog") }
                                    Button(
                                        onClick = {
                                            viewModel.crawlUrl(crawlUrl) { id ->
                                                crawlUrl = defaultUrl
                                                onOpenPlatform(id)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Fetch & Audit")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = {
                                            openExternalHttpsUrl(
                                                context,
                                                "https://duckduckgo.com/?q=free+sweepstakes+casino+no+purchase+necessary+official+rules"
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Open Web Search") }
                                    TextButton(
                                        onClick = { viewModel.requeueFailedUrls() },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Retry Failed") }
                                }
                            }
                        }
                    }
                    items(sources, key = { it.id }) { doc ->
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(doc.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "HTTP ${doc.httpStatus ?: "?"} • SHA-256: ${doc.contentHash.take(12)} • ${formatShortDate(doc.collectedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldBright
                                )
                                Text(doc.excerpt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                                TextButton(onClick = { openExternalHttpsUrl(context, doc.url) }) { Text("Open Source") }
                            }
                        }
                    }
                }

                2 -> { // Alert History
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { viewModel.markAllAlertsRead() }) {
                                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mark All Read")
                            }
                        }
                    }
                    if (alerts.isEmpty()) {
                        item {
                            RadarEmptyState(
                                title = "No Alerts Yet",
                                body = "Alerts trigger automatically when new qualifying platforms, cashout threshold changes, content fingerprint updates, or disqualifications occur."
                            )
                        }
                    } else {
                        items(alerts, key = { it.id }) { al ->
                            Surface(
                                color = CharcoalCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (!al.isRead) GoldAccent.copy(alpha = 0.6f) else CharcoalBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.markAlertRead(al.id)
                                        al.platformId?.let(onOpenPlatform)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(AlertType.fromName(al.alertType).label, style = MaterialTheme.typography.labelSmall, color = GoldAccent)
                                        Text(formatShortDate(al.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(al.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(al.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                3 -> { // Export Center
                    item {
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Export Intelligence Reports", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "Generates real files from your local database (${platforms.size} platforms, ${evidence.size} evidence records) and shares safely via Android FileProvider.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { viewModel.exportPdf() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("export_pdf_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Export Formatted PDF Report")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.exportCsv() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("export_csv_button")
                                ) {
                                    Text("Export CSV Spreadsheet")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.exportJson() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("export_json_button")
                                ) {
                                    Text("Export Structured JSON")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddPlatformDialog) {
        AddManualPlatformDialog(
            onDismiss = { showAddPlatformDialog = false },
            onSave = { name, site, company, minCash, proc, freeSummary, daily, terms, notes ->
                viewModel.addManualPlatform(name, site, company, minCash, proc, freeSummary, daily, terms, notes) { id ->
                    showAddPlatformDialog = false
                    onOpenPlatform(id)
                }
            }
        )
    }
}

@Composable
private fun AddManualPlatformDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String?, Double?, String?, String?, String?, String?, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var minCash by remember { mutableStateOf("") }
    var proc by remember { mutableStateOf("") }
    var freeMethod by remember { mutableStateOf("") }
    var daily by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Platform for Research") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Brand name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = site, onValueChange = { site = it }, label = { Text("Official HTTPS website *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Operating company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minCash, onValueChange = { minCash = it }, label = { Text("Min cashout USD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = proc, onValueChange = { proc = it }, label = { Text("Processing estimate") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = freeMethod, onValueChange = { freeMethod = it }, label = { Text("Free entry methods") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = daily, onValueChange = { daily = it }, label = { Text("Daily bonus details") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { Text("Terms HTTPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Initial audit notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, site, company, minCash.toDoubleOrNull(), proc, freeMethod, daily, terms, notes) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
