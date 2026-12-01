package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.progression.CharacterDefinition
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import kotlin.math.PI

@Composable
fun CharactersPage(
    progression: PlayerProgressionState,
    characters: List<CharacterDefinition> = PlayerCatalog.allCharacters,
    onEquipCharacter: (String) -> Unit,
    onClose: () -> Unit,
    onDragonDragStart: () -> Unit = {},
    onDragonDrag: (Float) -> Unit = {},
    onDragonDragEnd: () -> Unit = {},
    graphicsSettings: GraphicsSettingsState = GraphicsSettingsState(),
    modifier: Modifier = Modifier
) {
    var selectedCharacterId by remember(progression.equippedCharacterId) {
        mutableStateOf(progression.equippedCharacterId)
    }
    var upgradeUnavailableNotice by remember { mutableStateOf(false) }

    BackHandler { onClose() }

    val selectedCharacter = characters.firstOrNull { it.id == selectedCharacterId }
        ?: characters.first()
    val currentLevel = progression.characterLevel(selectedCharacter.id)
    val currentStats = selectedCharacter.statsForLevel(currentLevel)
    val isEquipped = progression.equippedCharacterId == selectedCharacter.id

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("characters_page")
    ) {
        // Subtle directional vignette framing the live 3D Dragon stage in the center
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0x99070910),
                        0.28f to Color(0x28070910),
                        0.48f to Color(0x0E070910),
                        0.66f to Color(0x66070910),
                        1.0f to Color(0xCC070910)
                    )
                )
        )

        // Full-stage 360-degree turntable drag for the live 3D Red Dragon preview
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
                .testTag("characters_dragon_rotate_area")
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val vpW = maxWidth
            val leftGridWidth = (vpW * 0.27f).coerceIn(196.dp, 260.dp)
            val rightDetailsWidth = (vpW * 0.36f).coerceIn(260.dp, 344.dp)

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT SIDE: 2-Column 16:9 Character Selection Grid
                Column(
                    modifier = Modifier
                        .width(leftGridWidth)
                        .fillMaxHeight()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassTop,
                            bottomColor = UiGlassBottom,
                            borderColor = UiBorderGoldSoft,
                            borderWidth = 1.dp
                        )
                        .testTag("characters_selection_panel")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PixelHudIcon(
                            kind = PixelHudIconKind.CHARACTERS,
                            tint = DragonGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.characters_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                letterSpacing = 0.9.sp
                            ),
                            color = DragonGold,
                            maxLines = 1
                        )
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
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        characters.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { charDef ->
                                    CharacterSelectionCard(
                                        character = charDef,
                                        selected = charDef.id == selectedCharacter.id,
                                        equipped = charDef.id == progression.equippedCharacterId,
                                        graphicsSettings = graphicsSettings,
                                        onClick = {
                                            selectedCharacterId = charDef.id
                                            upgradeUnavailableNotice = false
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // CENTER: Unobstructed 3D Dragon Preview Stage
                Spacer(modifier = Modifier.weight(1f))

                // FAR-RIGHT: Clean Character Stats, Skills, Upgrade & Equip CTA
                Column(
                    modifier = Modifier
                        .width(rightDetailsWidth)
                        .fillMaxHeight()
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassTop,
                            bottomColor = UiGlassBottom,
                            borderColor = UiBorderGoldSoft,
                            borderWidth = 1.dp
                        )
                        .testTag("characters_details_panel")
                ) {
                    // Header matched cleanly to Left Panel 48dp height
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = selectedCharacter.name.uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = UiTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("character_detail_name")
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RectangleShape)
                                    .background(Color(0xD90E1A14))
                                    .border(0.8.dp, McXpGreen.copy(alpha = 0.65f), RectangleShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "LV. $currentLevel",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.4.sp,
                                        shadow = null
                                    ),
                                    color = McXpGreen,
                                    maxLines = 1,
                                    modifier = Modifier.testTag("character_detail_level")
                                )
                            }
                        }

                        DragonCloseIconButton(
                            onClick = onClose,
                            visualSize = 32.dp,
                            iconSize = 13.dp,
                            contentDesc = stringResource(R.string.characters_close),
                            tag = "characters_close_button"
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x40D8B154))
                    )

                    // Compact, Perfectly Aligned Details Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // A. 4-Column Stat Strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CharacterStatTile(
                                label = "HP",
                                value = "${currentStats.maxHearts}",
                                accentColor = DragonCrimson,
                                modifier = Modifier.weight(1f)
                            )
                            CharacterStatTile(
                                label = "POWER",
                                value = "${currentStats.powerPercent}%",
                                accentColor = DragonAmber,
                                modifier = Modifier.weight(1f)
                            )
                            CharacterStatTile(
                                label = "SPEED",
                                value = "${currentStats.moveSpeed}",
                                accentColor = McXpGreen,
                                modifier = Modifier.weight(1f)
                            )
                            CharacterStatTile(
                                label = "JUMPS",
                                value = "${currentStats.jumpCharges}",
                                accentColor = DragonGold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // B. Concise Skills List (Max 3 Slots)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.characters_skills_header,
                                    selectedCharacter.skills.count { it.isUnlockedAt(currentLevel) },
                                    selectedCharacter.skills.size
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.7.sp,
                                    shadow = null
                                ),
                                color = DragonGold,
                                maxLines = 1
                            )

                            selectedCharacter.skills.forEach { skill ->
                                CharacterSkillRow(
                                    skillName = skill.name,
                                    unlockLevel = skill.unlockLevel,
                                    unlocked = skill.isUnlockedAt(currentLevel)
                                )
                            }
                        }

                        // C. Sleek Single-Row Upgrade Status
                        CharacterUpgradeRow(
                            currentLevel = currentLevel,
                            maxLevel = selectedCharacter.maxLevel,
                            showUnavailableNotice = upgradeUnavailableNotice,
                            onUpgradeAttempt = { upgradeUnavailableNotice = !upgradeUnavailableNotice }
                        )
                    }

                    // Bottom Equip CTA
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                    ) {
                        if (isEquipped) {
                            DragonTacticalButton(
                                label = stringResource(R.string.characters_equipped),
                                icon = PixelHudIconKind.CHECK,
                                iconTint = McXpGreen,
                                topColor = Color(0xEB182D21),
                                bottomColor = Color(0xEB101E17),
                                borderColor = UiEmeraldLight,
                                textColor = McXpGreen,
                                tag = "character_equip_button",
                                onClick = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        } else {
                            DragonGoldActionButton(
                                label = stringResource(R.string.characters_equip),
                                icon = PixelHudIconKind.CHECK,
                                fontSize = 13.sp,
                                tag = "character_equip_button",
                                onClick = { onEquipCharacter(selectedCharacter.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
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
private fun CharacterSelectionCard(
    character: CharacterDefinition,
    selected: Boolean,
    equipped: Boolean,
    graphicsSettings: GraphicsSettingsState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(80),
        label = "char_card_scale"
    )

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (selected) Color(0xEB2A344D) else Color(0xCC151B28),
                bottomColor = if (selected) Color(0xEB182032) else Color(0xD80D111A),
                borderColor = when {
                    selected -> DragonGold
                    equipped -> UiEmeraldLight.copy(alpha = 0.7f)
                    else -> UiBorderSubtle
                },
                borderWidth = if (selected) 1.4.dp else 0.9.dp
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .testTag("character_card_${character.id}")
    ) {
        RedDragonVoxelPortrait(
            graphicsSettings = graphicsSettings,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 14.dp, top = 2.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xE00A0D15))
                    )
                )
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(
                text = character.name.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.4.sp,
                    shadow = null
                ),
                color = if (selected) DragonGold else UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CharacterStatTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(48.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = UiGlassInset,
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                shadow = null
            ),
            color = accentColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 8.5.sp,
                letterSpacing = 0.4.sp,
                shadow = null
            ),
            color = UiTextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun CharacterSkillRow(
    skillName: String,
    unlockLevel: Int,
    unlocked: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (unlocked) Color(0xCC1A2538) else Color(0x99111520),
                bottomColor = Color(0xC80C1018),
                borderColor = if (unlocked) UiBorderGoldSoft else UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(
                    if (unlocked) Color(0x28FFB300) else Color(0x18FFFFFF),
                    RectangleShape
                )
                .border(
                    width = 0.8.dp,
                    color = if (unlocked) UiBorderGold else UiBorderSubtle,
                    shape = RectangleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = if (unlocked) PixelHudIconKind.FLAME else PixelHudIconKind.LOCK,
                tint = if (unlocked) DragonAmber else UiTextMuted,
                modifier = Modifier.size(12.dp)
            )
        }

        Text(
            text = skillName,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                shadow = null
            ),
            color = if (unlocked) UiTextPrimary else UiTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Text(
            text = if (unlocked) "ACTIVE" else "LV. $unlockLevel",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 0.4.sp,
                shadow = null
            ),
            color = if (unlocked) McXpGreen else UiTextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun CharacterUpgradeRow(
    currentLevel: Int,
    maxLevel: Int,
    showUnavailableNotice: Boolean,
    onUpgradeAttempt: () -> Unit
) {
    if (currentLevel < maxLevel) {
        val targetLevel = currentLevel + 1
        val buttonLabel = if (targetLevel == 2) {
            stringResource(R.string.characters_upgrade_lv2)
        } else {
            stringResource(R.string.characters_upgrade_lv3)
        }
        val statusLabel = if (showUnavailableNotice) {
            stringResource(R.string.characters_upgrade_unavailable_note).uppercase()
        } else {
            stringResource(R.string.characters_upgrade_unavailable_tag)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xCC1B212E),
                    bottomColor = Color(0xCC121620),
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.9.dp
                )
                .clickable(onClick = onUpgradeAttempt)
                .padding(horizontal = 12.dp)
                .testTag("character_upgrade_lv${targetLevel}_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.LOCK,
                    tint = UiTextMuted,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                        shadow = null
                    ),
                    color = UiTextSecondary,
                    maxLines = 1
                )
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    letterSpacing = 0.4.sp,
                    shadow = null
                ),
                color = DragonAmber,
                maxLines = 1,
                modifier = if (showUnavailableNotice) {
                    Modifier.testTag("character_upgrade_unavailable_note")
                } else {
                    Modifier
                }
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassCard,
                    bottomColor = UiGlassInset,
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.8.dp
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = stringResource(R.string.characters_max_level),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    shadow = null
                ),
                color = McXpGreen,
                maxLines = 1
            )
        }
    }
}
