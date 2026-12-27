package com.unciv.quicktweaks.batch1

import com.unciv.Constants
import com.unciv.quicktweaks.datch4.Redeployment
import com.unciv.quicktweaks.catch1.TerrainPassage
import com.unciv.quicktweaks.datch3.CanalPassage
import com.unciv.quicktweaks.datch3.FeaturePlanting
import com.unciv.quicktweaks.datch3.TerrainConversion
import com.unciv.quicktweaks.datch3.TerrainWork
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork
import com.unciv.quicktweaks.batch1.preservation.FeaturePreservation
import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.QuickTweaks
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.models.ruleset.unique.UniqueType
import yairm210.purity.annotations.Readonly

/** Data only: campaign saves and presets share this format; no live ruleset references. */
class TileRule : IsPartOfGameInfoSerialization {
    var id = ""
    var type = "placement"
    var terrain = ""
    var allowed = arrayListOf("Great Improvement")
    var preserveTerrain = true
    var allowRoads = true
    var protectedImprovement = "@ruins"
    var workers = "cityStates"
    var territoryOwners = "cityStates"
    var relationship = "allied"
    var builders = "human"
    var unitTarget = "@land"
    var workTurns = 0
    var reclaimTurns = 4
    var workTimes = LinkedHashMap<String, Int>()
    var rollBonusResource = false
    var workPromotion = ""
    var workTechnology = ""
    var workAdjacent = ""
    var redeployByRoad = true

    @Readonly
    fun missingRequiredTechnology(civ: Civilization): String? =
        workTechnology.takeIf { it.isNotEmpty() && !civ.tech.isResearched(it) }

    fun copy() = TileRule().also {
        it.id = id; it.type = type; it.terrain = terrain
        it.allowed = ArrayList(allowed); it.preserveTerrain = preserveTerrain
        it.allowRoads = allowRoads; it.protectedImprovement = protectedImprovement; it.workers = workers
        it.territoryOwners = territoryOwners; it.relationship = relationship; it.builders = builders; it.unitTarget = unitTarget; it.workTurns = workTurns
        it.reclaimTurns = reclaimTurns
        it.workTimes = LinkedHashMap(workTimes)
        it.rollBonusResource = rollBonusResource
        it.workPromotion = workPromotion
        it.workTechnology = workTechnology
        it.workAdjacent = workAdjacent
        it.redeployByRoad = redeployByRoad
    }

    fun title() = if (type == Redeployment.TYPE) Redeployment.TITLE else if (type == ShorelineWork.TYPE) ShorelineWork.NAME else if (type == FeaturePlanting.TYPE) FeaturePlanting.NAME else if (type == TerrainConversion.TYPE) TerrainConversion.NAME else if (type == CanalPassage.TYPE) CanalPassage.NAME else if (type == TerrainPassage.TYPE) TerrainPassage.title(this) else if (type == FeaturePreservation.TYPE) FeaturePreservation.title(this) else if (type == "territory") TerritoryRules.title(this) else if (type == "placement") TileRules.terrainLabel(terrain) + " placement" else "Protect " + TileRules.filterLabel(protectedImprovement)
}

/** Batch 1's only engine adapter. Defaults leave the engine untouched when no rules are saved. */
object TileRules {
    const val KIND = "TileRule"
    const val NATURAL_WONDERS = "@naturalWonders"
    const val OASIS_AND_WONDERS = "@oasisAndNaturalWonders"

    fun terrainLabel(selection: String) = when (selection) {
        OASIS_AND_WONDERS -> "Oasis and Natural wonders"
        NATURAL_WONDERS -> "Natural wonders"
        else -> selection
    }

    fun terrainOptions(ruleset: Ruleset) = buildList {
        if ("Oasis" in ruleset.terrains && ruleset.terrains.values.any { matchesTerrain(NATURAL_WONDERS, it) })
            add(OASIS_AND_WONDERS)
        add(NATURAL_WONDERS)
        addAll(ruleset.terrains.keys.sorted())
    }

    @Readonly
    internal fun matchesTerrain(selection: String, terrain: com.unciv.models.ruleset.tile.Terrain): Boolean =
        when (selection) {
            OASIS_AND_WONDERS -> terrain.name == "Oasis" || terrain.type == com.unciv.models.ruleset.tile.TerrainType.NaturalWonder
            NATURAL_WONDERS -> terrain.type == com.unciv.models.ruleset.tile.TerrainType.NaturalWonder
            else -> selection == terrain.name
        }
    val workerScopes = linkedMapOf("cityStates" to "City-states", "ai" to "All AI nations",
        "human" to "My automated workers", "all" to "All automated workers")

    fun oasis() = TileRule().apply { id = "oasis-great"; terrain = "Oasis" }
    fun ruins() = TileRule().apply { id = "city-state-ruins"; type = "protection" }

