package com.unciv.quicktweaks.datch4

import com.unciv.logic.map.BFS
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.datch2.Deployment
import com.unciv.ui.components.UnitMovementMemoryType

object Redeployment {
    const val TYPE = "redeployment"
    const val NAME = "Redeploy"
    const val TITLE = "Outpost redeployment"
    private const val CITY = "@city"
    private const val BUILDING = "building:"

    fun endpoints(ruleset: Ruleset) = listOf(CITY) + Deployment.improvements(ruleset) +
        ruleset.buildings.keys.sorted().map { BUILDING + it }

    fun label(endpoint: String) = when {
        endpoint == CITY -> "Any city center"
        endpoint.startsWith(BUILDING) -> "City with " + endpoint.removePrefix(BUILDING)
        else -> endpoint
    }

    fun targets(ruleset: Ruleset) = Deployment.targets(ruleset).filterKeys { target ->
        target == "@landMilitary" || (target.startsWith("unit:") || target.startsWith("type:")) &&
            ruleset.units.values.any {
                ruleset.unitTypes[it.unitType]?.isLandUnit() == true && Deployment.matches(target, it, ruleset)
            }
    }

    fun template(ruleset: Ruleset) = TileRule().apply {
        id = TYPE
        type = TYPE
        unitTarget = "@landMilitary"
        allowed = ArrayList(listOf("Fort", "Citadel").filter { it in Deployment.improvements(ruleset) }.ifEmpty { listOf(CITY) })
    }

    fun usesTechnologyFormat(rule: TileRule) = rule.type == TYPE && rule.workTechnology.isNotEmpty()

    fun problem(rule: TileRule, ruleset: Ruleset) = when {
        rule.id != TYPE -> "Invalid redeployment rule."
        rule.unitTarget !in targets(ruleset) -> "Choose land military units."
        rule.workTechnology.isNotEmpty() && rule.workTechnology !in ruleset.technologies ->
            "The required Technology is missing from this ruleset."
        rule.allowed.isEmpty() || !endpoints(ruleset).containsAll(rule.allowed) ->
            "Choose existing Improvements or City buildings from this ruleset."
        else -> null
    }

    fun description(rule: TileRule) =
        rule.allowed.joinToString(transform = ::label) + " | " +
            (if (rule.redeployByRoad) "Road or Railroad required" else "Direct transfer") + " | " +
            (AbilityRules.groups[rule.unitTarget]?.first ?: rule.unitTarget.substringAfter(':')) + " | Uses remaining turn" +
            rule.workTechnology.takeIf { it.isNotEmpty() }?.let { " | Requires $it" }.orEmpty()

    private fun isEndpoint(unit: MapUnit, tile: Tile, rule: TileRule): Boolean {
        if (!tile.isLand || tile.getOwner() != unit.civ) return false
        if (!tile.isCityCenter()) return tile.getUnpillagedImprovement() in rule.allowed
        val city = tile.getCity() ?: return false
        return CITY in rule.allowed || rule.allowed.any {
            it.startsWith(BUILDING) && city.cityConstructions.containsBuildingOrEquivalent(it.removePrefix(BUILDING))
        }
    }

    private fun roadTile(unit: MapUnit, tile: Tile) =
        tile.getOwner() == unit.civ && tile.isLand &&
            (tile.isCityCenter() || tile.hasConnection(unit.civ)) &&
            unit.movement.canPassThrough(tile, includeOtherEscortUnit = false)

    private enum class Block(val message: String) {
        Player("Select a human-controlled Unit during its turn in a single-player game."),
        Unit("This Unit does not match the rule's eligible land military units."),
        Busy("The Unit is embarked, automated, escorting, or working on terrain."),
        Movement("The Unit has no Movement remaining."),
        Attacks("The Unit has already attacked this turn."),
        Technology("Required Technology has not been researched."),
        Cargo("The Unit is carrying another Unit."),
        Origin("Stand on one of the rule's eligible owned Cities or unpillaged Improvements."),
        Road("The starting outpost needs an intact Road or Railroad connection."),
    }

