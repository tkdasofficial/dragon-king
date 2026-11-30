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
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.progression.EquipmentSlot
import com.dragonking.android.progression.InventoryCategory
import com.dragonking.android.progression.InventoryItemType
import com.dragonking.android.progression.InventoryItemView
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

internal fun buildVisibleInventoryItems(
    progression: PlayerProgressionState,
    category: InventoryCategory
): List<InventoryItemView> {
    val activeChar = progression.equippedCharacterId
    return PlayerCatalog.allInventoryItems
        .mapNotNull { def ->
            val quantity = when (def.id) {
                PlayerCatalog.CURRENCY_COINS_ITEM_ID -> progression.wallet.coins
                PlayerCatalog.CURRENCY_GEMS_ITEM_ID -> progression.wallet.gems
                else -> if (def.id in progression.ownedItemIds) 1 else 0
            }
            val shouldShow = when (def.type) {
                InventoryItemType.CURRENCY -> true
                else -> quantity > 0
            }
            if (!shouldShow) return@mapNotNull null

            val equipped = when (def.slot) {
                EquipmentSlot.CHARACTER -> def.id == PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID &&
                    activeChar == PlayerCatalog.redDragonDefinition.id
                EquipmentSlot.SKIN_AURA -> def.id == progression.equippedCosmeticId
                EquipmentSlot.RELIC, EquipmentSlot.NONE -> false
            }

            InventoryItemView(
                definition = def,
                quantity = quantity,
                isEquipped = equipped,
                isCompatibleWithActiveCharacter = def.isCompatibleWith(activeChar)
            )
        }
        .filter { item ->
            category == InventoryCategory.ALL || item.definition.category == category
        }
}

