package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.UncivShowableException
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSettings
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.city.CityDeploymentOrder
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.datch1.navalslot.NavalSlotRule
import com.unciv.quicktweaks.datch2.Deployment
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch2.DeploymentRule
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class CanalPassageTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.clear()
        RulesetCache.loadRulesets(noMods = true)
    }

    private fun player(game: GameInfo) = game.getCurrentPlayerCivilization()
    private fun enemy(game: GameInfo) = game.civilizations.first { it.isMajorCiv() && !it.isHuman() }
    private fun fort(game: GameInfo) = player(game).cities.first().getTiles().first { it.improvement == "Fort" }
    private fun coast(tile: Tile) {
        tile.baseTerrain = tile.ruleset.terrains.values.first { it.isCoast }.name
        tile.setTerrainTransients()
    }

    private fun enable(game: GameInfo, improvements: List<String> = listOf("Fort"), all: Boolean = false, stack: Boolean = false): GameInfo {
        val tweaks = game.quickTweaks?.copy() ?: QuickTweaks()
        TileRules.upsert(tweaks, CanalPassage.template(game.ruleset).apply {
            allowed = ArrayList(improvements)
            if (all) builders = "all"
        })
        if (stack) tweaks.navalSlot = NavalSlotRule().apply {
            area = "cityWater"
            scope = if (all) "all" else "my"
        }
        return DeploymentFixtures.apply(game, tweaks)
    }

    private fun waterEnds(canal: Tile): Pair<Tile, Tile> {
        val neighbors = canal.neighbors.filter { !it.isCityCenter() }
        val start = neighbors.first { from -> neighbors.any { it.aerialDistanceTo(from) == 2 } }
        val end = neighbors.first { it.aerialDistanceTo(start) == 2 }
        coast(start)
        coast(end)
        return start to end
    }

    private fun shipAt(game: GameInfo, tile: Tile): MapUnit =
        player(game).units.placeUnitNearTile(tile.position, "Trireme")!!.also {
            assertEquals(tile, it.currentTile)
        }

    @Test fun bothPathfindersUseTheCanalAndRefreshAfterPillageRepairAndReplacement() {
        val game = enable(DeploymentFixtures.create())
        val canal = fort(game)
        val (start, end) = waterEnds(canal)
        val civ = player(game)
        for (tile in game.tileMap.values) tile.setExplored(civ, true)
        val ship = shipAt(game, start)

        for (aStar in listOf(false, true)) {
            UncivGame.Current.settings.useAStarPathfinding = aStar
            assertTrue(ship.movement.canReach(end))
            canal.setPillaged()
            assertFalse(ship.movement.canMoveTo(canal))
            assertFalse(ship.movement.canReach(end))
            canal.setRepaired()
            assertTrue(ship.movement.canReach(end))
            canal.setImprovement("Farm")
            assertFalse(ship.movement.canReach(end))
            canal.setImprovement("Fort")
        }

        ship.movement.moveToTile(end)
        assertEquals(end, ship.currentTile)
        assertTrue(canal.isLand)
        assertEquals("Fort", canal.improvement)
    }

    @Test fun scopeBordersAndImpassableTerrainStillApply() {
        var game = enable(DeploymentFixtures.create())
        var canal = fort(game)
        val position = canal.position
        val (start, _) = waterEnds(canal)
        val humanShip = shipAt(game, start)
        val foreign = enemy(game)
        foreign.cities.first().expansion.takeOwnership(canal)
        player(game).diplomacyFunctions.makeCivilizationsMeet(foreign)
        assertEquals(
            "CannotEnterForeignLand",
            humanShip.movement.cannotPassThroughReason(canal)?.name
        )

        val foreignSea = foreign.cities.first().getCenterTile().neighbors.first { it != canal && !it.isCityCenter() }
        coast(foreignSea)
        val ship = foreign.units.placeUnitNearTile(foreignSea.position, "Trireme")!!
        assertFalse(ship.movement.canMoveTo(canal))
        game = enable(game, all = true)
        canal = game.tileMap[position]
        val aiShip = enemy(game).units.getUnitById(ship.id)!!
        assertTrue(aiShip.movement.canMoveTo(canal))
        val aiFort = enemy(game).cities.first().getTiles().first { it.improvement == "Fort" && it != canal }
        val (aiStart, aiEnd) = waterEnds(aiFort)
        for (tile in game.tileMap.values) tile.setExplored(enemy(game), true)
        val aiRouteShip = enemy(game).units.placeUnitNearTile(aiStart.position, "Trireme")!!
        assertEquals(aiStart, aiRouteShip.currentTile)
        assertTrue(aiRouteShip.movement.canReach(aiEnd))
        aiRouteShip.movement.headTowards(aiEnd)
        assertEquals(aiEnd, aiRouteShip.currentTile)

        canal.baseTerrain = "Mountain"
        canal.setTerrainTransients()
        assertFalse(CanalPassage.allows(canal, enemy(game)))
        assertFalse(aiShip.movement.canMoveTo(canal))
    }

    @Test fun closedCanalStackReloadsAndCanLeaveWithoutCreatingNewCapacity() {
        val game = enable(DeploymentFixtures.create(), stack = true)
        val canal = fort(game)
        val (start, end) = waterEnds(canal)
        val land = player(game).units.placeUnitNearTile(canal.position, "Warrior")!!
        val ship = shipAt(game, start)
        ship.movement.moveToTile(canal)
        assertSame(land, canal.militaryUnit)
        assertSame(ship, (Battle.getMapCombatantOfTile(canal) as MapUnitCombatant).unit)

        val shipId = ship.id
        val before = json().toJson(game)
        val removal = game.quickTweaks!!.copy().apply { tileRules.clear() }
        try {
            DeploymentFixtures.apply(game, removal)
            fail("Move the ship before removing its canal rule")
        } catch (ex: UncivShowableException) {
            assertTrue(ex.message!!.contains("Move the ship"))
        }
        assertEquals(before, json().toJson(game))

        canal.setPillaged()
        val loaded = DeploymentFixtures.reload(game)
        val oldTile = loaded.tileMap[canal.position]
        assertEquals(shipId, oldTile.extraNavalUnit!!.id)
        val loadedShip = player(loaded).units.getUnitById(shipId)!!
        val otherShip = shipAt(loaded, loaded.tileMap[start.position])
        assertFalse(otherShip.movement.canMoveTo(oldTile))
        loadedShip.movement.moveToTile(loaded.tileMap[end.position])
        assertEquals(end.position, loadedShip.currentTile.position)
        assertEquals(land.id, oldTile.militaryUnit!!.id)
        assertNull(oldTile.extraNavalUnit)
        val reset = DeploymentFixtures.apply(loaded, removal)
        assertEquals(end.position, player(reset).units.getUnitById(shipId)!!.currentTile.position)
    }

    @Test fun deCivCanalAndPreferredDeploymentUseCustomImprovement() =
        modCompatibility("DeCiv-Redux-7.4", "Tree plantation")

    @Test fun fantasiaCanalAndPreferredDeploymentUseCustomImprovement() =
        modCompatibility("Fantasia-3.2", "Rainee's Farm")

    private fun modCompatibility(folder: String, improvement: String) {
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
            val base = DeploymentFixtures.create(params)
            val city = player(base).cities.first()
            val canal = fort(base)
            val position = canal.position
            canal.setImprovementBasic(improvement)
            val (start, end) = waterEnds(canal)
            val coastal = city.getCenterTile().neighbors.first {
                it != canal && !it.isCityCenter() && it.aerialDistanceTo(canal) > 1
            }
            coast(coastal)
            val nativeCanal = if (folder == "Fantasia-3.2") source.terrains.getValue("Canal") else null
            val originals = source.tileImprovements.getValue(improvement).uniques.toList()
            val game = enable(base, listOf(improvement), stack = true)
            val configuredCity = player(game).cities.first()
            game.quickTweaks!!.deployment = DeploymentRule().apply {
                unitTarget = "@waterMilitary"
                campsFirst = false
                improvements = arrayListOf(improvement)
            }
            CitySettings.setOrder(game.quickTweaks!!, configuredCity, CityDeploymentOrder().apply {
                preferredTile = position
            })
            val text = UncivFiles.gameInfoToString(game)
            RulesetCache.clear()
            RulesetCache.loadRulesets(noMods = true)
            RulesetCache[folder] = source
            val loaded = UncivFiles.gameInfoFromString(text)
            assertEquals(1000025, loaded.version.number)
            val loadedCity = player(loaded).cities.first()
            val target = loaded.tileMap[position]
            val naval = loaded.ruleset.units.values.filter {
                it.isWaterUnit && it.isMilitary && it.movement >= 2 && !it.hasUnique(UniqueType.CannotMove)
            }.minBy { it.strength }
            val land = loaded.ruleset.units.values.first { it.isLandUnit && it.isMilitary && it.movement > 0 }
            val guard = player(loaded).units.placeUnitNearTile(position, land)!!
            val placed = naval.construct(loadedCity.cityConstructions, null)!!
            assertSame(target, placed.currentTile)
            assertSame(guard, target.militaryUnit)
            assertSame(placed, (Battle.getMapCombatantOfTile(target) as MapUnitCombatant).unit)

            val preset = QuickTweaksCatalog.capture(loaded, folder + " canal and deployment")
            assertEquals(20, preset.formatVersion)
            assertEquals(4, preset.entries.size)
            assertTrue(QuickTweaksCatalog.preview(loaded, preset).all { it.problem == null })
            val copied = DeploymentFixtures.apply(loaded, QuickTweaksCatalog.applyEntries(loaded, preset.entries, true))
            val moved = player(copied).units.getUnitById(placed.id)!!
            assertEquals(position, moved.currentTile.position)
            moved.currentMovement = 10f
            moved.movement.moveToTile(copied.tileMap[end.position])
            assertEquals(end.position, moved.currentTile.position)
            val scout = player(copied).units.placeUnitNearTile(start.position, naval)!!
            assertEquals(start.position, scout.currentTile.position)
            assertTrue(scout.movement.canReach(copied.tileMap[position]))
            assertTrue(target.isLand)
            assertEquals(improvement, target.improvement)
            assertEquals(originals, source.tileImprovements.getValue(improvement).uniques)
            assertNull(QuickTweaksCatalog.preview(base, preset).first { it.entry.tileRule != null }.problem)
            if (nativeCanal != null) {
                assertEquals(TerrainType.Water, nativeCanal.type)
                val existing = copied.tileMap[start.position]
                existing.baseTerrain = nativeCanal.name
                existing.setTerrainTransients()
                assertTrue(existing.isWater)
                assertFalse(CanalPassage.allows(existing, player(copied)))
            }
        } finally {
            RulesetCache.remove(folder)
        }
    }
}
