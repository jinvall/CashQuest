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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.EligibilityClass
import com.example.core.model.GameCategory
import com.example.core.model.GeoStatus
import com.example.ui.components.PlatformIntelligenceCard
import com.example.ui.components.RadarEmptyState
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.ObsidianBg
import com.example.ui.viewmodel.MainViewModel

@Composable
fun ExplorerScreen(
    viewModel: MainViewModel,
    onOpenPlatform: (String) -> Unit
) {
    val context = LocalContext.current
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    val evidence by viewModel.evidence.collectAsStateWithLifecycle()
    val geos by viewModel.geoRestrictions.collectAsStateWithLifecycle()
    val savedSearches by viewModel.savedSearches.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<GameCategory?>(null) }
    var freeOnly by remember { mutableStateOf(false) }
    var cashOnly by remember { mutableStateOf(false) }
    var under25Cashout by remember { mutableStateOf(false) }
    var locationEligibleOnly by remember { mutableStateOf(false) }
    var dailyCreditsOnly by remember { mutableStateOf(false) }
    var recentlyVerifiedOnly by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveSearchName by remember { mutableStateOf("") }

    val matchingPlatforms = remember(
        platforms, evidence, geos, settings.userStateCode, query, selectedCategory,
        freeOnly, cashOnly, under25Cashout, locationEligibleOnly, dailyCreditsOnly, recentlyVerifiedOnly
    ) {
        val q = query.trim().lowercase()
        val evByPlatform = evidence.groupBy { it.platformId }
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L

        platforms.filter { p ->
            val textMatch = if (q.isEmpty()) true else {
                p.brandName.lowercase().contains(q) ||
                    p.canonicalDomain.lowercase().contains(q) ||
                    p.eligibilityReason.lowercase().contains(q) ||
                    (p.freeEntryMethodsSummary?.lowercase()?.contains(q) == true) ||
                    (p.dailyCreditsSummary?.lowercase()?.contains(q) == true) ||
                    (evByPlatform[p.id]?.any { it.summary.lowercase().contains(q) || it.title.lowercase().contains(q) } == true)
            }
            val catMatch = selectedCategory == null || p.gameCategoriesCsv.contains(selectedCategory!!.name)
            val freeMatch = !freeOnly || EligibilityClass.fromName(p.eligibilityClass).qualifiesForPrimaryRanking
            val cashMatch = !cashOnly || p.eligibilityClass !in setOf("CLASS_C", "CLASS_F")
            val cashoutMatch = !under25Cashout || (p.minCashoutUsd != null && p.minCashoutUsd <= 25.0)
            val geoMatch = !locationEligibleOnly ||
                viewModel.geoStatusFor(p.id, settings.userStateCode, geos) != GeoStatus.RESTRICTED
            val dailyMatch = !dailyCreditsOnly || !p.dailyCreditsSummary.isNullOrBlank()
            val recentMatch = !recentlyVerifiedOnly || ((p.lastVerifiedAt ?: 0L) >= thirtyDaysAgo)

            textMatch && catMatch && freeMatch && cashMatch && cashoutMatch && geoMatch && dailyMatch && recentMatch
        }.sortedByDescending { it.overallScore }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("explorer_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Game & Platform Explorer",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Full-text search across names, terms, promos, and collected evidence",
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldBright
            )
        }

        // Search input + Save button
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search platforms, rules, promos, terms...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("explorer_search_input")
                )
                IconButton(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.testTag("save_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.BookmarkAdd,
                        contentDescription = "Save current search",
                        tint = EmeraldBright
                    )
                }
            }
        }

        // Saved searches strip
        if (savedSearches.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    savedSearches.forEach { saved ->
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.clickable { query = saved.queryText }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp)
                            ) {
                                Text(
                                    text = saved.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(onClick = { viewModel.deleteSavedSearch(saved.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete saved search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compound boolean filters
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = freeOnly, onClick = { freeOnly = !freeOnly }, label = { Text("Free Only (A+B)") })
                FilterChip(selected = cashOnly, onClick = { cashOnly = !cashOnly }, label = { Text("Cash Prizes") })
                FilterChip(selected = under25Cashout, onClick = { under25Cashout = !under25Cashout }, label = { Text("≤ $25 Cashout") })
                FilterChip(selected = locationEligibleOnly, onClick = { locationEligibleOnly = !locationEligibleOnly }, label = { Text("${settings.userStateCode} Eligible") })
                FilterChip(selected = dailyCreditsOnly, onClick = { dailyCreditsOnly = !dailyCreditsOnly }, label = { Text("Daily Credits") })
                FilterChip(selected = recentlyVerifiedOnly, onClick = { recentlyVerifiedOnly = !recentlyVerifiedOnly }, label = { Text("Verified 30d") })
            }
        }

        // Game categories
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All Categories") }
                )
                GameCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        item {
            Text(
                text = "${matchingPlatforms.size} matching record(s)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (matchingPlatforms.isEmpty()) {
            item {
                RadarEmptyState(
                    title = "No Matching Platforms",
                    body = if (platforms.isEmpty()) {
                        "Your local research database is empty. Run a Discovery Scan on Radar or ingest a public HTTPS URL."
                    } else {
                        "Try loosening your compound filters or clearing the search query."
                    }
                )
            }
        } else {
            items(matchingPlatforms, key = { it.id }) { platform ->
                PlatformIntelligenceCard(
                    platform = platform,
                    userStateCode = settings.userStateCode,
                    geoStatus = viewModel.geoStatusFor(platform.id, settings.userStateCode, geos),
                    onClick = { onOpenPlatform(platform.id) },
                    onOpenWebsite = { openExternalHttpsUrl(context, platform.officialWebsite) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Search Preset") },
            text = {
                OutlinedTextField(
                    value = saveSearchName,
                    onValueChange = { saveSearchName = it },
                    label = { Text("Preset name (e.g., WA Free Slots)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val json = """{"freeOnly":$freeOnly,"cashOnly":$cashOnly,"under25":$under25Cashout,"geo":$locationEligibleOnly,"daily":$dailyCreditsOnly,"category":"${selectedCategory?.name ?: ""}"}"""
                    viewModel.saveSearch(saveSearchName, query, json)
                    saveSearchName = ""
                    showSaveDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}
