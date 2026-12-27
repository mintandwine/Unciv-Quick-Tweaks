package com.unciv.quicktweaks.datch2

import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.city.City
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.batch4.WaterAccess
import com.unciv.quicktweaks.datch3.CanalPassage
import yairm210.purity.annotations.LocalState
import yairm210.purity.annotations.Readonly

class DeploymentRule : IsPartOfGameInfoSerialization {
    var scope="my"
    var unitTarget="@landMilitary"
    var improvements=arrayListOf("Citadel")
    var campsFirst=true
    var farthestFirst=false
    fun copy()=DeploymentRule().also {
        it.scope=scope;it.unitTarget=unitTarget;it.improvements=ArrayList(improvements)
        it.campsFirst=campsFirst;it.farthestFirst=farthestFirst
    }
}

/** Construction-only placement policy. No IDs consumed, unit registration, queues or history. */
object Deployment {
    const val KIND="Deployment"
    const val NAME="Deployment locations"
    /** Validation runs before BaseUnit.setRuleset: resolve domains from the supplied definitions. */
    @Readonly fun matches(target:String,unit:BaseUnit,ruleset:Ruleset):Boolean {
        val type=ruleset.unitTypes[unit.unitType] ?: return false
        if(!unit.isMilitary || type.isAirUnit())return false
        return when {
            target=="@landMilitary" -> type.isLandUnit()
            target=="@waterMilitary" -> type.isWaterUnit()
            target=="@military" -> true
            target.startsWith("unit:") -> unit.name==target.removePrefix("unit:")
            target.startsWith("type:") -> unit.unitType==target.removePrefix("type:")
            else -> false
        }
    }
    fun targets(ruleset:Ruleset):Map<String,String> =
        AbilityRules.targets("Unit",ruleset).filter { (target,_) ->
            (target in listOf("@landMilitary","@waterMilitary","@military") ||
                target.startsWith("unit:") || target.startsWith("type:")) &&
                ruleset.units.values.any {matches(target,it,ruleset)}
        }.mapValues { (target,label)->if(target=="@military")"Land + Water military units" else label}
    fun improvements(ruleset:Ruleset)=ruleset.tileImprovements.values
        .filter {com.unciv.quicktweaks.batch1.TileRules.isRegular(it)}.map {it.name}.sorted()
    fun template(ruleset:Ruleset)=DeploymentRule().also {
        if("Citadel" !in ruleset.tileImprovements)
            it.improvements=if("Fort" in ruleset.tileImprovements)arrayListOf("Fort") else arrayListOf()
    }
    fun problem(rule:DeploymentRule,ruleset:Ruleset):String?=when {
        rule.scope !in listOf("my","all") -> "Choose My nation or All nations."
        rule.unitTarget !in targets(ruleset) -> "Choose a military unit group, type or unit from this ruleset."
        rule.improvements.isEmpty() -> "Choose at least one deployment Improvement."
        rule.improvements.size!=rule.improvements.distinct().size -> "Deployment Improvements must not repeat."
        rule.improvements.any {it !in improvements(ruleset)} ->
            "A selected deployment Improvement is missing or unsupported."
        else -> null
    }
    fun description(rule:DeploymentRule)=
        (if(rule.campsFirst)"Camps -> City center" else "City center -> Camps")+" | "+
            (if(rule.farthestFirst)"Farthest first" else "Nearest first")+", then x / y | "+
            rule.improvements.joinToString()+" | "+rule.unitTarget.removePrefix("@").removePrefix("unit:").removePrefix("type:")+
            " | Produced/purchased units only; producing City's owned, unpillaged camps; native fallback."
    @Readonly fun camps(city:City,rule:DeploymentRule):List<Tile> =
        city.getTiles().filter {tile ->
            !tile.isCityCenter() && tile.getCity()==city && tile.getOwner()==city.civ &&
                tile.getUnpillagedTileImprovement()?.name in rule.improvements
        }.sortedWith(compareBy<Tile> {
            it.aerialDistanceTo(city.getCenterTile())*(if(rule.farthestFirst)-1 else 1)
        }.thenBy {it.position.x}.thenBy {it.position.y}).toList()
    @Readonly fun candidates(city:City,rule:DeploymentRule):List<Tile> {
        val center = city.getCenterTile()
        val camps = camps(city, rule)
        val automatic = if (rule.campsFirst) camps + center else listOf(center) + camps
        val preferred = com.unciv.quicktweaks.city.CitySettings.record(city)?.deploymentOrder?.preferredTile
            ?: return automatic
        val first = automatic.firstOrNull { it.position == preferred } ?: return automatic
        return listOf(first) + automatic.filter { it != first }
    }
    /** Master enable and Scope come from general settings. */
    @Readonly fun effective(city:City):DeploymentRule? {
        val general=city.civ.gameInfo.quickTweaks?.deployment ?: return null
        if(general.scope!="all" && !city.civ.isHuman())return null
        return com.unciv.quicktweaks.city.CitySettings.applyOrder(city,general)
    }
    /** Shared by purchase availability and actual construction; all native legality remains. */
    @Readonly fun destination(city:City,requested:BaseUnit):Tile? {
        val rule=effective(city) ?: return null
        val base=city.civ.getEquivalentUnit(requested)
        if(!matches(rule.unitTarget,base,city.civ.gameInfo.ruleset))return null
        if(base.isWaterUnit && !city.isNaval() && !WaterAccess.allows(city,navalUnits=true))return null
        @LocalState val probe=base.newMapUnit(city.civ,unitId=-1)
        @LocalState val cache=probe.cache
        for(tile in candidates(city,rule)){
            probe.currentTile=tile
            cache.state=com.unciv.models.ruleset.unique.GameContext(probe)
            if (!probe.movement.canMoveTo(tile)) continue
            if (base.isWaterUnit && tile.isLand && !tile.isCityCenter() && !CanalPassage.hasWaterExit(probe, tile))
                continue
            return tile
        }
        return null
    }
}