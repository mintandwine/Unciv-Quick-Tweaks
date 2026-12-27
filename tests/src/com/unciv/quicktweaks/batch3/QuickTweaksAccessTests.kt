package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.UpgradeUnitAction
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.batch3.*
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import com.unciv.ui.screens.pickerscreens.PromotionTree
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsUpgrade
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksAccessTests {
    @Before fun setup() {
        UncivGame.Current = UncivGame(); UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files); RulesetCache.loadRulesets(noMods = true)
    }
    private fun fixture(): TestGame = TestGame().also {
        UncivGame.Current.files = UncivFiles(Gdx.files); it.makeHexagonalMap(6, "Grassland")
    }
    private fun enable(test: TestGame, rule: AccessRule) {
        assertNull(AccessRules.problem(rule, test.ruleset))
        val tweaks = test.gameInfo.quickTweaks ?: QuickTweaks().also { test.gameInfo.quickTweaks = it }
        tweaks.accessRules[rule.id] = rule.copy()
    }
    private fun campaign(params: GameParameters = GameParameters().apply {
        numberOfCityStates = 0; players.clear(); players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
    }) = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))

    @Test fun coldDefinitionsValidateJaguarLegionAndManyUpgradeTargetsWithoutGameplayTransients() {
        val game = campaign()
        val cold = QuickTweaksCatalog.baseline(game)
        cold.units.replaceAll { _, unit -> QuickTweaksRules.copyUnit(unit) }
        assertThrows(UninitializedPropertyAccessException::class.java) { cold.units.getValue("Warrior").type }
        val rule = AccessRule().apply { type = "upgrade"; source = "Warrior" }
        for (targets in listOf(listOf("Jaguar"), listOf("Legion"), listOf("Jaguar", "Legion", "Hoplite", "Spearman", "Archer", "Horseman", "Catapult", "Swordsman"))) {
            rule.targets = ArrayList(targets)
            assertNull(AccessRules.problem(rule, cold))
            game.quickTweaks = QuickTweaks().apply { accessRules[rule.id] = rule.copy() }
            assertTrue(AccessRules.issues(game, cold).isEmpty())
        }
        rule.targets = arrayListOf("Trireme")
        assertNotNull(AccessRules.problem(rule, cold))
        cold.units.getValue("Trireme").unitType = "Missing type"
        assertTrue(AccessRules.problem(rule, cold)!!.contains("type is missing"))
    }

    @Test fun borrowedTrainingChangesOnlyNationRestrictionAndScopeAndCanBeRevoked() {
        val test = fixture(); val human = test.addCiv(test.ruleset.nations.getValue("Rome"), true)
        val ai = test.addCiv(test.ruleset.nations.getValue("Egypt"))
        val hoplite = test.ruleset.units.getValue("Hoplite")
        fun reasons(civ: com.unciv.logic.civilization.Civilization) = hoplite.getRejectionReasons(civ).map { it.type }.toSet()
        val before = reasons(human); assertTrue(RejectionReasonType.UniqueToOtherNation in before)
        val definition = QuickTweaksRules.fingerprint(hoplite)
        enable(test, AccessRule().apply { targets.add("Hoplite") })
        assertEquals(before - RejectionReasonType.UniqueToOtherNation, reasons(human))
        assertTrue(RejectionReasonType.UniqueToOtherNation in reasons(ai))
        assertEquals(definition, QuickTweaksRules.fingerprint(hoplite))
        human.tech.addTechnology("Bronze Working")
        val city = test.addCity(human, test.getTile(0, 0))
        assertTrue(city.cityConstructions.getConstructableUnits().any { it.name == "Hoplite" })
        assertTrue(city.cityConstructions.getConstructableUnits().any { it.name == "Spearman" })
        test.gameInfo.quickTweaks!!.accessRules.clear()
        assertEquals(before - RejectionReasonType.RequiresTech, reasons(human))
    }

    @Test fun sharedStateTechnologyAndRelationshipConditionsSwitchLiveForBothAdapters() {
        val test = fixture(); val human = test.addCiv(isPlayer = true); val other = test.addCiv()
        test.addCity(other, test.getTile(4, 0)); human.diplomacyFunctions.makeCivilizationsMeet(other)
        val unit = test.addUnit("Warrior", human, test.getTile(0, 0))
        val perk = test.createUnitPromotion("[15]% Strength").apply { unitTypes = listOf("Archery") }
        val condition = AccessConditions().apply { state = "During a Golden Age"; technology = "Writing"; relationship = "friendship"; otherNation = other.civName }
        enable(test, AccessRule().apply { targets.add("Hoplite"); conditions = condition.copy() })
        enable(test, AccessRule().apply { type = "promotion"; targets.add(perk.name); conditions = condition.copy() })
        assertFalse(UnitAccess.canTrain(human, "Hoplite")); assertFalse(unit.promotions.getAvailablePromotions().any { it.name == perk.name })
        human.goldenAges.turnsLeftForCurrentGoldenAge = 3; human.tech.addTechnology("Writing")
        assertFalse(UnitAccess.canTrain(human, "Hoplite"))
        other.getDiplomacyManager(human)!!.setFlag(DiplomacyFlags.DeclarationOfFriendship, 20)
        assertTrue(UnitAccess.canTrain(human, "Hoplite")); assertTrue(unit.promotions.getAvailablePromotions().any { it.name == perk.name })
        human.goldenAges.turnsLeftForCurrentGoldenAge = 0
        assertFalse(UnitAccess.canTrain(human, "Hoplite")); assertFalse(unit.promotions.getAvailablePromotions().any { it.name == perk.name })
    }

    @Test fun originalCapitalConditionUsesCurrentOwnershipAndFounderNotCurrentCapital() {
        val test = fixture(); val human = test.addCiv(isPlayer = true); val donor = test.addCiv()
        val city = test.addCity(human, test.getTile(0, 0)); city.isOriginalCapital = true; city.foundingCivObject = donor
        val condition = AccessConditions().apply { relationship = "capital"; otherNation = donor.civName }
        assertTrue(condition.matches(human)); city.isOriginalCapital = false; assertFalse(condition.matches(human))
        city.isOriginalCapital = true; city.foundingCivObject = human; assertFalse(condition.matches(human))
    }

    @Test fun additionalUpgradeChoicesKeepDefaultAndActuallyUpgradeWithNativeCostAndStats() {
        val test = fixture(); val human = test.addCiv(test.ruleset.nations.getValue("Rome"), true)
        val city = test.addCity(human, test.getTile(0, 0))
        for (tech in test.ruleset.technologies.keys) human.tech.addTechnology(tech)
        human.addGold(10000)
        val unit = test.addUnit("Spearman", human, city.getCenterTile())
        val native = UnitActionsUpgrade.getUpgradeActions(unit).filterIsInstance<UpgradeUnitAction>().map { it.unitToUpgradeTo.name }.toList()
        enable(test, AccessRule().apply { type = "upgrade"; source = "Spearman"; targets.addAll(listOf("Hoplite", "Battering Ram")) })
        val actions = UnitActionsUpgrade.getUpgradeActions(unit).filterIsInstance<UpgradeUnitAction>().toList()
        assertTrue(actions.map { it.unitToUpgradeTo.name }.containsAll(native + listOf("Hoplite", "Battering Ram")))
        assertEquals(actions.size, actions.map { it.unitToUpgradeTo.name }.distinct().size)
        assertFalse(UnitAccess.canTrain(human, "Hoplite"))
        val action = actions.first { it.unitToUpgradeTo.name == "Hoplite" }; assertNotNull(action.action)
        val id = unit.id; val gold = human.gold
        action.action!!.invoke()
        val upgraded = human.units.getCivUnits().first { it.id == id }
        assertEquals("Hoplite", upgraded.name); assertEquals(gold - action.goldCostOfUpgrade, human.gold)
        assertEquals(0f, upgraded.currentMovement, 0f)
        test.gameInfo.quickTweaks!!.accessRules.clear(); assertEquals("Hoplite", upgraded.name)
    }

    @Test fun borrowedEquivalentUpgradeDoesNotReplaceOwnUniqueAndLosesAccessWhenConditionEnds() {
        val test = fixture(); val human = test.addCiv(test.ruleset.nations.getValue("Rome"), true)
        val city = test.addCity(human, test.getTile(0, 0)); human.tech.addTechnology("Iron Working"); human.addGold(10000)
        val unit = test.addUnit("Warrior", human, city.getCenterTile())
        val rule = AccessRule().apply { targets.add("Mohawk Warrior"); conditions.state = "During a Golden Age" }
        enable(test, rule); human.goldenAges.turnsLeftForCurrentGoldenAge = 2
        val actions = UnitActionsUpgrade.getUpgradeActions(unit).filterIsInstance<UpgradeUnitAction>().toList()
        assertTrue(actions.any { it.unitToUpgradeTo.name == "Legion" })
        assertTrue(actions.any { it.unitToUpgradeTo.name == "Mohawk Warrior" })
        assertEquals("Legion", human.getEquivalentUnit("Swordsman").name)
        val borrowed = actions.first { it.unitToUpgradeTo.name == "Mohawk Warrior" }
        human.goldenAges.turnsLeftForCurrentGoldenAge = 0
        assertFalse(UnitAccess.extraTargets(unit).contains("Mohawk Warrior"))
        borrowed.action?.invoke(); assertFalse(unit.isDestroyed)
    }

    @Test fun upgradeRequirementsAndSelfDomainAndCycleValidationStayEnforced() {
        val test = fixture(); val human = test.addCiv(isPlayer = true)
        val unit = test.addUnit("Warrior", human, test.getTile(0, 0))
        enable(test, AccessRule().apply { type = "upgrade"; source = "Warrior"; targets.add("Swordsman") })
        assertFalse(unit.upgrade.canUpgrade(test.ruleset.units.getValue("Swordsman")))
        assertNotNull(AccessRules.problem(AccessRule().apply { type = "upgrade"; source = "Warrior"; targets.add("Warrior") }, test.ruleset))
        assertNotNull(AccessRules.problem(AccessRule().apply { type = "upgrade"; source = "Warrior"; targets.add("Trireme") }, test.ruleset))
        val cycle = AccessRule().apply { type = "upgrade"; source = "Swordsman"; targets.add("Warrior") }
        enable(test, cycle); assertTrue(AccessRules.issues(test.gameInfo, test.ruleset).containsKey("AccessRule/" + cycle.id))
    }

    @Test fun promotionsHaveRealTreePrerequisitesXpCostAndKeepEarnedPerksAfterReset() {
        val test = fixture(); val human = test.addCiv(isPlayer = true)
        val unit = test.addUnit("Warrior", human, test.getTile(0, 0))
        val first = test.createUnitPromotion("[15]% Strength").apply { unitTypes = listOf("Archery") }
        val second = test.createUnitPromotion("[30]% Strength").apply { unitTypes = listOf("Archery"); prerequisites = listOf(first.name) }
        enable(test, AccessRule().apply { type = "promotion"; targets.add(second.name) })
        val tree = PromotionTree(unit)
        assertTrue(tree.possiblePromotions.any { it.name == second.name })
        assertEquals(listOf(first.name, second.name), tree.getPathTo(second).map { it.name })
        assertTrue(unit.promotions.getAvailablePromotions().any { it.name == first.name })
        assertFalse(unit.promotions.getAvailablePromotions().any { it.name == second.name })
        unit.promotions.XP = 30; assertTrue(tree.canBuyUpTo(second))
        unit.promotions.addPromotion(first.name); unit.promotions.addPromotion(second.name)
        assertEquals(0, unit.promotions.XP)
        test.gameInfo.quickTweaks!!.accessRules.clear()
        assertTrue(unit.promotions.promotions.containsAll(listOf(first.name, second.name)))
        assertTrue(unit.hasUnique(UniqueType.Strength))
        assertEquals(listOf("Archery"), second.unitTypes); assertEquals(listOf(first.name), second.prerequisites)
    }

    @Test fun promotionRootModeIsScopedAndNativeAvailabilityConditionsAreNotBypassed() {
        val test = fixture(); val human = test.addCiv(isPlayer = true); val ai = test.addCiv()
        val unit = test.addUnit("Warrior", human, test.getTile(0, 0)); val enemy = test.addUnit("Warrior", ai, test.getTile(2, 0))
        val first = test.createUnitPromotion().apply { unitTypes = listOf("Archery") }
        val perk = test.createUnitPromotion("Only available <after discovering [Writing]>").apply { unitTypes = listOf("Archery"); prerequisites = listOf(first.name) }
        enable(test, AccessRule().apply { type = "promotion"; targets.add(perk.name); asRoots = true })
        assertFalse(unit.promotions.getAvailablePromotions().any { it.name == perk.name })
        human.tech.addTechnology("Writing")
        assertTrue(unit.promotions.getAvailablePromotions().any { it.name == perk.name })
        assertFalse(enemy.promotions.getAvailablePromotions().any { it.name == perk.name })
        assertTrue(PromotionTree(unit).getPathTo(perk).single().prerequisites.isEmpty())
        assertEquals(listOf(first.name), perk.prerequisites)
    }

    @Test fun allBatchesSharePresetRoundtripResetAndIndependentSavedCopies() {
        val game = campaign(); val patch = QuickTweaks()
        val entry = QuickTweakEntry().apply { kind = "Unit"; name = "Warrior"; values["Strength"] = 17.0 }
        patch.units.putAll(QuickTweaksCatalog.applyEntries(game, listOf(entry), false).units)
        val tile = TileRules.oasis(); patch.tileRules[tile.id] = tile
        val ability = AbilityRules.goldenAgeTemplate(); patch.abilityRules[ability.id] = ability
        for (rule in listOf(AccessRule().apply { targets.add("Hoplite") },
            AccessRule().apply { type = "upgrade"; source = "Warrior"; targets.add("Hoplite") },
            AccessRule().apply { type = "promotion"; targets.add("Accuracy I") })) patch.accessRules[rule.id] = rule
        val edited = QuickTweaksRules.candidate(json().toJson(game), patch)
        val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(edited))
        assertEquals(1000009, loaded.version.number)
        val preset = QuickTweaksCatalog.capture(loaded, "All batches"); assertEquals(4, preset.formatVersion); assertEquals(6, preset.entries.size)
        val decoded = json().fromJson(QuickTweaksPreset::class.java, json().toJson(preset))
        assertTrue(QuickTweaksCatalog.preview(game, decoded).all { it.problem == null })
        val otherCampaign = campaign(GameParameters().apply {
            numberOfCityStates = 0; players.clear(); players.add(Player("Greece", PlayerType.Human)); players.add(Player("Rome"))
        })
        val again = QuickTweaksRules.candidate(json().toJson(otherCampaign), QuickTweaksCatalog.applyEntries(otherCampaign, decoded.entries, true))
        assertTrue(UnitAccess.canTrain(again.getCurrentPlayerCivilization(), "Hoplite"))
        assertFalse(UnitAccess.canTrain(again.civilizations.first { it.civName == "Rome" }, "Hoplite"))
        assertEquals(3, again.quickTweaks!!.accessRules.size)
        again.quickTweaks!!.accessRules.values.first().targets.clear(); assertTrue(loaded.quickTweaks!!.accessRules.values.all { it.targets.isNotEmpty() })
        val reset = QuickTweaksRules.candidate(json().toJson(loaded), QuickTweaks())
        assertFalse(reset.quickTweaks!!.hasChanges()); UncivFiles.gameInfoToString(reset)
        assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_NUMBER, reset.version.number)
        decoded.entries.first { it.accessRule != null }.accessRule!!.targets[0] = "Missing mod target"
        assertTrue(QuickTweaksCatalog.preview(game, decoded).any { it.problem != null })
    }

    @Test fun bothContentModsUseRealUnitsPromotionsRestrictionsAndSaveReload() {
        val root = FileHandle("../../..").file().canonicalFile
        for (folder in listOf("DeCiv-Redux-7.4", "Fantasia-3.2")) {
            val jsons = FileHandle(root).child(folder).child("jsons")
            val originalText = jsons.child("Units.json").readString()
            val source = Ruleset().apply { name = folder; load(jsons) }
            RulesetCache[folder] = source
            try {
                val params = GameParameters().apply {
                    baseRuleset = folder; startingEra = source.eras.values.minBy { it.eraNumber }.name
                    speed = source.speeds.keys.first(); difficulty = source.difficulties.keys.first(); numberOfCityStates = 0; players.clear()
                    source.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index, nation -> players.add(Player(nation.name, if (index == 0) PlayerType.Human else PlayerType.AI)) }
                }
                val game = campaign(params); val human = game.getCurrentPlayerCivilization()
                val foreign = game.ruleset.units.values.first { it.uniqueTo != null && it.uniqueTo != human.civName }
                val before = foreign.getRejectionReasons(human).map { it.type }.toSet()
                val rule = AccessRule().apply { targets.add(foreign.name) }
                val patch = QuickTweaks().apply { accessRules[rule.id] = rule }
                val military = human.units.getCivUnits().first { it.baseUnit.isMilitary }
                val perk = game.ruleset.unitPromotions.values.first { it.prerequisites.isEmpty() }
                val promotionRule = AccessRule().apply { type = "promotion"; this.source = "unit:" + military.name; targets.add(perk.name) }
                patch.accessRules[promotionRule.id] = promotionRule
                val upgradeTarget = game.ruleset.units.values.first { it.name != military.name && it.uniqueTo != null &&
                    it.type.getMovementType() == military.type.getMovementType() && it.isMilitary == military.baseUnit.isMilitary }
                val upgradeRule = AccessRule().apply { type = "upgrade"; this.source = military.name; targets.add(upgradeTarget.name) }
                patch.accessRules[upgradeRule.id] = upgradeRule
                val movementBefore = military.getMaxMovement()
                val bundle = com.unciv.quicktweaks.batch2.AbilityRule().apply {
                    target = "unit:" + military.name; scope = "my"; effects.add("[1] Movement")
                }
                patch.abilityRules[bundle.id] = bundle
                val terrain = game.ruleset.terrains.values.first { it.type == com.unciv.models.ruleset.tile.TerrainType.TerrainFeature }
                val placement = com.unciv.quicktweaks.batch1.TileRule().apply { id = "mod-feature"; this.terrain = terrain.name }
                patch.tileRules[placement.id] = placement
                val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(QuickTweaksRules.candidate(json().toJson(game), patch)))
                val player = loaded.getCurrentPlayerCivilization()
                val loadedMilitary = player.units.getCivUnits().first { it.name == military.name }
                assertEquals(movementBefore + 1, loadedMilitary.getMaxMovement())
                val tile = loaded.tileMap.values.first { it.isLand && !it.isCityCenter() }
                tile.setTerrainFeatures(listOf(terrain.name))
                val context = com.unciv.models.ruleset.unique.GameContext(civInfo = player, tile = tile)
                val great = loaded.ruleset.tileImprovements.values.first { it.isGreatImprovement() }
                val regular = loaded.ruleset.tileImprovements.values.first { TileRules.isRegular(it) && !it.isGreatImprovement() }
                assertTrue(TileRules.placementAllows(tile, great, context))
                assertFalse(TileRules.placementAllows(tile, regular, context))
                assertEquals(before - RejectionReasonType.UniqueToOtherNation, loaded.ruleset.units.getValue(foreign.name).getRejectionReasons(player).map { it.type }.toSet())
                assertTrue(PromotionTree(player.units.getCivUnits().first { it.baseUnit.isMilitary }).possiblePromotions.any { it.name == perk.name })
                assertTrue(UnitAccess.extraTargets(player.units.getCivUnits().first { it.baseUnit.isMilitary }).contains(upgradeTarget.name))
                assertTrue(QuickTweaksCatalog.preview(game, QuickTweaksCatalog.capture(loaded, "Mod access")).all { it.problem == null })
                assertEquals(originalText, jsons.child("Units.json").readString())
            } finally { RulesetCache.remove(folder) }
        }
    }
}