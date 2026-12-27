package com.unciv.quicktweaks.datch3.shoreline

import com.unciv.logic.map.BFS
import com.unciv.logic.map.TileMap
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.ResourceType
import com.unciv.models.ruleset.tile.Terrain
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.datch3.CanalPassage
import com.unciv.quicktweaks.datch3.TerrainWork
import kotlin.random.Random

object ShorelineWork {
    const val TYPE = "shoreline"
    const val ID = "flood-reclaim"
    const val NAME = "Flood / Reclaim"

    private fun editable(terrain: Terrain) =
        !terrain.impassable && !terrain.hasUnique(UniqueType.ExcludedFromMapEditor)

    fun targets(ruleset: Ruleset): List<String> = ruleset.terrains.values
        .filter { editable(it) && (it.type == TerrainType.Land || it.isCoast) }.map { it.name }.sorted()

    fun sources(ruleset: Ruleset): List<String> = ruleset.terrains.values
        .filter { it.type.isBaseTerrain && editable(it) && !it.isFreshwater }.map { it.name }.sorted()

    fun template(ruleset: Ruleset) = TileRule().apply {
        id = ID
        type = TYPE
        unitTarget = TerrainWork.WORKERS
        workTurns = 3
        reclaimTurns = 4
        val available = targets(ruleset)
        val land = "Grassland".takeIf { it in available }
            ?: available.firstOrNull { ruleset.terrains[it]?.type == TerrainType.Land }
        val coast = "Coast".takeIf { it in available } ?: available.firstOrNull { ruleset.terrains[it]?.isCoast == true }
        allowed = listOfNotNull(coast, land).toCollection(ArrayList())
    }

    fun title(terrain: Terrain): String =
        if (terrain.isCoast) "Flood to " + terrain.name else "Reclaim as " + terrain.name

    fun problemAt(unit: MapUnit, tile: Tile, destination: Terrain): String? {
        val origin = unit.currentTile
        if (tile !in origin.neighbors || origin.getOwner() != unit.civ ||
            origin.isLand != unit.baseUnit.isLandUnit || origin.isImpassible())
            return "Stand on an adjacent passable tile in your territory."
        if (!editable(tile.getBaseTerrain()) || !editable(destination))
            return "Choose a passable base terrain."
        if (tile.isLand && !destination.isCoast) return "Flood land into Coast."
        if (tile.isWater && (tile.getBaseTerrain().isFreshwater || destination.type != TerrainType.Land ||
                tile.neighbors.none { it.isLand && !it.isImpassible() }))
            return "Reclaim salt water next to land."
        return null
    }

    /** Only land canals and ports reachable from this shore can lose their last exit here. */
    fun cutsLastExit(tile: Tile): Boolean {
        if (!tile.isWater) return false
        val game = tile.tileMap.gameInfo
        val canalImprovements = game.quickTweaks?.tileRules?.values.orEmpty()
            .filter { it.type == CanalPassage.TYPE }.flatMapTo(HashSet()) { it.allowed }
        val visited = HashSet<Tile>()
        fun landPassage(candidate: Tile) = candidate.isLand &&
            (candidate.isCityCenter() || candidate.getUnpillagedImprovement() in canalImprovements)
        for (neighbor in tile.neighbors) {
            if (!landPassage(neighbor) || neighbor in visited) continue
            val search = BFS(neighbor, ::landPassage)
            search.stepToEnd()
            for (land in search.getReachedTiles()) {
                if (!visited.add(land)) continue
                for (ship in land.getUnits().filter { it.baseUnit.isWaterUnit }) {
                    if (CanalPassage.hasWaterExit(ship, land) &&
                        !CanalPassage.hasWaterExit(ship, land, excluding = tile)) return true
                }
            }
        }
        return false
    }

    fun apply(tile: Tile, destination: Terrain, randomBonus: Boolean) {
        if (tile.improvement != null) tile.removeImprovement()
        if (tile.roadStatus != RoadStatus.None) tile.removeRoad()
        tile.setTileResource(null)
        tile.resourceAmount = 0
        tile.baseTerrain = destination.name
        tile.setTerrainFeatures(emptyList())
        tile.setTerrainTransients()
        tile.invalidateCoastalAdjacency()
        tile.neighbors.forEach { it.invalidateCoastalAdjacency() }
        tile.tileMap.assignContinents(TileMap.AssignContinentsMode.Reassign)
        if (!randomBonus) return

        val candidates = tile.ruleset.tileResources.values.filter {
            it.resourceType == ResourceType.Bonus && it.generatesNaturallyOn(tile)
        }.sortedBy { it.name }
        val seed = tile.tileMap.mapParameters.seed xor (tile.position.hashCode().toLong() shl 32) xor destination.name.hashCode().toLong()
        candidates.randomOrNull(Random(seed))?.let { tile.setTileResource(it) }
    }
}
