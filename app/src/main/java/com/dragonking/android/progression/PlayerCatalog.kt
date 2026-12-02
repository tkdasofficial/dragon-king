package com.dragonking.android.progression

import com.dragonking.android.core.GameConstants
import com.dragonking.android.entities.dragons.DragonRegistry

object PlayerCatalog {
    const val COSMETIC_CLASSIC_SCALES = "cosmetic_classic_scales"
    const val COSMETIC_EMBER_AURA = "cosmetic_ember_aura"
    const val SKIN_CINDER_LORD = "skin_red_dragon_cinder_lord"
    const val SKIN_ABYSSAL_WYRM = "skin_red_dragon_abyssal_wyrm"
    const val COSMETIC_CRIMSON_CROWN = "cosmetic_crimson_crown"
    const val COSMETIC_VOID_HALO = "cosmetic_void_halo"
    const val CHAR_RED_DRAGON_ITEM_ID = "char_red_dragon"
    const val CURRENCY_COINS_ITEM_ID = "currency_gold_coins"
    const val CURRENCY_GEMS_ITEM_ID = "currency_red_gems"

    val redDragonDefinition = CharacterDefinition(
        id = DragonRegistry.RED_DRAGON.id,
        name = DragonRegistry.RED_DRAGON.displayName,
        title = "Crimson Flame Sovereign",
        maxLevel = 3,
        baseStats = CharacterStats(
            maxHearts = GameConstants.MAX_HP,
            powerPercent = 100,
            moveSpeed = GameConstants.MAX_RUN_SPEED.toInt(),
            jumpCharges = GameConstants.MAX_JUMPS
        ),
        level2BonusSummary = "Slightly higher Power (+15%), Move Speed (+10), and unlocks Ember Surge.",
        level3BonusSummary = "Slightly higher Power (+30%), Move Speed (+20), and unlocks Inferno Wings.",
        skills = listOf(
            CharacterSkill(
                id = "skill_dragon_breath",
                name = "Dragon Breath",
                description = "Exhale scorching embers that ignite wooden crates, light braziers, and defeat shadow slimes.",
                unlockLevel = 1
            ),
            CharacterSkill(
                id = "skill_ember_surge",
                name = "Ember Surge",
                description = "Extends fire breath reach and improves flame burst sustain during combat.",
                unlockLevel = 2
            ),
            CharacterSkill(
                id = "skill_inferno_wings",
                name = "Inferno Wings",
                description = "Empowers double-jump wing lift and surrounds Red Dragon with blazing sparks.",
                unlockLevel = 3
            )
        )
    )

    val allCharacters: List<CharacterDefinition> = listOf(redDragonDefinition)

    fun findCharacter(id: String): CharacterDefinition? =
        allCharacters.firstOrNull { it.id == id }

