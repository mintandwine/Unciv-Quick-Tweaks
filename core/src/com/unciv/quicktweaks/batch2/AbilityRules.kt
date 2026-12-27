package com.unciv.quicktweaks.batch2

import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.QuickTweaksObjects
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.nation.Nation
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.*
import com.unciv.models.ruleset.validation.UniqueValidator
import java.util.UUID
import yairm210.purity.annotations.Readonly

/** Saved data only. A candidate copy gets fresh compiled effects; native conditionals stay live. */
class AbilityRule : IsPartOfGameInfoSerialization {
    var id = UUID.randomUUID().toString()
    var name = "New ability bundle"
    var kind = "Unit"
    var target = "@landMilitary"
    var scope = "my"
    var effects = ArrayList<String>()
    var conditions = ArrayList<String>()
    fun copy() = AbilityRule().also {
        it.id = id; it.name = name; it.kind = kind; it.target = target; it.scope = scope
        it.effects = ArrayList(effects); it.conditions = ArrayList(conditions)
    }
    @delegate:Transient
    val compiled by lazy {
        effects.map { Unique(AbilityRules.compose(it, conditions), UniqueTarget.valueOf(kind), "Quick Tweaks: " + name) }
    }
}

data class BorrowedAbility(val text: String, val sources: List<String>)

/** Small registry around native abilities, filters and conditionals, rather than a new effect engine. */
object AbilityRules {
    const val KIND = "AbilityRule"
    val kinds = listOf("Unit", "Promotion", "Building", "Nation", "Improvement")
    val groups = linkedMapOf("@all" to ("All units" to "All"),
        "@landMilitary" to ("Land military units" to "{Land} {Military}"),
        "@waterMilitary" to ("Water military units" to "{Water} {Military}"),
        "@land" to ("Land units" to "Land"), "@water" to ("Water units" to "Water"),
        "@air" to ("Air units" to "Air"), "@military" to ("Military units" to "Military"),
        "@civilian" to ("Civilian units" to "Civilian"))
    val stateConditions get() = com.unciv.quicktweaks.conditions.RuleConditions.states

    // Expand this registry to expose another native passive effect; selectors and validation share it.
    private val supported = setOf(UniqueType.CanMoveAfterAttacking, UniqueType.Strength, UniqueType.StrengthAmount,
        UniqueType.Movement, UniqueType.Range, UniqueType.AdditionalAttacks, UniqueType.Heal,
        UniqueType.HealsAfterKilling, UniqueType.HealsOutsideFriendlyTerritory, UniqueType.HealsEvenAfterAction,
        UniqueType.HealingEffectsDoubled, UniqueType.AttackAcrossCoast, UniqueType.AttackAcrossRiver,
        UniqueType.IndirectFire, UniqueType.NoDamagePenaltyWoundedUnits, UniqueType.NoMovementToPillage,
        UniqueType.NoDefensiveTerrainBonus, UniqueType.NoDefensiveTerrainPenalty, UniqueType.WithdrawsBeforeMeleeCombat,
        UniqueType.Uncapturable, UniqueType.Invisible, UniqueType.InvisibleToNonAdjacent, UniqueType.NoSight,
        UniqueType.CanSeeOverObstacles, UniqueType.Sight, UniqueType.IgnoresZOC, UniqueType.IgnoresTerrainCost,
        UniqueType.AllTilesCost1Move, UniqueType.DoubleMovementOnTerrain, UniqueType.CanEnterIceTiles,
        UniqueType.CanEnterForeignTiles, UniqueType.CanPassImpassable, UniqueType.CanMoveOnWater,
        UniqueType.ReducedDisembarkCost, UniqueType.ReducedEmbarkCost, UniqueType.PercentageXPGain,
        UniqueType.UnitMaintenanceDiscount, UniqueType.UnitUpgradeCost, UniqueType.Stats, UniqueType.StatsPerCity,
        UniqueType.StatPercentBonus, UniqueType.StatPercentBonusCities, UniqueType.StatsFromBuildings,
        UniqueType.StatsFromTiles, UniqueType.StatsFromTradeRoute, UniqueType.PercentProductionBuildings,
        UniqueType.PercentProductionUnits, UniqueType.PercentProductionWonders, UniqueType.ImprovementStatsForAdjacencies)
    // These are queried with live context. Cached movement/vision traits are offered only without conditions.
    private val dynamic = supported - setOf(UniqueType.Sight, UniqueType.NoSight, UniqueType.CanSeeOverObstacles,
        UniqueType.Invisible, UniqueType.InvisibleToNonAdjacent, UniqueType.IgnoresZOC, UniqueType.IgnoresTerrainCost,
        UniqueType.AllTilesCost1Move, UniqueType.DoubleMovementOnTerrain, UniqueType.CanEnterIceTiles,
        UniqueType.CanEnterForeignTiles, UniqueType.CanPassImpassable, UniqueType.CanMoveOnWater,
        UniqueType.ReducedDisembarkCost, UniqueType.ReducedEmbarkCost)
    private val common = listOf("Can move after attacking", "[1] Movement", "[20]% Strength", "[1] Range",
        "[1] additional attacks per turn", "Ignores Zone of Control", "Ignores terrain cost",
        "Ranged attacks may be performed over obstacles", "[10] HP when healing",
        "Heals [25] damage if it kills a unit", "Unit will heal every turn, even if it performs an action",
        "Eliminates combat penalty for attacking across a river", "Can see over obstacles", "Invisible to non-adjacent units",
        "[25]% XP gained from combat", "[+2 Science]", "[20]% [Science]", "[+2 Culture] [in this city]", "[+1 Culture] for each adjacent [Natural Wonder]")

