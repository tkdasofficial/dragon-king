package com.dragonking.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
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
import com.dragonking.android.backend.IncomingFriendRequestItem
import com.dragonking.android.backend.OtherPlayerProfileDetails
import com.dragonking.android.backend.PlayerTeamState
import com.dragonking.android.backend.SocialPlayerSummary
import com.dragonking.android.backend.WorldRequestItem
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldDeep
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

@Composable
internal fun LobbyFriendsPanelDrawer(
    friends: List<SocialPlayerSummary>,
    incomingRequests: List<IncomingFriendRequestItem>,
    searchResults: List<SocialPlayerSummary>,
    searchQuery: String,
    isBusy: Boolean,
    feedbackMessage: String?,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onAcceptRequest: (String) -> Unit,
    onRejectRequest: (String) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onInspectPlayerProfile: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x8805070D))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 278.dp, max = 344.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassTop,
                        bottomColor = UiGlassBottom,
                        borderColor = UiBorderGoldSoft,
                        borderWidth = 1.1.dp
                    )
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("lobby_friends_panel"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            // Top Header Row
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
                            .width(3.dp)
                            .height(16.dp)
                            .background(DragonGold)
                    )
                    PixelHudIcon(
                        kind = PixelHudIconKind.FRIENDS,
                        tint = DragonGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.friends_panel_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            letterSpacing = 0.9.sp
                        ),
                        color = DragonGold
                    )
                    if (incomingRequests.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .background(DragonCrimson, RectangleShape)
                                .border(0.8.dp, DragonGold, RectangleShape)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${incomingRequests.size}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp,
                                    shadow = null
                                ),
                                color = UiTextPrimary
                            )
                        }
                    }
                }

                DragonCloseIconButton(
                    onClick = onClose,
                    visualSize = 30.dp,
                    iconSize = 12.dp,
                    contentAlignment = Alignment.CenterEnd,
                    contentDesc = stringResource(R.string.friends_panel_close),
                    tag = "friends_panel_close_button"
                )
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC162238), RectangleShape)
                        .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                        .clickable(onClick = onClearFeedback)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("social_feedback_banner"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = feedbackMessage,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.sp,
                            shadow = null
                        ),
                        color = DragonGold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Vertically Scrollable Friends Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("friends_panel_scroll_area"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Incoming Friend Requests — Compact Horizontal 16:9 Card Carousel
                if (incomingRequests.isNotEmpty()) {
                    SocialSectionHeader(
                        title = stringResource(R.string.friends_incoming_header),
                        countText = "${incomingRequests.size}"
                    )

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("incoming_friend_requests_carousel"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 1.dp)
                    ) {
                        items(
                            items = incomingRequests,
                            key = { it.requestId }
                        ) { req ->
                            IncomingFriendRequestCard(
                                item = req,
                                isBusy = isBusy,
                                onInspectSender = { onInspectPlayerProfile(req.sender.userId) },
                                onAccept = { onAcceptRequest(req.requestId) },
                                onReject = { onRejectRequest(req.requestId) }
                            )
                        }
                    }
                }

                // 2. Friends List (Vertically Scrollable Roster)
                SocialSectionHeader(
                    title = stringResource(R.string.friends_list_header),
                    countText = "${friends.size}"
                )

                if (friends.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = UiGlassInset,
                                bottomColor = Color(0xB8090C14),
                                borderColor = UiBorderSubtle,
                                borderWidth = 0.8.dp
                            )
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .testTag("friends_empty_state")
                    ) {
                        Text(
                            text = stringResource(R.string.friends_empty_list),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.5.sp,
                                shadow = null
                            ),
                            color = UiTextSecondary
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        friends.forEach { friend ->
                            FriendRosterRow(
                                player = friend,
                                onViewProfile = { onInspectPlayerProfile(friend.userId) }
                            )
                        }
                    }
                }

                // 3. Find Players / Send Friend Requests
                SocialSectionHeader(
                    title = stringResource(R.string.friends_find_header),
                    countText = null
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.friends_search_placeholder),
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.5.sp,
                                color = UiTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 11.sp,
                            color = UiTextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DragonGold,
                            unfocusedBorderColor = UiBorderSubtle,
                            focusedContainerColor = Color(0xCC0A0E17),
                            unfocusedContainerColor = Color(0xCC0A0E17),
                            cursorColor = DragonGold
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("search_players_input")
                    )
                    DragonTacticalButton(
                        label = stringResource(R.string.friends_search_button),
                        fontSize = 10.sp,
                        borderColor = UiBorderGoldSoft,
                        textColor = DragonGold,
                        onClick = { onSearchSubmit(searchQuery) },
                        tag = "search_players_button",
                        modifier = Modifier.height(48.dp)
                    )
                }

                if (searchResults.isEmpty()) {
                    Text(
                        text = stringResource(R.string.friends_search_empty),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.sp,
                            shadow = null
                        ),
                        color = UiTextMuted,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        searchResults.forEach { player ->
                            SocialDiscoveryPlayerRow(
                                player = player,
                                onInspectProfile = { onInspectPlayerProfile(player.userId) },
                                onSendRequest = { onSendFriendRequest(player.userId) },
                                onAcceptRequest = { reqId -> onAcceptRequest(reqId) }
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SocialSectionHeader(
    title: String,
    countText: String?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(10.dp)
                    .background(DragonGold)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.7.sp,
                    shadow = null
                ),
                color = DragonGold
            )
        }
        if (!countText.isNullOrBlank()) {
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    shadow = null
                ),
                color = UiTextSecondary
            )
        }
    }
}

