package com.unciv.quicktweaks.batch4

import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.city.City
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unique.Unique
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.ruleset.unit.BaseUnit
import yairm210.purity.annotations.LocalState
import yairm210.purity.annotations.Readonly

class WaterAccessRule : IsPartOfGameInfoSerialization {
    var scope = "my"
    var buildings = true
    var units = true
    fun copy() = WaterAccessRule().also { it.scope = scope; it.buildings = buildings; it.units = units }
}

/** Owned-water construction, birth and Harbor endpoints; geographic identity stays native. */
object WaterAccess {
    const val KIND = "WaterAccess"
    const val NAME = "Owned non-lake water"
    @Readonly
    fun seaTiles(city: City): Sequence<Tile> = city.getTiles().filter {
        it.getOwner() == city.civ && it.isWater && !it.getBaseTerrain().isFreshwater
    }
    @Readonly
    fun allows(city: City, navalUnits: Boolean): Boolean {
        val rule = city.civ.gameInfo.quickTweaks?.waterAccess ?: return false
        if (rule.scope != "all" && !city.civ.isHuman()) return false
        if (if (navalUnits) !rule.units else !rule.buildings) return false
        return seaTiles(city).any()
    }
    @Readonly
    fun waterFilter(filter: String, ruleset: Ruleset) = filter in listOf("Coast", "Ocean", "Water") ||
        ruleset.terrains[filter]?.let { it.isCoast || it.isOcean } == true

    @Readonly
    fun satisfies(conditional: Unique, city: City, navalUnits: Boolean): Boolean {
        val supported = when (conditional.type) {
            UniqueType.ConditionalAdjacentTo -> waterFilter(conditional.params[0], city.civ.gameInfo.ruleset)
            UniqueType.ConditionalCityFilter -> conditional.params[0] in listOf("Coastal", "in all coastal cities")
            else -> false
        }
        return supported && allows(city, navalUnits)
    }

    /** Probe uses an explicit ID and never joins the civ's units or consumes a real unit ID. */
    @Readonly
    fun birthTile(city: City, unit: BaseUnit): Tile? {
        if (!allows(city, navalUnits = true)) return null
        @LocalState val probe = unit.newMapUnit(city.civ, unitId = -1)
        @LocalState val cache = probe.cache
        return orderedSeaTiles(city).firstOrNull { tile ->
                probe.currentTile = tile
                cache.state = com.unciv.models.ruleset.unique.GameContext(probe)
                probe.movement.canMoveTo(tile)
            }
    }
    @Readonly
    private fun orderedSeaTiles(city: City) = seaTiles(city).sortedWith(
        compareBy<Tile> { it.aerialDistanceTo(city.getCenterTile()) }
            .thenBy { it.position.x }.thenBy { it.position.y })

    /** Stable Harbor endpoint: same birth ordering, without temporary unit occupancy checks. */
    @Readonly
    fun harborTile(city: City): Tile =
        if (!city.isNaval() && allows(city, navalUnits = false))
            orderedSeaTiles(city).firstOrNull() ?: city.getCenterTile()
        else city.getCenterTile()

    fun problem(rule: WaterAccessRule, ruleset: Ruleset): String? = when {
        rule.scope !in listOf("my", "all") -> "Unsupported nation scope."
        !rule.buildings && !rule.units -> "Choose buildings or units, or reset this entry."
        ruleset.terrains.values.none { it.isCoast || it.isOcean } -> "This ruleset has no non-lake water terrain."
        else -> null
    }
    fun description(rule: WaterAccessRule) = "Native adjacency -> owned non-lake water anywhere in this city's territory | " +
        listOfNotNull(if (rule.buildings) "Coastal buildings/wonders + Harbor water connections" else null,
            if (rule.units) "Naval units and water Great People" else null).joinToString(" + ") +
        " | Spawn: nearest legal owned water tile, then coordinate order"
}