    val allInventoryItems: List<InventoryItemDefinition> = listOf(
        InventoryItemDefinition(
            id = CHAR_RED_DRAGON_ITEM_ID,
            name = "Red Dragon",
            description = "Your playable winged Red Dragon hero equipped with fire breath and double jump.",
            category = InventoryCategory.CHARACTERS,
            type = InventoryItemType.CHARACTER,
            slot = EquipmentSlot.CHARACTER,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            rarityLabel = "HERO"
        ),
        InventoryItemDefinition(
            id = COSMETIC_CLASSIC_SCALES,
            name = "Classic Crimson Scales",
            description = "Default crimson and gold voxel armor plating of Red Dragon.",
            category = InventoryCategory.SKINS_COSMETICS,
            type = InventoryItemType.COSMETIC_SKIN,
            slot = EquipmentSlot.SKIN_AURA,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            cosmeticAppearanceId = COSMETIC_CLASSIC_SCALES,
            rarityLabel = "STANDARD"
        ),
        InventoryItemDefinition(
            id = COSMETIC_EMBER_AURA,
            name = "Ember Flare Aura",
            description = "Radiates a golden-amber flame halo and rising sparks around Red Dragon in the showcase.",
            category = InventoryCategory.SKINS_COSMETICS,
            type = InventoryItemType.COSMETIC_SKIN,
            slot = EquipmentSlot.SKIN_AURA,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            cosmeticAppearanceId = COSMETIC_EMBER_AURA,
            rarityLabel = "EPIC"
        ),
        InventoryItemDefinition(
            id = SKIN_CINDER_LORD,
            name = "Cinder Lord Scales",
            description = "Basalt-forged Red Dragon scales etched with molten gold from the Cinderheart Crucible.",
            category = InventoryCategory.SKINS_COSMETICS,
            type = InventoryItemType.COSMETIC_SKIN,
            slot = EquipmentSlot.SKIN_AURA,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            cosmeticAppearanceId = COSMETIC_EMBER_AURA,
            rarityLabel = "EPIC"
        ),
        InventoryItemDefinition(
            id = SKIN_ABYSSAL_WYRM,
            name = "Abyssal Wyrm Aspect",
            description = "Legendary storm-forged dragon aspect shimmering with high-altitude flame embers.",
            category = InventoryCategory.SKINS_COSMETICS,
            type = InventoryItemType.COSMETIC_SKIN,
            slot = EquipmentSlot.SKIN_AURA,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            cosmeticAppearanceId = COSMETIC_EMBER_AURA,
            rarityLabel = "LEGENDARY"
        ),
        InventoryItemDefinition(
            id = COSMETIC_CRIMSON_CROWN,
            name = "Cinderheart Crest",
            description = "Forged obsidian crest worn by Dragon King Season 1 champions.",
            category = InventoryCategory.SKINS_COSMETICS,
            type = InventoryItemType.COSMETIC_SKIN,
            slot = EquipmentSlot.SKIN_AURA,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            cosmeticAppearanceId = COSMETIC_EMBER_AURA,
            rarityLabel = "RARE"
        ),
        InventoryItemDefinition(
            id = COSMETIC_VOID_HALO,
            name = "Abyssal Storm Halo",
            description = "Crackling gale aura spiraling around Red Dragon wings.",
            category = InventoryCategory.SKINS_COSMETICS,
            type = InventoryItemType.COSMETIC_SKIN,
            slot = EquipmentSlot.SKIN_AURA,
            equipable = true,
            stackable = false,
            compatibleCharacterIds = setOf(DragonRegistry.RED_DRAGON.id),
            cosmeticAppearanceId = COSMETIC_EMBER_AURA,
            rarityLabel = "EPIC"
        ),
        InventoryItemDefinition(
            id = CURRENCY_COINS_ITEM_ID,
            name = "Gold Coins",
            description = "Collected during stage runs and awarded from daily missions and official mail.",
            category = InventoryCategory.OTHER,
            type = InventoryItemType.CURRENCY,
            slot = EquipmentSlot.NONE,
            equipable = false,
            stackable = true,
            compatibleCharacterIds = emptySet(),
            rarityLabel = "CURRENCY"
        ),
        InventoryItemDefinition(
            id = CURRENCY_GEMS_ITEM_ID,
            name = "Red Hex Gems",
            description = "Rare crimson hexagonal crystals earned from events, login streaks, and official rewards.",
            category = InventoryCategory.OTHER,
            type = InventoryItemType.CURRENCY,
            slot = EquipmentSlot.NONE,
            equipable = false,
            stackable = true,
            compatibleCharacterIds = emptySet(),
            rarityLabel = "RARE"
        )
    )

    fun findItem(id: String): InventoryItemDefinition? =
        allInventoryItems.firstOrNull { it.id == id }