    fun unitKind(kind: String) = kind == "Unit" || kind == "Promotion"
    fun supportsMy(kind: String) = unitKind(kind) || kind == "Improvement"
    fun targets(kind: String, ruleset: Ruleset): LinkedHashMap<String, String> {
        val result = LinkedHashMap<String, String>()
        when (kind) {
            "Unit" -> {
                groups.forEach { (key, pair) -> result[key] = pair.first }
                ruleset.unitTypes.keys.sorted().forEach { result["type:" + it] = "Type: " + it }
                ruleset.units.keys.sorted().forEach { result["unit:" + it] = "Unit: " + it }
            }
            "Promotion" -> ruleset.unitPromotions.keys.sorted().forEach { result[it] = it }
            "Building" -> ruleset.buildings.keys.sorted().forEach { result[it] = it }
            "Nation" -> ruleset.nations.keys.sorted().forEach { result[it] = it }
            "Improvement" -> result.putAll(com.unciv.quicktweaks.catch5.Adjacency.targets(ruleset))
        }
        return result
    }
    fun targetLabel(rule: AbilityRule, ruleset: Ruleset) = targets(rule.kind, ruleset)[rule.target] ?: rule.target
    fun goldenAgeTemplate() = AbilityRule().apply {
        name = "Golden Age movement after attacking"
        effects.add("Can move after attacking"); conditions.add("during a Golden Age")
    }
    fun compose(effect: String, conditions: List<String>) = effect + conditions.joinToString("") { " <" + it + ">" }
    fun description(rule: AbilityRule, ruleset: Ruleset) = rule.kind + ": " + targetLabel(rule, ruleset) +
        " | " + (if (supportsMy(rule.kind) && rule.scope == "my") "My nation" else if (rule.kind == "Nation") rule.target else "All nations") +
        " | " + rule.effects.joinToString("; ") + " | " + (rule.conditions.joinToString(" and ").ifEmpty { "Always" })

    fun effectProblem(text: String, kind: String, conditions: List<String>, ruleset: Ruleset): String? {
        if (text.length > 600) return "This ability text is too long."
        val unique = Unique(compose(text, conditions))
        val type = unique.type ?: return "This effect is not recognized by this Unciv version."
        if (type !in supported) return "This effect is outside the current passive-ability library."
        if (!type.canAcceptUniqueTarget(UniqueTarget.valueOf(kind))) return "This effect cannot be borrowed by " + kind + "."
        if (unique.modifiers.any { it.type == null || !it.type.canAcceptUniqueTarget(UniqueTarget.Conditional) })
            return "Only ordinary conditions are supported here; events and one-time effects are separate."
        if (unique.modifiers.isNotEmpty() && type !in dynamic)
            return "This movement/vision trait needs Always (no conditions), because the engine remembers its value."
        if (unique.params.any { param -> param.toDoubleOrNull()?.let { !it.isFinite() || kotlin.math.abs(it) > 1000 } == true })
            return "Numeric ability values must be between -1000 and 1000."
        if (type in setOf(UniqueType.Movement, UniqueType.Range, UniqueType.AdditionalAttacks) &&
            unique.params.firstOrNull()?.toIntOrNull()?.let { it !in 1..20 } != false)
            return "Extra movement, range or attacks must be a whole number from 1 to 20."
        if (type == UniqueType.Strength && unique.params[0].toDoubleOrNull()?.let { it < -90 } == true)
            return "Combat percentage bonuses must be at least -90."
        if (type == UniqueType.StrengthAmount && unique.params[0].toDoubleOrNull()?.let { it < 0 } == true)
            return "Added base combat strength must be zero or positive."
        val errors = UniqueValidator(ruleset).checkUnique(unique, null)
        if (errors.isNotOK()) return errors.getErrorText(unfiltered = true)
        return null
    }
    fun validationError(rule: AbilityRule, ruleset: Ruleset): String? {
        if (rule.id.isBlank() || rule.id.length > 100) return "Invalid bundle ID."
        if (rule.name.isBlank() || rule.name.length > 80 || rule.name.any { it.isISOControl() }) return "Enter a bundle name from 1 to 80 characters."
        if (rule.kind !in kinds || rule.target !in targets(rule.kind, ruleset)) return "The target is missing from this ruleset."
        if (rule.scope !in listOf("my", "all") || !supportsMy(rule.kind) && rule.scope != "all") return "Unsupported scope for this target."
        if (rule.effects.isEmpty() || rule.effects.size > 30) return "Choose 1 to 30 effects."
        if (rule.effects.distinct().size != rule.effects.size) return "Remove duplicate effects from this bundle."
        com.unciv.quicktweaks.conditions.RuleConditions.validate(rule.conditions,ruleset,unitKind(rule.kind) || rule.kind=="Improvement")?.let {return it}
        return rule.effects.firstNotNullOfOrNull { effectProblem(it, rule.kind, rule.conditions, ruleset) }
    }
    fun validationIssues(game: GameInfo, ruleset: Ruleset): LinkedHashMap<String, String> {
        val result = LinkedHashMap<String, String>()
        for ((id, rule) in game.quickTweaks?.abilityRules ?: emptyMap()) {
            val error = if (id != rule.id) "Bundle ID does not match its key." else validationError(rule, ruleset)
            if (error != null) result[KIND + "/" + id] = error
        }
        return result
    }

