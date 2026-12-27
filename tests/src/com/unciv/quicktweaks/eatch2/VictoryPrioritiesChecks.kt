package com.unciv.quicktweaks.eatch2

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.automation.unit.WorkerAutomation
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.stats.Stats
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch6.CampaignVictoryEvent
import com.unciv.quicktweaks.datch6.HappinessVictoryRule
import kotlin.system.exitProcess

object VictoryPrioritiesChecks {
    private fun GameInfo.ai() = getAliveMajorCivs().single { it.isAI() }

    @JvmStatic fun main(args: Array<String>) {
        try {
            runChecks(args)
        } catch (failure: Throwable) {
            failure.printStackTrace()
            exitProcess(1)
        }
        exitProcess(0)
    }

    private fun runChecks(args: Array<String>) {
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        RulesetCache.loadRulesets(noMods = true)
        val base = DeploymentFixtures.create()
        base.gameParameters.victoryTypes.addAll(base.ruleset.selectableVictories().map { it.name })
        val greece = base.ai()
        val athens = greece.cities.single()
        val center = athens.getCenterTile()
        val copper = center.neighbors.first { it.getOwner() == greece }
        val silver = center.neighbors.first { it != copper && it.getOwner() == greece }
        athens.workedTiles.clear()
        athens.workedTiles.add(copper.position)
        athens.lockedTiles.add(copper.position)
        copper.setTileResource("Copper")
        copper.removeImprovement()
        silver.setTileResource("Silver")
        silver.removeImprovement()
        athens.demandedResource = "Silver"
        greece.tech.addTechnology("Mining", showNotification = false)
        checkNotNull(greece.units.placeUnitNearTile(center.position, "Worker"))

        val rome = base.getCurrentPlayerCivilization()
        val overlook = silver.neighbors.first { it.getOwner() == null && it.isLand }
        rome.units.placeUnitNearTile(overlook.position, "Scout")!!.instanceName = "Watch Athens"
        rome.tech.techsToResearch.add("Pottery")
        rome.cities.first().cityConstructions.addToQueue("Monument")
        base.civilizations.forEach { it.popupAlerts.clear() }

        val enabled = DeploymentFixtures.apply(base, QuickTweaks().apply {
            religiousVictory = true
            happinessVictory = HappinessVictoryRule()
        })
        val disabled = DeploymentFixtures.reload(base)
        check(VictoryPriorities.pursuesReligion(enabled.ai()))
        check(!VictoryPriorities.pursuesReligion(disabled.ai()))
        check(!VictoryPriorities.pursuesReligion(enabled.getCurrentPlayerCivilization()))
        check(!VictoryPriorities.needsCelebrations(enabled.getCurrentPlayerCivilization()))

        fun scoredYields(game: GameInfo) = Stats().apply {
            faith = 2f
            happiness = 2f
            VictoryPriorities.scaleBuildingYields(this, VictoryPriorities.pursuesReligion(game.ai()),
                VictoryPriorities.needsGoldenAges(game.ai()))
        }
        check(scoredYields(enabled).faith == 3.2f && scoredYields(enabled).happiness == 3.2f)
        check(scoredYields(disabled).faith == 2f && scoredYields(disabled).happiness == 2f)

        val demo = FileHandle(args.single())
        val worker = enabled.ai().units.getCivUnits().single { it.name == "Worker" }
        val boosted = WorkerAutomation(enabled.ai(), enabled.turns)
        check(worker.currentTile.isCityCenter())
        check(VictoryPriorities.unmetLuxuryDemands(enabled.ai()) == setOf("Silver"))
        val ordinary = disabled.ai().units.getCivUnits().single { it.name == "Worker" }
        val standard = WorkerAutomation(disabled.ai(), disabled.turns)
        val silverBefore = standard.getBasePriority(disabled.tileMap[silver.position], ordinary)
        check(boosted.getBasePriority(enabled.tileMap[silver.position], worker) == silverBefore + 3f)
        UncivGame.Current.files.saveGame(enabled, demo)

        standard.automateWorkerAction(ordinary, hashSetOf())
        boosted.automateWorkerAction(worker, hashSetOf())
        check(ordinary.currentTile.resource == "Copper") { "Baseline worker chose " + ordinary.currentTile }
        check(worker.currentTile.resource == "Silver") { "Victory worker chose " + worker.currentTile }
        enabled.ai().victoryManager.campaignEvents[CampaignVictoryEvent.Celebration.name] = 10
        enabled.ai().victoryManager.campaignEvents[CampaignVictoryEvent.GoldenAge.name] = 5
        check(VictoryPriorities.unmetLuxuryDemands(enabled.ai()).isEmpty())
        check(!VictoryPriorities.needsGoldenAges(enabled.ai()))
        val replay = UncivGame.Current.files.loadGameFromFile(demo)
        check(replay.quickTweaks?.religiousVictory == true)
        val noHappiness = DeploymentFixtures.apply(replay, replay.quickTweaks!!.copy().apply { happinessVictory = null })
        for ((game, expected) in listOf(replay to "Silver", noHappiness to "Copper")) {
            game.nextTurn()
            check(game.ai().units.getCivUnits().any { it.name == "Worker" && it.currentTile.resource == expected }) {
                "Full turn: expected an AI Worker on " + expected
            }
        }
        println("PASS: over a full turn the AI Worker chose demanded Silver with Happiness Victory and worked Copper without it; Faith and Happiness weights and AI-only gating verified.")
    }
}
