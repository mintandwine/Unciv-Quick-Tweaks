package com.unciv.quicktweaks.eatch2

import com.unciv.logic.civilization.Civilization
import com.unciv.models.stats.Stat
import com.unciv.models.stats.Stats

/** A campaign override of one scoring input. Defaults preserve the existing decision. */
enum class AiPreference(
    val label: String,
    val stat: Stat? = null,
    val default: Int = 100,
    val range: IntRange = 50..200
) {
    Food("Food from Buildings", Stat.Food),
    Production("Production from Buildings", Stat.Production),
    Gold("Gold from Buildings", Stat.Gold),
    Science("Science from Buildings", Stat.Science),
    Culture("Culture from Buildings", Stat.Culture),
    Faith("Faith from Buildings", Stat.Faith),
    Happiness("Happiness from Buildings", Stat.Happiness),
    Military("Military unit production"),
    Workers("Worker and Work Boat production"),
    RequestedLuxury("Extra priority for requested luxuries", default = 0, range = 0..5);

    fun multiplier(weights: Map<String, Int>?) = (weights?.get(name) ?: default) / 100f

    companion object {
        const val KIND = "AI preferences"
        private val byName = entries.associateBy { it.name }
        fun overrides(civ: Civilization): Map<String, Int>? =
            if (civ.isAI() && civ.isMajorCiv()) civ.gameInfo.quickTweaks?.aiPreferences?.takeIf { it.isNotEmpty() }
            else null

        fun valid(name: String, amount: Int) = byName[name]?.let { amount in it.range && amount != it.default } == true

        fun scaleBuildingYields(yields: Stats, weights: Map<String, Int>?) {
            if (weights == null) return
            for ((name, value) in weights) {
                val stat = byName[name]?.stat ?: continue
                // A preference for a yield should still penalize buildings that consume it.
                if (yields[stat] > 0f) yields[stat] *= value / 100f
            }
        }

        fun summary(weights: Map<String, Double>) = weights.entries.joinToString(" | ") { (key, value) ->
            (byName[key]?.label ?: key) + " " + value.toInt() + if (key == RequestedLuxury.name) "" else "%"
        }
    }
}

