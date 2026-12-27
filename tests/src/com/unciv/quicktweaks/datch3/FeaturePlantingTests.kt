package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.mapunit.UnitTurnManager
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.logic.map.tile.Tile
import com.unciv.models.UnitActionType
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSettings
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.testing.BaseTestRunner
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActions
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class FeaturePlantingTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.clear()
        RulesetCache.loadRulesets(noMods = true)
    }

    private fun enable(game: GameInfo, configure: TileRule.() -> Unit = {}) {
        val tweaks = game.quickTweaks ?: QuickTweaks().also { game.quickTweaks = it }
        val rule = FeaturePlanting.template(game.ruleset).apply(configure)
        assertNull(TileRules.validationError(rule, game.ruleset))
        TileRules.upsert(tweaks, rule)
    }

    private fun homeTile(game: GameInfo): Tile =
        game.getCurrentPlayerCivilization().cities.first().getTiles().first {
            !it.isCityCenter() && it.improvement == null
        }

    private fun worker(game: GameInfo, tile: Tile, name: String = "Worker"): MapUnit =
        game.getCurrentPlayerCivilization().units.placeUnitNearTile(tile.position, name)!!.also {
            assertSame(tile, it.currentTile)
            assertTrue(it.hasMovement())
        }

    @Test fun nativeWorkerActionsRespectExistingFeaturesAndKeepCompatibleContents() {
        val game = DeploymentFixtures.create()
        val tile = homeTile(game)
        tile.setBaseTerrain(game.ruleset.terrains.getValue("Grassland"))
        tile.setTerrainFeatures(listOf("Hill"))
        tile.setImprovementBasic("Fort")
        tile.setRoadStatus(RoadStatus.Road, game.getCurrentPlayerCivilization())
        tile.setTileResource(game.ruleset.tileResources.getValue("Iron"), majorDeposit = false)
        val amount = tile.resourceAmount
        val worker = worker(game, tile)
        assertFalse(UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .any { it.title == "Plant Forest" })
        enable(game)
        val plant = UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .single { it.title == "Plant Forest" }
        plant.action!!.invoke()
        assertEquals(0f, worker.currentMovement, 0f)
        assertEquals(listOf("Hill", "Forest"), tile.terrainFeatures)
        assertEquals("Iron", tile.resource)
        assertEquals(amount, tile.resourceAmount)
        assertEquals("Fort", tile.improvement)
        assertEquals(RoadStatus.Road, tile.roadStatus)
        assertSame(worker, tile.civilianUnit)
        assertFalse(UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .any { it.title == "Plant Forest" })
        val loaded = DeploymentFixtures.reload(game).tileMap[tile.position]
        assertEquals(tile.terrainFeatures, loaded.terrainFeatures)
        assertEquals(tile.improvement, loaded.improvement)
        assertEquals(tile.roadStatus, loaded.roadStatus)
        assertEquals(tile.resourceAmount, loaded.resourceAmount)
    }

    @Test fun blockedStaleAndAutomatedOrdersDoNotSpendMovement() {
        val game = DeploymentFixtures.create()
        val tile = homeTile(game)
        tile.setBaseTerrain(game.ruleset.terrains.getValue("Grassland"))
        val worker = worker(game, tile)
        enable(game)
        val movement = worker.currentMovement
        val stale = UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .single { it.title == "Plant Jungle" }
        tile.setImprovementBasic("Farm")
        stale.action!!.invoke()
        assertTrue(tile.terrainFeatures.isEmpty())
        assertEquals("Farm", tile.improvement)
        assertFalse(UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .any { it.title == "Plant Forest" })
        tile.setImprovementBasic(null)
        tile.queueImprovement("Farm", 2)
        assertFalse(TerrainWork.start(FeaturePlanting.ID, worker, tile, "Forest"))
        assertEquals("Farm", tile.improvementInProgress)
        tile.stopWorkingOnImprovement()
        worker.automated = true
        assertFalse(TerrainWork.start(FeaturePlanting.ID, worker, tile, "Forest"))
        worker.automated = false
        assertFalse(TerrainWork.start(FeaturePlanting.ID, worker, tile.neighbors.first(), "Forest"))
        assertEquals(movement, worker.currentMovement, 0f)
        assertTrue(TerrainWork.start(FeaturePlanting.ID, worker, tile, "Jungle"))
        assertEquals(listOf("Jungle"), tile.terrainFeatures)
        assertEquals(0f, worker.currentMovement, 0f)
    }

    @Test fun mixedPresetRestoresNamedUnitRuleAndResetKeepsPlantedFeature() {
        val game = DeploymentFixtures.demo()
        val tile = homeTile(game)
        tile.setBaseTerrain(game.ruleset.terrains.getValue("Grassland"))
        val civ = game.getCurrentPlayerCivilization()
        val warrior = civ.units.placeUnitNearTile(tile.position, "Warrior")!!
        val worker = worker(game, tile)
        enable(game) {
            allowed = arrayListOf("Marsh")
            unitTarget = "unit:Warrior"
        }
        val preset = QuickTweaksCatalog.capture(game, "Planting and movement")
        assertEquals(21, preset.formatVersion)
        assertEquals(2, preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        assertFalse(UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .any { it.title == "Plant Forest" })
        assertTrue(TerrainWork.start(FeaturePlanting.ID, warrior, tile, "Marsh"))

        val reset = DeploymentFixtures.apply(game, QuickTweaks())
        val restored = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        val loaded = DeploymentFixtures.reload(restored)
        assertEquals(1000026, loaded.version.number)
        assertEquals(listOf("Marsh"), loaded.tileMap[tile.position].terrainFeatures)
        assertEquals("unit:Warrior", loaded.quickTweaks!!.tileRules.getValue("plant-features").unitTarget)
        assertEquals(3, loaded.ruleset.units.getValue("Warrior").movement)
    }

    @Test fun timedOrderCountsWorkerTurnsSurvivesReloadAndCanBeCancelled() {
        val game = DeploymentFixtures.create()
        val tile = homeTile(game)
        tile.setBaseTerrain(game.ruleset.terrains.getValue("Grassland"))
        val worker = worker(game, tile)
        enable(game) { workTurns = 3 }
        val start = UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .single { it.title == "Plant Forest (3 turns)" }
        start.action!!.invoke()
        assertFalse(worker.isIdle())
        assertEquals(3, worker.terrainWork!!.turnsLeft)
        UnitTurnManager(worker).endTurn()
        assertEquals(2, worker.terrainWork!!.turnsLeft)
        assertTrue(tile.terrainFeatures.isEmpty())

        val loaded = DeploymentFixtures.reload(game)
        val resumed = loaded.tileMap[tile.position].civilianUnit!!
        assertEquals(1000027, loaded.version.number)
        assertEquals(2, resumed.terrainWork!!.turnsLeft)
        assertEquals(3, loaded.quickTweaks!!.tileRules.getValue(FeaturePlanting.ID).workTurns)
        val reset = DeploymentFixtures.apply(loaded, QuickTweaks())
        assertNull(reset.tileMap[tile.position].civilianUnit!!.terrainWork)

        resumed.currentMovement = 2f
        UnitTurnManager(resumed).endTurn()
        assertEquals(1, resumed.terrainWork!!.turnsLeft)
        assertTrue(resumed.currentTile.terrainFeatures.isEmpty())
        resumed.currentMovement = 2f
        UnitTurnManager(resumed).endTurn()
        assertNull(resumed.terrainWork)
        assertEquals(listOf("Forest"), resumed.currentTile.terrainFeatures)
        assertFalse(resumed.hasMovement())

        val cancelled = UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
            .single { it.title == "Cancel terrain work (2 turns left)" }
        cancelled.action!!.invoke()
        worker.currentMovement = 2f
        UnitTurnManager(worker).endTurn()
        assertNull(worker.terrainWork)
        assertTrue(tile.terrainFeatures.isEmpty())

        start.action!!.invoke()
        val next = tile.neighbors.first { !it.isCityCenter() && it.isLand }
        worker.movement.moveToTile(next)
        assertSame(next, worker.currentTile)
        assertNull(worker.terrainWork)
    }

    @Test fun baseTerrainChangesPreserveTileContentsAndPresetTime() {
        val game = DeploymentFixtures.demo()
        val tile = homeTile(game)
        tile.setBaseTerrain(game.ruleset.terrains.getValue("Grassland"))
        tile.addTerrainFeature("Forest")
        tile.setImprovementBasic("Fort")
        tile.setRoadStatus(RoadStatus.Road, game.getCurrentPlayerCivilization())
        val worker = worker(game, tile)
        enable(game) { workTurns = 2 }
        TileRules.upsert(game.quickTweaks!!, TerrainConversion.template(game.ruleset).apply {
            allowed.add("Desert")
        })
        val order = UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique).toList()
        assertFalse(order.any { it.title == "Change to Desert" }) // Forest needs a compatible base.
        order.single { it.title == "Change to Plains" }.action!!.invoke()
        assertEquals("Plains", tile.baseTerrain)
        assertEquals(listOf("Forest"), tile.terrainFeatures)
        assertEquals("Fort", tile.improvement)
        assertEquals(RoadStatus.Road, tile.roadStatus)
        assertSame(worker, tile.civilianUnit)
        assertFalse(worker.hasMovement())

        val preset = QuickTweaksCatalog.capture(game, "Terrain and movement")
        assertEquals(22, preset.formatVersion)
        assertEquals(3, preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        val reset = DeploymentFixtures.apply(game, QuickTweaks())
        assertEquals("Plains", reset.tileMap[tile.position].baseTerrain)
        val restored = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        val loaded = DeploymentFixtures.reload(restored)
        assertEquals("Plains", loaded.tileMap[tile.position].baseTerrain)
        assertEquals(2, loaded.quickTweaks!!.tileRules.getValue(FeaturePlanting.ID).workTurns)
        assertTrue(TerrainConversion.ID in loaded.quickTweaks!!.tileRules)
        assertEquals(3, loaded.ruleset.units.getValue("Warrior").movement)
    }

    @Test fun deCivWorkersCanAddSwamp() =
        modCompatibility("DeCiv-Redux-7.4", "Swamp", "Wasteland")

    @Test fun fantasiaWorkersCanAddManEatingTreeWithRequiredNeighbor() =
        modCompatibility("Fantasia-3.2", "Man-eating tree", "Plains", needsForest = true)

    private fun modCompatibility(folder: String, feature: String, base: String, needsForest: Boolean = false) {
        val root = FileHandle(System.getProperty("quickTweaks.projectRoot"))
        val source = Ruleset().apply { name = folder; load(root.child(folder).child("jsons")) }
        RulesetCache[folder] = source
        try {
            val params = GameParameters().apply {
                baseRuleset = folder
                startingEra = source.eras.values.minBy { it.eraNumber }.name
                speed = source.speeds.keys.first()
                difficulty = source.difficulties.keys.first()
                numberOfCityStates = 0
                players.clear()
                source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index, nation ->
                    players.add(Player(nation.name, if (index == 0) PlayerType.Human else PlayerType.AI))
                }
            }
            val game = DeploymentFixtures.create(params)
            val tile = homeTile(game)
            tile.setBaseTerrain(game.ruleset.terrains.getValue(base))
            val type = game.ruleset.units.values.first {
                it.isLandUnit && it.isCivilian() && it.movement > 0 &&
                    it.uniqueObjects.any { unique -> unique.type == UniqueType.BuildImprovements }
            }
            val worker = worker(game, tile, type.name)
            assertTrue(feature in FeaturePlanting.features(game.ruleset))
            enable(game) { allowed = arrayListOf(feature) }
            if (needsForest) {
                assertFalse(TerrainWork.start(FeaturePlanting.ID, worker, tile, feature))
                assertTrue(worker.hasMovement())
                val adjacent = tile.neighbors.first { !it.isCityCenter() && it.improvement == null }
                adjacent.setBaseTerrain(game.ruleset.terrains.getValue("Plains"))
                adjacent.addTerrainFeature("Forest")
            }
            val original = source.terrains.getValue(feature).uniques.toList()
            UnitActions.getUnitActions(worker, UnitActionType.TriggerUnique)
                .single { it.title == FeaturePlanting.title(feature) }.action!!.invoke()
            assertEquals(listOf(feature), tile.terrainFeatures)
            val loaded = DeploymentFixtures.reload(game)
            assertEquals(listOf(feature), loaded.tileMap[tile.position].terrainFeatures)
            assertEquals(original, source.terrains.getValue(feature).uniques)
            assertEquals(0f, loaded.tileMap[tile.position].civilianUnit!!.currentMovement, 0f)

            val destination = if (needsForest) "Grassland" else "Badlands"
            val change = TerrainConversion.template(game.ruleset).apply { allowed = arrayListOf(destination) }
            assertNull(TileRules.validationError(change, game.ruleset))
            TileRules.upsert(game.quickTweaks!!, change)
            val conversionTile = tile.neighbors.first {
                it.getOwner() == worker.civ && !it.isCityCenter() && it.improvement == null && it.terrainFeatures.isEmpty()
            }
            conversionTile.setBaseTerrain(game.ruleset.terrains.getValue(base))
            val builder = worker(game, conversionTile, type.name)
            assertTrue(TerrainWork.start(TerrainConversion.ID, builder, conversionTile, destination))
            assertEquals(destination, conversionTile.baseTerrain)
            if (needsForest) {
                val water = conversionTile.neighbors.first { !it.isCityCenter() && it.getUnits().none() }
                worker.civ.cities.first().expansion.takeOwnership(water)
                water.setBaseTerrain(game.ruleset.terrains.getValue("Ocean"))
                worker.civ.tech.addTechnology("Astronomy", false)
                val boat = worker(game, water, "Work Boats")
                change.allowed = arrayListOf("Canal", "Ocean")
                change.workTurns = 1
                assertNull(TileRules.validationError(change, game.ruleset))
                TileRules.upsert(game.quickTweaks!!, change)
                assertFalse(TerrainWork.start(TerrainConversion.ID, boat, water, "Coast"))
                assertTrue(TerrainWork.start(TerrainConversion.ID, boat, water, "Canal"))
                UnitTurnManager(boat).endTurn()
                assertEquals("Canal", water.baseTerrain)
                assertTrue(water.isWater && water.isOcean)
                assertSame(boat, water.civilianUnit)
                assertEquals("Canal", DeploymentFixtures.reload(game).tileMap[water.position].baseTerrain)
            }
        } finally {
            RulesetCache.remove(folder)
        }
    }
}
