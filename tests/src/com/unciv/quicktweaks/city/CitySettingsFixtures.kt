package com.unciv.quicktweaks.city

import com.unciv.logic.GameInfo
import com.unciv.quicktweaks.datch2.DeploymentFixtures

object CitySettingsFixtures {
    fun create():GameInfo {
        val g=DeploymentFixtures.demo()
        val civ=g.getCurrentPlayerCivilization()
        val site=g.tileMap.values.first {tile->tile.getOwner()==null && g.civilizations.flatMap {it.cities}.all {
            it.getCenterTile().aerialDistanceTo(tile)>=7
        }}
        val city=civ.addCity(site.position)
        for((distance,name) in listOf(2 to "Citadel",3 to "Fort")){
            val tile=city.getCenterTile().getTilesInDistance(distance).first {
                it.aerialDistanceTo(city.getCenterTile())==distance && it.getOwner()==null && !it.isCityCenter()
            }
            city.expansion.takeOwnership(tile);tile.setImprovementBasic(name)
        }
        return DeploymentFixtures.reload(g)
    }
}