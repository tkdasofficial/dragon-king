package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.graphics.Brush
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
import com.dragonking.android.progression.ActivityMetricType
import com.dragonking.android.progression.DailyLoginState
import com.dragonking.android.progression.DailyMissionState
import com.dragonking.android.progression.EventActivity
import com.dragonking.android.progression.EventsSectionTab
import com.dragonking.android.progression.GameReward
import com.dragonking.android.progression.NewsArticle
import com.dragonking.android.progression.NewsCategory
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

private val EventsActionWidth = 108.dp

@Composable
fun EventsPage(
    progression: PlayerProgressionState,
    dailyMissions: List<DailyMissionState>,
    dailyLoginState: DailyLoginState,
    onClaimDailyLogin: () -> Unit,
    onClaimDailyMission: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(EventsSectionTab.ACTIVITIES) }
    var selectedActivity by remember { mutableStateOf<EventActivity?>(null) }
    var selectedArticle by remember { mutableStateOf<NewsArticle?>(null) }

    BackHandler {
        when {
            selectedActivity != null -> selectedActivity = null
            selectedArticle != null -> selectedArticle = null
            else -> onClose()
        }
    }

    val hasClaimableDaily = !dailyLoginState.todayClaimed || dailyMissions.any { it.canClaim }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF2080B12))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("events_page")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
        ) {
            // Centered Symmetric Top Header (48dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(Color(0xEB0E131E))
                    .padding(start = 14.dp, end = 6.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.EVENTS,
                        tint = DragonGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.events_title),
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

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EventsSectionTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        val showDot = tab == EventsSectionTab.DAILY_EVENTS && hasClaimableDaily
                        EventsTopTabButton(
                            label = tab.title,
                            selected = selected,
                            showIndicatorDot = showDot,
                            tag = "events_tab_${tab.name.lowercase()}",
                            onClick = {
                                activeTab = tab
                                selectedActivity = null
                                selectedArticle = null
                            }
                        )
                    }
                }

                DragonCloseIconButton(
                    onClick = onClose,
                    visualSize = 32.dp,
                    iconSize = 13.dp,
                    contentDesc = stringResource(R.string.events_close),
                    tag = "events_close_button",
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0x40D8B154))
            )

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(14.dp),
                label = "events_tab_content"
            ) { tab ->
                when (tab) {
                    EventsSectionTab.ACTIVITIES -> ActivitiesSectionContent(
                        activities = PlayerCatalog.activities,
                        progression = progression,
                        onViewDetails = { selectedActivity = it }
                    )
                    EventsSectionTab.DAILY_EVENTS -> DailyEventsSectionContent(
                        dailyLoginState = dailyLoginState,
                        dailyMissions = dailyMissions,
                        onClaimDailyLogin = onClaimDailyLogin,
                        onClaimDailyMission = onClaimDailyMission
                    )
                    EventsSectionTab.NEWS -> {
                        val openArticle = selectedArticle
                        if (openArticle != null) {
                            NewsDetailView(
                                article = openArticle,
                                onBack = { selectedArticle = null }
                            )
                        } else {
                            NewsSectionContent(
                                articles = PlayerCatalog.newsArticles,
                                onReadMore = { selectedArticle = it }
                            )
                        }
                    }
                }
            }
        }

        selectedActivity?.let { activity ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xA607090F))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { selectedActivity = null }
                    ),
                contentAlignment = Alignment.Center
            ) {
                ActivityDetailDialog(
                    activity = activity,
                    progress = activityProgressValue(activity, progression),
                    onDismiss = { selectedActivity = null }
                )
            }
        }
    }
}

private fun activityProgressValue(
    activity: EventActivity,
    progression: PlayerProgressionState
): Int = when (activity.metricType) {
    ActivityMetricType.LEVEL_CLEARS -> progression.activityLevelClears
    ActivityMetricType.COINS_COLLECTED -> progression.activityCoinsCollected
    ActivityMetricType.ENEMIES_DEFEATED -> progression.activityEnemiesDefeated
}

@Composable
private fun EventsTopTabButton(
    label: String,
    selected: Boolean,
    showIndicatorDot: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = if (selected) Color(0xEB273452) else UiGlassCard,
                    bottomColor = if (selected) Color(0xEB182136) else UiGlassInset,
                    borderColor = if (selected) DragonGold else UiBorderSubtle,
                    borderWidth = if (selected) 1.1.dp else 0.8.dp
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                    shadow = null
                ),
                color = if (selected) DragonGold else UiTextSecondary,
                maxLines = 1
            )
            if (showIndicatorDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(McXpGreen, RectangleShape)
                )
            }
        }
    }
}

