package com.dragonking.android.backup

import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.CharacterProgressionEntry
import com.dragonking.android.progression.LocalLiveOpsCatalog
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.settings.AdvancedGraphicsSettings
import com.dragonking.android.settings.AmbientOcclusionLevel
import com.dragonking.android.settings.AnisotropicFilteringLevel
import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.ColorGradingLevel
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.CustomHudLayout
import com.dragonking.android.settings.EffectQualityTier
import com.dragonking.android.settings.EnvironmentalEffectsSettings
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.JumpInputMode
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.NotificationSettingsState
import com.dragonking.android.settings.ParticleTier
import com.dragonking.android.settings.PostProcessingSettings
import com.dragonking.android.settings.ReflectionQuality
import com.dragonking.android.settings.RenderViewDistance
import com.dragonking.android.settings.ShadowTier
import com.dragonking.android.settings.SoundChannelState
import com.dragonking.android.settings.SoundSettingsState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.TextureQualityTier
import com.dragonking.android.settings.VibrationSettingsState
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.PlayerProfileStats
import com.dragonking.android.world.LevelRegistry
import org.json.JSONArray
import org.json.JSONObject

object BackupPathContract {
    const val ROOT_DIR = "DragonKing"
    const val PROFILE_DIR = "Profile"
    const val SAVES_DIR = "Saves"
    const val SETTINGS_DIR = "Settings"
    const val BACKUPS_DIR = "Backups"
    const val METADATA_DIR = "Metadata"

    const val FILE_PLAYER_PROFILE = "Profile/player_profile.json"
    const val FILE_PLAYER_ID = "Profile/player_id.json"
    const val FILE_GAME_PROGRESS = "Saves/game_progress.json"
    const val FILE_INVENTORY = "Saves/inventory.json"
    const val FILE_MISSIONS = "Saves/missions.json"
    const val FILE_ACHIEVEMENTS = "Saves/achievements.json"
    const val FILE_LIVEOPS = "Saves/liveops_progress.json"
    const val FILE_GAME_SETTINGS = "Settings/game_settings.json"
    const val FILE_BACKUP_VERSION = "Metadata/backup_version.json"
    const val FILE_LATEST_ZIP = "Backups/latest_backup.zip"
    const val FILE_PREVIOUS_ZIP = "Backups/previous_backup.zip"

    val requiredJsonFiles: Set<String> = setOf(
        FILE_PLAYER_PROFILE,
        FILE_PLAYER_ID,
        FILE_GAME_PROGRESS,
        FILE_INVENTORY,
        FILE_MISSIONS,
        FILE_ACHIEVEMENTS,
        FILE_LIVEOPS,
        FILE_GAME_SETTINGS,
        FILE_BACKUP_VERSION
    )

    val allKnownZipEntries: Set<String> = requiredJsonFiles
}

object LocalBackupJsonCodec {

