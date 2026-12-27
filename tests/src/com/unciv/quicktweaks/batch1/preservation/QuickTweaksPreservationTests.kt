package com.unciv.quicktweaks.batch1.preservation

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.tile.TileNormalizer
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.batch2.AbilityRule
import com.unciv.quicktweaks.batch3.AccessRule
import com.unciv.quicktweaks.batch4.WaterAccessRule
import com.unciv.quicktweaks.testmode.TestModeRule
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsFromUniques
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksPreservationTests {
    private lateinit var test: TestGame
    @Before fun setup() { test=TestGame(); UncivGame.Current.files=UncivFiles(Gdx.files); test.makeHexagonalMap(7,"Grassland") }
    private fun enable(rule: TileRule = FeaturePreservation.template(test.ruleset)) {
        TileRules.upsert(test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks=it },rule)
    }
    @Test fun actualGeneralPreservesCenterClaimsNeighborAndIsStillConsumed() {
        val civ=test.addCiv(isPlayer=true); val city=test.addCity(civ,test.getTile(0,0))
        val ai=test.addCiv(); val other=test.addCity(ai,test.getTile(5,0))
        val center=test.getTile(1,0); val neighbor=test.getTile(2,0)
        city.expansion.takeOwnership(center); other.expansion.takeOwnership(neighbor)
        test.setTileFeatures(center.position,"Forest"); test.setTileFeatures(neighbor.position,"Forest")
        test.ruleset.technologies.keys.forEach { civ.tech.addTechnology(it) }
        val general=test.addUnit("Great General",civ,center)
        val before=UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,center).single { it.title.contains("Citadel") }
        assertNotNull(before.action); enable()
        UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,center).single { it.title.contains("Citadel") }.action!!.invoke()
        assertEquals("Citadel",center.improvement); assertTrue("Forest" in center.terrainFeatures)
        assertEquals(civ,neighbor.getOwner()); assertTrue("Forest" in neighbor.terrainFeatures)
        assertFalse(civ.units.getCivUnits().any { it.id==general.id })
        assertTrue(ai.getDiplomacyManager(civ)!!.diplomaticModifiers.containsKey("StealingTerritory"))
        TileNormalizer.normalizeToRuleset(center,test.ruleset)
        assertEquals("Citadel",center.improvement); assertTrue("Forest" in center.terrainFeatures)
    }
    @Test fun placementAndManualClearingAreUnchangedAndUnselectedGreatImprovementStillClears() {
        val civ=test.addCiv(isPlayer=true); val city=test.addCity(civ,test.getTile(0,0)); val tile=test.getTile(1,0)
        city.expansion.takeOwnership(tile); test.setTileFeatures(tile.position,"Forest")
        test.ruleset.technologies.keys.forEach { civ.tech.addTechnology(it) }
        fun legal(name: String)=tile.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue(name),GameContext(civInfo=civ,tile=tile))
        val names=listOf("Citadel","Academy","Farm","Mine","Remove Forest","Road")
        val before=names.associateWith { legal(it) }; enable(); assertEquals(before,names.associateWith { legal(it) })
        tile.setImprovement(test.ruleset.tileImprovements.getValue("Academy"),civ)
        assertFalse("Forest" in tile.terrainFeatures)
        test.setTileFeatures(tile.position,"Forest")
        assertTrue(legal("Remove Forest"))
        tile.setImprovement(test.ruleset.tileImprovements.getValue("Remove Forest"),civ)
        assertFalse("Forest" in tile.terrainFeatures)
        val oasis=test.setTileTerrain(test.getTile(0,1).position,"Desert"); test.setTileFeatures(oasis.position,"Oasis")
        assertFalse(oasis.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue("Academy"),GameContext(civInfo=civ,tile=oasis)))
        enable(TileRules.oasis()); assertTrue(TileRules.preservesFeature(oasis,"Oasis"))
    }
    @Test fun exactFeaturesScopesAndImprovementCategoriesStayIndependent() {
        val human=test.addCiv(isPlayer=true); test.addCity(human,test.getTile(0,0))
        val ai=test.addCiv(); val city=test.addCity(ai,test.getTile(5,0)); val tile=test.getTile(4,0); city.expansion.takeOwnership(tile)
        val rule=FeaturePreservation.template(test.ruleset).apply { terrain="Forest"; allowed=arrayListOf("Great Improvement") }; enable(rule)
        fun build(feature:String) { tile.baseTerrain=if(feature=="Jungle") "Plains" else "Grassland";test.setTileFeatures(tile.position,feature); tile.setImprovement(test.ruleset.tileImprovements.getValue("Academy"),ai) }
        build("Forest"); assertFalse("Forest" in tile.terrainFeatures)
        rule.builders="all"; enable(rule); build("Forest"); assertTrue("Forest" in tile.terrainFeatures)
        build("Jungle"); assertFalse("Jungle" in tile.terrainFeatures)
        val custom=test.createTileImprovement(UniqueType.RemovesFeaturesIfBuilt.text).apply { terrainsCanBeBuiltOn=arrayListOf("Land") }
        rule.allowed=arrayListOf("All"); enable(rule); test.setTileFeatures(tile.position,"Forest"); tile.setImprovement(custom,ai)
        assertTrue("Forest" in tile.terrainFeatures)
        // Reset restores future clearing; it does not remove an already retained Feature.
        test.gameInfo.quickTweaks!!.tileRules.remove(rule.id); assertTrue("Forest" in tile.terrainFeatures)
        tile.setImprovement(test.ruleset.tileImprovements.getValue("Academy"),ai); assertFalse("Forest" in tile.terrainFeatures)
    }
    @Test fun earlyGameGeneralBuildsOnPreservedFeaturesWithoutTheirClearingTechnologies() {
        for(feature in listOf("Forest","Jungle","Marsh")) {
            setup();val civ=test.addCiv(isPlayer=true);val city=test.addCity(civ,test.getTile(0,0));val tile=test.getTile(1,0)
            city.expansion.takeOwnership(tile);test.setTileFeatures(tile.position,feature)
            val removal=test.ruleset.tileImprovements.getValue("Remove "+feature)
            assertNotNull(removal.techRequired);assertFalse(civ.tech.isResearched(removal.techRequired!!))
            val general=test.addUnit("Great General",civ,tile)
            fun action()=UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,tile).single { it.title.contains("Citadel") }.action
            assertNull("Native early-game restriction",action());enable()
            assertNotNull("Preserved $feature must not require its clearing technology",action())
            assertFalse(tile.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue("Remove "+feature),GameContext(civInfo=civ,tile=tile)))
            assertFalse(tile.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue("Academy"),GameContext(civInfo=civ,tile=tile)))
            action()!!.invoke();assertEquals("Citadel",tile.improvement);assertTrue(feature in tile.terrainFeatures)
            assertFalse(civ.units.getCivUnits().any { it.id==general.id });assertFalse(civ.tech.isResearched(removal.techRequired!!))
        }
    }
    @Test fun exemptionKeepsFeatureScopeUnitOwnerAndNativeImprovementRequirements() {
        val human=test.addCiv(isPlayer=true);val city=test.addCity(human,test.getTile(0,0));val tile=test.getTile(1,0);city.expansion.takeOwnership(tile)
        val ai=test.addCiv();val other=test.addCity(ai,test.getTile(5,0));val aiTile=test.getTile(4,0);other.expansion.takeOwnership(aiTile)
        test.setTileFeatures(tile.position,"Forest");test.setTileFeatures(aiTile.position,"Forest")
        val rule=FeaturePreservation.template(test.ruleset).apply { terrain="Forest" };enable(rule)
        fun legal(name:String,where:com.unciv.logic.map.tile.Tile=tile,civ:com.unciv.logic.civilization.Civilization=human)=where.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue(name),GameContext(civInfo=civ,tile=where))
        assertTrue(legal("Citadel"));assertFalse(legal("Citadel",aiTile,ai));assertFalse(legal("Academy"))
        rule.builders="all";enable(rule);assertTrue(legal("Citadel",aiTile,ai))
        test.setTileFeatures(tile.position,"Jungle");assertFalse(legal("Citadel"));test.setTileFeatures(tile.position,"Forest")
        val custom=test.createTileImprovement(UniqueType.RemovesFeaturesIfBuilt.text).apply { terrainsCanBeBuiltOn=arrayListOf("Land");techRequired="Engineering" }
        rule.allowed=arrayListOf(custom.name);enable(rule);assertFalse(legal(custom.name));human.tech.addTechnology("Engineering");assertTrue(legal(custom.name))
        // A preserved feature must not bypass an explicit content-mod prohibition.
        val forbidden=test.createTileImprovement(UniqueType.RemovesFeaturesIfBuilt.text,"Cannot be built on [Forest] tiles").apply { terrainsCanBeBuiltOn=arrayListOf("Land") }
        rule.allowed=arrayListOf(forbidden.name);enable(rule);assertFalse(legal(forbidden.name))
        test.gameInfo.quickTweaks!!.tileRules.clear();assertFalse(legal("Citadel"));human.tech.addTechnology("Mining");assertTrue(legal("Citadel"))
    }
    @Test fun noClearingTechCampaignRoundTripPresetAndResetDoNotLoseRetainedForest() {
        var game=campaign();val human=game.getCurrentPlayerCivilization();assertFalse(human.tech.isResearched("Mining"))
        val settler=human.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) };val city=human.addCity(settler.getTile().position);settler.destroy()
        val tile=city.getCenterTile().neighbors.first { it.getUnits().none() && !it.isCityCenter() };tile.baseTerrain="Grassland";tile.naturalWonder=null;tile.tileResource=null;tile.setTerrainFeatures(arrayListOf("Forest"));tile.setTerrainTransients();city.expansion.takeOwnership(tile)
        val rule=FeaturePreservation.template(game.ruleset);game.quickTweaks=QuickTweaks().apply { TileRules.upsert(this,rule);TileRules.upsert(this,TileRules.oasis());TileRules.upsert(this,com.unciv.quicktweaks.catch1.TerrainPassage.template()) }
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));val civ=game.getCurrentPlayerCivilization();val target=game.tileMap[tile.position]
        val preset=QuickTweaksCatalog.capture(game,"Early preserve");assertEquals(8,preset.formatVersion);assertTrue(QuickTweaksCatalog.preview(game,preset).all { it.problem==null })
        val general=civ.units.placeUnitNearTile(target.position,"Great General")!!;assertEquals(target,general.getTile())
        UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,target).single { it.title.contains("Citadel") }.action!!.invoke()
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));assertEquals("Citadel",game.tileMap[tile.position].improvement);assertTrue("Forest" in game.tileMap[tile.position].terrainFeatures)
        TileNormalizer.normalizeToRuleset(game.tileMap[tile.position],game.ruleset);assertEquals("Citadel",game.tileMap[tile.position].improvement)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());assertTrue("Forest" in game.tileMap[tile.position].terrainFeatures)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,true));assertTrue(QuickTweaksCatalog.preview(game,preset).all { it.problem==null });assertFalse(game.getCurrentPlayerCivilization().tech.isResearched("Mining"))
    }
    private fun campaign(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0; players.clear(); players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo { RulesetCache.loadRulesets(noMods=true); return GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply { mapSize=MapSize.Tiny;seed=42L })) }
    @Test fun mixedAllFeaturePresetCopySaveReloadAndResetKeepRetainedFeature() {
        var game=campaign(); val human=game.getCurrentPlayerCivilization()
        val settler=human.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }; val city=human.addCity(settler.getTile().position);settler.destroy()
        val tile=city.getCenterTile().neighbors.first { !it.isCityCenter() && it.getUnits().none() }
        tile.baseTerrain="Grassland";tile.naturalWonder=null;tile.tileResource=null;tile.setTerrainFeatures(arrayListOf("Forest"));tile.setTerrainTransients();city.expansion.takeOwnership(tile)
        val rule=FeaturePreservation.template(game.ruleset)
        val warrior=game.ruleset.units.getValue("Warrior");val ability=AbilityRule().apply { effects.add("[1] Movement") };val access=AccessRule().apply { targets.add("Hoplite") }
        val patch=QuickTweaks().apply {
            units["Warrior"]=UnitStatOverride().apply { sourceFingerprint=QuickTweaksRules.fingerprint(warrior);strength=warrior.strength+1 }
            objects["Building/Granary"]=ObjectStatOverride().apply { values["Gold"]=2.0 }
            TileRules.upsert(this,TileRules.oasis());TileRules.upsert(this,rule)
            abilityRules[ability.id]=ability;accessRules[access.id]=access;waterAccess=WaterAccessRule();testMode=TestModeRule()
        }
        game=QuickTweaksRules.candidate(json().toJson(game),patch)
        game.tileMap[tile.position].setImprovement(game.ruleset.tileImprovements.getValue("Citadel"),game.getCurrentPlayerCivilization())
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
        assertEquals(1000012,game.version.number);assertEquals("Citadel",game.tileMap[tile.position].improvement);assertTrue("Forest" in game.tileMap[tile.position].terrainFeatures)
        val preset=QuickTweaksCatalog.capture(game,"Every feature")
        assertEquals(7,preset.formatVersion);assertEquals(8,preset.entries.size)
        val entry=preset.entries.single { it.tileRule?.type==FeaturePreservation.TYPE }
        entry.copy().tileRule!!.allowed.clear();assertEquals(listOf("Citadel"),entry.tileRule!!.allowed)
        assertEquals("My nation",QuickTweaksCatalog.scopeLabel(entry,game));assertTrue(QuickTweaksCatalog.preview(game,preset).all { it.problem==null })
        val reapplied=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,true))
        assertEquals(8,QuickTweaksCatalog.entries(reapplied).size)
        val copy=reapplied.quickTweaks!!.copy();QuickTweaksCatalog.remove(copy,entry);assertNotNull(copy.testMode);assertNotNull(copy.waterAccess);assertEquals(1,copy.tileRules.size)
        val reset=QuickTweaksRules.candidate(json().toJson(reapplied),QuickTweaks())
        UncivFiles.gameInfoToString(reset);assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION,reset.version)
        assertEquals("Citadel",reset.tileMap[tile.position].improvement);assertTrue("Forest" in reset.tileMap[tile.position].terrainFeatures)
        val other=campaign();assertTrue(QuickTweaksCatalog.preview(other,preset).all { it.problem==null })
    }
    @Test fun generalConstructionOnOasisAndWonderNeedsPlacementNotPreservation() {
        for(name in listOf("Oasis","Old Faithful")) {
            test=TestGame();test.makeHexagonalMap(5,"Grassland")
            val civ=test.addCiv(isPlayer=true);val city=test.addCity(civ,test.getTile(0,0));val target=test.getTile(1,0)
            city.expansion.takeOwnership(target)
            if(name=="Oasis") { test.setTileTerrain(target.position,"Desert");test.setTileFeatures(target.position,"Oasis") }
            else { target.naturalWonder=name;target.setTerrainTransients();assertTrue(target.isImpassible()) }
            if(name!="Oasis") {
                try { test.addUnit("Great General",civ,target);fail("Impassable wonder must reject the unit") }
                catch(ex:IllegalStateException) { assertTrue(ex.message!!.contains("TerrainImpassable")) }
                fun canBuild()=target.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue("Citadel"),GameContext(civInfo=civ,tile=target))
                assertFalse(canBuild());enable(FeaturePreservation.template(test.ruleset));assertFalse(canBuild())
                enable(TileRule().apply { id="wonder-great";terrain=TileRules.NATURAL_WONDERS })
                assertTrue(canBuild());assertTrue(target.isImpassible())
                continue // A construction permission must not silently grant traversal.
            }
            // Oasis is traversable; exercise the actual Great General construction action.
            val general=test.addUnit("Great General",civ,target)
            fun action()=UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,target).firstOrNull { it.title.contains("Citadel") }?.action
            assertNull(action())
            enable(FeaturePreservation.template(test.ruleset));assertNull(action())
            test.gameInfo.quickTweaks!!.tileRules.clear()
            enable(if(name=="Oasis") TileRules.oasis() else TileRule().apply { id="wonder-great";terrain=TileRules.NATURAL_WONDERS })
            assertNotNull(action());action()!!.invoke();assertEquals("Citadel",target.improvement)
            if(name=="Oasis") assertTrue(name in target.terrainFeatures) else assertEquals(name,target.naturalWonder)
        }
    }
    @Test fun actualOasisGeneralConstructionPersistsAfterCampaignReload() {
        var game=campaign();val civ=game.getCurrentPlayerCivilization()
        val settler=civ.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) };val city=civ.addCity(settler.getTile().position);settler.destroy()
        val tile=city.getCenterTile().neighbors.first { it.getUnits().none() && !it.isCityCenter() }
        tile.baseTerrain="Desert";tile.naturalWonder=null;tile.tileResource=null;tile.setTerrainFeatures(arrayListOf("Oasis"));tile.setTerrainTransients();city.expansion.takeOwnership(tile)
        game.quickTweaks=QuickTweaks().apply { TileRules.upsert(this,TileRules.oasis()) }
        val general=civ.units.placeUnitNearTile(tile.position,"Great General")!!;assertEquals(tile,general.getTile())
        UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,tile).single { it.title.contains("Citadel") }.action!!.invoke()
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
        assertTrue("Oasis" in game.tileMap[tile.position].terrainFeatures);assertEquals("Citadel",game.tileMap[tile.position].improvement)
    }
    @Test fun malformedOrMissingContentIsReportedInsteadOfChangingOtherRules() {
        val rule=FeaturePreservation.template(test.ruleset)
        assertNull(TileRules.validationError(rule,test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { terrain="Missing Feature" },test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { allowed=arrayListOf("Missing improvement") },test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { builders="nobody" },test.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { allowed.clear() },test.ruleset))
    }
    @Test fun bothDownloadedRulesetsPreserveTheirFeatureAndImprovementAcrossReload() {
        RulesetCache.loadRulesets(noMods=true); val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")) {
            val source=Ruleset().apply { name=folder;load(FileHandle(root).child(folder).child("jsons")) };RulesetCache[folder]=source
            try {
                val params=GameParameters().apply {
                    baseRuleset=folder;startingEra=source.eras.values.minBy { it.eraNumber }.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0;players.clear()
                    source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { i,n -> players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI)) }
                }
                var game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply { mapSize=MapSize.Tiny;seed=42L }))
                val civ=game.getCurrentPlayerCivilization();val settler=civ.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) };val city=civ.addCity(settler.getTile().position);settler.destroy()
                val feature=game.ruleset.terrains.values.first { it.type==TerrainType.TerrainFeature && "Remove "+it.name in game.ruleset.tileImprovements && it.occursOn.any { name -> game.ruleset.terrains[name]?.type==TerrainType.Land } }
                val tile=city.getCenterTile().neighbors.first { !it.isCityCenter() && it.getUnits().none() };tile.baseTerrain=feature.occursOn.first { game.ruleset.terrains[it]?.type==TerrainType.Land };tile.naturalWonder=null;tile.tileResource=null;tile.setTerrainFeatures(arrayListOf(feature.name));tile.setTerrainTransients();city.expansion.takeOwnership(tile)
                val rule=FeaturePreservation.template(game.ruleset);val improvement=game.ruleset.tileImprovements.getValue(rule.allowed.single())
                game.quickTweaks=QuickTweaks().apply { TileRules.upsert(this,rule) };tile.setImprovement(improvement,civ)
                assertTrue(folder,feature.name in tile.terrainFeatures)
                game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
                assertTrue(folder,feature.name in game.tileMap[tile.position].terrainFeatures);assertEquals(improvement.name,game.tileMap[tile.position].improvement)
                assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Preserve")).all { it.problem==null })
            } finally { RulesetCache.remove(folder) }
        }
    }
}