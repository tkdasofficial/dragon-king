package com.dragonking.android.entities.dragons

import com.dragonking.android.core.GameConstants

const val MAX_SPECIAL_ABILITY_SLOTS = 6

enum class AbilityActivationMode {
    HOLD,
    TRIGGER
}

enum class DragonAbilityIconKind {
    FIRE_BREATH,
    TAIL_SWIPE,
    FIRE_BLAST,
    WING_DASH,
    MAGMA_ROAR,
    SKY_NOVA
}

data class DragonAbilityDefinition(
    val id: String,
    val slotIndex: Int,
    val name: String,
    val cooldownSeconds: Float,
    val activationMode: AbilityActivationMode,
    val iconKind: DragonAbilityIconKind,
    val unlockedFromStart: Boolean = true
) {
    init {
        require(slotIndex in 0 until MAX_SPECIAL_ABILITY_SLOTS) {
            "Ability slotIndex must be within 0..${MAX_SPECIAL_ABILITY_SLOTS - 1}, got $slotIndex"
        }
    }
}

data class CharacterAbilityProfile(
    val dragonId: String,
    val abilities: List<DragonAbilityDefinition>
) {
    val unlockedAbilities: List<DragonAbilityDefinition> = abilities
        .filter { it.unlockedFromStart && it.slotIndex in 0 until MAX_SPECIAL_ABILITY_SLOTS }
        .sortedBy { it.slotIndex }
        .distinctBy { it.slotIndex }
}

object DragonAbilityRegistry {
    val NORMAL_FIRE_BREATH = DragonAbilityDefinition(
        id = "normal_fire_breath",
        slotIndex = 0,
        name = "Normal Fire Breath",
        cooldownSeconds = GameConstants.NORMAL_FIRE_COOLDOWN,
        activationMode = AbilityActivationMode.HOLD,
        iconKind = DragonAbilityIconKind.FIRE_BREATH,
        unlockedFromStart = true
    )

    val TAIL_SWIPE = DragonAbilityDefinition(
        id = "tail_swipe",
        slotIndex = 1,
        name = "Tail Swipe",
        cooldownSeconds = GameConstants.TAIL_SWIPE_COOLDOWN,
        activationMode = AbilityActivationMode.TRIGGER,
        iconKind = DragonAbilityIconKind.TAIL_SWIPE,
        unlockedFromStart = true
    )

    val DRAGON_FIRE_BLAST = DragonAbilityDefinition(
        id = "dragon_fire_blast",
        slotIndex = 2,
        name = "Dragon Fire Blast",
        cooldownSeconds = GameConstants.FIRE_BLAST_COOLDOWN,
        activationMode = AbilityActivationMode.TRIGGER,
        iconKind = DragonAbilityIconKind.FIRE_BLAST,
        unlockedFromStart = true
    )

    val RED_DRAGON_PROFILE = CharacterAbilityProfile(
        dragonId = DragonRegistry.RED_DRAGON.id,
        abilities = listOf(
            NORMAL_FIRE_BREATH,
            TAIL_SWIPE,
            DRAGON_FIRE_BLAST
        )
    )

    private val EXTENDED_SLOT_TEMPLATES = listOf(
        NORMAL_FIRE_BREATH,
        TAIL_SWIPE,
        DRAGON_FIRE_BLAST,
        DragonAbilityDefinition(
            id = "wing_dash",
            slotIndex = 3,
            name = "Wing Dash",
            cooldownSeconds = 2.0f,
            activationMode = AbilityActivationMode.TRIGGER,
            iconKind = DragonAbilityIconKind.WING_DASH,
            unlockedFromStart = true
        ),
        DragonAbilityDefinition(
            id = "magma_roar",
            slotIndex = 4,
            name = "Magma Roar",
            cooldownSeconds = 4.0f,
            activationMode = AbilityActivationMode.TRIGGER,
            iconKind = DragonAbilityIconKind.MAGMA_ROAR,
            unlockedFromStart = true
        ),
        DragonAbilityDefinition(
            id = "sky_nova",
            slotIndex = 5,
            name = "Sky Nova",
            cooldownSeconds = 6.0f,
            activationMode = AbilityActivationMode.TRIGGER,
            iconKind = DragonAbilityIconKind.SKY_NOVA,
            unlockedFromStart = true
        )
    )

    fun forDragon(dragonId: String): CharacterAbilityProfile = when (dragonId) {
        DragonRegistry.RED_DRAGON.id -> RED_DRAGON_PROFILE
        else -> RED_DRAGON_PROFILE
    }

    fun profileWithUnlockedCount(
        dragonId: String = DragonRegistry.RED_DRAGON.id,
        unlockedCount: Int
    ): CharacterAbilityProfile {
        val count = unlockedCount.coerceIn(0, MAX_SPECIAL_ABILITY_SLOTS)
        return CharacterAbilityProfile(
            dragonId = dragonId,
            abilities = EXTENDED_SLOT_TEMPLATES.take(count)
        )
    }
}