    val activities: List<EventActivity> = listOf(
        EventActivity(
            id = "act_sunlit_launch",
            title = "Sunlit Citadel Trial",
            shortDescription = "Clear stages and light the citadel braziers in this development preview activity.",
            fullDetails = "Local Development Preview Activity (7-Day Template). Complete runs in Level 1 to record real stage clears toward this activity milestone. Backend live timers will synchronize automatically once online services are enabled.",
            durationPreset = EventDurationPreset.WEEKLY,
            scheduleWindowLabel = "Local Preview • 7-Day Window",
            countdownLabel = "DEMO • 7D TEMPLATE",
            isDemoPreview = true,
            metricType = ActivityMetricType.LEVEL_CLEARS,
            targetValue = 3,
            rewards = GameReward(coins = 150, gems = 10)
        ),
        EventActivity(
            id = "act_coin_hoard",
            title = "Dragon Hoard Rush",
            shortDescription = "Gather shimmering gold coins across adventure runs.",
            fullDetails = "Local Development Preview Activity (3-Day Template). Collect coins during active gameplay to advance this preview tracker. Progress reflects genuine in-game pickups.",
            durationPreset = EventDurationPreset.SHORT,
            scheduleWindowLabel = "Local Preview • 2–3 Day Window",
            countdownLabel = "DEMO • 3D TEMPLATE",
            isDemoPreview = true,
            metricType = ActivityMetricType.COINS_COLLECTED,
            targetValue = 30,
            rewards = GameReward(coins = 100, gems = 5)
        ),
        EventActivity(
            id = "act_slime_purge",
            title = "Shadow Slime Sweep",
            shortDescription = "Defeat patrolling shadow slimes using Red Dragon's fire breath.",
            fullDetails = "Local Development Preview Activity (14-Day Template). Every slime defeated during gameplay increments this counter in real time.",
            durationPreset = EventDurationPreset.BIWEEKLY,
            scheduleWindowLabel = "Local Preview • 14-Day Window",
            countdownLabel = "DEMO • 14D TEMPLATE",
            isDemoPreview = true,
            metricType = ActivityMetricType.ENEMIES_DEFEATED,
            targetValue = 10,
            rewards = GameReward(coins = 200, gems = 15)
        )
    )

    val dailyMissions: List<DailyMissionDefinition> = listOf(
        DailyMissionDefinition(
            id = "daily_complete_level",
            title = "Stage Conqueror",
            objectiveDescription = "Complete a level from start to finish.",
            eventType = DailyMissionEventType.COMPLETE_LEVEL,
            targetProgress = 1,
            reward = GameReward(coins = 60, gems = 3)
        ),
        DailyMissionDefinition(
            id = "daily_collect_coins",
            title = "Golden Hoarder",
            objectiveDescription = "Collect 10 coins during gameplay runs.",
            eventType = DailyMissionEventType.COLLECT_COINS,
            targetProgress = 10,
            reward = GameReward(coins = 50, gems = 2)
        ),
        DailyMissionDefinition(
            id = "daily_play_levels",
            title = "Sky Patrol",
            objectiveDescription = "Play 2 level runs today.",
            eventType = DailyMissionEventType.PLAY_LEVELS,
            targetProgress = 2,
            reward = GameReward(coins = 40, gems = 2)
        ),
        DailyMissionDefinition(
            id = "daily_deathless_clear",
            title = "Unbroken Scales",
            objectiveDescription = "Complete a level without dying.",
            eventType = DailyMissionEventType.COMPLETE_LEVEL_NO_DEATH,
            targetProgress = 1,
            reward = GameReward(coins = 80, gems = 5)
        )
    )

    val newsArticles: List<NewsArticle> = listOf(
        NewsArticle(
            id = "news_launch_v1",
            category = NewsCategory.GAME_UPDATES,
            title = "Dragon King v1.00.0 Release Notes",
            publishedLabel = "Build v1.00.0 • Local Notes",
            shortDescription = "Explore Sunlit Citadel with articulated 3D Red Dragon controls, fire breath, and Custom HUD support.",
            fullContent = "Welcome to Dragon King v1.00.0!\n\nHighlights in this build:\n• Full 2.5D Sunlit Citadel stage with burnable crates, braziers, checkpoints, and shadow slimes.\n• 360-degree rotatable 3D voxel Red Dragon showcase in Lobby, Profile, Characters, and Inventory.\n• Comprehensive Settings suite featuring Button/Joystick controls, Custom HUD Layout Editor, Graphics presets, Sound channels, and Haptics.\n\nAll progress, settings, mail claims, and daily missions save locally on your device.",
            hasBanner = true
        ),
        NewsArticle(
            id = "news_new_pages",
            category = NewsCategory.NEW_FEATURES,
            title = "Characters, Inventory, Events & Mail",
            publishedLabel = "Feature Update • Local Notes",
            shortDescription = "Four new connected hubs are live in the Lobby for roster management, cosmetics, daily missions, and official mail.",
            fullContent = "You can now access four dedicated management hubs directly from the Lobby:\n\n1. Characters — Inspect Red Dragon stats, skill slots, and progression.\n2. Inventory — Switch between categories, preview cosmetics on Red Dragon, and manage owned currencies.\n3. Events — Track daily missions tied directly to your runs, collect daily login rewards, and review preview activities.\n4. Mail — Read official system notices and claim attached rewards safely.",
            hasBanner = true
        ),
        NewsArticle(
            id = "news_upcoming_stages",
            category = NewsCategory.UPCOMING_EVENTS,
            title = "Stage 2 & Multiplayer Room Roadmap",
            publishedLabel = "Roadmap • Local Notes",
            shortDescription = "Additional stages, Challenge Co-op rooms, and Character Level 2–3 upgrades are planned for upcoming updates.",
            fullContent = "Development is focused on expanding Dragon King's campaign and progression:\n\n• Stage 2 & future Dragon roster slots are structurally prepared in Level Selection and Characters.\n• Character Level 2 & Level 3 upgrade economies will unlock Ember Surge and Inferno Wings once balanced.\n• Challenge Room and PVP Room configurations are previewable locally ahead of backend matchmaking.",
            hasBanner = false
        ),
        NewsArticle(
            id = "news_system_notice",
            category = NewsCategory.IMPORTANT_ANNOUNCEMENTS,
            title = "Local Persistence & Daily Reset Policy",
            publishedLabel = "System Notice • Local Notes",
            shortDescription = "Daily missions and daily login rewards reset automatically at midnight local device time.",
            fullContent = "All Dragon King progression is currently stored locally on your device using Android DataStore.\n\n• Daily Missions reset at the start of each local calendar day.\n• Claimed mail rewards and inventory cosmetics are preserved across restarts.\n• Avoid clearing app data if you wish to retain your local coins, gems, and best stage stars.",
            hasBanner = false
        )
    )

