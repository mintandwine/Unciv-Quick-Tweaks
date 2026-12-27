package com.unciv.quicktweaks.datch1.navalslot

import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.UncivShowableException
import com.unciv.logic.city.City
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.quicktweaks.datch3.CanalPassage
import yairm210.purity.annotations.Readonly

class NavalSlotRule : IsPartOfGameInfoSerialization {
    var scope="my"
    // Missing in version 1 saves: preserve their City-only behavior.
    var area="city"
    fun copy()=NavalSlotRule().also {it.scope=scope;it.area=area}
}

/** Keep the legacy primary slot valid; the secondary slot is always naval. */
object NavalSlots {
    const val KIND="NavalSlot"
    const val NAME="Naval slot (experimental)"
    const val LEGACY_NAME="City naval slot (experimental)"
    val areas=linkedMapOf("cityWater" to "City centers + all water tiles","city" to "City centers only")
    fun problem(rule:NavalSlotRule)=when {
        rule.scope !in listOf("my","all") -> "Choose My nation or All nations."
        rule.area !in areas -> "Choose City centers only or City centers + all water tiles."
        else -> null
    }
    fun description(rule:NavalSlotRule)="One Land military + one Water military + one Civilian. "+
        areas[rule.area]+". Same civilization's units only; Cities must be yours. Normal terrain access; separate units before disabling or narrowing."
    @Readonly fun allows(tile:Tile,civ:Civilization):Boolean {
        val rule = civ.gameInfo.quickTweaks?.navalSlot ?: return false
        if (rule.scope != "all" && !civ.isHuman()) return false
        if (tile.isCityCenter()) return tile.getOwner() == civ
        return rule.area == "cityWater" && (tile.isWater || CanalPassage.allows(tile, civ))
    }

    /** A ship already in a closed canal can leave its saved slot. Capacity for new arrivals is checked by allows(). */
    @Readonly
    private fun retainsClosedCanalStack(tile: Tile, civ: Civilization): Boolean {
        val rule = civ.gameInfo.quickTweaks?.navalSlot ?: return false
        return tile.isLand && !tile.isCityCenter() && rule.area == "cityWater" &&
            (rule.scope == "all" || civ.isHuman())
    }
    @Readonly fun military(tile:Tile):Sequence<MapUnit> =
        sequenceOf(tile.militaryUnit,tile.extraNavalUnit).filterNotNull()
    /** On water and canals the ship defends before the Land unit. */
    @Readonly fun defender(tile:Tile):MapUnit? =
        if (tile.isWater || !tile.isCityCenter()) tile.extraNavalUnit ?: tile.militaryUnit else tile.militaryUnit
    @Readonly fun occupant(tile:Tile,civ:Civilization,base:BaseUnit):MapUnit? {
        if(!allows(tile,civ) || base.isAirUnit() || !base.isMilitary || !(base.isLandUnit || base.isWaterUnit))return tile.militaryUnit
        return military(tile).firstOrNull {it.baseUnit.isWaterUnit==base.isWaterUnit}
    }
    @Readonly fun occupant(tile:Tile,unit:MapUnit)=occupant(tile,unit.civ,unit.baseUnit)
    @Readonly fun canEnter(tile:Tile,unit:MapUnit,allowSwap:Boolean):Boolean {
        val expanded = allows(tile, unit.civ)
        // A closed canal can still contain its former stack. Either unit can leave; military swaps wait.
        if (tile.extraNavalUnit != null && !expanded && unit.isMilitary()) return false
        // Keep the native allocation-free check on ordinary tiles and when the experiment is disabled.
        if(tile.extraNavalUnit==null && !expanded)return if(unit.isCivilian())
            (tile.civilianUnit==null || allowSwap && tile.civilianUnit!!.owner==unit.owner) &&
                (tile.militaryUnit==null || tile.militaryUnit!!.owner==unit.owner)
        else (tile.militaryUnit==null || allowSwap && tile.militaryUnit!!.owner==unit.owner) &&
                (tile.civilianUnit==null || tile.civilianUnit!!.owner==unit.owner || unit.civ.isAtWarWith(tile.civilianUnit!!.civ))
        val friendly=military(tile).all {it.owner==unit.owner}
        if(unit.isMilitary() && expanded &&
            unit.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CarryAirUnits) &&
            military(tile).any {it!=unit && it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CarryAirUnits)})
            return false // Native cargo stores no carrier ID: do not create ambiguous two-carrier stacks.
        return if(unit.isCivilian())
            (tile.civilianUnit==null || allowSwap && tile.civilianUnit!!.owner==unit.owner) && friendly
        else {
            val occupied=occupant(tile,unit)
            (occupied==null || allowSwap && occupied.owner==unit.owner) && friendly &&
                (tile.civilianUnit==null || tile.civilianUnit!!.owner==unit.owner || unit.civ.isAtWarWith(tile.civilianUnit!!.civ))
        }
    }
    /** Used by the native purchase/production availability check; final placement still checks movement. */
    @Readonly fun canPlace(tile:Tile,civ:Civilization,base:BaseUnit)=
        occupant(tile,civ,base)==null && military(tile).all {it.civ==civ}
    fun put(tile:Tile,unit:MapUnit){
        val previous=tile.militaryUnit
        if(previous!=null && allows(tile,unit.civ) && previous!=unit &&
            previous.baseUnit.isWaterUnit!=unit.baseUnit.isWaterUnit){
            check(tile.extraNavalUnit==null) {"Naval slot is occupied"}
            if(unit.baseUnit.isWaterUnit){
                if(unit.isEscorting())unit.stopEscorting()
                tile.extraNavalUnit=unit
            }else{
                if(previous.isEscorting())previous.stopEscorting()
                tile.extraNavalUnit=previous;tile.militaryUnit=unit
            }
        }else tile.militaryUnit=unit
    }
    /** Promote the surviving ship so unmodified single-unit readers always see an occupant. */
    fun remove(tile:Tile,unit:MapUnit){
        if(tile.extraNavalUnit==unit)tile.extraNavalUnit=null
        else if(tile.militaryUnit==unit){
            tile.militaryUnit=tile.extraNavalUnit;tile.extraNavalUnit=null
        }
    }
    @Readonly fun garrison(city:City,eligibleOnly:Boolean):MapUnit? =
        military(city.getCenterTile()).filter {it.civ==city.civ && (!eligibleOnly || it.canGarrison())}
            .maxByOrNull {it.baseUnit.strength.toLong()*it.health*2 + if(it.baseUnit.isLandUnit)1 else 0}
    @Readonly fun carrier(tile:Tile,air:MapUnit)=military(tile).firstOrNull {it.owner==air.owner && it.isTransportTypeOf(air)}
    /** Runs after map/city transients, before a candidate can be saved. Never relocate or delete units. */
    fun validate(game:GameInfo){
        for(tile in game.tileMap.values){
            val naval=tile.extraNavalUnit ?: continue
            val land=tile.militaryUnit
            if(land==null || !land.isMilitary() || !land.baseUnit.isLandUnit ||
                !naval.isMilitary() || !naval.baseUnit.isWaterUnit || land.owner!=naval.owner ||
                (!allows(tile,naval.civ) && !retainsClosedCanalStack(tile, naval.civ)) ||
                land.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CarryAirUnits) &&
                    naval.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CarryAirUnits))
                throw UncivShowableException("Separate Land and Water military units on affected tiles before disabling or narrowing Naval slot. Only one military carrier can share a tile. No units were moved or removed.")
        }
    }
}