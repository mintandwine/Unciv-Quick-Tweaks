package com.unciv.quicktweaks.catch1

import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch1.preservation.FeaturePreservation
import com.unciv.quicktweaks.batch2.AbilityRules
import yairm210.purity.annotations.Readonly
import java.util.UUID

/** A unit-specific exception to the native impassability check; terrain definitions stay intact. */
object TerrainPassage {
    const val TYPE = "passage"
    fun template() = TileRule().apply {
        id = UUID.randomUUID().toString(); type = TYPE; terrain = TileRules.NATURAL_WONDERS
        unitTarget = "@land"; builders = "human"
    }
    fun terrains(ruleset: Ruleset) = linkedMapOf<String, String>().apply {
        TileRules.terrainOptions(ruleset).forEach { put(it, TileRules.terrainLabel(it)) }
    }
    private fun unitLabel(target: String) = AbilityRules.groups[target]?.first ?: target.removePrefix("unit:").removePrefix("type:")
    fun title(rule: TileRule) = "Terrain passage: " + TileRules.terrainLabel(rule.terrain) + " / " + unitLabel(rule.unitTarget)
    fun description(rule: TileRule) = (FeaturePreservation.scopes[rule.builders] ?: rule.builders) + " | " +
        unitLabel(rule.unitTarget) + " | " + TileRules.terrainLabel(rule.terrain) +
        " | Ordinary movement; other movement and construction rules stay normal"
    fun problem(rule: TileRule, ruleset: Ruleset): String? = when {
        rule.builders !in FeaturePreservation.scopes -> "Unsupported passage scope."
        rule.terrain == TileRules.NATURAL_WONDERS && ruleset.terrains.values.none { TileRules.matchesTerrain(rule.terrain, it) } -> "This ruleset has no Natural wonders."
        rule.terrain != TileRules.NATURAL_WONDERS && rule.terrain !in ruleset.terrains -> "Terrain is missing: " + rule.terrain
        rule.unitTarget !in AbilityRules.targets("Unit", ruleset) -> "The selected unit or unit group is missing from this ruleset."
        else -> null
    }
    @Readonly
    fun allows(unit: MapUnit, tile: Tile): Boolean {
        val rules = unit.civ.gameInfo.quickTweaks?.tileRules?.values ?: return false
        return rules.any { rule ->
            rule.type == TYPE && (rule.builders == "all" || rule.builders == "human" && unit.civ.isHuman()) &&
                AbilityRules.matchesUnit(rule.unitTarget, unit) &&
                tile.allTerrains.any { TileRules.matchesTerrain(rule.terrain, it) }
        }
    }
}