package com.unciv.quicktweaks.datch3

import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.Terrain
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRule

object FeaturePlanting {
    const val TYPE = "plantFeatures"
    const val NAME = "Plant Features"
    const val ID = "plant-features"
    private val vegetation = listOf("Forest", "Jungle")

    fun accepts(feature: Terrain, ruleset: Ruleset): Boolean =
        feature.type == TerrainType.TerrainFeature && !feature.impassable &&
            !feature.hasUnique(UniqueType.ExcludedFromMapEditor) &&
            (feature.occursOn.isEmpty() || feature.occursOn.any {
                val base = ruleset.terrains[it]
                base?.type == TerrainType.Land && !base.impassable
            })

    fun features(ruleset: Ruleset): List<String> =
        ruleset.terrains.values.filter { accepts(it, ruleset) }.map { it.name }.sorted()

    fun template(ruleset: Ruleset) = TileRule().apply {
        id = ID
        type = TYPE
        unitTarget = TerrainWork.WORKERS
        val choices = features(ruleset)
        allowed = vegetation.filterTo(ArrayList()) { it in choices }
    }

    fun title(feature: String) = (if (feature in vegetation) "Plant " else "Add ") + feature

    fun problemAt(tile: Tile, feature: Terrain): String? = when {
        !tile.isLand || !accepts(feature, tile.ruleset) -> "Choose a compatible land Feature."
        feature.name in tile.terrainFeatures -> "The Feature is already here."
        (feature.occursOn.isNotEmpty() && tile.baseTerrain !in feature.occursOn) ||
            tile.terrainFeatures.any { it !in feature.occursOn } -> "This Feature is incompatible with the existing Terrain."
        !hasRequiredNeighbors(tile, feature) -> "The Feature needs different neighboring Terrain."
        else -> null
    }

    private fun hasRequiredNeighbors(tile: Tile, feature: Terrain) =
        feature.getMatchingUniques(UniqueType.NaturalWonderNeighborCount).all { unique ->
            tile.neighbors.count { it.matchesTerrainFilter(unique.params[1], null) } == unique.params[0].toInt()
        } && feature.getMatchingUniques(UniqueType.NaturalWonderNeighborsRange).all { unique ->
            tile.neighbors.count { it.matchesTerrainFilter(unique.params[2], null) } in
                unique.params[0].toInt()..unique.params[1].toInt()
        }
}