    /** Shared unit targets for passive abilities and terrain passage; use native group filters. */
    @Readonly
    fun matchesUnit(target: String, unit: MapUnit): Boolean = when {
        target in groups -> unit.baseUnit.matchesFilter(groups.getValue(target).second)
        target.startsWith("unit:") -> unit.name == target.removePrefix("unit:")
        target.startsWith("type:") -> unit.baseUnit.unitType == target.removePrefix("type:")
        else -> false
    }

    fun unitUniques(unit: MapUnit): Sequence<Unique> = unit.civ.gameInfo.quickTweaks?.abilityRules?.values.orEmpty()
        .asSequence().filter { rule ->
            unitKind(rule.kind) && (rule.scope == "all" || unit.civ.isHuman()) &&
                if (rule.kind == "Promotion") unit.promotions.getPromotions().any { it.name == rule.target }
                else matchesUnit(rule.target, unit)
        }.flatMap { it.compiled.asSequence() }

    /** Numeric edits are already applied; append to fresh per-game definitions, keeping originals untouched. */
    fun applyDefinitions(game: GameInfo, ruleset: Ruleset) {
        for (rule in game.quickTweaks?.abilityRules?.values.orEmpty()) {
            if (unitKind(rule.kind)) continue
            val sources = if (rule.kind == "Improvement")
                ruleset.tileImprovements.values.filter { com.unciv.quicktweaks.catch5.Adjacency.matches(rule.target,it) }
            else listOfNotNull(QuickTweaksObjects.find(ruleset, rule.kind, rule.target))
            val conditions = rule.conditions + if (rule.kind == "Improvement" && rule.scope == "my")
                listOf("for [Human player] Civilizations") else emptyList()
            for (source in sources) {
                val copy = QuickTweaksObjects.copyDefinition(source)
                copy.uniques.addAll(rule.effects.map { compose(it, conditions) })
                when (copy) {
                    is Building -> ruleset.buildings[copy.name] = copy
                    is Nation -> { copy.setTransients(); ruleset.nations[copy.name] = copy }
                    is TileImprovement -> ruleset.tileImprovements[copy.name] = copy
                }
            }
        }
    }
    fun library(rule: AbilityRule, ruleset: Ruleset, sourceKind: String = "Common", sourceName: String = "All"): List<BorrowedAbility> {
        val choices = LinkedHashMap<String, MutableList<String>>()
        fun add(text: String, source: String) {
            if (effectProblem(text, rule.kind, rule.conditions, ruleset) == null)
                choices.getOrPut(text) { ArrayList() }.add(source)
        }
        if (sourceKind == "Common" || sourceKind == "All content") common.forEach { add(it, "Common ability") }
        if (sourceKind != "Common") for (kind in kinds) {
            if (sourceKind != "All content" && sourceKind != kind) continue
            val sources = when (kind) {
                "Unit" -> ruleset.units.values; "Promotion" -> ruleset.unitPromotions.values
                "Building" -> ruleset.buildings.values; "Nation" -> ruleset.nations.values
                else -> ruleset.tileImprovements.values
            }
            for (source in sources) if (sourceName == "All" || source.name == sourceName) {
                source.uniques.forEach { add(it, kind + ": " + source.name) }
                // Starting promotions are part of a donor unit's abilities too.
                if (source is com.unciv.models.ruleset.unit.BaseUnit)
                    for (promotion in source.promotions)
                        ruleset.unitPromotions[promotion]?.uniques?.forEach {
                            add(it, "Unit: " + source.name + " (" + promotion + ")")
                        }
            }
        }
        return choices.map { BorrowedAbility(it.key, it.value.distinct()) }.sortedBy { it.text }
    }
    fun editValues(text: String, values: List<String>): String {
        val main = text.substringBefore('<').trimEnd()
        var index = 0
        val changed = Regex("\\[[^\\]]*]").replace(main) { "[" + values[index++] + "]" }
        require(index == values.size) { "Parameter count changed." }
        return changed + text.substringAfter('<', "").let { if (it.isEmpty()) "" else " <" + it }
    }
}
