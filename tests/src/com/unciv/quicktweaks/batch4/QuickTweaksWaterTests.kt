package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.city.City
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch2.AbilityRule
import com.unciv.quicktweaks.batch3.AccessRule
import com.unciv.quicktweaks.batch4.*
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksWaterTests {
    private lateinit var test: TestGame
    private lateinit var city: City
    @Before fun setup() {
        test = TestGame(); UncivGame.Current.files = UncivFiles(Gdx.files)
        test.makeHexagonalMap(8, "Grassland")
        city = test.addCity(test.addCiv(isPlayer = true), test.getTile(0, 0))
    }
    private fun enable(rule: WaterAccessRule = WaterAccessRule()) {
        (test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks = it }).waterAccess = rule
    }
    private fun sea(x: Int, y: Int, owner: City = city, terrain: String = "Coast") =
        test.setTileTerrainAndFeatures(test.getTile(x, y).position, terrain).also { owner.expansion.takeOwnership(it) }
    private fun unitReasons(name: String = "Trireme", target: City = city) =
        test.ruleset.units.getValue(name).getRejectionReasons(target.cityConstructions).map { it.type }.toSet()
    private fun buildingReasons(name: String = "Lighthouse", target: City = city) =
        test.ruleset.buildings.getValue(name).getRejectionReasons(target.cityConstructions).map { it.type }.toSet()

    @Test fun onlyOwnedNonLakeCityTilesGrantExtraAccessAndGeographyStaysNative() {
        assertFalse(city.isCoastal()); assertFalse(city.isNaval())
        val water = sea(3, 0, terrain = "Lakes")
        enable(); assertFalse(WaterAccess.allows(city, true)); assertFalse(WaterAccess.allows(city, false))
        test.setTileTerrain(water.position, "Coast")
        assertTrue(WaterAccess.allows(city, true)); assertTrue(WaterAccess.allows(city, false))
        assertFalse(city.isCoastal()); assertFalse(city.matchesFilter("Coastal"))
        val other = test.addCity(test.addCiv(), test.getTile(5, 0))
        other.expansion.takeOwnership(water)
        assertFalse(WaterAccess.allows(city, true))
        assertFalse(WaterAccess.allows(other, true)) // My nation stays personal.
        enable(WaterAccessRule().apply { scope = "all" })
        assertTrue(WaterAccess.allows(other, true)); assertFalse(WaterAccess.allows(city, true))
    }
    @Test fun unitAndBuildingChangesRemoveOnlyWaterAdjacencyRejections() {
        sea(3, 0)
        val unitsBefore = unitReasons(); val buildingsBefore = buildingReasons()
        val millBefore = buildingReasons("Water Mill")
        enable()
        assertEquals(unitsBefore - RejectionReasonType.WaterUnitsInCoastalCities, unitReasons())
        assertEquals(buildingsBefore - RejectionReasonType.MustBeNextToTile, buildingReasons())
        assertEquals(millBefore, buildingReasons("Water Mill"))
        assertTrue(RejectionReasonType.RequiresTech in unitReasons())
        city.civ.tech.addTechnology("Sailing")
        city.civ.tech.addTechnology("Optics")
        assertTrue(unitReasons().isEmpty()); assertTrue(buildingReasons().isEmpty())
    }
    @Test fun independentSwitchesAndResetRestoreFuturePermissions() {
        sea(3, 0)
        enable(WaterAccessRule().apply { units = false })
        assertTrue(RejectionReasonType.WaterUnitsInCoastalCities in unitReasons())
        assertFalse(RejectionReasonType.MustBeNextToTile in buildingReasons())
        enable(WaterAccessRule().apply { buildings = false })
        assertFalse(RejectionReasonType.WaterUnitsInCoastalCities in unitReasons())
        assertTrue(RejectionReasonType.MustBeNextToTile in buildingReasons())
        test.gameInfo.quickTweaks!!.waterAccess = null
        assertTrue(RejectionReasonType.WaterUnitsInCoastalCities in unitReasons())
        assertTrue(RejectionReasonType.MustBeNextToTile in buildingReasons())
    }
    @Test fun positiveCoastalAndAdjacencyConditionalsKeepOtherRequirements() {
        sea(3, 0); enable()
        val building = test.createBuilding("Only available <in [Coastal] cities> <after discovering [Writing]>")
        assertFalse(building.isBuildable(city.cityConstructions))
        city.civ.tech.addTechnology("Writing")
        assertTrue(building.isBuildable(city.cityConstructions))
        val adjacent = test.createBuilding("Only available <in tiles adjacent to [Coast] tiles>")
        val mountain = test.createBuilding("Must be next to [Mountain]")
        assertTrue(adjacent.isBuildable(city.cityConstructions)); assertFalse(mountain.isBuildable(city.cityConstructions))
        test.gameInfo.quickTweaks!!.waterAccess = null
        assertFalse(building.isBuildable(city.cityConstructions)); assertFalse(adjacent.isBuildable(city.cityConstructions))
    }
    @Test fun birthIsNearestThenCoordinatesSkipsOccupiedAndNeverUsesLakeOrForeignWater() {
        val first = sea(0, 2); val second = sea(2, 0); sea(3, 0); sea(0, 1, terrain = "Lakes")
        enable(); val ship = test.ruleset.units.getValue("Trireme")
        val count = city.civ.units.getCivUnitsSize()
        repeat(3) { assertEquals(first, WaterAccess.birthTile(city, ship)) }
        assertEquals(count, city.civ.units.getCivUnitsSize())
        val born = ship.construct(city.cityConstructions, null)!!
        assertEquals(first, born.getTile()); assertEquals(second, WaterAccess.birthTile(city, ship))
        val other = test.addCity(test.addCiv(), test.getTile(5, 0)); other.expansion.takeOwnership(second)
        assertEquals(test.getTile(3, 0), WaterAccess.birthTile(city, ship))
        test.gameInfo.quickTweaks!!.waterAccess = null
        assertTrue(city.civ.units.getCivUnits().any { it.id == born.id })
        assertNull(WaterAccess.birthTile(city, ship))
    }
    @Test fun blockedWaterDoesNotCreateGhostUnitsAndFreeAdmiralIsNotConsumed() {
        val water = sea(3, 0); enable()
        city.civ.units.placeUnitNearTile(water.position, "Work Boats")!!
        val manager = city.civ.greatPeople; manager.freeGreatPeople = 1
        val count = city.civ.units.getCivUnitsSize()
        assertNull(manager.chooseFreeGreatPerson("Great Admiral"))
        assertEquals(1, manager.freeGreatPeople); assertEquals(count, city.civ.units.getCivUnitsSize())
        water.civilianUnit!!.destroy()
        val admiral = manager.chooseFreeGreatPerson("Great Admiral")!!
        assertEquals(water, admiral.getTile()); assertEquals(0, manager.freeGreatPeople)
        // Civilian admirals can share a legal naval tile with a military ship.
        val ship = city.civ.units.addUnit("Trireme", city)!!
        assertEquals(water, ship.getTile())
    }
    @Test fun occupiedMilitarySlotFailsNormallyAndLandBirthsRemainNative() {
        val water = sea(3, 0); enable()
        val ship = city.civ.units.addUnit("Trireme", city)!!
        assertEquals(water, ship.getTile())
        val count = city.civ.units.getCivUnitsSize()
        assertNull(city.civ.units.addUnit("Trireme", city)); assertEquals(count, city.civ.units.getCivUnitsSize())
        val warrior = city.civ.units.addUnit("Warrior", city)!!
        assertTrue(warrior.getTile().isLand)
        assertTrue(warrior.getTile().aerialDistanceTo(city.getCenterTile()) <= 1)
    }
    @Test fun normalCoastalBirthAndRejectionsAreUnchanged() {
        val coastal = TestGame(); coastal.makeHexagonalMap(5, "Grassland")
        coastal.setTileTerrain(coastal.getTile(1, 0).position, "Coast")
        val port = coastal.addCity(coastal.addCiv(isPlayer = true), coastal.getTile(0, 0))
        assertTrue(port.isNaval())
        val before = coastal.ruleset.units.getValue("Trireme").getRejectionReasons(port.cityConstructions).map { it.type }.toSet()
        coastal.gameInfo.quickTweaks = QuickTweaks().apply { waterAccess = WaterAccessRule() }
        assertEquals(before, coastal.ruleset.units.getValue("Trireme").getRejectionReasons(port.cityConstructions).map { it.type }.toSet())
        assertEquals(port.getCenterTile(), port.civ.units.addUnit("Trireme", port)!!.getTile())
    }
    private fun campaign(params: GameParameters = GameParameters().apply {
        numberOfCityStates = 0; players.clear(); players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
    }) = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))

    @Test fun mixedPresetAllBatchesDeepCopySaveReloadAndResetUseOneSystem() {
        RulesetCache.loadRulesets(noMods = true)
        val original = campaign(); val base = original.ruleset.units.getValue("Warrior")
        val bundle = AbilityRule().apply { effects.add("[1] Movement") }
        val access = AccessRule().apply { targets.add("Hoplite") }
        val patch = QuickTweaks().apply {
            units["Warrior"] = UnitStatOverride().apply { sourceFingerprint = QuickTweaksRules.fingerprint(base); strength = base.strength + 1 }
            objects["Building/Granary"] = ObjectStatOverride().apply { values["Gold"] = 2.0 }
            TileRules.upsert(this, TileRules.oasis()); abilityRules[bundle.id] = bundle; accessRules[access.id] = access
            waterAccess = WaterAccessRule()
        }
        val edited = QuickTweaksRules.candidate(json().toJson(original), patch)
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(edited))
        assertEquals(1000010, loaded.version.number); assertTrue(loaded.quickTweaks!!.waterAccess!!.units)
        val preset = QuickTweaksCatalog.capture(loaded, "All batches")
        assertEquals(5, preset.formatVersion); assertEquals(6, preset.entries.size)
        val water = preset.entries.single { it.waterAccess != null }
        assertEquals("Owned-water access", QuickTweaksCatalog.category(water, QuickTweaksCatalog.baseline(original)))
        val copy = water.copy(); copy.waterAccess!!.scope = "all"; assertEquals("my", water.waterAccess!!.scope)
        val second = campaign(GameParameters().apply { numberOfCityStates = 0; players.clear(); players.add(Player("Greece", PlayerType.Human)); players.add(Player("Rome")) })
        assertTrue(QuickTweaksCatalog.preview(second, preset).all { it.problem == null })
        val reapplied = QuickTweaksRules.candidate(json().toJson(second), QuickTweaksCatalog.applyEntries(second, preset.entries, true))
        assertEquals("Greece", reapplied.getCurrentPlayerCivilization().civName)
        assertEquals(6, QuickTweaksCatalog.entries(reapplied).size)
        val resetOne = reapplied.quickTweaks!!.copy(); QuickTweaksCatalog.remove(resetOne, water)
        assertNull(resetOne.waterAccess); assertEquals(1, resetOne.abilityRules.size)
        val reset = QuickTweaksRules.candidate(json().toJson(reapplied), QuickTweaksCatalog.applyEntries(reapplied, emptyList(), true))
        UncivFiles.gameInfoToString(reset); assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION, reset.version)
        assertFalse(reset.quickTweaks!!.hasChanges())
        assertNotNull(QuickTweaksCatalog.validationError(second, QuickTweaksCatalog.baseline(second), water.copy().apply { waterAccess!!.scope = "bad" }))
    }
    @Test fun bothDownloadedModsUseTheirWaterTerrainBuildingsAndUnitsAndPresetRoundTrip() {
        RulesetCache.loadRulesets(noMods = true)
        val root = FileHandle("../../..").file().canonicalFile
        for (folder in listOf("DeCiv-Redux-7.4", "Fantasia-3.2")) {
            val jsons = FileHandle(root).child(folder).child("jsons")
            val sourceText = jsons.child("Buildings.json").readString()
            val source = Ruleset().apply { name = folder; load(jsons) }; RulesetCache[folder] = source
            try {
                var game = campaign(GameParameters().apply {
                    baseRuleset = folder; startingEra = source.eras.values.minBy { it.eraNumber }.name
                    speed = source.speeds.keys.first(); difficulty = source.difficulties.keys.first(); numberOfCityStates = 0; players.clear()
                    source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index, nation -> players.add(Player(nation.name, if (index == 0) PlayerType.Human else PlayerType.AI)) }
                })
                var civ = game.getCurrentPlayerCivilization()
                var settler = civ.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
                // A tiny isolated inland port; avoid touching any content definition.
                val center = settler.getTile()
                val land = game.ruleset.terrains.values.first { it.type == com.unciv.models.ruleset.tile.TerrainType.Land && !it.impassable }.name
                center.getTilesInDistance(2).forEach { it.baseTerrain = land; it.setTerrainFeatures(emptyList()); it.naturalWonder = null; it.setTerrainTransients() }
                game = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
                civ = game.getCurrentPlayerCivilization()
                settler = civ.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
                val port = civ.addCity(settler.getTile().position); settler.destroy()
                assertFalse(port.isNaval())
                val tile = port.getCenterTile().getTilesAtDistance(2).first { !it.isCityCenter() }
                tile.baseTerrain = game.ruleset.terrains.values.first { it.isCoast }.name; tile.setTerrainTransients(); port.expansion.takeOwnership(tile)
                val building = game.ruleset.buildings.values.first { it.uniqueObjects.any { unique -> unique.type == UniqueType.MustBeNextTo && WaterAccess.waterFilter(unique.params[0], game.ruleset) } }
                val before = building.getRejectionReasons(port.cityConstructions).map { it.type }.toSet()
                assertTrue(RejectionReasonType.MustBeNextToTile in before)
                game.quickTweaks = QuickTweaks().apply { waterAccess = WaterAccessRule() }
                assertEquals(before - RejectionReasonType.MustBeNextToTile, building.getRejectionReasons(port.cityConstructions).map { it.type }.toSet())
                val ship = game.ruleset.units.values.first { it.isWaterUnit && it.isMilitary && it.uniqueTo == null }
                assertEquals(tile, civ.units.addUnit(ship, port)!!.getTile())
                val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
                assertTrue(loaded.quickTweaks!!.waterAccess!!.units)
                assertTrue(QuickTweaksCatalog.preview(loaded, QuickTweaksCatalog.capture(loaded, "Water" + folder)).all { it.problem == null })
                assertEquals(sourceText, jsons.child("Buildings.json").readString())
            } finally { RulesetCache.remove(folder) }
        }
    }
}