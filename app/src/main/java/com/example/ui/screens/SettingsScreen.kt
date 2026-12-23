package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.AlertType
import com.example.core.model.DiscoveryTaskType
import com.example.data.preferences.RankingWeights
import com.example.engine.geography.GeographyEngine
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
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val queue by viewModel.discoveryQueue.collectAsStateWithLifecycle()

    var backendUrl by remember(settings.backendBaseUrl) { mutableStateOf(settings.backendBaseUrl) }
    var customRss by remember(settings.customRssFeeds) { mutableStateOf(settings.customRssFeeds) }
    var customQueries by remember(settings.customSeedQueries) { mutableStateOf(settings.customSeedQueries) }
    var ddgEnabled by remember(settings.enableDuckDuckGoProvider) { mutableStateOf(settings.enableDuckDuckGoProvider) }
    var rssEnabled by remember(settings.enableRssFeedProvider) { mutableStateOf(settings.enableRssFeedProvider) }

    var wFree by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.freeParticipation.toFloat()) }
    var wPayout by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.payoutReliability.toFloat()) }
    var wRedeem by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.redemptionAccessibility.toFloat()) }
    var wPromo by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.promoValue.toFloat()) }
    var wGeo by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.geoEligibility.toFloat()) }
    var wEvidence by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.evidenceQuality.toFloat()) }
    var wTerms by remember(settings.rankingWeights) { mutableFloatStateOf(settings.rankingWeights.termsTransparency.toFloat()) }

    var maxPages by remember(settings.maxPagesPerRun) { mutableStateOf(settings.maxPagesPerRun.toString()) }
    var dataCap by remember(settings.dataLimitMbPerDay) { mutableStateOf(settings.dataLimitMbPerDay.toString()) }
    var retention by remember(settings.retentionDays) { mutableStateOf(settings.retentionDays.toString()) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.detectLocationState()
        } else {
            viewModel.postMessage("Location permission denied. Select your state manually.")
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
            }
            Text(
                text = "Configuration & Diagnostics",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Geographic Eligibility
            item {
                SettingsSection("Geographic Eligibility") {
                    Text(
                        text = "Selected State: ${settings.userStateCode} — ${GeographyEngine.findState(settings.userStateCode)?.name.orEmpty()}",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldBright
                    )
                    GeographyEngine.findState(settings.userStateCode)?.commonlyRestrictedNote?.let { note ->
                        Text(note, style = MaterialTheme.typography.bodySmall, color = GoldAccent)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GeographyEngine.US_STATES.forEach { st ->
                            FilterChip(
                                selected = settings.userStateCode == st.code,
                                onClick = { viewModel.updateUserState(st.code) },
                                label = { Text(st.code) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Optional Coarse Location")
                    }
                }
            }

            // Search Providers & Seeds
            item {
                SettingsSection("Discovery Providers & Queries") {
                    ToggleRow("DuckDuckGo Public HTML Search", ddgEnabled) { ddgEnabled = it }
                    ToggleRow("Custom RSS / Atom Feeds", rssEnabled) { rssEnabled = it }
                    OutlinedTextField(
                        value = customRss,
                        onValueChange = { customRss = it },
                        label = { Text("HTTPS RSS feed URLs (one per line)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = customQueries,
                        onValueChange = { customQueries = it },
                        label = { Text("Custom search queries (one per line)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.restoreDefaultProviders() },
                            modifier = Modifier.weight(1f)
                        ) { Text("Load Defaults") }
                        Button(
                            onClick = { viewModel.updateProviders(ddgEnabled, rssEnabled, customRss, customQueries) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Save Providers") }
                    }
                }
            }

            // Scheduling & Crawl Limits
            item {
                SettingsSection("Background Schedule & Limits") {
                    ToggleRow("Auto-Scan on App Launch (when >6h old)", settings.autoScanOnLaunch) {
                        viewModel.updateAutoScanOnLaunch(it)
                    }
                    ToggleRow("Outbound Link Auto-Discovery", settings.outboundDiscoveryEnabled) {
                        viewModel.updateOutboundDiscovery(it)
                    }
                    ToggleRow("Wi-Fi-Only Background Discovery", settings.wifiOnlyBackground) {
                        viewModel.updateWifiOnly(it)
                    }
                    Text(
                        text = "Schedule: Discovery ${settings.discoveryIntervalHours}h • Promos ${settings.promoCheckIntervalHours}h • Terms ${settings.termsCheckIntervalHours}h • Full ${settings.reassessmentIntervalDays}d",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = maxPages, onValueChange = { maxPages = it }, label = { Text("Max/run") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dataCap, onValueChange = { dataCap = it }, label = { Text("MB/day") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = retention, onValueChange = { retention = it }, label = { Text("Days") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            viewModel.updateCrawlLimits(
                                maxPages.toIntOrNull() ?: 12,
                                dataCap.toIntOrNull() ?: 25,
                                retention.toIntOrNull() ?: 90
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply Limits & Retention") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.runDiscoveryScan(DiscoveryTaskType.TERMS_REDEMPTION) }, modifier = Modifier.weight(1f)) {
                            Text("Re-check Terms")
                        }
                        OutlinedButton(onClick = { viewModel.runDiscoveryScan(DiscoveryTaskType.FULL_REASSESSMENT) }, modifier = Modifier.weight(1f)) {
                            Text("Full Reassess")
                        }
                    }
                }
            }

            // Optional FastAPI Backend Sync
            item {
                SettingsSection("Optional FastAPI Backend Sync") {
                    Text(
                        text = "Leave blank for standalone on-device mode. Enter your deployed HTTPS FastAPI server URL for intensive background crawling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("https://api.your-server.example") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.updateBackendUrl(backendUrl) }, modifier = Modifier.weight(1f)) {
                            Text("Save URL")
                        }
                        Button(onClick = { viewModel.syncBackend() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Now")
                        }
                    }
                }
            }

            // Ranking Algorithm Weights
            item {
                SettingsSection("Opportunity Scoring Weights") {
                    WeightSlider("Free Participation", wFree) { wFree = it }
                    WeightSlider("Payout Reliability", wPayout) { wPayout = it }
                    WeightSlider("Redemption Access", wRedeem) { wRedeem = it }
                    WeightSlider("Promotional Value", wPromo) { wPromo = it }
                    WeightSlider("Geographic Eligibility", wGeo) { wGeo = it }
                    WeightSlider("Evidence Quality", wEvidence) { wEvidence = it }
                    WeightSlider("Terms Transparency", wTerms) { wTerms = it }
                    Button(
                        onClick = {
                            viewModel.updateWeights(
                                RankingWeights(
                                    freeParticipation = wFree.toDouble(),
                                    payoutReliability = wPayout.toDouble(),
                                    redemptionAccessibility = wRedeem.toDouble(),
                                    promoValue = wPromo.toDouble(),
                                    geoEligibility = wGeo.toDouble(),
                                    evidenceQuality = wEvidence.toDouble(),
                                    termsTransparency = wTerms.toDouble()
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Normalize & Recalculate All Scores") }
                }
            }

            // Alert toggles
            item {
                SettingsSection("Alert Preferences") {
                    AlertType.entries.forEach { type ->
                        ToggleRow(type.label, type.name in settings.enabledAlertTypes) { checked ->
                            viewModel.toggleAlertType(type, checked)
                        }
                    }
                }
            }

            // Queue Diagnostics
            item {
                SettingsSection("Discovery Queue (${queue.size} items)") {
                    Text(
                        text = "Pending: ${queue.count { it.status == "PENDING" }} • Done: ${queue.count { it.status == "COMPLETED" }} • Failed: ${queue.count { it.status == "FAILED" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.loadSweepstakesCatalog() }, modifier = Modifier.weight(1f)) {
                            Text("Load Catalog")
                        }
                        OutlinedButton(onClick = { viewModel.requeueFailedUrls() }, modifier = Modifier.weight(1f)) {
                            Text("Retry Failed")
                        }
                        OutlinedButton(onClick = { viewModel.clearCompletedQueue() }, modifier = Modifier.weight(1f)) {
                            Text("Clear Done")
                        }
                    }
                    if (queue.isEmpty()) {
                        Text("Queue is currently empty.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(queue.take(20), key = { it.id }) { q ->
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (q.status == "FAILED") StatusRestricted.copy(alpha = 0.5f) else CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "[${q.status}] ${q.targetUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (q.status == "FAILED") StatusRestricted else EmeraldBright,
                            maxLines = 1
                        )
                        q.lastError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = StatusRestricted)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WeightSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${"%.0f".format(Locale.US, value * 100)}%",
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldBright
            )
        }
        Slider(value = value, onValueChange = onChange, valueRange = 0f..0.6f)
    }
}