    fun filterLabel(filter: String) = when (filter) {
        "@ruins" -> "ancient ruins and equivalents"
        "Great Improvement" -> "Great Improvements"
        "All" -> "any existing improvement"
        else -> filter
    }

    fun description(rule: TileRule): String = if (rule.type == Redeployment.TYPE) Redeployment.description(rule) else if (TerrainWork.isRule(rule.type)) TerrainWork.description(rule) else if (rule.type == CanalPassage.TYPE) CanalPassage.description(rule) else if (rule.type == TerrainPassage.TYPE) TerrainPassage.description(rule) else if (rule.type == FeaturePreservation.TYPE) FeaturePreservation.description(rule) else if (rule.type == "territory") TerritoryRules.description(rule) else if (rule.type == "placement")
        "Original terrain placement rules -> allow only " + rule.allowed.joinToString(" or ") { filterLabel(it) } +
            " on " + terrainLabel(rule.terrain) + ". " +
            (if (rule.preserveTerrain) "Preserve terrain. " else "Normal feature clearing. ") +
            (if (rule.allowRoads) "Normal roads." else "No road construction.")
        else (workerScopes[rule.workers] ?: rule.workers) + " protect " + filterLabel(rule.protectedImprovement) +
            " from replacement/removal. " + (if (rule.allowRoads) "Roads and repairs may leave it intact." else "Skip all work on protected tiles.")

    @Readonly
    fun isRegular(improvement: TileImprovement) = !improvement.isRoad() &&
        RoadStatus.entries.none { it.removeAction == improvement.name } &&
        !improvement.name.startsWith(Constants.remove) &&
        improvement.name != Constants.cancelImprovementOrder && improvement.name != Constants.repair &&
        improvement.name != Constants.cityCenter

    private fun validFilter(ruleset: Ruleset, filter: String, protection: Boolean): Boolean = when (filter) {
        "@ruins" -> protection && ruleset.tileImprovements.values.any { it.isAncientRuinsEquivalent() }
        "Great Improvement" -> ruleset.tileImprovements.values.any { it.isGreatImprovement() }
        "All" -> true
        else -> ruleset.tileImprovements[filter]?.let { if (protection) true else isRegular(it) } == true
    }

    fun validationError(rule: TileRule, ruleset: Ruleset): String? {
        if (rule.id.isBlank() || rule.id.length > 100) return "Invalid rule ID."
        return when (rule.type) {
            TerrainPassage.TYPE -> TerrainPassage.problem(rule, ruleset)
            Redeployment.TYPE -> Redeployment.problem(rule, ruleset)
            CanalPassage.TYPE -> CanalPassage.problem(rule, ruleset)
            FeaturePlanting.TYPE, TerrainConversion.TYPE, ShorelineWork.TYPE -> TerrainWork.problem(rule, ruleset)
            FeaturePreservation.TYPE -> FeaturePreservation.problem(rule, ruleset)
            "placement" -> when {
                rule.terrain == OASIS_AND_WONDERS && "Oasis" !in ruleset.terrains -> "This ruleset has no Oasis."
                rule.terrain in listOf(NATURAL_WONDERS, OASIS_AND_WONDERS) &&
                    ruleset.terrains.values.none { matchesTerrain(NATURAL_WONDERS, it) } -> "This ruleset has no natural wonders."
                rule.terrain != NATURAL_WONDERS && rule.terrain != OASIS_AND_WONDERS &&
                    rule.terrain !in ruleset.terrains -> "Terrain is missing: " + rule.terrain
                rule.allowed.isEmpty() -> "Select at least one allowed improvement or category."
                rule.allowed.any { !validFilter(ruleset, it, false) } -> "An allowed improvement/category is missing from this ruleset."
                else -> null
            }
            "territory" -> when {
                TerritoryRules.validationError(rule) != null -> TerritoryRules.validationError(rule)
                rule.allowed.isEmpty() -> "Select at least one allowed improvement or category."
                rule.allowed.any { !validFilter(ruleset, it, false) } -> "An allowed improvement/category is missing from this ruleset."
                else -> null
            }
            "protection" -> when {
                rule.workers !in workerScopes -> "Unsupported worker scope."
                !validFilter(ruleset, rule.protectedImprovement, true) -> "The protected improvement/category is missing from this ruleset."
                else -> null
            }
            else -> "Unsupported tile rule type."
        }
    }

    fun validationIssues(tweaks: QuickTweaks, ruleset: Ruleset): LinkedHashMap<String, String> {
        val issues = LinkedHashMap<String, String>()
        for ((id, rule) in tweaks.tileRules) {
            val problem = if (id != rule.id) "Rule ID does not match its saved key." else validationError(rule, ruleset)
            if (problem != null) issues[KIND + "/" + id] = problem
        }
        val duplicates = tweaks.tileRules.values.filter { it.type == "placement" }.groupBy { it.terrain }.filterValues { it.size > 1 }
        for (rules in duplicates.values) for (rule in rules) issues[KIND + "/" + rule.id] = "Use one placement rule per terrain; combine allowed choices in that rule."
        return issues
    }

