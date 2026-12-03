package com.dragonking.android.ui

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.backend.MatchParticipantLifecycle
import com.dragonking.android.backend.MatchRoundResult
import com.dragonking.android.backend.PlayerReportReason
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
internal fun SpectatorHudAndDetailsLayer(
    observedPlayer: MatchParticipantLifecycle?,
    canSwitchTarget: Boolean,
    likedAlready: Boolean,
    reportedAlready: Boolean,
    likeBusy: Boolean,
    feedbackMessage: String?,
    onPrevTarget: () -> Unit,
    onNextTarget: () -> Unit,
    onLikeTarget: () -> Unit,
    onOpenReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Top-Center Spectator Banner + PREV/NEXT POV Switcher
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xEB182235),
                    bottomColor = Color(0xEB0E1522),
                    borderColor = Color(0xFF7AD7F0),
                    borderWidth = 1.dp
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("spectator_hud_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DragonTacticalButton(
                label = stringResource(R.string.spectator_prev),
                fontSize = 11.sp,
                borderColor = if (canSwitchTarget) Color(0xFF7AD7F0) else UiBorderSubtle,
                textColor = if (canSwitchTarget) UiTextPrimary else UiTextMuted,
                tag = "spectator_prev_button",
                onClick = { if (canSwitchTarget) onPrevTarget() },
                modifier = Modifier.widthIn(min = 66.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(min = 128.dp, max = 210.dp)
            ) {
                Text(
                    text = stringResource(R.string.spectator_mode_badge),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 1.1.sp
                    ),
                    color = Color(0xFF8BE9FD)
                )
                if (observedPlayer != null) {
                    Text(
                        text = "P${observedPlayer.playerNumber} ${observedPlayer.username}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = DragonGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("spectator_hud_target_name")
                    )
                    Text(
                        text = "♥ ${observedPlayer.heartsRemaining}/${observedPlayer.maxHearts}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.sp
                        ),
                        color = UiCrimsonLight,
                        modifier = Modifier.testTag("spectator_hud_target_hearts")
                    )
                } else {
                    Text(
                        text = stringResource(R.string.spectator_no_active_teammates),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.sp
                        ),
                        color = DragonAmber
                    )
                }
            }

            DragonTacticalButton(
                label = stringResource(R.string.spectator_next),
                fontSize = 11.sp,
                borderColor = if (canSwitchTarget) Color(0xFF7AD7F0) else UiBorderSubtle,
                textColor = if (canSwitchTarget) UiTextPrimary else UiTextMuted,
                tag = "spectator_next_button",
                onClick = { if (canSwitchTarget) onNextTarget() },
                modifier = Modifier.widthIn(min = 66.dp)
            )
        }

        // Bottom-Right Compact Observed Player Details, Like & Report Panel
        if (observedPlayer != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 6.dp, end = 4.dp)
                    .widthIn(min = 212.dp, max = 256.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xEC1A2131),
                        bottomColor = Color(0xF0101521),
                        borderColor = UiBorderGold,
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("spectator_player_details_panel"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = observedPlayer.username,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    color = DragonGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("spectator_observed_username")
                )
                val displayId = observedPlayer.playerUid.ifBlank { observedPlayer.userId.take(12) }
                Text(
                    text = "${stringResource(R.string.spectator_player_id_prefix)}: $displayId",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 10.sp
                    ),
                    color = UiTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("spectator_observed_userid")
                )

                if (!feedbackMessage.isNullOrBlank()) {
                    Text(
                        text = feedbackMessage,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.sp
                        ),
                        color = DragonAmber,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("spectator_feedback_banner")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DragonTacticalButton(
                        label = stringResource(if (likedAlready) R.string.spectator_liked_action else R.string.spectator_like_action),
                        icon = PixelHudIconKind.HEART_FULL,
                        iconTint = if (likedAlready) McXpGreen else DragonGold,
                        borderColor = if (likedAlready) UiEmeraldLight else UiBorderSubtle,
                        fontSize = 11.sp,
                        tag = "spectator_like_button",
                        onClick = { if (!likedAlready && !likeBusy) onLikeTarget() },
                        modifier = Modifier.weight(1f)
                    )
                    DragonTacticalButton(
                        label = stringResource(if (reportedAlready) R.string.spectator_reported_action else R.string.spectator_report_action),
                        icon = PixelHudIconKind.ACCOUNT,
                        iconTint = if (reportedAlready) UiTextMuted else UiCrimsonLight,
                        borderColor = if (reportedAlready) UiBorderSubtle else DragonCrimson.copy(alpha = 0.7f),
                        textColor = if (reportedAlready) UiTextMuted else UiTextPrimary,
                        fontSize = 11.sp,
                        tag = "spectator_report_button",
                        onClick = { if (!reportedAlready) onOpenReport() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpectatorReportDialog(
    targetUsername: String,
    busy: Boolean,
    errorMessage: String?,
    onSubmit: (PlayerReportReason, String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedReason by remember { mutableStateOf(PlayerReportReason.TOXIC_BEHAVIOR) }
    var details by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xB805070B))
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
                .widthIn(min = 300.dp, max = 380.dp)
                .verticalScroll(rememberScrollState())
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xF5251218),
                    bottomColor = Color(0xF514090D),
                    borderColor = DragonCrimson,
                    borderWidth = 1.2.dp
                )
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .testTag("spectator_report_dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${stringResource(R.string.spectator_report_dialog_title)} • $targetUsername",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 1.sp
                ),
                color = UiCrimsonLight
            )
            Text(
                text = stringResource(R.string.spectator_report_dialog_body),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 11.sp
                ),
                color = UiTextSecondary
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val reasonRows = PlayerReportReason.entries.chunked(2)
                for (rowReasons in reasonRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (reason in rowReasons) {
                            val selected = reason == selectedReason
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .background(if (selected) Color(0x44E61E3A) else UiGlassInset)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) DragonCrimson else UiBorderSubtle
                                    )
                                    .clickable(enabled = !busy) { selectedReason = reason }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("report_reason_${reason.code.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = reason.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 11.sp
                                    ),
                                    color = if (selected) DragonGold else UiTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (selected) {
                                    Text(
                                        text = "●",
                                        color = DragonCrimson,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = details,
                onValueChange = { if (it.length <= 240) details = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.spectator_report_details_hint),
                        fontSize = 12.sp,
                        color = UiTextMuted
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DragonCrimson,
                    unfocusedBorderColor = UiBorderSubtle,
                    focusedTextColor = UiTextPrimary,
                    unfocusedTextColor = UiTextPrimary
                ),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_details_input")
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 11.sp
                    ),
                    color = DragonAmber,
                    modifier = Modifier.testTag("report_dialog_error_text")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DragonTacticalButton(
                    label = stringResource(R.string.spectator_report_cancel),
                    fontSize = 12.sp,
                    tag = "report_cancel_button",
                    onClick = { if (!busy) onCancel() },
                    modifier = Modifier.weight(1f)
                )
                DragonTacticalButton(
                    label = stringResource(R.string.spectator_report_submit),
                    borderColor = DragonCrimson,
                    iconTint = UiCrimsonLight,
                    fontSize = 12.sp,
                    tag = "report_submit_button",
                    onClick = { if (!busy) onSubmit(selectedReason, details) },
                    modifier = Modifier.weight(1.2f)
                )
            }
        }
    }
}

