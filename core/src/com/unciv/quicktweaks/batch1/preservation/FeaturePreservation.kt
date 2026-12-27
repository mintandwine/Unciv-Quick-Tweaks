package com.unciv.quicktweaks.batch1.preservation

import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch1.TileRules
import yairm210.purity.annotations.Readonly
import java.util.UUID

/** Independent construction aftermath; never grants placement rights or blocks manual removal. */
object FeaturePreservation {
    const val TYPE = "preservation"
    const val ALL_FEATURES = "@allFeatures"
    val scopes = linkedMapOf("human" to "My nation", "all" to "All nations")
    fun features(ruleset: Ruleset) = linkedMapOf(ALL_FEATURES to "All removable Features").apply {
        ruleset.terrains.values.filter { it.type == TerrainType.TerrainFeature }.sortedBy { it.name }
            .forEach { put(it.name, it.name) }
    }
    fun template(ruleset: Ruleset) = TileRule().apply {
        id = UUID.randomUUID().toString(); type = TYPE; terrain = ALL_FEATURES; builders = "human"
        val improvement = ruleset.tileImprovements.values.sortedBy { it.name }.firstOrNull {
            TileRules.isRegular(it) && it.hasUnique(UniqueType.OneTimeTakeOverTilesInRadius)
        } ?: ruleset.tileImprovements.values.firstOrNull { it.isGreatImprovement() }
        allowed = arrayListOf(improvement?.name ?: "Great Improvement")
    }
    fun title(rule: TileRule) = "Preserve Features: " + rule.allowed.joinToString(" / ")
    fun description(rule: TileRule) = (scopes[rule.builders] ?: rule.builders) + " | " +
        (if (rule.terrain == ALL_FEATURES) "All removable Features" else rule.terrain) + " | " +
        rule.allowed.joinToString(" or ") { if (it == "All") "All improvements" else TileRules.filterLabel(it) } +
        " | Automatic construction clearing only; placement and manual removal unchanged"
    fun problem(rule: TileRule, ruleset: Ruleset): String? = when {
        rule.builders !in scopes -> "Unsupported preservation scope."
        rule.terrain !in features(ruleset) -> "Feature is missing from this ruleset."
        rule.allowed.isEmpty() -> "Select at least one improvement or category."
        rule.allowed.any { it != "All" && it != "Great Improvement" && ruleset.tileImprovements[it]?.let { imp -> TileRules.isRegular(imp) } != true } -> "An improvement/category is missing."
        "Great Improvement" in rule.allowed && ruleset.tileImprovements.values.none { it.isGreatImprovement() } -> "This ruleset has no Great improvements."
        else -> null
    }
    @Readonly
    fun preserves(tile: Tile, feature: String, improvement: TileImprovement?, civ: Civilization?): Boolean {
        if (improvement == null || civ == null || !tile.tileMap.hasGameInfo() || !TileRules.isRegular(improvement)) return false
        val context = GameContext(civInfo = civ, tile = tile)
        val rules = tile.tileMap.gameInfo.quickTweaks?.tileRules?.values ?: return false
        return rules.any { rule ->
            rule.type == TYPE && (rule.builders == "all" || rule.builders == "human" && civ.isHuman()) &&
                (rule.terrain == ALL_FEATURES || rule.terrain == feature) &&
                rule.allowed.any { TileRules.matches(improvement, it, context) }
        }
    }
}