package com.dragonking.android.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.dragonking.android.R
import com.dragonking.android.backend.VoiceAudioRoute
import com.dragonking.android.backend.VoiceConnectionStatus
import com.dragonking.android.backend.VoiceParticipantSnapshot
import com.dragonking.android.backend.VoiceRoomSnapshot
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

@Composable
internal fun rememberVoiceMicPermissionRequester(
    onToggleMicWithPermission: (Boolean) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleMicWithPermission(granted)
    }
    return {
        val granted = runCatching {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (granted) {
            onToggleMicWithPermission(true)
        } else {
            runCatching { launcher.launch(Manifest.permission.RECORD_AUDIO) }
                .onFailure { onToggleMicWithPermission(false) }
        }
    }
}

@Composable
internal fun LobbyVoiceMicButton(
    micEnabled: Boolean,
    connectionStatus: VoiceConnectionStatus,
    isSpeaking: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val desc = stringResource(R.string.voice_lobby_mic_toggle_desc)
    val borderCol = when {
        micEnabled && isSpeaking -> McXpGreen
        micEnabled -> UiEmeraldLight.copy(alpha = 0.78f)
        else -> DragonCrimson.copy(alpha = 0.72f)
    }
    val statusDotColor = when (connectionStatus) {
        VoiceConnectionStatus.CONNECTED -> McXpGreen
        VoiceConnectionStatus.CONNECTING -> DragonAmber
        VoiceConnectionStatus.MUTED -> DragonCrimson
        VoiceConnectionStatus.DISCONNECTED -> UiTextMuted
    }

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (micEnabled) Color(0xD8152920) else Color(0xD825151B),
                bottomColor = Color(0xE00C101A),
                borderColor = borderCol,
                borderWidth = 1.dp
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("lobby_voice_mic_button")
            .semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        PixelHudIcon(
            kind = if (micEnabled) PixelHudIconKind.MIC_ON else PixelHudIconKind.MIC_OFF,
            tint = if (micEnabled) McXpGreen else UiTextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(if (micEnabled) R.string.voice_mic_on else R.string.voice_mic_off),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp
            ),
            color = if (micEnabled) McXpGreen else UiCrimsonLight,
            modifier = Modifier.testTag("lobby_voice_mic_status_text")
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(statusDotColor)
        )
    }
}

