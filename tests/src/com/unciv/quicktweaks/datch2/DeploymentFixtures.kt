package com.unciv.quicktweaks.datch2

import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.civilization.*
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.UniqueType

object DeploymentFixtures {
    fun create(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo {
        val g=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        val terrain=g.ruleset.terrains.values.first {it.type==TerrainType.Land && !it.impassable}.name
        for(t in g.tileMap.values){
            t.baseTerrain=terrain;t.setTerrainFeatures(emptyList());t.naturalWonder=null;t.setTileResource(null)
            t.removeImprovement();t.setTerrainTransients()
        }
        for(c in g.civilizations.filter {it.isMajorCiv()}){
            val settler=c.units.getCivUnits().first {it.hasUnique(UniqueType.FoundCity)}
            c.addCity(settler.currentTile.position)
        }
        g.civilizations.forEach {c->c.units.getCivUnits().toList().forEach {it.destroy()};c.popupAlerts.clear()}
        for(c in g.civilizations.filter {it.isMajorCiv()}){
            val city=c.cities.first()
            for((distance,name) in listOf(2 to "Citadel",3 to "Fort")){
                if(name !in g.ruleset.tileImprovements)continue
                val t=city.getCenterTile().getTilesInDistance(distance).filter {
                    it.aerialDistanceTo(city.getCenterTile())==distance && !it.isCityCenter() && it.getOwner()==null
                }.sortedWith(compareBy({it.position.x},{it.position.y})).first()
                city.expansion.takeOwnership(t);t.setImprovementBasic(name)
            }
        }
        return reload(g)
    }
    fun reload(g:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(g))
    fun apply(g:GameInfo,t:QuickTweaks)=QuickTweaksRules.candidate(json().toJson(g),t)
    fun enabled(g:GameInfo,configure:DeploymentRule.()->Unit={}):GameInfo =
        apply(g,(g.quickTweaks?.copy() ?: QuickTweaks()).also {
            it.deployment=DeploymentRule().apply {improvements=arrayListOf("Citadel","Fort");configure()}
        })
    fun demo():GameInfo {
        var g=create();val c=g.getCurrentPlayerCivilization();c.addGold(20000)
        g=apply(g,QuickTweaks().apply {
            units["Warrior"]=UnitStatOverride().apply {
                movement=3;sourceFingerprint=QuickTweaksRules.fingerprint(g.ruleset.units.getValue("Warrior"))
            }
        })
        return g
    }
}