@Composable
private fun ActivitiesSectionContent(
    activities: List<EventActivity>,
    progression: PlayerProgressionState,
    onViewDetails: (EventActivity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("events_activities_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        activities.forEach { activity ->
            val current = activityProgressValue(activity, progression).coerceAtMost(activity.targetValue)
            val ratio = if (activity.targetValue <= 0) 0f else current.toFloat() / activity.targetValue.toFloat()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassCard,
                        bottomColor = UiGlassInset,
                        borderColor = UiBorderGoldSoft,
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF2B1C3D), Color(0xFF171126))
                            ),
                            RectangleShape
                        )
                        .border(0.9.dp, UiBorderGoldSoft, RectangleShape),
                    contentAlignment = Alignment.Center
                ) {
                    PixelHudIcon(
                        kind = when (activity.metricType) {
                            ActivityMetricType.LEVEL_CLEARS -> PixelHudIconKind.MAP
                            ActivityMetricType.COINS_COLLECTED -> PixelHudIconKind.COIN
                            ActivityMetricType.ENEMIES_DEFEATED -> PixelHudIconKind.FLAME
                        },
                        tint = DragonGold,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = activity.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                shadow = null
                            ),
                            color = UiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        RewardInlineRow(reward = activity.rewards)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DragonSegmentedProgressBar(
                            progress = ratio,
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                        )
                        Text(
                            text = "$current / ${activity.targetValue}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                shadow = null
                            ),
                            color = McXpGreen,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 38.dp)
                        )
                    }
                }

                DragonTacticalButton(
                    label = stringResource(R.string.events_view_details),
                    borderColor = UiBorderGoldSoft,
                    fontSize = 11.sp,
                    tag = "activity_details_${activity.id}",
                    onClick = { onViewDetails(activity) },
                    modifier = Modifier
                        .width(EventsActionWidth)
                        .height(48.dp)
                )
            }
        }
    }
}

@Composable
private fun ActivityDetailDialog(
    activity: EventActivity,
    progress: Int,
    onDismiss: () -> Unit
) {
    val clampedProgress = progress.coerceAtMost(activity.targetValue)
    Column(
        modifier = Modifier
            .widthIn(min = 320.dp, max = 460.dp)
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
            .testTag("activity_detail_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = activity.title.uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                shadow = null
            ),
            color = DragonGold
        )

        Text(
            text = activity.fullDetails,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.5.sp,
                shadow = null
            ),
            color = UiTextSecondary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassCard,
                    bottomColor = UiGlassInset,
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.8.dp
                )
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PROGRESS: $clampedProgress / ${activity.targetValue}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    shadow = null
                ),
                color = McXpGreen
            )
            RewardInlineRow(reward = activity.rewards)
        }

        DragonGoldActionButton(
            label = stringResource(R.string.action_close),
            fontSize = 12.sp,
            onClick = onDismiss,
            tag = "activity_detail_close",
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )
    }
}

