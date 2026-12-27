package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.RulesetCache
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.file.Files

@RunWith(BaseTestRunner::class)
class QuickTweaksPresetTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)
    }
    private fun game(human: String = "Rome"): GameInfo {
        val params = GameParameters().apply {
            numberOfCityStates = 0; players.clear()
            players.add(Player(human, PlayerType.Human))
            players.add(Player(if (human == "Rome") "Greece" else "Rome"))
        }
        return GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
    }
    private fun entry(kind: String, name: String, key: String, value: Double, scope: String = "all") = QuickTweakEntry().also {
        it.kind = kind; it.name = name; it.scope = scope
        if (kind == "Nation") { it.scope = "nation"; it.nation = name }
        it.values[key] = value
    }
    private fun edited(game: GameInfo): GameInfo {
        val entries = listOf(
            entry("Unit", "Warrior", "Strength", 17.0, "my"),
            entry("Building", "Monument", "Culture", 7.0),
            entry("Improvement", "Farm", "Food", 5.0),
            entry("Nation", "Rome", "Science", 25.0)
        )
        return QuickTweaksRules.candidate(json().toJson(game), QuickTweaksCatalog.applyEntries(game, entries, false))
    }

    @Test fun `mixed preset includes stats both batches and territory and survives transfer reset and reload`() {
        val original = edited(game())
        val combined = original.quickTweaks!!.copy()
        val placement = com.unciv.quicktweaks.batch1.TileRules.oasis().apply {
            terrain = com.unciv.quicktweaks.batch1.TileRules.NATURAL_WONDERS
        }
        val protection = com.unciv.quicktweaks.batch1.TileRules.ruins()
        val territory = com.unciv.quicktweaks.batch1.TerritoryRules.template(true)
        for (rule in listOf(placement, protection, territory)) combined.tileRules[rule.id] = rule.copy()
        val ability = com.unciv.quicktweaks.batch2.AbilityRules.goldenAgeTemplate().apply { effects.add("[1] Movement") }
        combined.abilityRules[ability.id] = ability.copy()
        val source = QuickTweaksRules.candidate(json().toJson(original), combined)
        val folder = FileHandle(Files.createTempDirectory("quick-tweaks-mixed-").toFile())
        try {
            val store = QuickTweaksPresetStore(folder)
            store.save(QuickTweaksCatalog.capture(source, "Both batches and stats"))
            val preset = store.list().single().preset!!
            assertEquals(3, preset.formatVersion); assertEquals(8, preset.entries.size)
            val target = game("Greece")
            val preview = QuickTweaksCatalog.preview(target, preset)
            assertTrue(preview.all { it.problem == null })
            val applied = QuickTweaksRules.candidate(json().toJson(target), QuickTweaksCatalog.applyEntries(target, preset.entries, true))
            val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(applied))
            assertEquals(8, QuickTweaksCatalog.entries(loaded).size)
            assertEquals(3, loaded.quickTweaks!!.tileRules.size)
            assertEquals(placement.terrain, loaded.quickTweaks!!.tileRules.getValue(placement.id).terrain)
            assertEquals("friendlyOrAllied", loaded.quickTweaks!!.tileRules.getValue(territory.id).relationship)
            assertEquals("protection", loaded.quickTweaks!!.tileRules.getValue(protection.id).type)
            val human = loaded.getCurrentPlayerCivilization()
            assertEquals("Greece", human.civName)
            val warrior = human.units.getCivUnits().first { it.name == "Warrior" }
            human.goldenAges.turnsLeftForCurrentGoldenAge = 2
            assertTrue(warrior.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
            assertEquals(3, warrior.getMaxMovement()); assertEquals(17, warrior.baseUnit.strength)
            val reset = QuickTweaksRules.candidate(json().toJson(loaded), QuickTweaks())
            assertTrue(QuickTweaksCatalog.entries(reset).isEmpty())
            val reapplied = QuickTweaksRules.candidate(json().toJson(reset), QuickTweaksCatalog.applyEntries(reset, preset.entries, false))
            assertEquals(8, QuickTweaksCatalog.entries(reapplied).size)
            assertEquals(ability.effects, reapplied.quickTweaks!!.abilityRules.getValue(ability.id).effects)
            assertEquals(ability.conditions, reapplied.quickTweaks!!.abilityRules.getValue(ability.id).conditions)
            assertEquals(8, QuickTweaksCatalog.entries(source).size)
            assertTrue(folder.list().none { it.extension() == "tmp" })
        } finally { folder.deleteDirectory() }
    }
    @Test fun `capture every supported category and bind my nation in a different campaign`() {
        val source = edited(game())
        val preset = QuickTweaksCatalog.capture(source, "Portable set")
        assertEquals(4, preset.entries.size)
        assertEquals(setOf("Unit", "Building", "Improvement", "Nation"), preset.entries.map { it.kind }.toSet())
        val portable = json().fromJson(QuickTweaksPreset::class.java, json().toJson(preset))
        val target = game("Greece")
        assertTrue(QuickTweaksCatalog.preview(target, portable).all { it.problem == null })
        val patch = QuickTweaksCatalog.applyEntries(target, portable.entries, false)
        assertEquals(target.civilizations.first { it.isHuman() }.civID, patch.units.getValue("Warrior").targetCiv)
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(QuickTweaksRules.candidate(json().toJson(target), patch)))
        assertEquals(17, QuickTweaksRules.unitFor(loaded.civilizations.first { it.isHuman() }, "Warrior")!!.strength)
        assertNotEquals(17, QuickTweaksRules.unitFor(loaded.civilizations.first { it.civName == "Rome" }, "Warrior")!!.strength)
        assertEquals(7f, loaded.ruleset.buildings.getValue("Monument").culture, 0f)
        assertEquals(5f, loaded.ruleset.tileImprovements.getValue("Farm").food, 0f)
        assertEquals(4, QuickTweaksCatalog.entries(loaded).size)
        val row = QuickTweaksCatalog.entries(loaded).first { it.kind == "Building" }
        assertTrue(QuickTweaksCatalog.description(row, QuickTweaksCatalog.baseline(loaded)).contains("2 -> 7"))
        assertTrue(QuickTweaksCatalog.scopeLabel(portable.entries.first { it.kind == "Unit" }, target).contains("Greece"))
    }

    @Test fun `merge replaces matching whole entry and replace all clears unrelated edits while preserving settings`() {
        val source = edited(game())
        source.quickTweaks!!.defaultMyNation = true
        source.quickTweaks!!.units.getValue("Warrior").movement = 4
        val selected = listOf(entry("Unit", "Warrior", "Strength", 19.0))
        val merged = QuickTweaksCatalog.applyEntries(source, selected, false)
        assertEquals(3, merged.objects.size)
        assertNull(merged.units.getValue("Warrior").movement)
        assertNull(merged.units.getValue("Warrior").targetCiv)
        assertEquals(4, source.quickTweaks!!.units.getValue("Warrior").movement)
        val replaced = QuickTweaksCatalog.applyEntries(source, selected, true)
        assertTrue(replaced.objects.isEmpty())
        assertEquals(1, replaced.units.size)
        assertTrue(replaced.defaultMyNation)
        assertEquals(4, QuickTweaksCatalog.entries(source).size)
    }

    @Test fun `preview reports invalid entries and applying selected compatible entries leaves source untouched`() {
        val target = game()
        val preset = QuickTweaksPreset().apply {
            name = "Mixed"
            entries.add(entry("Building", "Monument", "Culture", 6.0))
            entries.add(entry("Unit", "Missing mod unit", "Strength", 20.0))
            entries.add(entry("Building", "Monument", "unknown", 10.0))
            entries.add(entry("Nation", "Absent nation", "Science", 20.0))
        }
        // Duplicate object keys are rejected rather than applied in an order-dependent way.
        assertEquals(4, QuickTweaksCatalog.preview(target, preset).count { it.problem != null })
        preset.entries.removeAt(2)
        val preview = QuickTweaksCatalog.preview(target, preset)
        assertEquals(1, preview.count { it.problem == null })
        assertEquals(2, preview.count { it.problem != null })
        val patch = QuickTweaksCatalog.applyEntries(target, preview.filter { it.problem == null }.map { it.entry }, false)
        assertEquals(6.0, patch.objects.getValue("Building/Monument").values.getValue("Culture"), 0.0)
        assertNull(target.quickTweaks)
        try { QuickTweaksCatalog.applyEntries(target, preset.entries, false); fail("Should reject invalid selection") }
        catch (_: IllegalArgumentException) { }
        assertNull(target.quickTweaks)
    }

    @Test fun `invalid values and unsupported scopes or fields cannot be imported`() {
        val game = game()
        val base = QuickTweaksCatalog.baseline(game)
        for (bad in listOf(
            entry("Unit", "Warrior", "Strength", 0.0),
            entry("Unit", "Warrior", "Movement", 1.5),
            entry("Unit", "Warrior", "Cost", Double.NaN),
            entry("Unit", "Warrior", "Unknown", 2.0),
            entry("Building", "Monument", "Culture", Double.POSITIVE_INFINITY),
            entry("Improvement", "Farm", "turnsToBuild", -2.0),
            entry("Building", "Monument", "Culture", 2.0, "my")
        )) assertNotNull("${bad.kind}/${bad.name}", QuickTweaksCatalog.validationError(game, base, bad))
    }

    @Test fun `single reset is generic for every category and capture is independent`() {
        val source = edited(game())
        val preset = QuickTweaksCatalog.capture(source, "Before reset")
        for (entry in QuickTweaksCatalog.entries(source)) {
            val copy = source.quickTweaks!!.copy()
            QuickTweaksCatalog.remove(copy, entry)
            val reset = QuickTweaksRules.candidate(json().toJson(source), copy)
            assertEquals(3, QuickTweaksCatalog.entries(reset).size)
            assertFalse(QuickTweaksCatalog.entries(reset).any { it.key() == entry.key() })
        }
        preset.entries.first().values.clear()
        assertEquals(4, QuickTweaksCatalog.entries(source).size)
    }

    @Test fun `preset files support portable names rename overwrite duplicate protection and deletion`() {
        val folder = FileHandle(Files.createTempDirectory("quick-tweaks-presets").toFile())
        try {
            val store = QuickTweaksPresetStore(folder)
            val preset = QuickTweaksPreset().apply { name = "My / portable: preset"; entries.add(entry("Building", "Monument", "Culture", 3.0)) }
            val filename = store.save(preset)
            assertTrue(folder.child(filename).exists())
            assertEquals(preset.name, store.list().single().preset!!.name)
            try { store.save(preset); fail("Duplicate name should be rejected") } catch (_: IllegalArgumentException) { }
            val oldText = folder.child(filename).readString()
            try { store.save(preset, filename); fail("Overwrite requires explicit permission") } catch (_: IllegalArgumentException) { }
            assertEquals(oldText, folder.child(filename).readString())
            store.rename(store.list().single(), "Renamed")
            assertEquals(filename, store.list().single().filename)
            assertEquals("Renamed", store.list().single().preset!!.name)
            val replacement = QuickTweaksPreset().apply { name = "Renamed"; entries.add(entry("Improvement", "Farm", "Food", 9.0)) }
            store.save(replacement, filename, true)
            assertEquals("Improvement", store.list().single().preset!!.entries.single().kind)
            folder.child("broken.json").writeString("not json", false)
            assertEquals(1, store.list().count { it.problem != null })
            try { store.save(replacement, "../escape.json", true); fail("Path traversal should fail") } catch (_: IllegalArgumentException) { }
            store.delete(store.list().first { it.filename == filename })
            assertFalse(folder.child(filename).exists())
            assertTrue(folder.child("broken.json").exists())
        } finally { folder.deleteDirectory() }
    }
}
