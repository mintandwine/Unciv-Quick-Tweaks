package com.unciv.quicktweaks.datch6

import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.civilization.Civilization

class HappinessVictoryRule : IsPartOfGameInfoSerialization {
    var goldenAges = 5
    var celebrations = 10
    fun copy() = HappinessVictoryRule().also {
        it.goldenAges = goldenAges
        it.celebrations = celebrations
    }
    fun isValid() = goldenAges in 1..CampaignVictoryEvent.MAX_TARGET &&
        celebrations in 1..CampaignVictoryEvent.MAX_TARGET
}

/** A named counter can be reused by any native HaveCountable milestone. */
enum class CampaignVictoryEvent(val label: String) {
    GoldenAge("Golden Ages started"),
    Celebration("We Love the King Day celebrations");

    fun record(civ: Civilization) {
        if (!civ.isMajorCiv() || civ.gameInfo.quickTweaks?.happinessVictory == null) return
        val counters = civ.victoryManager.campaignEvents
        val count = counters[name] ?: 0
        if (count < MAX_TARGET) counters[name] = count + 1
    }

    companion object {
        const val MAX_TARGET = 100
        @yairm210.purity.annotations.Readonly fun named(label: String) = entries.firstOrNull { it.label == label }
    }
}