@Composable
private fun DailyEventsSectionContent(
    dailyLoginState: DailyLoginState,
    dailyMissions: List<DailyMissionState>,
    onClaimDailyLogin: () -> Unit,
    onClaimDailyMission: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("events_daily_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Daily Login Reward Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xEB22283C),
                    bottomColor = UiGlassInset,
                    borderColor = if (!dailyLoginState.todayClaimed) DragonGold else UiBorderSubtle,
                    borderWidth = 1.dp
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("daily_login_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(0x28FFB300), RectangleShape)
                    .border(0.9.dp, UiBorderGold, RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.GIFT,
                    tint = DragonGold,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.events_daily_login_title, dailyLoginState.streakDay),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary,
                    maxLines = 1
                )
                RewardInlineRow(reward = dailyLoginState.todayReward)
            }

            if (!dailyLoginState.todayClaimed) {
                DragonGoldActionButton(
                    label = stringResource(R.string.events_claim),
                    fontSize = 11.sp,
                    tag = "daily_login_claim_button",
                    onClick = onClaimDailyLogin,
                    modifier = Modifier
                        .width(EventsActionWidth)
                        .height(48.dp)
                )
            } else {
                DisabledStatusButton(
                    label = stringResource(R.string.events_claimed),
                    tag = "daily_login_claim_button",
                    modifier = Modifier.width(EventsActionWidth)
                )
            }
        }

        Text(
            text = stringResource(R.string.events_daily_missions_header),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.7.sp,
                shadow = null
            ),
            color = DragonGold,
            modifier = Modifier.padding(top = 2.dp)
        )

        dailyMissions.forEach { mission ->
            val def = mission.definition
            val clamped = mission.progress.coerceAtMost(def.targetProgress)
            val ratio = if (def.targetProgress <= 0) 0f else clamped.toFloat() / def.targetProgress.toFloat()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassCard,
                        bottomColor = UiGlassInset,
                        borderColor = if (mission.canClaim) DragonGold else UiBorderSubtle,
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("daily_mission_${def.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = def.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                shadow = null
                            ),
                            color = UiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        RewardInlineRow(reward = def.reward)
                    }

                    Text(
                        text = def.objectiveDescription,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.5.sp,
                            shadow = null
                        ),
                        color = UiTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DragonSegmentedProgressBar(
                            progress = ratio,
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                        )
                        Text(
                            text = "$clamped/${def.targetProgress}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                shadow = null
                            ),
                            color = if (mission.isCompleted) McXpGreen else UiTextSecondary,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 34.dp)
                        )
                    }
                }

                when {
                    mission.claimed -> {
                        DisabledStatusButton(
                            label = stringResource(R.string.events_claimed),
                            tag = "claim_mission_${def.id}",
                            modifier = Modifier.width(EventsActionWidth)
                        )
                    }
                    mission.canClaim -> {
                        DragonGoldActionButton(
                            label = stringResource(R.string.events_claim),
                            fontSize = 11.sp,
                            tag = "claim_mission_${def.id}",
                            onClick = { onClaimDailyMission(def.id) },
                            modifier = Modifier
                                .width(EventsActionWidth)
                                .height(48.dp)
                        )
                    }
                    else -> {
                        DisabledStatusButton(
                            label = stringResource(R.string.events_in_progress),
                            tag = "claim_mission_${def.id}",
                            modifier = Modifier.width(EventsActionWidth)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsSectionContent(
    articles: List<NewsArticle>,
    onReadMore: (NewsArticle) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("events_news_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        articles.forEach { article ->
            val iconKind = when (article.category) {
                NewsCategory.GAME_UPDATES -> PixelHudIconKind.NEWS
                NewsCategory.NEW_FEATURES -> PixelHudIconKind.EVENTS
                NewsCategory.UPCOMING_EVENTS -> PixelHudIconKind.MAP
                NewsCategory.IMPORTANT_ANNOUNCEMENTS -> PixelHudIconKind.MAIL
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassCard,
                        bottomColor = UiGlassInset,
                        borderColor = UiBorderSubtle,
                        borderWidth = 0.9.dp
                    )
                    .clickable { onReadMore(article) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("news_item_${article.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF281D3E), Color(0xFF151926))
                            ),
                            RectangleShape
                        )
                        .border(0.8.dp, UiBorderGoldSoft, RectangleShape),
                    contentAlignment = Alignment.Center
                ) {
                    PixelHudIcon(
                        kind = iconKind,
                        tint = DragonGold,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = article.category.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.5.sp,
                            shadow = null
                        ),
                        color = DragonGold,
                        maxLines = 1
                    )
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            shadow = null
                        ),
                        color = UiTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = article.shortDescription,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 10.5.sp,
                            shadow = null
                        ),
                        color = UiTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DragonTacticalButton(
                    label = stringResource(R.string.events_read_more),
                    borderColor = UiBorderGoldSoft,
                    fontSize = 11.sp,
                    tag = "news_read_${article.id}",
                    onClick = { onReadMore(article) },
                    modifier = Modifier
                        .width(EventsActionWidth)
                        .height(48.dp)
                )
            }
        }
    }
}

@Composable
private fun NewsDetailView(
    article: NewsArticle,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = UiGlassInset,
                borderColor = UiBorderGoldSoft,
                borderWidth = 0.9.dp
            )
            .padding(14.dp)
            .testTag("news_detail_view"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = article.category.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.5.sp,
                        shadow = null
                    ),
                    color = DragonGold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        shadow = null
                    ),
                    color = UiTextPrimary
                )
            }

            DragonTacticalButton(
                label = stringResource(R.string.events_back_to_news),
                borderColor = UiBorderGoldSoft,
                fontSize = 11.sp,
                tag = "news_detail_back",
                onClick = onBack,
                modifier = Modifier
                    .width(EventsActionWidth)
                    .height(48.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(UiBorderSubtle)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = article.fullContent,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    shadow = null
                ),
                color = UiTextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RewardInlineRow(reward: GameReward) {
    FlowRow(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (reward.coins > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.COIN,
                    tint = DragonGold,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "+${reward.coins}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = DragonGold,
                    maxLines = 1
                )
            }
        }
        if (reward.gems > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.RED_HEX_GEM,
                    tint = DragonCrimson,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "+${reward.gems}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = DragonCrimson,
                    maxLines = 1
                )
            }
        }
        if (reward.itemLabel != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.FLAME,
                    tint = DragonAmber,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = reward.itemLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        shadow = null
                    ),
                    color = DragonAmber,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun DisabledStatusButton(
    label: String,
    tag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xCC242934),
                bottomColor = Color(0xCC171B24),
                borderColor = UiBorderSubtle,
                borderWidth = 0.9.dp
            )
            .padding(horizontal = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                letterSpacing = 0.4.sp,
                shadow = null
            ),
            color = UiTextMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
