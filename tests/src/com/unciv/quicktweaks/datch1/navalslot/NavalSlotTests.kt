package com.unciv.quicktweaks.datch1.navalslot

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.battle.*
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.models.UpgradeUnitAction
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.datch1.GarrisonRule
import com.unciv.quicktweaks.datch1.GarrisonEligibility
import com.unciv.quicktweaks.catch5.Adjacency
import com.unciv.testing.BaseTestRunner
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsUpgrade
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class NavalSlotTests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)
    }
    private fun campaign(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        val land=game.ruleset.terrains.values.first {it.type==TerrainType.Land}.name
        for(tile in game.tileMap.values){tile.baseTerrain=land;tile.setTerrainFeatures(emptyList());tile.naturalWonder=null;tile.setTerrainTransients()}
        for(civ in game.civilizations.filter {it.isMajorCiv()}){
            val settler=civ.units.getCivUnits().first {it.hasUnique(UniqueType.FoundCity)}
            val city=civ.addCity(settler.currentTile.position);settler.destroy()
            city.getCenterTile().getUnits().toList().forEach {it.destroy()}
            for(coast in city.getCenterTile().neighbors.filter {it.getUnits().none()}.take(2)){
                coast.baseTerrain=game.ruleset.terrains.values.first {it.isCoast}.name;coast.setTerrainTransients()
            }
        }
        return reload(game)
    }
    private fun reload(g:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(g))
    private fun apply(g:GameInfo,t:QuickTweaks)=QuickTweaksRules.candidate(json().toJson(g),t)
    private fun enabled(g:GameInfo,scope:String="my")=apply(g,QuickTweaks().apply {navalSlot=NavalSlotRule().apply {this.scope=scope}})
    private fun human(g:GameInfo)=g.getCurrentPlayerCivilization()
    private fun ai(g:GameInfo)=g.civilizations.first {it.isMajorCiv() && !it.isHuman()}
    private fun spawn(c:Civilization,name:String):MapUnit {
        val center=c.cities.first().getCenterTile()
        val unit=c.units.placeUnitNearTile(center.position,c.gameInfo.ruleset.units.getValue(name))!!
        assertEquals(name,center,unit.currentTile);return unit
    }
    private fun waterGame(scope:String="my")=apply(campaign(),QuickTweaks().apply {
        navalSlot=NavalSlotRule().apply {this.scope=scope;area="cityWater"}
    })
    private fun embark(c:Civilization,ocean:Boolean=false){
        c.tech.addTechnology("Optics",false)
        if(ocean)c.tech.addTechnology("Astronomy",false)
    }
    private fun water(c:Civilization,terrain:String="Coast") =
        c.cities.first().getCenterTile().neighbors.first {it.isWater && it.getUnits().none()}.also {
            it.baseTerrain=terrain;it.setTerrainTransients()
        }
    private fun spawnAt(c:Civilization,name:String,tile:com.unciv.logic.map.tile.Tile):MapUnit =
        c.units.placeUnitNearTile(tile.position,c.gameInfo.ruleset.units.getValue(name))!!.also {
            assertEquals(name,tile,it.currentTile)
        }
    @Test fun waterCoastLakeAndOceanAcceptBothEntryOrdersAndCivilian(){
        for(terrain in listOf("Coast","Lakes","Ocean"))for(shipFirst in listOf(false,true)){
            val game=waterGame();val c=human(game);embark(c,true)
            val tile=water(c,terrain);tile.setOwningCity(null)
            val shipName=if(terrain=="Ocean")"Destroyer" else "Trireme"
            val first=spawnAt(c,if(shipFirst)shipName else "Warrior",tile)
            val second=spawnAt(c,if(shipFirst)"Warrior" else shipName,tile)
            val worker=spawnAt(c,"Worker",tile)
            assertTrue(tile.militaryUnit!!.isEmbarked());assertEquals(shipName,tile.extraNavalUnit!!.name)
            assertEquals(setOf(first.id,second.id,worker.id),tile.getUnits().map {it.id}.toSet())
            val loaded=reload(game);val saved=loaded.tileMap[tile.position]
            assertEquals(setOf(first.id,second.id,worker.id),saved.getUnits().map {it.id}.toSet())
            assertEquals(1000021,loaded.version.number);NavalSlots.validate(loaded)
        }
    }
    @Test fun waterModeKeepsEmbarkOceanTerritoryScopeAndSameDomainRestrictions(){
        val game=waterGame();val c=human(game);val tile=water(c)
        val land=spawn(c,"Warrior");val ship=spawnAt(c,"Trireme",tile)
        assertEquals(com.unciv.logic.map.mapunit.movement.UnitMovement.CannotMoveToReason.CannotEmbark,
            land.movement.getCannotMoveToReason(tile))
        embark(c);assertTrue(land.movement.canMoveTo(tile));land.movement.moveToTile(tile)
        val otherLand=spawn(c,"Warrior");val otherShip=spawn(c,"Trireme")
        assertFalse(otherLand.movement.canMoveTo(tile));assertFalse(otherShip.movement.canMoveTo(tile))
        val ordinaryLand=c.cities.first().getCenterTile().neighbors.first {it.isLand && it.getUnits().none()}
        assertFalse(NavalSlots.allows(ordinaryLand,c));assertFalse(ship.movement.canMoveTo(ordinaryLand))
        val foreign=ai(game);val foreignTile=water(foreign)
        assertFalse(NavalSlots.allows(foreignTile,foreign))
        c.diplomacyFunctions.makeCivilizationsMeet(foreign)
        val blocked=water(c);blocked.setOwningCity(foreign.cities.first())
        assertFalse(otherLand.movement.canMoveTo(blocked))
        blocked.setOwningCity(null);blocked.baseTerrain="Ocean";blocked.setTerrainTransients()
        assertEquals(com.unciv.logic.map.mapunit.movement.UnitMovement.CannotMoveToReason.CannotEnterOcean,
            otherLand.movement.getCannotMoveToReason(blocked))
        embark(c,true);assertTrue(otherLand.movement.canMoveTo(blocked))
        val all=apply(game,game.quickTweaks!!.copy().apply {navalSlot!!.scope="all"})
        val ac=ai(all);embark(ac);val at=water(ac)
        spawnAt(ac,"Warrior",at);spawnAt(ac,"Trireme",at);NavalSlots.validate(all)
    }
    @Test fun waterMovementUpgradeAndTurnKeepSurvivorsAndState(){
        var game=waterGame();val c=human(game);embark(c)
        val tile=water(c);val land=spawnAt(c,"Warrior",tile);val ship=spawnAt(c,"Trireme",tile)
        land.promotions.addPromotion("Drill I",true);ship.health=61
        val ids=setOf(land.id,ship.id)
        val exit=tile.neighbors.first {it.isLand && it.getUnits().none() && !it.isCityCenter()}
        land.movement.moveToTile(exit);assertSame(ship,tile.militaryUnit);assertNull(tile.extraNavalUnit)
        land.currentMovement=10f;land.movement.moveToTile(tile);assertSame(ship,tile.extraNavalUnit)
        val shipExit=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
        shipExit.baseTerrain="Coast";shipExit.setTerrainTransients()
        ship.currentMovement=10f;ship.movement.moveToTile(shipExit)
        assertSame(land,tile.militaryUnit);ship.currentMovement=10f;ship.movement.moveToTile(tile)
        for(unit in listOf(land,ship)){
            val action=UnitActionsUpgrade.getFreeUpgradeAction(unit).filterIsInstance<UpgradeUnitAction>().first()
            action.action!!.invoke()
        }
        game=reload(game.clone());game.nextTurn();game=reload(game)
        val live=game.tileMap[tile.position]
        assertEquals(ids,NavalSlots.military(live).map {it.id}.toSet())
        assertTrue(live.militaryUnit!!.promotions.promotions.contains("Drill I"))
        assertEquals(61,live.extraNavalUnit!!.health);NavalSlots.validate(game)
    }
    @Test fun waterCombatShipScreensLandAndCivilianWithoutFreeSecondKill(){
        val game=waterGame();val c=human(game);embark(c)
        val tile=water(c);val land=spawnAt(c,"Warrior",tile);val ship=spawnAt(c,"Trireme",tile)
        val worker=spawnAt(c,"Worker",tile)
        val enemy=ai(game);c.diplomacyFunctions.makeCivilizationsMeet(enemy)
        c.getDiplomacyManager(enemy)!!.declareWar()
        val from=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
        from.baseTerrain="Coast";from.setOwningCity(null);from.setTerrainTransients()
        val attacker=spawnAt(enemy,"Battleship",from)
        assertSame(ship,(Battle.getMapCombatantOfTile(tile) as MapUnitCombatant).unit)
        ship.health=1;Battle.attack(MapUnitCombatant(attacker),Battle.getMapCombatantOfTile(tile)!!)
        assertTrue(ship.isDestroyed);assertFalse(land.isDestroyed);assertFalse(worker.isDestroyed)
        assertEquals(100,land.health);assertSame(land,tile.militaryUnit);assertNull(tile.extraNavalUnit)
        assertSame(land,(Battle.getMapCombatantOfTile(tile) as MapUnitCombatant).unit)
        assertEquals(c,worker.civ);reload(game)
    }
    @Test fun waterMeleeCannotAdvanceOrCaptureCivilianWhileOtherMilitarySurvives(){
        val game=waterGame();val c=human(game);embark(c)
        val tile=water(c);val land=spawnAt(c,"Warrior",tile);val ship=spawnAt(c,"Trireme",tile)
        val worker=spawnAt(c,"Worker",tile);val enemy=ai(game)
        c.diplomacyFunctions.makeCivilizationsMeet(enemy);c.getDiplomacyManager(enemy)!!.declareWar()
        val from=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
        from.baseTerrain="Coast";from.setOwningCity(null);from.setTerrainTransients()
        val attacker=spawnAt(enemy,"Destroyer",from);ship.health=1
        Battle.attack(MapUnitCombatant(attacker),Battle.getMapCombatantOfTile(tile)!!)
        assertTrue(ship.isDestroyed);assertFalse(land.isDestroyed);assertEquals(c,worker.civ)
        assertEquals(from,attacker.currentTile);assertFalse(attacker.movement.canMoveTo(tile));reload(game)
        attacker.attacksThisTurn=0;attacker.currentMovement=10f;land.health=1
        Battle.attack(MapUnitCombatant(attacker),Battle.getMapCombatantOfTile(tile)!!)
        assertTrue(land.isDestroyed);assertEquals(tile,attacker.currentTile);assertEquals(enemy,worker.civ)
        reload(game)
    }
    @Test fun prizeShipSpawnCannotStealCivilianStillProtectedByLand(){
        val game=waterGame();val c=human(game);embark(c)
        val tile=water(c);val land=spawnAt(c,"Warrior",tile);val ship=spawnAt(c,"Trireme",tile)
        val worker=spawnAt(c,"Worker",tile);val enemy=ai(game)
        c.diplomacyFunctions.makeCivilizationsMeet(enemy);c.getDiplomacyManager(enemy)!!.declareWar()
        val from=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
        from.baseTerrain="Coast";from.setOwningCity(null);from.setTerrainTransients()
        val attacker=spawnAt(enemy,"Destroyer",from);ship.takeDamage(100)
        val freeWater=tile.neighbors.first {it!=from && it.getUnits().none() && !it.isCityCenter()}
        freeWater.baseTerrain="Coast";freeWater.setOwningCity(null);freeWater.setTerrainTransients()
        val capture=BattleUnitCapture::class.java.getDeclaredMethod("spawnCapturedUnit",MapUnitCombatant::class.java,MapUnitCombatant::class.java)
        capture.isAccessible=true
        assertEquals(true,capture.invoke(BattleUnitCapture,MapUnitCombatant(ship),MapUnitCombatant(attacker)))
        assertSame(land,tile.militaryUnit);assertEquals(c,worker.civ);assertFalse(worker.isDestroyed)
        assertTrue(enemy.units.getCivUnits().any {it.name=="Trireme" && it.currentTile!=tile});reload(game)
    }
    @Test fun waterCarrierKeepsCargoAfterLandLossAndCanSailOut(){
        val game=waterGame();val c=human(game);embark(c)
        val tile=water(c);val land=spawnAt(c,"Warrior",tile);val carrier=spawnAt(c,"Carrier",tile)
        val fighter=spawnAt(c,"Fighter",tile);assertTrue(fighter.isTransported)
        land.destroy();assertSame(carrier,tile.militaryUnit);assertFalse(fighter.isDestroyed)
        val newLand=spawnAt(c,"Warrior",tile);assertSame(carrier,tile.extraNavalUnit)
        val exit=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
        exit.baseTerrain="Coast";exit.setTerrainTransients()
        carrier.movement.moveToTile(exit)
        assertSame(newLand,tile.militaryUnit);assertEquals(exit,fighter.currentTile)
        assertTrue(fighter.isTransported);reload(game)
    }
    @Test fun waterMixedPresetLegacyMigrationAndNarrowingAreSafe(){
        var game=waterGame("all");val c=human(game);embark(c)
        val tile=water(c);spawnAt(c,"Warrior",tile);val ship=spawnAt(c,"Trireme",tile)
        val preset=QuickTweaksCatalog.capture(game,"Water mixed")
        assertEquals(16,preset.formatVersion);assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val copy=preset.entries.single().copy();copy.navalSlot!!.area="city"
        assertEquals("cityWater",preset.entries.single().navalSlot!!.area)
        val before=json().toJson(game)
        for(change in listOf<QuickTweaks.()->Unit>(
            {navalSlot!!.area="city"},{navalSlot=null}
        )){
            try{apply(game,game.quickTweaks!!.copy().apply(change));fail("Must refuse an illegal existing water stack")}
            catch(ex:UncivShowableException){assertTrue(ex.message!!.contains("Separate Land"))}
            assertEquals(before,json().toJson(game))
        }
        val exit=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
        exit.baseTerrain="Coast";exit.setTerrainTransients();ship.movement.moveToTile(exit)
        game=apply(game,game.quickTweaks!!.copy().apply {navalSlot!!.area="city"})
        assertEquals(1000020,reload(game).version.number)
        val legacy=QuickTweaksCatalog.capture(game,"Old City mode")
        legacy.entries.single().name=NavalSlots.LEGACY_NAME
        assertEquals(15,legacy.formatVersion);assertTrue(QuickTweaksCatalog.preview(game,legacy).all {it.problem==null})
        val duplicate=legacy.entries.single().copy().also {it.name=NavalSlots.NAME}
        legacy.entries.add(duplicate);assertTrue(QuickTweaksCatalog.preview(game,legacy).all {it.problem=="Duplicate entry in this preset."})
        assertEquals("city",json().fromJson(NavalSlotRule::class.java,"{\"scope\":\"my\"}").area)
    }
    @Test fun waterNavalZoneOfControlRemainsActiveWithEmbarkedLandOnTop(){
        val game=waterGame();val c=human(game);embark(c)
        val tile=water(c);spawnAt(c,"Warrior",tile);spawnAt(c,"Trireme",tile)
        val enemy=ai(game);c.diplomacyFunctions.makeCivilizationsMeet(enemy)
        c.getDiplomacyManager(enemy)!!.declareWar()
        val from=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter() &&
            it.neighbors.any {next->next!=tile && next in tile.neighbors && next.getUnits().none() && !next.isCityCenter()}}
        val to=from.neighbors.first {it!=tile && it in tile.neighbors && it.getUnits().none() && !it.isCityCenter()}
        for(t in listOf(from,to)){t.baseTerrain="Coast";t.setOwningCity(null);t.setTerrainTransients()}
        val attacker=spawnAt(enemy,"Trireme",from)
        val normal=com.unciv.logic.map.mapunit.movement.MovementCost.getMovementCostBetweenAdjacentTiles(attacker,from,to,false)
        val controlled=com.unciv.logic.map.mapunit.movement.MovementCost.getMovementCostBetweenAdjacentTiles(attacker,from,to,true)
        assertTrue("Ship's native zone of control must still apply",controlled>normal)
    }
    @Test fun bothEntryOrdersKeepLandNavalCivilianAndUniqueIDs(){
        for(shipFirst in listOf(false,true)){
            val game=enabled(campaign());val c=human(game)
            val first=spawn(c,if(shipFirst)"Trireme" else "Warrior")
            val second=spawn(c,if(shipFirst)"Warrior" else "Trireme")
            val worker=spawn(c,"Worker");val center=c.cities.first().getCenterTile()
            assertEquals("Warrior",center.militaryUnit!!.name);assertEquals("Trireme",center.extraNavalUnit!!.name)
            assertEquals(setOf(first.id,second.id,worker.id),center.getUnits().map {it.id}.toSet())
            assertEquals(3,center.clone().getUnits().count());NavalSlots.validate(game)
        }
    }
    @Test fun disabledScopeSecondSameDomainAndOutsideCityKeepNormalRestrictions(){
        var game=campaign();val c=human(game);val land=spawn(c,"Warrior")
        val ship=c.units.placeUnitNearTile(land.currentTile.position,game.ruleset.units.getValue("Trireme"))!!
        assertFalse(ship.movement.canMoveTo(land.currentTile))
        game=enabled(game);val h=human(game);val center=h.cities.first().getCenterTile()
        val water=h.units.getCivUnits().first {it.name=="Trireme"}
        assertTrue(water.movement.canMoveTo(center));water.movement.moveToTile(center)
        assertFalse(h.units.getCivUnits().first {it.name=="Warrior"}.movement.canMoveTo(center))
        assertFalse(center.getUnits().first {it.name=="Trireme"}.movement.canMoveTo(center))
        val outside=center.neighbors.first {it.isLand && !it.isCityCenter()}
        assertFalse(water.movement.canMoveTo(outside))
        val ac=ai(game);spawn(ac,"Warrior")
        val otherShip=ac.units.placeUnitNearTile(ac.cities.first().location.toHexCoord(),game.ruleset.units.getValue("Trireme"))!!
        assertFalse(otherShip.movement.canMoveTo(ac.cities.first().getCenterTile()))
        game=apply(game,game.quickTweaks!!.copy().apply {navalSlot!!.scope="all"})
        val liveShip=ai(game).units.getCivUnits().first {it.name=="Trireme"}
        assertTrue(liveShip.movement.canMoveTo(ai(game).cities.first().getCenterTile()))
    }
    @Test fun movingEitherUnitOutAndBackPromotesSurvivorWithoutLoss(){
        val game=enabled(campaign());val c=human(game);val land=spawn(c,"Warrior");val ship=spawn(c,"Trireme");spawn(c,"Worker")
        val center=c.cities.first().getCenterTile();val ids=c.units.getCivUnits().map {it.id}.toSet()
        val landExit=center.neighbors.first {it.isLand && it.getUnits().none()}
        land.movement.moveToTile(landExit)
        assertSame(ship,center.militaryUnit);assertNull(center.extraNavalUnit)
        land.currentMovement=10f;land.movement.moveToTile(center);assertSame(ship,center.extraNavalUnit)
        val waterExit=center.neighbors.first {it.isWater && it.getUnits().none()}
        ship.movement.moveToTile(waterExit)
        assertSame(land,center.militaryUnit);assertNull(center.extraNavalUnit)
        ship.currentMovement=10f;ship.movement.moveToTile(center)
        assertEquals(ids,c.units.getCivUnits().map {it.id}.toSet());NavalSlots.validate(game)
    }
    @Test fun normalTurnProcessingKeepsBothHumanMilitaryUnits(){
        val game=enabled(campaign(),"all");val c=human(game)
        val land=spawn(c,"Warrior");val ship=spawn(c,"Trireme");spawn(c,"Worker")
        val ids=c.units.getCivUnits().map {it.id}.toSet()
        spawn(ai(game),"Warrior");spawn(ai(game),"Trireme")
        game.nextTurn()
        assertEquals(ids,c.units.getCivUnits().map {it.id}.toSet())
        assertFalse(land.isDestroyed);assertFalse(ship.isDestroyed)
        assertEquals(3,c.cities.first().getCenterTile().getUnits().count());reload(game)
    }
    @Test fun destructionDisbandAndEscortDoNotAffectOtherSlot(){
        val game=enabled(campaign());val c=human(game)
        val ship=spawn(c,"Trireme");val worker=spawn(c,"Worker")
        ship.startEscorting();assertTrue(ship.isEscorting())
        val land=spawn(c,"Warrior")
        assertFalse(ship.isEscorting());assertFalse(worker.isEscorting())
        ship.startEscorting();assertFalse(ship.isEscorting())
        land.startEscorting();assertTrue(land.isEscorting())
        ship.disband();assertFalse(land.isDestroyed);assertFalse(worker.isDestroyed)
        assertTrue(land.isEscorting());assertTrue(worker.isEscorting())
        val replacement=spawn(c,"Trireme");land.destroy()
        assertSame(replacement,c.cities.first().getCenterTile().militaryUnit);assertNull(c.cities.first().getCenterTile().extraNavalUnit)
        assertFalse(worker.isEscorting());NavalSlots.validate(game)
    }
    @Test fun reloadCloneAndUpgradePreserveBothSlotsAndUnitState(){
        var game=enabled(campaign());val c=human(game);val land=spawn(c,"Warrior");val ship=spawn(c,"Trireme")
        land.promotions.addPromotion("Drill I",true);ship.health=61
        val landId=land.id;val shipId=ship.id
        game=reload(game.clone());val hc=human(game);var center=hc.cities.first().getCenterTile()
        assertEquals(landId,center.militaryUnit!!.id);assertEquals(shipId,center.extraNavalUnit!!.id);assertEquals(61,center.extraNavalUnit!!.health)
        for(unit in listOf(center.militaryUnit!!,center.extraNavalUnit!!)){
            val action=UnitActionsUpgrade.getFreeUpgradeAction(unit).filterIsInstance<UpgradeUnitAction>().first()
            assertNotNull(action.action);action.action!!.invoke()
            assertEquals(action.unitToUpgradeTo.name,hc.units.getCivUnits().first {it.id==unit.id}.name)
        }
        game=reload(game);center=human(game).cities.first().getCenterTile()
        assertEquals(setOf(landId,shipId),NavalSlots.military(center).map {it.id}.toSet())
        assertTrue(center.militaryUnit!!.promotions.promotions.contains("Drill I"));NavalSlots.validate(game)
    }
    @Test fun nativeProductionAndNavalSwapUseTheFreeDomainSlot(){
        val game=enabled(campaign());val c=human(game);val land=spawn(c,"Warrior");val city=c.cities.first()
        assertTrue(city.canPlaceNewUnit(game.ruleset.units.getValue("Trireme")))
        assertFalse(city.canPlaceNewUnit(game.ruleset.units.getValue("Warrior")))
        city.cityConstructions.completeConstruction(game.ruleset.units.getValue("Trireme"))
        val ship=city.getCenterTile().extraNavalUnit!!
        assertFalse(city.canPlaceNewUnit(game.ruleset.units.getValue("Trireme")))
        val coast=city.getCenterTile().neighbors.first {it.isWater && it.getUnits().none()}
        val other=c.units.placeUnitNearTile(coast.position,game.ruleset.units.getValue("Trireme"))!!
        ship.currentMovement=10f;other.currentMovement=10f
        ship.movement.swapMoveToTile(other.currentTile)
        assertSame(land,city.getCenterTile().militaryUnit);assertSame(other,city.getCenterTile().extraNavalUnit)
        assertEquals(coast,ship.currentTile);NavalSlots.validate(game)
    }
    @Test fun cityPoliciesApplyOnceAndDefenseChoosesOneHealthAdjustedEligibleUnit(){
        var game=enabled(campaign());game=apply(game,game.quickTweaks!!.copy().apply {garrison=GarrisonRule()})
        val c=human(game);c.policies.freePolicies=100;c.policies.adopt(game.ruleset.policies.getValue("Military Caste"))
        val land=spawn(c,"Warrior");val ship=spawn(c,"Trireme");val city=c.cities.first()
        city.cityStats.update();val both=city.cityStats.currentCityStats.culture
        assertSame(ship,city.getGarrison());assertSame(ship,GarrisonEligibility.defenseUnit(city))
        ship.health=25;assertSame(land,city.getGarrison());assertSame(land,GarrisonEligibility.defenseUnit(city))
        ship.movement.moveToTile(city.getCenterTile().neighbors.first {it.isWater && it.getUnits().none()})
        city.cityStats.update();assertEquals(both,city.cityStats.currentCityStats.culture,0.001f)
    }
    @Test fun nativeCityCaptureRemovesBothDefendersAndAircraft(){
        val game=enabled(campaign(),"all");val other=ai(game);val city=other.cities.first()
        val land=spawn(other,"Warrior");val ship=spawn(other,"Trireme");val air=spawn(other,"Fighter")
        val c=human(game);c.diplomacyFunctions.makeCivilizationsMeet(other)
        val near=city.getCenterTile().neighbors.first {it.isLand && it.getUnits().none()}
        val attacker=c.units.placeUnitNearTile(near.position,game.ruleset.units.getValue("Modern Armor"))!!
        city.health=1;Battle.attack(MapUnitCombatant(attacker),CityCombatant(city))
        assertEquals(c,city.civ);assertTrue(land.isDestroyed);assertTrue(ship.isDestroyed);assertTrue(air.isDestroyed)
        assertNull(city.getCenterTile().extraNavalUnit);assertTrue(city.getCenterTile().getUnits().all {it.civ==c})
        reload(game)
    }
    @Test fun carrierInSecondarySlotStillAcceptsAndTransportsAircraft(){
        val game=enabled(campaign());val c=human(game);val land=spawn(c,"Warrior");val carrier=spawn(c,"Carrier")
        val city=c.cities.first()
        repeat(city.getMaxAirUnits()+1){spawn(c,"Fighter")}
        val cargo=city.getCenterTile().airUnits.first {it.isTransported}
        assertTrue(Unique("Can move after attacking <when carried by [Carrier] units>").conditionalsApply(GameContext(civInfo=c,unit=cargo)))
        val coast=city.getCenterTile().neighbors.first {it.isWater && it.getUnits().none()}
        carrier.movement.moveToTile(coast)
        assertSame(land,city.getCenterTile().militaryUnit);assertEquals(coast,cargo.currentTile);assertTrue(cargo.isTransported)
        assertTrue(city.getCenterTile().airUnits.none {it.id==cargo.id});reload(game)
    }
    @Test fun twoMilitaryCarriersCannotCreateAmbiguousCargoOwnership(){
        var game=enabled(campaign())
        val edit=com.unciv.quicktweaks.catch2.OriginalAbilities.template("Warrior",QuickTweaksCatalog.baseline(game),"Unit").apply {
            scope="my";additions.add("Can carry [1] [Air] units")
        }
        game=apply(game,game.quickTweaks!!.copy().apply {originalAbilities["Unit/Warrior"]=edit})
        val c=human(game);val land=spawn(c,"Warrior");assertTrue(land.hasUnique(UniqueType.CarryAirUnits))
        val carrier=c.units.placeUnitNearTile(land.currentTile.position,game.ruleset.units.getValue("Carrier"))!!
        assertNotEquals(land.currentTile,carrier.currentTile)
        assertFalse(carrier.movement.canMoveTo(land.currentTile));assertNull(land.currentTile.extraNavalUnit)
    }
    @Test fun mixedPresetAndResetNeverRemoveOrRelocateOverlappingUnits(){
        var game=enabled(campaign(),"all");val c=human(game);spawn(c,"Warrior");val ship=spawn(c,"Trireme")
        val ability=Adjacency.continuous(game.ruleset)
        game=apply(game,game.quickTweaks!!.copy().apply {abilityRules[ability.id]=ability})
        val preset=QuickTweaksCatalog.capture(game,"Naval mixed");assertEquals(15,preset.formatVersion)
        assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        assertEquals(1000020,reload(game).version.number)
        val before=json().toJson(game)
        val entries=preset.entries;val naval=entries.first {it.navalSlot!=null}
        val copy=naval.copy();copy.navalSlot!!.scope="my";assertEquals("all",naval.navalSlot!!.scope)
        val merged=QuickTweaksCatalog.applyEntries(game,entries,false)
        QuickTweaksCatalog.remove(merged,naval)
        try{apply(game,merged);fail("Reset must be blocked while units overlap")}catch(ex:UncivShowableException){assertTrue(ex.message!!.contains("Separate"))}
        assertEquals(before,json().toJson(game))
        val liveShip=human(game).units.getCivUnits().first {it.id==ship.id}
        liveShip.movement.moveToTile(liveShip.currentTile.neighbors.first {it.isWater && it.getUnits().none()})
        game=apply(game,merged)
        assertNull(game.quickTweaks!!.navalSlot);assertEquals(1,game.quickTweaks!!.abilityRules.size)
        assertTrue(game.tileMap.values.none {it.extraNavalUnit!=null});assertTrue(reload(game).version.number<1000020)
    }
    @Test fun deCivNavalSlotCompatibility()=modCompatibility("DeCiv-Redux-7.4")
    @Test fun fantasiaNavalSlotCompatibility()=modCompatibility("Fantasia-3.2")
    private fun modCompatibility(folder:String){
        val root=FileHandle(System.getProperty("quickTweaks.projectRoot"))
        val source=Ruleset().apply {name=folder;load(root.child(folder).child("jsons"))}
        RulesetCache[folder]=source
        try{
            val params=GameParameters().apply {
                baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name
                speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first()
                numberOfCityStates=0;players.clear()
                source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->
                    players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))
                }
            }
            var game=enabled(campaign(params))
            game=apply(game,game.quickTweaks!!.copy().apply {
                navalSlot!!.area="cityWater";garrison=GarrisonRule()
            })
            var c=human(game)
            val land=game.ruleset.units.values.filter {
                it.isMilitary && it.isLandUnit && it.movement>0 &&
                    !it.hasUnique(UniqueType.CannotEmbark) && !it.hasUnique(UniqueType.CannotMove) &&
                    !it.hasUnique(UniqueType.CarryAirUnits)
            }.minBy {it.strength}
            val naval=game.ruleset.units.values.filter {
                it.isMilitary && it.isWaterUnit && it.movement>0 &&
                    !it.hasUnique(UniqueType.CannotMove) && !it.hasUnique(UniqueType.CarryAirUnits)
            }.minBy {it.strength}
            val ranged=game.ruleset.units.values.filter {
                it.isMilitary && it.isWaterUnit && it.rangedStrength>0 &&
                    !it.hasUnique(UniqueType.CannotAttack)
            }.minBy {it.rangedStrength}
            val originals=listOf(land,naval,ranged).associate {it.name to source.units.getValue(it.name).uniques.toList()}
            game.ruleset.technologies.keys.toList().forEach {c.tech.addTechnology(it,false)}
            val landUnit=spawn(c,land.name);val ship=spawn(c,naval.name)
            val water=c.cities.first().getCenterTile().neighbors.first {it.isWater}
            landUnit.currentMovement=100f;ship.currentMovement=100f
            assertTrue(folder+" land can embark",landUnit.movement.canMoveTo(water))
            landUnit.movement.moveToTile(water);ship.movement.moveToTile(water)
            val pairIds=setOf(landUnit.id,ship.id)
            assertFalse(NavalSlots.allows(ai(game).cities.first().getCenterTile(),ai(game)))
            game=reload(game);c=human(game)
            assertEquals(pairIds,NavalSlots.military(game.tileMap[water.position]).map {it.id}.toSet())
            val preset=QuickTweaksCatalog.capture(game,"Mod mixed naval")
            assertEquals(16,preset.formatVersion);assertEquals(2,preset.entries.size)
            assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
            game=apply(game,QuickTweaksCatalog.applyEntries(game,preset.entries,false))
            game=apply(game,game.quickTweaks!!.copy().apply {navalSlot!!.scope="all"})
            c=human(game);val enemy=ai(game)
            game.ruleset.technologies.keys.toList().forEach {enemy.tech.addTechnology(it,false)}
            val target=enemy.cities.first().getCenterTile().neighbors.first {it.isWater && it.getUnits().none()}
            val defender=spawnAt(enemy,land.name,target)
            val screen=spawnAt(enemy,naval.name,target);screen.health=1
            c.diplomacyFunctions.makeCivilizationsMeet(enemy);c.getDiplomacyManager(enemy)!!.declareWar()
            val from=target.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
            from.baseTerrain=game.ruleset.terrains.values.first {it.isCoast}.name
            from.setTerrainTransients()
            val attacker=spawnAt(c,ranged.name,from)
            c.cache.updateViewableTiles()
            val view=com.unciv.view.GameView(game,c).getTile(target).getCombatant()
                as com.unciv.view.MapUnitCombatantView
            assertEquals("Native mod combat preview must target ship",screen.id,view.getUnitView().getUnit().id)
            assertTrue("Native mod ranged attacker can attack",attacker.canAttack())
            val health=defender.health
            Battle.attack(MapUnitCombatant(attacker),Battle.getMapCombatantOfTile(target)!!)
            assertTrue(screen.isDestroyed);assertFalse(defender.isDestroyed);assertEquals(health,defender.health)
            assertSame(defender,target.militaryUnit);assertNull(target.extraNavalUnit)
            game=reload(game)
            val before=json().toJson(game)
            try{apply(game,game.quickTweaks!!.copy().apply {navalSlot=null});fail("Must refuse unsafe reset")}
            catch(ex:UncivShowableException){assertTrue(ex.message!!.contains("Separate Land"))}
            assertEquals(before,json().toJson(game))
            for(tile in game.tileMap.values.toList()){
                val extra=tile.extraNavalUnit ?: continue
                val exit=tile.neighbors.first {it.getUnits().none() && !it.isCityCenter()}
                exit.baseTerrain=game.ruleset.terrains.values.first {it.isCoast}.name
                exit.setTerrainTransients();extra.currentMovement=100f
                assertTrue(extra.movement.canMoveTo(exit));extra.movement.moveToTile(exit)
            }
            val remaining=game.civilizations.flatMap {it.units.getCivUnits().toList()}.map {it.id}.toSet()
            game=apply(game,game.quickTweaks!!.copy().apply {navalSlot=null})
            assertNull(game.quickTweaks!!.navalSlot);assertNotNull(game.quickTweaks!!.garrison)
            assertTrue(game.tileMap.values.none {it.extraNavalUnit!=null})
            assertEquals(remaining,game.civilizations.flatMap {it.units.getCivUnits().toList()}.map {it.id}.toSet())
            reload(game)
            originals.forEach {(name,uniques)->assertEquals("Original mod definition unchanged: "+name,uniques,source.units.getValue(name).uniques)}
            val output=root.child("tools/naval-slot/mod-compat").apply {mkdirs()}
            output.child(folder+".json").writeString(json().prettyPrint(linkedMapOf(
                "status" to "PASS","ruleset" to folder,"land" to land.name,"ship" to naval.name,"rangedAttacker" to ranged.name,
                "checks" to listOf("My / All scope","City and water stacking","native embarkation","IDs and save/load",
                    "mixed garrison/naval preset16","native combat preview ship first","native ranged attack preserves Land",
                    "unsafe reset blocked","separation then reset preserves all surviving IDs","original unit uniques unchanged")
            )),false)
        }finally{RulesetCache.remove(folder)}
    }
}