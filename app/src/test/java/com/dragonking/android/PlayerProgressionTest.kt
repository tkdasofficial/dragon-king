package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import com.dragonking.android.progression.DailyMissionEventType
import com.dragonking.android.progression.InventoryCategory
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.buildVisibleInventoryItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerProgressionTest {

    @Test
    fun `characters page data starts with red dragon level 1, grounded stats, and 1 of 3 unlocked skills`() {
        val vm = GameViewModel()
        val state = vm.progressionState.value

        assertEquals(1, PlayerCatalog.allCharacters.size)
        val redDragon = PlayerCatalog.redDragonDefinition
        assertEquals("red-dragon", redDragon.id)
        assertEquals("Red Dragon", redDragon.name)
        assertEquals(1, state.characterLevel(redDragon.id))
        assertEquals(redDragon.id, state.equippedCharacterId)

        val lv1Stats = redDragon.statsForLevel(1)
        assertEquals(GameConstants.MAX_HP, lv1Stats.maxHearts)
        assertEquals(100, lv1Stats.powerPercent)
        assertEquals(GameConstants.MAX_RUN_SPEED.toInt(), lv1Stats.moveSpeed)
        assertEquals(GameConstants.MAX_JUMPS, lv1Stats.jumpCharges)

        assertEquals(3, redDragon.skills.size)
        assertEquals(1, redDragon.skills.count { it.unlockLevel <= 1 })
        assertEquals(2, redDragon.skills.count { it.unlockLevel > 1 })

        // Verify navigation to/from Characters preserves state cleanly
        vm.openCharacters()
        assertEquals(GameScreenMode.CHARACTERS, vm.screenMode.value)
        vm.equipCharacter(redDragon.id)
        assertEquals(redDragon.id, vm.progressionState.value.equippedCharacterId)
        vm.closeCharacters()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
    }

    @Test
    fun `inventory filters categories, shows empty categories, and equips compatible cosmetics`() {
        val vm = GameViewModel()
        vm.openInventory()
        assertEquals(GameScreenMode.INVENTORY, vm.screenMode.value)

        val allItems = buildVisibleInventoryItems(vm.progressionState.value, InventoryCategory.ALL)
        assertTrue(allItems.any { it.definition.id == PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID && it.isEquipped })
        assertTrue(allItems.any { it.definition.id == PlayerCatalog.COSMETIC_CLASSIC_SCALES })
        assertTrue(allItems.any { it.definition.id == PlayerCatalog.CURRENCY_COINS_ITEM_ID })
        assertTrue(allItems.any { it.definition.id == PlayerCatalog.CURRENCY_GEMS_ITEM_ID })

        // Empty categories stay cleanly empty without fake items
        assertTrue(buildVisibleInventoryItems(vm.progressionState.value, InventoryCategory.EQUIPMENT).isEmpty())
        assertTrue(buildVisibleInventoryItems(vm.progressionState.value, InventoryCategory.CONSUMABLES).isEmpty())

        // Non-equippable item cannot be equipped
        assertFalse(vm.equipInventoryItem(PlayerCatalog.CURRENCY_COINS_ITEM_ID))

        // Unowned cosmetic cannot be equipped until granted via official mail
        assertFalse(vm.equipInventoryItem(PlayerCatalog.COSMETIC_EMBER_AURA))

        // Claim mail granting Ember Flare Aura, then equip & unequip cleanly
        assertTrue(vm.claimMailReward("mail_welcome_starter"))
        assertTrue(vm.equipInventoryItem(PlayerCatalog.COSMETIC_EMBER_AURA))
        assertEquals(PlayerCatalog.COSMETIC_EMBER_AURA, vm.progressionState.value.equippedCosmeticId)

        assertTrue(vm.unequipInventoryItem(PlayerCatalog.COSMETIC_EMBER_AURA))
        assertNull(vm.progressionState.value.equippedCosmeticId)

        vm.closeInventory()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
    }

    @Test
    fun `events daily login, gameplay-wired daily missions, and daily local-date reset work reliably`() {
        var fakeDate = "2026-11-28"
        val repo = PlayerDataRepository(context = null, dateProvider = { fakeDate })
        val vm = GameViewModel(appContext = null, playerDataRepository = repo)

        vm.openEvents()
        assertEquals(GameScreenMode.EVENTS, vm.screenMode.value)
        assertTrue(vm.progressionState.value.seenEventsTabToday)

        // Daily Login claims once per day and increments wallet
        assertFalse(vm.dailyLoginForState().todayClaimed)
        assertTrue(vm.claimDailyLoginReward())
        assertTrue(vm.dailyLoginForState().todayClaimed)
        assertFalse(vm.claimDailyLoginReward())
        val coinsAfterLogin = vm.progressionState.value.wallet.coins
        assertTrue(coinsAfterLogin >= 25)

        // Daily Missions progress from real gameplay runs
        vm.startGame()
        val playMissionBefore = vm.dailyMissionsForState()
            .first { it.definition.eventType == DailyMissionEventType.PLAY_LEVELS }
        assertEquals(1, playMissionBefore.progress)

        // Collect 1 coin and finish level without dying
        val coinCol = ((vm.engine.dragonX + GameConstants.DRAGON_WIDTH + 10f) / GameConstants.TILE_SIZE).toInt()
        val coinRow = ((vm.engine.dragonY + 6f) / GameConstants.TILE_SIZE).toInt()
        vm.engine.grid[coinRow][coinCol] = TileType.GEM
        vm.engine.grid[coinRow][coinCol + 2] = TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.hudState.value.levelCleared)

        val clearMission = vm.dailyMissionsForState()
            .first { it.definition.eventType == DailyMissionEventType.COMPLETE_LEVEL }
        val noDeathMission = vm.dailyMissionsForState()
            .first { it.definition.eventType == DailyMissionEventType.COMPLETE_LEVEL_NO_DEATH }
        val coinMission = vm.dailyMissionsForState()
            .first { it.definition.eventType == DailyMissionEventType.COLLECT_COINS }

        assertEquals(1, clearMission.progress)
        assertEquals(1, noDeathMission.progress)
        assertTrue(coinMission.progress >= 1)

        // Claim clear mission once; duplicate claim rejected
        assertTrue(vm.claimDailyMission(clearMission.definition.id))
        assertFalse(vm.claimDailyMission(clearMission.definition.id))

        // Advance local date to next day -> consecutive streak increments & daily missions reset
        fakeDate = "2026-11-29"
        vm.syncDailyDateIfNeeded()
        assertEquals("2026-11-29", vm.progressionState.value.dailyDateKey)
        assertEquals(2, vm.progressionState.value.dailyLoginStreak)
        assertFalse(vm.dailyLoginForState().todayClaimed)
        assertTrue(vm.dailyMissionsForState().all { it.progress == 0 && !it.claimed })
        assertFalse(vm.progressionState.value.seenEventsTabToday)
    }

    @Test
    fun `mail inbox sorts newest first, enforces single reward claim, claim all, and safe delete`() {
        val vm = GameViewModel()
        vm.openMail()
        assertEquals(GameScreenMode.MAIL, vm.screenMode.value)

        val initialMails = vm.mailsForState()
        assertEquals(PlayerCatalog.officialMails.size, initialMails.size)
        // Sorted newest to oldest
        assertTrue(
            initialMails.zipWithNext().all { (a, b) ->
                a.message.receivedEpochMillis >= b.message.receivedEpochMillis
            }
        )
        assertEquals(initialMails.size, vm.unreadMailCount())

        // Plain-text mail has no claimable rewards
        val plainMail = initialMails.first { it.message.attachment == null }
        assertFalse(plainMail.hasUnclaimedRewards)
        assertFalse(vm.claimMailReward(plainMail.message.id))

        // Marking read decrements unread count
        vm.markMailRead(plainMail.message.id)
        assertEquals(initialMails.size - 1, vm.unreadMailCount())

        // Individual reward claim grants rewards once only (Launch Celebration Gift: 100 coins, 10 gems)
        val giftMail = initialMails.first { it.message.id == "mail_reward_celebration" }
        val coinsBefore = vm.progressionState.value.wallet.coins
        val gemsBefore = vm.progressionState.value.wallet.gems
        assertTrue(vm.claimMailReward(giftMail.message.id))
        assertEquals(coinsBefore + 100, vm.progressionState.value.wallet.coins)
        assertEquals(gemsBefore + 10, vm.progressionState.value.wallet.gems)
        assertFalse(vm.claimMailReward(giftMail.message.id))

        // Delete a mail without rewards or already-claimed rewards: never duplicates rewards
        vm.deleteMail(giftMail.message.id)
        assertTrue(vm.mailsForState().none { it.message.id == giftMail.message.id })
        assertEquals(coinsBefore + 100, vm.progressionState.value.wallet.coins)

        // Claim All claims only remaining unclaimed mails (mail_welcome_starter)
        val claimedByAll = vm.claimAllMailRewards()
        assertEquals(1, claimedByAll)
        assertTrue(PlayerCatalog.COSMETIC_EMBER_AURA in vm.progressionState.value.ownedItemIds)
        assertEquals(coinsBefore + 250, vm.progressionState.value.wallet.coins)
        assertEquals(gemsBefore + 25, vm.progressionState.value.wallet.gems)
        assertEquals(0, vm.claimAllMailRewards())

        vm.closeMail()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
    }
}
