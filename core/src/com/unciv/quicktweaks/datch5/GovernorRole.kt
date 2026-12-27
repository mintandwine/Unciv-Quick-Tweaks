package com.unciv.quicktweaks.datch5

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.models.ruleset.GlobalUniques
import com.unciv.quicktweaks.catch3.EventRule
import com.unciv.quicktweaks.catch3.EventRules
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.city.City
import com.unciv.models.stats.Stat
import com.unciv.models.stats.Stats
import com.unciv.quicktweaks.city.CitySettings
import yairm210.purity.annotations.Readonly

/** A city's appointment selects one predefined role and its contribution to native city yields. */
enum class GovernorRole(
    val stat: Stat,
    val amount: Int,
    private val buildingProductionBonus: Int = 0,
    private val buildingGoldReward: Int = 0
) {
    Steward(Stat.Food, 2),
    Engineer(Stat.Production, 2, buildingProductionBonus = 10, buildingGoldReward = 10),
    Scholar(Stat.Science, 2);

    companion object {
        const val SETTINGS_KIND = "Governors"
        const val DISABLED_NAME = "Governors disabled"

        const val CAPACITY_KIND = "Governor capacity"
        const val MAX_BASE_SLOTS = 20
        const val BASE = "baseSlots"
        const val POLICIES = "slotsFromPolicies"

        @Readonly fun capacity(civ: Civilization, tweaks: QuickTweaks? = civ.gameInfo.quickTweaks): Int =
            (tweaks?.governorSlots ?: 1) +
                (if (tweaks?.slotsFromPolicies == true) civ.getCompletedPolicyBranchesCount() else 0)

        @Readonly fun appointments(civ: Civilization): List<City> =
            civ.cities.filter { CitySettings.record(it)?.governor != null }

        fun source(game: GameInfo) = GlobalUniques().apply {
            val tweaks = game.quickTweaks ?: return@apply
            if (tweaks.governorsDisabled) return@apply
            val appointedRoles = tweaks.citySettings.values.mapNotNull { it.governor }.toSet()
            for (role in appointedRoles) uniques.addAll(role.cityEffects(tweaks))
        }

        @Readonly fun active(city: City): GovernorRole? {
            val role = CitySettings.record(city)?.governor ?: return null
            val tweaks = city.civ.gameInfo.quickTweaks ?: return null
            if (tweaks.governorsDisabled) return null
            return role.takeIf { city in appointments(city.civ).take(capacity(city.civ)) }
        }
    }

    val label get() = label(null)
    fun label(tweaks: QuickTweaks?) = effects(tweaks).let { "$name (+${it.amount} ${it.stat})" }

    private val defaults = GovernorEffectEdit(stat, amount, buildingProductionBonus, buildingGoldReward > 0)
    fun effects(tweaks: QuickTweaks?) = tweaks?.governorEffects?.get(name) ?: defaults

    fun extraEffects(tweaks: QuickTweaks?) = effects(tweaks).let { edit ->
        listOfNotNull(
            if (edit.buildingProduction > 0) "+${edit.buildingProduction}% Production for regular Buildings" else null,
            if (edit.exampleReward) "+10 Gold when completing a Building" else null
        ).joinToString(" | ")
    }

    private fun cityEffects(tweaks: QuickTweaks) = buildList {
        val edit = effects(tweaks)
        val cityCondition = " <in a city governed by [" + name + "]>"
        if (edit.buildingProduction > 0)
            add("[" + edit.buildingProduction + "]% Production when constructing [All] buildings [in this city]" + cityCondition)
        if (edit.exampleReward) {
            val reward = EventRule().apply {
                event = "building"
                target = "All"
                scope = "all"
                effect = "grant"
                stat = "Gold"
                amount = 10
            }
            add(EventRules.text(reward) + cityCondition)
        }
    }

    fun yields(tweaks: QuickTweaks?) = effects(tweaks).let { edit ->
        Stats().also { it[edit.stat] = edit.amount.toFloat() }
    }
}
