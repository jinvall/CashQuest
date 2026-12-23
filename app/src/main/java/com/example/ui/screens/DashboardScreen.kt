package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.DiscoveryTaskType
import com.example.core.model.EligibilityClass
import com.example.data.database.DiscoveryEventEntity
import com.example.ui.components.ComplianceNoticeStrip
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PlatformIntelligenceCard
import com.example.ui.components.RadarEmptyState
import com.example.ui.components.formatShortDate
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRestricted
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    onOpenPlatform: (String) -> Unit,
    onOpenRankings: () -> Unit,
    onOpenResearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    val evidence by viewModel.evidence.collectAsStateWithLifecycle()
    val promos by viewModel.promotions.collectAsStateWithLifecycle()
    val geos by viewModel.geoRestrictions.collectAsStateWithLifecycle()
    val events by viewModel.discoveryEvents.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val unreadAlerts by viewModel.unreadAlertCount.collectAsStateWithLifecycle()
    val progress by viewModel.discoveryProgress.collectAsStateWithLifecycle()
    val queue by viewModel.discoveryQueue.collectAsStateWithLifecycle()
    val nextPendingUrl = remember(queue) {
        queue.firstOrNull { it.status == "PENDING" }?.targetUrl
            ?: com.example.engine.discovery.SeedDirectory.DEFAULT_PUBLIC_URLS.first().url
    }

    val metrics = remember(platforms, evidence, promos, geos, settings.userStateCode) {
        viewModel.computeMetrics(platforms, evidence, promos, geos, settings.userStateCode)
    }

    val topOpportunities = remember(platforms) {
        platforms
            .filter { EligibilityClass.fromName(it.eligibilityClass).qualifiesForPrimaryRanking }
            .sortedByDescending { it.overallScore }
            .take(5)
    }

    var quickUrl by remember(nextPendingUrl) { mutableStateOf(nextPendingUrl) }
    var showQuickCrawl by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CASHQUEST RADAR",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "State: ${settings.userStateCode} • ${queue.count { it.status == "PENDING" }} queued • Standalone APK",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenResearch,
                        modifier = Modifier.testTag("dashboard_alerts_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadAlerts > 0) {
                                    Badge(containerColor = GoldAccent, contentColor = ObsidianBg) {
                                        Text("$unreadAlerts")
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "View alerts and research",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("dashboard_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Open settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Hero Radar Terminal Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                color = CharcoalCard
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_radar_banner_1798031090423),
                        contentDescription = "CashQuest Radar intelligence banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.94f),
                                        ObsidianBg.copy(alpha = 0.72f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "FREE-ENTRY INTELLIGENCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright
                        )
                        Text(
                            text = "Autonomous Discovery\n& Payout Verification",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Last scan: ${if (settings.lastDiscoveryTimestamp > 0L) formatShortDate(settings.lastDiscoveryTimestamp) else "Not run yet"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (progress.isRunning) {
                                Button(
                                    onClick = { viewModel.cancelDiscovery() },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusRestricted),
                                    modifier = Modifier.testTag("cancel_scan_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cancel")
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.runDiscoveryScan(DiscoveryTaskType.NEW_DISCOVERY) },
                                    modifier = Modifier.testTag("run_scan_button")
                                ) {
                                    Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Run Scan")
                                }
                            }
                            OutlinedButton(
                                onClick = { showQuickCrawl = !showQuickCrawl },
                                modifier = Modifier.testTag("toggle_quick_crawl_button")
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Audit URL")
                            }
                        }
                    }
                }
            }
        }

        // Live Progress Indicator
        item {
            AnimatedVisibility(visible = progress.isRunning || progress.processedCount > 0 || progress.errorsCount > 0) {
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = progress.phase.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (progress.isRunning) EmeraldBright else GoldAccent
                            )
                            Text(
                                text = "${progress.processedCount}/${progress.totalCount} • ${progress.errorsCount} err",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (progress.isRunning) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = EmeraldPrimary
                            )
                        }
                        Text(
                            text = progress.lastMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick HTTPS URL Audit drawer
        item {
            AnimatedVisibility(visible = showQuickCrawl) {
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Crawl Public HTTPS Page, RSS Feed, or Sitemap",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = quickUrl,
                            onValueChange = { quickUrl = it },
                            label = { Text("Auto-populated HTTPS URL") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_url_input")
                        )
                        Text(
                            text = "Quick-fill verified public sources (${queue.count { it.status == "PENDING" }} queued):",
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
                                    selected = quickUrl == seed.url,
                                    onClick = { quickUrl = seed.url },
                                    label = { Text(seed.label, maxLines = 1) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { showQuickCrawl = false }) { Text("Close") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    viewModel.crawlUrl(quickUrl) { platformId ->
                                        quickUrl = nextPendingUrl
                                        showQuickCrawl = false
                                        onOpenPlatform(platformId)
                                    }
                                },
                                modifier = Modifier.testTag("submit_quick_crawl_button")
                            ) {
                                Text("Crawl & Audit")
                            }
                        }
                    }
                }
            }
        }

        // Compliance disclaimer
        item {
            ComplianceNoticeStrip(
                text = "Research intelligence only. Zero wagering, account automation, or deposit links. Payout reliability ≠ odds of winning."
            )
        }

        // KPI Grid — 100% live from Room SQLite
        item {
            Text(
                text = "Live Database Telemetry",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        label = "Discovered",
                        value = "${metrics.totalDiscovered}",
                        subtitle = "All platforms",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Qualifying (A+B)",
                        value = "${metrics.qualifyingCount}",
                        subtitle = "Free-entry path",
                        accent = EmeraldBright,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        label = "Verified Class A",
                        value = "${metrics.verifiedFreeEntryCount}",
                        subtitle = "Zero-purchase cash",
                        accent = EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Paid Evidence",
                        value = "${metrics.documentedRedemptionsCount}",
                        subtitle = "Documented payouts",
                        accent = GoldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        label = "New (7d)",
                        value = "${metrics.newLast7DaysCount}",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Expiring Soon",
                        value = "${metrics.expiringPromosCount}",
                        accent = GoldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        label = "Needs Verify",
                        value = "${metrics.needsVerificationCount}",
                        subtitle = "Class E queue",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "${settings.userStateCode} Alerts",
                        value = "${metrics.geoAlertsCount}",
                        subtitle = "Restricted in state",
                        accent = if (metrics.geoAlertsCount > 0) StatusRestricted else EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Best Current Opportunities Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Best Current Opportunities",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onOpenRankings) {
                    Text("View Rankings")
                }
            }
        }

        if (topOpportunities.isEmpty()) {
            item {
                RadarEmptyState(
                    title = if (platforms.isEmpty()) "No Platforms Loaded Yet" else "No Qualifying Class A/B Opportunities Yet",
                    body = if (platforms.isEmpty()) {
                        "Every score comes from actual crawled evidence with zero fabricated payouts. Load the real sweepstakes platform URL catalog (marked Class E until audited) or run a live discovery scan."
                    } else {
                        "${platforms.size} platform(s) stored, currently under investigation (E), noncash (C), or purchase-dependent (D). Open any platform to audit its 14 rules or crawl its official terms."
                    },
                    primaryActionLabel = if (platforms.isEmpty()) "Load Sweepstakes Catalog" else "Open Research Workspace",
                    onPrimaryAction = {
                        if (platforms.isEmpty()) viewModel.loadSweepstakesCatalog() else onOpenResearch()
                    }
                )
            }
        } else {
            items(topOpportunities, key = { it.id }) { platform ->
                PlatformIntelligenceCard(
                    platform = platform,
                    userStateCode = settings.userStateCode,
                    geoStatus = viewModel.geoStatusFor(platform.id, settings.userStateCode, geos),
                    onClick = { onOpenPlatform(platform.id) },
                    onOpenWebsite = { openExternalHttpsUrl(context, platform.officialWebsite) }
                )
            }
        }

        // Dynamic Discovery Feed
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Discovery Feed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onOpenResearch) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Research")
                }
            }
        }

        if (events.isEmpty()) {
            item {
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No discovery events recorded yet. Activity, crawl errors, content fingerprint changes, and reclassification events appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(events.take(12), key = { it.id }) { event ->
                DiscoveryFeedRow(event = event, onClick = {
                    event.platformId?.let(onOpenPlatform)
                })
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DiscoveryFeedRow(event: DiscoveryEventEntity, onClick: () -> Unit) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (event.isError) StatusRestricted.copy(alpha = 0.45f) else CharcoalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = event.platformId != null, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (event.isError) StatusRestricted else EmeraldPrimary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatShortDate(event.occurredAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = event.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (event.isError) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = "Crawl or provider error",
                    tint = StatusRestricted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