@Composable
fun InventoryPage(
    progression: PlayerProgressionState,
    dragonModel: RedDragonModel,
    dragonYawRad: Float,
    animTime: Float,
    onEquipItem: (String) -> Unit,
    onUnequipItem: (String) -> Unit,
    onClose: () -> Unit,
    onDragonDragStart: () -> Unit = {},
    onDragonDrag: (Float) -> Unit = {},
    onDragonDragEnd: () -> Unit = {},
    graphicsSettings: GraphicsSettingsState = GraphicsSettingsState(),
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf(InventoryCategory.ALL) }
    val visibleItems = remember(progression, selectedCategory) {
        buildVisibleInventoryItems(progression, selectedCategory)
    }
    var selectedItemId by remember { mutableStateOf<String?>(PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID) }
    val selectedItem = visibleItems.firstOrNull { it.definition.id == selectedItemId }
        ?: visibleItems.firstOrNull()

    BackHandler { onClose() }

    val equippedCosmeticName = PlayerCatalog.findItem(progression.equippedCosmeticId ?: "")?.name
        ?: "None"

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF2080B12))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("inventory_page")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val vpW = maxWidth
            val leftWidth = (vpW * 0.21f).coerceIn(138.dp, 190.dp)
            val rightWidth = (vpW * 0.35f).coerceIn(252.dp, 336.dp)

            Column(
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
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(Color(0xEB0E131E))
                        .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PixelHudIcon(
                            kind = PixelHudIconKind.INVENTORY,
                            tint = DragonGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.inventory_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 0.9.sp
                            ),
                            color = DragonGold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InventoryWalletChip(
                            icon = PixelHudIconKind.COIN,
                            tint = DragonGold,
                            value = progression.wallet.coins
                        )
                        InventoryWalletChip(
                            icon = PixelHudIconKind.RED_HEX_GEM,
                            tint = DragonCrimson,
                            value = progression.wallet.gems
                        )
                        DragonCloseIconButton(
                            onClick = onClose,
                            visualSize = 32.dp,
                            iconSize = 13.dp,
                            contentDesc = stringResource(R.string.inventory_close),
                            tag = "inventory_close_button"
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0x40D8B154))
                )

                // Body: Left Categories | Center Item Grid | Right Character Preview & Details
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    // LEFT: Categories
                    Column(
                        modifier = Modifier
                            .width(leftWidth)
                            .fillMaxHeight()
                            .background(Color(0xD90B0E16))
                            .padding(vertical = 8.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        InventoryCategory.entries.forEach { category ->
                            val isSelected = category == selectedCategory
                            InventoryCategoryButton(
                                category = category,
                                selected = isSelected,
                                onClick = {
                                    selectedCategory = category
                                    val firstInCat = buildVisibleInventoryItems(progression, category).firstOrNull()
                                    selectedItemId = firstInCat?.definition?.id
                                }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(UiBorderSubtle)
                    )

                    // CENTER: Item Collection Grid
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(12.dp)
                    ) {
                        if (visibleItems.isEmpty()) {
                            InventoryEmptyState(
                                category = selectedCategory,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val columns = if (maxWidth >= 340.dp) 3 else 2
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                visibleItems.chunked(columns).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { entry ->
                                            InventoryItemCard(
                                                entry = entry,
                                                selected = entry.definition.id == selectedItem?.definition?.id,
                                                graphicsSettings = graphicsSettings,
                                                onClick = { selectedItemId = entry.definition.id },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(columns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(UiBorderSubtle)
                    )

                    // RIGHT: Live Character Preview + Equipped Summary + Selected Item Details
                    Column(
                        modifier = Modifier
                            .width(rightWidth)
                            .fillMaxHeight()
                            .background(Color(0xBF0B0E17))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Top Preview Stage
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.47f)
                                .border(0.9.dp, UiBorderGoldSoft, RectangleShape)
                                .testTag("inventory_character_preview")
                        ) {
                            LiveEmbeddedDragonStage(
                                dragonModel = dragonModel,
                                dragonYawRad = dragonYawRad,
                                animTime = animTime,
                                cosmeticAppearanceId = progression.equippedCosmeticId,
                                onDragonDragStart = onDragonDragStart,
                                onDragonDrag = onDragonDrag,
                                onDragonDragEnd = onDragonDragEnd,
                                graphicsSettings = graphicsSettings,
                                modifier = Modifier.fillMaxSize()
                            )

                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .background(Color(0xB80A0D16))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "RED DRAGON",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        shadow = null
                                    ),
                                    color = DragonGold
                                )
                                Text(
                                    text = "Look: $equippedCosmeticName",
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
                        }

                        // Bottom Item Details & Equip / Unequip Action
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.53f)
                                .dragonGlassPanel(
                                    cornerRadius = 0.dp,
                                    topColor = UiGlassCard,
                                    bottomColor = UiGlassInset,
                                    borderColor = UiBorderSubtle,
                                    borderWidth = 0.9.dp
                                )
                                .padding(10.dp)
                                .testTag("inventory_item_details"),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (selectedItem == null) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.inventory_select_item_hint),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = HudBodyFontFamily,
                                            fontSize = 11.sp,
                                            shadow = null
                                        ),
                                        color = UiTextMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = selectedItem.definition.name,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = HudBodyFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                shadow = null
                                            ),
                                            color = UiTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (selectedItem.isEquipped) "EQUIPPED" else selectedItem.definition.rarityLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = HudBodyFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                shadow = null
                                            ),
                                            color = if (selectedItem.isEquipped) McXpGreen else DragonGold
                                        )
                                    }

                                    Text(
                                        text = "${selectedItem.definition.category.title} • Qty: ${selectedItem.quantity}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = HudBodyFontFamily,
                                            fontSize = 9.5.sp,
                                            shadow = null
                                        ),
                                        color = DragonAmber
                                    )

                                    Text(
                                        text = selectedItem.definition.description,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = HudBodyFontFamily,
                                            fontSize = 10.5.sp,
                                            lineHeight = 14.sp,
                                            shadow = null
                                        ),
                                        color = UiTextSecondary
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                InventoryItemActionBar(
                                    item = selectedItem,
                                    onEquip = { onEquipItem(selectedItem.definition.id) },
                                    onUnequip = { onUnequipItem(selectedItem.definition.id) }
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
private fun InventoryWalletChip(
    icon: PixelHudIconKind,
    tint: Color,
    value: Int
) {
    Row(
        modifier = Modifier
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = UiGlassInset,
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        PixelHudIcon(kind = icon, tint = tint, modifier = Modifier.size(14.dp))
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                shadow = null
            ),
            color = UiTextPrimary
        )
    }
}

