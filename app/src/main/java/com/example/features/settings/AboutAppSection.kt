package com.example.features.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.HarmoniViewModel
import com.example.core.data.UserSettings
import com.example.core.update.GithubReleaseInfo
import com.example.core.update.GithubUpdateEngine
import com.example.core.update.UpdateCheckResult
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard

@Composable
internal fun AboutAppSection(
    viewModel: HarmoniViewModel,
    settings: UserSettings
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()

    var showRepoDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var lastCheckMessage by remember { mutableStateOf<String?>(null) }

    val configuredSlug = remember(settings.githubUpdateRepo) {
        GithubUpdateEngine.normalizeRepoSlug(settings.githubUpdateRepo)
            ?: GithubUpdateEngine.DEFAULT_REPO_SLUG
    }

    fun openGithubLink(urlBuilder: (String) -> String?, label: String) {
        val url = urlBuilder(configuredSlug) ?: return
        GithubUpdateEngine.openExternalUrl(context, url).onFailure {
            Toast.makeText(context, "Tidak dapat membuka $label.", Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerUpdateCheck() {
        val slug = configuredSlug
        lastCheckMessage = null
        viewModel.checkForGithubUpdate(slug) { result ->
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    lastCheckMessage = "Update baru: ${result.release.tagName}"
                }
                is UpdateCheckResult.UpToDate -> {
                    val msg = "Sudah versi terbaru (v${result.currentVersion})"
                    lastCheckMessage = msg
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                is UpdateCheckResult.Error -> {
                    lastCheckMessage = result.message
                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    SettingsSectionLabel("TENTANG APLIKASI")
    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Compact header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cs.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Tentang Aplikasi",
                        tint = cs.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Arc.",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Aplikasi multifungsi",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                LiquidGlassBadge(
                    text = "v${BuildConfig.VERSION_NAME}",
                    color = IncomeEmerald
                )
            }

            // Compact 2x2 link grid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactAboutTile(
                        icon = Icons.Rounded.Code,
                        label = "Kode Sumber",
                        tag = "about_source_code_row",
                        modifier = Modifier.weight(1f),
                        onClick = { openGithubLink(GithubUpdateEngine::sourceUrl, "Kode Sumber") }
                    )
                    CompactAboutTile(
                        icon = Icons.Rounded.NewReleases,
                        label = "Rilis",
                        tag = "about_releases_row",
                        modifier = Modifier.weight(1f),
                        onClick = { openGithubLink(GithubUpdateEngine::releasesUrl, "Rilis") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactAboutTile(
                        icon = Icons.Rounded.BugReport,
                        label = "Laporan Kendala",
                        tag = "about_issues_row",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            GithubUpdateEngine.openExternalUrl(context, GithubUpdateEngine.ISSUE_REPORT_URL)
                                .onFailure {
                                    Toast.makeText(context, "Tidak dapat membuka Telegram t.me/bolynohara.", Toast.LENGTH_SHORT).show()
                                }
                        }
                    )
                    CompactAboutTile(
                        icon = Icons.Rounded.Policy,
                        label = "Privacy & Policy",
                        tag = "about_privacy_policy_row",
                        modifier = Modifier.weight(1f),
                        onClick = { showPrivacyDialog = true }
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

            // Compact GitHub update bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showRepoDialog = true }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("about_github_repo_row"),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = configuredSlug,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = lastCheckMessage ?: "Pembaruan via GitHub Releases",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { triggerUpdateCheck() },
                    enabled = !isCheckingUpdate,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("about_check_update_btn")
                ) {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = cs.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = "Cek update",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Cek Update", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }

    if (showRepoDialog) {
        GithubRepoConfigDialog(
            initialRepo = settings.githubUpdateRepo,
            onSave = { slug ->
                viewModel.setGithubUpdateRepo(slug)
                showRepoDialog = false
                Toast.makeText(context, "Repositori disimpan: $slug", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showRepoDialog = false }
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }
}

@Composable
private fun CompactAboutTile(
    icon: ImageVector,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.42f))
            .border(0.8.dp, cs.outlineVariant.copy(alpha = 0.40f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = cs.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GithubRepoConfigDialog(
    initialRepo: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember(initialRepo) { mutableStateOf(initialRepo) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Repositori GitHub") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Masukkan nama repositori (owner/repo) atau tempel tautan GitHub untuk Kode Sumber, Rilis, Laporan Kendala, dan engine update otomatis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorText = null
                    },
                    label = { Text("owner/repo") },
                    placeholder = { Text(GithubUpdateEngine.REPO_HINT) },
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_github_repo_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val slug = GithubUpdateEngine.normalizeRepoSlug(input)
                    if (slug == null) {
                        errorText = "Format tidak valid. Gunakan owner/repo, contoh: ${GithubUpdateEngine.REPO_HINT}"
                    } else {
                        onSave(slug)
                    }
                },
                modifier = Modifier.testTag("about_github_repo_save_btn")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun GithubUpdateDialog(
    release: GithubReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sizeText = remember(release.apkSizeBytes) { GithubUpdateEngine.formatBytes(release.apkSizeBytes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = cs.primary) },
        title = { Text("Pembaruan Tersedia") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primary.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = release.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} → ${release.tagName}" +
                                    if (sizeText.isNotEmpty()) " • $sizeText" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary
                            )
                        }
                    }
                }

                if (release.notes.isNotBlank()) {
                    Text(
                        text = "Catatan Rilis",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        text = release.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }

                if (!release.htmlUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            GithubUpdateEngine.openExternalUrl(context, release.htmlUrl).onFailure {
                                Toast.makeText(context, "Tidak dapat membuka halaman rilis.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_open_release_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka Halaman Rilis")
                    }
                }
            }
        },
        confirmButton = {
            if (!release.apkDownloadUrl.isNullOrBlank()) {
                Button(
                    onClick = {
                        GithubUpdateEngine.startApkDownload(context, release)
                            .onSuccess {
                                Toast.makeText(
                                    context,
                                    "Mengunduh ${release.apkFileName ?: "APK"}. Cek notifikasi untuk memasang.",
                                    Toast.LENGTH_LONG
                                ).show()
                                onDismiss()
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Gagal memulai unduhan APK.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    },
                    modifier = Modifier.testTag("update_download_apk_btn")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unduh APK")
                }
            } else {
                Button(
                    onClick = {
                        GithubUpdateEngine.openExternalUrl(context, release.htmlUrl)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("update_view_github_btn")
                ) {
                    Text("Lihat di GitHub")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Nanti") }
        }
    )
}

@Composable
private fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Policy, contentDescription = null, tint = cs.primary) },
        title = { Text("Privacy & Policy") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Terakhir diperbarui: 24 Desember 2026",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                PrivacyPolicySection(
                    title = "1. Pengumpulan & Penyimpanan Data",
                    body = "Arc. dirancang mengutamakan privasi (offline-first). Seluruh catatan, tugas, agenda, jurnal, transaksi keuangan, tabungan, dan pengaturan pribadi Anda disimpan secara lokal di perangkat Anda dan tidak dikirim ke server pengembang."
                )
                PrivacyPolicySection(
                    title = "2. Izin Perangkat",
                    body = "Aplikasi hanya meminta izin sesuai fitur yang Anda gunakan: Lokasi (untuk perhitungan jadwal salat, arah kiblat, dan pelacakan lari GPS), Notifikasi (untuk pengingat harian dan suara adzan), serta penyimpanan file sistem saat Anda mengekspor/mengimpor backup JSON, CSV, atau PDF."
                )
                PrivacyPolicySection(
                    title = "3. Layanan Pihak Ketiga",
                    body = "Beberapa fitur opsional terhubung langsung ke layanan publik seperti MyAnimeList / Jikan (informasi anime & manga), GitHub Releases (pemeriksaan pembaruan aplikasi), serta API olahraga jika Anda mengaktifkannya secara manual. Penggunaan layanan tersebut tunduk pada kebijakan privasi masing-masing penyedia."
                )
                PrivacyPolicySection(
                    title = "4. Akun MyAnimeList",
                    body = "Jika Anda memilih login ke MyAnimeList, token akses disimpan secara lokal di perangkat Anda hanya untuk menyinkronkan daftar anime/manga milik Anda. Anda dapat keluar dan menghapus sesi tersebut kapan saja."
                )
                PrivacyPolicySection(
                    title = "5. Kendali & Penghapusan Data",
                    body = "Anda memiliki kendali penuh atas data Anda. Anda dapat mencadangkan, mengekspor, atau menghapus seluruh data lokal aplikasi kapan saja melalui menu Pengaturan."
                )
                PrivacyPolicySection(
                    title = "6. Kontak & Laporan Kendala",
                    body = "Jika memiliki pertanyaan mengenai kebijakan privasi ini atau menemukan kendala teknis, silakan hubungi pengembang melalui Telegram: t.me/bolynohara atau repositori github.com/bolynohara/Arc.-app."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("privacy_policy_close_btn")
            ) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun PrivacyPolicySection(
    title: String,
    body: String
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
    }
}
