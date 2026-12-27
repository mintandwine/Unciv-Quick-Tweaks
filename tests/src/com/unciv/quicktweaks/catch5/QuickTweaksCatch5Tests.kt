package com.unciv.quicktweaks.catch5

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch2.*
import com.unciv.quicktweaks.catch3.*
import com.unciv.quicktweaks.conditions.RuleConditions
import com.unciv.quicktweaks.zatch1.RuleDiagnostics
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksCatch5Tests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)
    }
    private fun campaign(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        game.tileMap.values.forEach {tile->tile.neighbors.forEach {tile.setConnectedByRiver(it,false)}}
        game.tileMap.values.forEach {
            it.baseTerrain=game.ruleset.terrains.values.first {t->t.type==com.unciv.models.ruleset.tile.TerrainType.Land}.name;it.setTerrainFeatures(emptyList());it.naturalWonder=null
            it.hasBottomRiver=false;it.hasBottomLeftRiver=false;it.hasBottomRightRiver=false;it.setTerrainTransients()
        }
        for(civ in game.civilizations.filter {it.isMajorCiv()}){
            val settler=civ.units.getCivUnits().first {it.hasUnique(UniqueType.FoundCity)}
            civ.addCity(settler.currentTile.position);settler.destroy()
        }
        return game
    }
    private fun apply(game:GameInfo,tweaks:QuickTweaks)=QuickTweaksRules.candidate(json().toJson(game),tweaks)
    private fun reload(game:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
    private fun target(game:GameInfo)=game.getCurrentPlayerCivilization().cities.first().getCenterTile().neighbors.first {!it.isCityCenter()}
    private fun bundle(target:String="Farm",adjacent:String="Oasis")=AbilityRule().apply {
        kind="Improvement";this.target=target;effects.add("[+2 Science]");conditions=ArrayList(RuleConditions(adjacent=adjacent).tags())
    }
    @Test fun nativeAdjacencyChecksExamplesAndFreshWaterWithoutExpandingItsRange(){
        val game=campaign();val tile=target(game);val civ=game.getCurrentPlayerCivilization()
        val near=tile.neighbors.first {!it.isCityCenter()}
        fun matches(filter:String)=RuleConditions(adjacent=filter).matches(GameContext(civInfo=civ,tile=tile))
        assertFalse(matches("Natural Wonder"));near.naturalWonder="Old Faithful";near.setTerrainTransients()
        assertTrue(matches("Natural Wonder"));near.naturalWonder=null;near.setTerrainTransients()
        assertTrue(matches(Adjacency.CITY))
        assertFalse(matches("Oasis"));near.setTerrainFeatures(arrayListOf("Oasis"));near.setTerrainTransients()
        assertTrue(matches("Oasis"));assertTrue(matches("Fresh water"))
        near.setTerrainFeatures(emptyList());near.setTerrainTransients()
        assertFalse(matches("Fresh water"));assertFalse(matches("Coast"))
        near.baseTerrain="Coast";near.setTerrainTransients();assertTrue(matches("Coast"))
        near.baseTerrain="Grassland";near.setTerrainTransients()
        assertFalse(matches("River"));assertFalse(matches("{River} {All}"))
        near.setConnectedByRiver(near.neighbors.first {it!=tile},true)
        assertTrue(matches("{River} {All}"))
        tile.setConnectedByRiver(near,true)
        assertTrue(matches("River"));assertTrue(matches("Fresh water"))
        assertNull(RuleConditions(adjacent=Adjacency.CITY).problem(game.ruleset))
        assertNotNull(RuleConditions(adjacent="Oasis").problem(game.ruleset,false))
    }
    @Test fun continuousYieldsAreLivePersonalAndComposeWithNumericEditsWithoutMutatingSource(){
        var game=campaign();val tile=target(game);val pos=tile.position
        tile.setImprovement("Farm");val near=tile.neighbors.first {!it.isCityCenter()};val nearPos=near.position
        near.setTerrainFeatures(arrayListOf("Oasis"));near.setTerrainTransients()
        val source=QuickTweaksCatalog.baseline(game).tileImprovements.getValue("Farm").uniques.toList()
        val rule=bundle();val tweaks=QuickTweaks().apply {
            abilityRules[rule.id]=rule;objects["Improvement/Farm"]=ObjectStatOverride().apply {values["Food"]=5.0}
        }
        assertNull(AbilityRules.validationError(rule,game.ruleset))
        game=reload(apply(game,tweaks))
        val human=game.getCurrentPlayerCivilization();val ai=game.civilizations.first {it.isMajorCiv() && !it.isHuman()}
        assertEquals(2f,game.tileMap[pos].stats.getTileStats(human).science,0f)
        assertEquals(0f,game.tileMap[pos].stats.getTileStats(ai).science,0f)
        assertEquals(5f,game.ruleset.tileImprovements.getValue("Farm").food,0f)
        assertEquals(source,QuickTweaksCatalog.baseline(game).tileImprovements.getValue("Farm").uniques)
        game=apply(game,tweaks);assertEquals(2f,game.tileMap[pos].stats.getTileStats(game.getCurrentPlayerCivilization()).science,0f)
        game.tileMap[nearPos].setTerrainFeatures(emptyList());game.tileMap[nearPos].setTerrainTransients()
        assertEquals(0f,game.tileMap[pos].stats.getTileStats(game.getCurrentPlayerCivilization()).science,0f)
        game=apply(game,QuickTweaks());assertEquals(source,game.ruleset.tileImprovements.getValue("Farm").uniques)
    }
    @Test fun greatGroupAndAllGroupUseNativeClassificationAndPerNeighborYieldCounts(){
        var game=campaign();val tile=target(game);val pos=tile.position
        tile.setImprovement("Citadel")
        val neighbors=tile.neighbors.filter {!it.isCityCenter()}.take(2).toList()
        neighbors.forEach {it.naturalWonder="Old Faithful";it.setTerrainTransients()}
        val great=bundle(Adjacency.GREAT,"Natural Wonder").apply {scope="all";effects.clear();effects.add("[+1 Culture] for each adjacent [Natural Wonder]")}
        assertNull(AbilityRules.validationError(great,game.ruleset))
        val all=bundle(Adjacency.ALL,"Natural Wonder").apply {scope="all"}
        game=apply(game,QuickTweaks().apply {abilityRules[great.id]=great;abilityRules[all.id]=all})
        val civ=game.getCurrentPlayerCivilization()
        assertEquals(2f,game.tileMap[pos].stats.getTileStats(civ).culture,0f)
        assertEquals(2f,game.tileMap[pos].stats.getTileStats(civ).science,0f)
        game.tileMap[pos].setImprovement("Farm")
        assertEquals(0f,game.tileMap[pos].stats.getTileStats(civ).culture,0f)
        assertEquals(2f,game.tileMap[pos].stats.getTileStats(civ).science,0f)
        assertFalse(Adjacency.matches(Adjacency.ALL,game.ruleset.tileImprovements.getValue("Road")))
    }
    @Test fun completionRewardUsesActualTileNoReplayAndNativeUnitEquivalent(){
        var game=campaign();val tile=target(game);val pos=tile.position
        val near=tile.neighbors.first {!it.isCityCenter()};near.setTerrainFeatures(arrayListOf("Oasis"));near.setTerrainTransients()
        val r=Adjacency.completion().apply {target="Farm";stat="Gold";amount=17}
        r.adjacent="Oasis"
        val unit=r.copy().apply {id="unit-adjacency";effect="unit";rewardUnit="Swordsman"}
        val tweaks=QuickTweaks().apply {eventRules[r.id]=r;eventRules[unit.id]=unit}
        val gold=game.getCurrentPlayerCivilization().gold
        game=apply(game,tweaks);var civ=game.getCurrentPlayerCivilization()
        assertEquals(gold,civ.gold);assertEquals(0,civ.units.getCivUnits().count {it.name=="Legion"})
        game.tileMap[pos].setImprovement("Farm",civ)
        assertEquals(gold+17,civ.gold);assertEquals(1,civ.units.getCivUnits().count {it.name=="Legion"})
        game=reload(apply(game,tweaks));civ=game.getCurrentPlayerCivilization()
        assertEquals(gold+17,civ.gold);assertEquals(1,civ.units.getCivUnits().count {it.name=="Legion"})
        val nonmatch=game.tileMap.values.first {t->!t.isCityCenter() && t.isLand && t.neighbors.none {"Oasis" in it.terrainFeatures}}
        nonmatch.setImprovement("Farm",civ);assertEquals(gold+17,civ.gold)
        game=apply(game,QuickTweaks());assertEquals(gold+17,game.getCurrentPlayerCivilization().gold)
    }
    @Test fun mixedPresetDeepCopyResetVersionAndDiagnosticsUseSharedCatalog(){
        var game=campaign();val rule=bundle();val r=Adjacency.completion().apply {adjacent=Adjacency.CITY}
        val tweaks=QuickTweaks().apply {abilityRules[rule.id]=rule;eventRules[r.id]=r;TileRules.upsert(this,TileRules.oasis())}
        game=reload(apply(game,tweaks));assertEquals(1000018,game.version.number)
        val preset=QuickTweaksCatalog.capture(game,"Catch5 mixed");assertEquals(13,preset.formatVersion);assertEquals(3,preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val copy=preset.entries.first {it.eventRule!=null}.copy();copy.eventRule!!.adjacent="River"
        assertEquals(Adjacency.CITY,preset.entries.first {it.eventRule!=null}.eventRule!!.adjacent)
        val merged=QuickTweaksCatalog.applyEntries(game,preset.entries,false)
        val entry=preset.entries.first {it.abilityRule!=null}
        assertTrue(RuleDiagnostics.explain(game,entry,game.getCurrentPlayerCivilization().state).any {it.status=="NEEDS TILE"})
        val context=GameContext(civInfo=game.getCurrentPlayerCivilization(),tile=target(game))
        val lines=RuleDiagnostics.explain(game,preset.entries.first {it.eventRule!=null},context)
        assertTrue(lines.any {it.status=="MET"});assertTrue(lines.any {it.status=="WAITING FOR EVENT"})
        QuickTweaksCatalog.remove(merged,entry);assertTrue(merged.abilityRules.isEmpty());assertEquals(1,merged.eventRules.size)
        assertFalse(Adjacency.required(QuickTweaks().apply {TileRules.upsert(this,TileRules.oasis())}))
    }
    @Test fun bothDownloadedModsUseTheirOwnImprovementsAndSharedNativeFilters(){
        val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")){
            val source=Ruleset().apply {name=folder;load(FileHandle(root).child(folder).child("jsons"))};RulesetCache[folder]=source
            try {
                val params=GameParameters().apply {
                    baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first()
                    numberOfCityStates=0;players.clear();source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))}
                }
                var game=campaign(params)
                val improvement=game.ruleset.tileImprovements.values.first {TileRules.isRegular(it)}
                val original=source.tileImprovements.getValue(improvement.name).uniques.toList()
                val tile=target(game);val pos=tile.position;tile.setImprovement(improvement.name)
                val rule=bundle(Adjacency.ALL,Adjacency.CITY)
                assertNull(folder,AbilityRules.validationError(rule,game.ruleset))
                val before=tile.stats.getTileStats(game.getCurrentPlayerCivilization()).science
                game=reload(apply(game,QuickTweaks().apply {abilityRules[rule.id]=rule}))
                assertEquals(folder,before+2f,game.tileMap[pos].stats.getTileStats(game.getCurrentPlayerCivilization()).science,0f)
                assertEquals(original,source.tileImprovements.getValue(improvement.name).uniques)
                assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Mod Catch5")).all {it.problem==null})
            } finally {RulesetCache.remove(folder)}
        }
    }
}