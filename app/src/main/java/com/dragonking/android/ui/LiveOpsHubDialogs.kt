package com.dragonking.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.CloudSyncStatus
import com.dragonking.android.backend.RemoteServerCatalogSnapshot
import com.dragonking.android.backend.RoyaleSpinOutcome
import com.dragonking.android.backend.SupportTicketViewModel
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

@Composable
internal fun StoreCatalogDialog(
    wallet: PlayerWallet,
    ownedItemIds: Set<String>,
    equippedCosmeticId: String?,
    catalog: RemoteServerCatalogSnapshot,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onBuyOrEquip: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 320.dp, max = 560.dp)
            .fillMaxWidth(0.92f)
            .heightIn(max = 420.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("liveops_store_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiveOpsHeader(
            icon = PixelHudIconKind.SHOP,
            title = "DRAGON STORE",
            wallet = wallet,
            closeTag = "store_close_button",
            onClose = {
                onClearFeedback()
                onDismiss()
            }
        )

        feedbackMessage?.let { msg ->
            LiveOpsBanner(text = msg, isPositive = !msg.contains("Not enough", ignoreCase = true))
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            catalog.storeOffers.forEach { offer ->
                val owned = offer.itemId in ownedItemIds
                val equipped = equippedCosmeticId == offer.itemId
                val actionLabel = when {
                    equipped -> "EQUIPPED"
                    owned -> "EQUIP"
                    else -> "${offer.price} ${offer.currencyId.uppercase()}"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassCard,
                            bottomColor = Color(0xCC0D111A),
                            borderColor = if (offer.isFeatured) UiBorderGoldSoft else UiBorderSubtle,
                            borderWidth = 0.8.dp
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = offer.title.uppercase(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                ),
                                color = if (offer.isFeatured) DragonGold else UiTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (offer.isFeatured) {
                                Text(
                                    text = "FEATURED",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    color = DragonAmber
                                )
                            }
                        }
                        Text(
                            text = offer.description,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            color = UiTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    DragonTacticalButton(
                        label = actionLabel,
                        fontSize = 10.5.sp,
                        textColor = if (equipped) McXpGreen else if (owned) DragonGold else UiTextPrimary,
                        borderColor = if (equipped) McXpGreen else UiBorderGoldSoft,
                        onClick = { if (!equipped) onBuyOrEquip(offer.id) },
                        tag = "store_buy_${offer.id}",
                        modifier = Modifier
                            .widthIn(min = 108.dp)
                            .height(48.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun LuckRoyaleDialog(
    wallet: PlayerWallet,
    catalog: RemoteServerCatalogSnapshot,
    pityCount: Int,
    lastOutcome: RoyaleSpinOutcome?,
    feedbackMessage: String?,
    onClearOutcome: () -> Unit,
    onSpin: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val cfg = catalog.royaleConfig
    Column(
        modifier = Modifier
            .widthIn(min = 320.dp, max = 560.dp)
            .fillMaxWidth(0.92f)
            .heightIn(max = 420.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("liveops_royale_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiveOpsHeader(
            icon = PixelHudIconKind.REWARDS,
            title = cfg.name,
            wallet = wallet,
            closeTag = "royale_close_button",
            onClose = {
                onClearOutcome()
                onDismiss()
            }
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(UiGlassInset, RectangleShape)
                    .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cfg.description,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = UiTextSecondary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = "PITY $pityCount/${cfg.pityThreshold}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = DragonGold
                )
            }

            feedbackMessage?.let {
                LiveOpsBanner(text = it, isPositive = !it.contains("Need", ignoreCase = true))
            }

            lastOutcome?.let { outcome ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEB13251E), RectangleShape)
                        .border(1.dp, McXpGreen, RectangleShape)
                        .padding(10.dp)
                        .testTag("royale_outcome_banner"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "REWARD UNLOCKED!",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = McXpGreen
                    )
                    outcome.results.forEach { r ->
                        val label = when (r.rewardType) {
                            "ITEM" -> "${r.rarity}: ${r.itemId ?: "Cosmetic"}"
                            else -> "${r.rarity}: +${r.rewardAmount} ${r.rewardType}"
                        }
                        Text(
                            text = "• $label",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = UiTextPrimary
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "PRIZE POOL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = DragonAmber
                )
                catalog.royalePool.forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x88101622), RectangleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = p.itemId ?: "${p.rewardAmount} ${p.rewardType}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (p.isGrandPrize) DragonGold else UiTextPrimary
                        )
                        Text(
                            text = p.rarity,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = if (p.isGrandPrize) DragonCrimson else UiTextSecondary
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DragonTacticalButton(
                label = "SPIN 1x (${cfg.singleSpinCost})",
                fontSize = 11.sp,
                onClick = { onSpin(1) },
                tag = "royale_spin_1_button",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
            DragonGoldActionButton(
                label = "SPIN ${cfg.multiSpinCount}x (${cfg.multiSpinCost})",
                fontSize = 11.sp,
                onClick = { onSpin(cfg.multiSpinCount) },
                tag = "royale_spin_5_button",
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
        }
    }
}

@Composable
internal fun DragonPassDialog(
    wallet: PlayerWallet,
    catalog: RemoteServerCatalogSnapshot,
    feedbackMessage: String?,
    onClaimTier: (Int, String) -> Unit,
    onUnlockPremium: () -> Unit,
    onDismiss: () -> Unit
) {
    val pass = catalog.dragonPass
    val season = pass.season ?: return
    val groupedTiers = remember(pass.tiers) { pass.tiers.groupBy { it.tierNumber }.toSortedMap() }

    Column(
        modifier = Modifier
            .widthIn(min = 320.dp, max = 580.dp)
            .fillMaxWidth(0.94f)
            .heightIn(max = 430.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("liveops_pass_dialog"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LiveOpsHeader(
            icon = PixelHudIconKind.DRAGON_PASS,
            title = season.title,
            wallet = wallet,
            closeTag = "pass_close_button",
            onClose = onDismiss
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(UiGlassInset, RectangleShape)
                .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "TIER ${pass.currentTier} / ${season.maxTier}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    color = DragonGold
                )
                Text(
                    text = "PASS XP: ${pass.passXp} • ${season.subtitle}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = UiTextSecondary
                )
            }
            if (!pass.hasPremium) {
                DragonGoldActionButton(
                    label = "PREMIUM ${season.premiumPriceGems}G",
                    fontSize = 10.sp,
                    onClick = onUnlockPremium,
                    tag = "pass_unlock_premium_button",
                    modifier = Modifier
                        .widthIn(min = 132.dp)
                        .height(48.dp)
                )
            } else {
                Text(
                    text = "PREMIUM ACTIVE",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.5.sp),
                    color = McXpGreen
                )
            }
        }

        feedbackMessage?.let {
            LiveOpsBanner(text = it, isPositive = !it.contains("Need", ignoreCase = true) && !it.contains("first", ignoreCase = true))
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            groupedTiers.forEach { (tierNum, entries) ->
                val free = entries.firstOrNull { it.track == "FREE" }
                val prem = entries.firstOrNull { it.track == "PREMIUM" }
                val tierReached = pass.currentTier >= tierNum

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassCard,
                            bottomColor = Color(0xCC0D111A),
                            borderColor = if (tierReached) UiBorderGoldSoft else UiBorderSubtle,
                            borderWidth = 0.8.dp
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "T$tierNum",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = if (tierReached) DragonGold else UiTextMuted,
                        modifier = Modifier.width(26.dp)
                    )

                    free?.let { f ->
                        val claimed = "$tierNum:FREE" in pass.claimedKeys
                        PassTrackTile(
                            trackLabel = "FREE",
                            rewardLabel = f.rewardLabel,
                            claimed = claimed,
                            canClaim = tierReached && !claimed,
                            onClick = { onClaimTier(tierNum, "FREE") },
                            tag = "pass_claim_${tierNum}_free",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    prem?.let { p ->
                        val claimed = "$tierNum:PREMIUM" in pass.claimedKeys
                        PassTrackTile(
                            trackLabel = "PREMIUM",
                            rewardLabel = p.rewardLabel,
                            claimed = claimed,
                            canClaim = tierReached && pass.hasPremium && !claimed,
                            onClick = { onClaimTier(tierNum, "PREMIUM") },
                            tag = "pass_claim_${tierNum}_premium",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PassTrackTile(
    trackLabel: String,
    rewardLabel: String,
    claimed: Boolean,
    canClaim: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(Color(0x99111826), RectangleShape)
            .border(
                width = 0.8.dp,
                color = if (claimed) McXpGreen else if (canClaim) DragonGold else UiBorderSubtle,
                shape = RectangleShape
            )
            .clickable(enabled = canClaim, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = trackLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                color = if (trackLabel == "PREMIUM") DragonAmber else UiTextSecondary
            )
            Text(
                text = rewardLabel,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (claimed) "CLAIMED" else if (canClaim) "CLAIM" else "LOCKED",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = if (claimed) McXpGreen else if (canClaim) DragonGold else UiTextMuted
        )
    }
}

@Composable
internal fun CurrencyOverviewDialog(
    isGems: Boolean,
    wallet: PlayerWallet,
    onOpenStore: () -> Unit,
    onOpenEvents: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 290.dp, max = 390.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(18.dp)
            .testTag("lobby_placeholder_dialog"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LiveOpsHeader(
            icon = if (isGems) PixelHudIconKind.RED_HEX_GEM else PixelHudIconKind.COIN,
            title = if (isGems) "RED HEX GEMS" else "GOLD COINS",
            wallet = wallet,
            closeTag = "lobby_placeholder_close_button",
            onClose = onDismiss
        )
        Text(
            text = if (isGems) {
                "You currently hold ${wallet.gems} Red Hex Gems. Spend them on Dragon skins in the Store or unlock Dragon Pass Premium."
            } else {
                "You currently hold ${wallet.coins} Gold Coins. Earn more from campaign stages, Daily Missions, Luck Royale, and Achievements."
            },
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = UiTextSecondary,
            textAlign = TextAlign.Center
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DragonTacticalButton(
                label = "EVENTS",
                onClick = {
                    onDismiss()
                    onOpenEvents()
                },
                tag = "currency_open_events_button",
                modifier = Modifier.weight(1f).height(48.dp)
            )
            DragonGoldActionButton(
                label = "OPEN STORE",
                onClick = onOpenStore,
                tag = "currency_open_store_button",
                modifier = Modifier.weight(1f).height(48.dp)
            )
        }
    }
}

@Composable
internal fun SupportTicketFormDialog(
    tickets: List<SupportTicketViewModel>,
    busy: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onSubmitTicket: (category: String, subject: String, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    var category by rememberSaveable { mutableStateOf("BUG") }
    var subject by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = UiTextPrimary,
        unfocusedTextColor = UiTextPrimary,
        focusedContainerColor = UiGlassInset,
        unfocusedContainerColor = UiGlassInset,
        focusedBorderColor = DragonGold,
        unfocusedBorderColor = UiBorderSubtle,
        focusedLabelColor = DragonGold,
        unfocusedLabelColor = UiTextSecondary
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9E04060B))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 300.dp, max = 460.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 420.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(14.dp)
                .verticalScroll(rememberScrollState())
                .testTag("support_ticket_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PLAYER SUPPORT",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = DragonGold
                )
                DragonCloseIconButton(
                    onClick = onDismiss,
                    visualSize = 30.dp,
                    iconSize = 12.dp,
                    contentDesc = "Close support",
                    tag = "support_close_button"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("BUG", "ACCOUNT", "REWARD").forEach { cat ->
                    DragonTacticalButton(
                        label = cat,
                        fontSize = 10.sp,
                        textColor = if (category == cat) DragonGold else UiTextSecondary,
                        borderColor = if (category == cat) DragonGold else UiBorderSubtle,
                        onClick = { category = cat },
                        tag = "support_cat_${cat.lowercase()}",
                        modifier = Modifier.weight(1f).height(48.dp)
                    )
                }
            }

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Subject") },
                singleLine = true,
                colors = fieldColors,
                shape = RectangleShape,
                modifier = Modifier.fillMaxWidth().testTag("support_subject_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Describe the issue") },
                minLines = 2,
                maxLines = 4,
                colors = fieldColors,
                shape = RectangleShape,
                modifier = Modifier.fillMaxWidth().testTag("support_description_input")
            )

            errorMessage?.let { LiveOpsBanner(text = it, isPositive = false) }
            statusMessage?.let { LiveOpsBanner(text = it, isPositive = true) }

            DragonGoldActionButton(
                label = if (busy) "SENDING..." else "SUBMIT TICKET",
                onClick = { if (!busy) onSubmitTicket(category, subject, description) },
                tag = "support_submit_button",
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )

            if (tickets.isNotEmpty()) {
                Text(
                    text = "RECENT TICKETS",
                    style = MaterialTheme.typography.labelSmall,
                    color = DragonAmber
                )
                tickets.take(3).forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(UiGlassInset, RectangleShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${t.category}: ${t.subject}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            color = UiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = t.status,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = McXpGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountAndCloudSyncDialog(
    account: LocalPlayerAccount,
    session: AuthSessionState,
    syncStatus: CloudSyncStatus,
    busy: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onManualSync: () -> Unit,
    onLinkGuestToHeaven: (email: String, password: String) -> Unit,
    onOpenSupport: () -> Unit,
    onSwitchOrSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var linkEmail by rememberSaveable { mutableStateOf("") }
    var linkPassword by rememberSaveable { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = UiTextPrimary,
        unfocusedTextColor = UiTextPrimary,
        focusedContainerColor = UiGlassInset,
        unfocusedContainerColor = UiGlassInset,
        focusedBorderColor = DragonGold,
        unfocusedBorderColor = UiBorderSubtle,
        focusedLabelColor = DragonGold,
        unfocusedLabelColor = UiTextSecondary
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9E04060B))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 310.dp, max = 460.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 420.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
                .testTag("account_cloud_dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ACCOUNT & CLOUD SYNC",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = DragonGold
                )
                DragonCloseIconButton(
                    onClick = onDismiss,
                    visualSize = 30.dp,
                    iconSize = 12.dp,
                    contentDesc = "Close account dialog",
                    tag = "account_dialog_close_button"
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(UiGlassInset, RectangleShape)
                    .border(0.8.dp, UiBorderSubtle, RectangleShape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "${account.username.ifBlank { "DragonHero" }} • ${account.authProvider.name}",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = UiTextPrimary
                )
                Text(
                    text = "UID: ${account.playerId.ifBlank { "LOCAL" }}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = UiTextSecondary
                )
                Text(
                    text = "Cloud Status: ${syncStatus.lastSyncMessage} (Queued: ${syncStatus.pendingQueueCount})",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = if (syncStatus.isConfigured && session.isSignedIn) McXpGreen else DragonAmber
                )
            }

            if (account.authProvider == AuthProvider.GUEST) {
                Text(
                    text = "UPGRADE GUEST TO HEAVEN ACCOUNT",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = DragonAmber
                )
                OutlinedTextField(
                    value = linkEmail,
                    onValueChange = { linkEmail = it },
                    label = { Text("Email address") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RectangleShape,
                    modifier = Modifier.fillMaxWidth().testTag("link_heaven_email_input")
                )
                OutlinedTextField(
                    value = linkPassword,
                    onValueChange = { linkPassword = it },
                    label = { Text("New password (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    shape = RectangleShape,
                    modifier = Modifier.fillMaxWidth().testTag("link_heaven_password_input")
                )
                DragonGoldActionButton(
                    label = if (busy) "LINKING..." else "LINK GUEST ACCOUNT",
                    onClick = { if (!busy) onLinkGuestToHeaven(linkEmail, linkPassword) },
                    tag = "link_guest_account_button",
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }

            errorMessage?.let { LiveOpsBanner(text = it, isPositive = false) }
            statusMessage?.let { LiveOpsBanner(text = it, isPositive = true) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DragonTacticalButton(
                    label = if (syncStatus.isSyncing) "SYNCING..." else "SYNC NOW",
                    onClick = onManualSync,
                    tag = "account_sync_now_button",
                    modifier = Modifier.weight(1f).height(48.dp)
                )
                DragonTacticalButton(
                    label = "SUPPORT",
                    onClick = onOpenSupport,
                    tag = "account_open_support_button",
                    modifier = Modifier.weight(1f).height(48.dp)
                )
            }

            DragonTacticalButton(
                label = "SWITCH / SIGN OUT ACCOUNT",
                textColor = UiCrimsonLight,
                borderColor = UiCrimsonLight.copy(alpha = 0.7f),
                onClick = onSwitchOrSignOut,
                tag = "account_sign_out_button",
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )
        }
    }
}

@Composable
private fun LiveOpsHeader(
    icon: PixelHudIconKind,
    title: String,
    wallet: PlayerWallet,
    closeTag: String,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PixelHudIcon(kind = icon, tint = DragonGold, modifier = Modifier.size(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 0.7.sp
                ),
                color = DragonGold
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PixelHudIcon(kind = PixelHudIconKind.COIN, tint = DragonGold, modifier = Modifier.size(13.dp))
                Text(
                    text = wallet.coins.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = UiTextPrimary
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PixelHudIcon(kind = PixelHudIconKind.RED_HEX_GEM, tint = DragonCrimson, modifier = Modifier.size(13.dp))
                Text(
                    text = wallet.gems.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = UiTextPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            DragonCloseIconButton(
                onClick = onClose,
                visualSize = 30.dp,
                iconSize = 12.dp,
                contentDesc = "Close",
                tag = closeTag
            )
        }
    }
}

@Composable
private fun LiveOpsBanner(text: String, isPositive: Boolean) {
    val accent = if (isPositive) UiEmeraldLight else UiCrimsonLight
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.14f), RectangleShape)
            .border(0.8.dp, accent.copy(alpha = 0.75f), RectangleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = accent
        )
    }
}
