package com.unciv.quicktweaks.datch3

import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.Terrain
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRule

object TerrainConversion {
    const val TYPE = "convertTerrain"
    const val NAME = "Change Base Terrain"
    const val ID = "change-base-terrain"

    private fun isCandidate(terrain: Terrain) =
        terrain.type.isBaseTerrain && !terrain.impassable && !terrain.hasUnique(UniqueType.ExcludedFromMapEditor)

    private fun compatible(source: Terrain, target: Terrain): Boolean =
        source.type == target.type &&
            (source.type == TerrainType.Land || source.isCoast == target.isCoast &&
                source.isOcean == target.isOcean && source.isFreshwater == target.isFreshwater)

    fun terrains(ruleset: Ruleset): List<String> {
        val bases = ruleset.terrains.values.filter(::isCandidate)
        return bases.filter { target -> bases.any { it !== target && compatible(it, target) } }
            .map { it.name }.sorted()
    }

    fun template(ruleset: Ruleset) = TileRule().apply {
        id = ID
        type = TYPE
        unitTarget = TerrainWork.WORKERS
        val choices = terrains(ruleset)
        allowed = listOf("Grassland", "Plains").filterTo(ArrayList()) { it in choices }
    }

    fun problemAt(tile: Tile, target: Terrain): String? = when {
        target.name == tile.baseTerrain -> "This is already the tile's base terrain."
        !isCandidate(target) || !compatible(tile.getBaseTerrain(), target) ->
            "Choose a compatible base terrain with the same land or water type."
        else -> null
    }
}