    val officialMails: List<MailMessage> = listOf(
        MailMessage(
            id = "mail_welcome_starter",
            title = "Welcome to Dragon King!",
            senderLabel = "System • Official",
            receivedDateLabel = "v1.00.0 • Newest",
            receivedEpochMillis = 4000L,
            category = MailCategory.WELCOME,
            body = "Greetings, Dragon Hero!\n\nThank you for entering Dragon King. Please claim your official starter package below—it includes Gold Coins, Red Hex Gems, and the Ember Flare Aura cosmetic for Red Dragon.\n\nEquip your new aura anytime from the Inventory page under Skins / Cosmetics.",
            attachment = GameReward(
                coins = 150,
                gems = 15,
                itemId = COSMETIC_EMBER_AURA,
                itemLabel = "Ember Flare Aura"
            )
        ),
        MailMessage(
            id = "mail_update_controls",
            title = "Controls & Custom HUD Guide",
            senderLabel = "System • Official",
            receivedDateLabel = "v1.00.0",
            receivedEpochMillis = 3000L,
            category = MailCategory.UPDATE,
            body = "You can switch between Directional Buttons and Fixed or Dynamic Thumb Joystick anytime inside Settings -> Controls.\n\nOpen the Custom HUD Editor to drag, resize, and adjust opacity for movement, fire, jump, and pause buttons to fit your hands.",
            attachment = null
        ),
        MailMessage(
            id = "mail_reward_celebration",
            title = "Launch Celebration Gift",
            senderLabel = "System • Official",
            receivedDateLabel = "v1.00.0",
            receivedEpochMillis = 2000L,
            category = MailCategory.REWARD,
            body = "To celebrate the arrival of the Characters, Inventory, Events, and Mail hubs, please accept this bonus cache of Gold Coins and Red Hex Gems for your treasury.",
            attachment = GameReward(coins = 100, gems = 10)
        ),
        MailMessage(
            id = "mail_system_warning",
            title = "Fair Play & Daily Reset Reminder",
            senderLabel = "System • Official",
            receivedDateLabel = "v1.00.0 • Oldest",
            receivedEpochMillis = 1000L,
            category = MailCategory.WARNING,
            body = "System Notice:\n\nDaily Missions in Events -> Daily Events reset at 00:00 local device time. Unclaimed daily rewards from previous days expire upon reset, so remember to claim completed missions before day end.",
            attachment = null
        )
    )

    fun dailyLoginRewardForStreak(streakDay: Int): GameReward {
        val day = ((streakDay - 1).coerceAtLeast(0) % 7) + 1
        return GameReward(
            coins = 40 + day * 15,
            gems = if (day == 7) 15 else 2 + (day / 2)
        )
    }
}
