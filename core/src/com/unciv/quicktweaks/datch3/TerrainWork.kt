package com.unciv.quicktweaks.datch3

import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.map.HexCoord
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.logic.map.tile.TileNormalizer
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.Terrain
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.catch5.Adjacency
import yairm210.purity.annotations.Readonly

/** One unfinished manual order, stored with the Unit in the campaign. */
class TerrainWorkOrder(
    val ruleId: String = "",
    val terrain: String = "",
    var turnsLeft: Int = 0,
    val target: HexCoord? = null,
) : IsPartOfGameInfoSerialization {
    @Readonly fun copy() = TerrainWorkOrder(ruleId, terrain, turnsLeft, target)
}

/** Shared validation, timing and application for planting and base terrain orders. */
object TerrainWork {
    const val WORKERS = "@workers"
    private const val PROMOTION_ONLY = "@promotionHolders"
    val durations = 0..10
    @Readonly
    fun isRule(type: String?) = type == FeaturePlanting.TYPE || type == TerrainConversion.TYPE || type == ShorelineWork.TYPE

    fun usesNewFormat(rule: TileRule) =
        rule.type == TerrainConversion.TYPE || rule.type == FeaturePlanting.TYPE && rule.workTurns > 0

    fun usesConditionsFormat(rule: TileRule) =
        isRule(rule.type) && (rule.workTechnology.isNotEmpty() || rule.workAdjacent.isNotEmpty())

    fun usesPromotionFormat(rule: TileRule) = isRule(rule.type) && rule.workPromotion.isNotEmpty()

    fun usesShorelineFormat(rule: TileRule) = isRule(rule.type) &&
        (rule.type == ShorelineWork.TYPE || rule.workTimes.isNotEmpty())

    fun targets(type: String, ruleset: Ruleset) = when (type) {
        FeaturePlanting.TYPE -> FeaturePlanting.features(ruleset)
        ShorelineWork.TYPE -> ShorelineWork.targets(ruleset)
        else -> TerrainConversion.terrains(ruleset)
    }

    fun timeOverrides(rule: TileRule, ruleset: Ruleset) =
        if (rule.type == ShorelineWork.TYPE) ShorelineWork.sources(ruleset) else targets(rule.type, ruleset)

    fun units(type: String, ruleset: Ruleset): Map<String, String> {
        val water = type == ShorelineWork.TYPE || type == TerrainConversion.TYPE && TerrainConversion.terrains(ruleset).any {
            ruleset.terrains[it]?.type == TerrainType.Water
        }
        val groups = linkedMapOf(WORKERS to if (water) "Workers and Work Boats" else "Workers")
        if (ruleset.unitPromotions.isNotEmpty()) groups[PROMOTION_ONLY] = "Promotion holders only"
        return groups + AbilityRules.targets("Unit", ruleset).filterKeys { target ->
                val unitType = when {
                    target.startsWith("unit:") -> ruleset.units[target.substringAfter(':')]?.unitType
                    target.startsWith("type:") -> target.substringAfter(':')
                    else -> return@filterKeys target != "@air" && (water || target !in listOf("@water", "@waterMilitary"))
                }
                val definition = ruleset.unitTypes[unitType]
                definition?.isLandUnit() == true || water && definition?.isWaterUnit() == true
            }
    }

    fun duration(turns: Int) = when (turns) {
        0 -> "Instant"
        1 -> "1 turn"
        else -> "$turns turns"
    }

    fun title(type: String, terrain: String) =
        if (type == FeaturePlanting.TYPE) FeaturePlanting.title(terrain) else "Change to " + terrain

    @Readonly
    private fun baseTurns(rule: TileRule, tile: Tile, name: String): Int =
        if (rule.type == ShorelineWork.TYPE) rule.workTimes[tile.baseTerrain]
            ?: if (tile.isWater) rule.reclaimTurns else rule.workTurns
        else rule.workTimes[name] ?: rule.workTurns

    fun workTurns(rule: TileRule, unit: MapUnit, tile: Tile, terrain: String): Int {
        val base = baseTurns(rule, tile, terrain)
        if (base == 0) return 0
        // Supply the job to the native formula without adding a buildable Improvement to the ruleset.
        val work = TileImprovement().apply {
            turnsToBuild = base
            name = if (rule.type == ShorelineWork.TYPE) ShorelineWork.NAME else title(rule.type, terrain)
        }
        return work.getTurnsToBuild(unit.civ, unit, tile, gameSpeedMultiplier = 1f)
    }

