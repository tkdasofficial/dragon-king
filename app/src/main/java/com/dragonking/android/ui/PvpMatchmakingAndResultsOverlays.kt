package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.backend.PlayerTeamState
import com.dragonking.android.backend.PvpConfirmationState
import com.dragonking.android.backend.PvpMatchHistoryEntry
import com.dragonking.android.backend.PvpMatchOutcome
import com.dragonking.android.backend.PvpMatchSnapshot
import com.dragonking.android.backend.PvpMatchStatus
import com.dragonking.android.backend.PvpMatchmakingStateSnapshot
import com.dragonking.android.backend.PvpParticipantSnapshot
import com.dragonking.android.backend.VoiceConnectionStatus
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

@Composable
fun PvpMatchmakingHubContent(
    selectedTeamMode: TeamMode,
    teamState: PlayerTeamState,
    pvpState: PvpMatchmakingStateSnapshot,
    pvpBusy: Boolean,
    pvpFeedback: String?,
    measuredLatencyMs: Long?,
    accountLevel: Int,
    accountXpProgress: Float,
    voiceMicEnabled: Boolean,
    voiceConnectionStatus: VoiceConnectionStatus,
    onSelectMode: (TeamMode) -> Unit,
    onEnterQueue: () -> Unit,
    onCancelQueue: () -> Unit,
    onToggleVoiceMic: () -> Unit,
    onOpenHistory: () -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMatch = pvpState.activeMatch
    val queueTicket = pvpState.queueTicket
    val isQueued = pvpState.isQueued
    val partySize = teamState.members.size.coerceAtLeast(1)

    Column(
        modifier = modifier
            .widthIn(min = 320.dp, max = 520.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiCrimsonLight,
                borderWidth = 1.3.dp
            )
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("pvp_matchmaking_hub"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Account Level badge (strictly distinct from Campaign & hidden MMR)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(UiCrimsonLight.copy(alpha = 0.16f))
                        .border(1.dp, UiCrimsonLight.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.MODE_PVP,
                        tint = UiCrimsonLight,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = stringResource(R.string.random_play_subtitle),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = DragonGold
                    )
                    Text(
                        text = stringResource(R.string.pvp_hub_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 9.5.sp
                        ),
                        color = UiTextSecondary
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.testTag("pvp_account_level_badge")
            ) {
                Text(
                    text = "ACCT LV.${accountLevel.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = McXpGreen
                )
                MinecraftXpBar(
                    progress = accountXpProgress,
                    modifier = Modifier
                        .width(68.dp)
                        .height(4.dp)
                )
            }
        }

        // Mode Switcher: 1v1 SOLO | 2v2 DUO | 4v4 SQUAD
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                TeamMode.SOLO to stringResource(R.string.pvp_mode_1v1),
                TeamMode.DUO to stringResource(R.string.pvp_mode_2v2),
                TeamMode.SQUAD to stringResource(R.string.pvp_mode_4v4)
            ).forEach { (mode, label) ->
                val selected = selectedTeamMode == mode
                val enabled = !isQueued && activeMatch?.status != PvpMatchStatus.CONFIRMING
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = if (selected) Color(0xD9381014) else UiGlassInset,
                            bottomColor = if (selected) Color(0xEB22080B) else Color(0xCF0A0F1A),
                            borderColor = if (selected) UiCrimsonLight else UiBorderSubtle,
                            borderWidth = if (selected) 1.3.dp else 0.9.dp
                        )
                        .clickable(enabled = enabled) { onSelectMode(mode) }
                        .testTag("pvp_mode_tab_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = if (selected) DragonGold else UiTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Party & Network Latency Telemetry Card (real latency only, never fabricated; no MMR exposed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassCard,
                    bottomColor = Color(0xBF0B0F18),
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.8.dp
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PARTY: $partySize / ${selectedTeamMode.maxCapacity}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = UiTextPrimary
            )
            Text(
                text = if (measuredLatencyMs != null) "PING: ${measuredLatencyMs} ms" else "PING: —",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp
                ),
                color = if (measuredLatencyMs != null) McXpGreen else UiTextSecondary
            )
            if (selectedTeamMode != TeamMode.SOLO) {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(onClick = onToggleVoiceMic)
                        .padding(horizontal = 8.dp)
                        .testTag("pvp_lobby_voice_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    val micTxt = if (voiceMicEnabled) stringResource(R.string.voice_mic_on) else stringResource(R.string.voice_mic_off)
                    Text(
                        text = "$micTxt (${voiceConnectionStatus.name.take(4)})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp
                        ),
                        color = if (voiceMicEnabled) McXpGreen else DragonAmber
                    )
                }
            }
        }

        // Queue Status OR Active Match Banner
        if (isQueued && queueTicket != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xDE27150A),
                        bottomColor = Color(0xEB150B06),
                        borderColor = DragonAmber,
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("pvp_queue_status_card"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${stringResource(R.string.pvp_queue_searching)} (${queueTicket.elapsedQueueSeconds}s)",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = DragonGold
                )
                Text(
                    text = stringResource(R.string.pvp_queue_expanding_hint),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 9.5.sp
                    ),
                    color = UiTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else if (activeMatch != null && activeMatch.status == PvpMatchStatus.ACTIVE) {
            PvpActiveMatchRosterCard(match = activeMatch)
        }

        if (!pvpFeedback.isNullOrBlank()) {
            Text(
                text = pvpFeedback,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 10.5.sp
                ),
                color = DragonAmber,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClearFeedback)
                    .testTag("pvp_feedback_banner")
            )
        }

        // Primary Actions: Queue / Cancel + Match History
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isQueued) {
                DragonTacticalButton(
                    label = stringResource(R.string.pvp_cancel_queue),
                    borderColor = DragonCrimson,
                    textColor = Color(0xFFFF8A80),
                    onClick = { if (!pvpBusy) onCancelQueue() },
                    tag = "pvp_cancel_queue_button",
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                )
            } else {
                DragonTacticalButton(
                    label = stringResource(R.string.pvp_enter_queue),
                    borderColor = UiCrimsonLight,
                    textColor = DragonGold,
                    onClick = { if (!pvpBusy) onEnterQueue() },
                    tag = "pvp_enter_queue_button",
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                )
            }

            DragonTacticalButton(
                label = stringResource(R.string.pvp_open_history),
                borderColor = UiBorderGoldSoft,
                textColor = UiTextPrimary,
                onClick = onOpenHistory,
                tag = "pvp_open_history_button",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
        }
    }
}

