package com.unciv.quicktweaks.datch1

import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.city.City
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.map.mapunit.MapUnit
import yairm210.purity.annotations.Readonly

class GarrisonRule : IsPartOfGameInfoSerialization {
    var scope="my"
    var units="landWater"
    fun copy()=GarrisonRule().also {it.scope=scope;it.units=units}
}

/** Eligibility only: native policy effects and strength/health arithmetic remain authoritative. */
object GarrisonEligibility {
    const val KIND="Garrison"
    const val NAME="Garrison eligibility"
    val scopes=linkedMapOf("my" to "My nation","all" to "All nations")
    val modes=linkedMapOf("land" to "Land military","landWater" to "Land + Water military","water" to "Water military")
    fun problem(rule:GarrisonRule):String?=when {
        rule.scope !in scopes -> "Choose My nation or All nations."
        rule.units !in modes -> "Choose a supported military domain."
        else -> null
    }
    fun description(rule:GarrisonRule)=modes[rule.units].orEmpty()+
        " count for garrison policies, maintenance exemption and city strength. Native strength and health formula; one defense unit contributes."
    @Readonly
    private fun rule(civ:Civilization)=civ.gameInfo.quickTweaks?.garrison?.takeIf {it.scope=="all" || civ.isHuman()}
    @Readonly
    fun eligible(unit:MapUnit):Boolean {
        if(!unit.isMilitary())return false
        val mode=rule(unit.civ)?.units ?: "land"
        return when(mode){
            "land" -> unit.baseUnit.isLandUnit
            "water" -> unit.baseUnit.isWaterUnit
            "landWater" -> unit.baseUnit.isLandUnit || unit.baseUnit.isWaterUnit
            else -> false
        }
    }
    /** Single selection point for city defense. A later stacking change can select one candidate here. */
    @Readonly
    fun defenseUnit(city:City):MapUnit? =
        if(rule(city.civ)==null)com.unciv.quicktweaks.datch1.navalslot.NavalSlots.garrison(city,eligibleOnly=false) // Preserve native behavior on reset.
        else city.getGarrison()
}