    fun encodeFiles(payload: BackupRestorePayload): Map<String, String> {
        val acc = payload.bundle.account
        val prog = payload.bundle.progression
        val stats = payload.bundle.profileStats
        val effectivePlayerId = acc.playerId.ifBlank { stats.playerId }

        val playerProfileJson = JSONObject().apply {
            put("player_id", effectivePlayerId)
            put("username", acc.username.ifBlank { "DragonHero" })
            put("age", acc.age)
            put("account_level", stats.accountLevel)
            put("current_xp", stats.currentXp)
            put("next_level_xp", stats.nextLevelXp)
            put("created_at_epoch_ms", acc.createdAtEpochMillis)
            put("total_play_time_seconds", stats.totalPlayTimeSeconds.toDouble())
            put("total_coins_collected", stats.totalCoinsCollected)
            put("total_enemies_defeated", stats.totalEnemiesDefeated)
            put("total_crates_burned", stats.totalCratesBurned)
            put("total_braziers_lit", stats.totalBraziersLit)
            put("total_level_clears", stats.totalLevelClears)
        }

        val playerIdJson = JSONObject().apply {
            put("player_id", effectivePlayerId)
            put("username", acc.username.ifBlank { "DragonHero" })
            put("created_at_epoch_ms", acc.createdAtEpochMillis)
        }

        val starsJson = JSONObject()
        payload.bundle.bestStarsByLevel.forEach { (k, v) -> starsJson.put(k, v) }

        val gameProgressJson = JSONObject().apply {
            put("coins", prog.wallet.coins)
            put("gems", prog.wallet.gems)
            put("selected_level_id", payload.bundle.unlockedLevelIds.lastOrNull() ?: LevelRegistry.defaultLevel.config.id)
            put("unlocked_level_ids", JSONArray(payload.bundle.unlockedLevelIds.sorted()))
            put("best_stars_by_level", starsJson)
            put("read_mail_ids", JSONArray(prog.readMailIds.sorted()))
            put("claimed_mail_ids", JSONArray(prog.claimedMailIds.sorted()))
            put("deleted_mail_ids", JSONArray(prog.deletedMailIds.sorted()))
            put("seen_events_tab_today", prog.seenEventsTabToday)
        }

        val redDragonLv = prog.characterLevel(DragonRegistry.RED_DRAGON.id)
        val inventoryJson = JSONObject().apply {
            put("equipped_character_id", prog.equippedCharacterId)
            put("red_dragon_level", redDragonLv)
            put("owned_item_ids", JSONArray(prog.ownedItemIds.sorted()))
            put("equipped_cosmetic_id", prog.equippedCosmeticId ?: JSONObject.NULL)
        }

        val missionProgJson = JSONObject()
        prog.dailyMissionProgress.forEach { (k, v) -> missionProgJson.put(k, v) }
        val missionsJson = JSONObject().apply {
            put("daily_date_key", prog.dailyDateKey)
            put("daily_login_streak", prog.dailyLoginStreak)
            put("daily_login_last_claimed_date", prog.dailyLoginLastClaimedDate ?: JSONObject.NULL)
            put("daily_mission_progress", missionProgJson)
            put("daily_mission_claimed", JSONArray(prog.dailyMissionClaimed.sorted()))
            put("activity_coins_collected", prog.activityCoinsCollected)
            put("activity_enemies_defeated", prog.activityEnemiesDefeated)
            put("activity_level_clears", prog.activityLevelClears)
        }

        val achievementsJson = JSONObject().apply {
            put("claimed_achievement_ids", JSONArray(prog.claimedAchievementIds.sorted()))
        }

        val liveOpsJson = JSONObject().apply {
            put("royale_pity_count", prog.royalePityCount)
            put("dragon_pass_xp", prog.dragonPassXp)
            put("dragon_pass_current_tier", prog.dragonPassCurrentTier)
            put("dragon_pass_has_premium", prog.dragonPassHasPremium)
            put("dragon_pass_claimed_keys", JSONArray(prog.dragonPassClaimedKeys.sorted()))
        }

        val settingsJson = encodeSettings(payload.settings)

        val versionJson = JSONObject().apply {
            put("version", BACKUP_FORMAT_VERSION)
            put("app_version", payload.appVersion)
            put("created_at_epoch_ms", payload.createdAtEpochMillis)
            put("player_id", effectivePlayerId)
            put("username", acc.username.ifBlank { "DragonHero" })
        }

        return linkedMapOf(
            BackupPathContract.FILE_PLAYER_PROFILE to playerProfileJson.toString(2),
            BackupPathContract.FILE_PLAYER_ID to playerIdJson.toString(2),
            BackupPathContract.FILE_GAME_PROGRESS to gameProgressJson.toString(2),
            BackupPathContract.FILE_INVENTORY to inventoryJson.toString(2),
            BackupPathContract.FILE_MISSIONS to missionsJson.toString(2),
            BackupPathContract.FILE_ACHIEVEMENTS to achievementsJson.toString(2),
            BackupPathContract.FILE_LIVEOPS to liveOpsJson.toString(2),
            BackupPathContract.FILE_GAME_SETTINGS to settingsJson.toString(2),
            BackupPathContract.FILE_BACKUP_VERSION to versionJson.toString(2)
        )
    }

