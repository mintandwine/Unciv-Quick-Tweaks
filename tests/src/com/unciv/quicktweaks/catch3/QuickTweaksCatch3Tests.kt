package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.models.Religion
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.catch2.*
import com.unciv.quicktweaks.catch3.*
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksCatch3Tests {
    @Before fun setup(){UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings();UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)}
    private fun campaign(params:GameParameters=GameParameters().apply {numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))}):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        for(civ in game.civilizations.filter {it.isMajorCiv()}){
            val settler=civ.units.getCivUnits().firstOrNull {it.hasUnique(UniqueType.FoundCity)} ?: continue
            civ.addCity(settler.getTile().position);settler.destroy()
        }
        return game
    }
    private fun ai(game:GameInfo)=game.civilizations.first {it.isMajorCiv() && !it.isHuman()}
    private fun apply(game:GameInfo,vararg rules:EventRule):GameInfo {
        val tweaks=game.quickTweaks?.copy() ?: QuickTweaks();for(rule in rules)tweaks.eventRules[rule.id]=rule
        return QuickTweaksRules.candidate(json().toJson(game),tweaks)
    }
    private fun reload(game:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
    private fun grant(event:String,target:String,stat:String="Gold",amount:Int=37)=EventRule().apply {this.event=event;this.target=target;effect="grant";this.stat=stat;this.amount=amount}
    private fun research(civ:Civilization,name:String){if(civ.tech.isResearched(name))return;for(pre in civ.gameInfo.ruleset.technologies.getValue(name).prerequisites)research(civ,pre);civ.tech.addTechnology(name,false)}
    private fun adopt(game:GameInfo,civ:Civilization,name:String){civ.policies.freePolicies=100;civ.policies.adopt(game.ruleset.policies.getValue(name))}
    private fun neutral(game:GameInfo,civ:Civilization)=civ.cities.first().getCenterTile().getTilesAtDistance(2).first {t->t.getOwner()==null && t.neighbors.count {it.getOwner()==null}>=2}.also {
        it.baseTerrain="Grassland";it.naturalWonder=null;it.setTerrainFeatures(emptyList());it.setTerrainTransients()
    }
    @Test fun improvementNativeWorkerEventGrantsOnceDoesNotReplayAndOtherTypesStayNative(){
        var game=campaign();val rule=grant("improvement","Farm");game=apply(game,rule)
        val human=game.getCurrentPlayerCivilization();val tile=neutral(game,human);val gold=human.gold
        val worker=human.units.addUnit("Worker",human.cities.first())
        tile.improvementFunctions.setImprovement("Farm",human,worker)
        assertEquals(gold+37,human.gold)
        tile.improvementFunctions.setImprovement("Mine",human,worker);assertEquals(gold+37,human.gold)
        tile.improvementFunctions.setImprovement("Farm",null,worker);assertEquals(gold+37,human.gold) // simulation has no event
        game=reload(apply(game,rule));assertEquals(gold+37,game.getCurrentPlayerCivilization().gold)
        val live=game.tileMap[tile.position];live.removeImprovement();live.setImprovement("Farm",game.getCurrentPlayerCivilization())
        assertEquals(gold+74,game.getCurrentPlayerCivilization().gold) // real rebuilding is another event
    }
    @Test fun personalAndAllScopeFollowActorAndDoNotMultiplyWithCities(){
        var game=campaign();val rule=grant("building","Monument")
        game=apply(game,rule)
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game))){val gold=civ.gold;civ.cities.first().cityConstructions.completeConstruction(game.ruleset.buildings.getValue("Monument"));assertEquals(gold+if(civ.isHuman())37 else 0,civ.gold)}
        rule.scope="all";rule.target="Shrine";game=apply(game,rule)
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game))){val gold=civ.gold;civ.cities.first().cityConstructions.completeConstruction(game.ruleset.buildings.getValue("Shrine"));assertEquals(gold+37,civ.gold)}
        assertEquals(1,game.getCurrentPlayerCivilization().getTriggeredUniques(UniqueType.TriggerUponConstructingBuilding).count())
    }
    @Test fun cultureBombCentersOnImprovementKeepsFeaturesAndExcludesForeignCityCentersByDefault(){
        var game=campaign();val tile=neutral(game,game.getCurrentPlayerCivilization());tile.setTerrainFeatures(arrayListOf("Forest"));tile.setTerrainTransients()
        val victim=tile.neighbors.first {it.getOwner()==null && it.isLand && !it.isCityCenter()};ai(game).cities.first().expansion.takeOwnership(victim)
        val originalFeatures=game.tileMap.values.associate {it.position to it.terrainFeatures.toList()}
        val rule=EventRule().apply {target="Fort"}
        game=reload(apply(game,rule));val human=game.getCurrentPlayerCivilization();val center=game.tileMap[tile.position]
        val unowned=center.getTilesInDistance(1).filter {it.getOwner()==null && it.isLand}.map {it.position}.toList();val far=center.getTilesAtDistance(2).first {it.getOwner()==null}.position
        center.setImprovement("Fort",human)
        assertTrue(unowned.all {game.tileMap[it].getOwner()==human});assertEquals(ai(game),game.tileMap[victim.position].getOwner());assertNull(game.tileMap[far].getOwner())
        for(t in game.tileMap.values)assertEquals(originalFeatures[t.position],t.terrainFeatures)
        assertEquals(ai(game),ai(game).cities.first().getCenterTile().getOwner())
    }
    @Test fun foreignClaimsRetainNativeDiplomacyAndResetDoesNotReturnEarnedTerritory(){
        var game=campaign();val tile=neutral(game,game.getCurrentPlayerCivilization());val victim=tile.neighbors.first {it.getOwner()==null && it.isLand};ai(game).cities.first().expansion.takeOwnership(victim)
        val rule=EventRule().apply {target="Fort";ownership="foreign"};game=apply(game,rule)
        val human=game.getCurrentPlayerCivilization();game.tileMap[tile.position].setImprovement("Fort",human)
        assertEquals(human,game.tileMap[victim.position].getOwner())
        val relation=ai(game).getDiplomacyManager(human)!!;assertEquals(-10f,relation.diplomaticModifiers["StealingTerritory"]!!,0f)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());assertEquals(game.getCurrentPlayerCivilization(),game.tileMap[victim.position].getOwner())
        assertTrue(game.getCurrentPlayerCivilization().getTriggeredUniques(UniqueType.TriggerUponBuildingImprovement).none())
    }
    @Test fun buildingBombUsesCityCenterAndNativeTriggerIsNotDuplicatedByLocalPath(){
        var game=campaign();val rule=EventRule().apply {event="building";target="Monument";radius=2}
        game=apply(game,rule);val human=game.getCurrentPlayerCivilization();val city=human.cities.first()
        val near=city.getCenterTile().getTilesAtDistance(2).filter {it.getOwner()==null && it.isLand}.map {it.position}.toList();assertTrue(near.isNotEmpty())
        val far=city.getCenterTile().getTilesAtDistance(3).first {it.getOwner()==null}.position
        city.cityConstructions.completeConstruction(game.ruleset.buildings.getValue("Monument"))
        assertTrue(near.all {game.tileMap[it].getOwner()==human});assertNull(game.tileMap[far].getOwner())
    }
    @Test fun adoptionResearchGoldenAgeEventsUseNativeTimingAndConditions(){
        var game=campaign();val policy=grant("adopt","Tradition","Culture",31)
        val tech=grant("research","Mining","Faith",23)
        val golden=grant("golden","","Gold",47).apply {state="During a Golden Age";technology="Mining";this.policy="Tradition"}
        game=apply(game,policy,tech,golden);var human=game.getCurrentPlayerCivilization()
        val gold=human.gold;human.goldenAges.enterGoldenAge();assertEquals(gold,human.gold)
        val culture=human.policies.storedCulture;adopt(game,human,"Tradition");assertEquals(culture+31,human.policies.storedCulture)
        val faith=human.religionManager.storedFaith;research(human,"Mining");assertEquals(faith+23,human.religionManager.storedFaith)
        human.goldenAges.enterGoldenAge();assertEquals(gold+47,human.gold)
        game=reload(apply(game,policy,tech,golden));human=game.getCurrentPlayerCivilization();assertEquals(gold+47,human.gold);assertEquals(culture+31,human.policies.storedCulture);assertEquals(faith+23,human.religionManager.storedFaith)
    }
    @Test fun beliefAdoptionUsesNativeChosenBeliefEventAndDoesNotReplayOnLoad(){
        var game=apply(campaign(),grant("adopt","God of the Sea","Gold",41))
        val human=game.getCurrentPlayerCivilization();val gold=human.gold
        human.religionManager.chooseBeliefs(listOf(game.ruleset.beliefs.getValue("God of the Sea")),true)
        assertEquals(gold+41,human.gold)
        game=reload(game);assertEquals(gold+41,game.getCurrentPlayerCivilization().gold)
    }
    @Test fun scienceUsesSelectedResearchAndRulesCanBeCombinedWithoutReapplicationStacking(){
        var game=campaign();val first=grant("improvement","Farm","Science",13);val second=grant("improvement","Farm","Gold",29)
        game=apply(game,first,second);val human=game.getCurrentPlayerCivilization();human.tech.techsToResearch.add("Mining");val gold=human.gold
        val tile=neutral(game,human);tile.setImprovement("Farm",human)
        assertEquals(13,human.tech.researchOfTech("Mining"));assertEquals(gold+29,human.gold)
        val preset=QuickTweaksCatalog.capture(game,"Combined")
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,false));assertEquals(2,game.quickTweaks!!.eventRules.size)
        assertEquals(gold+29,game.getCurrentPlayerCivilization().gold)
    }
    @Test fun mixedPresetHasManagementResetDeepCopyAndMissingSourceChecks(){
        var game=campaign();val rule=grant("building","Monument");game.quickTweaks=QuickTweaks().apply {TileRules.upsert(this,TileRules.oasis());val original=OriginalAbilities.template("Aristocracy",QuickTweaksCatalog.baseline(game));original.set(0,"");originalAbilities[OriginalAbilities.key(original)]=original}
        game=reload(apply(game,rule));assertEquals(1000016,game.version.number)
        val preset=QuickTweaksCatalog.capture(game,"Mixed");assertEquals(11,preset.formatVersion);assertEquals(3,preset.entries.size);assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val entry=preset.entries.first {it.eventRule!=null};entry.copy().eventRule!!.target="Missing";assertEquals("Monument",entry.eventRule!!.target)
        val bad=entry.copy();bad.eventRule!!.target="Missing";assertNotNull(QuickTweaksCatalog.validationError(game,QuickTweaksCatalog.baseline(game),bad))
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,false));assertEquals(1,game.quickTweaks!!.eventRules.size)
        val reset=game.quickTweaks!!.copy();QuickTweaksCatalog.remove(reset,entry);assertTrue(reset.eventRules.isEmpty());assertEquals(1,reset.tileRules.size);assertEquals(1,reset.originalAbilities.size)
        val old=QuickTweaksPreset().apply {formatVersion=10};assertTrue(QuickTweaksCatalog.preview(game,old).isEmpty())
        assertNotNull(EventRules.problem(rule.copy().apply {event="golden";target="";effect="claim"},game.ruleset))
        assertNotNull(EventRules.problem(rule.copy().apply {amount=100001},game.ruleset))
    }
    @Test fun myNationEnhancerBeliefReallyReachesUnitsAndRetainsNativeFounderEligibility(){
        for(founderIsHuman in listOf(false,true)){
            var game=campaign();val founder=if(founderIsHuman)game.getCurrentPlayerCivilization() else ai(game)
            val religion=Religion("Unit belief",game,founder);game.religions[religion.name]=religion;founder.religionManager.religion=religion;religion.addBelief("Church Property");religion.addBelief("Just War")
            val edit=OriginalAbilities.template("Just War",QuickTweaksCatalog.baseline(game),"Belief").apply {scope="my";set(0,"[+40]% Strength <for [All] units> <when fighting in [Enemy Land] tiles>")}
            game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks().apply {originalAbilities[OriginalAbilities.key(edit)]=edit})
            fun effects(civ:Civilization)=civ.units.getCivUnits().first {it.baseUnit.isMilitary}.getMatchingUniques(UniqueType.Strength,GameContext.IgnoreConditionals,true).filter {it.sourceObjectName=="Just War"}.map {it.params[0]}.toList()
            assertEquals(if(founderIsHuman)listOf("+40") else emptyList<String>(),effects(game.getCurrentPlayerCivilization()))
            assertEquals(if(founderIsHuman)emptyList<String>() else listOf("+20"),effects(ai(game)))
        }
    }
    @Test fun bothDownloadedRulesetsUseOwnSourcesAndNativeEventsWithoutMutatingContent(){
        val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")){
            val source=Ruleset().apply {name=folder;load(FileHandle(root).child(folder).child("jsons"))};RulesetCache[folder]=source
            try{
                val params=GameParameters().apply {baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0;players.clear();source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))}}
                var game=campaign(params);val name=source.tileImprovements.values.first {TileRules.isRegular(it) && it.uniqueObjects.none {u->u.type==UniqueType.OneTimeGainStat || u.type==UniqueType.OneTimeTakeOverTilesInRadius}}.name
                val original=source.tileImprovements.getValue(name).uniques.toList();val globalSource=Ruleset::class.java.getDeclaredField("globalUniques").apply {isAccessible=true}.get(source) as GlobalUniques;val globals=globalSource.uniques.toList()
                val rule=grant("improvement",name);game=reload(apply(game,rule));val human=game.getCurrentPlayerCivilization();val gold=human.gold
                val tile=human.cities.first().getCenterTile().neighbors.first {!it.isCityCenter()};tile.setImprovement(name,human)
                assertEquals(folder,gold+37,human.gold);assertEquals(original,source.tileImprovements.getValue(name).uniques);assertEquals(globals,globalSource.uniques)
                assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Native mod event")).all {it.problem==null})
            }finally{RulesetCache.remove(folder)}
        }
    }
}