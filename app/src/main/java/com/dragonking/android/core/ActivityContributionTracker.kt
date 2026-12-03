package com.dragonking.android.core

import com.dragonking.android.backend.ActivityContributionPayload
import com.dragonking.android.backend.Stage5ModeKind
import kotlin.math.abs
import kotlin.math.max

/**
 * Stage 5 (Features 41 & 42) Gameplay Contribution & Anti-Farming / AFK Telemetry Tracker.
 *
 * - Forward progress is strictly monotonic (`maxForwardX`): moving back and forth never increases XP.
 * - Enemies, coins/collectibles, objectives/checkpoints, secrets, and puzzles are deduplicated by ID.
 * - Spectators (`isSpectating == true`) and paused/menu states are explicitly exempt from AFK penalties.
 * - Repetitive single-button stationary macro spam without movement is flagged to prevent XP farming.
 */
class ActivityContributionTracker {
    var sessionKey: String = ""
        private set
    var modeKind: Stage5ModeKind = Stage5ModeKind.CAMPAIGN
        private set
    var levelId: String? = null
        private set
    var pvpMatchId: String? = null
        private set
    var campaignMatchId: String? = null
        private set

    private var spawnAnchorX: Float = 0f
    private var maxForwardDistancePx: Float = 0f
    private var lastMeaningfulX: Float = 0f

    private var warningSecondsThreshold: Float = 20f
    private var afkSecondsThreshold: Float = 35f

    private var idleTimerSeconds: Float = 0f
    private var meaningfulActions: Int = 0
    private val distinctInputs = LinkedHashSet<String>()
    private var lastInputTag: String? = null
    private var consecutiveSameInput: Int = 0
    private var maxConsecutiveSameInput: Int = 0

    private val enemyBasicIds = LinkedHashSet<String>()
    private val enemyEliteIds = LinkedHashSet<String>()
    private val bossIds = LinkedHashSet<String>()
    private val coinIds = LinkedHashSet<String>()
    private val objectiveIds = LinkedHashSet<String>()
    private val secretIds = LinkedHashSet<String>()
    private val puzzleIds = LinkedHashSet<String>()

    var afkWarningActive: Boolean = false
        private set
    var afkWarningRemainingSeconds: Int = 0
        private set
    var isFlaggedAfkThisRun: Boolean = false
        private set

    fun beginSession(
        sessionKey: String,
        modeKind: Stage5ModeKind,
        levelId: String? = null,
        pvpMatchId: String? = null,
        campaignMatchId: String? = null,
        spawnX: Float = 0f,
        warningSeconds: Int = 20,
        thresholdSeconds: Int = 35
    ) {
        this.sessionKey = sessionKey.trim()
        this.modeKind = modeKind
        this.levelId = levelId
        this.pvpMatchId = pvpMatchId
        this.campaignMatchId = campaignMatchId
        this.spawnAnchorX = spawnX
        this.maxForwardDistancePx = 0f
        this.lastMeaningfulX = spawnX
        this.warningSecondsThreshold = warningSeconds.coerceIn(5, 120).toFloat()
        this.afkSecondsThreshold = max(this.warningSecondsThreshold + 3f, thresholdSeconds.coerceIn(10, 180).toFloat())

        idleTimerSeconds = 0f
        meaningfulActions = 0
        distinctInputs.clear()
        lastInputTag = null
        consecutiveSameInput = 0
        maxConsecutiveSameInput = 0

        enemyBasicIds.clear()
        enemyEliteIds.clear()
        bossIds.clear()
        coinIds.clear()
        objectiveIds.clear()
        secretIds.clear()
        puzzleIds.clear()

        afkWarningActive = false
        afkWarningRemainingSeconds = 0
        isFlaggedAfkThisRun = false
    }

    fun updateThresholds(warningSeconds: Int, thresholdSeconds: Int) {
        this.warningSecondsThreshold = warningSeconds.coerceIn(5, 120).toFloat()
        this.afkSecondsThreshold = max(this.warningSecondsThreshold + 3f, thresholdSeconds.coerceIn(10, 180).toFloat())
    }

