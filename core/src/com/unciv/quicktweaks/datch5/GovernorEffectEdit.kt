package com.unciv.quicktweaks.datch5

import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.models.stats.Stat

data class GovernorEffectEdit(
    var stat: Stat = Stat.Food,
    var amount: Int = 2,
    var buildingProduction: Int = 0,
    var exampleReward: Boolean = false
) : IsPartOfGameInfoSerialization {
    fun isValid() = stat in supportedStats && amount in 0..100 && buildingProduction in 0..100

    fun values() = linkedMapOf(stat.name to amount.toDouble(),
        "buildingProduction" to buildingProduction.toDouble(), "exampleReward" to if (exampleReward) 1.0 else 0.0)

    companion object {
        fun parse(values: Map<String, Double>): GovernorEffectEdit? {
            if (values.size != 3) return null
            val stat = supportedStats.singleOrNull { it.name in values } ?: return null
            val amount = values.getValue(stat.name)
            val production = values["buildingProduction"] ?: return null
            val example = values["exampleReward"]
            if (amount != amount.toInt().toDouble() || production != production.toInt().toDouble() ||
                example !in listOf(0.0, 1.0)) return null
            return GovernorEffectEdit(stat, amount.toInt(), production.toInt(), example == 1.0).takeIf { it.isValid() }
        }

        const val KIND = "Governor role effects"
        val supportedStats = listOf(Stat.Food, Stat.Production, Stat.Gold, Stat.Science, Stat.Culture, Stat.Faith)
    }
}