@Composable
internal fun GameplayVoiceHudButtons(
    micEnabled: Boolean,
    connectionStatus: VoiceConnectionStatus,
    isSpeaking: Boolean,
    anyTeammateSpeaking: Boolean,
    teamAudioPanelOpen: Boolean,
    onToggleOwnMic: () -> Unit,
    onToggleTeamAudioPanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val micDesc = stringResource(R.string.voice_hud_mic_toggle_desc)
    val teamAudioDesc = stringResource(R.string.voice_team_audio_desc)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Feature 36: Dedicated own-mic HUD toggle button (separate from Pause and Team Audio)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleOwnMic)
                .testTag("gameplay_voice_mic_button")
                .semantics { contentDescription = micDesc },
            contentAlignment = Alignment.Center
        ) {
            val borderCol = when {
                micEnabled && isSpeaking -> McXpGreen
                micEnabled -> UiEmeraldLight
                connectionStatus == VoiceConnectionStatus.CONNECTING -> DragonAmber
                else -> DragonCrimson.copy(alpha = 0.8f)
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            if (micEnabled) {
                                listOf(Color(0xDD1F3B2B), Color(0xDD11241A), Color(0xE80A140F))
                            } else {
                                listOf(Color(0xDD381D26), Color(0xDD211017), Color(0xE810080C))
                            }
                        )
                    )
                    .border(if (isSpeaking && micEnabled) 1.8.dp else 1.2.dp, borderCol, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                PixelHudIcon(
                    kind = if (micEnabled) PixelHudIconKind.MIC_ON else PixelHudIconKind.MIC_OFF,
                    tint = if (micEnabled) McXpGreen else UiTextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Feature 37: Dedicated Team Audio control button (separate from own mic toggle)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleTeamAudioPanel)
                .testTag("gameplay_team_audio_button")
                .semantics { contentDescription = teamAudioDesc },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xD92D384F), Color(0xD9181F2E), Color(0xE00D111A))
                        )
                    )
                    .border(
                        width = if (teamAudioPanelOpen || anyTeammateSpeaking) 1.6.dp else 1.2.dp,
                        color = when {
                            anyTeammateSpeaking -> McXpGreen
                            teamAudioPanelOpen -> DragonGold
                            else -> UiBorderSubtle
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.TEAM_AUDIO,
                    tint = if (anyTeammateSpeaking) McXpGreen else DragonGold,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun TeamAudioControlPanel(
    currentUserId: String,
    voiceRoom: VoiceRoomSnapshot?,
    localMicEnabled: Boolean,
    connectionStatus: VoiceConnectionStatus,
    audioRoute: VoiceAudioRoute,
    activeSpeakingUserIds: Set<String>,
    feedbackMessage: String?,
    onToggleOwnMic: () -> Unit,
    onTogglePeerMute: (String) -> Unit,
    onSelectAudioRoute: (VoiceAudioRoute) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sortedParticipants = (voiceRoom?.participants ?: emptyList()).sortedBy { it.playerNumber }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xA605070B))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
        )

        Column(
            modifier = Modifier
                .widthIn(min = 310.dp, max = 420.dp)
                .verticalScroll(rememberScrollState())
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xF5192335),
                    bottomColor = Color(0xF50E131E),
                    borderColor = UiBorderGold,
                    borderWidth = 1.2.dp
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("team_audio_panel"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.voice_team_audio_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            letterSpacing = 1.2.sp
                        ),
                        color = DragonGold
                    )
                    Text(
                        text = "STATUS: ${connectionStatus.label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 9.5.sp
                        ),
                        color = when (connectionStatus) {
                            VoiceConnectionStatus.CONNECTED -> McXpGreen
                            VoiceConnectionStatus.CONNECTING -> DragonAmber
                            VoiceConnectionStatus.MUTED -> UiCrimsonLight
                            VoiceConnectionStatus.DISCONNECTED -> UiTextMuted
                        },
                        modifier = Modifier.testTag("team_audio_status_text")
                    )
                }

                DragonTacticalButton(
                    label = stringResource(if (localMicEnabled) R.string.voice_mic_on else R.string.voice_mic_off),
                    icon = if (localMicEnabled) PixelHudIconKind.MIC_ON else PixelHudIconKind.MIC_OFF,
                    iconTint = if (localMicEnabled) McXpGreen else UiCrimsonLight,
                    borderColor = if (localMicEnabled) UiEmeraldLight else DragonCrimson.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    tag = "team_audio_own_mic_button",
                    onClick = onToggleOwnMic
                )
            }

            // Feature 39: Audio Output Route selector (Speaker / Earpiece / Bluetooth)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (route in VoiceAudioRoute.entries) {
                    val selected = route == audioRoute
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .background(if (selected) Color(0x36FFD54F) else UiGlassInset, RectangleShape)
                            .border(1.dp, if (selected) DragonGold else UiBorderSubtle, RectangleShape)
                            .clickable { onSelectAudioRoute(route) }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("voice_route_${route.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = route.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp
                            ),
                            color = if (selected) DragonGold else UiTextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.voice_pairwise_mute_note),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 9.5.sp
                ),
                color = UiTextSecondary
            )

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 10.sp
                    ),
                    color = DragonAmber,
                    modifier = Modifier.testTag("team_audio_feedback_text")
                )
            }

            val peersToDisplay = sortedParticipants
            if (peersToDisplay.isEmpty()) {
                Text(
                    text = stringResource(R.string.voice_no_teammates_notice),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 11.sp
                    ),
                    color = UiTextMuted,
                    modifier = Modifier.testTag("team_audio_empty_text")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (participant in peersToDisplay) {
                        TeamVoiceParticipantRow(
                            participant = participant,
                            isSelf = participant.userId == currentUserId,
                            isSpeaking = participant.userId in activeSpeakingUserIds && !participant.pairwiseMuted,
                            onToggleMute = { onTogglePeerMute(participant.userId) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            DragonTacticalButton(
                label = stringResource(R.string.action_close),
                icon = PixelHudIconKind.CLOSE_X,
                fontSize = 11.sp,
                tag = "team_audio_close_button",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TeamVoiceParticipantRow(
    participant: VoiceParticipantSnapshot,
    isSelf: Boolean,
    isSpeaking: Boolean,
    onToggleMute: () -> Unit
) {
    val effectiveConnLabel = when {
        participant.pairwiseMuted -> "Muted"
        else -> participant.connectionState.label
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassInset,
                bottomColor = Color(0xCC0A0F19),
                borderColor = if (isSpeaking) McXpGreen else UiBorderSubtle,
                borderWidth = 1.dp
            )
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("voice_peer_row_${participant.playerTag.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0x33FFD54F), RectangleShape)
                    .border(0.8.dp, UiBorderGold, RectangleShape)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = participant.playerTag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = DragonGold,
                    modifier = Modifier.testTag("voice_peer_number_${participant.playerTag.lowercase()}")
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSelf) "${participant.username} (YOU)" else participant.username,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    ),
                    color = UiTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("voice_peer_name_${participant.playerTag.lowercase()}")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = effectiveConnLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 9.5.sp
                        ),
                        color = when {
                            participant.pairwiseMuted -> UiCrimsonLight
                            participant.connectionState == VoiceConnectionStatus.CONNECTED -> McXpGreen
                            participant.connectionState == VoiceConnectionStatus.CONNECTING -> DragonAmber
                            else -> UiTextMuted
                        },
                        modifier = Modifier.testTag("voice_peer_status_${participant.playerTag.lowercase()}")
                    )
                    if (isSpeaking) {
                        Text(
                            text = "● SPEAKING",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            ),
                            color = McXpGreen,
                            modifier = Modifier.testTag("voice_peer_speaking_${participant.playerTag.lowercase()}")
                        )
                    }
                }
            }
        }

        if (!isSelf) {
            Spacer(modifier = Modifier.width(8.dp))
            DragonTacticalButton(
                label = stringResource(if (participant.pairwiseMuted) R.string.voice_unmute_peer else R.string.voice_mute_peer),
                icon = if (participant.pairwiseMuted) PixelHudIconKind.MIC_OFF else PixelHudIconKind.MIC_ON,
                iconTint = if (participant.pairwiseMuted) UiCrimsonLight else McXpGreen,
                borderColor = if (participant.pairwiseMuted) DragonCrimson else UiBorderSubtle,
                fontSize = 9.5.sp,
                tag = "voice_peer_mute_${participant.userId}",
                onClick = onToggleMute
            )
        }
    }
}
