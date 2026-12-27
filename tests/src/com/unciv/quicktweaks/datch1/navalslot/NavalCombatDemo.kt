package com.unciv.quicktweaks.datch1.navalslot

import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.civilization.*
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.unique.UniqueType

/** A fixed, manually supplied test campaign, never an automatic-save/history generator. */
object NavalCombatDemo {
    fun unit(game:GameInfo,label:String)=game.civilizations.asSequence()
        .flatMap {it.units.getCivUnits().asSequence()}.first {it.instanceName==label}
    private fun spawn(civ:Civilization,name:String,label:String,tile:Tile):MapUnit =
        civ.units.placeUnitNearTile(tile.position,civ.gameInfo.ruleset.units.getValue(name))!!.also {
            check(it.currentTile==tile) {"Could not place "+label}
            it.instanceName=label
        }
    fun create():GameInfo {
        val params=GameParameters().apply {
            numberOfCityStates=0;players.clear()
            players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
        }
        var game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        for(tile in game.tileMap.values){
            tile.baseTerrain="Grassland";tile.setTerrainFeatures(emptyList());tile.naturalWonder=null;tile.setTileResource(null)
            tile.removeImprovement();tile.setTerrainTransients()
        }
        for(civ in game.civilizations.filter {it.isMajorCiv()}){
            val settler=civ.units.getCivUnits().first {it.hasUnique(UniqueType.FoundCity)}
            civ.addCity(settler.currentTile.position)
        }
        game.civilizations.forEach {c->c.units.getCivUnits().toList().forEach {it.destroy()}}
        for(tile in game.tileMap.values)if(!tile.isCityCenter()){
            tile.baseTerrain="Coast";tile.setTerrainTransients()
        }
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks().apply {
            navalSlot=NavalSlotRule().apply {scope="all";area="cityWater"}
        })
        val human=game.getCurrentPlayerCivilization()
        val enemy=game.civilizations.first {it.isMajorCiv() && !it.isHuman()}
        for(c in listOf(human,enemy)){
            c.tech.addTechnology("Optics",false);c.popupAlerts.clear();c.notifications.clear()
        }
        human.diplomacyFunctions.makeCivilizationsMeet(enemy)
        human.getDiplomacyManager(enemy)!!.declareWar()
        val center=human.cities.first().getCenterTile()
        val candidates=center.getTilesInDistance(5).filter {
            it.isWater && it.neighbors.count {n->n.isWater}>=4 && it.aerialDistanceTo(center)>=2
        }.sortedWith(compareBy<Tile>({it.aerialDistanceTo(center)},{it.position.x},{it.position.y})).toList()
        val a=candidates.first()
        val b=candidates.first {it.aerialDistanceTo(a)>=4}
        for((letter,target) in listOf("A" to a,"B" to b)){
            target.setOwningCity(null)
            spawn(enemy,"Trireme",letter+" - Ship FIRST (1 HP)",target).health=1
            spawn(enemy,"Warrior",letter+" - Land SECOND (100 HP)",target)
            spawn(enemy,"Worker",letter+" - Civilian (guarded)",target)
            val positions=target.neighbors.filter {it.isWater && it.getUnits().none()}.take(2).toList()
            positions.forEach {it.setOwningCity(null)}
            if(letter=="A"){
                spawn(human,"Destroyer","A - Melee 1",positions[0])
                spawn(human,"Destroyer","A - Melee 2",positions[1])
            }else spawn(human,"Battleship","B - Ranged",positions[0])
        }
        human.notifications.clear()
        human.addNotification("TEST A: select A - Melee 1, attack the adjacent Greek stack. Ship first; Land and Worker survive.",
            MapUnitAction(unit(game,"A - Melee 1")),NotificationCategory.General,"Destroyer")
        human.addNotification("TEST A follow-up: A - Melee 2 can attack the remaining Land unit, then occupy and capture the Worker.",
            MapUnitAction(unit(game,"A - Melee 2")),NotificationCategory.General,"Destroyer")
        human.addNotification("TEST B: B - Ranged attacks the adjacent Greek stack. Ship first; other units remain untouched.",
            MapUnitAction(unit(game,"B - Ranged")),NotificationCategory.General,"Battleship")
        for(c in game.civilizations){c.popupAlerts.clear();c.cache.updateViewableTiles()}
        NavalSlots.validate(game)
        return UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
    }
}