package com.unciv.quicktweaks.batch3

import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.mapunit.MapUnit

/** Additive access; never alters uniqueTo, replacement caches or native default routes. */
object UnitAccess {
    @yairm210.purity.annotations.Readonly
    fun canTrain(civ: Civilization, name: String) = AccessRules.rules(civ, "unit").any { name in it.targets }
    @yairm210.purity.annotations.Readonly
    fun extraTargets(unit: MapUnit): List<String> {
        if (unit.civ.gameInfo.quickTweaks?.accessRules.isNullOrEmpty()) return emptyList()
        @yairm210.purity.annotations.LocalState val result = LinkedHashSet<String>()
        AccessRules.rules(unit.civ, "upgrade").filter { it.source == unit.name }.forEach { result.addAll(it.targets) }
        val ruleset = unit.civ.gameInfo.ruleset
        fun family(name: String): String {
            var current = name
            @yairm210.purity.annotations.LocalState val visited = HashSet<String>()
            while (visited.add(current)) current = ruleset.units[current]?.replaces ?: return current
            return current
        }
        val nativeFamilies = unit.baseUnit.getUpgradeUnits(unit.cache.state).map { family(it) }.toSet()
        AccessRules.rules(unit.civ, "unit").filter { it.alsoUpgrade }.flatMap { it.targets.asSequence() }
            .filter { it != unit.name && family(it) in nativeFamilies }
            .filter { name -> ruleset.units[name]?.let { it.type.getMovementType() == unit.baseUnit.type.getMovementType() && it.isMilitary == unit.baseUnit.isMilitary } == true }
            .forEach { result.add(it) }
        return result.toList()
    }
}