@Composable
private fun IncomingFriendRequestCard(
    item: IncomingFriendRequestItem,
    isBusy: Boolean,
    onInspectSender: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val sender = item.sender
    Column(
        modifier = Modifier
            .width(232.dp)
            .aspectRatio(16f / 9f)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xEB1C253A),
                bottomColor = Color(0xEB0E1422),
                borderColor = UiBorderGoldSoft,
                borderWidth = 1.dp
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("incoming_request_card_${item.requestId}"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onInspectSender),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerAvatarCrest(size = 34.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = sender.username,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "LV.${sender.accountLevel} • ${sender.playerUid.ifBlank { "PLAYER" }}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 9.5.sp,
                        shadow = null
                    ),
                    color = DragonGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DragonTacticalButton(
                label = stringResource(R.string.friends_accept),
                fontSize = 9.8.sp,
                topColor = UiEmeraldLight.copy(alpha = 0.25f),
                bottomColor = UiEmeraldDeep,
                borderColor = McXpGreen,
                textColor = McXpGreen,
                onClick = { if (!isBusy) onAccept() },
                tag = "accept_friend_request_btn_${item.requestId}",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
            DragonTacticalButton(
                label = stringResource(R.string.friends_reject),
                fontSize = 9.8.sp,
                topColor = Color(0xEB4E1922),
                bottomColor = Color(0xEB2E0E14),
                borderColor = UiCrimsonLight,
                textColor = UiCrimsonLight,
                onClick = { if (!isBusy) onReject() },
                tag = "reject_friend_request_btn_${item.requestId}",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
        }
    }
}

@Composable
private fun FriendRosterRow(
    player: SocialPlayerSummary,
    onViewProfile: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = Color(0xBD101622),
                borderColor = UiBorderSubtle,
                borderWidth = 0.9.dp
            )
            .clickable(onClick = onViewProfile)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("friend_card_${player.userId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PlayerAvatarCrest(size = 32.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = player.username,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "LV.${player.accountLevel} • ${player.playerUid} • ♥ ${player.likesCount}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 9.sp,
                    shadow = null
                ),
                color = UiTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        DragonTacticalButton(
            label = stringResource(R.string.friends_view_profile),
            fontSize = 9.5.sp,
            borderColor = UiBorderGoldSoft,
            textColor = DragonGold,
            onClick = onViewProfile,
            tag = "view_friend_profile_btn_${player.userId}",
            modifier = Modifier.height(48.dp)
        )
    }
}