@Composable
private fun PvpActiveMatchRosterCard(match: PvpMatchSnapshot) {
    val side1 = match.participants.filter { it.teamSide == 1 }
    val side2 = match.participants.filter { it.teamSide == 2 }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xDE101C14),
                bottomColor = Color(0xEB0A120D),
                borderColor = McXpGreen,
                borderWidth = 1.dp
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("pvp_active_match_card"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MATCH ${match.matchId.take(8)} • ${match.teamMode.label} ${match.status.name}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = McXpGreen
            )
            Text(
                text = stringResource(R.string.pvp_no_late_join_badge),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 8.5.sp
                ),
                color = DragonAmber
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TeamSideRosterColumn(title = "CRIMSON SIDE", players = side1, modifier = Modifier.weight(1f))
            TeamSideRosterColumn(title = "OBSIDIAN SIDE", players = side2, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TeamSideRosterColumn(
    title: String,
    players: List<PvpParticipantSnapshot>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color(0x6606080E))
            .border(0.7.dp, UiBorderSubtle)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.5.sp
            ),
            color = DragonGold
        )
        players.forEach { p ->
            val fillLabel = if (p.isPartyFill) stringResource(R.string.pvp_party_fill_tag) else stringResource(R.string.pvp_party_premade_tag)
            Text(
                text = "P${p.playerSlot} ${p.username} ($fillLabel)",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 9.sp
                ),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PvpMatchConfirmationOverlay(
    match: PvpMatchSnapshot,
    currentUserId: String,
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    BackHandler {
        if (!busy) onDecline(match.matchId)
    }
    val myPart = match.participants.firstOrNull { it.userId == currentUserId }
    val alreadyConfirmed = myPart?.confirmationState == PvpConfirmationState.CONFIRMED

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBA05060A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("pvp_match_found_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 310.dp, max = 460.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiCrimsonLight,
                    borderWidth = 1.5.dp
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${stringResource(R.string.pvp_match_found_title)} • ${match.teamMode.label}",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 1.0.sp
                ),
                color = DragonGold
            )

            Text(
                text = "CONFIRM WINDOW: ${match.confirmRemainingSeconds}s",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                ),
                color = if (match.confirmRemainingSeconds <= 5) UiCrimsonLight else McXpGreen,
                modifier = Modifier.testTag("pvp_confirm_countdown_text")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (side in 1..2) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(UiGlassInset)
                            .border(0.8.dp, UiBorderSubtle)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (side == 1) "TEAM 1" else "TEAM 2",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp
                            ),
                            color = DragonGold
                        )
                        match.participants.filter { it.teamSide == side }.forEach { p ->
                            val ready = p.confirmationState == PvpConfirmationState.CONFIRMED
                            Text(
                                text = "P${p.playerSlot} ${p.username} • ${if (ready) "READY" else "WAIT"}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = if (ready) McXpGreen else UiTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (alreadyConfirmed) {
                Text(
                    text = stringResource(R.string.pvp_match_confirmed_waiting),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = McXpGreen,
                    textAlign = TextAlign.Center
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DragonTacticalButton(
                    label = stringResource(R.string.pvp_decline_match),
                    borderColor = DragonCrimson,
                    textColor = Color(0xFFFF8A80),
                    onClick = { if (!busy) onDecline(match.matchId) },
                    tag = "pvp_decline_match_button",
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                )
                DragonTacticalButton(
                    label = stringResource(R.string.pvp_confirm_match),
                    borderColor = if (alreadyConfirmed) UiBorderSubtle else McXpGreen,
                    textColor = if (alreadyConfirmed) UiTextSecondary else McXpGreen,
                    onClick = { if (!busy && !alreadyConfirmed) onConfirm(match.matchId) },
                    tag = "pvp_confirm_match_button",
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                )
            }
        }
    }
}

