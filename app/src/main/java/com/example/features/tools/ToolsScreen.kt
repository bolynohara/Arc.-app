package com.example.features.tools

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.HarmoniViewModel
import com.example.features.ibadah.TimeAndHijriCalendarSection
import com.example.ui.theme.HarmoniTabTransition
import com.example.ui.theme.LiquidGlassSegmentedTabs

@Composable
fun ToolsScreen(
    viewModel: HarmoniViewModel,
    contentPadding: PaddingValues,
    isLandscape: Boolean = false,
    isTabVisibleProvider: () -> Boolean = { true }
) {
    val subTab by viewModel.toolsSubTab.collectAsStateWithLifecycle()
    val safeSubTab = subTab.coerceIn(0, 7)
    val cs = MaterialTheme.colorScheme
    val tabs = remember { listOf("Kalkulator", "Konversi", "Alat Teks", "DNS", "Share", "Download", "Kalender", "Anime") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = if (isLandscape) 12.dp else 16.dp,
                end = if (isLandscape) 12.dp else 16.dp,
                top = contentPadding.calculateTopPadding() + if (isLandscape) 4.dp else 10.dp
            )
    ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Construction,
                            contentDescription = "Alat",
                            tint = cs.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Alat",
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                            maxLines = 1
                        )
                    }
                    LiquidGlassSegmentedTabs(
                        tabs = tabs,
                        selectedIndex = safeSubTab,
                        onSelect = { viewModel.setToolsSubTab(it) },
                        tagPrefix = "tools_tab",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Construction,
                        contentDescription = "Alat Lengkap",
                        tint = cs.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "Alat Lengkap",
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onSurface
                    )
                }
                Spacer(Modifier.height(10.dp))
                LiquidGlassSegmentedTabs(
                    tabs = tabs,
                    selectedIndex = safeSubTab,
                    onSelect = { viewModel.setToolsSubTab(it) },
                    tagPrefix = "tools_tab"
                )
                Spacer(Modifier.height(12.dp))
            }

            HarmoniTabTransition(
                targetIndex = safeSubTab,
                label = "tools_content",
                modifier = Modifier.weight(1f)
            ) { index ->
                when (index) {
                    0 -> CalculatorTab(viewModel, contentPadding.calculateBottomPadding())
                    1 -> UnitConverterTab(contentPadding.calculateBottomPadding())
                    2 -> TextToolsTab(contentPadding.calculateBottomPadding())
                    3 -> DnsDirectoryTab(contentPadding.calculateBottomPadding())
                    4 -> LocalShareTab(contentPadding.calculateBottomPadding())
                    5 -> MediaDownloaderTab(contentPadding.calculateBottomPadding())
                    6 -> TimeAndHijriCalendarSection(
                        viewModel = viewModel,
                        bottomPadding = contentPadding.calculateBottomPadding(),
                        isTabVisibleProvider = isTabVisibleProvider
                    )
                    else -> AnimeListTab(contentPadding.calculateBottomPadding())
                }
            }
    }
}
