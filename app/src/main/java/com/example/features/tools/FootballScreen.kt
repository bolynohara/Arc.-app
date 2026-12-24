package com.example.features.tools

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Top-level screen hosting Sepak Bola directly from the main navigation bar/rail.
 */
@Composable
fun FootballScreen(
    contentPadding: PaddingValues,
    isLandscape: Boolean = false
) {
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = if (isLandscape) 12.dp else 16.dp,
                end = if (isLandscape) 12.dp else 16.dp,
                top = contentPadding.calculateTopPadding() + if (isLandscape) 4.dp else 10.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsSoccer,
                contentDescription = "Sepak Bola",
                tint = cs.primary,
                modifier = Modifier.size(if (isLandscape) 22.dp else 26.dp)
            )
            Text(
                text = "Sepak Bola",
                style = if (isLandscape) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                color = cs.onSurface,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(if (isLandscape) 6.dp else 10.dp))
        FootballTab(
            bottomPadding = contentPadding.calculateBottomPadding(),
            modifier = Modifier.weight(1f)
        )
    }
}