@Composable
private fun SocialDiscoveryPlayerRow(
    player: SocialPlayerSummary,
    onInspectProfile: () -> Unit,
    onSendRequest: () -> Unit,
    onAcceptRequest: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xC8141B29),
                bottomColor = Color(0xC80D121C),
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .clickable(onClick = onInspectProfile)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("search_player_card_${player.userId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PlayerAvatarCrest(size = 30.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = player.username,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "LV.${player.accountLevel} • ${player.playerUid}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 9.sp,
                    shadow = null
                ),
                color = UiTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        when {
            player.isFriend -> {
                DragonTacticalButton(
                    label = stringResource(R.string.friends_status_friend),
                    fontSize = 9.5.sp,
                    textColor = McXpGreen,
                    borderColor = McXpGreen.copy(alpha = 0.6f),
                    onClick = onInspectProfile,
                    tag = "search_friend_badge_${player.userId}",
                    modifier = Modifier.height(48.dp)
                )
            }
            player.incomingRequestId != null -> {
                DragonTacticalButton(
                    label = stringResource(R.string.friends_accept),
                    fontSize = 9.5.sp,
                    textColor = McXpGreen,
                    borderColor = McXpGreen,
                    onClick = { onAcceptRequest(player.incomingRequestId) },
                    tag = "quick_accept_friend_btn_${player.userId}",
                    modifier = Modifier.height(48.dp)
                )
            }
            player.outgoingRequestId != null -> {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .border(0.8.dp, UiBorderSubtle, RectangleShape)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.friends_request_pending),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            shadow = null
                        ),
                        color = DragonAmber
                    )
                }
            }
            else -> {
                DragonTacticalButton(
                    label = stringResource(R.string.friends_add_friend),
                    fontSize = 9.2.sp,
                    textColor = DragonGold,
                    borderColor = UiBorderGoldSoft,
                    onClick = onSendRequest,
                    tag = "quick_add_friend_btn_${player.userId}",
                    modifier = Modifier.height(48.dp)
                )
            }
        }
    }
}

@Composable
internal fun OtherPlayerProfileDialog(
    profile: OtherPlayerProfileDetails,
    isBusy: Boolean,
    feedbackMessage: String?,
    onSendFriendRequest: (String) -> Unit,
    onAcceptRequest: (String) -> Unit,
    onDeleteFriend: (String) -> Unit,
    onLikePlayer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("other_player_profile_dialog")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xA605070C))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 290.dp, max = 388.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassTop,
                        bottomColor = UiGlassBottom,
                        borderColor = UiBorderGold,
                        borderWidth = 1.1.dp
                    )
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    PlayerAvatarCrest(size = 42.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = profile.username,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                shadow = null
                            ),
                            color = UiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("other_player_username_text")
                        )
                        Text(
                            text = "LV. ${profile.accountLevel} • ID: ${profile.playerUid.ifBlank { profile.userId.take(8) }}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.sp,
                                shadow = null
                            ),
                            color = DragonGold
                        )
                    }
                }
                DragonCloseIconButton(
                    onClick = onDismiss,
                    visualSize = 30.dp,
                    iconSize = 12.dp,
                    contentDesc = stringResource(R.string.action_close),
                    tag = "other_player_profile_close_button"
                )
            }

            if (profile.bio.isNotBlank()) {
                Text(
                    text = profile.bio,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 10.5.sp,
                        shadow = null
                    ),
                    color = UiTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OtherProfileMiniStat(
                    label = "CLEARS",
                    value = "${profile.totalLevelClears}",
                    valueColor = McXpGreen,
                    tag = "other_player_clears_stat",
                    modifier = Modifier.weight(1f)
                )
                OtherProfileMiniStat(
                    label = "STARS",
                    value = "${profile.totalStars}",
                    valueColor = DragonGold,
                    tag = "other_player_stars_stat",
                    modifier = Modifier.weight(1f)
                )
                OtherProfileMiniStat(
                    label = "LIKES",
                    value = "${profile.likesCount}",
                    valueColor = DragonCrimson,
                    tag = "other_player_likes_count",
                    modifier = Modifier.weight(1f)
                )
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = DragonGold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DragonTacticalButton(
                    label = if (profile.likedByMe) {
                        stringResource(R.string.friends_liked)
                    } else {
                        stringResource(R.string.friends_like)
                    },
                    icon = PixelHudIconKind.HEART_FULL,
                    iconTint = if (profile.likedByMe) UiTextMuted else DragonCrimson,
                    borderColor = if (profile.likedByMe) UiBorderSubtle else DragonCrimson.copy(alpha = 0.75f),
                    textColor = if (profile.likedByMe) UiTextMuted else UiTextPrimary,
                    fontSize = 10.5.sp,
                    onClick = { if (!isBusy && !profile.likedByMe) onLikePlayer(profile.userId) },
                    tag = "like_player_profile_button",
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                )

                when {
                    profile.isFriend -> {
                        DragonTacticalButton(
                            label = stringResource(R.string.friends_delete_friend),
                            icon = PixelHudIconKind.DELETE,
                            iconTint = UiCrimsonLight,
                            topColor = Color(0xEB5B1D28),
                            bottomColor = Color(0xEB340F16),
                            borderColor = UiCrimsonLight,
                            textColor = UiCrimsonLight,
                            fontSize = 10.5.sp,
                            onClick = { if (!isBusy) onDeleteFriend(profile.userId) },
                            tag = "delete_friend_button",
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                        )
                    }
                    profile.incomingRequestId != null -> {
                        DragonGoldActionButton(
                            label = stringResource(R.string.friends_accept),
                            fontSize = 11.sp,
                            onClick = { if (!isBusy) onAcceptRequest(profile.incomingRequestId) },
                            tag = "profile_accept_friend_button",
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                        )
                    }
                    profile.outgoingRequestId != null -> {
                        DragonTacticalButton(
                            label = stringResource(R.string.friends_request_pending),
                            borderColor = UiBorderSubtle,
                            textColor = DragonAmber,
                            fontSize = 10.5.sp,
                            onClick = {},
                            tag = "profile_pending_friend_badge",
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                        )
                    }
                    else -> {
                        DragonGoldActionButton(
                            label = stringResource(R.string.friends_add_friend),
                            fontSize = 11.sp,
                            onClick = { if (!isBusy) onSendFriendRequest(profile.userId) },
                            tag = "add_friend_button",
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun OtherProfileMiniStat(
    label: String,
    value: String,
    valueColor: Color,
    tag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = Color(0xB80E1420),
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 8.5.sp,
                shadow = null
            ),
            color = UiTextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                shadow = null
            ),
            color = valueColor
        )
    }
}

