package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.FreeImageEnginePreference
import com.example.core.StudioPreferences
import com.example.data.model.CostEstimator
import com.example.ui.components.StatusPill
import com.example.ui.viewmodel.StorageStats
import com.example.ui.components.StudioCard
import com.example.ui.theme.AnimoraBorder
import com.example.ui.theme.AnimoraCyan
import com.example.ui.theme.AnimoraError
import com.example.ui.theme.AnimoraGold
import com.example.ui.theme.AnimoraGoldContainer
import com.example.ui.theme.AnimoraLavender
import com.example.ui.theme.AnimoraPrimaryDeep
import com.example.ui.theme.AnimoraSuccess
import com.example.ui.theme.AnimoraSuccessContainer
import com.example.ui.theme.AnimoraSurface
import com.example.ui.theme.AnimoraTextMuted
import com.example.ui.theme.AnimoraViolet

@Composable
fun SettingsScreen(
    userEmail: String,
    userName: String,
    preferences: StudioPreferences,
    storageStats: StorageStats = StorageStats(),
    geminiHealthMessage: String? = null,
    isTestingGemini: Boolean = false,
    veoHealthMessage: String?,
    isTestingVeo: Boolean,
    isVeoConfigured: Boolean,
    onSaveGeminiApiKey: (String) -> Unit = {},
    onTestGeminiApiKey: (String) -> Unit = {},
    onSelectFreeImageEngine: (FreeImageEnginePreference) -> Unit = {},
    onClearCache: () -> Unit = {},
    onSaveVeoUrl: (String) -> Unit,
    onTestVeoUrl: (String) -> Unit,
    onTogglePaidConfirm: (Boolean) -> Unit,
    onTogglePaidIntegrations: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var apiKeyInput by remember(preferences.geminiApiKey) { mutableStateOf(preferences.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var urlInput by remember(preferences.veoProxyUrl) { mutableStateOf(preferences.veoProxyUrl) }
    var showEnablePaidWarning by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AnimoraTextMuted
                )
            }
        }

        // Bring Your Own Free Google AI Studio API Key Card
        item {
            StudioCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, null, tint = AnimoraSuccess, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Google AI Studio API Key (Gratis)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    StatusPill(
                        label = if (preferences.geminiApiKey.isNotBlank()) "TERSIMPAN" else "OPSIONAL",
                        color = if (preferences.geminiApiKey.isNotBlank()) AnimoraSuccess else AnimoraLavender,
                        containerColor = if (preferences.geminiApiKey.isNotBlank()) AnimoraSuccessContainer else AnimoraPrimaryDeep.copy(alpha = 0.6f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Cara ambil key gratis: 1) Buka aistudio.google.com → 2) Pilih 'Get API key' → 3) Buat key gratis (tanpa kartu kredit) → 4) Tempel di bawah. Disimpan terenkripsi dengan Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AnimoraTextMuted
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("API Key Gemini Free Tier") },
                    placeholder = { Text("AIza...") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showApiKey) "Sembunyikan API Key" else "Tampilkan API Key",
                                tint = AnimoraLavender
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_api_key_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraSuccess,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                if (!geminiHealthMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = geminiHealthMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (geminiHealthMessage.startsWith("✓")) AnimoraSuccess else AnimoraError
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onTestGeminiApiKey(apiKeyInput) },
                        enabled = !isTestingGemini && apiKeyInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("test_gemini_key_button"),
                        border = BorderStroke(1.dp, AnimoraSuccess)
                    ) {
                        if (isTestingGemini) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = AnimoraSuccess, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, null, Modifier.size(16.dp), tint = AnimoraSuccess)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Tes Koneksi", color = AnimoraSuccess, maxLines = 1)
                    }
                    Button(
                        onClick = { onSaveGeminiApiKey(apiKeyInput) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_gemini_key_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AnimoraSuccess, contentColor = Color(0xFF03231A))
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan Key")
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Engine Gambar Gratis Default",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FreeImageEnginePreference.entries.forEach { engine ->
                        val selected = preferences.preferredFreeImageEngine == engine
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFreeImageEngine(engine) },
                            label = {
                                Text(
                                    text = if (engine == FreeImageEnginePreference.GEMINI_FREE) "Gemini Free" else "Pollinations",
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pref_img_engine_${engine.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AnimoraSuccessContainer,
                                selectedLabelColor = AnimoraSuccess
                            )
                        )
                    }
                }
            }
        }

        // Production Mode Selector (Free-First vs Manual Paid Opt-In)
        item {
            val paidEnabled = preferences.paidIntegrationsEnabled
            StudioCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, null, tint = if (paidEnabled) AnimoraGold else AnimoraSuccess, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Mode Produksi",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    StatusPill(
                        label = if (paidEnabled) "BERBAYAR AKTIF" else "FREE-FIRST",
                        color = if (paidEnabled) AnimoraGold else AnimoraSuccess,
                        containerColor = if (paidEnabled) AnimoraGoldContainer else AnimoraSuccessContainer
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (paidEnabled) {
                        "Integrasi Nano Banana & Veo diaktifkan secara manual. Fitur berbayar tidak pernah berjalan otomatis dan tetap meminta peringatan biaya sebelum diproses."
                    } else {
                        "Default aktif: hanya cerita, naskah, dialog, narasi & storyboard Gemini (free tier) yang dijalankan. Nano Banana dan Veo dijeda untuk menghindari biaya."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AnimoraTextMuted
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Integrasi Berbayar (Nano Banana & Veo)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Aktifkan secara manual hanya jika Anda siap menggunakan fitur berbayar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (paidEnabled) AnimoraGold else AnimoraTextMuted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = paidEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                showEnablePaidWarning = true
                            } else {
                                onTogglePaidIntegrations(false)
                            }
                        },
                        modifier = Modifier.testTag("toggle_paid_integrations_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AnimoraGold
                        )
                    )
                }
            }
        }

        // API Connection Status Card
        item {
            val paidEnabled = preferences.paidIntegrationsEnabled
            StudioCard {
                Text(
                    text = "Status Koneksi API Resmi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(12.dp))
                ApiStatusRow(
                    service = "Gemini Story Engine",
                    detail = if (preferences.geminiApiKey.isNotBlank()) "gemini-2.5-flash (BYO Key) • Fallback Lite" else "Built-in Free Story Engine",
                    connected = true,
                    badge = "GRATIS"
                )
                Spacer(Modifier.height(10.dp))
                ApiStatusRow(
                    service = "Free Image Studio",
                    detail = if (paidEnabled) {
                        "Gemini Free / Pollinations GRATIS • Pro Aktif"
                    } else {
                        "Gemini Free / Pollinations / Impor GRATIS"
                    },
                    connected = true,
                    badge = if (paidEnabled) "HYBRID" else "RP 0"
                )
                Spacer(Modifier.height(10.dp))
                ApiStatusRow(
                    service = "Local Video Renderer",
                    detail = "MediaCodec H.264 + Ken Burns + TTS Indonesia",
                    connected = true,
                    badge = "OFFLINE"
                )
                Spacer(Modifier.height(10.dp))
                ApiStatusRow(
                    service = "Cloud Firestore Library",
                    detail = "Terisolasi per akun Google",
                    connected = true,
                    badge = "TERHUBUNG"
                )
                Spacer(Modifier.height(10.dp))
                ApiStatusRow(
                    service = "Veo API Pro Proxy",
                    detail = when {
                        !paidEnabled -> "Terkunci • Mode Spec JSON saja"
                        isVeoConfigured -> preferences.veoProxyUrl
                        else -> "Belum dikonfigurasi (Mode Spec JSON)"
                    },
                    connected = paidEnabled && isVeoConfigured,
                    badge = when {
                        !paidEnabled -> "LOCKED"
                        isVeoConfigured -> "HTTPS"
                        else -> "SPEC"
                    }
                )
            }
        }

        // Veo Backend Proxy Configuration
        item {
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudDone, null, tint = AnimoraCyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Endpoint Backend Veo (HTTPS)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Untuk keamanan penuh, simpan API key Veo hanya di server/Cloud Function Anda. Aplikasi ini memanggil POST /veo/generate, GET /veo/status, dan GET /health.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AnimoraTextMuted
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL Backend HTTPS") },
                    placeholder = { Text("https://your-veo-proxy.example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("veo_proxy_url_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraCyan,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                if (!veoHealthMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = veoHealthMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (veoHealthMessage.startsWith("✓")) AnimoraSuccess else AnimoraError
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onTestVeoUrl(urlInput) },
                        enabled = !isTestingVeo && urlInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("test_veo_connection_button"),
                        border = BorderStroke(1.dp, AnimoraCyan)
                    ) {
                        if (isTestingVeo) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = AnimoraCyan, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, null, Modifier.size(16.dp), tint = AnimoraCyan)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Uji", color = AnimoraCyan)
                    }
                    Button(
                        onClick = { onSaveVeoUrl(urlInput) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_veo_url_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AnimoraViolet, contentColor = Color.White)
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan")
                    }
                }
            }
        }

        // Usage & Cost Estimation
        item {
            StudioCard {
                Text(
                    text = "Estimasi Penggunaan & Biaya",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    UsageStat("Cerita Gemini", preferences.totalStoryRuns.toString())
                    UsageStat("Gambar Nano", preferences.totalImageRuns.toString())
                    UsageStat("Job Veo", preferences.totalVideoJobs.toString())
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Total Estimasi: ${CostEstimator.formatUsd(preferences.estimatedSpendUsd)} (${CostEstimator.formatIdrApprox(preferences.estimatedSpendUsd)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = AnimoraGold
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wajib Konfirmasi Biaya",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Minta persetujuan sebelum setiap generasi berbayar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AnimoraTextMuted
                        )
                    }
                    Switch(
                        checked = preferences.requirePaidConfirmation,
                        onCheckedChange = onTogglePaidConfirm,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AnimoraViolet
                        )
                    )
                }
            }
        }

        // Local Storage Management Card
        item {
            val fmtMb: (Long) -> String = { bytes ->
                String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            }
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Storage, null, tint = AnimoraLavender, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Manajemen Penyimpanan Lokal",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    UsageStat("Gambar", fmtMb(storageStats.imagesBytes))
                    UsageStat("Video MP4", fmtMb(storageStats.videosBytes))
                    UsageStat("Cache", fmtMb(storageStats.cacheBytes))
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("clear_cache_button"),
                    border = BorderStroke(1.dp, AnimoraViolet)
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp), tint = AnimoraLavender)
                    Spacer(Modifier.width(8.dp))
                    Text("Bersihkan Cache Sementara", color = AnimoraLavender)
                }
            }
        }

        // Security Note Card
        item {
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, null, tint = AnimoraSuccess, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Keamanan Secret & Keystore",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tidak ada API key yang di-hardcode di dalam APK. API Key pribadi Anda dari Google AI Studio dienkripsi dengan Android Keystore AES-256-GCM di perangkat, dan proyek Firestore diisolasi ketat per akun Google.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AnimoraTextMuted
                )
            }
        }

        // Account Card
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = AnimoraLavender,
                        modifier = Modifier.size(40.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName.ifBlank { "Pengguna Google" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = userEmail.ifBlank { "Tersambung via Google Sign-In" },
                            style = MaterialTheme.typography.bodySmall,
                            color = AnimoraTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sign_out_button"),
                    border = BorderStroke(1.dp, AnimoraError.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp), tint = AnimoraError)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_sign_out), color = AnimoraError)
                }
            }
        }
    }

    if (showEnablePaidWarning) {
        AlertDialog(
            onDismissRequest = { showEnablePaidWarning = false },
            containerColor = AnimoraSurface,
            icon = {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AnimoraGold)
            },
            title = { Text("Peringatan Biaya: Aktifkan Mode Berbayar?") },
            text = {
                Text(
                    text = "Nano Banana (pembuatan gambar) dan Veo (render video) bukan fitur gratis dan berpotensi menimbulkan biaya pada akun cloud/backend Anda. Aplikasi tidak akan pernah menjalankannya secara otomatis — Anda tetap akan melihat peringatan biaya sebelum setiap generasi.\n\nLanjutkan mengaktifkan akses manual ke fitur ini?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEnablePaidWarning = false
                        onTogglePaidIntegrations(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AnimoraGold,
                        contentColor = Color(0xFF1A1000)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_enable_paid_mode_button")
                ) {
                    Text("Aktifkan Manual")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEnablePaidWarning = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tetap Free-First", color = AnimoraLavender)
                }
            }
        )
    }
}

@Composable
private fun ApiStatusRow(
    service: String,
    detail: String,
    connected: Boolean,
    badge: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = service,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = AnimoraTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(
            label = badge,
            color = if (connected) AnimoraSuccess else AnimoraGold,
            containerColor = if (connected) AnimoraSuccessContainer else AnimoraGoldContainer
        )
    }
}

@Composable
private fun UsageStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = AnimoraLavender
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = AnimoraTextMuted
        )
    }
}
