package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.backend.AchievementViewModel
import com.dragonking.android.backend.LeaderboardEntryViewModel
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McEmeraldInner
import com.dragonking.android.ui.theme.McSlateInner
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderMuted
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextOnGold
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import com.dragonking.android.world.GameLevel
import kotlin.math.PI

private val ProfileDividerColor = Color(0x40D8B154)

enum class ProfileSection(
    val labelRes: Int,
    val icon: PixelHudIconKind,
    val testTag: String
) {
    OVERVIEW(R.string.profile_nav_overview, PixelHudIconKind.DRAGON_CREST, "profile_tab_overview"),
    GAME_PROGRESS(R.string.profile_nav_progress, PixelHudIconKind.MAP, "profile_tab_progress"),
    STATISTICS(R.string.profile_nav_statistics, PixelHudIconKind.STATS, "profile_tab_statistics"),
    ACHIEVEMENTS(R.string.profile_nav_achievements, PixelHudIconKind.MODE_RANK, "profile_tab_achievements")
}

@Composable
fun PlayerProfilePage(
    stats: PlayerProfileStats,
    levels: List<GameLevel>,
    unlockedLevelIds: Set<String>,
    selectedLevelId: String,
    bestStarsByLevel: Map<String, Int>,
    onClose: () -> Unit,
    playerName: String = "",
    walletCoins: Int = 0,
    walletGems: Int = 0,
    onDragonDragStart: () -> Unit = {},
    onDragonDrag: (Float) -> Unit = {},
    onDragonDragEnd: () -> Unit = {},
    achievements: List<AchievementViewModel> = emptyList(),
    leaderboardEntries: List<LeaderboardEntryViewModel> = emptyList(),
    onClaimAchievement: (String) -> Unit = {},
    onRefreshLeaderboard: (String) -> Unit = {},
    currentUserId: String = "",
    onInspectPlayerProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(ProfileSection.OVERVIEW) }

    BackHandler {
        onClose()
    }

    val totalLevels = levels.size.coerceAtLeast(1)
    val completedLevelsCount = levels.count { (bestStarsByLevel[it.config.id] ?: 0) > 0 }
    val selectedIndex = levels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)
    val selectedLevel = levels.getOrNull(selectedIndex) ?: levels.first()
    val selectedLevelNumber = selectedIndex + 1

    val highestUnlockedIndex = levels.indexOfLast { it.config.id in unlockedLevelIds }.coerceAtLeast(0)
    val highestUnlockedLevel = levels.getOrNull(highestUnlockedIndex) ?: selectedLevel
    val highestUnlockedNumber = highestUnlockedIndex + 1

    val earnedStars = levels.sumOf { (bestStarsByLevel[it.config.id] ?: 0).coerceIn(0, 3) }
    val maxStars = totalLevels * 3
    val completionPercent = ((completedLevelsCount * 100f) / totalLevels.toFloat()).toInt().coerceIn(0, 100)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("player_profile_page")
    ) {
        // Directional subtle vignette keeps left nav & right panel clear while framing the 3D Dragon
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0x52070910),
                        0.26f to Color(0x14070910),
                        0.45f to Color(0x22070910),
                        0.60f to Color(0x88070910),
                        1.0f to Color(0xBF070910)
                    )
                )
        )

        // Open stage turntable drag area for 360° Dragon rotation
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { onDragonDragStart() },
                        onDragEnd = { onDragonDragEnd() },
                        onDragCancel = { onDragonDragEnd() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val w = size.width.coerceAtLeast(1).toFloat()
                            val deltaYaw = (dragAmount / w) * (PI.toFloat() * 2.25f)
                            onDragonDrag(deltaYaw)
                        }
                    )
                }
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val vpW = maxWidth
            val vpH = maxHeight

            val leftNavW = (vpW * 0.20f).coerceIn(134.dp, 168.dp)
            val rightPanelW = (vpW * 0.535f).coerceIn(330.dp, 476.dp)
                .coerceAtMost((vpW - leftNavW - 36.dp).coerceAtLeast(280.dp))

            val navTouchH = ((vpH - 80.dp) / 4f).coerceIn(48.dp, 54.dp)
            val navVisualH = (navTouchH - 8.dp).coerceIn(38.dp, 44.dp)

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT SIDE: Sleek Vertical Navigation Menu matching Lobby Style
                Box(
                    modifier = Modifier
                        .width(leftNavW)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    ProfileLeftNav(
                        btnWidth = leftNavW,
                        visualHeight = navVisualH,
                        touchHeight = navTouchH,
                        activeSection = activeSection,
                        onSelectSection = { activeSection = it }
                    )
                }

                // CENTER OPEN STAGE: Live 3D Dragon Showcase
                Spacer(modifier = Modifier.weight(1f))

                // RIGHT SIDE: Integrated Header + Structured Profile Content Panel
                Column(
                    modifier = Modifier
                        .width(rightPanelW)
                        .fillMaxHeight()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassTop,
                            bottomColor = UiGlassBottom,
                            borderColor = UiBorderGoldSoft,
                            borderWidth = 1.dp
                        )
                        .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp)
                        .testTag("profile_right_panel")
                ) {
                    // A. INTEGRATED PROFILE HEADER (Title Left + Sleek Close X Right)
                    ProfilePanelHeader(onClose = onClose)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ProfileDividerColor)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Section Switcher inside Right Panel
                    AnimatedContent(
                        targetState = activeSection,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 20 })
                                .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 24 })
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        label = "profile_section_transition"
                    ) { section ->
                        when (section) {
                            ProfileSection.OVERVIEW -> ProfileOverviewContent(
                                stats = stats,
                                playerName = playerName,
                                walletCoins = walletCoins,
                                completedLevels = completedLevelsCount,
                                totalLevels = totalLevels,
                                selectedLevelNumber = selectedLevelNumber,
                                selectedLevelName = selectedLevel.config.name,
                                completionPercent = completionPercent
                            )
                            ProfileSection.GAME_PROGRESS -> ProfileProgressContent(
                                levels = levels,
                                unlockedLevelIds = unlockedLevelIds,
                                bestStarsByLevel = bestStarsByLevel,
                                selectedLevelNumber = selectedLevelNumber,
                                highestUnlockedNumber = highestUnlockedNumber,
                                highestUnlockedName = highestUnlockedLevel.config.name,
                                completedLevels = completedLevelsCount,
                                totalLevels = totalLevels,
                                earnedStars = earnedStars,
                                maxStars = maxStars,
                                completionPercent = completionPercent
                            )
                            ProfileSection.STATISTICS -> ProfileStatisticsContent(
                                stats = stats,
                                completedLevels = completedLevelsCount,
                                totalLevels = totalLevels
                            )
                            ProfileSection.ACHIEVEMENTS -> ProfileAchievementsContent(
                                achievements = achievements,
                                leaderboardEntries = leaderboardEntries,
                                onClaimAchievement = onClaimAchievement,
                                onRefreshLeaderboard = onRefreshLeaderboard,
                                currentUserId = currentUserId,
                                onInspectPlayerProfile = onInspectPlayerProfile
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfilePanelHeader(onClose: () -> Unit) {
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
                    .height(14.dp)
                    .background(DragonGold)
            )
            Text(
                text = stringResource(R.string.profile_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    letterSpacing = 1.0.sp
                ),
                color = DragonGold,
                maxLines = 1,
                softWrap = false
            )
        }

        DragonCloseIconButton(
            onClick = onClose,
            visualSize = 32.dp,
            iconSize = 13.dp,
            contentAlignment = Alignment.CenterEnd,
            contentDesc = stringResource(R.string.profile_close),
            tag = "profile_close_button"
        )
    }
}

