package com.unciv.quicktweaks.batch1

import com.badlogic.gdx.Gdx
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.automation.unit.WorkerAutomation
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsFromUniques
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksBatch1Tests {
    private lateinit var test: TestGame
    private lateinit var civ: Civilization
    private lateinit var oasis: Tile
    private fun improvement(name: String) = test.ruleset.tileImprovements.getValue(name)
    private fun canBuild(name: String, tile: Tile = oasis) =
        tile.improvementFunctions.canBuildImprovement(improvement(name), GameContext(civInfo = civ, tile = tile))
    private fun enable(rule: TileRule) {
        val tweaks = test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks = it }
        TileRules.upsert(tweaks, rule)
    }

    @Before
    fun setup() {
        test = TestGame()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        test.makeHexagonalMap(5, "Grassland")
        civ = test.addCiv(isPlayer = true)
        for (tech in test.ruleset.technologies.keys) civ.tech.addTechnology(tech)
        val city = test.addCity(civ, test.getTile(0, 0))
        oasis = test.setTileTerrain(test.getTile(1, 0).position, "Desert")
        test.setTileFeatures(oasis.position, "Oasis")
        city.expansion.takeOwnership(oasis)
    }

    @Test
    fun oasisRuleEnablesGreatButNotNormalAndDoesNotChangeOtherTiles() {
        assertFalse(canBuild("Academy"))
        assertFalse(canBuild("Farm"))
        enable(TileRules.oasis())
        assertTrue(canBuild("Academy"))
        assertTrue(canBuild("Manufactory"))
        assertFalse(canBuild("Farm"))
        assertFalse(canBuild("Mine"))
        assertTrue(canBuild("Road"))
        assertTrue(canBuild("Farm", test.getTile(0, 1)))
        assertTrue(test.ruleset.terrains.getValue("Oasis").unbuildable)
        test.gameInfo.quickTweaks!!.tileRules.clear()
        assertFalse(canBuild("Academy"))
    }

    @Test
    fun actualGreatPersonActionBuildsOnOasisAndPreservesIt() {
        enable(TileRules.oasis())
        val scientist = test.addUnit("Great Scientist", civ, oasis)
        val action = UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(scientist, oasis)
            .first { it.title.contains("Academy") }
        assertNotNull(action.action)
        action.action!!.invoke()
        assertEquals("Academy", oasis.improvement)
        assertTrue("Oasis" in oasis.terrainFeatures)
    }

    @Test
    fun modAddedGreatImprovementQualifiesByFlagAndRetainsProtectedFeature() {
        enable(TileRules.oasis())
        val great = test.createTileImprovement(UniqueType.GreatImprovement.text, UniqueType.RemovesFeaturesIfBuilt.text).apply {
            terrainsCanBeBuiltOn = arrayListOf("Land")
        }
        // A content mod may provide a removal action for a normally irremovable terrain.
        val removal = TileImprovement().apply { name = "Remove Oasis" }
        test.ruleset.tileImprovements[removal.name] = removal
        assertTrue(canBuild(great.name))
        assertFalse(canBuild(removal.name))
        oasis.setImprovement(great, civ)
        assertTrue("Oasis" in oasis.terrainFeatures)
        assertEquals(great.name, oasis.improvement)
    }

    @Test
    fun explicitSelectionRoadSettingAndTechnologyStillWork() {
        val special = test.createTileImprovement(UniqueType.GreatImprovement.text).apply {
            terrainsCanBeBuiltOn = arrayListOf("Land")
            techRequired = "Writing"
        }
        enable(TileRules.oasis().apply { allowed = arrayListOf(special.name); allowRoads = false })
        assertFalse(canBuild("Academy"))
        assertTrue(canBuild(special.name))
        assertFalse(canBuild("Road"))
        civ.tech.techsResearched.remove("Writing")
        assertFalse(canBuild(special.name))
    }

    @Test
    fun cityStateProtectionStopsOldJobsAtCompletionAndKeepsRuins() {
        val cityState = test.addCiv(cityStateType = "Cultured")
        val worker = test.addUnit("Worker", cityState, test.getTile(3, 0))
        val tile = worker.getTile()
        tile.setImprovementBasic("Ancient ruins")
        tile.queueImprovement("Farm", 1)
        enable(TileRules.ruins())
        assertFalse(tile.doWorkerTurn(worker))
        assertEquals("Ancient ruins", tile.improvement)
        assertNull(tile.improvementInProgress)
        tile.startWorkingOnImprovement(improvement("Farm"), cityState, worker)
        assertNull(tile.improvementInProgress)
    }

    @Test
    fun cityStateAutomationAvoidsRuinsWhileStillFindingWorkElsewhere() {
        val cityState = test.addCiv(cityStateType = "Cultured")
        for (tech in test.ruleset.technologies.keys) cityState.tech.addTechnology(tech)
        val city = test.addCity(cityState, test.getTile(4, 0))
        val tile = test.getTile(3, 0)
        city.expansion.takeOwnership(tile)
        val worker = test.addUnit("Worker", cityState, tile)
        tile.setImprovementBasic("Ancient ruins")
        tile.queueImprovement("Farm", 1)
        enable(TileRules.ruins())
        WorkerAutomation(cityState, 0).automateWorkerAction(worker, hashSetOf())
        assertEquals("Ancient ruins", tile.improvement)
        assertTrue(tile.improvementInProgress == null || tile.getTileImprovementInProgress()!!.isRoad())
        worker.getTile().doWorkerTurn(worker)
        assertEquals("Ancient ruins", tile.improvement)
    }

    @Test
    fun ruinsProtectionSupportsModEquivalentsScopesManualOrdersAndSafeRoads() {
        val relic = test.createTileImprovement(UniqueType.IsAncientRuinsEquivalent.text)
        val tile = test.getTile(0, 1)
        val worker = test.addUnit("Worker", civ, tile)
        tile.setImprovementBasic(relic)
        enable(TileRules.ruins().apply { workers = "human" })
        assertFalse(TileRules.automationAllows(civ, tile, improvement("Farm")))
        assertTrue(TileRules.automationAllows(civ, tile, improvement("Road")))
        assertTrue(TileRules.canWork(tile, worker, improvement("Farm")))
        worker.automated = true
        assertFalse(TileRules.canWork(tile, worker, improvement("Farm")))
        tile.queueImprovement("Road", 1)
        assertTrue(tile.doWorkerTurn(worker))
        assertEquals(relic.name, tile.improvement)
        test.gameInfo.quickTweaks!!.tileRules.values.single().allowRoads = false
        assertFalse(TileRules.automationAllows(civ, tile, improvement("Road")))
        val ai = test.addCiv()
        assertTrue(TileRules.automationAllows(ai, tile, improvement("Farm")))
    }

    @Test
    fun ruleCopiesAndJsonRoundtripAreIndependentAndUseNewCompatibilityMarker() {
        enable(TileRules.oasis())
        enable(TileRules.ruins())
        val copy = test.gameInfo.quickTweaks!!.copy()
        copy.tileRules.getValue("oasis-great").allowed.clear()
        assertFalse(test.gameInfo.quickTweaks!!.tileRules.getValue("oasis-great").allowed.isEmpty())
        val encoded = json().toJson(test.gameInfo.quickTweaks)
        val restored = json().fromJson(QuickTweaks::class.java, encoded)
        assertEquals(2, restored.tileRules.size)
        assertEquals(listOf("Great Improvement"), restored.tileRules.getValue("oasis-great").allowed)
        assertEquals(1000006, QuickTweaksRules.saveVersion(test.gameInfo).number)
        restored.tileRules.clear()
        assertFalse(restored.hasChanges())
    }

    @Test
    fun anotherModTerrainUsesSamePlacementAdapter() {
        val terrain = com.unciv.models.ruleset.tile.Terrain().apply {
            name = "Mod Sanctuary"
            type = com.unciv.models.ruleset.tile.TerrainType.TerrainFeature
            unbuildable = true
            occursOn.add("Desert")
            uniques.add("Only [All Road] improvements may be built on this tile")
        }
        test.ruleset.terrains[terrain.name] = terrain
        test.setTileFeatures(oasis.position, terrain.name)
        val great = test.createTileImprovement(UniqueType.GreatImprovement.text).apply {
            terrainsCanBeBuiltOn = arrayListOf("Land")
        }
        enable(TileRule().apply { id = "mod-terrain"; this.terrain = terrain.name })
        assertTrue(canBuild(great.name))
        assertFalse(canBuild("Farm"))
        assertTrue(canBuild("Road"))
    }

    @Test
    fun bothBuiltInRulesetsUseTheSameOasisRule() {
        for (base in BaseRuleset.entries) {
            val game = campaign(base.fullName)
            val nation = game.getCurrentPlayerCivilization()
            val settler = nation.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
            val city = nation.addCity(settler.getTile().position)
            settler.destroy()
            val tile = city.getCenterTile().neighbors.first { it.getOwner() == nation }
            tile.baseTerrain = "Desert"; tile.setTerrainTransients(); tile.setTerrainFeatures(listOf("Oasis"))
            game.quickTweaks = QuickTweaks().apply { TileRules.upsert(this, TileRules.oasis()) }
            val context = GameContext(civInfo = nation, tile = tile)
            assertTrue(tile.improvementFunctions.canBuildImprovement(game.ruleset.tileImprovements.getValue("Academy"), context))
            assertFalse(tile.improvementFunctions.canBuildImprovement(game.ruleset.tileImprovements.getValue("Farm"), context))
        }
    }
    @Test
    fun naturalWondersCategoryAllowsOnlyGreatImprovementsAndIncludesModWonders() {
        enable(TileRule().apply { id = "wonder-great"; terrain = TileRules.NATURAL_WONDERS })
        for (name in listOf("Old Faithful", "Fountain of Youth")) {
            oasis.setTerrainFeatures(emptyList())
            oasis.naturalWonder = name
            oasis.setTerrainTransients()
            assertTrue(name, canBuild("Academy"))
            assertFalse(name, canBuild("Farm"))
        }
        val modWonder = com.unciv.models.ruleset.tile.Terrain().apply {
            name = "Modded Crystal Grove"
            type = com.unciv.models.ruleset.tile.TerrainType.NaturalWonder
            occursOn.add("Desert")
            unbuildable = true
            uniques.add("Only [All Road] improvements may be built on this tile")
        }
        test.ruleset.terrains[modWonder.name] = modWonder
        oasis.naturalWonder = modWonder.name
        oasis.setTerrainTransients()
        assertTrue(canBuild("Academy"))
        assertFalse(canBuild("Farm"))
        oasis.setImprovement(improvement("Academy"), civ)
        assertEquals(modWonder.name, oasis.naturalWonder)
        assertTrue(canBuild("Farm", test.getTile(0, 1)))
    }

    @Test
    fun naturalWondersCategorySurvivesSaveAndPresetRoundtrip() {
        val game = campaign()
        val tweaks = QuickTweaks().apply {
            TileRules.upsert(this, TileRule().apply { id = "wonder-great"; terrain = TileRules.NATURAL_WONDERS })
        }
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(
            QuickTweaksRules.candidate(json().toJson(game), tweaks)))
        val preset = QuickTweaksCatalog.capture(loaded, "Wonder preset")
        assertNull(QuickTweaksCatalog.preview(game, preset).single().problem)
        assertEquals("Natural wonders placement", preset.entries.single().name)
        assertTrue(QuickTweaksCatalog.description(preset.entries.single(), game.ruleset).contains("Natural wonders"))
        val imported = QuickTweaksCatalog.applyEntries(game, preset.entries, false)
        assertEquals(TileRules.NATURAL_WONDERS, imported.tileRules.values.single().terrain)
    }
    @Test
    fun combinedPlacementIsFirstAndAppliesToBothTerrains() {
        assertEquals(TileRules.OASIS_AND_WONDERS, TileRules.terrainOptions(test.ruleset).first())
        val rule = TileRules.oasis().apply { terrain = TileRules.OASIS_AND_WONDERS }
        enable(rule)
        assertTrue(canBuild("Academy"))
        assertFalse(canBuild("Farm"))
        oasis.setTerrainFeatures(emptyList())
        oasis.naturalWonder = "Old Faithful"
        oasis.setTerrainTransients()
        assertTrue(canBuild("Academy"))
        assertFalse(canBuild("Farm"))
        assertTrue(canBuild("Farm", test.getTile(0, 1)))

        val game = campaign()
        val saved = QuickTweaks().apply { TileRules.upsert(this, rule); storyPopups = true }
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(
            QuickTweaksRules.candidate(json().toJson(game), saved)))
        assertEquals(1000039, loaded.version.number)
        val preset = QuickTweaksCatalog.capture(loaded, "Combined placement and stories")
        assertEquals(34, preset.formatVersion)
        assertTrue(QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        val imported = QuickTweaksCatalog.applyEntries(game, preset.entries, false)
        assertEquals(TileRules.OASIS_AND_WONDERS, imported.tileRules.values.single().terrain)
    }

    private fun campaign(base: String = BaseRuleset.Civ_V_GnK.fullName): GameInfo {
        UncivGame.Current.files = UncivFiles(Gdx.files)
        val params = GameParameters().apply {
            baseRuleset = base
            numberOfCityStates = 0
            players.clear()
            players.add(Player("Rome", PlayerType.Human))
            players.add(Player("Greece"))
        }
        return GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
    }

    @Test
    fun fullSaveReloadPresetsMergeReplaceAndIndividualResetIncludeRules() {
        val initial = campaign()
        val tweaks = QuickTweaks().apply {
            TileRules.upsert(this, TileRules.oasis())
            TileRules.upsert(this, TileRules.ruins())
        }
        val edited = QuickTweaksRules.candidate(json().toJson(initial), tweaks)
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(edited))
        assertEquals(1000006, loaded.version.number)
        assertEquals(2, loaded.quickTweaks!!.tileRules.size)
        val preset = QuickTweaksCatalog.capture(loaded, "Tile rule tests")
        assertEquals(2, preset.formatVersion)
        assertEquals(2, preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(initial, preset).all { it.problem == null })
        val imported = QuickTweaksCatalog.applyEntries(initial, preset.entries, true)
        assertEquals(2, imported.tileRules.size)
        val removed = imported.copy()
        QuickTweaksCatalog.remove(removed, preset.entries.first())
        assertEquals(1, removed.tileRules.size)
        val cleared = QuickTweaksCatalog.applyEntries(loaded, emptyList(), true)
        assertFalse(cleared.hasChanges())
        val reset = QuickTweaksRules.candidate(json().toJson(loaded), cleared)
        UncivFiles.gameInfoToString(reset)
        assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_NUMBER, reset.version.number)
        assertTrue(QuickTweaksCatalog.entries(reset).isEmpty())
    }

    @Test
    fun missingModTerrainIsPreviewedAndReviewCanRemoveOnlyBadRule() {
        val game = campaign()
        game.quickTweaks = QuickTweaks().apply { TileRules.upsert(this, TileRules.oasis()) }
        val preset = QuickTweaksCatalog.capture(game, "Missing terrain")
        preset.entries.single().tileRule!!.terrain = "Removed mod terrain"
        assertNotNull(QuickTweaksCatalog.preview(game, preset).single().problem)
        val bad = game.quickTweaks!!.copy()
        bad.tileRules.values.single().terrain = "Removed mod terrain"
        bad.tileRules["city-state-ruins"] = TileRules.ruins()
        try {
            QuickTweaksRules.candidate(json().toJson(game), bad)
            fail("Expected rule review")
        } catch (review: QuickTweaksReviewException) {
            assertEquals(setOf("TileRule/oasis-great"), review.issues.keys)
            review.issues.keys.forEach { TileRules.removeReviewIssue(bad, it) }
        }
        val fixed = QuickTweaksRules.candidate(json().toJson(game), bad)
        assertEquals(setOf("city-state-ruins"), fixed.quickTweaks!!.tileRules.keys)
    }
}
