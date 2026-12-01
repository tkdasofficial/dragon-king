package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.progression.GameReward
import com.dragonking.android.progression.MailEntryState
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McCrimsonBottom
import com.dragonking.android.ui.theme.McCrimsonFace
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

@Composable
fun MailPage(
    mails: List<MailEntryState>,
    onMarkRead: (String) -> Unit,
    onClaimMail: (String) -> Unit,
    onClaimAllMails: () -> Unit,
    onDeleteMail: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedMailId by remember { mutableStateOf(mails.firstOrNull()?.message?.id) }
    var pendingDeleteMail by remember { mutableStateOf<MailEntryState?>(null) }

    val selectedMail = mails.firstOrNull { it.message.id == selectedMailId }
        ?: mails.firstOrNull()

    LaunchedEffect(selectedMail?.message?.id) {
        val mail = selectedMail ?: return@LaunchedEffect
        selectedMailId = mail.message.id
        if (!mail.isRead) {
            onMarkRead(mail.message.id)
        }
    }

    BackHandler {
        if (pendingDeleteMail != null) {
            pendingDeleteMail = null
        } else {
            onClose()
        }
    }

    val hasAnyClaimable = mails.any { it.hasUnclaimedRewards }
    val unreadCount = mails.count { !it.isRead }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF2080B12))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("mail_page")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val leftWidth = (maxWidth * 0.36f).coerceIn(240.dp, 320.dp)

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassTop,
                        bottomColor = UiGlassBottom,
                        borderColor = UiBorderGoldSoft,
                        borderWidth = 1.dp
                    )
            ) {
                // LEFT SIDE: Mail List + Equal-Height Bottom Actions
                Column(
                    modifier = Modifier
                        .width(leftWidth)
                        .fillMaxHeight()
                        .background(Color(0xDB0B0E16))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PixelHudIcon(
                                kind = PixelHudIconKind.MAIL,
                                tint = DragonGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.mail_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    letterSpacing = 0.9.sp
                                ),
                                color = DragonGold,
                                maxLines = 1
                            )
                        }
                        if (unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0x33EF4444), RectangleShape)
                                    .border(0.8.dp, UiCrimsonLight, RectangleShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$unreadCount UNREAD",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.5.sp,
                                        shadow = null
                                    ),
                                    color = UiCrimsonLight,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x40D8B154))
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("mail_list"),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (mails.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.mail_empty_inbox),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontSize = 11.5.sp,
                                        shadow = null
                                    ),
                                    color = UiTextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            mails.forEach { entry ->
                                MailListItemCard(
                                    entry = entry,
                                    selected = entry.message.id == selectedMail?.message?.id,
                                    onClick = {
                                        selectedMailId = entry.message.id
                                        if (!entry.isRead) {
                                            onMarkRead(entry.message.id)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(UiBorderSubtle)
                    )

                    // Equal-Weight Bottom Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedMail != null) {
                            DragonTacticalButton(
                                label = stringResource(R.string.mail_delete),
                                icon = PixelHudIconKind.DELETE,
                                iconTint = UiTextPrimary,
                                topColor = Color(0xEB6B1F2B),
                                bottomColor = McCrimsonBottom,
                                borderColor = UiCrimsonLight,
                                textColor = UiTextPrimary,
                                fontSize = 11.sp,
                                tag = "mail_delete_button",
                                onClick = { pendingDeleteMail = selectedMail },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            )
                        } else {
                            DisabledStatusButton(
                                label = stringResource(R.string.mail_delete),
                                tag = "mail_delete_button",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (hasAnyClaimable) {
                            DragonGoldActionButton(
                                label = stringResource(R.string.mail_claim_all),
                                fontSize = 11.sp,
                                tag = "mail_claim_all_button",
                                onClick = onClaimAllMails,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            )
                        } else {
                            DisabledStatusButton(
                                label = stringResource(R.string.mail_claim_all),
                                tag = "mail_claim_all_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(UiBorderSubtle)
                )

                // RIGHT SIDE: Selected Mail Detail Pane
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (selectedMail != null) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0x24D8B154), RectangleShape)
                                    .border(0.7.dp, UiBorderGoldSoft, RectangleShape)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = selectedMail.message.category.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.6.sp,
                                        shadow = null
                                    ),
                                    color = DragonGold,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        DragonCloseIconButton(
                            onClick = onClose,
                            visualSize = 32.dp,
                            iconSize = 13.dp,
                            contentDesc = stringResource(R.string.mail_close),
                            tag = "mail_close_button"
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x40D8B154))
                    )

                    if (selectedMail == null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.mail_no_message_selected),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontSize = 12.sp,
                                    shadow = null
                                ),
                                color = UiTextMuted
                            )
                        }
                    } else {
                        MailDetailContent(
                            entry = selectedMail,
                            onClaim = { onClaimMail(selectedMail.message.id) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(16.dp)
                        )
                    }
                }
            }
        }

        pendingDeleteMail?.let { target ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xA607090F))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { pendingDeleteMail = null }
                    ),
                contentAlignment = Alignment.Center
            ) {
                MailDeleteConfirmDialog(
                    mailTitle = target.message.title,
                    hasUnclaimed = target.hasUnclaimedRewards,
                    onCancel = { pendingDeleteMail = null },
                    onConfirmDelete = {
                        onDeleteMail(target.message.id)
                        pendingDeleteMail = null
                    }
                )
            }
        }
    }
}