    fun decodeAndValidate(files: Map<String, String>): Result<Pair<BackupRestorePreview, BackupRestorePayload>> {
        return runCatching {
            val missing = BackupPathContract.requiredJsonFiles.filter { files[it].isNullOrBlank() }
            require(missing.isEmpty()) {
                "Backup is incomplete. Missing files: ${missing.joinToString(", ")}"
            }

            val versionObj = JSONObject(files.getValue(BackupPathContract.FILE_BACKUP_VERSION))
            val version = versionObj.optInt("version", -1)
            require(version == BACKUP_FORMAT_VERSION) {
                "Unsupported backup format version: $version"
            }
            val appVersion = versionObj.optString("app_version", "1.0")
            val createdAtEpochMs = versionObj.optLong("created_at_epoch_ms", 0L).coerceAtLeast(0L)

            val profileObj = JSONObject(files.getValue(BackupPathContract.FILE_PLAYER_PROFILE))
            val idObj = JSONObject(files.getValue(BackupPathContract.FILE_PLAYER_ID))
            val playerId = idObj.optString("player_id", "").ifBlank {
                profileObj.optString("player_id", "")
            }.trim()
            require(playerId.isNotBlank()) { "Backup profile missing player_id." }

            val profilePid = profileObj.optString("player_id", "").trim()
            if (profilePid.isNotBlank()) {
                require(profilePid == playerId) { "Profile player_id mismatch inside backup." }
            }

            val username = profileObj.optString("username", "").trim()
            require(username.isNotBlank()) { "Backup profile missing username." }

            val account = LocalPlayerAccount(
                playerId = playerId,
                username = username,
                age = profileObj.optInt("age", 0).coerceAtLeast(0),
                authProvider = AuthProvider.LOCAL,
                accountCreated = true,
                createdAtEpochMillis = profileObj.optLong("created_at_epoch_ms", createdAtEpochMs).coerceAtLeast(0L),
                lastLoginAtEpochMillis = createdAtEpochMs
            )

            val stats = PlayerProfileStats(
                playerId = playerId,
                accountLevel = profileObj.optInt("account_level", 1).coerceAtLeast(1),
                currentXp = profileObj.optInt("current_xp", 0).coerceAtLeast(0),
                nextLevelXp = profileObj.optInt("next_level_xp", 100).coerceAtLeast(1),
                totalPlayTimeSeconds = profileObj.optDouble("total_play_time_seconds", 0.0).toFloat().coerceAtLeast(0f),
                totalCoinsCollected = profileObj.optInt("total_coins_collected", 0).coerceAtLeast(0),
                totalEnemiesDefeated = profileObj.optInt("total_enemies_defeated", 0).coerceAtLeast(0),
                totalCratesBurned = profileObj.optInt("total_crates_burned", 0).coerceAtLeast(0),
                totalBraziersLit = profileObj.optInt("total_braziers_lit", 0).coerceAtLeast(0),
                totalLevelClears = profileObj.optInt("total_level_clears", 0).coerceAtLeast(0)
            )

            val progressObj = JSONObject(files.getValue(BackupPathContract.FILE_GAME_PROGRESS))
            val coins = progressObj.getInt("coins").coerceAtLeast(0)
            val gems = progressObj.getInt("gems").coerceAtLeast(0)
            val unlockedSet = decodeStringArray(progressObj.getJSONArray("unlocked_level_ids")).toMutableSet()
            unlockedSet += LevelRegistry.defaultLevel.config.id
            val starsObj = progressObj.getJSONObject("best_stars_by_level")
            val bestStars = mutableMapOf<String, Int>()
            starsObj.keys().forEach { key ->
                bestStars[key] = starsObj.getInt(key).coerceIn(0, 3)
            }

            val invObj = JSONObject(files.getValue(BackupPathContract.FILE_INVENTORY))
            val equippedChar = invObj.optString("equipped_character_id", DragonRegistry.RED_DRAGON.id)
                .takeIf { PlayerCatalog.findCharacter(it) != null }
                ?: DragonRegistry.RED_DRAGON.id
            val redDragonLevel = invObj.optInt("red_dragon_level", 1).coerceIn(1, 3)
            val ownedItems = decodeStringArray(invObj.getJSONArray("owned_item_ids")) +
                setOf(PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID, PlayerCatalog.COSMETIC_CLASSIC_SCALES)
            val rawCosmetic = if (invObj.isNull("equipped_cosmetic_id")) null else invObj.optString("equipped_cosmetic_id", "").takeIf { it.isNotBlank() }

            val missionsObj = JSONObject(files.getValue(BackupPathContract.FILE_MISSIONS))
            val dailyMissionProgObj = missionsObj.getJSONObject("daily_mission_progress")
            val dailyMissionProgress = mutableMapOf<String, Int>()
            dailyMissionProgObj.keys().forEach { key ->
                dailyMissionProgress[key] = dailyMissionProgObj.getInt(key).coerceAtLeast(0)
            }

            val achObj = JSONObject(files.getValue(BackupPathContract.FILE_ACHIEVEMENTS))
            val claimedAchievements = decodeStringArray(achObj.getJSONArray("claimed_achievement_ids"))

            val liveOpsObj = JSONObject(files.getValue(BackupPathContract.FILE_LIVEOPS))
            val royalePityCount = liveOpsObj.getInt("royale_pity_count").coerceAtLeast(0)
            val dragonPassXp = liveOpsObj.getInt("dragon_pass_xp").coerceAtLeast(0)
            val dragonPassCurrentTier = liveOpsObj.getInt("dragon_pass_current_tier").coerceIn(1, LocalLiveOpsCatalog.defaultPassSeason.maxTier)
            val dragonPassHasPremium = liveOpsObj.getBoolean("dragon_pass_has_premium")
            val dragonPassClaimedKeys = decodeStringArray(liveOpsObj.getJSONArray("dragon_pass_claimed_keys"))

            val progression = PlayerProgressionState(
                wallet = PlayerWallet(coins = coins, gems = gems),
                equippedCharacterId = equippedChar,
                characters = mapOf(
                    DragonRegistry.RED_DRAGON.id to CharacterProgressionEntry(
                        characterId = DragonRegistry.RED_DRAGON.id,
                        level = redDragonLevel,
                        owned = true
                    )
                ),
                ownedItemIds = ownedItems,
                equippedCosmeticId = rawCosmetic?.takeIf { it in ownedItems },
                dailyDateKey = missionsObj.optString("daily_date_key", ""),
                dailyLoginStreak = missionsObj.optInt("daily_login_streak", 1).coerceAtLeast(1),
                dailyLoginLastClaimedDate = if (missionsObj.isNull("daily_login_last_claimed_date")) null else missionsObj.optString("daily_login_last_claimed_date", "").takeIf { it.isNotBlank() },
                dailyMissionProgress = dailyMissionProgress,
                dailyMissionClaimed = decodeStringArray(missionsObj.getJSONArray("daily_mission_claimed")),
                activityCoinsCollected = missionsObj.optInt("activity_coins_collected", 0).coerceAtLeast(0),
                activityEnemiesDefeated = missionsObj.optInt("activity_enemies_defeated", 0).coerceAtLeast(0),
                activityLevelClears = missionsObj.optInt("activity_level_clears", 0).coerceAtLeast(0),
                readMailIds = decodeStringArray(progressObj.getJSONArray("read_mail_ids")),
                claimedMailIds = decodeStringArray(progressObj.getJSONArray("claimed_mail_ids")),
                deletedMailIds = decodeStringArray(progressObj.getJSONArray("deleted_mail_ids")),
                seenEventsTabToday = progressObj.optBoolean("seen_events_tab_today", false),
                royalePityCount = royalePityCount,
                dragonPassXp = dragonPassXp,
                dragonPassCurrentTier = dragonPassCurrentTier,
                dragonPassHasPremium = dragonPassHasPremium,
                dragonPassClaimedKeys = dragonPassClaimedKeys,
                claimedAchievementIds = claimedAchievements
            )

            val settings = decodeSettings(JSONObject(files.getValue(BackupPathContract.FILE_GAME_SETTINGS)))

            val bundle = PersistedPlayerBundle(
                progression = progression,
                profileStats = stats,
                bestStarsByLevel = bestStars,
                unlockedLevelIds = unlockedSet,
                account = account,
                knownLocalUsernames = setOf(username.lowercase())
            )
            val payload = BackupRestorePayload(
                bundle = bundle,
                settings = settings,
                createdAtEpochMillis = createdAtEpochMs,
                appVersion = appVersion
            )
            val preview = BackupRestorePreview(
                formatVersion = version,
                appVersion = appVersion,
                createdAtEpochMillis = createdAtEpochMs,
                playerId = playerId,
                username = username,
                accountLevel = stats.accountLevel,
                coins = coins,
                gems = gems,
                stagesCleared = bestStars.count { it.value > 0 },
                unlockedStages = unlockedSet.size,
                royalePityCount = royalePityCount,
                dragonPassTier = dragonPassCurrentTier,
                dragonPassXp = dragonPassXp,
                hasPremiumPass = dragonPassHasPremium,
                includesSettings = true
            )
            preview to payload
        }
    }

