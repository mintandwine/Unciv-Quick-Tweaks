package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.mapunit.UnitTurnManager
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSettings
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class ShorelineWorkTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.clear()
        RulesetCache.loadRulesets(noMods = true)
    }

    @Test fun floodOpensTheShipRouteAndReclamationPausesForOccupantsAfterReload() {
        val fixture = ShorelineFixture()
        val game = fixture.demo()
        val player = fixture.player
        val worker = player.units.getCivUnits().first { it.name == "Worker" }
        val boat = player.units.getCivUnits().first { it.name == "Work Boats" }
        val ship = player.units.getCivUnits().first { it.name == "Trireme" }
        val target = fixture.target
        assertFalse(fixture.city.isCoastal())
        assertFalse(ship.movement.canMoveTo(target))
        assertFalse(TerrainWork.start(ShorelineWork.ID, worker, fixture.center, "Coast"))
        assertTrue(TerrainWork.start(ShorelineWork.ID, worker, target, "Coast"))
        assertEquals(fixture.staging.position, worker.currentTile.position)
        assertTrue(fixture.city.isCoastal())
        assertTrue(ship.movement.canMoveTo(target))
        assertEquals(-1, target.getContinent())
        assertTrue(target.terrainFeatures.isEmpty())
        assertNull(target.improvement)
        assertEquals(RoadStatus.None, target.roadStatus)
        assertNotEquals("Deer", target.resource)
        assertTrue(TerrainWork.start(ShorelineWork.ID, boat, target, "Grassland"))
        val restored = DeploymentFixtures.reload(game)
        val water = restored.tileMap[target.position]
        val loadedBoat = restored.tileMap[fixture.firstWater.position].civilianUnit!!
        val loadedShip = restored.tileMap[fixture.secondWater.position].militaryUnit!!
        assertEquals(target.position, loadedBoat.terrainWork?.target)
        loadedShip.movement.moveToTile(water)
        assertSame(water, loadedShip.currentTile)
        UnitTurnManager(loadedBoat).endTurn()
        assertEquals(2, loadedBoat.terrainWork?.turnsLeft)
        loadedShip.destroy()
        UnitTurnManager(loadedBoat).endTurn()
        assertEquals(1, loadedBoat.terrainWork?.turnsLeft)
        loadedBoat.currentMovement = 2f
        UnitTurnManager(loadedBoat).endTurn()
        assertNull(loadedBoat.terrainWork)
        assertEquals("Grassland", water.baseTerrain)
        assertEquals(fixture.firstWater.position, loadedBoat.currentTile.position)
        assertFalse(restored.getCurrentPlayerCivilization().cities.first().isCoastal())
        assertTrue(water.getContinent() >= 0)
        assertNotNull(water.tileResource)
        assertTrue(water.tileResource!!.generatesNaturallyOn(water))
    }

    @Test fun reclaimCannotCutTheLastWaterExitFromTheCity() {
        val fixture = ShorelineFixture()
        val player = fixture.player
        val rules = fixture.game.quickTweaks!!
        val rule = rules.tileRules.getValue(ShorelineWork.ID)
        rule.workTurns = 0
        rule.reclaimTurns = 0
        val worker = fixture.spawn(fixture.staging, "Worker")
        assertTrue(TerrainWork.start(rule.id, worker, fixture.target, "Coast"))
        val ship = fixture.spawn(fixture.center, "Trireme")
        worker.currentMovement = 2f
        assertFalse(TerrainWork.start(rule.id, worker, fixture.target, "Grassland"))
        assertTrue(worker.hasMovement())
        assertTrue(fixture.target.isWater)
        ship.destroy()
        assertTrue(TerrainWork.start(rule.id, worker, fixture.target, "Grassland"))
    }

    @Test fun stageSpecificTimesUseNormalPolicyAndWonderConstructionBonuses() {
        val fixture = ShorelineFixture(DeploymentFixtures.create(GameParameters().apply {
            speed = "Standard"
            numberOfCityStates = 0
            players.clear()
            players.add(Player("Rome", PlayerType.Human))
            players.add(Player("Greece", PlayerType.AI))
        }))
        val game = fixture.game
        val worker = fixture.spawn(fixture.staging, "Worker")
        val boat = fixture.spawn(fixture.firstWater, "Work Boats")
        val shoreline = game.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
        shoreline.workTurns = 10
        shoreline.reclaimTurns = 3
        shoreline.workTimes["Ocean"] = 8
        assertEquals(10, TerrainWork.workTurns(shoreline, worker, fixture.target, "Coast"))
        fixture.player.policies.adopt(game.ruleset.policies.getValue("Citizenship"), branchCompletion = true)
        assertEquals(8, TerrainWork.workTurns(shoreline, worker, fixture.target, "Coast"))
        fixture.city.cityConstructions.addBuilding("The Pyramids")
        assertEquals(7, TerrainWork.workTurns(shoreline, worker, fixture.target, "Coast"))
        val vegetation = FeaturePlanting.template(game.ruleset).apply {
            workTurns = 3
            workTimes["Forest"] = 6
        }
        val conversion = TerrainConversion.template(game.ruleset).apply {
            workTurns = 3
            workTimes["Plains"] = 9
        }
        TileRules.upsert(game.quickTweaks!!, vegetation)
        TileRules.upsert(game.quickTweaks!!, conversion)
        assertEquals(4, TerrainWork.workTurns(vegetation, worker, fixture.staging, "Forest"))
        assertEquals(2, TerrainWork.workTurns(vegetation, worker, fixture.staging, "Jungle"))
        assertEquals(6, TerrainWork.workTurns(conversion, worker, fixture.staging, "Plains"))
        assertEquals(2, TerrainWork.workTurns(shoreline, boat, fixture.secondWater, "Grassland"))
        fixture.secondWater.setBaseTerrain(game.ruleset.terrains.getValue("Ocean"))
        assertEquals(5, TerrainWork.workTurns(shoreline, boat, fixture.secondWater, "Grassland"))
        val preset = QuickTweaksCatalog.capture(game, "Terrain test")
        assertEquals(23, preset.formatVersion)
        assertTrue(QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        val reset = DeploymentFixtures.apply(game, QuickTweaks())
        val restored = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        assertEquals(8, restored.quickTweaks!!.tileRules.getValue(ShorelineWork.ID).workTimes["Ocean"])
        assertEquals(6, restored.quickTweaks!!.tileRules.getValue(FeaturePlanting.ID).workTimes["Forest"])
    }

    @Test fun inlandFloodAndPromotionPerkRoundTrip() {
        val fixture = ShorelineFixture()
        val game = fixture.game
        val soldier = fixture.spawn(fixture.staging, "Warrior")
        val worker = fixture.spawn(fixture.staging, "Worker")
        val inland = fixture.staging.neighbors.first { tile ->
            tile.isLand && !tile.isCityCenter() && tile.getOwner() == fixture.player && tile.neighbors.none { it.isWater }
        }
        val rule = game.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
        rule.workTurns = 0
        rule.workPromotion = "Shock I"
        assertTrue("Coast" in TerrainWork.choices(rule, worker, inland))
        assertFalse("Coast" in TerrainWork.choices(rule, soldier, inland))
        soldier.promotions.addPromotion("Shock I", isFree = true)
        assertTrue("Coast" in TerrainWork.choices(rule, soldier, inland))

        rule.unitTarget = "@promotionHolders"
        assertFalse("Coast" in TerrainWork.choices(rule, worker, inland))
        TileRules.upsert(game.quickTweaks!!, FeaturePlanting.template(game.ruleset))
        val preset = QuickTweaksCatalog.capture(game, "Terrain perks")
        assertEquals(24, preset.formatVersion)
        assertTrue(QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        val reset = DeploymentFixtures.apply(game, QuickTweaks())
        val restored = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        val loaded = DeploymentFixtures.reload(restored)
        assertEquals(1000029, loaded.version.number)
        val restoredRule = loaded.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
        assertEquals("Shock I", restoredRule.workPromotion)
        val promoted = loaded.tileMap[fixture.staging.position].militaryUnit!!
        val target = loaded.tileMap[inland.position]
        assertTrue(TerrainWork.start(ShorelineWork.ID, promoted, target, "Coast"))
        assertEquals("Coast", target.baseTerrain)
        assertEquals(fixture.staging.position, promoted.currentTile.position)
    }

    @Test fun conditionsFollowTheNationAndTargetThroughReloadAndPresets() {
        val fixture = ShorelineFixture()
        val game = fixture.game
        val worker = fixture.spawn(fixture.staging, "Worker")
        val inland = fixture.staging.neighbors.first { tile ->
            tile.isLand && !tile.isCityCenter() && tile.getOwner() == fixture.player && tile.neighbors.none { it.isWater }
        }
        val rule = game.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
        rule.workTechnology = "Mining"
        rule.workAdjacent = "Coast"
        rule.workTurns = 2
        assertEquals("Requires Technology: Mining.", TerrainWork.startProblem(rule, worker, fixture.target, "Coast"))
        fixture.player.tech.addTechnology("Mining", false)
        assertTrue("Coast" in TerrainWork.choices(rule, worker, fixture.target))
        assertFalse("Coast" in TerrainWork.choices(rule, worker, inland))
        assertNotNull(TileRules.validationError(rule.copy().apply { workTechnology = "Missing tech" }, game.ruleset))
        assertNotNull(TileRules.validationError(rule.copy().apply { workAdjacent = "Missing terrain" }, game.ruleset))

        TileRules.upsert(game.quickTweaks!!, FeaturePlanting.template(game.ruleset))
        val preset = QuickTweaksCatalog.capture(game, "Terrain conditions")
        assertEquals(25, preset.formatVersion)
        assertTrue(QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        val reset = DeploymentFixtures.apply(game, QuickTweaks())
        assertTrue(reset.quickTweaks?.tileRules.isNullOrEmpty())
        val restored = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        val loaded = DeploymentFixtures.reload(restored)
        assertEquals(1000030, loaded.version.number)
        val restoredRule = loaded.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
        assertEquals("Mining", restoredRule.workTechnology)
        assertEquals("Coast", restoredRule.workAdjacent)
        val builder = loaded.tileMap[fixture.staging.position].civilianUnit!!
        val target = loaded.tileMap[fixture.target.position]
        assertTrue(TerrainWork.start(ShorelineWork.ID, builder, target, "Coast"))
        for (neighbor in target.neighbors.filter { it.baseTerrain == "Coast" }.toList())
            neighbor.setBaseTerrain(loaded.ruleset.terrains.getValue("Ocean"))
        TerrainWork.workTurn(builder)
        assertNull(builder.terrainWork)
        assertTrue(target.isLand)
    }

    @Test fun floodAndReclaimWithInstalledRulesets() {
        val root = FileHandle(System.getProperty("quickTweaks.projectRoot")).child("QuickTweaks").child("mods")
        for (folder in listOf("DeCiv-Redux-7.4", "Fantasia-3.2")) {
            val source = Ruleset().apply { name = folder; load(root.child(folder).child("jsons")) }
            RulesetCache[folder] = source
            try {
                val game = DeploymentFixtures.create(GameParameters().apply {
                    baseRuleset = folder
                    startingEra = source.eras.values.minBy { it.eraNumber }.name
                    speed = source.speeds.keys.first()
                    difficulty = source.difficulties.keys.first()
                    numberOfCityStates = 0
                    players.clear()
                    source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index, nation ->
                        players.add(Player(nation.name, if (index == 0) PlayerType.Human else PlayerType.AI))
                    }
                })
                val fixture = ShorelineFixture(game)
                val rule = game.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
                rule.workTurns = 0
                rule.reclaimTurns = 0
                val land = rule.allowed.first { game.ruleset.terrains.getValue(it).type.name == "Land" }
                assertNull(TileRules.validationError(rule, game.ruleset))
                val worker = fixture.spawn(fixture.staging, "Worker")
                val required = game.ruleset.technologies.values.first {
                    !it.isContinuallyResearchable() && !fixture.player.tech.isResearched(it.name)
                }.name
                rule.workTechnology = required
                rule.workAdjacent = "Coast"
                assertNull(TileRules.validationError(rule, game.ruleset))
                assertFalse(folder, TerrainWork.start(rule.id, worker, fixture.target, "Coast"))
                fixture.player.tech.addTechnology(required, false)
                assertTrue(folder, TerrainWork.start(rule.id, worker, fixture.target, "Coast"))
                worker.currentMovement = 2f
                assertTrue(folder, TerrainWork.start(rule.id, worker, fixture.target, land))
                assertEquals(land, DeploymentFixtures.reload(game).tileMap[fixture.target.position].baseTerrain)
            } finally {
                RulesetCache.remove(folder)
            }
        }
    }
}
