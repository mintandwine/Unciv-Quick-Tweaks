package com.unciv.quicktweaks.datch6

import com.unciv.logic.QuickTweaks
import com.unciv.models.ruleset.MilestoneType
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.Victory

/** Installs campaign victories into the freshly assembled ruleset. */
object CustomVictories {
    const val KIND = "Custom victories"
    const val RELIGIOUS = "Religious"
    const val HAPPINESS = "Happiness"

    fun install(tweaks: QuickTweaks, ruleset: Ruleset) {
        if (tweaks.religiousVictory) add(ruleset, RELIGIOUS) {
            requiresFoundedReligion = true
            victoryScreenHeader = "Make your founded religion the majority in every living major civilization."
            milestones.add(MilestoneType.WorldReligion.text)
        }
        tweaks.happinessVictory?.let { rule -> add(ruleset, HAPPINESS) {
            victoryScreenHeader = "Celebrate Golden Ages and satisfy your cities' luxury demands."
            milestones.add("Have at least [" + rule.goldenAges + "] [" + CampaignVictoryEvent.GoldenAge.label + "]")
            milestones.add("Have at least [" + rule.celebrations + "] [" + CampaignVictoryEvent.Celebration.label + "]")
        } }
    }

    private fun add(ruleset: Ruleset, type: String, configure: Victory.() -> Unit) {
        val victory = Victory().apply {
            var suffix = 1
            name = type
            while (name in ruleset.victories) {
                name = type + if (suffix == 1) " (Quick Tweaks)" else " (Quick Tweaks " + suffix + ")"
                suffix++
            }
            quickTweaksAdded = true
            quickTweaksType = type
            configure()
        }
        ruleset.victories[victory.name] = victory
    }
}

