package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch2.*
import com.unciv.quicktweaks.storage.QuickTweaksSaveRetention
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksAbilityTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame(); UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)
    }
    private fun enable(test: TestGame, rule: AbilityRule) {
        val tweaks = test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks = it }
        assertNull(AbilityRules.validationError(rule, test.ruleset))
        tweaks.abilityRules[rule.id] = rule.copy()
        test.gameInfo.civilizations.forEach { civ -> civ.units.getCivUnits().forEach { it.updateUniques() } }
    }
    private fun campaign(): GameInfo {
        val params = GameParameters().apply {
            numberOfCityStates = 0; players.clear()
            players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
        }
        return GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
    }
    private fun edited(game: GameInfo, rule: AbilityRule): GameInfo {
        val tweaks = game.quickTweaks?.copy() ?: QuickTweaks()
        tweaks.abilityRules[rule.id] = rule.copy()
        return QuickTweaksRules.candidate(json().toJson(game), tweaks)
    }

    @Test fun goldenAgeChangesRealPostAttackMovementImmediatelyWithoutReloadOrFreeMovement() {
        val test = TestGame(); UncivGame.Current.files = UncivFiles(Gdx.files)
        test.makeHexagonalMap(6, "Grassland")
        val human = test.addCiv(isPlayer = true); val enemy = test.addCiv()
        test.addCity(human, test.getTile(-4, 0)); test.addCity(enemy, test.getTile(4, 0))
        val attacker = test.addUnit("Archer", human, test.getTile(0, 0))
        val defender = test.addUnit("Warrior", enemy, test.getTile(1, 0))
        enable(test, AbilityRules.goldenAgeTemplate())
        for (golden in listOf(false, true, false)) {
            human.goldenAges.turnsLeftForCurrentGoldenAge = if (golden) 3 else 0
            attacker.currentMovement = 2f; attacker.attacksThisTurn = 0; defender.health = 100
            assertEquals(golden, attacker.hasUnique(UniqueType.CanMoveAfterAttacking))
            Battle.attack(MapUnitCombatant(attacker), MapUnitCombatant(defender))
            assertEquals(if (golden) 1f else 0f, attacker.currentMovement, 0f)
        }
    }

    @Test fun technologyTerrainWarAndGoldenAgeConditionsCombineAndSwitchLive() {
        val test = TestGame(); UncivGame.Current.files = UncivFiles(Gdx.files)
        test.makeHexagonalMap(4, "Grassland")
        val human = test.addCiv(isPlayer = true); val enemy = test.addCiv()
        val unit = test.addUnit("Warrior", human, test.getTile(0, 0))
        test.addCity(enemy, test.getTile(3, 0))
        human.diplomacyFunctions.makeCivilizationsMeet(enemy)
        enable(test, AbilityRules.goldenAgeTemplate().apply {
            conditions.add("after discovering [Writing]"); conditions.add("in [Grassland] tiles"); conditions.add("when at war")
        })
        human.goldenAges.turnsLeftForCurrentGoldenAge = 2
        assertFalse(unit.hasUnique(UniqueType.CanMoveAfterAttacking))
        human.tech.addTechnology("Writing")
        assertFalse(unit.hasUnique(UniqueType.CanMoveAfterAttacking))
        human.getDiplomacyManager(enemy)!!.declareWar()
        assertTrue(unit.hasUnique(UniqueType.CanMoveAfterAttacking))
        unit.getTile().baseTerrain = "Desert"; unit.getTile().setTerrainTransients()
        assertFalse(unit.hasUnique(UniqueType.CanMoveAfterAttacking))
    }

    @Test fun unitGroupsIncludeModUnitsButExcludeOtherOwnersAndCiviliansAndRebindOnTransfer() {
        val test = TestGame(); UncivGame.Current.files = UncivFiles(Gdx.files)
        test.makeHexagonalMap(4, "Grassland")
        val human = test.addCiv(isPlayer = true); val enemy = test.addCiv()
        val custom = test.createBaseUnit("Sword").apply { strength = 12; movement = 2 }
        val modUnit = test.addUnit(custom.name, human, test.getTile(0, 0))
        val ai = test.addUnit("Warrior", enemy, test.getTile(2, 0))
        val worker = test.addUnit("Worker", human, test.getTile(1, 0))
        enable(test, AbilityRule().apply { effects.add("[1] Movement") })
        assertEquals(3, test.addUnit(custom.name, human, test.getTile(0, 1)).getMaxMovement())
        assertEquals(3, modUnit.getMaxMovement()); assertEquals(2, ai.getMaxMovement()); assertEquals(2, worker.getMaxMovement())
        human.units.removeUnit(modUnit); modUnit.assignOwner(enemy)
        assertEquals(2, modUnit.getMaxMovement())
    }

    @Test fun cachedTraitsAreOfferedOnlyUnconditionallyAndOriginalTraitsStayAfterReset() {
        val test = TestGame(); test.makeHexagonalMap(3, "Grassland")
        val civ = test.addCiv(isPlayer = true)
        val unit = test.addUnit("Warrior", civ, test.getTile(0, 0))
        val scout = test.addUnit("Scout", civ, test.getTile(1, 0))
        scout.promotions.addPromotion("Ignore terrain cost", isFree = true)
        val rule = AbilityRule().apply { effects.add("Ignores Zone of Control") }
        enable(test, rule)
        assertTrue(unit.cache.ignoresZoneOfControl)
        assertTrue(unit.matchesFilter("Ignores Zone of Control"))
        assertNotNull(AbilityRules.validationError(rule.copy().apply { conditions.add("during a Golden Age") }, test.ruleset))
        test.gameInfo.quickTweaks!!.abilityRules.clear(); unit.updateUniques(); scout.updateUniques()
        assertFalse(unit.cache.ignoresZoneOfControl); assertTrue(scout.cache.ignoresTerrainCost)
    }

    @Test fun borrowingUsesLoadedContentAndEditsValuesWithoutCopyingStatsOrMutatingDonors() {
        val test = TestGame()
        val promotion = test.createUnitPromotion("[35]% Strength", "Can move after attacking")
        val rule = AbilityRule().apply { scope = "all" }
        val choices = AbilityRules.library(rule, test.ruleset, "Promotion", promotion.name)
        assertTrue(choices.any { it.text == "Can move after attacking" && it.sources.contains("Promotion: " + promotion.name) })
        assertTrue(choices.any { it.text == "[35]% Strength" })
        assertEquals("[45]% Strength <vs cities>", AbilityRules.editValues("[35]% Strength <vs cities>", listOf("45")))
        val before = promotion.uniques.toList()
        rule.effects.addAll(choices.map { it.text })
        assertEquals(before, promotion.uniques)
        assertNull(AbilityRules.validationError(rule, test.ruleset))
        assertNotNull(AbilityRules.effectProblem("[bad]% Strength", "Unit", emptyList(), test.ruleset))
    }

    @Test fun existingPromotionCanReceiveExtraEffectsWithoutChangingItsTreeOrOtherUnits() {
        val test = TestGame(); test.makeHexagonalMap(3, "Grassland")
        val human = test.addCiv(isPlayer = true)
        val promotion = test.createUnitPromotion()
        val unit = test.addUnit("Warrior", human, test.getTile(0, 0))
        val other = test.addUnit("Warrior", human, test.getTile(1, 0))
        unit.promotions.addPromotion(promotion.name)
        enable(test, AbilityRule().apply { kind = "Promotion"; target = promotion.name; effects.add("Can move after attacking") })
        assertTrue(unit.hasUnique(UniqueType.CanMoveAfterAttacking)); assertFalse(other.hasUnique(UniqueType.CanMoveAfterAttacking))
        assertTrue(promotion.uniques.isEmpty())
    }

    @Test fun definitionAbilitiesComposeWithNumericEditsAndResetWithoutSharedCacheMutation() {
        val game = campaign()
        val player = game.getCurrentPlayerCivilization()
        val settler = player.units.getCivUnits().first { it.hasUnique(UniqueType.FoundCity) }
        player.addCity(settler.getTile().position); settler.destroy()
        val original = game.ruleset.buildings.getValue("Monument").uniques.toList()
        val tweaks = QuickTweaks().apply {
            objects["Building/Monument"] = ObjectStatOverride().apply { values["Culture"] = 8.0 }
            for ((kind, target, effect) in listOf(Triple("Building", "Monument", "[+2 Science]"),
                Triple("Nation", "Rome", "[10]% [Science]"), Triple("Improvement", "Farm", "[+2 Food]"))) {
                val rule = AbilityRule().apply { this.kind = kind; this.target = target; scope = "all"; effects.add(effect) }
                abilityRules[rule.id] = rule
            }
        }
        val edited = QuickTweaksRules.candidate(json().toJson(game), tweaks)
        val city = edited.getCurrentPlayerCivilization().cities.first()
        assertEquals(8f, edited.ruleset.buildings.getValue("Monument").getStats(city).culture, 0f)
        assertEquals(2f, edited.ruleset.buildings.getValue("Monument").getStats(city).science, 0f)
        assertTrue(edited.ruleset.nations.getValue("Rome").uniques.contains("[10]% [Science]"))
        assertTrue(edited.ruleset.tileImprovements.getValue("Farm").uniques.contains("[+2 Food]"))
        val editedCiv = edited.getCurrentPlayerCivilization()
        val tile = edited.tileMap.values.first { it.isLand && !it.isCityCenter() && it.resource == null }
        tile.improvement = "Farm"
        val baselineFood = game.ruleset.tileImprovements.getValue("Farm").food
        assertEquals(baselineFood + 2f, tile.stats.getTileStatsBreakdown(null, editedCiv).first { it.first == "Farm" }.second.food, 0f)
        assertEquals(original, game.ruleset.buildings.getValue("Monument").uniques)
        assertEquals(original, RulesetCache.getVanillaRuleset().buildings.getValue("Monument").uniques)
        val again = QuickTweaksRules.candidate(json().toJson(edited), tweaks)
        assertEquals(1, again.ruleset.buildings.getValue("Monument").uniques.count { it == "[+2 Science]" })
        val reset = QuickTweaksRules.candidate(json().toJson(again), QuickTweaks())
        assertEquals(original, reset.ruleset.buildings.getValue("Monument").uniques)
    }

    @Test fun savePresetRoundtripPersonalScopePortabilityEditingResetAndReapply() {
        val original = campaign()
        val rule = AbilityRules.goldenAgeTemplate()
        val current = edited(original, rule)
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(current))
        assertEquals(1000008, loaded.version.number)
        val preset = QuickTweaksCatalog.capture(loaded, "Abilities")
        assertEquals(3, preset.formatVersion)
        assertNull(QuickTweaksCatalog.preview(original, preset).single().problem)
        val serialized = json().fromJson(QuickTweaksPreset::class.java, json().toJson(preset))
        val restoredTweaks = QuickTweaksCatalog.applyEntries(original, serialized.entries, true)
        restoredTweaks.abilityRules.getValue(rule.id).effects.add("[1] Movement")
        assertEquals(1, loaded.quickTweaks!!.abilityRules.getValue(rule.id).effects.size)
        val entry = QuickTweaksCatalog.entries(loaded).single()
        val reset = loaded.quickTweaks!!.copy(); QuickTweaksCatalog.remove(reset, entry)
        val noRules = QuickTweaksRules.candidate(json().toJson(loaded), reset)
        assertFalse(noRules.quickTweaks!!.hasChanges())
        UncivFiles.gameInfoToString(noRules); assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_NUMBER, noRules.version.number)
        val reapply = QuickTweaksRules.candidate(json().toJson(noRules), QuickTweaksCatalog.applyEntries(noRules, serialized.entries, false))
        assertEquals("my", reapply.quickTweaks!!.abilityRules.getValue(rule.id).scope)
        serialized.entries.single().abilityRule!!.target = "unit:Missing mod unit"
        assertNotNull(QuickTweaksCatalog.preview(original, serialized).single().problem)
    }

    @Test fun unsupportedEventsAndMissingParametersAreRejectedBeforeChangingLiveGame() {
        val original = campaign(); val snapshot = json().toJson(original)
        val rule = AbilityRules.goldenAgeTemplate().apply { effects.add("Gain [100] Gold") }
        assertNotNull(AbilityRules.validationError(rule, original.ruleset))
        try { edited(original, rule); fail("Unsupported effects require review") }
        catch (ex: QuickTweaksReviewException) { assertTrue(ex.issues.containsKey("AbilityRule/" + rule.id)) }
        assertEquals(snapshot, json().toJson(original))
        assertNotNull(AbilityRules.validationError(AbilityRules.goldenAgeTemplate().apply {
            conditions.add("after discovering [Missing technology]")
        }, original.ruleset))
    }

    @Test fun contentRulesetsUseTheirOwnUnitNamesAndPassiveSources() {
        val root = FileHandle("../../..").file().canonicalFile
        for (folderName in listOf("DeCiv-Redux-7.4", "Fantasia-3.2")) {
            val file = FileHandle(root).child(folderName).child("jsons")
            val source = Ruleset().apply { name = folderName; load(file) }
            val base = RulesetCache.getComplexRuleset(source, emptyList())
            val target = base.units.values.first { it.strength > 0 }
            val rule = AbilityRule().apply { scope = "all"; this.target = "unit:" + target.name; effects.add("Can move after attacking") }
            assertNull(AbilityRules.validationError(rule, base))
            assertEquals("Unit: " + target.name, AbilityRules.targetLabel(rule, base))
            assertTrue(AbilityRules.library(rule, base, "All content").isNotEmpty())
        }
    }

    @Test fun reviewedAutomaticCopiesShareTheEditedLimitAndManualProtection() {
        val folder = FileHandle(java.nio.file.Files.createTempDirectory("quick-tweaks-reviewed-").toFile())
        try {
            for (i in 1..7) folder.child("Quick Tweaks reviewed-170000000000" + i).writeString("review-" + i, false)
            val settings = GameSettings().apply { quickTweaksEditedSavesToKeep = 2 }
            QuickTweaksSaveRetention.protectManualSave(settings, "Quick Tweaks reviewed-1700000000001")
            assertEquals(4, QuickTweaksSaveRetention.prune(folder, settings))
            assertEquals(3, folder.list().size)
            assertTrue(folder.child("Quick Tweaks reviewed-1700000000001").exists())
        } finally { folder.deleteDirectory() }
    }
}