    fun description(rule: TileRule): String {
        val group = when (rule.unitTarget) {
            WORKERS -> if (rule.type == ShorelineWork.TYPE) "Workers and Work Boats" else "Workers"
            PROMOTION_ONLY -> ""
            else -> AbilityRules.groups[rule.unitTarget]?.first ?: rule.unitTarget.substringAfter(':')
        }
        val label = listOf(group, rule.workPromotion.takeIf { it.isNotEmpty() }?.let { "$it promotion holders" }.orEmpty())
            .filter { it.isNotEmpty() }.joinToString(" + ")
        val time = if (rule.type == ShorelineWork.TYPE)
            "Flood " + duration(rule.workTurns) + ", reclaim " + duration(rule.reclaimTurns)
        else duration(rule.workTurns)
        val overrides = rule.workTimes.entries.joinToString { it.key + " " + duration(it.value) }
        val conditions = listOfNotNull(
            rule.workTechnology.takeIf { it.isNotEmpty() }?.let { "Requires $it" },
            rule.workAdjacent.takeIf { it.isNotEmpty() }?.let { "Target adjacent to $it" }
        )
        return (listOf(label, rule.allowed.joinToString(), time, overrides, "Your territory") + conditions +
            listOfNotNull("Random bonus resource".takeIf { rule.type == ShorelineWork.TYPE && rule.rollBonusResource }))
            .filter { it.isNotEmpty() }.joinToString(" | ")
    }

    fun problem(rule: TileRule, ruleset: Ruleset): String? = when {
        rule.id != when (rule.type) {
            FeaturePlanting.TYPE -> FeaturePlanting.ID
            ShorelineWork.TYPE -> ShorelineWork.ID
            else -> TerrainConversion.ID
        } ->
            "Invalid terrain work rule ID."
        rule.builders != "human" -> "Terrain work is a manual order for human players."
        rule.workTurns !in durations || rule.type == ShorelineWork.TYPE && rule.reclaimTurns !in durations ||
            rule.workTimes.values.any { it !in durations } -> "Choose a work time from Instant to 10 turns."
        rule.workTimes.isNotEmpty() && !timeOverrides(rule, ruleset).containsAll(rule.workTimes.keys) ->
            "A work-time override is for terrain missing from this ruleset."
        rule.unitTarget == PROMOTION_ONLY && rule.workPromotion.isEmpty() -> "Choose a Promotion for this rule."
        rule.workPromotion.isNotEmpty() && rule.workPromotion !in ruleset.unitPromotions ->
            "The selected Promotion is missing from this ruleset."
        rule.unitTarget !in units(rule.type, ruleset) -> "The selected Unit or group is missing from this ruleset."
        rule.workTechnology.isNotEmpty() && rule.workTechnology !in ruleset.technologies ->
            "The required Technology is missing from this ruleset."
        rule.workAdjacent.isNotEmpty() && rule.workAdjacent !in Adjacency.filters(ruleset) ->
            "The target adjacency filter is missing from this ruleset."
        rule.allowed.isEmpty() -> "Choose at least one terrain."
        !targets(rule.type, ruleset).containsAll(rule.allowed) ->
            "A selected terrain is missing or incompatible in this ruleset."
        else -> null
    }

    @Readonly
    private fun eligible(rule: TileRule, unit: MapUnit): Boolean {
        if (!isRule(rule.type) || rule.builders != "human" ||
            !unit.civ.isHuman() || unit.isDestroyed || unit.isAutomated() || unit.baseUnit.isAirUnit()) return false
        if (rule.type == FeaturePlanting.TYPE && !unit.baseUnit.isLandUnit) return false
        if (rule.workPromotion.isNotEmpty() && rule.workPromotion in unit.promotions.promotions) return true
        if (rule.unitTarget == PROMOTION_ONLY) return false
        if (rule.unitTarget == WORKERS) return unit.isCivilian() &&
            (unit.cache.hasUniqueToBuildImprovements || unit.baseUnit.isWaterUnit && unit.cache.hasUniqueToCreateWaterImprovements)
        return AbilityRules.matchesUnit(rule.unitTarget, unit)
    }

    @Readonly
    private fun technologyProblem(rule: TileRule, unit: MapUnit): String? =
        rule.missingRequiredTechnology(unit.civ)?.let { "Requires Technology: $it." }

    @Readonly
    private fun conditionProblem(rule: TileRule, unit: MapUnit, tile: Tile): String? =
        technologyProblem(rule, unit) ?: if (rule.workAdjacent.isNotEmpty() && !tile.isAdjacentTo(rule.workAdjacent, unit.civ))
            "The target must be adjacent to ${rule.workAdjacent}." else null