    private fun decodeStringArray(arr: JSONArray): Set<String> {
        val out = linkedSetOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optString(i, "").trim()
            if (item.isNotEmpty()) out += item
        }
        return out
    }

    private fun encodeHudTransform(t: HudElementTransform): JSONObject = JSONObject().apply {
        put("offsetXFraction", t.offsetXFraction.toDouble())
        put("offsetYFraction", t.offsetYFraction.toDouble())
        put("scale", t.scale.toDouble())
        put("alpha", t.alpha.toDouble())
    }

    private fun decodeHudTransform(obj: JSONObject?): HudElementTransform {
        if (obj == null) return HudElementTransform()
        return HudElementTransform(
            offsetXFraction = obj.optDouble("offsetXFraction", 0.0).toFloat(),
            offsetYFraction = obj.optDouble("offsetYFraction", 0.0).toFloat(),
            scale = obj.optDouble("scale", 1.0).toFloat(),
            alpha = obj.optDouble("alpha", 1.0).toFloat()
        ).clamped()
    }

    private fun encodeSettings(s: GameSettings): JSONObject {
        val c = s.controls
        val hud = c.hudLayout
        val controlsJson = JSONObject().apply {
            put("control_mode", c.controlMode.name)
            put("joystick_mode", c.joystickMode.name)
            put("jump_input_mode", c.jumpInputMode.name)
            put("view_distance", c.viewDistance.name)
            put("control_opacity", c.clampedOpacity.toDouble())
            put("hud_layout", JSONObject().apply {
                put("move", encodeHudTransform(hud.moveControl))
                put("move_left", encodeHudTransform(hud.moveLeftButton))
                put("move_right", encodeHudTransform(hud.moveRightButton))
                put("fire", encodeHudTransform(hud.fireButton))
                put("jump", encodeHudTransform(hud.jumpButton))
                put("pause", encodeHudTransform(hud.pauseButton))
                put("ability_2", encodeHudTransform(hud.ability2Button))
                put("ability_3", encodeHudTransform(hud.ability3Button))
                put("ability_4", encodeHudTransform(hud.ability4Button))
                put("ability_5", encodeHudTransform(hud.ability5Button))
                put("ability_6", encodeHudTransform(hud.ability6Button))
            })
        }

        val g = s.graphics
        val adv = g.advanced
        val gfxJson = JSONObject().apply {
            put("quality", g.quality.name)
            put("target_fps", g.targetFps.name)
            put("shadows_enabled", g.shadowsEnabled)
            put("dynamic_resolution_enabled", g.dynamicResolutionEnabled)
            put("auto_fps_fallback_enabled", g.autoFpsFallbackEnabled)
            put("show_performance_overlay", g.showPerformanceOverlay)
            put("advanced", JSONObject().apply {
                put("texture_quality", adv.textureQuality.name)
                put("shadow_quality", adv.shadowQuality.name)
                put("anti_aliasing", adv.antiAliasing.name)
                put("anisotropic_filtering", adv.anisotropicFiltering.name)
                put("ambient_occlusion", adv.ambientOcclusion.name)
                put("lighting_quality", adv.lightingQuality.name)
                put("particle_quality", adv.particleQuality.name)
                put("view_distance", adv.viewDistance.name)
                put("reflection_quality", adv.reflectionQuality.name)
                put("bloom", adv.postProcessing.bloom.name)
                put("motion_blur", adv.postProcessing.motionBlur)
                put("depth_of_field", adv.postProcessing.depthOfField)
                put("color_grading", adv.postProcessing.colorGrading.name)
                put("fog_quality", adv.environmentalEffects.fogQuality.name)
                put("atmospheric_effects", adv.environmentalEffects.atmosphericEffects.name)
                put("weather_effects", adv.environmentalEffects.weatherEffects.name)
                put("environmental_particles", adv.environmentalEffects.environmentalParticles.name)
            })
        }

        val snd = s.sound
        fun encodeCh(ch: SoundChannelState) = JSONObject().apply {
            put("enabled", ch.enabled)
            put("volume", ch.volume)
        }
        val soundJson = JSONObject().apply {
            put("master_enabled", snd.masterEnabled)
            put("master_volume", snd.masterVolume)
            put("background_music", encodeCh(snd.backgroundMusic))
            put("character_sounds", encodeCh(snd.characterSounds))
            put("jump_sounds", encodeCh(snd.jumpSounds))
            put("landing_sounds", encodeCh(snd.landingSounds))
            put("combat_sounds", encodeCh(snd.combatSounds))
            put("enemy_sounds", encodeCh(snd.enemySounds))
            put("environment_sounds", encodeCh(snd.environmentSounds))
            put("ui_sounds", encodeCh(snd.uiSounds))
            put("reward_sounds", encodeCh(snd.rewardSounds))
        }

        val vib = s.vibration
        val vibJson = JSONObject().apply {
            put("master_enabled", vib.masterEnabled)
            put("intensity", vib.intensity)
            put("game_start", vib.gameStart)
            put("character_jump", vib.characterJump)
            put("landing", vib.landing)
            put("taking_damage", vib.takingDamage)
            put("character_death", vib.characterDeath)
            put("enemy_defeated", vib.enemyDefeated)
            put("level_completed", vib.levelCompleted)
            put("reward_collected", vib.rewardCollected)
            put("button_interaction", vib.buttonInteraction)
        }

        val notif = s.notifications
        val notifJson = JSONObject().apply {
            put("master_enabled", notif.masterEnabled)
            put("game_updates", notif.gameUpdates)
            put("new_events", notif.newEvents)
            put("mission_rewards", notif.missionRewards)
            put("daily_rewards", notif.dailyRewards)
            put("special_announcements", notif.specialAnnouncements)
        }

        return JSONObject().apply {
            put("controls", controlsJson)
            put("graphics", gfxJson)
            put("sound", soundJson)
            put("vibration", vibJson)
            put("notifications", notifJson)
        }
    }

    private fun decodeSettings(root: JSONObject): GameSettings {
        val cObj = root.getJSONObject("controls")
        val hudObj = cObj.optJSONObject("hud_layout")
        val controls = ControlsSettingsState(
            controlMode = enumValueOrDefault(cObj.optString("control_mode"), ControlMode.BUTTONS),
            joystickMode = enumValueOrDefault(cObj.optString("joystick_mode"), JoystickMode.FIXED),
            jumpInputMode = enumValueOrDefault(cObj.optString("jump_input_mode"), JumpInputMode.TAP),
            viewDistance = enumValueOrDefault(cObj.optString("view_distance"), ViewDistance.NORMAL),
            hudLayout = CustomHudLayout(
                moveControl = decodeHudTransform(hudObj?.optJSONObject("move")),
                moveLeftButton = decodeHudTransform(hudObj?.optJSONObject("move_left")),
                moveRightButton = decodeHudTransform(hudObj?.optJSONObject("move_right")),
                fireButton = decodeHudTransform(hudObj?.optJSONObject("fire")),
                jumpButton = decodeHudTransform(hudObj?.optJSONObject("jump")),
                pauseButton = decodeHudTransform(hudObj?.optJSONObject("pause")),
                ability2Button = decodeHudTransform(hudObj?.optJSONObject("ability_2")),
                ability3Button = decodeHudTransform(hudObj?.optJSONObject("ability_3")),
                ability4Button = decodeHudTransform(hudObj?.optJSONObject("ability_4")),
                ability5Button = decodeHudTransform(hudObj?.optJSONObject("ability_5")),
                ability6Button = decodeHudTransform(hudObj?.optJSONObject("ability_6"))
            ),
            controlOpacity = cObj.optDouble("control_opacity", 0.85).toFloat().coerceIn(0.25f, 1f)
        )

        val gObj = root.getJSONObject("graphics")
        val advObj = gObj.optJSONObject("advanced")
        val quality = enumValueOrDefault(gObj.optString("quality"), GraphicsQuality.STANDARD)
        val defaultAdv = quality.profile.defaultAdvanced
        val advanced = if (advObj == null) defaultAdv else AdvancedGraphicsSettings(
            textureQuality = enumValueOrDefault(advObj.optString("texture_quality"), defaultAdv.textureQuality),
            shadowQuality = enumValueOrDefault(advObj.optString("shadow_quality"), defaultAdv.shadowQuality),
            antiAliasing = enumValueOrDefault(advObj.optString("anti_aliasing"), defaultAdv.antiAliasing),
            anisotropicFiltering = enumValueOrDefault(advObj.optString("anisotropic_filtering"), defaultAdv.anisotropicFiltering),
            ambientOcclusion = enumValueOrDefault(advObj.optString("ambient_occlusion"), defaultAdv.ambientOcclusion),
            lightingQuality = enumValueOrDefault(advObj.optString("lighting_quality"), defaultAdv.lightingQuality),
            particleQuality = enumValueOrDefault(advObj.optString("particle_quality"), defaultAdv.particleQuality),
            viewDistance = enumValueOrDefault(advObj.optString("view_distance"), defaultAdv.viewDistance),
            reflectionQuality = enumValueOrDefault(advObj.optString("reflection_quality"), defaultAdv.reflectionQuality),
            postProcessing = PostProcessingSettings(
                bloom = enumValueOrDefault(advObj.optString("bloom"), defaultAdv.postProcessing.bloom),
                motionBlur = advObj.optBoolean("motion_blur", defaultAdv.postProcessing.motionBlur),
                depthOfField = advObj.optBoolean("depth_of_field", defaultAdv.postProcessing.depthOfField),
                colorGrading = enumValueOrDefault(advObj.optString("color_grading"), defaultAdv.postProcessing.colorGrading)
            ),
            environmentalEffects = EnvironmentalEffectsSettings(
                fogQuality = enumValueOrDefault(advObj.optString("fog_quality"), defaultAdv.environmentalEffects.fogQuality),
                atmosphericEffects = enumValueOrDefault(advObj.optString("atmospheric_effects"), defaultAdv.environmentalEffects.atmosphericEffects),
                weatherEffects = enumValueOrDefault(advObj.optString("weather_effects"), defaultAdv.environmentalEffects.weatherEffects),
                environmentalParticles = enumValueOrDefault(advObj.optString("environmental_particles"), defaultAdv.environmentalEffects.environmentalParticles)
            )
        )
        val graphics = GraphicsSettingsState(
            quality = quality,
            targetFps = enumValueOrDefault(gObj.optString("target_fps"), TargetFps.FPS_60),
            shadowsEnabled = gObj.optBoolean("shadows_enabled", true),
            advanced = advanced,
            dynamicResolutionEnabled = gObj.optBoolean("dynamic_resolution_enabled", true),
            autoFpsFallbackEnabled = gObj.optBoolean("auto_fps_fallback_enabled", false),
            showPerformanceOverlay = gObj.optBoolean("show_performance_overlay", false)
        )

        val sObj = root.getJSONObject("sound")
        fun decodeCh(key: String, def: SoundChannelState): SoundChannelState {
            val o = sObj.optJSONObject(key) ?: return def
            return SoundChannelState(
                enabled = o.optBoolean("enabled", def.enabled),
                volume = o.optInt("volume", def.volume).coerceIn(0, 100)
            )
        }
        val defSnd = SoundSettingsState()
        val sound = SoundSettingsState(
            masterEnabled = sObj.optBoolean("master_enabled", defSnd.masterEnabled),
            masterVolume = sObj.optInt("master_volume", defSnd.masterVolume).coerceIn(0, 100),
            backgroundMusic = decodeCh("background_music", defSnd.backgroundMusic),
            characterSounds = decodeCh("character_sounds", defSnd.characterSounds),
            jumpSounds = decodeCh("jump_sounds", defSnd.jumpSounds),
            landingSounds = decodeCh("landing_sounds", defSnd.landingSounds),
            combatSounds = decodeCh("combat_sounds", defSnd.combatSounds),
            enemySounds = decodeCh("enemy_sounds", defSnd.enemySounds),
            environmentSounds = decodeCh("environment_sounds", defSnd.environmentSounds),
            uiSounds = decodeCh("ui_sounds", defSnd.uiSounds),
            rewardSounds = decodeCh("reward_sounds", defSnd.rewardSounds)
        )

        val vObj = root.getJSONObject("vibration")
        val vib = VibrationSettingsState(
            masterEnabled = vObj.optBoolean("master_enabled", true),
            intensity = vObj.optInt("intensity", 75).coerceIn(0, 100),
            gameStart = vObj.optBoolean("game_start", true),
            characterJump = vObj.optBoolean("character_jump", true),
            landing = vObj.optBoolean("landing", true),
            takingDamage = vObj.optBoolean("taking_damage", true),
            characterDeath = vObj.optBoolean("character_death", true),
            enemyDefeated = vObj.optBoolean("enemy_defeated", true),
            levelCompleted = vObj.optBoolean("level_completed", true),
            rewardCollected = vObj.optBoolean("reward_collected", true),
            buttonInteraction = vObj.optBoolean("button_interaction", true)
        )

        val nObj = root.getJSONObject("notifications")
        val notif = NotificationSettingsState(
            masterEnabled = nObj.optBoolean("master_enabled", true),
            gameUpdates = nObj.optBoolean("game_updates", true),
            newEvents = nObj.optBoolean("new_events", true),
            missionRewards = nObj.optBoolean("mission_rewards", true),
            dailyRewards = nObj.optBoolean("daily_rewards", true),
            specialAnnouncements = nObj.optBoolean("special_announcements", true)
        )

        return GameSettings(
            controls = controls,
            graphics = graphics,
            sound = sound,
            vibration = vib,
            notifications = notif
        )
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String, fallback: T): T {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return fallback
        return enumValues<T>().firstOrNull { it.name.equals(cleaned, ignoreCase = true) } ?: fallback
    }
}
