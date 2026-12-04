package com.dragonking.android.progression

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.progression.localdb.DragonKingDatabase
import com.dragonking.android.progression.localdb.LocalDbMapper
import com.dragonking.android.progression.localdb.PlayerLocalDao
import com.dragonking.android.ui.PlayerProfileStats
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Context.dragonPlayerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dragon_king_player_data"
)

data class PersistedPlayerBundle(
    val progression: PlayerProgressionState,
    val profileStats: PlayerProfileStats = PlayerProfileStats(),
    val bestStarsByLevel: Map<String, Int> = emptyMap(),
    val unlockedLevelIds: Set<String> = setOf(LevelRegistry.defaultLevel.config.id),
    val account: LocalPlayerAccount = LocalPlayerAccount(),
    val knownLocalUsernames: Set<String> = emptySet()
)

/**
 * Local Room SQLite-backed persistence (`DragonKingDatabase`) for Account, Characters, Inventory,
 * Wallet, Events, Daily Missions, Mail, Level Progress, and Player Profile stats.
 * Automatically migrates any pre-existing DataStore records once on first startup, serializes all
 * database operations with a Mutex on Dispatchers.IO, and falls back to in-memory storage when
 * constructed without a Context (e.g. JVM unit tests).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerDataRepository(
    context: Context? = null,
    private val dateProvider: () -> String = { currentLocalDateKey() }
) {
    private val appContext: Context? = context?.applicationContext
    private val legacyDataStore: DataStore<Preferences>? = appContext?.dragonPlayerDataStore
    private val dao: PlayerLocalDao? by lazy {
        appContext?.let { DragonKingDatabase.getInstance(it).playerLocalDao() }
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val dbMutex = Mutex()
    @Volatile
    private var legacyMigrationChecked = false
    private val memoryBundle = MutableStateFlow(defaultInitialBundle())

    fun defaultInitialState(): PlayerProgressionState {
        val today = dateProvider()
        return PlayerProgressionState(dailyDateKey = today)
    }

    fun defaultInitialBundle(): PersistedPlayerBundle {
        return PersistedPlayerBundle(
            progression = defaultInitialState(),
            profileStats = PlayerProfileStats(),
            bestStarsByLevel = emptyMap(),
            unlockedLevelIds = setOf(LevelRegistry.defaultLevel.config.id)
        )
    }

    private suspend fun ensureLegacyMigratedLocked(localDao: PlayerLocalDao) {
        if (legacyMigrationChecked) return
        val existingAcc = localDao.getAccount()
        val existingProg = localDao.getProgression()
        if (existingAcc == null && existingProg == null) {
            val legacyStore = legacyDataStore
            if (legacyStore != null) {
                val prefs = runCatching { legacyStore.data.first() }.getOrNull()
                if (prefs != null && prefs.asMap().isNotEmpty()) {
                    val migrated = decodeBundle(prefs, dateProvider())
                    val snap = LocalDbMapper.toEntities(migrated)
                    localDao.saveFullBundle(
                        account = snap.account,
                        progression = snap.progression,
                        stats = snap.stats,
                        levels = snap.levels,
                        usernames = snap.usernames
                    )
                }
            }
        }
        legacyMigrationChecked = true
    }

    private suspend fun readBundleLocked(localDao: PlayerLocalDao): PersistedPlayerBundle {
        ensureLegacyMigratedLocked(localDao)
        return LocalDbMapper.fromEntities(
            accountEntity = localDao.getAccount(),
            progressionEntity = localDao.getProgression(),
            statsEntity = localDao.getProfileStats(),
            levelEntities = localDao.getLevelProgress(),
            usernameEntities = localDao.getKnownUsernames(),
            todayDateKey = dateProvider(),
            normalizeForDate = ::normalizeForDate
        )
    }

    private suspend fun writeBundleLocked(localDao: PlayerLocalDao, bundle: PersistedPlayerBundle) {
        ensureLegacyMigratedLocked(localDao)
        var effectiveBundle = bundle
        // Never allow an uninitialized/blank account write to erase an already persisted account in LocalDB
        if (!effectiveBundle.account.hasValidAccount) {
            val existingAcc = localDao.getAccount()
            if (existingAcc != null && existingAcc.accountCreated && existingAcc.username.isNotBlank()) {
                val existingDomain = LocalDbMapper.fromEntities(
                    accountEntity = existingAcc,
                    progressionEntity = null,
                    statsEntity = null,
                    levelEntities = emptyList(),
                    usernameEntities = localDao.getKnownUsernames(),
                    todayDateKey = dateProvider(),
                    normalizeForDate = ::normalizeForDate
                )
                effectiveBundle = effectiveBundle.copy(
                    account = existingDomain.account,
                    knownLocalUsernames = effectiveBundle.knownLocalUsernames + existingDomain.knownLocalUsernames
                )
            }
        }
        memoryBundle.value = effectiveBundle
        val snap = LocalDbMapper.toEntities(effectiveBundle)
        localDao.saveFullBundle(
            account = snap.account,
            progression = snap.progression,
            stats = snap.stats,
            levels = snap.levels,
            usernames = snap.usernames
        )
    }

    fun observe(onLoaded: (PlayerProgressionState) -> Unit) {
        val localDao = dao ?: return
        ioScope.launch {
            runCatching {
                dbMutex.withLock { ensureLegacyMigratedLocked(localDao) }
                combine(
                    localDao.observeAccount(),
                    localDao.observeProgression(),
                    localDao.observeProfileStats(),
                    localDao.observeLevelProgress(),
                    localDao.observeKnownUsernames()
                ) { acc, prog, stats, levels, usernames ->
                    LocalDbMapper.fromEntities(
                        accountEntity = acc,
                        progressionEntity = prog,
                        statsEntity = stats,
                        levelEntities = levels,
                        usernameEntities = usernames,
                        todayDateKey = dateProvider(),
                        normalizeForDate = ::normalizeForDate
                    ).progression
                }.distinctUntilChanged().collect { loaded ->
                    onLoaded(loaded)
                }
            }
        }
    }

    fun observeBundle(onLoaded: (PersistedPlayerBundle) -> Unit) {
        val localDao = dao ?: return
        ioScope.launch {
            runCatching {
                dbMutex.withLock { ensureLegacyMigratedLocked(localDao) }
                combine(
                    localDao.observeAccount(),
                    localDao.observeProgression(),
                    localDao.observeProfileStats(),
                    localDao.observeLevelProgress(),
                    localDao.observeKnownUsernames()
                ) { acc, prog, stats, levels, usernames ->
                    LocalDbMapper.fromEntities(
                        accountEntity = acc,
                        progressionEntity = prog,
                        statsEntity = stats,
                        levelEntities = levels,
                        usernameEntities = usernames,
                        todayDateKey = dateProvider(),
                        normalizeForDate = ::normalizeForDate
                    )
                }.distinctUntilChanged().collect { loaded ->
                    memoryBundle.value = loaded
                    onLoaded(loaded)
                }
            }
        }
    }

    suspend fun loadInitial(): PlayerProgressionState {
        return loadInitialBundle().progression
    }

    suspend fun loadInitialBundle(): PersistedPlayerBundle {
        val localDao = dao ?: return memoryBundle.value
        return withContext(Dispatchers.IO) {
            runCatching {
                dbMutex.withLock {
                    readBundleLocked(localDao).also { memoryBundle.value = it }
                }
            }.getOrDefault(defaultInitialBundle())
        }
    }

    fun save(state: PlayerProgressionState) {
        val nextBundle = memoryBundle.value.copy(progression = state)
        memoryBundle.value = nextBundle
        val localDao = dao ?: return
        ioScope.launch {
            runCatching {
                dbMutex.withLock {
                    val current = readBundleLocked(localDao)
                    writeBundleLocked(localDao, current.copy(progression = state))
                }
            }
        }
    }

    fun saveBundle(bundle: PersistedPlayerBundle) {
        memoryBundle.value = bundle
        val localDao = dao ?: return
        ioScope.launch {
            runCatching {
                dbMutex.withLock {
                    writeBundleLocked(localDao, bundle)
                }
            }
        }
    }

    suspend fun saveBundleAwait(bundle: PersistedPlayerBundle) {
        memoryBundle.value = bundle
        val localDao = dao ?: return
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                writeBundleLocked(localDao, bundle)
            }
        }
    }

    /**
     * Atomically replaces all local Room persistence tables with a validated backup bundle,
     * preserving the restored player_id UUID and clearing any previous profile rows.
     */
    suspend fun replaceBundleFromRestoreAwait(bundle: PersistedPlayerBundle) {
        memoryBundle.value = bundle
        val localDao = dao ?: return
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                legacyMigrationChecked = true
                val snap = LocalDbMapper.toEntities(bundle)
                localDao.replaceAllDataFromRestore(
                    account = snap.account,
                    progression = snap.progression,
                    stats = snap.stats,
                    levels = snap.levels,
                    usernames = snap.usernames
                )
            }
        }
    }

    suspend fun clearAccountForSwitch() {
        memoryBundle.value = defaultInitialBundle()
        val localDao = dao ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                dbMutex.withLock {
                    localDao.clearPlayerSessionData()
                }
            }
        }
    }

    fun currentDateKey(): String = dateProvider()

    companion object {
        private val WALLET_COINS = intPreferencesKey("wallet_coins")
        private val WALLET_GEMS = intPreferencesKey("wallet_gems")
        private val EQUIPPED_CHAR_ID = stringPreferencesKey("equipped_character_id")
        private val RED_DRAGON_LEVEL = intPreferencesKey("char_level_red_dragon")
        private val OWNED_ITEMS = stringSetPreferencesKey("owned_item_ids")
        private val EQUIPPED_COSMETIC_ID = stringPreferencesKey("equipped_cosmetic_id")

        private val DAILY_DATE_KEY = stringPreferencesKey("daily_date_key")
        private val DAILY_LOGIN_STREAK = intPreferencesKey("daily_login_streak")
        private val DAILY_LOGIN_LAST_DATE = stringPreferencesKey("daily_login_last_date")
        private val DAILY_CLAIMED_IDS = stringSetPreferencesKey("daily_claimed_ids")
        private val DAILY_MISSION_PROGRESS = stringSetPreferencesKey("daily_mission_progress_entries")

        private val ACT_COINS = intPreferencesKey("act_coins_collected")
        private val ACT_ENEMIES = intPreferencesKey("act_enemies_defeated")
        private val ACT_CLEARS = intPreferencesKey("act_level_clears")

        private val MAIL_READ_IDS = stringSetPreferencesKey("mail_read_ids")
        private val MAIL_CLAIMED_IDS = stringSetPreferencesKey("mail_claimed_ids")
        private val MAIL_DELETED_IDS = stringSetPreferencesKey("mail_deleted_ids")
        private val EVENTS_SEEN_TODAY = booleanPreferencesKey("events_seen_today")

        // Player Profile stats & stage stars
        private val PROF_PLAYER_ID = stringPreferencesKey("profile_player_id")
        private val PROF_ACCOUNT_LEVEL = intPreferencesKey("profile_account_level")
        private val PROF_CURRENT_XP = intPreferencesKey("profile_current_xp")
        private val PROF_NEXT_LEVEL_XP = intPreferencesKey("profile_next_level_xp")
        private val PROF_PLAY_TIME_SECS = floatPreferencesKey("profile_play_time_secs")
        private val PROF_TOTAL_COINS = intPreferencesKey("profile_total_coins")
        private val PROF_TOTAL_ENEMIES = intPreferencesKey("profile_total_enemies")
        private val PROF_TOTAL_CRATES = intPreferencesKey("profile_total_crates")
        private val PROF_TOTAL_BRAZIERS = intPreferencesKey("profile_total_braziers")
        private val PROF_TOTAL_CLEARS = intPreferencesKey("profile_total_clears")
        private val BEST_STARS_ENTRIES = stringSetPreferencesKey("best_stars_entries")
        private val UNLOCKED_LEVEL_IDS = stringSetPreferencesKey("unlocked_level_ids")

        // Offline Guest / Local Account fields (future-ready for Google/Email linking)
        private val ACCOUNT_PLAYER_ID = stringPreferencesKey("account_player_id")
        private val ACCOUNT_USERNAME = stringPreferencesKey("account_username")
        private val ACCOUNT_AGE = intPreferencesKey("account_age")
        private val ACCOUNT_CREATED = booleanPreferencesKey("account_created")
        private val ACCOUNT_AUTH_PROVIDER = stringPreferencesKey("account_auth_provider")
        private val ACCOUNT_CREATED_AT = longPreferencesKey("account_created_at_ms")
        private val KNOWN_LOCAL_USERNAMES = stringSetPreferencesKey("known_local_usernames")

        fun currentLocalDateKey(nowMillis: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return fmt.format(Date(nowMillis))
        }

        fun previousLocalDateKey(dateKey: String): String? {
            return runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                val parsed = fmt.parse(dateKey) ?: return null
                val cal = Calendar.getInstance().apply {
                    time = parsed
                    add(Calendar.DAY_OF_YEAR, -1)
                }
                fmt.format(cal.time)
            }.getOrNull()
        }

        fun normalizeForDate(
            state: PlayerProgressionState,
            todayDateKey: String
        ): PlayerProgressionState {
            if (state.dailyDateKey == todayDateKey) return state
            val yesterday = previousLocalDateKey(todayDateKey)
            val nextStreak = when {
                state.dailyLoginLastClaimedDate == todayDateKey -> state.dailyLoginStreak
                yesterday != null && state.dailyLoginLastClaimedDate == yesterday ->
                    (state.dailyLoginStreak + 1).coerceAtLeast(1)
                else -> 1
            }
            return state.copy(
                dailyDateKey = todayDateKey,
                dailyLoginStreak = nextStreak,
                dailyMissionProgress = emptyMap(),
                dailyMissionClaimed = emptySet(),
                seenEventsTabToday = false
            )
        }

        fun decode(prefs: Preferences, todayDateKey: String): PlayerProgressionState {
            val defaults = PlayerProgressionState(dailyDateKey = todayDateKey)
            val progressMap = (prefs[DAILY_MISSION_PROGRESS] ?: emptySet())
                .mapNotNull { entry ->
                    val idx = entry.indexOf('=')
                    if (idx <= 0) null
                    else {
                        val key = entry.substring(0, idx)
                        val v = entry.substring(idx + 1).toIntOrNull()
                        if (v != null) key to v.coerceAtLeast(0) else null
                    }
                }
                .toMap()

            val equippedChar = prefs[EQUIPPED_CHAR_ID]
                ?.takeIf { PlayerCatalog.findCharacter(it) != null }
                ?: defaults.equippedCharacterId
            val redLevel = (prefs[RED_DRAGON_LEVEL] ?: 1).coerceIn(1, 3)

            val owned = (prefs[OWNED_ITEMS] ?: defaults.ownedItemIds) +
                setOf(PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID, PlayerCatalog.COSMETIC_CLASSIC_SCALES)

            val rawCosmetic = prefs[EQUIPPED_COSMETIC_ID]
            val equippedCosmetic = when {
                rawCosmetic == null -> defaults.equippedCosmeticId
                rawCosmetic.isEmpty() -> null
                rawCosmetic in owned -> rawCosmetic
                else -> defaults.equippedCosmeticId
            }

            val raw = PlayerProgressionState(
                wallet = PlayerWallet(
                    coins = (prefs[WALLET_COINS] ?: 0).coerceAtLeast(0),
                    gems = (prefs[WALLET_GEMS] ?: 0).coerceAtLeast(0)
                ),
                equippedCharacterId = equippedChar,
                characters = mapOf(
                    DragonRegistry.RED_DRAGON.id to CharacterProgressionEntry(
                        characterId = DragonRegistry.RED_DRAGON.id,
                        level = redLevel,
                        owned = true
                    )
                ),
                ownedItemIds = owned,
                equippedCosmeticId = equippedCosmetic,
                dailyDateKey = prefs[DAILY_DATE_KEY] ?: todayDateKey,
                dailyLoginStreak = (prefs[DAILY_LOGIN_STREAK] ?: 1).coerceAtLeast(1),
                dailyLoginLastClaimedDate = prefs[DAILY_LOGIN_LAST_DATE]?.takeIf { it.isNotEmpty() },
                dailyMissionProgress = progressMap,
                dailyMissionClaimed = prefs[DAILY_CLAIMED_IDS] ?: emptySet(),
                activityCoinsCollected = (prefs[ACT_COINS] ?: 0).coerceAtLeast(0),
                activityEnemiesDefeated = (prefs[ACT_ENEMIES] ?: 0).coerceAtLeast(0),
                activityLevelClears = (prefs[ACT_CLEARS] ?: 0).coerceAtLeast(0),
                readMailIds = prefs[MAIL_READ_IDS] ?: emptySet(),
                claimedMailIds = prefs[MAIL_CLAIMED_IDS] ?: emptySet(),
                deletedMailIds = prefs[MAIL_DELETED_IDS] ?: emptySet(),
                seenEventsTabToday = prefs[EVENTS_SEEN_TODAY] ?: false
            )
            return normalizeForDate(raw, todayDateKey)
        }

        fun decodeBundle(prefs: Preferences, todayDateKey: String): PersistedPlayerBundle {
            val progression = decode(prefs, todayDateKey)
            val defaults = PlayerProfileStats()
            val stats = PlayerProfileStats(
                playerId = prefs[PROF_PLAYER_ID] ?: defaults.playerId,
                accountLevel = (prefs[PROF_ACCOUNT_LEVEL] ?: defaults.accountLevel).coerceAtLeast(1),
                currentXp = (prefs[PROF_CURRENT_XP] ?: defaults.currentXp).coerceAtLeast(0),
                nextLevelXp = (prefs[PROF_NEXT_LEVEL_XP] ?: defaults.nextLevelXp).coerceAtLeast(1),
                totalPlayTimeSeconds = (prefs[PROF_PLAY_TIME_SECS] ?: 0f).coerceAtLeast(0f),
                totalCoinsCollected = (prefs[PROF_TOTAL_COINS] ?: progression.activityCoinsCollected).coerceAtLeast(0),
                totalEnemiesDefeated = (prefs[PROF_TOTAL_ENEMIES] ?: progression.activityEnemiesDefeated).coerceAtLeast(0),
                totalCratesBurned = (prefs[PROF_TOTAL_CRATES] ?: 0).coerceAtLeast(0),
                totalBraziersLit = (prefs[PROF_TOTAL_BRAZIERS] ?: 0).coerceAtLeast(0),
                totalLevelClears = (prefs[PROF_TOTAL_CLEARS] ?: progression.activityLevelClears).coerceAtLeast(0)
            )
            val bestStars = (prefs[BEST_STARS_ENTRIES] ?: emptySet())
                .mapNotNull { entry ->
                    val idx = entry.indexOf('=')
                    if (idx <= 0) null
                    else {
                        val key = entry.substring(0, idx)
                        val v = entry.substring(idx + 1).toIntOrNull()
                        if (v != null) key to v.coerceIn(0, 3) else null
                    }
                }
                .toMap()
            val unlocked = (prefs[UNLOCKED_LEVEL_IDS] ?: emptySet()) +
                setOf(LevelRegistry.defaultLevel.config.id)
            val providerName = prefs[ACCOUNT_AUTH_PROVIDER]
            val provider = providerName?.let { runCatching { AuthProvider.valueOf(it) }.getOrNull() }
                ?: AuthProvider.NONE
            val accountUsername = prefs[ACCOUNT_USERNAME].orEmpty()
            val accountPlayerId = prefs[ACCOUNT_PLAYER_ID]?.takeIf { it.isNotBlank() } ?: stats.playerId
            val account = LocalPlayerAccount(
                playerId = if (prefs[ACCOUNT_CREATED] == true) accountPlayerId else "",
                username = accountUsername,
                age = (prefs[ACCOUNT_AGE] ?: 0).coerceAtLeast(0),
                accountCreated = prefs[ACCOUNT_CREATED] ?: false,
                authProvider = provider,
                createdAtEpochMillis = (prefs[ACCOUNT_CREATED_AT] ?: 0L).coerceAtLeast(0L)
            )
            val normalizedSavedName = if (account.hasValidAccount) {
                setOf(account.username.lowercase(Locale.US))
            } else {
                emptySet()
            }
            val knownUsernames = (prefs[KNOWN_LOCAL_USERNAMES] ?: emptySet())
                .map { it.lowercase(Locale.US) }
                .toSet() + normalizedSavedName
            val syncedStats = if (account.hasValidAccount) {
                stats.copy(playerId = account.playerId)
            } else {
                stats
            }
            return PersistedPlayerBundle(
                progression = progression,
                profileStats = syncedStats,
                bestStarsByLevel = bestStars,
                unlockedLevelIds = unlocked,
                account = account,
                knownLocalUsernames = knownUsernames
            )
        }

        fun encode(prefs: MutablePreferences, state: PlayerProgressionState) {
            prefs[WALLET_COINS] = state.wallet.coins
            prefs[WALLET_GEMS] = state.wallet.gems
            prefs[EQUIPPED_CHAR_ID] = state.equippedCharacterId
            prefs[RED_DRAGON_LEVEL] = state.characterLevel(DragonRegistry.RED_DRAGON.id)
            prefs[OWNED_ITEMS] = state.ownedItemIds
            prefs[EQUIPPED_COSMETIC_ID] = state.equippedCosmeticId ?: ""

            prefs[DAILY_DATE_KEY] = state.dailyDateKey
            prefs[DAILY_LOGIN_STREAK] = state.dailyLoginStreak
            prefs[DAILY_LOGIN_LAST_DATE] = state.dailyLoginLastClaimedDate ?: ""
            prefs[DAILY_CLAIMED_IDS] = state.dailyMissionClaimed
            prefs[DAILY_MISSION_PROGRESS] = state.dailyMissionProgress.entries
                .map { "${it.key}=${it.value}" }
                .toSet()

            prefs[ACT_COINS] = state.activityCoinsCollected
            prefs[ACT_ENEMIES] = state.activityEnemiesDefeated
            prefs[ACT_CLEARS] = state.activityLevelClears

            prefs[MAIL_READ_IDS] = state.readMailIds
            prefs[MAIL_CLAIMED_IDS] = state.claimedMailIds
            prefs[MAIL_DELETED_IDS] = state.deletedMailIds
            prefs[EVENTS_SEEN_TODAY] = state.seenEventsTabToday
        }

        fun encodeBundle(prefs: MutablePreferences, bundle: PersistedPlayerBundle) {
            encode(prefs, bundle.progression)
            val stats = bundle.profileStats
            prefs[PROF_PLAYER_ID] = stats.playerId
            prefs[PROF_ACCOUNT_LEVEL] = stats.accountLevel
            prefs[PROF_CURRENT_XP] = stats.currentXp
            prefs[PROF_NEXT_LEVEL_XP] = stats.nextLevelXp
            prefs[PROF_PLAY_TIME_SECS] = stats.totalPlayTimeSeconds
            prefs[PROF_TOTAL_COINS] = stats.totalCoinsCollected
            prefs[PROF_TOTAL_ENEMIES] = stats.totalEnemiesDefeated
            prefs[PROF_TOTAL_CRATES] = stats.totalCratesBurned
            prefs[PROF_TOTAL_BRAZIERS] = stats.totalBraziersLit
            prefs[PROF_TOTAL_CLEARS] = stats.totalLevelClears
            prefs[BEST_STARS_ENTRIES] = bundle.bestStarsByLevel.entries
                .map { "${it.key}=${it.value}" }
                .toSet()
            prefs[UNLOCKED_LEVEL_IDS] = bundle.unlockedLevelIds

            val acc = bundle.account
            prefs[ACCOUNT_PLAYER_ID] = acc.playerId
            prefs[ACCOUNT_USERNAME] = acc.username
            prefs[ACCOUNT_AGE] = acc.age
            prefs[ACCOUNT_CREATED] = acc.accountCreated
            prefs[ACCOUNT_AUTH_PROVIDER] = acc.authProvider.name
            prefs[ACCOUNT_CREATED_AT] = acc.createdAtEpochMillis
            val known = bundle.knownLocalUsernames.map { it.lowercase(Locale.US) }.toMutableSet()
            if (acc.username.isNotBlank()) {
                known += acc.username.lowercase(Locale.US)
            }
            prefs[KNOWN_LOCAL_USERNAMES] = known
        }
    }
}