@Composable
internal fun PlayerAvatarCrest(
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .background(UiGlassInset, RectangleShape)
            .border(width = 0.9.dp, color = UiBorderGold, shape = RectangleShape)
            .semantics { contentDescription = "Player avatar" },
        contentAlignment = Alignment.Center
    ) {
        PixelHudIcon(
            kind = PixelHudIconKind.DRAGON_CREST,
            tint = DragonCrimson,
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

@Composable
internal fun LobbyWorldRequestsDrawer(
    worldRequests: List<WorldRequestItem>,
    teamState: PlayerTeamState,
    currentUserId: String,
    isBusy: Boolean,
    feedbackMessage: String?,
    onCreateWorldRequest: () -> Unit,
    onCancelWorldRequest: () -> Unit,
    onInstantJoinRequest: (String) -> Unit,
    onLeaveTeam: () -> Unit,
    onInspectCreatorProfile: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x8805070D))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 278.dp, max = 344.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassTop,
                        bottomColor = UiGlassBottom,
                        borderColor = UiBorderGoldSoft,
                        borderWidth = 1.1.dp
                    )
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("lobby_world_requests_panel"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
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
                                .width(3.dp)
                                .height(16.dp)
                                .background(DragonGold)
                        )
                        PixelHudIcon(
                            kind = PixelHudIconKind.GLOBE_WORLD,
                            tint = DragonGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.world_requests_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                letterSpacing = 0.9.sp
                            ),
                            color = DragonGold
                        )
                    }
                    DragonCloseIconButton(
                        onClick = onClose,
                        visualSize = 30.dp,
                        iconSize = 12.dp,
                        contentAlignment = Alignment.CenterEnd,
                        contentDesc = stringResource(R.string.world_requests_close),
                        tag = "world_requests_close_button"
                    )
                }

                // Current Team Status Strip (if in DUO/SQUAD team)
                if (teamState.teamId != null && teamState.teamMode != "SOLO") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = UiGlassInset,
                                bottomColor = Color(0xCC0B101B),
                                borderColor = UiBorderGoldSoft,
                                borderWidth = 0.8.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag("world_requests_team_status_bar"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TEAM: ${teamState.teamMode} (${teamState.members.size.coerceAtLeast(1)}/${teamState.maxCapacity})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                shadow = null
                            ),
                            color = McXpGreen,
                            modifier = Modifier.weight(1f)
                        )
                        DragonTacticalButton(
                            label = stringResource(R.string.world_requests_leave_team),
                            fontSize = 8.8.sp,
                            borderColor = UiCrimsonLight,
                            textColor = UiCrimsonLight,
                            onClick = { if (!isBusy) onLeaveTeam() },
                            tag = "world_requests_leave_team_button",
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xCC162238), RectangleShape)
                            .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                            .clickable(onClick = onClearFeedback)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("world_request_feedback_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = feedbackMessage,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.sp,
                                shadow = null
                            ),
                            color = DragonGold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Vertical World Request Carousel (Cards Only — Not a Chat UI)
                if (worldRequests.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = UiGlassInset,
                                bottomColor = Color(0xB8090C14),
                                borderColor = UiBorderSubtle,
                                borderWidth = 0.8.dp
                            )
                            .padding(14.dp)
                            .testTag("world_requests_empty_state"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.world_requests_empty),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.5.sp,
                                shadow = null
                            ),
                            color = UiTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("world_requests_vertical_carousel"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = worldRequests,
                            key = { it.requestId }
                        ) { req ->
                            WorldRequestCarouselCard(
                                item = req,
                                isOwnRequest = currentUserId.isNotBlank() && req.creatorId == currentUserId,
                                alreadyInThisTeam = teamState.teamId != null && teamState.teamId == req.teamId,
                                isBusy = isBusy,
                                onInspectCreator = {
                                    if (req.creatorId != currentUserId) {
                                        onInspectCreatorProfile(req.creatorId)
                                    }
                                },
                                onInstantJoin = { onInstantJoinRequest(req.requestId) }
                            )
                        }
                    }
                }

                // Fixed Bottom Action: Create or Cancel World Request
                if (teamState.hasActiveWorldRequest) {
                    DragonTacticalButton(
                        label = stringResource(R.string.world_requests_cancel),
                        fontSize = 10.5.sp,
                        topColor = Color(0xEB4E1922),
                        bottomColor = Color(0xEB2E0E14),
                        borderColor = UiCrimsonLight,
                        textColor = UiCrimsonLight,
                        onClick = { if (!isBusy) onCancelWorldRequest() },
                        tag = "cancel_world_request_button",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                } else {
                    DragonGoldActionButton(
                        label = stringResource(R.string.world_requests_create),
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        onClick = { if (!isBusy) onCreateWorldRequest() },
                        tag = "create_world_request_button",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WorldRequestCarouselCard(
    item: WorldRequestItem,
    isOwnRequest: Boolean,
    alreadyInThisTeam: Boolean,
    isBusy: Boolean,
    onInspectCreator: () -> Unit,
    onInstantJoin: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xD81A2234),
                bottomColor = Color(0xDE0E1420),
                borderColor = if (isOwnRequest) DragonGold else UiBorderGoldSoft,
                borderWidth = 0.9.dp
            )
            .padding(horizontal = 9.dp, vertical = 8.dp)
            .testTag("world_request_card_${item.requestId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = !isOwnRequest, onClick = onInspectCreator),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerAvatarCrest(size = 34.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.creatorUsername,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x28FFD54F), RectangleShape)
                            .border(0.7.dp, UiBorderGoldSoft, RectangleShape)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = item.requestedMode,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.8.sp,
                                shadow = null
                            ),
                            color = DragonGold
                        )
                    }
                    Text(
                        text = "${item.currentTeamSize}/${item.maxCapacity}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            shadow = null
                        ),
                        color = McXpGreen,
                        modifier = Modifier.testTag("world_request_size_${item.requestId}")
                    )
                }
            }
        }

        when {
            isOwnRequest || alreadyInThisTeam -> {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.world_requests_active_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.2.sp,
                            shadow = null
                        ),
                        color = DragonGold
                    )
                }
            }
            else -> {
                val joinDesc = stringResource(R.string.world_requests_join_desc)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiEmeraldLight.copy(alpha = 0.28f),
                            bottomColor = UiEmeraldDeep,
                            borderColor = McXpGreen,
                            borderWidth = 1.dp
                        )
                        .clickable { if (!isBusy) onInstantJoin() }
                        .semantics { contentDescription = joinDesc }
                        .testTag("join_world_request_btn_${item.requestId}"),
                    contentAlignment = Alignment.Center
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.PLUS,
                        tint = McXpGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