@Composable
private fun InventoryCategoryButton(
    category: InventoryCategory,
    selected: Boolean,
    onClick: () -> Unit
) {
    val icon = when (category) {
        InventoryCategory.ALL -> PixelHudIconKind.INVENTORY
        InventoryCategory.CHARACTERS -> PixelHudIconKind.CHARACTERS
        InventoryCategory.SKINS_COSMETICS -> PixelHudIconKind.FLAME
        InventoryCategory.EQUIPMENT -> PixelHudIconKind.SHIELD
        InventoryCategory.CONSUMABLES -> PixelHudIconKind.POTION
        InventoryCategory.OTHER -> PixelHudIconKind.COIN
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (selected) Color(0xEB222D45) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(end = 10.dp)
            .testTag("inventory_cat_${category.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(if (selected) 3.5.dp else 0.dp)
                .height(34.dp)
                .background(DragonGold)
        )
        Spacer(modifier = Modifier.width(if (selected) 10.dp else 13.5.dp))
        PixelHudIcon(
            kind = icon,
            tint = if (selected) DragonGold else UiTextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = category.title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp,
                shadow = null
            ),
            color = if (selected) DragonGold else UiTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InventoryItemCard(
    entry: InventoryItemView,
    selected: Boolean,
    graphicsSettings: GraphicsSettingsState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val def = entry.definition
    Column(
        modifier = modifier
            .aspectRatio(0.95f)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (selected) Color(0xEB27334E) else UiGlassCard,
                bottomColor = UiGlassInset,
                borderColor = when {
                    selected -> DragonGold
                    entry.isEquipped -> UiEmeraldLight.copy(alpha = 0.8f)
                    else -> UiBorderSubtle
                },
                borderWidth = if (selected) 1.3.dp else 0.8.dp
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("inventory_item_${def.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (entry.isEquipped) {
                Box(
                    modifier = Modifier
                        .background(Color(0xD90E2918), RectangleShape)
                        .border(0.7.dp, UiEmeraldLight, RectangleShape)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "EQ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            shadow = null
                        ),
                        color = McXpGreen
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            if (def.stackable) {
                Text(
                    text = "x${entry.quantity}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        shadow = null
                    ),
                    color = DragonGold
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when (def.id) {
                PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID -> {
                    RedDragonVoxelPortrait(
                        graphicsSettings = graphicsSettings,
                        modifier = Modifier.fillMaxSize(0.88f)
                    )
                }
                PlayerCatalog.COSMETIC_EMBER_AURA -> {
                    PixelHudIcon(
                        kind = PixelHudIconKind.FLAME,
                        tint = DragonAmber,
                        modifier = Modifier.size(30.dp)
                    )
                }
                PlayerCatalog.COSMETIC_CLASSIC_SCALES -> {
                    PixelHudIcon(
                        kind = PixelHudIconKind.DRAGON_CREST,
                        tint = DragonCrimson,
                        modifier = Modifier.size(30.dp)
                    )
                }
                PlayerCatalog.CURRENCY_COINS_ITEM_ID -> {
                    PixelHudIcon(
                        kind = PixelHudIconKind.COIN,
                        tint = DragonGold,
                        modifier = Modifier.size(28.dp)
                    )
                }
                else -> {
                    PixelHudIcon(
                        kind = PixelHudIconKind.RED_HEX_GEM,
                        tint = DragonCrimson,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        Text(
            text = def.name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                shadow = null
            ),
            color = if (selected) DragonGold else UiTextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InventoryEmptyState(
    category: InventoryCategory,
    modifier: Modifier = Modifier
) {
    val icon = when (category) {
        InventoryCategory.EQUIPMENT -> PixelHudIconKind.SHIELD
        InventoryCategory.CONSUMABLES -> PixelHudIconKind.POTION
        else -> PixelHudIconKind.INVENTORY
    }
    Column(
        modifier = modifier
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassCard,
                bottomColor = UiGlassInset,
                borderColor = UiBorderSubtle,
                borderWidth = 0.8.dp
            )
            .padding(20.dp)
            .testTag("inventory_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PixelHudIcon(
            kind = icon,
            tint = UiTextMuted,
            modifier = Modifier.size(32.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.inventory_empty_title, category.title.uppercase()),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                shadow = null
            ),
            color = UiTextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.inventory_empty_body),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 10.5.sp,
                shadow = null
            ),
            color = UiTextMuted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun InventoryItemActionBar(
    item: InventoryItemView,
    onEquip: () -> Unit,
    onUnequip: () -> Unit
) {
    val def = item.definition
    when {
        !def.equipable -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xCC171C27),
                        bottomColor = Color(0xCC10141D),
                        borderColor = UiBorderSubtle,
                        borderWidth = 0.8.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.inventory_non_equipable),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = UiTextMuted
                )
            }
        }
        !item.isCompatibleWithActiveCharacter -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xCC24171A),
                        bottomColor = Color(0xCC181012),
                        borderColor = DragonCrimson.copy(alpha = 0.5f),
                        borderWidth = 0.8.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.inventory_incompatible),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        shadow = null
                    ),
                    color = DragonCrimson
                )
            }
        }
        item.isEquipped && def.slot == EquipmentSlot.CHARACTER -> {
            DragonTacticalButton(
                label = stringResource(R.string.characters_equipped),
                icon = PixelHudIconKind.CHECK,
                iconTint = McXpGreen,
                topColor = Color(0xEB182D21),
                bottomColor = Color(0xEB101E17),
                borderColor = UiEmeraldLight,
                textColor = McXpGreen,
                tag = "inventory_action_button",
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }
        item.isEquipped -> {
            DragonTacticalButton(
                label = stringResource(R.string.inventory_unequip),
                icon = PixelHudIconKind.CLOSE_X,
                iconTint = UiTextPrimary,
                borderColor = UiBorderGoldSoft,
                tag = "inventory_action_button",
                onClick = onUnequip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }
        else -> {
            DragonGoldActionButton(
                label = stringResource(R.string.inventory_equip),
                icon = PixelHudIconKind.CHECK,
                fontSize = 12.5.sp,
                tag = "inventory_action_button",
                onClick = onEquip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }
    }
}
