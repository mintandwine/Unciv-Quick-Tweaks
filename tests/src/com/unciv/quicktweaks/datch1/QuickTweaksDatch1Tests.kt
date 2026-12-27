package com.unciv.quicktweaks.datch1

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.battle.CityCombatant
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.transients.CivInfoStatsForNextTurn
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.catch2.OriginalAbilities
import com.unciv.quicktweaks.catch5.Adjacency
import com.unciv.quicktweaks.zatch1.RuleDiagnostics
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksDatch1Tests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)
    }
    private fun campaign(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        for(civ in game.civilizations.filter {it.isMajorCiv()}){
            val settler=civ.units.getCivUnits().first {it.hasUnique(UniqueType.FoundCity)}
            val city=civ.addCity(settler.currentTile.position);settler.destroy()
            val shore=city.getCenterTile().neighbors.first {!it.isCityCenter() && it.getUnits().none()}
            shore.baseTerrain=game.ruleset.terrains.values.first {it.isCoast}.name
            shore.setTerrainFeatures(emptyList());shore.naturalWonder=null;shore.setTerrainTransients()
        }
        return reload(game)
    }
    private fun reload(g:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(g))
    private fun apply(g:GameInfo,t:QuickTweaks)=QuickTweaksRules.candidate(json().toJson(g),t)
    private fun ai(g:GameInfo)=g.civilizations.first {it.isMajorCiv() && !it.isHuman()}
    private fun rule(units:String="landWater",scope:String="my")=GarrisonRule().apply {this.units=units;this.scope=scope}
    private fun station(civ:Civilization,name:String):MapUnit {
        val center=civ.cities.first().getCenterTile()
        center.getUnits().toList().forEach {it.destroy()}
        val unit=civ.units.placeUnitNearTile(center.position,civ.gameInfo.ruleset.units.getValue(name))!!
        assertEquals(center,unit.currentTile)
        return unit
    }
    private fun upkeep(civ:Civilization):Int {
        val method=CivInfoStatsForNextTurn::class.java.getDeclaredMethod("getUnitMaintenance").apply {isAccessible=true}
        return method.invoke(civ.stats) as Int
    }
    @Test fun nativeDefaultIsUnchangedAndMyNavalEligibilityDoesNotLeakToAI(){
        var game=campaign();val ship=station(game.getCurrentPlayerCivilization(),"Trireme");station(ai(game),"Trireme")
        val nativeStrength=CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength()
        assertFalse(ship.canGarrison());assertFalse(game.getCurrentPlayerCivilization().cities.first().isGarrisoned())
        game=apply(game,QuickTweaks().apply {garrison=rule()})
        assertTrue(game.getCurrentPlayerCivilization().cities.first().isGarrisoned());assertFalse(ai(game).cities.first().isGarrisoned())
        assertEquals(nativeStrength,CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength())
        assertEquals(1000019,reload(game).version.number)
        game=apply(game,QuickTweaks())
        assertFalse(game.getCurrentPlayerCivilization().cities.first().isGarrisoned())
        assertEquals(nativeStrength,CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength())
    }
    @Test fun domainChoicesGateCityStrengthAndKeepNativeHealthFormula(){
        var game=campaign();val human=game.getCurrentPlayerCivilization();val city=human.cities.first()
        city.getCenterTile().militaryUnit?.destroy()
        val empty=CityCombatant(city).getCityStrength()
        val ship=station(human,"Battleship");val full=CityCombatant(city).getCityStrength()
        ship.health=50;val half=CityCombatant(city).getCityStrength()
        assertTrue(full>half);assertTrue(half>empty)
        game=apply(game,QuickTweaks().apply {garrison=rule("land")})
        assertEquals(empty,CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength())
        game=apply(game,QuickTweaks().apply {garrison=rule("water")})
        assertEquals(half,CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength())
        val warrior=station(game.getCurrentPlayerCivilization(),"Warrior")
        assertFalse(warrior.canGarrison())
        assertEquals(empty,CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength())
        game=apply(game,QuickTweaks().apply {garrison=rule()})
        assertTrue(game.getCurrentPlayerCivilization().cities.first().isGarrisoned())
        assertTrue(CityCombatant(game.getCurrentPlayerCivilization().cities.first()).getCityStrength()>empty)
        assertFalse(station(game.getCurrentPlayerCivilization(),"Worker").canGarrison())
        assertFalse(station(game.getCurrentPlayerCivilization(),"Fighter").canGarrison())
    }
    @Test fun editedMilitaryCasteAndOligarchyConditionsUseEligibleShipAndDisappearWhenItLeaves(){
        var game=campaign();val human=game.getCurrentPlayerCivilization()
        human.policies.freePolicies=100
        for(name in listOf("Tradition","Oligarchy","Honor","Military Caste"))human.policies.adopt(game.ruleset.policies.getValue(name))
        station(human,"Trireme")
        val edit=OriginalAbilities.template("Military Caste",QuickTweaksCatalog.baseline(game)).apply {
            scope="my";set(0,"[+3 Happiness, +4 Culture] [in all cities with a garrison]")
        }
        game=apply(game,QuickTweaks().apply {garrison=rule();originalAbilities[OriginalAbilities.key(edit)]=edit})
        val civ=game.getCurrentPlayerCivilization();val city=civ.cities.first()
        assertTrue(Unique("[+50]% Strength for cities <with a garrison> <when attacking>").modifiers.first().let {Conditionals.conditionalApplies(null,it,GameContext(civInfo=civ,city=city))})
        city.cityStats.update();val culture=city.cityStats.currentCityStats.culture;val happy=city.cityStats.happinessList.values.sum()
        val ship=city.getGarrison()!!
        val outside=city.getCenterTile().neighbors.first {it.isWater && ship.movement.canMoveTo(it)}
        ship.movement.moveToTile(outside)
        assertFalse(city.isGarrisoned());city.cityStats.update()
        assertEquals(4f,culture-city.cityStats.currentCityStats.culture,0.001f)
        assertEquals(3f,happy-city.cityStats.happinessList.values.sum(),0.001f)
        assertFalse(Unique("[+50]% Strength for cities <with a garrison>").conditionalsApply(GameContext(civInfo=civ,city=city)))
    }
    @Test fun navalMaintenanceExemptionUsesExistingPolicyOnlyAndMovementRefresh(){
        var game=campaign();val human=game.getCurrentPlayerCivilization()
        game.turns=250 // Avoid half-Gold rounding hiding a one-unit exemption at turn 0.
        repeat(15){human.units.addUnit("Warrior",human.cities.first())}
        station(human,"Trireme")
        val noPolicy=upkeep(human)
        human.policies.freePolicies=100;human.policies.adopt(game.ruleset.policies.getValue("Oligarchy"))
        val before=upkeep(human)
        assertEquals(noPolicy,before)
        game=apply(game,QuickTweaks().apply {garrison=rule()})
        val civ=game.getCurrentPlayerCivilization();val lower=upkeep(civ);assertTrue(lower<before)
        val ship=civ.cities.first().getGarrison()!!
        ship.movement.moveToTile(ship.currentTile.neighbors.first {it.isWater && ship.movement.canMoveTo(it)})
        assertEquals(before,upkeep(civ))
    }
    @Test fun allScopeMixedPresetDeepCopiesResetDiagnosticsAndInvalidDataUseExistingBridges(){
        var game=campaign();station(game.getCurrentPlayerCivilization(),"Trireme");station(ai(game),"Trireme")
        val old=Adjacency.continuous(game.ruleset)
        game=reload(apply(game,QuickTweaks().apply {garrison=rule(scope="all");abilityRules[old.id]=old}))
        assertTrue(ai(game).cities.first().isGarrisoned())
        val preset=QuickTweaksCatalog.capture(game,"Datch1 mixed");assertEquals(14,preset.formatVersion)
        assertEquals(2,preset.entries.size);assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val entry=preset.entries.first {it.garrison!=null};val copy=entry.copy();copy.garrison!!.units="water"
        assertEquals("landWater",entry.garrison!!.units)
        val lines=RuleDiagnostics.explain(game,entry,GameContext(civInfo=ai(game),city=ai(game).cities.first()))
        assertTrue(lines.any {it.status=="GARRISON"})
        val merged=QuickTweaksCatalog.applyEntries(game,preset.entries,false)
        QuickTweaksCatalog.remove(merged,entry);assertNull(merged.garrison);assertEquals(1,merged.abilityRules.size)
        game=apply(game,merged);assertFalse(ai(game).cities.first().isGarrisoned())
        assertEquals(1,game.quickTweaks!!.abilityRules.size)
        val bad=entry.copy().apply {garrison!!.units="Air"}
        assertNotNull(QuickTweaksCatalog.validationError(game,game.ruleset,bad))
        bad.kind="AbilityRule";assertNotNull(QuickTweaksCatalog.validationError(game,game.ruleset,bad))
        assertNotNull(GarrisonEligibility.problem(rule(scope="unknown")))
    }
    @Test fun bothDownloadedRulesetsUseNativeDomainsWithoutChangingTheirDefinitions(){
        val root=FileHandle(System.getProperty("quickTweaks.projectRoot")).file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")){
            val source=Ruleset().apply {name=folder;load(FileHandle(root).child(folder).child("jsons"))};RulesetCache[folder]=source
            try {
                val params=GameParameters().apply {
                    baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first()
                    numberOfCityStates=0;players.clear();source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))}
                }
                var game=campaign(params)
                val naval=game.ruleset.units.values.first {it.isMilitary && it.isWaterUnit}
                val original=source.units.getValue(naval.name).uniques.toList()
                station(game.getCurrentPlayerCivilization(),naval.name)
                game=reload(apply(game,QuickTweaks().apply {garrison=rule()}))
                assertTrue(folder,game.getCurrentPlayerCivilization().cities.first().isGarrisoned())
                assertNotNull(GarrisonEligibility.defenseUnit(game.getCurrentPlayerCivilization().cities.first()))
                assertEquals(original,source.units.getValue(naval.name).uniques)
                assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Mod garrison")).all {it.problem==null})
            }finally{RulesetCache.remove(folder)}
        }
    }
}