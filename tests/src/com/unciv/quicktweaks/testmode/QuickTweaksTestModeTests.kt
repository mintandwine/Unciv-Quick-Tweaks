package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.AlertType
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.PopupAlert
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.tech.Technology
import com.unciv.models.stats.Stat
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch2.AbilityRule
import com.unciv.quicktweaks.batch3.AccessRule
import com.unciv.quicktweaks.batch4.WaterAccessRule
import com.unciv.quicktweaks.testmode.*
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksTestModeTests {
    @Before fun setup() {
        TestGame() // Initialize native headless game globals independently of test order.
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)
    }
    private fun campaign(params: GameParameters = GameParameters().apply {
        numberOfCityStates = 0; players.clear(); players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
    }) = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
    private fun enable(game: GameInfo) { (game.quickTweaks ?: QuickTweaks().also { game.quickTweaks = it }).testMode = TestModeRule() }
    private fun rejects(action: () -> Unit) { try { action(); fail("Expected rejection") } catch (_: IllegalArgumentException) {} }

    @Test fun grantsAreExplicitPersonalAndRequireEnabledSinglePlayer() {
        val game = campaign(); val human = game.getCurrentPlayerCivilization(); val ai = game.civilizations.first { it.civName == "Greece" }
        val initial = human.gold; val other = ai.gold
        rejects { TestMode.grantGold(game) }; assertEquals(initial, human.gold)
        enable(game); assertTrue(TestMode.enabled(human)); assertFalse(TestMode.enabled(ai))
        TestMode.grantGold(game); assertEquals(initial + 10000, human.gold); assertEquals(other, ai.gold)
        assertFalse(game.gameParameters.godMode)
        game.gameParameters.isOnlineMultiplayer = true
        rejects { TestMode.grantGold(game) }; assertFalse(TestMode.purchaseMovement(human))
    }
    @Test fun cultureGrantEnablesNativePoliciesAndGeneralWithoutPresetReplay() {
        val game=campaign();val human=game.getCurrentPlayerCivilization();val ai=game.civilizations.first { it.civName=="Greece" }
        val settler=human.units.getCivUnits().first { it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity) }
        human.addCity(settler.getTile().position);settler.destroy()
        val before=human.policies.storedCulture;val aiCulture=ai.policies.storedCulture;val contests=human.totalCultureForContests
        rejects { TestMode.grantCulture(game) };assertEquals(before,human.policies.storedCulture)
        enable(game);TestMode.grantCulture(game)
        assertEquals(before+10000,human.policies.storedCulture);assertEquals(contests+10000,human.totalCultureForContests)
        assertEquals(aiCulture,ai.policies.storedCulture);assertTrue(human.policies.canAdoptPolicy());assertTrue(human.policies.shouldOpenPolicyPicker)
        for(name in listOf("Honor","Warrior Code")) {
            val policy=game.ruleset.policies.getValue(name);assertTrue(human.policies.isAdoptable(policy));human.policies.adopt(policy)
        }
        assertTrue(human.units.getCivUnits().any { it.name=="Great General" })
        val culture=human.policies.storedCulture;val preset=QuickTweaksCatalog.capture(game,"Culture permission only")
        val applied=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,true))
        assertEquals(culture,applied.getCurrentPlayerCivilization().policies.storedCulture)
        val reset=QuickTweaksRules.candidate(json().toJson(applied),QuickTweaks())
        assertEquals(culture,reset.getCurrentPlayerCivilization().policies.storedCulture)
        assertEquals(1,reset.getCurrentPlayerCivilization().units.getCivUnits().count { it.name=="Great General" })
        human.policies.storedCulture=Int.MAX_VALUE;rejects { TestMode.grantCulture(game) };assertEquals(Int.MAX_VALUE,human.policies.storedCulture)
        human.policies.storedCulture=0;human.totalCultureForContests=Int.MAX_VALUE
        rejects { TestMode.grantCulture(game) };assertEquals(0,human.policies.storedCulture)
        game.gameParameters.isOnlineMultiplayer=true;rejects { TestMode.grantCulture(game) }
    }
    @Test fun researchGrantsOnlySelectedClosureKeepsExistingAlertsAndFreeTechs() {
        val game = campaign(); enable(game); val human = game.getCurrentPlayerCivilization()
        val before = human.tech.techsResearched.toSet(); val free = human.tech.freeTechs
        val old = PopupAlert(AlertType.TechResearched, "Agriculture"); human.popupAlerts.add(old)
        val expected = HashSet<String>()
        fun visit(name: String) { if(expected.add(name)) game.ruleset.technologies.getValue(name).prerequisites.forEach { visit(it) } }
        visit("Optics")
        TestMode.research(game, "Optics")
        assertEquals(before + expected, human.tech.techsResearched.toSet())
        assertEquals(free, human.tech.freeTechs); assertTrue(human.popupAlerts.contains(old))
        assertEquals(1, human.popupAlerts.count { it.type == AlertType.TechResearched })
        val alerts = human.popupAlerts.toList(); TestMode.research(game, "Optics")
        assertEquals(alerts, human.popupAlerts.toList()); assertFalse(human.tech.isResearched("Writing"))
    }
    @Test fun malformedTechnologyPlansAndGoldOverflowFailBeforeChangingState() {
        val game = campaign(); enable(game); val human = game.getCurrentPlayerCivilization()
        val before = human.tech.techsResearched.toSet()
        val broken = Technology().apply { name = "Broken"; prerequisites.addAll(listOf("Writing", "Missing")) }
        game.ruleset.technologies[broken.name] = broken
        try { TestMode.research(game, "Broken"); fail("Missing technology") } catch (_: IllegalStateException) {}
        assertEquals(before, human.tech.techsResearched.toSet())
        game.ruleset.technologies["Cycle"] = Technology().apply { name="Cycle"; prerequisites.add("Cycle") }
        rejects { TestMode.research(game, "Cycle") }; assertEquals(before, human.tech.techsResearched.toSet())
        rejects { TestMode.research(game, "Future Tech") }; assertEquals(before, human.tech.techsResearched.toSet())
        human.addGold(Int.MAX_VALUE); rejects { TestMode.grantGold(game) }; assertEquals(Int.MAX_VALUE, human.gold)
    }
    @Test fun actualPurchasesKeepCostsAndMovementOptionOnlyAffectsFutureHumanPurchases() {
        val test = TestGame(); test.makeHexagonalMap(8, "Grassland")
        val human = test.addCiv(isPlayer = true); val city = test.addCity(human, test.getTile(0,0))
        val ai = test.addCiv(); val other = test.addCity(ai, test.getTile(6,0))
        human.addGold(10000); ai.addGold(10000)
        fun buy(target: com.unciv.logic.city.City): com.unciv.logic.map.mapunit.MapUnit {
            val cost = test.ruleset.units.getValue("Warrior").getStatBuyCost(target, Stat.Gold)!!
            val gold = target.civ.gold
            assertTrue(target.cityConstructions.purchaseConstruction("Warrior", -1, false))
            assertEquals(gold-cost, target.civ.gold)
            return target.civ.units.getCivUnits().last()
        }
        val first = buy(city); assertEquals(0f, first.currentMovement)
        enable(test.gameInfo); val active = buy(city); assertTrue(active.currentMovement > 0f)
        assertEquals(0f, first.currentMovement); assertEquals(0f, buy(other).currentMovement)
        test.gameInfo.quickTweaks!!.testMode!!.purchasedUnitsMove = false
        assertEquals(0f, buy(city).currentMovement)
        test.gameInfo.quickTweaks!!.testMode = null
        assertEquals(0f, buy(city).currentMovement); assertTrue(active.currentMovement > 0f)
        assertFalse(test.gameInfo.gameParameters.godMode)
    }
    @Test fun mixedPresetSaveReloadDeepCopyAndResetNeverRepeatGrants() {
        val game = campaign(); val base = game.ruleset.units.getValue("Warrior")
        val ability = AbilityRule().apply { effects.add("[1] Movement") }; val access = AccessRule().apply { targets.add("Hoplite") }
        val patch = QuickTweaks().apply {
            units["Warrior"] = UnitStatOverride().apply { sourceFingerprint = QuickTweaksRules.fingerprint(base); strength = base.strength+1 }
            objects["Building/Granary"] = ObjectStatOverride().apply { values["Gold"] = 2.0 }
            TileRules.upsert(this, TileRules.oasis()); abilityRules[ability.id]=ability; accessRules[access.id]=access
            waterAccess=WaterAccessRule(); testMode=TestModeRule()
        }
        val edited = QuickTweaksRules.candidate(json().toJson(game), patch)
        TestMode.grantGold(edited); TestMode.research(edited, "Optics")
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(edited))
        assertEquals(1000011, loaded.version.number)
        val preset = QuickTweaksCatalog.capture(loaded, "All features")
        assertEquals(6, preset.formatVersion); assertEquals(7, preset.entries.size)
        val entry = preset.entries.single { it.testMode != null }
        entry.copy().testMode!!.purchasedUnitsMove=false; assertTrue(entry.testMode!!.purchasedUnitsMove)
        val reapplied = QuickTweaksRules.candidate(json().toJson(loaded), QuickTweaksCatalog.applyEntries(loaded, preset.entries, true))
        assertEquals(loaded.getCurrentPlayerCivilization().gold, reapplied.getCurrentPlayerCivilization().gold)
        assertEquals(loaded.getCurrentPlayerCivilization().tech.techsResearched, reapplied.getCurrentPlayerCivilization().tech.techsResearched)
        val reset = reapplied.quickTweaks!!.copy(); QuickTweaksCatalog.remove(reset, entry)
        assertNull(reset.testMode); assertNotNull(reset.waterAccess); assertEquals(1,reset.abilityRules.size)
        val clean = QuickTweaksRules.candidate(json().toJson(reapplied), QuickTweaks())
        UncivFiles.gameInfoToString(clean)
        assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION, clean.version)
        assertEquals(reapplied.getCurrentPlayerCivilization().gold, clean.getCurrentPlayerCivilization().gold)
        assertTrue(clean.getCurrentPlayerCivilization().tech.isResearched("Optics"))
        val other = campaign(); val gold=other.getCurrentPlayerCivilization().gold
        val applied = QuickTweaksRules.candidate(json().toJson(other), QuickTweaksCatalog.applyEntries(other, preset.entries, true))
        assertEquals(gold, applied.getCurrentPlayerCivilization().gold); assertFalse(applied.getCurrentPlayerCivilization().tech.isResearched("Optics"))
    }
    @Test fun bothDownloadedRulesetsUseNativeResearchAndConfigurationRoundTrip() {
        val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")) {
            val source=Ruleset().apply { name=folder; load(FileHandle(root).child(folder).child("jsons")) }; RulesetCache[folder]=source
            try {
                val game=campaign(GameParameters().apply {
                    baseRuleset=folder; startingEra=source.eras.values.minBy { it.eraNumber }.name
                    speed=source.speeds.keys.first(); difficulty=source.difficulties.keys.first(); numberOfCityStates=0; players.clear()
                    source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index,n -> players.add(Player(n.name,if(index==0) PlayerType.Human else PlayerType.AI)) }
                }); enable(game)
                val civ=game.getCurrentPlayerCivilization(); val gold=civ.gold
                TestMode.grantGold(game); assertEquals(gold+10000,civ.gold)
                val tech=game.ruleset.technologies.values.first { !it.isContinuallyResearchable() && !civ.tech.isResearched(it.name) }
                TestMode.research(game,tech.name); assertTrue(civ.tech.isResearched(tech.name))
                val loaded=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
                assertTrue(loaded.quickTweaks!!.testMode!!.purchasedUnitsMove)
                assertTrue(QuickTweaksCatalog.preview(loaded,QuickTweaksCatalog.capture(loaded,"Test tools")).all { it.problem==null })
            } finally { RulesetCache.remove(folder) }
        }
    }
}