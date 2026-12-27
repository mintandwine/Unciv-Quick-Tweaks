package com.unciv.quicktweaks.datch6

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.files.UncivFiles
import com.unciv.models.Religion
import com.unciv.models.UnitActionType
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.BeliefType
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.city.CitySettingsFixtures
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch5.GovernorRole
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActions

object ReligiousVictoryChecks {
    @JvmStatic fun main(args: Array<String>) {
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        RulesetCache.loadRulesets(noMods = true)

        val baseline = DeploymentFixtures.enabled(CitySettingsFixtures.create())
        baseline.gameParameters.victoryTypes.addAll(baseline.ruleset.selectableVictories().map { it.name })
        val civ = baseline.getCurrentPlayerCivilization()
        val other = baseline.getAliveMajorCivs().first { it != civ }
        civ.diplomacyFunctions.makeCivilizationsMeet(other)
        val (rome, antium) = civ.cities.toList()
        val religion = Religion("Buddhism", baseline, civ).also { created ->
            created.addBeliefs(listOf(baseline.ruleset.beliefs.values.first { it.type == BeliefType.Founder }))
            baseline.religions[created.name] = created
        }
        val withReligion = DeploymentFixtures.reload(baseline)
        val founder = withReligion.getCurrentPlayerCivilization()
        val (capital, second) = founder.cities.toList()
        val follower = withReligion.getAliveMajorCivs().first { it != founder }
        second.religion.addPressure(religion.name, 1000)
        follower.cities.single().religion.addPressure(religion.name, 1000)
        founder.units.placeUnitNearTile(capital.getCenterTile().position, "Missionary")!!.apply {
            this.religion = religion.name
            instanceName = "Final conversion"
            check(currentTile == capital.getCenterTile())
        }

        val edits = withReligion.quickTweaks!!.copy().apply {
            religiousVictory = true
            governorSlots = 2
            slotsFromPolicies = true
        }
        CitySettings.editRecord(edits, capital) { it.governor = GovernorRole.Scholar }
        CitySettings.editRecord(edits, second) { it.governor = GovernorRole.Engineer }
        val demo = DeploymentFixtures.reload(DeploymentFixtures.apply(withReligion, edits))
        val player = demo.getCurrentPlayerCivilization()
        val (firstCity, secondCity) = player.cities.toList()
        check(rome.id == firstCity.id && antium.id == secondCity.id)
        check(demo.version.number == 1000036)
        check(GovernorRole.capacity(player) == 2 && GovernorRole.active(secondCity) == GovernorRole.Engineer)
        val paused = DeploymentFixtures.apply(demo, edits.copy().apply { governorSlots = 1 })
        val pausedPlayer = paused.getCurrentPlayerCivilization()
        val pausedSecond = pausedPlayer.cities.toList()[1]
        check(GovernorRole.active(pausedSecond) == null && CitySettings.record(pausedSecond)?.governor == GovernorRole.Engineer)
        pausedPlayer.policies.freePolicies = 20
        paused.ruleset.policyBranches.getValue("Tradition").policies.dropLast(1).forEach { pausedPlayer.policies.adopt(it) }
        check(GovernorRole.capacity(pausedPlayer) == 2 && GovernorRole.active(pausedSecond) == GovernorRole.Engineer)

        val preset = QuickTweaksCatalog.capture(demo, "Religious victory, governor slots and deployment")
        check(preset.formatVersion == 31)
        check(QuickTweaksCatalog.preview(withReligion, preset).all { it.problem == null })
        val restored = QuickTweaksCatalog.applyEntries(withReligion, preset.entries, false)
        check(restored.religiousVictory && restored.governorSlots == 2 && restored.slotsFromPolicies)
        check(restored.citySettings.values.count { it.governor != null } == 2 && restored.deployment != null)
        val disabled = restored.copy()
        QuickTweaksCatalog.remove(disabled, preset.entries.single { it.kind == CustomVictories.KIND })
        val withoutVictory = DeploymentFixtures.apply(demo, disabled)
        check(withoutVictory.ruleset.victories.values.none { it.quickTweaksAdded })
        val nativeVictories = baseline.gameParameters.victoryTypes.toSet()
        check(nativeVictories.isNotEmpty())
        check(withoutVictory.getCurrentPlayerCivilization().victoryManager.getAvailableVictories().map { it.name }.toSet() == nativeVictories)
        check(demo.getCurrentPlayerCivilization().victoryManager.getAvailableVictories()
            .filterNot { it.quickTweaksAdded }.map { it.name }.toSet() == nativeVictories)

        val victory = player.victoryManager.getAvailableVictories().single { it.quickTweaksAdded }
        check(player.victoryManager.getNextMilestone(victory) != null)
        check(!demo.checkForVictory())
        // Verify both native Engineer effects are scoped to the appointed city.
        val monument = demo.ruleset.buildings.getValue("Monument")
        firstCity.cityStats.update(monument)
        secondCity.cityStats.update(monument)
        check(secondCity.cityStats.statPercentBonusTree.totalStats.production -
            firstCity.cityStats.statPercentBonusTree.totalStats.production == 10f)
        val testConstruction = DeploymentFixtures.reload(demo)
        val testPlayer = testConstruction.getCurrentPlayerCivilization()
        val (normal, governed) = testPlayer.cities.toList()
        val beforeGold = testPlayer.gold
        val building = testConstruction.ruleset.buildings.getValue("Monument")
        check(normal.cityConstructions.completeConstruction(building))
        check(testPlayer.gold == beforeGold)
        check(governed.cityConstructions.completeConstruction(building))
        check(testPlayer.gold == beforeGold + 10)

        demo.civilizations.forEach { it.popupAlerts.clear() }
        val file = FileHandle(args.single())
        UncivGame.Current.files.saveGame(demo, file)
        val played = UncivGame.Current.files.loadGameFromFile(file)
        val missionary = played.getCurrentPlayerCivilization().units.getCivUnits().single { it.name == "Missionary" }
        val spread = UnitActions.getUnitActions(missionary, UnitActionType.SpreadReligion).single()
        checkNotNull(spread.action).invoke()
        check(played.checkForVictory())
        check(played.victoryData?.victoryType == victory.name)
        check(played.victoryData?.winningCiv == played.getCurrentPlayerCivilization().civID)
        println("PASS: governor capacity, Policy branch reward, mixed preset, and a real Missionary action triggered Religious Victory.")
        kotlin.system.exitProcess(0)
    }
}

