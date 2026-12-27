package com.unciv.quicktweaks.datch3

import com.unciv.logic.GameInfo
import com.unciv.logic.UncivShowableException
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.BFS
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch1.preservation.FeaturePreservation
import yairm210.purity.annotations.LocalState
import yairm210.purity.annotations.Readonly

/** Adds Water-unit passage to specific Land Improvements. Terrain stays Land. */
object CanalPassage {
    const val TYPE = "canal"
    const val NAME = "Canal passage"

    fun improvements(ruleset: Ruleset): List<String> = ruleset.tileImprovements.values
        .filter(TileRules::isRegular).map { it.name }.sorted()

    fun template(ruleset: Ruleset) = TileRule().apply {
        id = "canal-passage"
        type = TYPE
        allowed = arrayListOf("Citadel", "Fort").filterTo(ArrayList()) { it in ruleset.tileImprovements }
    }

    fun description(rule: TileRule) =
        (FeaturePreservation.scopes[rule.builders] ?: "Unsupported scope") + " | " +
            rule.allowed.joinToString() + " | Ships can use intact Land Improvements. Normal borders and occupancy."

    fun problem(rule: TileRule, ruleset: Ruleset): String? = when {
        rule.builders !in FeaturePreservation.scopes -> "Choose My nation or All nations."
        rule.allowed.isEmpty() -> "Choose at least one canal Improvement."
        rule.allowed.any { ruleset.tileImprovements[it]?.let(TileRules::isRegular) != true } ->
            "A selected canal Improvement is missing from this ruleset."
        else -> null
    }

    @Readonly
    private fun applies(rule: TileRule, civ: Civilization) =
        rule.type == TYPE && (rule.builders == "all" || rule.builders == "human" && civ.isHuman())

    @Readonly
    fun matches(rule: TileRule, tile: Tile, civ: Civilization): Boolean {
        if (!applies(rule, civ) || !tile.isLand || tile.isCityCenter() || tile.isImpassible()) return false
        val improvement = tile.getUnpillagedImprovement() ?: return false
        return improvement in rule.allowed
    }

    @Readonly
    fun allows(tile: Tile, civ: Civilization): Boolean {
        val rules = civ.gameInfo.quickTweaks?.tileRules ?: return false
        return rules.values.any { matches(it, tile, civ) }
    }

    /** Used for a ship's deployment and when checking edits that remove a canal route. */
    @Readonly
    fun hasWaterExit(unit: MapUnit, start: Tile, excluding: Tile? = null): Boolean {
        @LocalState val search = BFS(start) { it != excluding && unit.movement.canPassThrough(it) }
        while (!search.hasEnded()) {
            val tile = search.nextStep() ?: break
            if (tile.isWater) return true
        }
        return false
    }

    /** A replacement, pillage or repair can change a path cached earlier this turn. */
    internal fun improvementChanged(tile: Tile, previous: String?) {
        if (!tile.isLand || !tile.isTilemapInitialized() || !tile.tileMap.hasGameInfo()) return
        val current = tile.getUnpillagedImprovement()
        if (current == previous) return
        val rules = tile.tileMap.gameInfo.quickTweaks?.tileRules ?: return
        if (rules.values.none { it.type == TYPE && (previous in it.allowed || current in it.allowed) }) return
        // The same setters are also called on copies used to preview Improvement yields.
        if (tile.tileMap.getOrNull(tile.position.x, tile.position.y) === tile)
            tile.clearAllPathfindingCaches()
    }

    /** Run on the candidate before any saves are written. Live pillage still allows ships to leave. */
    fun validateChange(game: GameInfo, previousRules: Collection<TileRule>) {
        val previous = previousRules.filter { it.type == TYPE }
        if (previous.isEmpty()) return
        val current = game.quickTweaks?.tileRules?.values.orEmpty()
        for (civ in game.civilizations) {
            val lost = previous.filter { applies(it, civ) }.flatMap { it.allowed }.toSet() -
                current.filter { applies(it, civ) }.flatMap { it.allowed }.toSet()
            if (lost.isEmpty()) continue
            for (ship in civ.units.getCivUnits().filter { it.baseUnit.isWaterUnit }) {
                val tile = ship.currentTile
                if (!tile.isLand || tile.isCityCenter()) continue
                if (!allows(tile, civ) || !hasWaterExit(ship, tile)) {
                    throw UncivShowableException(
                        "Move the ship at " + tile.position.toPrettyString() +
                            " to open water before removing this canal access."
                    )
                }
            }
        }
    }
}
