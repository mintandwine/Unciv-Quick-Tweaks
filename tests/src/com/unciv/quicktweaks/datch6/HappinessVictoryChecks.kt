package com.unciv.quicktweaks.datch6

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.city.managers.CityTurnManager
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.stats.Stat
import com.unciv.quicktweaks.catch3.EventRule
import com.unciv.quicktweaks.catch3.EventRules
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.city.CitySettingsFixtures
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch5.GovernorEffectEdit
import com.unciv.quicktweaks.datch5.GovernorRole

object HappinessVictoryChecks {
    @JvmStatic fun main(args: Array<String>) {
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        RulesetCache.loadRulesets(noMods = true)
        val baseline = DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val nativeVictories = baseline.ruleset.selectableVictories().map { it.name }.toSet()
        check(nativeVictories.isNotEmpty())
        baseline.gameParameters.victoryTypes.addAll(nativeVictories)
        val player = baseline.getCurrentPlayerCivilization()
        val (rome, ant) = player.cities.toList()
        val luxury = "Silver"
        val goldTile = rome.getTiles().first { !it.isCityCenter() }
        goldTile.setTileResource(baseline.ruleset.tileResources.getValue(luxury))
        goldTile.setImprovementBasic("Mine")
        player.tech.addTechnology("Mining", showNotification = false)
        player.tech.techsToResearch.add("Pottery")
        rome.demandedResource = luxury
        for (city in player.cities) city.cityConstructions.addToQueue("Monument")

        val reward = EventRule().apply {
            name = "Scholar completion reward"
            event = "building"
            target = "Monument"
            effect = "grant"
            stat = "Gold"
            amount = 17
            governor = GovernorRole.Scholar
        }
        val edits = baseline.quickTweaks!!.copy().apply {
            religiousVictory = true
            happinessVictory = HappinessVictoryRule().apply { goldenAges = 1; celebrations = 1 }
            governorEffects["Scholar"] = GovernorEffectEdit(Stat.Culture, 4, 25)
            eventRules[reward.id] = reward
        }
        check(EventRules.problem(reward, baseline.ruleset) == null)
        check(EventRules.problem(reward.copy().apply { effect = "claim" }, baseline.ruleset) != null)
        check(EventRules.problem(reward.copy().apply { event = "golden"; target = "" }, baseline.ruleset) != null)
        CitySettings.editRecord(edits, rome) { it.governor = GovernorRole.Scholar }
        val demo = DeploymentFixtures.apply(baseline, edits)
        val demoPlayer = demo.getCurrentPlayerCivilization()
        val (capital, otherCity) = demoPlayer.cities.toList()
        check(ant.id == otherCity.id)
        check(capital.getAvailableResourceAmount(luxury) > 0)
        check(!capital.isWeLoveTheKingDayActive())
        check(demoPlayer.victoryManager.getAvailableVictories().map { it.name }.toSet() ==
            nativeVictories + setOf(CustomVictories.RELIGIOUS, CustomVictories.HAPPINESS))
        check(capital.cityStats.baseStatTree.children["Governor"]?.totalStats?.culture == 4f)
        val monument = demo.ruleset.buildings.getValue("Monument")
        capital.cityStats.update(monument)
        otherCity.cityStats.update(monument)
        check(capital.cityStats.statPercentBonusTree.totalStats.production -
            otherCity.cityStats.statPercentBonusTree.totalStats.production == 25f)
        val constructionTest = DeploymentFixtures.reload(demo)
        val testCiv = constructionTest.getCurrentPlayerCivilization()
        val testMonument = constructionTest.ruleset.buildings.getValue("Monument")
        val beforeGold = testCiv.gold
        testCiv.cities.toList()[1].cityConstructions.completeConstruction(testMonument)
        check(testCiv.gold == beforeGold)
        testCiv.cities.first().cityConstructions.completeConstruction(testMonument)
        check(testCiv.gold == beforeGold + 17)

        val preset = QuickTweaksCatalog.capture(demo, "Governor effects and victories")
        check(preset.formatVersion == 32)
        check(QuickTweaksCatalog.preview(baseline, preset).all { it.problem == null })
        val restored = QuickTweaksCatalog.applyEntries(baseline, preset.entries, false)
        check(restored.governorEffects["Scholar"]?.amount == 4 && restored.eventRules[reward.id]?.governor == GovernorRole.Scholar)
        check(restored.religiousVictory && restored.happinessVictory?.celebrations == 1)
        val happinessEntry = preset.entries.first { it.kind == CustomVictories.KIND && it.name == CustomVictories.HAPPINESS }
        QuickTweaksCatalog.remove(restored, happinessEntry)
        val onlyReligious = DeploymentFixtures.apply(demo, restored)
        check(onlyReligious.getCurrentPlayerCivilization().victoryManager.getAvailableVictories().map { it.name }.toSet() ==
            nativeVictories + CustomVictories.RELIGIOUS)
        restored.religiousVictory = false
        val onlyNative = DeploymentFixtures.apply(demo, restored)
        check(onlyNative.getCurrentPlayerCivilization().victoryManager.getAvailableVictories().map { it.name }.toSet() == nativeVictories)

        demoPlayer.goldenAges.enterGoldenAge()
        demoPlayer.goldenAges.enterGoldenAge()
        check(demoPlayer.victoryManager.campaignEvents[CampaignVictoryEvent.GoldenAge.name] == 1)
        check(!demo.checkForVictory())
        demo.civilizations.forEach { it.popupAlerts.clear() }
        val file = FileHandle(args.single())
        UncivGame.Current.files.saveGame(demo, file)
        val played = UncivGame.Current.files.loadGameFromFile(file)
        val winCiv = played.getCurrentPlayerCivilization()
        check(winCiv.victoryManager.campaignEvents[CampaignVictoryEvent.GoldenAge.name] == 1)
        val winCity = winCiv.cities.first()
        CityTurnManager(winCity).startTurn()
        CityTurnManager(winCity).startTurn()
        check(winCiv.victoryManager.campaignEvents[CampaignVictoryEvent.Celebration.name] == 1)
        check(played.checkForVictory())
        check(played.victoryData?.victoryType == CustomVictories.HAPPINESS)
        println("PASS: native victories persist across toggles, governor editing and city reward, presets, real celebration and Happiness Victory.")
        kotlin.system.exitProcess(0)
    }
}