@Composable
private fun ProfileLeftNav(
    btnWidth: Dp,
    visualHeight: Dp,
    touchHeight: Dp,
    activeSection: ProfileSection,
    onSelectSection: (ProfileSection) -> Unit
) {
    val iconSize = 17.dp
    val labelSize = (btnWidth.value * 0.072f).coerceIn(10.5f, 12.2f).sp

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.Start
    ) {
        ProfileSection.entries.forEach { section ->
            ProfileNavButton(
                label = stringResource(section.labelRes),
                icon = section.icon,
                selected = activeSection == section,
                btnWidth = btnWidth,
                visualHeight = visualHeight,
                touchHeight = touchHeight,
                iconSize = iconSize,
                labelSize = labelSize,
                tag = section.testTag,
                onClick = { onSelectSection(section) }
            )
        }
    }
}

@Composable
private fun ProfileNavButton(
    label: String,
    icon: PixelHudIconKind,
    selected: Boolean,
    btnWidth: Dp,
    visualHeight: Dp,
    touchHeight: Dp,
    iconSize: Dp,
    labelSize: TextUnit,
    tag: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlighted = selected || pressed

    val stripShape = if (selected) CutCornerShape(bottomEnd = 7.dp) else RectangleShape

    Box(
        modifier = Modifier
            .width(btnWidth)
            .height(touchHeight)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .testTag(tag),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .width(btnWidth)
                .height(visualHeight)
                .clip(stripShape)
                .background(
                    brush = if (selected) {
                        Brush.horizontalGradient(
                            0.0f to UiGoldLight,
                            0.65f to UiGoldMid,
                            1.0f to UiGoldDeep
                        )
                    } else {
                        Brush.horizontalGradient(
                            0.0f to if (pressed) Color(0xEB232C42) else Color(0xC2101521),
                            0.72f to if (pressed) Color(0xCC1D2538) else Color(0x8F131926),
                            1.0f to if (pressed) Color(0x70192032) else Color(0x30131926)
                        )
                    }
                )
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val rimBrush = if (selected) {
                        Brush.horizontalGradient(listOf(Color(0xCCFFF4B8), Color(0x99FFF4B8)))
                    } else {
                        Brush.horizontalGradient(
                            0.0f to if (highlighted) UiBorderGold else Color(0x38FFFFFF),
                            0.8f to if (highlighted) UiBorderGoldSoft else Color(0x16FFFFFF),
                            1.0f to Color.Transparent
                        )
                    }
                    drawLine(
                        brush = rimBrush,
                        start = Offset(0f, 0.5.dp.toPx()),
                        end = Offset(w, 0.5.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )
                    drawLine(
                        brush = rimBrush,
                        start = Offset(0f, h - 0.5.dp.toPx()),
                        end = Offset(if (selected) w - 7.dp.toPx() else w, h - 0.5.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            if (!selected) {
                Box(
                    modifier = Modifier
                        .width(if (pressed) 3.5.dp else 2.5.dp)
                        .fillMaxHeight()
                        .background(if (pressed) DragonGold else Color(0x75B89B50))
                )
                Spacer(modifier = Modifier.width(10.dp))
            } else {
                Spacer(modifier = Modifier.width(12.dp))
            }
            PixelHudIcon(
                kind = icon,
                tint = if (selected) UiTextOnGold else if (pressed) DragonGold else UiTextPrimary,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = labelSize,
                    lineHeight = labelSize * 1.1f,
                    letterSpacing = 0.55.sp,
                    shadow = null
                ),
                color = if (selected) UiTextOnGold else if (pressed) DragonGold else UiTextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProfileOverviewContent(
    stats: PlayerProfileStats,
    playerName: String,
    walletCoins: Int,
    completedLevels: Int,
    totalLevels: Int,
    selectedLevelNumber: Int,
    selectedLevelName: String,
    completionPercent: Int
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compactMode = maxHeight < 260.dp
        val bodyContent: @Composable () -> Unit = {
            // B. PLAYER IDENTITY SECTION
            PlayerIdentityRow(stats = stats, playerName = playerName, walletCoins = walletCoins)

            // C. ACCOUNT XP SECTION
            AccountXpSection(stats = stats)

            // D. PLAYER STATISTICS SECTION (Balanced 2x2 Grid)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = stringResource(R.string.profile_player_statistics_title))
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverviewStatCard(
                            icon = PixelHudIconKind.CLOCK,
                            iconTint = UiTextSecondary,
                            label = stringResource(R.string.profile_stat_play_time),
                            value = formatProfileDuration(stats.totalPlayTimeSeconds),
                            modifier = Modifier.weight(1f),
                            tag = "overview_stat_playtime"
                        )
                        OverviewStatCard(
                            icon = PixelHudIconKind.STAR_FULL,
                            iconTint = DragonGold,
                            label = stringResource(R.string.profile_stat_levels_completed),
                            value = "$completedLevels / $totalLevels",
                            modifier = Modifier.weight(1f),
                            tag = "overview_stat_levels_completed"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverviewStatCard(
                            icon = PixelHudIconKind.COIN,
                            iconTint = DragonGold,
                            label = stringResource(R.string.profile_stat_coins_collected),
                            value = "${stats.totalCoinsCollected}",
                            modifier = Modifier.weight(1f),
                            tag = "overview_stat_coins"
                        )
                        OverviewStatCard(
                            icon = PixelHudIconKind.FLAME,
                            iconTint = DragonCrimson,
                            label = stringResource(R.string.profile_stat_enemies_defeated),
                            value = "${stats.totalEnemiesDefeated}",
                            modifier = Modifier.weight(1f),
                            tag = "overview_stat_enemies"
                        )
                    }
                }
            }

            // E. GAME PROGRESS SECTION
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = stringResource(R.string.profile_nav_progress))
                GameProgressSummaryCard(
                    selectedLevelNumber = selectedLevelNumber,
                    selectedLevelName = selectedLevelName,
                    completedLevels = completedLevels,
                    totalLevels = totalLevels,
                    completionPercent = completionPercent
                )
            }
        }

        if (compactMode) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bodyContent()
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                bodyContent()
            }
        }
    }
}