    private fun problemAt(rule: TileRule, unit: MapUnit, tile: Tile, name: String): String? {
        if (tile.getOwner() != unit.civ) return "The tile must belong to your nation."
        if (tile.isImpassible() || tile.isCityCenter() || tile.isNaturalWonder())
            return "Choose a passable tile outside a City center or Natural Wonder."
        conditionProblem(rule, unit, tile)?.let { return it }
        if (tile.hasImprovementInProgress()) return "Finish the existing Improvement order first."
        val terrain = tile.ruleset.terrains[name] ?: return "This terrain is unavailable."
        val nearby = sequenceOf(tile) + tile.neighbors
        if (nearby.flatMap { it.getUnits() }.any { other ->
                other !== unit && other.terrainWork?.let { (it.target ?: other.currentTile.position) == tile.position } == true
            }) return "Another Unit is working on this tile."

        if (rule.type == ShorelineWork.TYPE) {
            if (unit.currentTile.hasImprovementInProgress()) return "Finish the existing Improvement order first."
            return ShorelineWork.problemAt(unit, tile, terrain)
        }
        if (tile.isLand != unit.baseUnit.isLandUnit) return "Use a Unit of the tile's domain."
        val planting = rule.type == FeaturePlanting.TYPE
        val problem = if (planting) FeaturePlanting.problemAt(tile, terrain) else TerrainConversion.problemAt(tile, terrain)
        if (problem != null) return problem

        // Normalize only a preview. Preserve every existing tile object, including pillaged Improvements.
        val probe = tile.clone(addUnits = false)
        applyTerrain(probe, terrain, planting)
        TileNormalizer.normalizeToRuleset(probe, tile.ruleset)
        val expectedFeatures = if (planting) tile.terrainFeatures + name else tile.terrainFeatures
        if (probe.terrainFeatures != expectedFeatures || probe.resource != tile.resource ||
            probe.resourceAmount != tile.resourceAmount || probe.improvement != tile.improvement ||
            probe.roadStatus != tile.roadStatus || probe.roadIsPillaged != tile.roadIsPillaged)
            return "This order would conflict with an existing Feature, Resource, Improvement or Road."
        if (!planting && tile.getUnits().any { !it.movement.canPassThrough(probe, includeOtherEscortUnit = false) })
            return "Move the affected Unit off this tile first."
        return null
    }

    fun choices(rule: TileRule, unit: MapUnit, tile: Tile): List<String> =
        if (unit.terrainWork != null || !eligible(rule, unit)) emptyList()
        else if (rule.type == ShorelineWork.TYPE && tile.getUnits().any()) emptyList()
        else rule.allowed.filter { problemAt(rule, unit, tile, it) == null }

    fun explain(rule: TileRule, unit: MapUnit, name: String): String? = when {
        !eligible(rule, unit) -> "Select an eligible manual Unit."
        unit.terrainWork != null -> "This Unit is already working."
        rule.type == ShorelineWork.TYPE -> technologyProblem(rule, unit) ?: when {
            unit.currentTile.neighbors.any { name in choices(rule, unit, it) } ->
                if (unit.hasMovement()) null else "Needs Movement."
            rule.workAdjacent.isNotEmpty() -> "Stand beside a valid empty target adjacent to ${rule.workAdjacent}."
            else -> "Stand beside a valid empty target in your territory."
        }
        else -> problemAt(rule, unit, unit.currentTile, name) ?: if (!unit.hasMovement()) "Needs Movement." else null
    }

    fun startProblem(rule: TileRule, unit: MapUnit, tile: Tile, name: String): String? {
        if (!eligible(rule, unit) || !unit.hasMovement() || unit.terrainWork != null || name !in rule.allowed)
            return "This Unit cannot start the order now."
        if (rule.type != ShorelineWork.TYPE && unit.currentTile !== tile)
            return "Move the Unit onto the target tile."
        problemAt(rule, unit, tile, name)?.let { return it }
        if (rule.type == ShorelineWork.TYPE) {
            if (tile.getUnits().any()) return "Move Units off the target tile first."
            if (ShorelineWork.cutsLastExit(tile)) return "Move the ship off the canal or port first."
        }
        return null
    }

    fun start(ruleId: String, unit: MapUnit, tile: Tile, name: String): Boolean {
        val rule = unit.civ.gameInfo.quickTweaks?.tileRules?.get(ruleId) ?: return false
        if (startProblem(rule, unit, tile, name) != null) return false
        unit.action = null
        val turns = workTurns(rule, unit, tile, name)
        if (turns == 0) complete(rule, unit, tile, name)
        else unit.terrainWork = TerrainWorkOrder(rule.id, name, turns,
            tile.position.takeIf { rule.type == ShorelineWork.TYPE })
        return true
    }

