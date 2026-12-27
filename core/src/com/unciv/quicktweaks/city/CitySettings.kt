package com.unciv.quicktweaks.city

import com.unciv.logic.*
import com.unciv.logic.city.City
import com.unciv.logic.map.HexCoord
import com.unciv.quicktweaks.datch2.DeploymentRule
import com.unciv.quicktweaks.datch5.GovernorRole
import yairm210.purity.annotations.Readonly
import yairm210.purity.annotations.LocalState

class CityDeploymentOrder : IsPartOfGameInfoSerialization {
    var campsFirst:Boolean?=null
    var farthestFirst:Boolean?=null
    var preferredTile: HexCoord? = null

    fun copy() = CityDeploymentOrder().also {
        it.campsFirst = campsFirst
        it.farthestFirst = farthestFirst
        it.preferredTile = preferredTile
    }
    fun isEmpty() = campsFirst == null && farthestFirst == null && preferredTile == null
}

/** One bounded record per explicitly edited City; add future city feature fields here. */
class CitySetting : IsPartOfGameInfoSerialization {
    var gameId=""
    var cityId=""
    var ownerId=""
    var cityName=""
    var deploymentOrder:CityDeploymentOrder?=null
    var governor: GovernorRole? = null
    fun copy()=CitySetting().also {
        it.gameId=gameId;it.cityId=cityId;it.ownerId=ownerId;it.cityName=cityName
        it.deploymentOrder=deploymentOrder?.copy()
        it.governor = governor
    }
    fun isEmpty() = governor == null && deploymentOrder?.isEmpty() != false
}

object CitySettings {
    const val KIND="CitySettings"
    @Readonly fun find(info:GameInfo,id:String)=info.civilizations.asSequence().flatMap {it.cities.asSequence()}.firstOrNull {it.id==id}
    @Readonly fun record(city:City):CitySetting? =
        city.civ.gameInfo.quickTweaks?.citySettings?.get(city.id)?.takeIf {
            it.gameId==city.civ.gameInfo.gameId && it.ownerId==city.civ.civID
        }
    fun setOrder(tweaks: QuickTweaks, city: City, order: CityDeploymentOrder) {
        editRecord(tweaks, city) { it.deploymentOrder = order.takeUnless { order.isEmpty() }?.copy() }
    }

    fun editRecord(tweaks: QuickTweaks, city: City, moveGovernor: Boolean = false, edit: (CitySetting) -> Unit) {
        val gameId = city.civ.gameInfo.gameId
        val ownerId = city.civ.civID
        val current = tweaks.citySettings[city.id]?.takeIf { it.gameId == gameId && it.ownerId == ownerId }
            ?.copy() ?: CitySetting().also {
            it.gameId = gameId
            it.cityId = city.id
            it.ownerId = ownerId
        }
        current.cityName = city.name
        edit(current)
        store(tweaks, current, moveGovernor)
    }

    /** Store the city record used by both the editor and preset application. */
    fun store(tweaks: QuickTweaks, setting: CitySetting, moveGovernor: Boolean = false) {
        val settings = tweaks.citySettings
        if (moveGovernor && setting.governor != null) {
            val iterator = settings.values.iterator()
            while (iterator.hasNext()) {
                val old = iterator.next()
                if (old.cityId == setting.cityId || old.gameId != setting.gameId ||
                    old.ownerId != setting.ownerId || old.governor == null) continue
                old.governor = null
                if (old.isEmpty()) iterator.remove()
            }
        }
        if (setting.isEmpty()) settings.remove(setting.cityId) else settings[setting.cityId] = setting
    }
    /** Pure data validation only: game loading has not attached City/Civilization transients yet. */
    fun problem(setting:CitySetting):String?=when {
        listOf(setting.gameId,setting.cityId,setting.ownerId).any {it.isBlank() || it.length>200} -> "City identity is missing or invalid."
        setting.cityName.isBlank() || setting.cityName.length>200 -> "City display name is missing or invalid."
        setting.isEmpty() -> "City settings contain no overrides."
        else -> null
    }
    fun presetProblem(info:GameInfo,setting:CitySetting):String? {
        problem(setting)?.let {return it}
        if(setting.gameId!=info.gameId)return "This City override belongs to another campaign. Set it from the intended City's City Quick Tweaks."
        val city=find(info,setting.cityId) ?: return "This City no longer exists; the saved override is inactive."
        if(city.civ.civID!=setting.ownerId)return "This City has a different owner; the saved override is inactive."
        return null
    }
    fun description(setting:CitySetting):String {
        val governor = setting.governor?.let { "Governor: " + it.name }
        val order = setting.deploymentOrder ?: return governor.orEmpty()
        return "Deployment order | Priority: "+when(order.campsFirst){null->"Inherit";true->"Camps first";false->"City center first"}+
            " | Distance: "+when(order.farthestFirst){null->"Inherit";true->"Farthest first";false->"Nearest first"}+
            (order.preferredTile?.let { " | Preferred tile: " + it.toPrettyString() } ?: "") +
            " | General deployment must be enabled and include this City's owner." +
            (governor?.let { " | " + it } ?: "")
    }
    @Readonly fun applyOrder(city:City,general:DeploymentRule):DeploymentRule {
        val order=record(city)?.deploymentOrder ?: return general
        @LocalState val effective=DeploymentRule()
        effective.scope=general.scope;effective.unitTarget=general.unitTarget
        effective.improvements=ArrayList(general.improvements)
        effective.campsFirst=order.campsFirst ?: general.campsFirst
        effective.farthestFirst=order.farthestFirst ?: general.farthestFirst
        return effective
    }
}