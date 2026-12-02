package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.AmusicSettings
import com.example.data.remote.SpotifySyncHelper
import com.example.model.AccentPalette
import com.example.model.AppThemeMode
import com.example.model.AppUpdateConfig
import com.example.model.AudioQualityTier
import com.example.model.CatalogProvider
import com.example.model.PlayerStyle
import com.example.model.RepeatModeOption
import com.example.model.SleepTimerOption
import com.example.model.SpotifySyncProfile
import org.json.JSONObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AmusicSettings,
    activeSleepTimer: SleepTimerOption,
    sleepTimerRemainingSec: Int,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetAccentPalette: (AccentPalette) -> Unit,
    onSetPlayerStyle: (PlayerStyle) -> Unit,
    onSetCatalogProvider: (CatalogProvider) -> Unit,
    onSetAutoSkipOnError: (Boolean) -> Unit,
    onSetShowQualityBadge: (Boolean) -> Unit,
    onSetRepeatMode: (RepeatModeOption) -> Unit,
    onSetAutoCreateQueue: (Boolean) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onSetAudioQuality: (AudioQualityTier) -> Unit = {},
    onSetResumeLastSession: (Boolean) -> Unit = {},
    onSetSleepTimerFadeOut: (Boolean) -> Unit = {},
    onOpenHdSoundStudio: () -> Unit = {},
    adminUpdateConfig: AppUpdateConfig = AppUpdateConfig(),
    onOpenWebsite: () -> Unit = {},
    onSaveAdminUpdateConfig: (AppUpdateConfig) -> Unit = {},
    onPreviewUpdateCard: () -> Unit = {},
    onCheckRemoteUpdate: (String) -> Unit = {},
    spotifyProfile: SpotifySyncProfile = SpotifySyncProfile(),
    isSyncingSpotify: Boolean = false,
    onStartSpotifyOAuth: (String?) -> Unit = {},
    onSyncSpotifyUrl: (String) -> Unit = {},
    onRefreshSpotifySync: () -> Unit = {},
    onDisconnectSpotify: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showDevModal by remember { mutableStateOf(false) }
    var showAdminPasswordModal by remember { mutableStateOf(false) }
    var showAdminPanelModal by remember { mutableStateOf(false) }
    var showSpotifyConnectModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 160.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Settings & Theme",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // Featured Developer Card: Ayush Raj
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { showDevModal = true }
                    .testTag("developer_ayush_raj_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.arythm_logo),
                            contentDescription = "Arythm Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DEVELOPED BY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Ayush Raj",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Creator & Lead Android Architect · Arythm v1.0",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = "About developer Ayush Raj",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Official Arythm Website
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenWebsite)
                    .testTag("settings_website_card")
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = "Arythm Official Website",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Official Arythm Website",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "arythm-ar.vercel.app · Releases, updates & showcase",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open website in browser",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Connect Spotify · Music Taste Sync
        item {
            SpotifyConnectSettingsCard(
                profile = spotifyProfile,
                isSyncing = isSyncingSpotify,
                onOpenConnect = { showSpotifyConnectModal = true },
                onRefreshSync = onRefreshSpotifySync,
                onDisconnect = onDisconnectSpotify
            )
        }

        // Appearance & Material You
        item {
            SettingsGroupCard(
                title = "Appearance & Material You",
                icon = Icons.Filled.Palette
            ) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.title) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = "Material You Dynamic Color",
                        subtitle = "Adapt Arythm colors from your wallpaper",
                        checked = settings.dynamicColor,
                        onCheckedChange = onSetDynamicColor
                    )
                }

                if (!settings.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Accent Palette",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccentPalette.entries.forEach { palette ->
                            val selected = settings.accentPalette == palette
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(palette.hex))
                                    .border(
                                        width = if (selected) 3.dp else 0.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { onSetAccentPalette(palette) }
                                    .testTag("accent_swatch_${palette.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "${palette.title} selected",
                                        tint = Color.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Player Style (Echo Dual Player Layout)
        item {
            SettingsGroupCard(
                title = "Now Playing Layout",
                icon = Icons.Filled.GraphicEq
            ) {
                PlayerStyle.entries.forEach { style ->
                    val selected = settings.playerStyle == style
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSetPlayerStyle(style) }
                            .testTag("player_style_${style.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(style.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    style.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full HD Sound & Audio Quality
        item {
            SettingsGroupCard(
                title = "Full HD Sound & Audio Engine",
                icon = Icons.Filled.HighQuality
            ) {
                AudioQualityTier.entries.forEach { tier ->
                    val selected = settings.audioQuality == tier
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSetAudioQuality(tier) }
                            .testTag("settings_quality_${tier.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tier.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    tier.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected quality",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onOpenHdSoundStudio,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_hd_studio_btn")
                ) {
                    Icon(Icons.Filled.HighQuality, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open HD Sound Studio (EQ, Bass, 3D)")
                }
            }
        }

        // Music Streaming Provider & Playback
        item {
            SettingsGroupCard(
                title = "Streaming & Playback",
                icon = Icons.Filled.Tune
            ) {
                Text(
                    text = "Discovery & Search Catalog",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                CatalogProvider.entries.forEach { provider ->
                    val selected = settings.catalogProvider == provider
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSetCatalogProvider(provider) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(provider.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    provider.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Active provider",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Repeat & Auto-Next Playback",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val repeatOptions = listOf(
                        RepeatModeOption.OFF to "Off (Auto-Next)",
                        RepeatModeOption.ALL to "Repeat Queue",
                        RepeatModeOption.ONE to "Repeat 1 Song"
                    )
                    repeatOptions.forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.repeatMode == mode,
                            onClick = { onSetRepeatMode(mode) },
                            label = { Text(label) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("settings_repeat_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))

                SettingsSwitchRow(
                    title = "Resume where you left off",
                    subtitle = "Reopen Arythm on your exact last screen, song, queue & position",
                    checked = settings.resumeLastSession,
                    onCheckedChange = onSetResumeLastSession
                )
                SettingsSwitchRow(
                    title = "Auto-create song queue",
                    subtitle = "Automatically queue related Bollywood & trending songs and advance to next",
                    checked = settings.autoCreateQueue,
                    onCheckedChange = onSetAutoCreateQueue
                )
                SettingsSwitchRow(
                    title = "Auto-skip unavailable streams",
                    subtitle = "Automatically jump to the next track if a stream fails",
                    checked = settings.autoSkipOnError,
                    onCheckedChange = onSetAutoSkipOnError
                )
                SettingsSwitchRow(
                    title = "Show audio format badges",
                    subtitle = "Display FULL HD · 320K / OFFLINE / LOCAL tags in player",
                    checked = settings.showAudioQualityBadge,
                    onCheckedChange = onSetShowQualityBadge
                )
            }
        }

        // Quick Sleep Timer
        item {
            SettingsGroupCard(
                title = if (sleepTimerRemainingSec > 0) {
                    "Sleep Timer (${sleepTimerRemainingSec / 60}m ${sleepTimerRemainingSec % 60}s)"
                } else {
                    "Sleep Timer"
                },
                icon = Icons.Filled.Bedtime
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SleepTimerOption.entries.forEach { option ->
                        FilterChip(
                            selected = activeSleepTimer == option,
                            onClick = { onSetSleepTimer(option) },
                            label = { Text(option.label) },
                            shape = CircleShape
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "Gentle fade-out",
                    subtitle = "Smoothly lower audio over the final 10 seconds before sleep pause",
                    checked = settings.sleepTimerFadeOut,
                    onCheckedChange = onSetSleepTimerFadeOut
                )
            }
        }

        // Admin Panel Entry (Very bottom of Settings)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { showAdminPasswordModal = true }
                    .testTag("settings_admin_panel_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = "Admin Panel",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Admin Panel",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (adminUpdateConfig.isUpdateActive) {
                                "Update card active · v${adminUpdateConfig.versionName}"
                            } else {
                                "Publish app updates & release notices (Password required)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Password protected",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (showDevModal) {
        AlertDialog(
            onDismissRequest = { showDevModal = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = "Developer Ayush Raj",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Arythm — Developed by Ayush Raj") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Developer: Ayush Raj",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Arythm brings an ad-free listening experience with Media3 ExoPlayer background playback, real-time synced lyrics via LRCLIB, offline track caching, local audio playback, custom Material You themes, and Arythm Wrapped listening insights.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Official Website: https://arythm-ar.vercel.app",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDevModal = false
                        onOpenWebsite()
                    }
                ) {
                    Text("Visit Website")
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevModal = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showAdminPasswordModal) {
        AdminPasswordDialog(
            onDismiss = { showAdminPasswordModal = false },
            onAuthenticated = {
                showAdminPasswordModal = false
                showAdminPanelModal = true
            }
        )
    }

    if (showAdminPanelModal) {
        AdminPanelDialog(
            initialConfig = adminUpdateConfig,
            onDismiss = { showAdminPanelModal = false },
            onSave = { updated ->
                onSaveAdminUpdateConfig(updated)
                if (!updated.isUpdateActive) {
                    onCheckRemoteUpdate(updated.remoteManifestUrl)
                }
                showAdminPanelModal = false
            },
            onPreview = { updated ->
                onSaveAdminUpdateConfig(updated.copy(isUpdateActive = true))
                onPreviewUpdateCard()
                showAdminPanelModal = false
            }
        )
    }

    if (showSpotifyConnectModal) {
        SpotifyConnectDialog(
            currentProfile = spotifyProfile,
            isSyncing = isSyncingSpotify,
            onDismiss = { showSpotifyConnectModal = false },
            onStartOAuth = { customClientId ->
                showSpotifyConnectModal = false
                onStartSpotifyOAuth(customClientId)
            },
            onSyncPublicUrl = { url ->
                showSpotifyConnectModal = false
                onSyncSpotifyUrl(url)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotifyConnectSettingsCard(
    profile: SpotifySyncProfile,
    isSyncing: Boolean,
    onOpenConnect: () -> Unit,
    onRefreshSync: () -> Unit,
    onDisconnect: () -> Unit
) {
    val spotifyGreen = remember { Color(0xFF1DB954) }
    val cardBrush = remember(spotifyGreen) {
        Brush.horizontalGradient(
            listOf(
                spotifyGreen.copy(alpha = 0.22f),
                spotifyGreen.copy(alpha = 0.06f)
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenConnect)
            .testTag("settings_spotify_connect_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBrush)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = spotifyGreen.copy(alpha = 0.2f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                color = spotifyGreen,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (profile.isConnected) Icons.Filled.CheckCircle else Icons.Filled.LibraryMusic,
                                contentDescription = "Spotify Taste Sync",
                                tint = spotifyGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (profile.isConnected) "Spotify Synced" else "Connect Spotify",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (profile.isConnected) spotifyGreen else MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = if (profile.isConnected) "ACTIVE" else "TASTE SYNC",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (profile.isConnected) Color.Black else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (profile.isConnected) {
                            "${profile.displayName} · ${profile.topArtists.size} artists, ${profile.topTracks.size} tracks synced"
                        } else {
                            "Sync your Spotify account or public playlist so Arythm recommends songs & albums matching your taste."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (profile.isConnected && profile.topArtists.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profile.topArtists.take(5).forEach { artist ->
                        AssistChip(
                            onClick = onOpenConnect,
                            label = { Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenConnect,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = spotifyGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("spotify_connect_btn")
                ) {
                    Icon(
                        imageVector = if (profile.isConnected) Icons.Filled.Link else Icons.Filled.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (profile.isConnected) "Update Sync" else "Connect Spotify")
                }

                if (profile.isConnected) {
                    OutlinedButton(
                        onClick = onRefreshSync,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spotify_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = "Refresh Spotify taste sync",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onDisconnect,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spotify_disconnect_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Disconnect Spotify",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyConnectDialog(
    currentProfile: SpotifySyncProfile,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onStartOAuth: (String?) -> Unit,
    onSyncPublicUrl: (String) -> Unit
) {
    val configuredClientId = remember { SpotifySyncHelper.configuredBuildClientId() }
    var spotifyUrlInput by remember { mutableStateOf(currentProfile.sourceUrl) }
    var customClientIdInput by remember {
        mutableStateOf(currentProfile.customClientId.ifBlank { configuredClientId })
    }
    var showOAuthClientField by remember {
        mutableStateOf(configuredClientId.isBlank() && currentProfile.customClientId.isBlank())
    }
    val spotifyGreen = remember { Color(0xFF1DB954) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.LibraryMusic,
                contentDescription = "Connect Spotify",
                tint = spotifyGreen
            )
        },
        title = { Text("Sync Spotify Listening Taste") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Sync any public Spotify playlist, artist, or profile link immediately — or sign in via Spotify OAuth2 to auto-import your Top Artists & Recent Plays.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "1. INSTANT PLAYLIST / PROFILE LINK SYNC",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = spotifyUrlInput,
                    onValueChange = { spotifyUrlInput = it },
                    label = { Text("open.spotify.com/playlist/... or /artist/...") },
                    placeholder = { Text("https://open.spotify.com/playlist/...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spotify_link_input")
                )
                Button(
                    onClick = { onSyncPublicUrl(spotifyUrlInput) },
                    enabled = !isSyncing && spotifyUrlInput.trim().isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = spotifyGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("spotify_sync_link_submit_btn")
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync Spotify Link")
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Text(
                    text = "2. SIGN IN WITH SPOTIFY ACCOUNT (OAUTH PKCE)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                if (showOAuthClientField) {
                    OutlinedTextField(
                        value = customClientIdInput,
                        onValueChange = { customClientIdInput = it },
                        label = { Text("Spotify App Client ID") },
                        placeholder = { Text("Paste Client ID (Redirect: ${SpotifySyncHelper.REDIRECT_URI})") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spotify_client_id_input")
                    )
                    Text(
                        text = "Redirect URI: ${SpotifySyncHelper.REDIRECT_URI}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = {
                        val effectiveId = customClientIdInput.trim().ifBlank { configuredClientId }
                        if (effectiveId.isBlank()) {
                            showOAuthClientField = true
                        } else {
                            onStartOAuth(effectiveId)
                        }
                    },
                    enabled = !isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("spotify_oauth_btn")
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign in with Spotify")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Close")
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun AdminPasswordDialog(
    onDismiss: () -> Unit,
    onAuthenticated: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Admin Password",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Admin Verification") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the Arythm admin password to manage launch update cards and website releases.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        showError = false
                    },
                    label = { Text("Password") },
                    singleLine = true,
                    isError = showError,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_password_input")
                )
                if (showError) {
                    Text(
                        text = "Incorrect password. Please try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("admin_password_error")
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password == "arythmapp") {
                        onAuthenticated()
                    } else {
                        showError = true
                    }
                },
                modifier = Modifier.testTag("admin_password_submit_btn")
            ) {
                Text("Unlock")
            }
        }
    )
}

@Composable
private fun AdminPanelDialog(
    initialConfig: AppUpdateConfig,
    onDismiss: () -> Unit,
    onSave: (AppUpdateConfig) -> Unit,
    onPreview: (AppUpdateConfig) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var isUpdateActive by remember { mutableStateOf(initialConfig.isUpdateActive) }
    var userToggledSwitchExplicitly by remember { mutableStateOf(false) }
    var versionCodeText by remember { mutableStateOf(initialConfig.versionCode.toString()) }
    var versionName by remember { mutableStateOf(initialConfig.versionName) }
    var title by remember { mutableStateOf(initialConfig.title) }
    var message by remember { mutableStateOf(initialConfig.message) }
    var websiteUrl by remember { mutableStateOf(initialConfig.websiteUrl) }
    var remoteManifestUrl by remember { mutableStateOf(initialConfig.remoteManifestUrl) }
    var copiedJson by remember { mutableStateOf(false) }

    fun markEditedAutoEnable() {
        if (!userToggledSwitchExplicitly) {
            isUpdateActive = true
        }
    }

    fun buildDraftConfig(forceActive: Boolean? = null): AppUpdateConfig {
        val code = versionCodeText.trim().toIntOrNull()?.coerceAtLeast(1) ?: initialConfig.versionCode
        val rawWeb = websiteUrl.trim().ifBlank { "https://arythm-ar.vercel.app" }
        val normalizedWeb = if (rawWeb.startsWith("http://") || rawWeb.startsWith("https://")) rawWeb else "https://$rawWeb"
        return AppUpdateConfig(
            isUpdateActive = forceActive ?: isUpdateActive,
            versionCode = code,
            versionName = versionName.trim().ifBlank { "2.0" },
            title = title.trim().ifBlank { "New Arythm Update Available" },
            message = message.trim().ifBlank {
                "Tap Update below to visit the official Arythm website."
            },
            websiteUrl = normalizedWeb,
            remoteManifestUrl = remoteManifestUrl.trim().ifBlank { "https://arythm-ar.vercel.app/update.json" }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .testTag("admin_panel_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Arythm Admin Panel",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Publish an update card that pops up on app open",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Show Update Popup on Launch",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isUpdateActive) "Active — pops up when app opens" else "Hidden — toggle ON or tap Publish",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isUpdateActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isUpdateActive,
                            onCheckedChange = {
                                userToggledSwitchExplicitly = true
                                isUpdateActive = it
                            },
                            modifier = Modifier.testTag("admin_update_active_switch")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = { input ->
                            versionCodeText = input.filter { it.isDigit() }
                            markEditedAutoEnable()
                        },
                        label = { Text("Version Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = {
                            versionName = it
                            markEditedAutoEnable()
                        },
                        label = { Text("Version Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        markEditedAutoEnable()
                    },
                    label = { Text("Update Card Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_title_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it
                        markEditedAutoEnable()
                    },
                    label = { Text("Update Details / What's New") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_message_input")
                )

                OutlinedTextField(
                    value = websiteUrl,
                    onValueChange = { websiteUrl = it },
                    label = { Text("Update Redirect URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remoteManifestUrl,
                    onValueChange = { remoteManifestUrl = it },
                    label = { Text("Website Manifest JSON (for all users)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Live Cloud Broadcast Active: When published, every user who has downloaded Arythm will automatically see this update card popup when opening the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val draft = buildDraftConfig(forceActive = true)
                            val json = JSONObject().apply {
                                put("updateAvailable", true)
                                put("versionCode", draft.versionCode)
                                put("versionName", draft.versionName)
                                put("title", draft.title)
                                put("message", draft.message)
                                put("updateUrl", draft.websiteUrl)
                            }.toString(2)
                            clipboard.setText(AnnotatedString(json))
                            copiedJson = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_copy_json_btn")
                    ) {
                        Icon(
                            imageVector = if (copiedJson) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copiedJson) "Copied!" else "Copy JSON", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { onPreview(buildDraftConfig(forceActive = true)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_preview_update_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview Card", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(buildDraftConfig()) },
                        modifier = Modifier.testTag("admin_save_update_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isUpdateActive) "Broadcast to All Devices" else "Turn Off Broadcast")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
