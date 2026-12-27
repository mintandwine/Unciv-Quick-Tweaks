package com.unciv.quicktweaks.batch3

import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.quicktweaks.batch2.AbilityRules
import java.util.UUID

class AccessRule : IsPartOfGameInfoSerialization {
    var id = UUID.randomUUID().toString()
    var name = "New access rule"
    var type = "unit"
    var scope = "my"
    var source = "@landMilitary"
    var targets = ArrayList<String>()
    var alsoUpgrade = true
    var includePrerequisites = true
    var asRoots = false
    var conditions = AccessConditions()
    fun copy() = AccessRule().also {
        it.id = id; it.name = name; it.type = type; it.scope = scope; it.source = source
        it.targets = ArrayList(targets); it.alsoUpgrade = alsoUpgrade; it.includePrerequisites = includePrerequisites
        it.asRoots = asRoots; it.conditions = conditions.copy()
    }
    @yairm210.purity.annotations.Readonly
    fun applies(civ: Civilization) = (scope == "all" || civ.isHuman()) && conditions.matches(civ)
}

/** Saved records and validation shared by the separate unit and promotion adapters. */
object AccessRules {
    const val KIND = "AccessRule"
    val types = linkedMapOf("unit" to "Borrow special units", "upgrade" to "Extra upgrade choices", "promotion" to "Add promotion choices")
    @yairm210.purity.annotations.Readonly
    fun rules(civ: Civilization, type: String): Sequence<AccessRule> {
        val rules = civ.gameInfo.quickTweaks?.accessRules ?: return emptySequence()
        return rules.values.asSequence().filter { it.type == type && it.applies(civ) }
    }
    @yairm210.purity.annotations.Readonly
    fun matches(unit: MapUnit, target: String): Boolean = when {
        target in AbilityRules.groups -> unit.baseUnit.matchesFilter(AbilityRules.groups.getValue(target).second)
        target.startsWith("unit:") -> unit.name == target.removePrefix("unit:")
        target.startsWith("type:") -> unit.baseUnit.unitType == target.removePrefix("type:")
        else -> false
    }
    fun sources(rule: AccessRule, ruleset: Ruleset) = if (rule.type == "promotion") AbilityRules.targets("Unit", ruleset)
        else ruleset.units.keys.sorted().associateTo(LinkedHashMap()) { it to it }
    fun choices(rule: AccessRule, ruleset: Ruleset): List<String> = when (rule.type) {
        "promotion" -> ruleset.unitPromotions.keys.sorted()
        "unit" -> ruleset.units.values.filter { it.uniqueTo != null }.map { it.name }.sorted()
        else -> ruleset.units.keys.sorted()
    }
    fun description(rule: AccessRule, ruleset: Ruleset) = types[rule.type] +
        (if (rule.type == "unit") "" else " | " + (sources(rule, ruleset)[rule.source] ?: rule.source)) +
        " -> " + rule.targets.joinToString(", ") + " | " + (if (rule.scope == "my") "My nation" else "All nations") +
        " | " + rule.conditions.description() + if (rule.type == "promotion")
            " | " + (if (rule.asRoots) "Selected perks are entry points" else if (rule.includePrerequisites) "Include prerequisites" else "Keep prerequisites") else ""
    fun problem(rule: AccessRule, ruleset: Ruleset): String? {
        if (rule.id.isBlank() || rule.id.length > 100 || rule.name.isBlank() || rule.name.length > 80 || rule.name.any { it.isISOControl() })
            return "Enter a rule name from 1 to 80 characters."
        if (rule.type !in types || rule.scope !in listOf("my", "all")) return "Unsupported rule type or scope."
        rule.conditions.problem(ruleset)?.let { return it }
        if (rule.targets.isEmpty() || rule.targets.size > 100 || rule.targets.distinct().size != rule.targets.size) return "Choose 1 to 100 different targets."
        if (rule.targets.any { it !in choices(rule, ruleset) }) return "A selected unit or promotion is missing or unsupported."
        if (rule.type != "unit" && rule.source !in sources(rule, ruleset)) return "Choose a source unit or group."
        if (rule.type == "upgrade") {
            val source = ruleset.units.getValue(rule.source)
            for (name in rule.targets) {
                val target = ruleset.units.getValue(name)
                if (name == rule.source) return "A unit cannot upgrade into itself."
                // Editor/preset baselines are definitions without gameplay transients.
                val sourceType = ruleset.unitTypes[source.unitType] ?: return "Source unit type is missing: " + source.unitType
                val targetType = ruleset.unitTypes[target.unitType] ?: return "Target unit type is missing: " + target.unitType
                if (sourceType.getMovementType() != targetType.getMovementType() || source.isMilitary != target.isMilitary)
                    return "Upgrade targets need the same land/water/air domain and civilian/military role."
            }
        }
        return null
    }
    fun issues(game: GameInfo, ruleset: Ruleset): LinkedHashMap<String, String> {
        val result = LinkedHashMap<String, String>()
        val rules = game.quickTweaks?.accessRules?.values.orEmpty()
        for (rule in rules) {
            val error = problem(rule, ruleset)
            if (error != null) result[KIND + "/" + rule.id] = error
        }
        // Reject newly introduced upgrade cycles, including routes through native edges.
        for (rule in rules.filter { it.type == "upgrade" && problem(it, ruleset) == null }) {
            fun reachesSource(name: String, visited: MutableSet<String>): Boolean {
                if (name == rule.source) return true
                if (!visited.add(name)) return false
                val next = ruleset.units[name]?.getUpgradeUnits(GameContext.IgnoreConditionals).orEmpty() +
                    rules.filter { it.type == "upgrade" && it.source == name }.flatMap { it.targets }.asSequence()
                return next.any { reachesSource(it, visited) }
            }
            if (rule.targets.any { reachesSource(it, HashSet()) }) result[KIND + "/" + rule.id] = "This route creates an upgrade cycle."
        }
        return result
    }
}