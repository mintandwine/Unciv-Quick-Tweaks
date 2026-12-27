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
import com.unciv.quicktweaks.batch1.*
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Regression checks for isolation and the same edit/remove/import operations used by the menus. */
@RunWith(BaseTestRunner::class)
class QuickTweaksAuditTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)
    }
    private fun game(): GameInfo {
        val parameters = GameParameters().apply {
            numberOfCityStates = 0; players.clear()
            players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
        }
        return GameStarter.startNewGame(GameSetupInfo(parameters, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
    }
    private fun entry(kind: String, name: String, key: String, value: Double) = QuickTweakEntry().also {
        it.kind = kind; it.name = name; it.values[key] = value
        if (kind == "Unit") it.scope = "my"
        if (kind == "Nation") { it.scope = "nation"; it.nation = name }
    }
    private fun selections() = listOf(entry("Unit", "Warrior", "Strength", 21.0),
        entry("Building", "Monument", "Culture", 8.0), entry("Improvement", "Farm", "Food", 6.0),
        entry("Nation", "Rome", "Science", 25.0)) +
        listOf(TileRules.oasis(), TileRules.ruins(), TerritoryRules.template()).map { rule ->
            QuickTweakEntry().also { it.kind = TileRules.KIND; it.name = rule.title(); it.tileRule = rule }
        }
    private fun apply(game: GameInfo, entries: List<QuickTweakEntry>, replace: Boolean = false) =
        QuickTweaksRules.candidate(json().toJson(game), QuickTweaksCatalog.applyEntries(game, entries, replace))
    private fun signature(info: GameInfo) = json().toJson(QuickTweaksCatalog.entries(info))
    // Runtime definitions contain back-references and lazy delegates; compare definition fields only.
    private fun definition(source: Any?): String {
        if (source == null) return "null"
        val fields = sortedMapOf<String, String>()
        var type: Class<*>? = source.javaClass
        while (type != null && type != Any::class.java) {
            for (field in type.declaredFields) {
                if (java.lang.reflect.Modifier.isStatic(field.modifiers) ||
                    java.lang.reflect.Modifier.isTransient(field.modifiers) ||
                    field.name.contains('$') || field.name == "ruleset" || field.name.startsWith("cached")) continue
                field.isAccessible = true
                fields[type.name + "/" + field.name] = definitionValue(field.get(source))
            }
            type = type.superclass
        }
        return json().toJson(fields)
    }
    private fun definitionValue(value: Any?): String = when (value) {
        is com.unciv.ui.screens.civilopediascreen.FormattedLine -> definition(value)
        is Iterable<*> -> json().toJson(value.map { definitionValue(it) })
        else -> json().toJson(value)
    }
    private fun cacheSignature(): String {
        val base = RulesetCache.getVanillaRuleset()
        return json().toJson(listOf(base.units.values, base.buildings.values,
            base.tileImprovements.values, base.nations.values).map { group -> group.map { definition(it) } })
    }

    @Test fun editingAndRemovingEachCategoryPreservesEveryOtherEntryAndCanBeReapplied() {
        val original = game()
        val edited = apply(original, selections())
        val expected = signature(edited)
        for (selected in QuickTweaksCatalog.entries(edited)) {
            val tweaks = edited.quickTweaks!!.copy()
            QuickTweaksCatalog.remove(tweaks, selected)
            val reset = QuickTweaksRules.candidate(json().toJson(edited), tweaks)
            assertEquals(6, QuickTweaksCatalog.entries(reset).size)
            val others = QuickTweaksCatalog.entries(edited).filter { it.key() != selected.key() }
            assertEquals(json().toJson(others), signature(reset))
            assertEquals(expected, signature(apply(reset, listOf(selected))))
        }
        val twice = apply(edited, selections().map { it.copy() })
        assertEquals(expected, signature(twice))
        assertEquals(1, twice.ruleset.nations.getValue("Rome").uniqueObjects.count {
            it.type == UniqueType.StatPercentBonus && it.params == listOf("25", "Science")
        })
        val replace = apply(twice, listOf(entry("Building", "Monument", "Culture", 9.0)), true)
        assertEquals(1, QuickTweaksCatalog.entries(replace).size)
        assertEquals(9f, replace.ruleset.buildings.getValue("Monument").culture, 0f)
        val resetAll = QuickTweaksRules.candidate(json().toJson(twice), QuickTweaks())
        assertEquals(0, QuickTweaksCatalog.entries(resetAll).size)
        assertEquals(QuickTweaksCatalog.baseline(original).nations.getValue("Rome").uniques,
            resetAll.ruleset.nations.getValue("Rome").uniques)
        assertEquals(expected, signature(apply(resetAll, selections())))
    }

    @Test fun unselectedDefinitionsAndOriginalCampaignRemainUnchangedAcrossEditAndReset() {
        val original = game()
        val snapshot = json().toJson(original)
        val cached = cacheSignature()
        val edited = apply(original, selections())
        assertEquals(snapshot, json().toJson(original))
        assertEquals(cached, cacheSignature())
        for ((name, definition) in original.ruleset.units) if (name != "Warrior")
            assertEquals(name, definition(definition), definition(edited.ruleset.units[name]))
        // Personal scope leaves even the shared Warrior definition unchanged.
        assertEquals(definition(original.ruleset.units["Warrior"]), definition(edited.ruleset.units["Warrior"]))
        for ((name, definition) in original.ruleset.buildings) if (name != "Monument")
            assertEquals(name, definition(definition), definition(edited.ruleset.buildings[name]))
        for ((name, definition) in original.ruleset.tileImprovements) if (name != "Farm")
            assertEquals(name, definition(definition), definition(edited.ruleset.tileImprovements[name]))
        for ((name, definition) in original.ruleset.nations) if (name != "Rome")
            assertEquals(name, definition(definition), definition(edited.ruleset.nations[name]))
        assertEquals(original.turns, edited.turns)
        for (civ in original.civilizations) {
            val copy = edited.getCivilization(civ.civID)
            assertEquals(civ.gold, copy.gold)
            assertEquals(civ.units.getCivUnits().map { it.name to it.getTile().position }.toList().sortedBy { it.first + " " + it.second },
                copy.units.getCivUnits().map { it.name to it.getTile().position }.toList().sortedBy { it.first + " " + it.second })
        }
    }

    @Test fun failedMixedEditLeavesLiveGameAndSharedRulesetUntouched() {
        val original = game()
        val snapshot = json().toJson(original)
        val cached = cacheSignature()
        val tweaks = QuickTweaksCatalog.applyEntries(original, selections(), false)
        tweaks.objects["Improvement/Farm"]!!.values["Food"] = Double.NaN
        try { QuickTweaksRules.candidate(snapshot, tweaks); fail("Invalid saved values must be rejected") }
        catch (_: IllegalArgumentException) { }
        assertEquals(snapshot, json().toJson(original))
        assertEquals(cached, cacheSignature())
        assertEquals(7, QuickTweaksCatalog.entries(apply(original, selections())).size)
    }

    @Test fun editingEveryExposedObjectFieldTwiceThenResetRestoresDefaults() {
        val original = game()
        val entries = listOf("Building" to "Monument", "Improvement" to "Farm", "Nation" to "Rome").map { (kind, name) ->
            QuickTweakEntry().also {
                it.kind = kind; it.name = name
                if (kind == "Nation") { it.scope = "nation"; it.nation = name }
                for (field in QuickTweaksObjects.fields(kind)) it.values[field.key] = 7.0
            }
        }
        val first = apply(original, entries)
        val changed = entries.map { it.copy().also { copy -> copy.values.replaceAll { _, _ -> 9.0 } } }
        val second = apply(first, changed)
        assertEquals(9f, second.ruleset.buildings.getValue("Monument").happiness, 0f)
        assertEquals(9, second.ruleset.tileImprovements.getValue("Farm").turnsToBuild)
        assertEquals(1, second.ruleset.nations.getValue("Rome").uniqueObjects.count {
            it.type == UniqueType.StatPercentBonus && it.params == listOf("9", "Science")
        })
        val reset = QuickTweaksRules.candidate(json().toJson(second), QuickTweaks())
        for ((kind, name) in listOf("Building" to "Monument", "Improvement" to "Farm", "Nation" to "Rome"))
            assertEquals(definition(QuickTweaksObjects.find(original.ruleset, kind, name)),
                definition(QuickTweaksObjects.find(reset.ruleset, kind, name)))
    }
    @Test fun buildingYieldFiltersRecalculateWithoutChangingTheCachedOriginal() {
        val original = game()
        val source = original.ruleset.buildings.getValue("Monument")
        assertFalse(source.matchesFilter("Science")) // Populate the engine's remembered answer first.
        val edited = apply(original, listOf(entry("Building", "Monument", "Science", 7.0)))
        val building = edited.ruleset.buildings.getValue("Monument")
        assertTrue(building.matchesFilter("Science"))
        assertFalse(source.matchesFilter("Science"))
        assertFalse(RulesetCache.getVanillaRuleset().buildings.getValue("Monument").matchesFilter("Science"))
        val reset = QuickTweaksRules.candidate(json().toJson(edited), QuickTweaks())
        assertFalse(reset.ruleset.buildings.getValue("Monument").matchesFilter("Science"))
        assertTrue(apply(reset, listOf(entry("Building", "Monument", "Science", 9.0)))
            .ruleset.buildings.getValue("Monument").matchesFilter("Science"))
    }
}