package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksExtensionTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)
    }
    private fun game(): GameInfo {
        val params = GameParameters().apply {
            numberOfCityStates = 0
            players.clear()
            players.add(Player("Rome", PlayerType.Human))
            players.add(Player("Greece"))
        }
        return GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
    }
    private fun reload(game: GameInfo, tweaks: QuickTweaks): GameInfo =
        UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(QuickTweaksRules.candidate(json().toJson(game), tweaks)))

    @Test fun `personal unit stats affect existing and new units and costs only for owner`() {
        val game = game()
        val human = game.civilizations.first { it.isHuman() }
        val ai = game.civilizations.first { it.civName == "Greece" }
        val source = game.ruleset.units.getValue("Warrior")
        val expectedHumanCost = QuickTweaksRules.copyUnit(source).also {
            it.cost *= 2; it.setRuleset(game.ruleset)
        }.getProductionCost(human, null)
        val oldAiCost = source.getProductionCost(ai, null)
        val tweaks = QuickTweaks().apply {
            defaultMyNation = true
            units["Warrior"] = UnitStatOverride().apply {
                targetCiv = human.civID
                strength = source.strength + 9
                movement = 4
                cost = source.cost * 2
                sourceFingerprint = QuickTweaksRules.fingerprint(source)
            }
        }
        val loaded = reload(game, tweaks)
        val player = loaded.getCivilization(human.civID)
        val opponent = loaded.getCivilization(ai.civID)
        assertTrue(loaded.quickTweaks!!.defaultMyNation)
        assertEquals(source.strength, loaded.ruleset.units.getValue("Warrior").strength)
        for (civ in listOf(player, opponent)) {
            val expected = if (civ === player) source.strength + 9 else source.strength
            val existing = civ.units.getCivUnits().first { it.name == "Warrior" }
            assertEquals(expected, existing.baseUnit.strength)
            assertEquals(expected, loaded.ruleset.units.getValue("Warrior").newMapUnit(civ).baseUnit.strength)
        }
        assertEquals(expectedHumanCost, loaded.ruleset.units.getValue("Warrior").getProductionCost(player, null))
        assertEquals(oldAiCost, loaded.ruleset.units.getValue("Warrior").getProductionCost(opponent, null))
        val transferred = player.units.getCivUnits().first { it.name == "Warrior" }
        player.units.removeUnit(transferred)
        transferred.assignOwner(opponent)
        assertEquals(source.strength, transferred.baseUnit.strength)
        val all = tweaks.copy().also { it.units.getValue("Warrior").targetCiv = null }
        val global = reload(loaded, all)
        assertEquals(source.strength + 9, global.ruleset.units.getValue("Warrior").strength)
        val reset = reload(global, QuickTweaks())
        assertEquals(source.strength, reset.ruleset.units.getValue("Warrior").strength)
    }

    @Test fun `building improvement and nation effects survive reload and reset without cache changes`() {
        val game = game()
        val human = game.civilizations.first { it.isHuman() }
        val settler = human.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
        human.addCity(settler.getTile().position)
        settler.destroy()
        val sourceBuilding = game.ruleset.buildings.getValue("Monument")
        val sourceFarm = game.ruleset.tileImprovements.getValue("Farm")
        val oldNationUniques = game.ruleset.nations.getValue("Rome").uniques.toList()
        val tweaks = QuickTweaks().apply {
            objects["Building/Monument"] = ObjectStatOverride().apply {
                values["cost"] = 73.0; values["maintenance"] = 3.0
                values["cityStrength"] = 7.0; values["cityHealth"] = 25.0
                values["Culture"] = 9.0
            }
            objects["Improvement/Farm"] = ObjectStatOverride().apply { values["Food"] = 8.0; values["turnsToBuild"] = 3.0 }
            objects["Nation/Rome"] = ObjectStatOverride().apply { values["Science"] = 50.0; values["movement"] = 2.0; values["strength"] = 20.0 }
        }
        val loaded = reload(game, tweaks)
        val civ = loaded.getCivilization(human.civID)
        val building = loaded.ruleset.buildings.getValue("Monument")
        assertEquals(73, building.cost)
        assertEquals(3, building.maintenance)
        assertEquals(7.0, building.cityStrength, 0.0)
        assertEquals(25, building.cityHealth)
        assertEquals(9f, building.getStats(civ.cities.first()).culture, 0f)
        val farm = loaded.ruleset.tileImprovements.getValue("Farm")
        assertEquals(8f, farm.food, 0f)
        assertEquals(3, farm.turnsToBuild)
        val tile = loaded.tileMap.values.first { it.isLand && !it.isCityCenter() && it.resource == null }
        tile.improvement = "Farm"
        assertEquals(8f, tile.stats.getTileStatsBreakdown(null, civ).first { it.first == "Farm" }.second.food, 0f)
        assertTrue(civ.nation.uniqueObjects.any { it.type == UniqueType.StatPercentBonus && it.params == listOf("50", "Science") })
        assertTrue(civ.getMatchingUniques(UniqueType.Strength).any { it.params == listOf("20") })
        val playerUnit = civ.units.getCivUnits().first { it.name == "Warrior" }
        val enemyUnit = loaded.civilizations.first { it.civName == "Greece" }.units.getCivUnits().first { it.name == "Warrior" }
        assertEquals(enemyUnit.getMaxMovement() + 2, playerUnit.getMaxMovement())
        assertEquals(oldNationUniques, game.ruleset.nations.getValue("Rome").uniques)
        assertEquals(sourceBuilding.culture, RulesetCache.getVanillaRuleset().buildings.getValue("Monument").culture, 0f)
        assertEquals(sourceFarm.food, RulesetCache.getVanillaRuleset().tileImprovements.getValue("Farm").food, 0f)
        val reset = reload(loaded, QuickTweaks())
        assertEquals(sourceBuilding.cost, reset.ruleset.buildings.getValue("Monument").cost)
        assertEquals(sourceFarm.food, reset.ruleset.tileImprovements.getValue("Farm").food, 0f)
        assertEquals(oldNationUniques, reset.ruleset.nations.getValue("Rome").uniques)
        assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION, reset.version)
    }

    @Test fun `old quick tweaks save marker remains supported and object patches clone independently`() {
        val game = game()
        game.quickTweaks = QuickTweaks().apply {
            objects["Nation/Rome"] = ObjectStatOverride().apply { values["Gold"] = 10.0 }
        }
        game.version = CompatibilityVersion(1000004, Version("old", 1264))
        assertTrue(QuickTweaksRules.isTweakedSave(game))
        game.clone().quickTweaks!!.objects.getValue("Nation/Rome").values["Gold"] = 99.0
        assertEquals(10.0, game.quickTweaks!!.objects.getValue("Nation/Rome").values.getValue("Gold"), 0.0)
        val loaded = reload(game, game.quickTweaks!!)
        assertEquals(1000005, loaded.version.number)
    }
}
