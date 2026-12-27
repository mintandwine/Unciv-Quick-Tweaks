package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.metadata.BaseRuleset
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSettings
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.testing.BaseTestRunner
import com.unciv.ui.screens.civilopediascreen.QuickTweaksController
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Modifier

@RunWith(BaseTestRunner::class)
class QuickTweaksTests {
    @Before
    fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)
    }

    private fun override(unit: BaseUnit, strength: Int) = UnitStatOverride().also {
        it.strength = strength
        it.sourceFingerprint = QuickTweaksRules.fingerprint(unit)
    }

    private fun gameFor(ruleset: Ruleset, unit: BaseUnit) = GameInfo().also {
        it.ruleset = ruleset
        it.quickTweaks = QuickTweaks().apply { units[unit.name] = override(unit, unit.strength + 1) }
    }

    @Test
    fun `all built in rulesets keep cached originals unchanged`() {
        for (base in BaseRuleset.entries) {
            val composed = RulesetCache.getComplexRuleset(linkedSetOf(), base.fullName)
            val original = composed.units.values.first { it.strength in 1..998 }
            val oldStrength = original.strength
            val game = gameFor(composed, original)
            QuickTweaksRules.apply(game, composed)
            assertEquals(oldStrength + 1, composed.units.getValue(original.name).strength)
            assertEquals(oldStrength, RulesetCache[base.fullName]!!.units.getValue(original.name).strength)
            assertNotSame(original, composed.units.getValue(original.name))
            for (copy in composed.units.values) assertNotSame(RulesetCache[base.fullName]!!.units[copy.name], copy)
        }
    }

    @Test
    fun `extension wins before tweaks and other properties survive`() {
        val base = RulesetCache.getVanillaRuleset()
        val extension = Ruleset().apply {
            name = "Test extension"
            units["Warrior"] = BaseUnit().apply {
                name = "Warrior"; strength = 33; movement = 4; cost = 123
                unitType = "Melee"; originRuleset = "Test extension"
                uniques.add("Test marker"); promotions.add("Test promotion")
            }
        }
        val composed = RulesetCache.getComplexRuleset(base, listOf(extension))
        QuickTweaksRules.apply(gameFor(composed, composed.units.getValue("Warrior")), composed)
        val result = composed.units.getValue("Warrior")
        assertEquals(34, result.strength)
        assertEquals(123, result.cost)
        assertEquals(4, result.movement)
        assertEquals(extension.units.getValue("Warrior").uniques, result.uniques)
        result.uniques.add("Only in this game")
        assertEquals(1, extension.units.getValue("Warrior").uniques.size)
    }

    @Test
    fun `definition copy covers every mutable source field`() {
        for (source in RulesetCache.getVanillaRuleset().units.values) {
            val copy = QuickTweaksRules.copyUnit(source)
            var type: Class<*>? = BaseUnit::class.java
            while (type != null && type != Any::class.java) {
                for (field in type.declaredFields) {
                    if (Modifier.isFinal(field.modifiers) || Modifier.isStatic(field.modifiers) ||
                        Modifier.isTransient(field.modifiers) || field.name == "ruleset") continue
                    field.isAccessible = true
                    assertEquals("${source.name}: ${field.name}", field.get(source), field.get(copy))
                }
                type = type.superclass
            }
        }
    }

    @Test
    fun `roundtrip preserves zero and independent cloning`() {
        val game = GameInfo().apply {
            quickTweaks = QuickTweaks().apply {
                units["Odd Unit"] = UnitStatOverride().apply { movement = 0; strength = 27 }
            }
        }
        val loaded = json().fromJson(GameInfo::class.java, json().toJson(game))
        assertEquals(0, loaded.quickTweaks!!.units.getValue("Odd Unit").movement)
        assertNull(loaded.quickTweaks!!.units.getValue("Odd Unit").range)
        loaded.clone().quickTweaks!!.units.getValue("Odd Unit").strength = 55
        assertEquals(27, loaded.quickTweaks!!.units.getValue("Odd Unit").strength)
        assertNull(json().fromJson(GameInfo::class.java, "{}").quickTweaks)
    }

    @Test
    fun `unknown units changed sources and schema require review before mutation`() {
        val ruleset = RulesetCache.getVanillaRuleset()
        val source = ruleset.units.getValue("Warrior")
        val game = gameFor(ruleset, source)
        game.quickTweaks!!.units["Missing"] = UnitStatOverride()
        try { QuickTweaksRules.apply(game, ruleset); fail("Expected review") }
        catch (ex: QuickTweaksReviewException) { assertTrue("Missing" in ex.issues) }
        assertSame(source, ruleset.units["Warrior"])
        game.quickTweaks!!.units.remove("Missing")
        game.quickTweaks!!.units.getValue("Warrior").sourceFingerprint = "old"
        try { QuickTweaksRules.apply(game, ruleset); fail("Expected review") }
        catch (ex: QuickTweaksReviewException) { assertTrue("Warrior" in ex.issues) }
        game.quickTweaks!!.schemaVersion = 99
        try { QuickTweaksRules.apply(game, ruleset); fail("Expected review") }
        catch (ex: QuickTweaksReviewException) { assertTrue(ex.resetAll) }
    }

    @Test
    fun `invalid roles values and multiplayer are rejected`() {
        val ruleset = RulesetCache.getVanillaRuleset()
        val warrior = ruleset.units.getValue("Warrior")
        assertNotNull(QuickTweaksRules.validationError(warrior, UnitStatOverride().apply { rangedStrength = 10 }))
        assertNotNull(QuickTweaksRules.validationError(warrior, UnitStatOverride().apply { strength = 0 }))
        assertNotNull(QuickTweaksRules.validationError(warrior, UnitStatOverride().apply { movement = Int.MAX_VALUE }))
        assertNotNull(QuickTweaksRules.validationError(warrior, UnitStatOverride().apply { cost = -99 }))
        val game = gameFor(ruleset, warrior)
        game.gameParameters.isOnlineMultiplayer = true
        try { QuickTweaksRules.apply(game, ruleset); fail("Expected multiplayer rejection") }
        catch (_: UncivShowableException) { }
    }

    @Test
    fun `new save writes preserve existing files on failure`() {
        val folder = java.nio.file.Files.createTempDirectory("quick-tweaks-test").toFile()
        try {
            val target = FileHandle(folder).child("saved-game")
            QuickTweaksController.writeNewSave(target, "original")
            try { QuickTweaksController.writeNewSave(target, "replacement"); fail("Expected existing file rejection") }
            catch (_: IllegalStateException) { }
            assertEquals("original", target.readString())
            try { QuickTweaksController.writeNewSave(target.child("invalid"), "replacement"); fail("Expected write failure") }
            catch (_: Exception) { }
            assertEquals("original", target.readString())
            assertFalse(FileHandle(folder).child(".saved-game.tmp").exists())
        } finally {
            FileHandle(folder).deleteDirectory()
        }
    }

    @Test
    fun `fresh unit recalculates combat evaluation after cached source was used`() {
        val ruleset = RulesetCache.getVanillaRuleset()
        val source = ruleset.units.getValue("Warrior")
        source.setRuleset(ruleset)
        val oldForce = source.getForceEvaluation()
        val game = gameFor(ruleset, source)
        game.quickTweaks!!.units.getValue("Warrior").strength = source.strength * 2
        QuickTweaksRules.apply(game, ruleset)
        val changed = ruleset.units.getValue("Warrior")
        changed.setRuleset(ruleset)
        assertTrue(changed.getForceEvaluation() > oldForce)
        assertEquals(oldForce, source.getForceEvaluation())
    }

    @Test
    fun `five stats survive full reload existing units rebind and reset works`() {
        val parameters = GameParameters().apply {
            numberOfCityStates = 0
            players.clear()
            players.add(Player("Rome", PlayerType.Human))
            players.add(Player("Greece"))
        }
        val game = GameStarter.startNewGame(GameSetupInfo(parameters, MapParameters().apply {
            mapSize = MapSize.Tiny; seed = 42L
        }))
        val civ = game.getCurrentPlayerCivilization()
        val settler = civ.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
        civ.addCity(settler.getTile().position)
        settler.destroy()
        val city = civ.cities.first()
        city.cityConstructions.constructionQueue.clear()
        city.cityConstructions.constructionQueue.add("Warrior")
        city.cityConstructions.inProgressConstructions["Warrior"] = 7
        val originalUnits = game.civilizations.flatMap { it.units.getCivUnits().toList() }
        originalUnits.forEach { it.currentMovement = 0.5f }
        val warrior = game.ruleset.units.getValue("Warrior")
        val archer = game.ruleset.units.getValue("Archer")
        val tweaks = QuickTweaks().apply {
            units["Warrior"] = override(warrior, warrior.strength + 2).apply { movement = 3; cost = 70 }
            units["Archer"] = UnitStatOverride().apply {
                rangedStrength = archer.rangedStrength + 2; range = 3
                sourceFingerprint = QuickTweaksRules.fingerprint(archer)
            }
        }
        val loaded = QuickTweaksRules.candidate(json().toJson(game), tweaks)
        val reopened = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(loaded))
        assertTrue(loaded.version.number > CompatibilityVersion.CURRENT_COMPATIBILITY_NUMBER)
        assertEquals(game.turns, reopened.turns)
        assertEquals(game.gameId, reopened.gameId)
        assertEquals(70, reopened.ruleset.units.getValue("Warrior").cost)
        assertEquals(3, reopened.ruleset.units.getValue("Warrior").movement)
        assertEquals(warrior.strength + 2, reopened.ruleset.units.getValue("Warrior").strength)
        assertEquals(archer.rangedStrength + 2, reopened.ruleset.units.getValue("Archer").rangedStrength)
        assertEquals(3, reopened.ruleset.units.getValue("Archer").range)
        assertEquals(7, reopened.getCurrentPlayerCivilization().cities.first().cityConstructions.inProgressConstructions["Warrior"])
        val newUnit = reopened.ruleset.units.getValue("Warrior").newMapUnit(reopened.getCurrentPlayerCivilization(), 99999)
        assertEquals(warrior.strength + 2, newUnit.baseUnit.strength)
        for (unit in reopened.civilizations.flatMap { it.units.getCivUnits().toList() }) {
            assertSame(reopened.ruleset.units[unit.name], unit.baseUnit)
            assertTrue(unit.currentMovement <= 0.5f)
        }
        val reset = QuickTweaksRules.candidate(json().toJson(reopened), QuickTweaks())
        assertEquals(warrior.strength, reset.ruleset.units.getValue("Warrior").strength)
        assertEquals(warrior.movement, reset.ruleset.units.getValue("Warrior").movement)
        assertEquals(warrior.cost, reset.ruleset.units.getValue("Warrior").cost)
        UncivFiles.gameInfoToString(reset)
        assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION, reset.version)
    }

    @Test
    fun `local custom rulesets accept unfamiliar unit names without changes to their files`() {
        // Optional integration fixtures live beside the source checkout in the user's game folder.
        val root = FileHandle("../../../")
        for (folderName in listOf("DeCiv-Redux-7.4", "Fantasia-3.2")) {
            val folder = root.child(folderName).child("jsons")
            if (!folder.exists()) continue
            val sourceText = folder.child("Units.json").readString()
            val custom = Ruleset().apply { name = folderName; load(folder) }
            val ruleset = RulesetCache.getComplexRuleset(custom, emptyList())
            val source = ruleset.units.values.first { it.strength in 1..998 }
            val game = gameFor(ruleset, source)
            QuickTweaksRules.apply(game, ruleset)
            assertEquals(source.strength + 1, ruleset.units.getValue(source.name).strength)
            assertEquals(sourceText, folder.child("Units.json").readString())
            RulesetCache[folderName] = custom
            try {
                val params = GameParameters().apply {
                    baseRuleset = folderName
                    startingEra = custom.eras.values.minBy { it.eraNumber }.name
                    speed = custom.speeds.keys.first()
                    difficulty = custom.difficulties.keys.first()
                    numberOfCityStates = 0
                    players.clear()
                    custom.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index, nation ->
                        players.add(Player(nation.name, if (index == 0) PlayerType.Human else PlayerType.AI))
                    }
                }
                val campaign = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply {
                    mapSize = MapSize.Tiny; seed = 42L
                }))
                val buildingName = campaign.ruleset.buildings.keys.first()
                val improvementName = campaign.ruleset.tileImprovements.keys.first()
                val nationName = campaign.civilizations.first { it.isHuman() }.civName
                game.quickTweaks!!.objects["Building/$buildingName"] = ObjectStatOverride().apply { values["Gold"] = 7.0 }
                game.quickTweaks!!.objects["Improvement/$improvementName"] = ObjectStatOverride().apply { values["Food"] = 6.0 }
                game.quickTweaks!!.objects["Nation/$nationName"] = ObjectStatOverride().apply { values["Science"] = 15.0 }
                val edited = QuickTweaksRules.candidate(json().toJson(campaign), game.quickTweaks!!)
                val reloaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(edited))
                assertEquals(source.strength + 1, reloaded.ruleset.units.getValue(source.name).strength)
                assertEquals(7f, reloaded.ruleset.buildings.getValue(buildingName).gold, 0f)
                assertEquals(6f, reloaded.ruleset.tileImprovements.getValue(improvementName).food, 0f)
                assertTrue(reloaded.ruleset.nations.getValue(nationName).uniqueObjects.any {
                    it.type == UniqueType.StatPercentBonus && it.params == listOf("15", "Science")
                })
                val preset = QuickTweaksCatalog.capture(reloaded, "Custom ruleset preset")
                assertEquals(4, preset.entries.size)
                assertTrue(QuickTweaksCatalog.preview(campaign, preset).all { it.problem == null })
                val reapplied = QuickTweaksRules.candidate(json().toJson(campaign), QuickTweaksCatalog.applyEntries(campaign, preset.entries, true))
                assertEquals(7f, reapplied.ruleset.buildings.getValue(buildingName).gold, 0f)
                assertEquals(source.strength + 1, reapplied.ruleset.units.getValue(source.name).strength)
                assertEquals(folderName, reloaded.gameParameters.baseRuleset)
                assertEquals(sourceText, folder.child("Units.json").readString())
            } finally {
                RulesetCache.remove(folderName)
            }
        }
    }
}