@Composable
private fun PlayerIdentityRow(
    stats: PlayerProfileStats,
    playerName: String,
    walletCoins: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_identity_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left: Crisp Framed Avatar
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(DragonCompactShape)
                .background(UiGlassInset)
                .border(width = 1.dp, color = UiBorderGold, shape = DragonCompactShape),
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = PixelHudIconKind.DRAGON_CREST,
                tint = DragonCrimson,
                modifier = Modifier.size(28.dp)
            )
        }

        // Right: Player Name, Player ID, Coin Balance Pill, and Account Level Pill
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = playerName.ifBlank { stringResource(R.string.lobby_player_name) },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 16.sp,
                        letterSpacing = 0.45.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("profile_player_name_text")
                )
                Text(
                    text = stringResource(R.string.profile_uid_format, stats.playerId),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        lineHeight = 12.sp,
                        shadow = null
                    ),
                    color = UiTextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val coinBalanceLabel = stringResource(R.string.profile_coin_balance)
                Row(
                    modifier = Modifier
                        .clip(DragonCompactShape)
                        .background(Color(0xD91A160B))
                        .border(0.9.dp, DragonGold.copy(alpha = 0.65f), DragonCompactShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .semantics { contentDescription = "$coinBalanceLabel: $walletCoins" }
                        .testTag("profile_wallet_coins"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.COIN,
                        tint = DragonGold,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = walletCoins.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.3.sp,
                            shadow = null
                        ),
                        color = DragonGold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(DragonCompactShape)
                        .background(Color(0xD90E1A14))
                        .border(0.9.dp, McXpGreen.copy(alpha = 0.65f), DragonCompactShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "LV. ${stats.accountLevel}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.4.sp,
                            shadow = null
                        ),
                        color = McXpGreen,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountXpSection(stats: PlayerProfileStats) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = Color(0xA8111723),
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("profile_xp_section"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.mode_rank_xp_title),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    shadow = null
                ),
                color = UiTextSecondary,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.profile_xp_progress_format,
                        stats.currentXp,
                        stats.nextLevelXp
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        lineHeight = 12.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary,
                    maxLines = 1
                )
                Text(
                    text = stringResource(
                        R.string.profile_xp_next_level_format,
                        stats.xpRemainingToNextLevel,
                        stats.accountLevel + 1
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        shadow = null
                    ),
                    color = DragonGold,
                    maxLines = 1
                )
            }
        }

        MinecraftXpBar(
            progress = stats.xpProgress,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .testTag("profile_xp_bar")
        )
    }
}

