package com.example.features.settings

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.HarmoniViewModel
import com.example.core.data.DataBackupHelper
import com.example.core.data.PdfExportHelper
import com.example.core.notifications.AdzanSoundOption
import com.example.core.notifications.NotificationHelper
import com.example.core.utils.DisplayRefreshRateHelper
import com.example.core.utils.PrayerTimeCalculator
import com.example.features.finance.FinanceCsvHelper
import com.example.features.ibadah.AdzanSoundPickerDialog
import com.example.features.ibadah.QuranReciter
import com.example.features.ibadah.QuranReciterPickerDialog
import com.example.features.tools.FootballApiPasscodeDialog
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalLiquidGlassConfig
import com.example.ui.theme.QuranFontOption
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
import com.example.ui.theme.themeColorPresets
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    viewModel: HarmoniViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val agenda by viewModel.agenda.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val journals by viewModel.journals.collectAsStateWithLifecycle()
    val finances by viewModel.finances.collectAsStateWithLifecycle()
    val savings by viewModel.savings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var showUserNameDialog by remember { mutableStateOf(false) }
    var showThemeColorDialog by remember { mutableStateOf(false) }
    var showCustomColorDialog by remember { mutableStateOf(false) }
    var showArabicFontDialog by remember { mutableStateOf(false) }
    var showReciterDialog by remember { mutableStateOf(false) }
    var showAdzanDialog by remember { mutableStateOf(false) }
    var showFootballPasscodeDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val activeFont = remember(settings.quranFontKey) {
        QuranFontOption.fromKey(settings.quranFontKey)
    }
    val activeReciter = remember(settings.quranReciterKey) {
        QuranReciter.fromKey(settings.quranReciterKey)
    }
    val activeAdzan = remember(settings.adzanSoundKey) {
        AdzanSoundOption.fromKey(settings.adzanSoundKey)
    }
    val refreshInfo = remember(context) {
        DisplayRefreshRateHelper.getDisplayRefreshInfo(context)
    }
    val totalRecords = agenda.size + tasks.size + notes.size + journals.size + finances.size + savings.size
    val backupCount = notes.size + tasks.size + finances.size
    val backupSummary = "${notes.size} catatan • ${tasks.size} tugas • ${finances.size} transaksi • ${journals.size} jurnal"

    val exportAllJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = DataBackupHelper.exportAllToJson(context, uri, notes, tasks, finances)
                res.onSuccess { count ->
                    Toast.makeText(
                        context,
                        "Backup JSON tersimpan ($count data: catatan, tugas & keuangan)",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal ekspor backup JSON", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportAllCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = DataBackupHelper.exportAllToCsv(context, uri, notes, tasks, finances)
                res.onSuccess { count ->
                    Toast.makeText(
                        context,
                        "Backup CSV tersimpan ($count data: catatan, tugas & keuangan)",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal ekspor backup CSV", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FinanceCsvHelper.exportToUri(context, uri, finances)
                res.onSuccess { count ->
                    Toast.makeText(context, "Berhasil ekspor $count transaksi ke CSV", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal ekspor CSV", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FinanceCsvHelper.importFromUri(context, uri)
                res.onSuccess { imported ->
                    if (imported.importedRecords.isNotEmpty()) {
                        viewModel.importFinanceRecords(imported.importedRecords)
                        val skipMsg = if (imported.skippedRows > 0) " (${imported.skippedRows} dilewati)" else ""
                        Toast.makeText(
                            context,
                            "Berhasil impor ${imported.importedRecords.size} transaksi$skipMsg",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(context, "Tidak ada baris transaksi valid di file CSV.", Toast.LENGTH_LONG).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal impor CSV", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportFinancePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = PdfExportHelper.exportFinanceReportPdf(context, uri, finances)
                res.onSuccess { count ->
                    Toast.makeText(
                        context,
                        "PDF Laporan Keuangan tersimpan ($count transaksi)",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal ekspor PDF keuangan", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportNotesPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = PdfExportHelper.exportDailyNotesPdf(context, uri, journals, notes)
                res.onSuccess { count ->
                    Toast.makeText(
                        context,
                        "PDF Catatan Harian tersimpan ($count item)",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal ekspor PDF catatan", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setNotifGlobalEnabled(true)
            viewModel.sendTestNotification()
            Toast.makeText(context, "Izin notifikasi diaktifkan", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Izin notifikasi ditolak oleh sistem", Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pengaturan", style = MaterialTheme.typography.headlineMedium)
                LiquidGlassBadge(text = "Offline", color = IncomeEmerald, icon = Icons.Rounded.OfflinePin)
            }

            // UMUM
            SettingsSectionLabel("UMUM")
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
                SettingsRowItem(
                    icon = Icons.Rounded.Person,
                    title = "Nama Sapaan",
                    subtitle = settings.userName.ifBlank { "User" },
                    tag = "settings_username_row",
                    onClick = { showUserNameDialog = true }
                )
            }

            // TAMPILAN
            SettingsSectionLabel("TAMPILAN")
            val isDarkUi = LocalLiquidGlassConfig.current.isDark
            val glassStyles = remember {
                listOf(
                    UiStyle.LIQUID_GLASS,
                    UiStyle.AURORA_GRADIENT,
                    UiStyle.MINIMALISM,
                    UiStyle.GLASSMORPHISM,
                    UiStyle.CLAYMORPHISM
                )
            }
            val glassActive = !settings.liteMode && settings.uiStyle != UiStyle.MINIMALISM
            val appliedHz = refreshInfo.resolveAppliedHz(settings.targetRefreshRateHz)
            val matchedPreset = if (settings.useCustomThemeColor) {
                themeColorPresets.firstOrNull { it.argb == settings.customThemeColor }
            } else null
            val themeColorLabel = when {
                matchedPreset != null -> matchedPreset.name
                settings.useCustomThemeColor -> String.format(Locale.US, "#%06X", 0xFFFFFFL and settings.customThemeColor)
                settings.dynamicColor -> "Wallpaper"
                else -> "Default Teal"
            }

            // Unified compact card: Mode Tema, Gaya Tema (Material You incl. Dynamic Color / Liquid Glass),
            // Palet Warna, Animasi Halus, Intensitas, Mode Ringan, Label Nav & Refresh
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Mode Tema chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = {
                                    Text(
                                        mode.label,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                    // Gaya Tema selector (2 options: Material You + Dynamic Color & Liquid Glass)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Gaya Tema",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Text(
                                text = settings.uiStyle.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        // Restored Gaya Tema strip (all 5 styles)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(glassStyles, key = { it.key }) { style ->
                                val selected = settings.uiStyle == style
                                val previewBg: Brush = when (style) {
                                    UiStyle.LIQUID_GLASS -> Brush.linearGradient(
                                        listOf(
                                            cs.primary.copy(alpha = 0.48f),
                                            Color.White.copy(alpha = if (isDarkUi) 0.18f else 0.78f),
                                            cs.secondary.copy(alpha = 0.38f)
                                        )
                                    )
                                    UiStyle.AURORA_GRADIENT -> Brush.linearGradient(
                                        listOf(
                                            cs.primary.copy(alpha = 0.72f),
                                            cs.tertiary.copy(alpha = 0.65f),
                                            cs.secondary.copy(alpha = 0.68f)
                                        )
                                    )
                                    UiStyle.GLASSMORPHISM -> Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (isDarkUi) 0.24f else 0.88f),
                                            cs.primaryContainer.copy(alpha = 0.58f),
                                            Color.White.copy(alpha = if (isDarkUi) 0.12f else 0.72f)
                                        )
                                    )
                                    UiStyle.CLAYMORPHISM -> Brush.linearGradient(
                                        listOf(
                                            cs.secondaryContainer,
                                            cs.primaryContainer
                                        )
                                    )
                                    UiStyle.MINIMALISM -> Brush.linearGradient(
                                        listOf(cs.primaryContainer, cs.surfaceContainerHigh)
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .width(126.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) cs.primary.copy(alpha = if (isDarkUi) 0.22f else 0.12f)
                                            else cs.surfaceContainerHigh.copy(alpha = if (isDarkUi) 0.38f else 0.65f)
                                        )
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) cs.primary else cs.outlineVariant.copy(alpha = 0.40f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { viewModel.setUiStyle(style) }
                                        .padding(horizontal = 9.dp, vertical = 8.dp)
                                        .testTag("ui_style_${style.key}"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 34.dp, height = 16.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(previewBg)
                                                .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                        )
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "${style.label} aktif",
                                                tint = cs.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) cs.primary else cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = style.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Compact unified panel: Material You (co-enabled with any Gaya Tema),
                        // Palet Warna, Animasi Halus, Intensitas, plus Mode Ringan / Label Nav / Refresh
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceContainerHigh.copy(alpha = if (isDarkUi) 0.42f else 0.55f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("settings_glass_row"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // 0. Material You (Warna Dinamis) — can stay ON with Liquid Glass or any style
                            val materialYouOn = settings.dynamicColor && !settings.useCustomThemeColor
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.setDynamicColor(!materialYouOn) }
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wallpaper,
                                        contentDescription = null,
                                        tint = if (materialYouOn) cs.primary else cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Material You",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (materialYouOn) "Warna wallpaper aktif bersama gaya" else "Ikuti warna wallpaper",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Switch(
                                    checked = materialYouOn,
                                    onCheckedChange = { viewModel.setDynamicColor(it) },
                                    modifier = Modifier.testTag("settings_dynamic_color_switch")
                                )
                            }

                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

                            // 1. Palet Warna (compact)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showThemeColorDialog = true }
                                    .padding(horizontal = 4.dp)
                                    .testTag("settings_theme_color_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Palet Warna",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = cs.onSurface
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = themeColorLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (settings.useCustomThemeColor) Color(settings.customThemeColor) else cs.primary
                                            )
                                            .border(1.dp, cs.outlineVariant, CircleShape)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

                            // 2. Animasi Halus (compact)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !settings.liteMode) {
                                        viewModel.setSmoothAnimations(!settings.smoothAnimations)
                                    }
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Animasi Halus",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = if (settings.liteMode) cs.onSurfaceVariant else cs.onSurface
                                    )
                                    if (settings.liteMode) {
                                        Text(
                                            text = "Nonaktif di Mode Ringan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = !settings.liteMode && settings.smoothAnimations,
                                    enabled = !settings.liteMode,
                                    onCheckedChange = { viewModel.setSmoothAnimations(it) },
                                    modifier = Modifier.testTag("settings_smooth_anim_switch")
                                )
                            }

                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

                            // 3. Intensitas (compact slider row)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Intensitas",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = if (glassActive) cs.onSurface else cs.onSurfaceVariant,
                                    modifier = Modifier.width(68.dp)
                                )
                                Slider(
                                    value = settings.glassIntensity,
                                    onValueChange = { viewModel.setGlassIntensity(it) },
                                    valueRange = 0.25f..1.0f,
                                    enabled = glassActive,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_glass_slider")
                                )
                                Text(
                                    text = when {
                                        settings.liteMode -> "Ringan"
                                        !glassActive -> "Off"
                                        else -> "${(settings.glassIntensity * 100).roundToInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (glassActive) cs.primary else cs.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(42.dp)
                                )
                            }

                            HorizontalDivider(
                                color = cs.outlineVariant.copy(alpha = 0.25f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )

                            // 4. Compact 3-column toggles: Mode Ringan | Label Nav | Refresh
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactThemeToggleTile(
                                    icon = Icons.Rounded.Speed,
                                    label = "Mode Ringan",
                                    status = if (settings.liteMode) "Aktif" else "Off",
                                    active = settings.liteMode,
                                    isDarkUi = isDarkUi,
                                    tag = "settings_lite_mode_switch",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val enabled = !settings.liteMode
                                        viewModel.setLiteMode(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Mode Ringan diaktifkan" else "Mode Ringan dimatikan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                                CompactThemeToggleTile(
                                    icon = Icons.Rounded.MenuBook,
                                    label = "Label Nav",
                                    status = if (settings.navShowLabels) "Teks" else "Ikon",
                                    active = settings.navShowLabels,
                                    isDarkUi = isDarkUi,
                                    tag = "settings_nav_labels_switch",
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.setNavShowLabels(!settings.navShowLabels) }
                                )
                                CompactThemeToggleTile(
                                    icon = Icons.Rounded.Bolt,
                                    label = "Refresh",
                                    status = if (settings.refreshRateEnabled) "$appliedHz Hz" else "Auto",
                                    active = settings.refreshRateEnabled,
                                    isDarkUi = isDarkUi,
                                    tag = "settings_refresh_rate_switch",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val enabled = !settings.refreshRateEnabled
                                        viewModel.setRefreshRateEnabled(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Refresh rate ${refreshInfo.resolveAppliedHz(settings.targetRefreshRateHz)} fps diaktifkan"
                                            else "Refresh rate dikembalikan ke otomatis sistem",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }

                            AnimatedVisibility(visible = settings.refreshRateEnabled) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        DisplayRefreshRateHelper.SELECTABLE_RATES.forEach { hz ->
                                            FilterChip(
                                                selected = settings.targetRefreshRateHz == hz,
                                                onClick = {
                                                    viewModel.setTargetRefreshRateHz(hz)
                                                    val actual = refreshInfo.resolveAppliedHz(hz)
                                                    Toast.makeText(
                                                        context,
                                                        if (hz > refreshInfo.maxSupportedHz) {
                                                            "Layar maks ${refreshInfo.maxSupportedHz} Hz — diterapkan $actual fps"
                                                        } else {
                                                            "Refresh rate diatur ke $actual fps"
                                                        },
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                label = {
                                                    Text(
                                                        text = "$hz fps",
                                                        maxLines = 1,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("refresh_rate_${hz}")
                                            )
                                        }
                                    }
                                    if (settings.targetRefreshRateHz > refreshInfo.maxSupportedHz) {
                                        Text(
                                            text = "Maks layar ${refreshInfo.maxSupportedHz} Hz (aktif: $appliedHz Hz).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // BACAAN & FONT ARAB (Compact 2x2 grid)
            SettingsSectionLabel("BACAAN & FONT ARAB")
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactDataActionTile(
                            icon = Icons.Rounded.FormatSize,
                            title = "Font Arab",
                            subtitle = "${activeFont.label} • ${settings.quranFontSizeSp.roundToInt()}sp",
                            tag = "settings_arabic_font_row",
                            modifier = Modifier.weight(1f),
                            onClick = { showArabicFontDialog = true }
                        )
                        CompactDataActionTile(
                            icon = Icons.Rounded.VolumeUp,
                            title = "Suara Qari",
                            subtitle = activeReciter.displayName,
                            tag = "settings_quran_reciter_row",
                            modifier = Modifier.weight(1f),
                            onClick = { showReciterDialog = true }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactThemeToggleTile(
                            icon = Icons.Rounded.MenuBook,
                            label = "Teks Latin",
                            status = if (settings.quranShowLatin) "Aktif" else "Off",
                            active = settings.quranShowLatin,
                            isDarkUi = isDarkUi,
                            tag = "settings_quran_latin_switch",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                viewModel.setQuranPrefs(
                                    settings.quranFontSizeSp,
                                    !settings.quranShowLatin,
                                    settings.quranShowTranslation
                                )
                            }
                        )
                        CompactThemeToggleTile(
                            icon = Icons.Rounded.Translate,
                            label = "Arti / Terjemahan",
                            status = if (settings.quranShowTranslation) "Aktif" else "Off",
                            active = settings.quranShowTranslation,
                            isDarkUi = isDarkUi,
                            tag = "settings_quran_trans_switch",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                viewModel.setQuranPrefs(
                                    settings.quranFontSizeSp,
                                    settings.quranShowLatin,
                                    !settings.quranShowTranslation
                                )
                            }
                        )
                    }
                }
            }

            // NOTIFIKASI
            SettingsSectionLabel("NOTIFIKASI")
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Pengingat Harian",
                    subtitle = "Solat, agenda & tugas",
                    checked = settings.notifGlobalEnabled,
                    tag = "settings_notif_switch",
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setNotifGlobalEnabled(enabled)
                        }
                    }
                )
                SettingsDivider()
                SettingsRowItem(
                    icon = Icons.Rounded.VolumeUp,
                    title = "Alarm & Suara Adzan",
                    subtitle = if (settings.prayerAlarmEnabled) activeAdzan.label else "Nonaktif • Hanya notifikasi",
                    tag = "settings_adzan_sound_row",
                    onClick = { showAdzanDialog = true }
                )
                SettingsDivider()
                SettingsRowItem(
                    icon = Icons.Rounded.NotificationsNone,
                    title = "Kirim Notifikasi Uji",
                    tag = "test_notif_btn",
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.sendTestNotification()
                            Toast.makeText(context, "Notifikasi uji dikirim", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            // SEPAK BOLA (API) — Single master toggle (default OFF to save quota & battery)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SEPAK BOLA (API)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.primary
                )
                LiquidGlassBadge(
                    text = if (settings.footballApiMasterEnabled) "Aktif" else "Nonaktif",
                    color = if (settings.footballApiMasterEnabled) IncomeEmerald else cs.onSurfaceVariant,
                    icon = Icons.Rounded.SportsSoccer
                )
            }
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.SportsSoccer,
                    title = "API Jadwal Bola",
                    subtitle = if (settings.footballApiMasterEnabled) {
                        "Aktif • Skor live, jadwal & statistik pertandingan"
                    } else {
                        "Nonaktif (terkunci sandi) • Hemat kuota & baterai saat tidak dipakai"
                    },
                    checked = settings.footballApiMasterEnabled,
                    tag = "settings_football_api_master_switch",
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            showFootballPasscodeDialog = true
                        } else {
                            viewModel.setFootballApiMasterEnabled(false)
                            Toast.makeText(
                                context,
                                "API Jadwal Bola dimatikan",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }

            if (showFootballPasscodeDialog) {
                FootballApiPasscodeDialog(
                    storedHashHex = settings.footballApiPasscodeHash,
                    storedSaltHex = settings.footballApiPasscodeSalt,
                    onSetupPasscode = { hash, salt ->
                        viewModel.saveFootballApiPasscodeHash(hash, salt)
                    },
                    onVerified = {
                        showFootballPasscodeDialog = false
                        viewModel.setFootballApiMasterEnabled(true)
                        Toast.makeText(
                            context,
                            "API Jadwal Bola diaktifkan",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDismiss = { showFootballPasscodeDialog = false }
                )
            }

            // DATA & CADANGAN (Compact 2-column grid)
            SettingsSectionLabel("DATA & CADANGAN")
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = backupSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactDataActionTile(
                            icon = Icons.Rounded.DataObject,
                            title = "Backup JSON",
                            subtitle = "Catatan, tugas & uang",
                            enabled = backupCount > 0,
                            tag = "settings_export_all_json_btn",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportAllJsonLauncher.launch("arc_backup_lengkap_$stamp.json")
                            }
                        )
                        CompactDataActionTile(
                            icon = Icons.Rounded.TableChart,
                            title = "Backup CSV",
                            subtitle = "Catatan, tugas & uang",
                            enabled = backupCount > 0,
                            tag = "settings_export_all_csv_btn",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportAllCsvLauncher.launch("arc_backup_lengkap_$stamp.csv")
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactDataActionTile(
                            icon = Icons.Rounded.PictureAsPdf,
                            title = "PDF Keuangan",
                            subtitle = "${finances.size} transaksi • A4",
                            enabled = finances.isNotEmpty(),
                            tag = "settings_export_finance_pdf_btn",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportFinancePdfLauncher.launch("arc_laporan_keuangan_$stamp.pdf")
                            }
                        )
                        CompactDataActionTile(
                            icon = Icons.Rounded.PictureAsPdf,
                            title = "PDF Catatan",
                            subtitle = "${journals.size} jurnal • ${notes.size} note",
                            enabled = journals.isNotEmpty() || notes.isNotEmpty(),
                            tag = "settings_export_notes_pdf_btn",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportNotesPdfLauncher.launch("arc_catatan_harian_$stamp.pdf")
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactDataActionTile(
                            icon = Icons.Rounded.Download,
                            title = "Ekspor CSV",
                            subtitle = "Keuangan (${finances.size})",
                            enabled = finances.isNotEmpty(),
                            tag = "settings_export_csv_btn",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportCsvLauncher.launch("arc_keuangan_$stamp.csv")
                            }
                        )
                        CompactDataActionTile(
                            icon = Icons.Rounded.UploadFile,
                            title = "Impor CSV",
                            subtitle = "Pulihkan keuangan",
                            tag = "settings_import_csv_btn",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                            }
                        )
                    }
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showResetConfirm = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("settings_clear_data_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = ExpenseRose,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = "Hapus Semua Data",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ExpenseRose
                            )
                        }
                        Text(
                            text = "$totalRecords item",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // TENTANG APLIKASI & UPDATE GITHUB
            AboutAppSection(
                viewModel = viewModel,
                settings = settings
            )
        }
    }

    if (showUserNameDialog) {
        UserNameDialog(
            initialName = settings.userName,
            onSave = { saved ->
                viewModel.setUserName(saved)
                showUserNameDialog = false
                Toast.makeText(context, "Nama sapaan disimpan: $saved", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showUserNameDialog = false }
        )
    }

    if (showThemeColorDialog) {
        ThemeColorDialog(
            useCustomColor = settings.useCustomThemeColor,
            currentArgb = settings.customThemeColor,
            onSelectPreset = { argb -> viewModel.setCustomThemeColor(argb) },
            onOpenCustomPicker = {
                showThemeColorDialog = false
                showCustomColorDialog = true
            },
            onDismiss = { showThemeColorDialog = false }
        )
    }

    if (showCustomColorDialog) {
        CustomColorPickerDialog(
            initialArgb = settings.customThemeColor,
            onApply = { argb, hex ->
                viewModel.setCustomThemeColor(argb)
                showCustomColorDialog = false
                Toast.makeText(context, "Warna tema diterapkan: $hex", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCustomColorDialog = false }
        )
    }

    if (showArabicFontDialog) {
        ArabicFontDialog(
            currentFontKey = settings.quranFontKey,
            currentFontSizeSp = settings.quranFontSizeSp,
            onSelectFont = { viewModel.setQuranFont(it) },
            onFontSizeChange = { size ->
                viewModel.setQuranPrefs(size, settings.quranShowLatin, settings.quranShowTranslation)
            },
            onDismiss = { showArabicFontDialog = false }
        )
    }

    if (showReciterDialog) {
        QuranReciterPickerDialog(
            selectedKey = settings.quranReciterKey,
            onSelectReciter = { viewModel.setQuranReciterKey(it) },
            onDismiss = { showReciterDialog = false }
        )
    }

    if (showAdzanDialog) {
        AdzanSoundPickerDialog(
            alarmEnabled = settings.prayerAlarmEnabled,
            selectedKey = settings.adzanSoundKey,
            onAlarmEnabledChange = { viewModel.setPrayerAlarmEnabled(it) },
            onSelectSound = { viewModel.setAdzanSoundKey(it) },
            onDismiss = { showAdzanDialog = false }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Hapus Semua Data?") },
            text = {
                Text("Seluruh agenda, tugas, catatan, jurnal, tabungan, transaksi keuangan, dan bookmark Al-Qur'an di perangkat ini akan dihapus.")
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearAllUserData()
                    showResetConfirm = false
                    Toast.makeText(context, "Semua data lokal dibersihkan", Toast.LENGTH_SHORT).show()
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
internal fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
    )
}

@Composable
internal fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    tag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .let { if (tag != null) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.12f * contentAlpha)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint.copy(alpha = contentAlpha),
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = (if (tint == ExpenseRose) ExpenseRose else cs.onSurface).copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant.copy(alpha = contentAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant.copy(alpha = contentAlpha),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    tag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(cs.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (tag != null) Modifier.testTag(tag) else Modifier
        )
    }
}

@Composable
private fun CompactDataActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = modifier
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceContainerHigh.copy(alpha = 0.55f))
            .border(
                width = 1.dp,
                color = cs.outlineVariant.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(cs.primary.copy(alpha = 0.12f * contentAlpha)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = cs.primary.copy(alpha = contentAlpha),
                modifier = Modifier.size(16.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurface.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactThemeToggleTile(
    icon: ImageVector,
    label: String,
    status: String,
    active: Boolean,
    isDarkUi: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (active) cs.primary.copy(alpha = if (isDarkUi) 0.22f else 0.13f)
                else cs.surface.copy(alpha = if (isDarkUi) 0.30f else 0.65f)
            )
            .border(
                width = if (active) 1.25.dp else 1.dp,
                color = if (active) cs.primary.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.30f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) cs.primary else cs.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) cs.primary else cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) cs.primary else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
