package com.unciv.quicktweaks.eatch2

import com.unciv.logic.civilization.Civilization
import com.unciv.models.stats.Stats
import com.unciv.quicktweaks.datch6.CampaignVictoryEvent
import yairm210.purity.annotations.Readonly

/** Small bonuses for existing decisions, driven by the enabled campaign objectives. */
object VictoryPriorities {
    const val DEMANDED_LUXURY_PRIORITY = 3f
    const val MISSIONARY_TARGET_PRIORITY = 4
    private const val YIELD_WEIGHT = 1.6f

    @Readonly
    fun pursuesReligion(civ: Civilization): Boolean =
        civ.gameInfo.quickTweaks?.religiousVictory == true && civ.isAI() && civ.isMajorCiv() &&
            civ.gameInfo.isReligionEnabled() && civ.gameInfo.victoryData == null

    @Readonly
    fun needsCelebrations(civ: Civilization): Boolean {
        val rule = civ.gameInfo.quickTweaks?.happinessVictory ?: return false
        return civ.isAI() && civ.isMajorCiv() && civ.gameInfo.victoryData == null &&
            (civ.victoryManager.campaignEvents[CampaignVictoryEvent.Celebration.name] ?: 0) < rule.celebrations
    }

    @Readonly
    fun needsGoldenAges(civ: Civilization): Boolean {
        val rule = civ.gameInfo.quickTweaks?.happinessVictory ?: return false
        return civ.isAI() && civ.isMajorCiv() && civ.gameInfo.victoryData == null &&
            (civ.victoryManager.campaignEvents[CampaignVictoryEvent.GoldenAge.name] ?: 0) < rule.goldenAges
    }

    @Readonly
    fun hasFoundedReligion(civ: Civilization): Boolean =
        civ.religionManager.religion?.let { it.isMajorReligion() && it.foundingCiv == civ } == true

    fun unmetLuxuryDemands(civ: Civilization, priority: Float = demandedLuxuryPriority(civ)): Set<String> {
        if (priority <= 0f) return emptySet()
        return civ.cities.asSequence()
            .filterNot { it.isWeLoveTheKingDayActive() }
            .map { it.demandedResource }
            .filter { it.isNotEmpty() }
            .toSet()
            .filterTo(HashSet()) { civ.getResourceAmount(it) <= 0 }
    }

    fun demandedLuxuryPriority(civ: Civilization): Float {
        val extra = AiPreference.overrides(civ)?.get(AiPreference.RequestedLuxury.name) ?: 0
        return extra + if (needsCelebrations(civ)) DEMANDED_LUXURY_PRIORITY else 0f
    }

    fun scaleBuildingYields(yields: Stats, seekFaith: Boolean, seekHappiness: Boolean) {
        if (seekFaith) yields.faith *= YIELD_WEIGHT
        if (seekHappiness) yields.happiness *= YIELD_WEIGHT
    }
}
