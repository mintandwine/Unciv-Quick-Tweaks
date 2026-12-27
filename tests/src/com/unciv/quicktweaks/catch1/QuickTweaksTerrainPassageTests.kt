package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.mapunit.movement.MovementCost
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.batch1.preservation.FeaturePreservation
import com.unciv.quicktweaks.batch2.AbilityRule
import com.unciv.quicktweaks.batch3.AccessRule
import com.unciv.quicktweaks.batch4.WaterAccessRule
import com.unciv.quicktweaks.catch1.TerrainPassage
import com.unciv.quicktweaks.testmode.TestModeRule
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsFromUniques
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksTerrainPassageTests {
    private lateinit var test: TestGame
    @Before fun setup() { test=TestGame(); UncivGame.Current.files=UncivFiles(Gdx.files); test.makeHexagonalMap(7,"Grassland") }
    private fun enable(rule:TileRule=TerrainPassage.template()) {
        TileRules.upsert(test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks=it },rule)
    }
    private fun wonder(tile:Tile,name:String="Old Faithful") {
        tile.naturalWonder=name; tile.baseTerrain=test.ruleset.terrains.getValue(name).turnsInto ?: "Grassland"
        tile.setTerrainFeatures(emptyList());tile.setTerrainTransients()
    }
    @Test fun defaultsChangeOnlyWonderPassageAndKeepNativeCosts() {
        val civ=test.addCiv(isPlayer=true);val unit=test.addUnit("Warrior",civ,test.getTile(0,0));val tile=test.getTile(1,0);wonder(tile)
        val mountain=test.getTile(0,1);test.setTileTerrain(mountain.position,"Mountain")
        val cost=MovementCost.getMovementCostBetweenAdjacentTiles(unit,unit.getTile(),tile)
        assertFalse(unit.movement.canMoveTo(tile));enable();assertTrue(unit.movement.canMoveTo(tile))
        assertTrue(tile.isImpassible());assertTrue(test.ruleset.terrains.getValue("Old Faithful").impassable)
        assertFalse(unit.movement.canMoveTo(mountain));assertEquals(cost,MovementCost.getMovementCostBetweenAdjacentTiles(unit,unit.getTile(),tile))
        assertFalse(tile.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue("Citadel"),GameContext(civInfo=civ,tile=tile)))
        test.gameInfo.quickTweaks=null;assertFalse(unit.movement.canMoveTo(tile))
    }
    @Test fun bothNativePathfindersActuallyMoveOntoWonderAndCanLeaveAfterReset() {
        val old=UncivGame.Current.settings.useAStarPathfinding
        try { for(astar in listOf(false,true)) {
            setup();UncivGame.Current.settings.useAStarPathfinding=astar
            val civ=test.addCiv(isPlayer=true); val unit=test.addUnit("Great General",civ,test.getTile(0,0));val tile=test.getTile(1,0);wonder(tile);enable()
            test.tileMap.values.forEach { it.setExplored(civ,true) }
            assertTrue(unit.movement.canReach(tile));unit.movement.headTowards(tile);assertEquals(tile,unit.getTile())
            test.gameInfo.quickTweaks!!.tileRules.clear();assertFalse(unit.movement.canPassThrough(tile))
            unit.currentMovement=unit.getMaxMovement().toFloat();unit.movement.headTowards(test.getTile(0,0));assertEquals(test.getTile(0,0),unit.getTile())
        }} finally { UncivGame.Current.settings.useAStarPathfinding=old }
    }
    @Test fun myNationAllNationsAndExactUnitTargetsRemainIndependent() {
        val human=test.addCiv(isPlayer=true);val ai=test.addCiv()
        val general=test.addUnit("Great General",human,test.getTile(0,0));val warrior=test.addUnit("Warrior",human,test.getTile(0,1));val enemy=test.addUnit("Warrior",ai,test.getTile(5,0));val tile=test.getTile(1,0);wonder(tile)
        val rule=TerrainPassage.template().apply { unitTarget="unit:Great General" };enable(rule)
        assertTrue(general.movement.canPassThrough(tile));assertFalse(warrior.movement.canPassThrough(tile));assertFalse(enemy.movement.canPassThrough(tile))
        rule.unitTarget="type:"+warrior.baseUnit.unitType;enable(rule)
        assertTrue(warrior.movement.canPassThrough(tile));assertFalse(general.movement.canPassThrough(tile));assertFalse(enemy.movement.canPassThrough(tile))
        rule.builders="all";enable(rule);assertTrue(enemy.movement.canPassThrough(tile))
    }
    @Test fun namedTerrainAndContentAddedWonderUseTheSameNativeFilters() {
        val civ=test.addCiv(isPlayer=true);val unit=test.addUnit("Warrior",civ,test.getTile(0,0));val a=test.getTile(1,0);val b=test.getTile(0,1)
        wonder(a);wonder(b,"Fountain of Youth")
        val rule=TerrainPassage.template().apply { terrain="Old Faithful" };enable(rule)
        assertTrue(unit.movement.canMoveTo(a));assertFalse(unit.movement.canMoveTo(b))
        rule.terrain="Mountain";enable(rule);val mountain=test.getTile(1,1);test.setTileTerrain(mountain.position,"Mountain")
        assertTrue(unit.movement.canMoveTo(mountain));assertFalse(unit.movement.canMoveTo(b))
        val modded=com.unciv.models.ruleset.tile.Terrain().apply { name="Added Wonder";type=TerrainType.NaturalWonder;impassable=true;turnsInto="Grassland" }.also { test.ruleset.terrains[it.name]=it }
        b.naturalWonder=modded.name;b.baseTerrain="Grassland";b.setTerrainTransients()
        rule.terrain=TileRules.NATURAL_WONDERS;enable(rule);assertTrue(unit.movement.canMoveTo(b))
    }
    @Test fun bordersOccupancyEscortsAndLandWaterRestrictionsAreStillNative() {
        val civ=test.addCiv(isPlayer=true);val own=test.addCity(civ,test.getTile(0,0));val ai=test.addCiv();val city=test.addCity(ai,test.getTile(5,0))
        val unit=test.addUnit("Warrior",civ,test.getTile(0,1));val tile=test.getTile(3,0);wonder(tile);city.expansion.takeOwnership(tile);civ.diplomacyFunctions.makeCivilizationsMeet(ai);enable()
        assertFalse(unit.movement.canPassThrough(tile));own.expansion.takeOwnership(tile);assertTrue(unit.movement.canMoveTo(tile))
        val occupied=test.addUnit("Warrior",civ,tile);assertTrue(unit.movement.canPassThrough(tile));assertFalse(unit.movement.canMoveTo(tile));occupied.destroy()
        val boatTile=test.setTileTerrain(test.getTile(-1,0).position,"Coast");val boat=test.addUnit("Trireme",civ,boatTile)
        val rule=test.gameInfo.quickTweaks!!.tileRules.values.single();rule.unitTarget="@all"
        assertFalse(boat.movement.canPassThrough(tile))
        val ice=test.setTileTerrain(test.getTile(1,1).position,"Coast");test.setTileFeatures(ice.position,"Ice")
        assertFalse(boat.movement.canPassThrough(ice));rule.terrain="Ice";assertTrue(boat.movement.canPassThrough(ice));assertFalse(unit.movement.canPassThrough(ice))
    }
    private fun campaign(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo { RulesetCache.loadRulesets(noMods=true);return GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply { mapSize=MapSize.Tiny;seed=42L })) }
    @Test fun realWonderGeneralConstructionAndCampaignReloadRetainWonderAndCitadel() {
        var game=campaign();val civ=game.getCurrentPlayerCivilization();val settler=civ.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
        val city=civ.addCity(settler.getTile().position);settler.destroy();val tile=city.getCenterTile().neighbors.first { it.getUnits().none() && !it.isCityCenter() }
        tile.baseTerrain="Mountain";tile.naturalWonder="Old Faithful";tile.tileResource=null;tile.setTerrainFeatures(emptyList());tile.setTerrainTransients();city.expansion.takeOwnership(tile)
        game.quickTweaks=QuickTweaks().apply { TileRules.upsert(this,TerrainPassage.template());TileRules.upsert(this,TileRule().apply { id="wonder-placement";terrain=TileRules.NATURAL_WONDERS }) }
        val general=civ.units.placeUnitNearTile(tile.position,"Great General")!!;assertEquals(tile,general.getTile())
        UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,tile).single { it.title.contains("Citadel") }.action!!.invoke()
        assertEquals("Old Faithful",tile.naturalWonder);assertEquals("Mountain",tile.baseTerrain);assertEquals("Citadel",tile.improvement);assertFalse(civ.units.getCivUnits().any { it.id==general.id })
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));assertEquals("Old Faithful",game.tileMap[tile.position].naturalWonder);assertEquals("Citadel",game.tileMap[tile.position].improvement)
        assertEquals(1000013,game.version.number)
    }
    @Test fun mixedOldAndNewFeaturesCapturePreviewApplyResetAndOccupiedWonderReload() {
        var game=campaign();val civ=game.getCurrentPlayerCivilization();val tile=game.tileMap.values.first { it.getUnits().none() && it.getOwner()==null }
        tile.baseTerrain="Mountain";tile.naturalWonder="Old Faithful";tile.tileResource=null;tile.setTerrainFeatures(emptyList());tile.setTerrainTransients()
        val ability=AbilityRule().apply { effects.add("[1] Movement") };val access=AccessRule().apply { targets.add("Hoplite") };val passage=TerrainPassage.template()
        val tweaks=QuickTweaks().apply {
            units["Warrior"]=UnitStatOverride().apply { strength=9;sourceFingerprint=QuickTweaksRules.fingerprint(game.ruleset.units.getValue("Warrior")) }
            objects["Building/Granary"]=ObjectStatOverride().apply { values["Gold"]=2.0 }
            TileRules.upsert(this,TileRules.oasis());TileRules.upsert(this,FeaturePreservation.template(game.ruleset));TileRules.upsert(this,passage)
            abilityRules[ability.id]=ability;accessRules[access.id]=access;waterAccess=WaterAccessRule();testMode=TestModeRule()
        }
        game=QuickTweaksRules.candidate(json().toJson(game),tweaks)
        val general=game.getCurrentPlayerCivilization().units.placeUnitNearTile(tile.position,"Great General")!!;assertEquals(tile.position,general.getTile().position)
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));assertEquals(tile.position,game.getCurrentPlayerCivilization().units.getCivUnits().single { it.name=="Great General" }.getTile().position)
        val preset=QuickTweaksCatalog.capture(game,"All batches and Catch1");assertEquals(8,preset.formatVersion);assertEquals(9,preset.entries.size)
        val entry=preset.entries.single { it.tileRule?.type==TerrainPassage.TYPE };entry.copy().tileRule!!.unitTarget="@water";assertEquals("@land",entry.tileRule!!.unitTarget)
        assertEquals("My nation",QuickTweaksCatalog.scopeLabel(entry,game));assertTrue(QuickTweaksCatalog.preview(game,preset).all { it.problem==null })
        val applied=QuickTweaksCatalog.applyEntries(game,preset.entries,true);assertEquals(9,QuickTweaksCatalog.entries(QuickTweaksRules.candidate(json().toJson(game),applied)).size)
        QuickTweaksCatalog.remove(applied,entry);assertEquals(2,applied.tileRules.size);assertNotNull(applied.testMode)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());UncivFiles.gameInfoToString(game);assertFalse(QuickTweaksRules.isTweakedSave(game));assertEquals("Old Faithful",game.tileMap[tile.position].naturalWonder)
        val after=game.getCurrentPlayerCivilization().units.getCivUnits().single { it.name=="Great General" };assertTrue(after.movement.canMoveTo(after.getTile().neighbors.first { !it.isImpassible() && it.getUnits().none() }))
    }
    @Test fun validationRejectsMissingContentAndInvalidScopeWithoutLosingOldPresetSupport() {
        val rule=TerrainPassage.template();assertNull(TileRules.validationError(rule,test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { unitTarget="unit:Missing" },test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { terrain="Missing" },test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { builders="nobody" },test.ruleset))
        val game=campaign();game.quickTweaks=QuickTweaks().apply { TileRules.upsert(this,FeaturePreservation.template(game.ruleset)) }
        assertEquals(7,QuickTweaksCatalog.capture(game,"Older feature").formatVersion);assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Old")).all { it.problem==null })
    }
    @Test fun downloadedRulesetsSupportTheirOwnWonderAndUnitNamesAcrossReload() {
        RulesetCache.loadRulesets(noMods=true);val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")) {
            val source=Ruleset().apply { name=folder;load(FileHandle(root).child(folder).child("jsons")) };RulesetCache[folder]=source
            try {
                val params=GameParameters().apply { baseRuleset=folder;startingEra=source.eras.values.minBy { it.eraNumber }.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0;players.clear();source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { i,n -> players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI)) } }
                var game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply { mapSize=MapSize.Tiny;seed=42L }))
                val civ=game.getCurrentPlayerCivilization();val unit=civ.units.getCivUnits().first { it.baseUnit.isLandUnit }
                val wonder=game.ruleset.terrains.values.first { it.type==TerrainType.NaturalWonder && it.impassable && game.ruleset.terrains[it.turnsInto]?.type!=TerrainType.Water }
                val tile=unit.getTile().neighbors.first { it.getUnits().none() && it.getOwner()==null };tile.naturalWonder=wonder.name;tile.baseTerrain=wonder.turnsInto ?: game.ruleset.terrains.values.first { it.type==TerrainType.Land && !it.impassable }.name;tile.setTerrainFeatures(emptyList());tile.tileResource=null;tile.setTerrainTransients()
                assertFalse(unit.movement.canPassThrough(tile));game.quickTweaks=QuickTweaks().apply { TileRules.upsert(this,TerrainPassage.template().apply { unitTarget="unit:"+unit.name }) }
                assertTrue(folder,unit.movement.canMoveTo(tile));unit.movement.moveToTile(tile)
                game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));assertTrue(game.getCurrentPlayerCivilization().units.getCivUnits().any { it.name==unit.name && it.getTile().position==tile.position })
                val preset=QuickTweaksCatalog.capture(game,"Passage");assertTrue(QuickTweaksCatalog.preview(game,preset).all { it.problem==null })
            } finally { RulesetCache.remove(folder) }
        }
    }
}