    @Readonly
    private fun rules(tile: Tile): Collection<TileRule> =
        if (tile.tileMap.hasGameInfo()) tile.tileMap.gameInfo.quickTweaks?.tileRules?.values ?: emptyList()
        else emptyList()

    @Readonly
    private fun placements(tile: Tile) = rules(tile).filter { rule ->
        rule.type == "placement" && tile.allTerrains.any { matchesTerrain(rule.terrain, it) }
    }

    @Readonly
    internal fun matches(improvement: TileImprovement, filter: String, context: GameContext): Boolean =
        if (filter == "@ruins") improvement.isAncientRuinsEquivalent(context)
        else improvement.matchesFilter(filter, context)

    @Readonly
    private fun routeAction(improvement: TileImprovement) = improvement.isRoad() ||
        RoadStatus.entries.any { it.removeAction == improvement.name }

    /** Placement rules replace the selected terrain's location restrictions, not tech/unit/resource rules. */
    @Readonly
    fun placementAllows(tile: Tile, improvement: TileImprovement, context: GameContext): Boolean {
        if (improvement.name == Constants.cancelImprovementOrder || improvement.name == Constants.repair) return true
        for (rule in placements(tile)) {
            if (routeAction(improvement)) {
                if (!rule.allowRoads && improvement.isRoad()) return false
                continue
            }
            if (rule.preserveTerrain && tile.allTerrains.any {
                    matchesTerrain(rule.terrain, it) && improvement.name == Constants.remove + it.name
                }) return false
            if (!isRegular(improvement)) continue
            if (rule.allowed.none { matches(improvement, it, context) }) return false
        }
        return true
    }

    @Readonly
    fun overridesTerrain(tile: Tile, terrain: String, improvement: TileImprovement, context: GameContext): Boolean =
        isRegular(improvement) && placements(tile).any { rule ->
            rule.allowed.any { matches(improvement, it, context) } && tile.ruleset.terrains[terrain]?.let { matchesTerrain(rule.terrain, it) } == true
        }

    @Readonly
    fun grantsPlacement(tile: Tile, improvement: TileImprovement, context: GameContext): Boolean =
        isRegular(improvement) && placements(tile).any { rule -> rule.allowed.any { matches(improvement, it, context) } }

    @Readonly
    fun preservesFeature(tile: Tile, feature: String, improvement: TileImprovement? = null, civ: Civilization? = null) =
        placements(tile).any { rule -> rule.preserveTerrain && tile.ruleset.terrains[feature]?.let { matchesTerrain(rule.terrain, it) } == true } ||
            FeaturePreservation.preserves(tile, feature, improvement, civ)

    @Readonly
    private fun applies(rule: TileRule, civ: Civilization): Boolean = when (rule.workers) {
        "cityStates" -> civ.isCityState
        "ai" -> !civ.isHuman() && !civ.isBarbarian
        "human" -> civ.isHuman()
        "all" -> true
        else -> false
    }

    /** Called by automation planning, independently of whether a human toggled the automated flag. */
    @Readonly
    fun automationAllows(civ: Civilization, tile: Tile, improvement: TileImprovement): Boolean {
        val existing = tile.tileImprovement ?: return true
        val context = GameContext(civInfo = civ, tile = tile)
        return rules(tile).none { rule ->
            rule.type == "protection" && applies(rule, civ) && matches(existing, rule.protectedImprovement, context) &&
                !(rule.allowRoads && (routeAction(improvement) || improvement.name == Constants.repair ||
                    improvement.name == Constants.cancelImprovementOrder))
        }
    }

    /** Start and end-of-turn guards also cover jobs queued before a setting was enabled. */
    @Readonly
    fun canWork(tile: Tile, worker: MapUnit, improvement: TileImprovement): Boolean =
        TerritoryRules.canContinue(worker.civ, tile, improvement) &&
        placementAllows(tile, improvement, GameContext(civInfo = worker.civ, unit = worker, tile = tile)) &&
            ((worker.civ.isHuman() && !worker.isAutomated()) || automationAllows(worker.civ, tile, improvement))

    fun removeReviewIssue(tweaks: QuickTweaks, key: String) {
        if (key.startsWith(KIND + "/")) tweaks.tileRules.remove(key.removePrefix(KIND + "/"))
    }

    fun upsert(tweaks: QuickTweaks, rule: TileRule) {
        // A terrain has a single editable rule, including when importing a preset from another campaign.
        if (rule.type == "placement")
            tweaks.tileRules.entries.removeAll { it.value.type == "placement" && it.value.terrain == rule.terrain }
        tweaks.tileRules[rule.id] = rule.copy()
    }
}