    private fun originBlock(unit: MapUnit, rule: TileRule): Block? {
        val civ = unit.civ
        return when {
            civ.gameInfo.gameParameters.isOnlineMultiplayer || !civ.isHuman() || !civ.isCurrentPlayer() -> Block.Player
            unit.isDestroyed || !unit.baseUnit.isLandUnit ||
                !Deployment.matches(rule.unitTarget, unit.baseUnit, civ.gameInfo.ruleset) -> Block.Unit
            unit.isAutomated() || unit.isEscorting() || unit.isEmbarked() || unit.terrainWork != null -> Block.Busy
            !unit.hasMovement() -> Block.Movement
            unit.attacksThisTurn != 0 -> Block.Attacks
            rule.missingRequiredTechnology(civ) != null -> Block.Technology
            unit.currentTile.airUnits.any { it.isTransported && it.civ == civ && unit.isTransportTypeOf(it) } -> Block.Cargo
            !isEndpoint(unit, unit.currentTile, rule) -> Block.Origin
            rule.redeployByRoad && !roadTile(unit, unit.currentTile) -> Block.Road
            else -> null
        }
    }

    fun availableRule(unit: MapUnit): TileRule? =
        unit.civ.gameInfo.quickTweaks?.tileRules?.get(TYPE)?.takeIf { originBlock(unit, it) == null }

    private fun couldBeDestination(unit: MapUnit, tile: Tile, rule: TileRule) =
        tile !== unit.currentTile && isEndpoint(unit, tile, rule)

    private fun canEnterDestination(unit: MapUnit, tile: Tile) =
        tile.getUnits().all { it.civ == unit.civ } && unit.movement.canMoveTo(tile, includeOtherEscortUnit = false)

    private fun legalDestination(unit: MapUnit, tile: Tile, rule: TileRule) =
        couldBeDestination(unit, tile, rule) && canEnterDestination(unit, tile)

    private fun candidateTiles(unit: MapUnit, rule: TileRule): Sequence<Tile> =
        if (rule.redeployByRoad) {
            BFS(unit.currentTile) { roadTile(unit, it) }.apply { stepToEnd() }.getReachedTiles().asSequence()
        } else unit.civ.cities.asSequence().flatMap { it.getTiles().asSequence() }

    /** Called on demand by Rules check / explain, independently of the unit action list. */
    fun explain(unit: MapUnit, rule: TileRule): String? {
        val block = originBlock(unit, rule)
        if (block == Block.Technology) return "Research " + rule.workTechnology + " first."
        if (block != null) return block.message
        var endpointFound = false
        for (tile in candidateTiles(unit, rule)) {
            if (!couldBeDestination(unit, tile, rule)) continue
            endpointFound = true
            if (canEnterDestination(unit, tile)) return null
        }
        return when {
            endpointFound -> "All eligible destinations are occupied or blocked by normal movement rules."
            rule.redeployByRoad -> "No other eligible destination has a usable Road or Railroad route from here."
            else -> "No other owned City or outpost matches this rule."
        }
    }

    fun destinations(unit: MapUnit): List<Tile> {
        val rule = availableRule(unit) ?: return emptyList()
        val origin = unit.currentTile
        return candidateTiles(unit, rule).filter { legalDestination(unit, it, rule) }.sortedWith(
            compareBy<Tile> { it.aerialDistanceTo(origin) }.thenBy { it.position.x }.thenBy { it.position.y }
        ).toList()
    }

    fun transfer(unit: MapUnit, destination: Tile): Boolean {
        val rule = availableRule(unit) ?: return false
        if (!legalDestination(unit, destination, rule)) return false
        val origin = unit.currentTile
        if (rule.redeployByRoad && !BFS(origin) { roadTile(unit, it) }
                .stepUntilDestination(destination).hasReachedTile(destination)) return false
        unit.action = null
        unit.removeFromTile()
        unit.putInTile(destination)
        unit.currentMovement = 0f
        unit.attacksThisTurn = unit.maxAttacksPerTurn()
        unit.mostRecentMoveType = UnitMovementMemoryType.UnitTeleported
        unit.movement.clearPathfindingCache()
        unit.civ.updateStatsForNextTurn()
        return true
    }
}