@Composable
private fun OverviewStatCard(
    icon: PixelHudIconKind,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tag: String
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = Color(0xA8111723),
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(DragonCompactShape)
                .background(iconTint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = icon,
                tint = iconTint,
                modifier = Modifier.size(15.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 8.8.sp,
                    lineHeight = 10.sp,
                    letterSpacing = 0.35.sp,
                    shadow = null
                ),
                color = UiTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    lineHeight = 14.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GameProgressSummaryCard(
    selectedLevelNumber: Int,
    selectedLevelName: String,
    completedLevels: Int,
    totalLevels: Int,
    completionPercent: Int
) {
    val progressRatio = (completedLevels.toFloat() / totalLevels.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = Color(0xA8111723),
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("overview_game_progress_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LEVEL $selectedLevelNumber • ${selectedLevelName.uppercase()}",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    lineHeight = 12.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$completedLevels / $totalLevels CLEARED ($completionPercent%)",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    shadow = null
                ),
                color = DragonGold,
                maxLines = 1,
                softWrap = false
            )
        }

        ProfileProgressBar(
            progress = progressRatio,
            fillColor = UiGoldLight,
            fillShadeColor = UiGoldDeep,
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
        )
    }
}

@Composable
private fun ProfileProgressContent(
    levels: List<GameLevel>,
    unlockedLevelIds: Set<String>,
    bestStarsByLevel: Map<String, Int>,
    selectedLevelNumber: Int,
    highestUnlockedNumber: Int,
    highestUnlockedName: String,
    completedLevels: Int,
    totalLevels: Int,
    earnedStars: Int,
    maxStars: Int,
    completionPercent: Int
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeaderRow(
            title = stringResource(R.string.profile_nav_progress),
            subtitle = "$completedLevels / $totalLevels ($completionPercent%)"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassCard,
                    bottomColor = Color(0xA8111723),
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.8.dp
                )
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.profile_stat_overall_progress),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary
                )
                Text(
                    text = "$completionPercent%  •  $earnedStars / $maxStars STARS",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        shadow = null
                    ),
                    color = DragonGold
                )
            }
            ProfileProgressBar(
                progress = (completedLevels.toFloat() / totalLevels.toFloat()).coerceIn(0f, 1f),
                fillColor = UiGoldLight,
                fillShadeColor = UiGoldDeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverviewStatCard(
                icon = PixelHudIconKind.MAP,
                iconTint = DragonGold,
                label = stringResource(R.string.profile_stat_current_level),
                value = "LV $selectedLevelNumber",
                modifier = Modifier.weight(1f),
                tag = "progress_current_level"
            )
            OverviewStatCard(
                icon = PixelHudIconKind.PLAY,
                iconTint = McXpGreen,
                label = stringResource(R.string.profile_progress_highest_unlocked),
                value = "LV $highestUnlockedNumber • ${highestUnlockedName.uppercase()}",
                modifier = Modifier.weight(1f),
                tag = "progress_highest_unlocked"
            )
        }

        SectionLabel(text = stringResource(R.string.profile_progress_stage_roster))

        levels.forEachIndexed { idx, level ->
            val levelNum = idx + 1
            val unlocked = level.config.id in unlockedLevelIds
            val stars = (bestStarsByLevel[level.config.id] ?: 0).coerceIn(0, 3)
            val cleared = stars > 0

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassCard,
                        bottomColor = Color(0xA8111723),
                        borderColor = if (cleared) McEmeraldInner.copy(alpha = 0.7f) else if (unlocked) UiBorderGoldSoft else UiBorderMuted,
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "#$levelNum",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, shadow = null),
                        color = if (cleared) McXpGreen else DragonGold
                    )
                    Column {
                        Text(
                            text = level.config.name.uppercase(),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                shadow = null
                            ),
                            color = UiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "PAR ${level.config.parTimeSeconds}S",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 9.5.sp,
                                shadow = null
                            ),
                            color = UiTextSecondary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (s in 1..3) {
                            PixelHudIcon(
                                kind = if (s <= stars) PixelHudIconKind.STAR_FULL else PixelHudIconKind.STAR_EMPTY,
                                tint = if (s <= stars) DragonGold else McSlateInner,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Text(
                        text = when {
                            cleared -> stringResource(R.string.mode_level_cleared)
                            unlocked -> stringResource(R.string.mode_level_unlocked)
                            else -> stringResource(R.string.mode_level_locked)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = null
                        ),
                        color = if (cleared) McXpGreen else if (unlocked) DragonGold else UiTextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileStatisticsContent(
    stats: PlayerProfileStats,
    completedLevels: Int,
    totalLevels: Int
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        SectionHeaderRow(
            title = stringResource(R.string.profile_nav_statistics),
            subtitle = stringResource(R.string.profile_stat_level_clears) + ": ${stats.totalLevelClears}"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverviewStatCard(
                icon = PixelHudIconKind.CLOCK,
                iconTint = UiTextSecondary,
                label = stringResource(R.string.profile_stat_play_time),
                value = formatProfileDuration(stats.totalPlayTimeSeconds),
                modifier = Modifier.weight(1f),
                tag = "stats_play_time"
            )
            OverviewStatCard(
                icon = PixelHudIconKind.COIN,
                iconTint = DragonGold,
                label = stringResource(R.string.profile_stat_coins_collected),
                value = "${stats.totalCoinsCollected}",
                modifier = Modifier.weight(1f),
                tag = "stats_coins"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverviewStatCard(
                icon = PixelHudIconKind.FLAME,
                iconTint = DragonCrimson,
                label = stringResource(R.string.profile_stat_enemies_defeated),
                value = "${stats.totalEnemiesDefeated}",
                modifier = Modifier.weight(1f),
                tag = "stats_enemies"
            )
            OverviewStatCard(
                icon = PixelHudIconKind.STAR_FULL,
                iconTint = McXpGreen,
                label = stringResource(R.string.profile_stat_levels_completed),
                value = "$completedLevels / $totalLevels",
                modifier = Modifier.weight(1f),
                tag = "stats_levels"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverviewStatCard(
                icon = PixelHudIconKind.INVENTORY,
                iconTint = DragonAmber,
                label = stringResource(R.string.profile_stat_crates_burned),
                value = "${stats.totalCratesBurned}",
                modifier = Modifier.weight(1f),
                tag = "stats_crates"
            )
            OverviewStatCard(
                icon = PixelHudIconKind.FLAME,
                iconTint = DragonGold,
                label = stringResource(R.string.profile_stat_braziers_lit),
                value = "${stats.totalBraziersLit}",
                modifier = Modifier.weight(1f),
                tag = "stats_braziers"
            )
        }

        Text(
            text = stringResource(R.string.profile_stats_session_note),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                shadow = null
            ),
            color = UiTextSecondary
        )
    }
}

@Composable
private fun ProfileAchievementsContent(
    achievements: List<AchievementViewModel> = emptyList(),
    leaderboardEntries: List<LeaderboardEntryViewModel> = emptyList(),
    onClaimAchievement: (String) -> Unit = {},
    onRefreshLeaderboard: (String) -> Unit = {},
    currentUserId: String = "",
    onInspectPlayerProfile: (String) -> Unit = {}
) {
    if (achievements.isEmpty() && leaderboardEntries.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeaderRow(
                title = stringResource(R.string.profile_nav_achievements),
                subtitle = stringResource(R.string.profile_achievements_coming_soon)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassCard,
                        bottomColor = Color(0xA8111723),
                        borderColor = UiBorderGoldSoft,
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 14.dp, vertical = 16.dp)
                    .testTag("profile_achievements_placeholder"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.LOCK,
                    tint = DragonGold,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.profile_achievements_empty_title),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 11.5.sp,
                        letterSpacing = 0.6.sp,
                        shadow = null
                    ),
                    color = DragonGold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.profile_achievements_empty_body),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        shadow = null
                    ),
                    color = UiTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    var showLeaderboard by remember { mutableStateOf(false) }
    var activeBoardId by remember { mutableStateOf("lb_total_xp") }
    val unlockedCount = achievements.count { it.unlocked }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("profile_achievements_content"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DragonTacticalButton(
                label = "ACHIEVEMENTS ($unlockedCount/${achievements.size})",
                fontSize = 10.sp,
                textColor = if (!showLeaderboard) DragonGold else UiTextSecondary,
                borderColor = if (!showLeaderboard) DragonGold else UiBorderSubtle,
                onClick = { showLeaderboard = false },
                tag = "profile_subtab_achievements",
                modifier = Modifier.weight(1f).height(48.dp)
            )
            DragonTacticalButton(
                label = "LEADERBOARD",
                fontSize = 10.sp,
                textColor = if (showLeaderboard) DragonGold else UiTextSecondary,
                borderColor = if (showLeaderboard) DragonGold else UiBorderSubtle,
                onClick = {
                    showLeaderboard = true
                    onRefreshLeaderboard(activeBoardId)
                },
                tag = "profile_subtab_leaderboard",
                modifier = Modifier.weight(1f).height(48.dp)
            )
        }

        if (!showLeaderboard) {
            achievements.forEach { ach ->
                val target = ach.targetValue.coerceAtLeast(1)
                val ratio = (ach.progressValue.toFloat() / target.toFloat()).coerceIn(0f, 1f)
                val canClaim = ach.unlocked && !ach.rewardClaimed
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassCard,
                            bottomColor = Color(0xA8111723),
                            borderColor = if (canClaim) DragonGold else if (ach.rewardClaimed) McXpGreen.copy(alpha = 0.7f) else UiBorderSubtle,
                            borderWidth = 0.9.dp
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("achievement_card_${ach.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = ach.title.uppercase(),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, shadow = null),
                            color = if (ach.unlocked) DragonGold else UiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = ach.description,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 10.sp, shadow = null),
                            color = UiTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        ProfileProgressBar(
                            progress = ratio,
                            fillColor = if (ach.unlocked) McXpGreen else UiGoldLight,
                            modifier = Modifier.fillMaxWidth().height(5.dp)
                        )
                        Text(
                            text = "${ach.progressValue}/$target • +${ach.rewardCoins}C  +${ach.rewardGems}G  +${ach.rewardXp}XP",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, shadow = null),
                            color = UiTextMuted
                        )
                    }

                    DragonTacticalButton(
                        label = when {
                            ach.rewardClaimed -> "CLAIMED"
                            canClaim -> "CLAIM"
                            else -> "LOCKED"
                        },
                        fontSize = 9.5.sp,
                        textColor = when {
                            ach.rewardClaimed -> McXpGreen
                            canClaim -> DragonGold
                            else -> UiTextMuted
                        },
                        borderColor = when {
                            ach.rewardClaimed -> McXpGreen
                            canClaim -> DragonGold
                            else -> UiBorderSubtle
                        },
                        onClick = { if (canClaim) onClaimAchievement(ach.id) },
                        tag = "achievement_claim_${ach.id}",
                        modifier = Modifier.width(86.dp).height(48.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "lb_total_xp" to "TOTAL XP",
                    "lb_best_clear" to "STAGES",
                    "lb_coins" to "COINS"
                ).forEach { (boardId, title) ->
                    DragonTacticalButton(
                        label = title,
                        fontSize = 9.5.sp,
                        textColor = if (activeBoardId == boardId) DragonGold else UiTextSecondary,
                        borderColor = if (activeBoardId == boardId) DragonGold else UiBorderSubtle,
                        onClick = {
                            activeBoardId = boardId
                            onRefreshLeaderboard(boardId)
                        },
                        tag = "leaderboard_board_$boardId",
                        modifier = Modifier.weight(1f).height(48.dp)
                    )
                }
            }

            if (leaderboardEntries.isEmpty()) {
                Text(
                    text = "No leaderboard records synced yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = UiTextSecondary
                )
            } else {
                leaderboardEntries.forEach { entry ->
                    val canInspect = entry.userId.isNotBlank() &&
                        entry.userId != "local" &&
                        entry.userId != currentUserId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = UiGlassCard,
                                bottomColor = Color(0xA8111723),
                                borderColor = if (entry.rank <= 3) UiBorderGoldSoft else UiBorderSubtle,
                                borderWidth = 0.8.dp
                            )
                            .let { baseMod ->
                                if (canInspect) {
                                    baseMod
                                        .clickable { onInspectPlayerProfile(entry.userId) }
                                        .testTag("leaderboard_player_row_${entry.userId}")
                                } else {
                                    baseMod.testTag("leaderboard_player_row_${entry.userId}")
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "#${entry.rank}",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, shadow = null),
                                color = if (entry.rank == 1) DragonGold else UiTextSecondary
                            )
                            Column {
                                Text(
                                    text = entry.username,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, shadow = null),
                                    color = UiTextPrimary
                                )
                                Text(
                                    text = "UID ${entry.playerUid}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, shadow = null),
                                    color = UiTextMuted
                                )
                            }
                        }
                        Text(
                            text = entry.score.toString(),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, shadow = null),
                            color = DragonGold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(11.dp)
                .background(DragonGold)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.7.sp,
                shadow = null
            ),
            color = DragonGold,
            maxLines = 1
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionLabel(text = title)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                shadow = null
            ),
            color = UiTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileProgressBar(
    progress: Float,
    fillColor: Color = McXpGreen,
    fillShadeColor: Color = com.dragonking.android.ui.theme.McXpGreenShade,
    modifier: Modifier = Modifier
) {
    DragonSegmentedProgressBar(
        progress = progress,
        fillColor = fillColor,
        fillShadeColor = fillShadeColor,
        segments = 0,
        modifier = modifier
    )
}

internal fun formatProfileDuration(totalSeconds: Float): String {
    val clamped = totalSeconds.toInt().coerceAtLeast(0)
    val hours = clamped / 3600
    val mins = (clamped % 3600) / 60
    val secs = clamped % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