    fun recordFrameStep(
        dtSeconds: Float,
        playerX: Float,
        isPaused: Boolean,
        isSpectating: Boolean,
        hasMovementOrActionInput: Boolean,
        inputKindTag: String? = null
    ) {
        if (sessionKey.isBlank() || dtSeconds <= 0f) return

        // Strict Feature 42 exemption: Spectators and paused states never accrue AFK idle time.
        if (isSpectating || isPaused) {
            idleTimerSeconds = 0f
            afkWarningActive = false
            afkWarningRemainingSeconds = 0
            return
        }

        // Monotonic forward progression only (repeated left/right oscillations do not farm XP)
        val forwardFromSpawn = (playerX - spawnAnchorX).coerceAtLeast(0f)
        if (forwardFromSpawn > maxForwardDistancePx) {
            maxForwardDistancePx = forwardFromSpawn
        }

        val movedMeaningfully = abs(playerX - lastMeaningfulX) >= 8f
        if (movedMeaningfully) {
            lastMeaningfulX = playerX
        }

        if (!inputKindTag.isNullOrBlank()) {
            distinctInputs.add(inputKindTag)
            if (lastInputTag == inputKindTag) {
                consecutiveSameInput++
            } else {
                lastInputTag = inputKindTag
                consecutiveSameInput = 1
            }
            if (consecutiveSameInput > maxConsecutiveSameInput) {
                maxConsecutiveSameInput = consecutiveSameInput
            }
        }

        val suspiciousStationarySpam =
            !movedMeaningfully &&
                maxConsecutiveSameInput >= 24 &&
                distinctInputs.size < 2

        if ((movedMeaningfully || hasMovementOrActionInput) && !suspiciousStationarySpam) {
            idleTimerSeconds = 0f
            meaningfulActions++
        } else {
            idleTimerSeconds += dtSeconds
        }

        if (idleTimerSeconds >= afkSecondsThreshold) {
            isFlaggedAfkThisRun = true
            afkWarningActive = true
            afkWarningRemainingSeconds = 0
        } else if (idleTimerSeconds >= warningSecondsThreshold) {
            afkWarningActive = true
            afkWarningRemainingSeconds = max(1, (afkSecondsThreshold - idleTimerSeconds).toInt())
        } else {
            afkWarningActive = false
            afkWarningRemainingSeconds = 0
        }
    }

    fun recordGameplayEvent(event: GameplayEvent) {
        if (sessionKey.isBlank()) return
        when (event) {
            is GameplayEvent.EnemyDefeated -> enemyBasicIds.add("b_${event.enemyId}")
            is GameplayEvent.EliteDefeated -> enemyEliteIds.add("e_${event.enemyId}")
            is GameplayEvent.BossDefeated -> bossIds.add("boss_${event.bossId}")
            is GameplayEvent.CoinCollected -> coinIds.add(event.coinId)
            is GameplayEvent.CheckpointActivated -> objectiveIds.add("cp_${event.col}")
            is GameplayEvent.BrazierLit -> objectiveIds.add("br_${event.row}_${event.col}")
            is GameplayEvent.HiddenPassageOpened -> secretIds.add("sec_${event.row}_${event.col}")
            is GameplayEvent.SwitchActivated -> puzzleIds.add("sw_${event.switchId}_${event.gateId}")
            is GameplayEvent.ObjectDestroyed -> puzzleIds.add("obj_${event.objectId}")
            else -> Unit
        }
    }

    fun snapshotForwardDistancePx(): Double = maxForwardDistancePx.toDouble()

    fun hasPendingContributionData(): Boolean =
        maxForwardDistancePx > 0f ||
            enemyBasicIds.isNotEmpty() ||
            enemyEliteIds.isNotEmpty() ||
            bossIds.isNotEmpty() ||
            coinIds.isNotEmpty() ||
            objectiveIds.isNotEmpty() ||
            secretIds.isNotEmpty() ||
            puzzleIds.isNotEmpty()

    fun buildPayload(
        isSpectator: Boolean = false,
        isLosingTeam: Boolean = false
    ): ActivityContributionPayload = ActivityContributionPayload(
        sessionKey = sessionKey,
        modeKind = modeKind,
        levelId = levelId,
        pvpMatchId = pvpMatchId,
        campaignMatchId = campaignMatchId,
        maxForwardX = maxForwardDistancePx.toDouble(),
        enemyBasicIds = enemyBasicIds.toList(),
        enemyEliteIds = enemyEliteIds.toList(),
        bossIds = bossIds.toList(),
        coinIds = coinIds.toList(),
        objectiveIds = objectiveIds.toList(),
        secretIds = secretIds.toList(),
        puzzleIds = puzzleIds.toList(),
        idleSeconds = idleTimerSeconds.toInt(),
        meaningfulActions = meaningfulActions,
        distinctInputKinds = distinctInputs.size,
        maxConsecutiveSameInput = maxConsecutiveSameInput,
        isSpectator = isSpectator,
        isLosingTeam = isLosingTeam
    )

    fun clear() {
        sessionKey = ""
        pvpMatchId = null
        campaignMatchId = null
        maxForwardDistancePx = 0f
        idleTimerSeconds = 0f
        afkWarningActive = false
        afkWarningRemainingSeconds = 0
        isFlaggedAfkThisRun = false
        enemyBasicIds.clear()
        enemyEliteIds.clear()
        bossIds.clear()
        coinIds.clear()
        objectiveIds.clear()
        secretIds.clear()
        puzzleIds.clear()
        distinctInputs.clear()
    }
}
