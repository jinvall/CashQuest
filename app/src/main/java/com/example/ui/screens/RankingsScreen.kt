package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.EligibilityClass
import com.example.core.model.RankingCategory
import com.example.engine.ranking.RankingEngine
import com.example.ui.components.ComplianceNoticeStrip
import com.example.ui.components.PlatformIntelligenceCard
import com.example.ui.components.RadarEmptyState
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.ObsidianBg
import com.example.ui.viewmodel.MainViewModel

@Composable
fun RankingsScreen(
    viewModel: MainViewModel,
    onOpenPlatform: (String) -> Unit,
    onOpenResearch: () -> Unit
) {
    val context = LocalContext.current
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    val geos by viewModel.geoRestrictions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val classTabs = listOf(
        "Qualifying (A+B)",
        "Noncash (C)",
        "Unverified (E)",
        "Purchase (D)",
        "Inactive (F)"
    )

    var selectedCategory by remember { mutableStateOf(RankingCategory.OVERALL) }

    val filteredAndSorted = remember(platforms, selectedTab, selectedCategory) {
        val subset = platforms.filter { p ->
            val ec = EligibilityClass.fromName(p.eligibilityClass)
            when (selectedTab) {
                0 -> ec.qualifiesForPrimaryRanking
                1 -> ec == EligibilityClass.CLASS_C
                2 -> ec == EligibilityClass.CLASS_E
                3 -> ec == EligibilityClass.CLASS_D
                else -> ec == EligibilityClass.CLASS_F
            }
        }
        RankingEngine.sortForCategory(subset, selectedCategory)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "Top Opportunities",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Transparent scoring & cashout comparison • State: ${settings.userStateCode}",
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldBright
            )
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = ObsidianBg,
            edgePadding = 16.dp,
            modifier = Modifier.testTag("rankings_class_tabs")
        ) {
            classTabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RankingCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label, maxLines = 1) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("rankings_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ComplianceNoticeStrip(
                    text = when (selectedTab) {
                        0 -> "Only Class A & B zero-cost platforms appear here. High promo value cannot override low payout evidence confidence."
                        1 -> "Class C offers free gameplay with virtual/noncash rewards only — strictly separated from withdrawable cash rankings."
                        2 -> "Class E platforms lack sufficient independent evidence. Audit official terms and payout reports in Research."
                        3 -> "Class D requires purchases/deposits for cash eligibility and is excluded from primary zero-cost rankings."
                        else -> "Historical archive of expired or inactive promotions (Class F)."
                    }
                )
            }

            if (filteredAndSorted.isEmpty()) {
                item {
                    RadarEmptyState(
                        title = "No ${classTabs[selectedTab]} Records",
                        body = "Run autonomous discovery or manually add a public HTTPS platform in the Research workspace to populate rankings.",
                        primaryActionLabel = "Open Research",
                        onPrimaryAction = onOpenResearch
                    )
                }
            } else {
                items(filteredAndSorted, key = { it.id }) { platform ->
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
    }
}