    @Readonly
    private fun workTile(unit: MapUnit, order: TerrainWorkOrder): Tile? {
        val target = order.target ?: return unit.currentTile
        return unit.currentTile.tileMap.getOrNull(target.x, target.y)
    }

    @Readonly
    fun targetOccupied(unit: MapUnit, order: TerrainWorkOrder) =
        order.target != null && workTile(unit, order)?.getUnits()?.any() == true

    @Readonly
    private fun activeRule(unit: MapUnit, order: TerrainWorkOrder, tile: Tile): TileRule? =
        unit.civ.gameInfo.quickTweaks?.tileRules?.get(order.ruleId)?.takeIf {
            baseTurns(it, tile, order.terrain) > 0 && order.turnsLeft > 0 && order.terrain in it.allowed && eligible(it, unit) &&
                unit.action == null && tile.getOwner() == unit.civ &&
                unit.currentTile.getOwner() == unit.civ && !unit.currentTile.hasImprovementInProgress() &&
                conditionProblem(it, unit, tile) == null &&
                (it.type != ShorelineWork.TYPE || tile in unit.currentTile.neighbors)
        }

    @Readonly
    fun isWorking(unit: MapUnit): Boolean {
        val order = unit.terrainWork ?: return false
        val tile = workTile(unit, order) ?: return false
        return activeRule(unit, order, tile) != null
    }

    /** Use the same end-of-turn timing as improvement work. Native Improvement orders take precedence. */
    fun workTurn(unit: MapUnit) {
        val order = unit.terrainWork ?: return
        val tile = workTile(unit, order)
        val rule = tile?.let { activeRule(unit, order, it) }
        if (tile == null || rule == null || problemAt(rule, unit, tile, order.terrain) != null) {
            unit.terrainWork = null
            return
        }
        if (!unit.hasMovement() || targetOccupied(unit, order)) return
        if (order.turnsLeft == 1 && rule.type == ShorelineWork.TYPE && ShorelineWork.cutsLastExit(tile)) return
        if (--order.turnsLeft == 0) {
            unit.terrainWork = null
            complete(rule, unit, tile, order.terrain)
        } else unit.useMovementPoints(unit.currentMovement)
    }

    fun cancelInvalid(game: GameInfo) {
        for (civ in game.civilizations) for (unit in civ.units.getCivUnits()) {
            if (unit.terrainWork != null && !isWorking(unit)) unit.terrainWork = null
        }
    }

    private fun applyTerrain(tile: Tile, terrain: Terrain, planting: Boolean) {
        if (planting) tile.addTerrainFeature(terrain.name)
        else {
            tile.baseTerrain = terrain.name
            tile.setTerrainTransients()
        }
    }

    private fun complete(rule: TileRule, unit: MapUnit, tile: Tile, name: String) {
        val destination = tile.ruleset.terrains.getValue(name)
        val shoreline = rule.type == ShorelineWork.TYPE
        val connectionUsers = if (!shoreline) emptySet() else unit.civ.gameInfo.civilizations.filterTo(HashSet()) { civ ->
            civ.isAlive() && tile.canCivPassThrough(civ) &&
                (tile.hasConnection(civ) || civ.cities.any { it.containsBuildingUnique(UniqueType.ConnectTradeRoutes) })
        }
        if (shoreline) ShorelineWork.apply(tile, destination, rule.rollBonusResource)
        else applyTerrain(tile, destination, rule.type == FeaturePlanting.TYPE)
        unit.useMovementPoints(unit.currentMovement)
        tile.clearAllPathfindingCaches()
        val affectedCities = (sequenceOf(tile) + tile.neighbors).mapNotNull { it.getCity() }.toSet()
        if (shoreline) {
            val affectedCivs = affectedCities.mapTo(connectionUsers.toMutableSet()) { it.civ }
            for (civ in affectedCivs) civ.cache.updateCitiesConnectedToCapital()
        } else unit.civ.cache.updateCitiesConnectedToCapital()
        for (city in affectedCities) {
            city.reassignPopulationDeferred()
            city.cityStats.update()
        }
        unit.civ.cache.updateCivResources()
        tile.getUnits().forEach { it.updateUniques() }
        for (civ in unit.civ.gameInfo.civilizations.filter { it.isAlive() }) {
            for (observer in civ.units.getCivUnits()) {
                if (observer.currentTile.aerialDistanceTo(tile) <= observer.getVisibilityRange())
                    observer.updateVisibleTiles(updateCivViewableTiles = false)
            }
            civ.cache.updateViewableTiles()
        }
    }
}