@Composable
fun PvpResultsOverlay(
    match: PvpMatchSnapshot,
    currentUserId: String,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val result = match.result
    val myPart = match.participants.firstOrNull { it.userId == currentUserId }
    val headline = when {
        result == null -> stringResource(R.string.pvp_results_title)
        result.outcome == PvpMatchOutcome.CANCELLED -> "MATCH CANCELLED"
        result.outcome == PvpMatchOutcome.VOID -> "MATCH VOID"
        result.winnerSide == null -> "DRAW"
        myPart?.teamSide == result.winnerSide -> "VICTORY"
        else -> "DEFEAT"
    }
    val headlineColor = when (headline) {
        "VICTORY" -> McXpGreen
        "DEFEAT" -> UiCrimsonLight
        else -> DragonGold
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBA05060A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("pvp_results_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 500.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGold,
                    borderWidth = 1.4.dp
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = headline,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    letterSpacing = 1.4.sp
                ),
                color = headlineColor
            )
            Text(
                text = "${match.teamMode.label} • ${result?.winConditionType ?: "CONFIGURABLE_PENDING"} • ${result?.durationSeconds ?: 0}s",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 10.sp
                ),
                color = UiTextSecondary
            )

            if (myPart != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassCard,
                            bottomColor = Color(0xBF0B0F18),
                            borderColor = UiBorderGoldSoft,
                            borderWidth = 0.9.dp
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "SCORE: ${myPart.contributionScore}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HudBodyFontFamily, fontWeight = FontWeight.Bold),
                        color = UiTextPrimary
                    )
                    Text(
                        text = "+${myPart.xpAwarded} XP",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HudBodyFontFamily, fontWeight = FontWeight.Bold),
                        color = McXpGreen
                    )
                    Text(
                        text = "+${myPart.coinsAwarded} COINS",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HudBodyFontFamily, fontWeight = FontWeight.Bold),
                        color = DragonGold
                    )
                }
                if (myPart.isAfkIneligible) {
                    Text(
                        text = "Inactivity detected during this match — rewards withheld.",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HudBodyFontFamily, fontSize = 9.5.sp),
                        color = DragonAmber
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(match.participants, key = { it.userId }) { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(UiGlassInset)
                            .border(0.7.dp, UiBorderSubtle)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "T${p.teamSide} • P${p.playerSlot} ${p.username}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HudBodyFontFamily, fontSize = 10.sp),
                            color = UiTextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "SCORE ${p.contributionScore} • +${p.xpAwarded} XP",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HudBodyFontFamily, fontSize = 9.5.sp),
                            color = DragonGold
                        )
                    }
                }
            }

            DragonTacticalButton(
                label = stringResource(R.string.action_close),
                onClick = onClose,
                tag = "pvp_results_close_button",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }
    }
}

@Composable
fun PvpMatchHistoryDialog(
    entries: List<PvpMatchHistoryEntry>,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBA05060A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            )
            .testTag("pvp_history_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 500.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGold,
                    borderWidth = 1.3.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.pvp_history_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.9.sp
                    ),
                    color = DragonGold
                )
                DragonCloseIconButton(
                    onClick = onClose,
                    visualSize = 34.dp,
                    iconSize = 13.dp,
                    contentDesc = stringResource(R.string.action_close),
                    tag = "pvp_history_close_button"
                )
            }

            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.pvp_history_empty),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = HudBodyFontFamily, fontSize = 11.sp),
                    color = UiTextSecondary,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(entries, key = { it.matchId }) { item ->
                        val resColor = when (item.personalResult) {
                            "VICTORY" -> McXpGreen
                            "DEFEAT" -> UiCrimsonLight
                            else -> DragonAmber
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(UiGlassInset)
                                .border(0.8.dp, UiBorderSubtle)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${item.personalResult} • ${item.teamMode.label} (${item.durationSeconds}s)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    ),
                                    color = resColor
                                )
                                Text(
                                    text = "SCORE ${item.contributionScore} • ${item.winConditionType}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontSize = 9.sp
                                    ),
                                    color = UiTextSecondary
                                )
                            }
                            Text(
                                text = "+${item.xpAwarded} XP / +${item.coinsAwarded}C",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = DragonGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AfkWarningHudBanner(
    remainingSeconds: Int,
    modifier: Modifier = Modifier
) {
    val msg = stringResource(R.string.pvp_afk_warning_format, remainingSeconds.coerceAtLeast(0))
    Row(
        modifier = modifier
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xEB3B1010),
                bottomColor = Color(0xEB220707),
                borderColor = UiCrimsonLight,
                borderWidth = 1.2.dp
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { contentDescription = msg }
            .testTag("afk_warning_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(UiCrimsonLight)
        )
        Text(
            text = "${stringResource(R.string.pvp_afk_warning_title)}: $msg",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            ),
            color = DragonGold
        )
    }
}