@Composable
private fun MailListItemCard(
    entry: MailEntryState,
    selected: Boolean,
    onClick: () -> Unit
) {
    val msg = entry.message
    val hasAttachment = msg.attachment?.hasAnyReward == true

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (selected) Color(0xEB27334E) else UiGlassCard,
                bottomColor = UiGlassInset,
                borderColor = if (selected) DragonGold else UiBorderSubtle,
                borderWidth = if (selected) 1.2.dp else 0.8.dp
            )
            .clickable(onClick = onClick)
            .testTag("mail_item_${msg.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Flush left accent bar for unread / selected state
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(
                    when {
                        !entry.isRead -> UiCrimsonLight
                        selected -> DragonGold
                        else -> Color.Transparent
                    }
                )
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = msg.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = if (!entry.isRead || selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        shadow = null
                    ),
                    color = if (selected) DragonGold else UiTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = msg.receivedDateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 9.5.sp,
                        shadow = null
                    ),
                    color = UiTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasAttachment) {
                PixelHudIcon(
                    kind = if (entry.hasUnclaimedRewards) PixelHudIconKind.GIFT else PixelHudIconKind.CHECK,
                    tint = if (entry.hasUnclaimedRewards) DragonGold else McXpGreen,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MailDetailContent(
    entry: MailEntryState,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier
) {
    val msg = entry.message
    val attachment = msg.attachment

    Column(
        modifier = modifier.testTag("mail_detail_panel"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = msg.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                modifier = Modifier.testTag("mail_detail_title")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = msg.senderLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = DragonGold
                )
                Text(
                    text = msg.receivedDateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = UiTextMuted
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0x33D8B154))
            )

            Text(
                text = msg.body,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.5.sp,
                    shadow = null
                ),
                color = UiTextSecondary,
                modifier = Modifier.testTag("mail_detail_body")
            )
        }

        if (attachment != null && attachment.hasAnyReward) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassCard,
                        bottomColor = UiGlassInset,
                        borderColor = if (entry.hasUnclaimedRewards) UiBorderGoldSoft else UiBorderSubtle,
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    MailRewardChips(reward = attachment)
                }

                if (entry.hasUnclaimedRewards) {
                    DragonGoldActionButton(
                        label = stringResource(R.string.mail_claim_individual),
                        icon = PixelHudIconKind.GIFT,
                        fontSize = 11.5.sp,
                        tag = "mail_individual_claim_button",
                        onClick = onClaim,
                        modifier = Modifier
                            .width(116.dp)
                            .height(48.dp)
                    )
                } else {
                    DisabledStatusButton(
                        label = stringResource(R.string.mail_rewards_claimed),
                        tag = "mail_individual_claim_button",
                        modifier = Modifier.width(116.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MailRewardChips(reward: GameReward) {
    RewardInlineRow(reward = reward)
}

@Composable
private fun MailDeleteConfirmDialog(
    mailTitle: String,
    hasUnclaimed: Boolean,
    onCancel: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 300.dp, max = 400.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiCrimsonLight,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(18.dp)
            .testTag("mail_delete_confirm_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.mail_delete_confirm_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                shadow = null
            ),
            color = UiCrimsonLight
        )
        Text(
            text = if (hasUnclaimed) {
                stringResource(R.string.mail_delete_confirm_unclaimed_body, mailTitle)
            } else {
                stringResource(R.string.mail_delete_confirm_body, mailTitle)
            },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                shadow = null
            ),
            color = UiTextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DragonTacticalButton(
                label = stringResource(R.string.settings_cancel),
                borderColor = UiBorderSubtle,
                fontSize = 11.5.sp,
                tag = "mail_delete_cancel_button",
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
            DragonTacticalButton(
                label = stringResource(R.string.mail_delete),
                icon = PixelHudIconKind.DELETE,
                topColor = McCrimsonFace,
                bottomColor = McCrimsonBottom,
                borderColor = UiCrimsonLight,
                fontSize = 11.5.sp,
                tag = "mail_delete_confirm_button",
                onClick = onConfirmDelete,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
        }
    }
}