@Composable
internal fun RoundEndedOverlay(
    roundResult: MatchRoundResult,
    onReturnLobby: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x99080A10))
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
                .widthIn(min = 300.dp, max = 390.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xF5221620),
                    bottomColor = Color(0xF511131D),
                    borderColor = UiCrimsonLight,
                    borderWidth = 1.2.dp
                )
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .testTag("spectator_round_ended_overlay"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.spectator_round_ended_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    letterSpacing = 1.4.sp
                ),
                color = UiCrimsonLight,
                modifier = Modifier.testTag("spectator_round_ended_title")
            )
            Text(
                text = stringResource(R.string.spectator_round_ended_body),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.sp
                ),
                color = UiTextSecondary,
                modifier = Modifier.testTag("spectator_round_ended_body")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassInset,
                        bottomColor = Color(0xCC0B0E16),
                        borderColor = UiBorderSubtle
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Text(
                    text = "SURVIVORS: ${roundResult.activeSurvivorsCount}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = UiTextPrimary
                )
                Text(
                    text = "ELIMINATED: ${roundResult.eliminatedCount}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = UiCrimsonLight
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            DragonGoldActionButton(
                label = stringResource(R.string.spectator_return_lobby),
                icon = PixelHudIconKind.HOME,
                fontSize = 13.sp,
                tag = "spectator_return_lobby_button",
                onClick = onReturnLobby,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Return to lobby after round ended" }
            )
        }
    }
}
