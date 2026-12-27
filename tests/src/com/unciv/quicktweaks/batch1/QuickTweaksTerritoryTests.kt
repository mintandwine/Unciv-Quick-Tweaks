package com.unciv.quicktweaks.batch1

import com.badlogic.gdx.Gdx
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.automation.unit.WorkerAutomation
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.civilization.diplomacy.DiplomaticModifiers
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksTerritoryTests {
    private lateinit var test: TestGame
    private lateinit var human: Civilization
    private lateinit var cityState: Civilization
    private lateinit var foreign: Tile
    private fun enable(rule: TileRule = TerritoryRules.template()) {
        val tweaks = test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks = it }
        TileRules.upsert(tweaks, rule)
    }
    private fun canBuild(name: String, tile: Tile = foreign, civ: Civilization = human) =
        tile.improvementFunctions.canBuildImprovement(test.ruleset.tileImprovements.getValue(name), GameContext(civInfo = civ, tile = tile))
    private fun influence(value: Float) = cityState.getDiplomacyManager(human)!!.setInfluence(value)

    @Before
    fun setup() {
        test = TestGame()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        test.makeHexagonalMap(8, "Grassland")
        human = test.addCiv(isPlayer = true)
        cityState = test.addCiv(cityStateType = "Cultured")
        for (civ in listOf(human, cityState)) for (tech in test.ruleset.technologies.keys) civ.tech.addTechnology(tech)
        test.addCity(human, test.getTile(0, 0))
        val city = test.addCity(cityState, test.getTile(5, 0))
        foreign = test.getTile(4, 0); city.expansion.takeOwnership(foreign)
        human.diplomacyFunctions.makeCivilizationsMeet(cityState)
    }

    @Test
    fun alliedDefaultGrantsOnlyAdditionalForeignPermissionAndPreservesNativeExceptions() {
        influence(65f)
        assertFalse(canBuild("Farm"))
        enable()
        assertTrue(canBuild("Farm"))
        assertTrue(canBuild("Farm", test.getTile(0, 1)))
        assertFalse(canBuild("Farm", test.getTile(-5, 0)))
        influence(35f)
        assertFalse(canBuild("Farm"))
        assertTrue(canBuild("Road"))
        assertTrue(canBuild("Fort"))
        assertTrue(canBuild("Farm", test.getTile(0, 1)))
    }

    @Test
    fun friendlyAlliedAndCompetingAllianceUseRealCityStateRelationships() {
        influence(35f)
        enable(TerritoryRules.template(true))
        assertTrue(canBuild("Farm"))
        influence(65f)
        assertTrue(canBuild("Farm"))
        val competitor = test.addCiv()
        test.addCity(competitor, test.getTile(-5, 0))
        competitor.diplomacyFunctions.makeCivilizationsMeet(cityState)
        cityState.getDiplomacyManager(competitor)!!.setInfluence(90f)
        test.gameInfo.quickTweaks!!.tileRules.clear()
        enable()
        assertFalse(canBuild("Farm"))
        enable(TerritoryRules.template(true))
        assertTrue(canBuild("Farm"))
        influence(20f)
        assertFalse(canBuild("Farm"))
    }

    @Test
    fun peaceAndAllOptionsDifferAtWar() {
        enable(TerritoryRules.template().apply { relationship = "notAtWar" })
        assertTrue(canBuild("Farm"))
        human.getDiplomacyManager(cityState)!!.declareWar()
        assertFalse(canBuild("Farm"))
        enable(TerritoryRules.template().apply { relationship = "all" })
        assertTrue(canBuild("Farm"))
    }

    @Test
    fun unauthorizedForeignQueueCannotFinishAfterWorkerLeavesAndLastRuleIsRemoved() {
        influence(65f); enable()
        val worker = test.addUnit("Worker", human, foreign)
        foreign.startWorkingOnImprovement(test.ruleset.tileImprovements.getValue("Farm"), human, worker)
        test.gameInfo.quickTweaks!!.tileRules.clear()
        assertFalse(foreign.doWorkerTurn(worker))
        assertNull(foreign.improvement)
        assertNull(foreign.improvementInProgress)
        foreign.queueImprovement("Road", 1)
        assertTrue(foreign.doWorkerTurn(worker))
    }
    @Test
    fun lostRelationshipStopsManualJobBeforeCompletion() {
        enable(); influence(65f)
        val worker = test.addUnit("Worker", human, foreign)
        foreign.startWorkingOnImprovement(test.ruleset.tileImprovements.getValue("Farm"), human, worker)
        assertEquals("Farm", foreign.improvementInProgress)
        // Keep the actual job so the saved permission marker is exercised.
        influence(10f)
        assertFalse(foreign.doWorkerTurn(worker))
        assertNull(foreign.improvementInProgress)
        assertNull(foreign.improvement)
    }

    @Test
    fun automatedWorkerCanActuallyStartWorkInEligibleForeignTerritory() {
        enable(); influence(65f)
        val worker = test.addUnit("Worker", human, foreign).apply { automated = true }
        WorkerAutomation(human, 0).automateWorkerAction(worker, hashSetOf())
        assertNotNull(foreign.improvementInProgress)
        assertEquals(cityState, foreign.getOwner())
    }

    @Test
    fun improvementSelectionModContentTechnologyAndOtherRuleTypesCompose() {
        influence(65f)
        enable(TerritoryRules.template().apply { allowed = arrayListOf("Farm") })
        val modImprovement = test.createTileImprovement().apply {
            terrainsCanBeBuiltOn = arrayListOf("Land"); turnsToBuild = 3; techRequired = "Writing"
        }
        assertFalse(canBuild(modImprovement.name))
        enable(TerritoryRules.template())
        assertTrue(canBuild(modImprovement.name))
        human.tech.techsResearched.remove("Writing")
        assertFalse(canBuild(modImprovement.name))
        foreign.baseTerrain = "Desert"; foreign.setTerrainTransients(); foreign.setTerrainFeatures(listOf("Oasis"))
        enable(TileRules.oasis())
        assertFalse(canBuild("Farm"))
        assertTrue(canBuild("Academy"))
        foreign.setTerrainFeatures(emptyList())
        val worker = test.addUnit("Worker", human, foreign).apply { automated = true }
        foreign.setImprovementBasic("Ancient ruins")
        enable(TileRules.ruins().apply { workers = "all" })
        foreign.startWorkingOnImprovement(test.ruleset.tileImprovements.getValue("Farm"), human, worker)
        assertNull(foreign.improvementInProgress)
    }

    @Test
    fun majorNationsSupportAttitudeFriendshipPactAndDirectionalOpenBorders() {
        val major = test.addCiv()
        val city = test.addCity(major, test.getTile(-5, 0))
        val tile = test.getTile(-4, 0); city.expansion.takeOwnership(tile)
        human.diplomacyFunctions.makeCivilizationsMeet(major)
        val diplomacy = major.getDiplomacyManager(human)!!
        diplomacy.setModifier(DiplomaticModifiers.DeclarationOfFriendship, 50f)
        enable(TerritoryRules.template(true).apply { territoryOwners = "majorCivs" })
        assertTrue(canBuild("Farm", tile))
        test.gameInfo.quickTweaks!!.tileRules.clear()
        enable(TerritoryRules.template().apply { territoryOwners = "majorCivs" })
        assertFalse(canBuild("Farm", tile))
        diplomacy.setModifier(DiplomaticModifiers.DeclarationOfFriendship, 85f)
        assertTrue(canBuild("Farm", tile))
        for ((relationship, flag) in listOf("friendship" to DiplomacyFlags.DeclarationOfFriendship, "defensivePact" to DiplomacyFlags.DefensivePact)) {
            enable(TerritoryRules.template().apply { territoryOwners = "majorCivs"; this.relationship = relationship })
            assertFalse(canBuild("Farm", tile))
            diplomacy.setFlag(flag, 20)
            assertTrue(canBuild("Farm", tile))
        }
        enable(TerritoryRules.template().apply { territoryOwners = "majorCivs"; relationship = "openBorders" })
        assertFalse(canBuild("Farm", tile))
        diplomacy.hasOpenBorders = true
        assertFalse(canBuild("Farm", tile))
        human.getDiplomacyManager(major)!!.hasOpenBorders = true
        assertTrue(canBuild("Farm", tile))
    }

    @Test
    fun builderScopeCanBeExpandedWithoutGrantingUnrelatedTerritory() {
        val ai = test.addCiv()
        test.addCity(ai, test.getTile(-5, 0))
        ai.diplomacyFunctions.makeCivilizationsMeet(cityState)
        cityState.getDiplomacyManager(ai)!!.setInfluence(40f)
        for (tech in test.ruleset.technologies.keys) ai.tech.addTechnology(tech)
        enable(TerritoryRules.template(true))
        assertFalse(canBuild("Farm", foreign, ai))
        enable(TerritoryRules.template(true).apply { builders = "all" })
        assertTrue(canBuild("Farm", foreign, ai))
        assertFalse(canBuild("Farm", test.getTile(0, 1), ai))
    }

    @Test
    fun savePresetRoundtripAndRemovingLastAccessRuleCancelForeignWork() {
        val parameters = GameParameters().apply {
            numberOfCityStates = 1; players.clear()
            players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
        }
        val game = GameStarter.startNewGame(GameSetupInfo(parameters, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
        val player = game.getCurrentPlayerCivilization()
        val state = game.civilizations.first { it.isCityState }
        val location = state.units.getCivUnits().first().getTile().position
        val city = state.cities.firstOrNull() ?: state.addCity(location)
        val tile = city.getCenterTile().neighbors.first { !it.isCityCenter() && it.isLand }
        city.expansion.takeOwnership(tile)
        tile.setTerrainFeatures(emptyList()); tile.baseTerrain = "Grassland"; tile.setTerrainTransients()
        player.diplomacyFunctions.makeCivilizationsMeet(state)
        state.getDiplomacyManager(player)!!.setInfluence(65f)
        val worker = game.ruleset.units.getValue("Worker").newMapUnit(player)
        player.units.addUnit(worker); worker.putInTile(tile); worker.currentMovement = 2f
        game.quickTweaks = QuickTweaks().apply { TileRules.upsert(this, TerritoryRules.template()) }
        tile.startWorkingOnImprovement(game.ruleset.tileImprovements.getValue("Farm"), player, worker)
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
        assertEquals(1000007, loaded.version.number)
        assertEquals("allied", loaded.quickTweaks!!.tileRules.values.single().relationship)
        val preset = QuickTweaksCatalog.capture(loaded, "Territory test")
        assertNull(QuickTweaksCatalog.preview(loaded, preset).single().problem)
        val imported = QuickTweaksCatalog.applyEntries(loaded, preset.entries, true)
        assertEquals("cityStates", imported.tileRules.values.single().territoryOwners)
        imported.tileRules.values.single().relationship = "all"
        assertEquals("allied", loaded.quickTweaks!!.tileRules.values.single().relationship)
        val reset = QuickTweaksRules.candidate(json().toJson(loaded), QuickTweaks())
        val resetTile = reset.tileMap[tile.position]
        assertNull(resetTile.improvementInProgress)
        assertNull(resetTile.improvement)
        UncivFiles.gameInfoToString(reset)
        assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_NUMBER, reset.version.number)
    }
    @Test
    fun ordinaryForeignQueuesKeepNativeBehaviorWithNoEditsOrUnrelatedRules() {
        val worker = test.addUnit("Worker", human, foreign)
        for (rule in listOf<TileRule?>(null, TileRules.oasis(), TerritoryRules.template())) {
            test.gameInfo.quickTweaks = QuickTweaks()
            if (rule != null) enable(rule)
            foreign.setImprovementBasic(null)
            foreign.queueImprovement("Farm", 1) // Native job, e.g. ownership changed while it was underway.
            TerritoryRules.cancelInvalidForeignWork(test.gameInfo)
            assertEquals("Farm", foreign.improvementInProgress)
            assertTrue(foreign.doWorkerTurn(worker))
            assertEquals("Farm", foreign.improvement)
        }
    }

    @Test
    fun unattendedFeatureJobIsCancelledOnResetButOrdinaryJobIsKept() {
        enable(); influence(65f)
        val worker = test.addUnit("Worker", human, foreign)
        foreign.startWorkingOnImprovement(test.ruleset.tileImprovements.getValue("Farm"), human, worker)
        val cloned = foreign.clone(addUnits = false)
        worker.removeFromTile(); worker.putInTile(test.getTile(0, 1))
        val ordinary = test.getTile(4, 1)
        ordinary.queueImprovement("Farm", 1)
        test.gameInfo.quickTweaks!!.tileRules.clear()
        TerritoryRules.cancelInvalidForeignWork(test.gameInfo)
        assertNull(foreign.improvementInProgress)
        assertEquals("Farm", ordinary.improvementInProgress)
        assertFalse(cloned.doWorkerTurn(worker)) // Tile cloning preserves the job's borrowed-permission marker.
        assertNull(cloned.improvementInProgress)
    }

    @Test
    fun completedForeignImprovementAndOwnershipSurviveRuleReset() {
        enable(); influence(65f)
        val worker = test.addUnit("Worker", human, foreign)
        foreign.startWorkingOnImprovement(test.ruleset.tileImprovements.getValue("Farm"), human, worker)
        while (foreign.improvementInProgress != null) foreign.doWorkerTurn(worker)
        test.gameInfo.quickTweaks!!.tileRules.clear()
        TerritoryRules.cancelInvalidForeignWork(test.gameInfo)
        assertEquals("Farm", foreign.improvement)
        assertEquals(cityState, foreign.getOwner())
    }
}