package com.unciv.quicktweaks.datch5

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.city.CityDeploymentOrder
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.city.CitySettingsFixtures
import com.unciv.quicktweaks.datch2.DeploymentFixtures

object GovernorChecks {
    @JvmStatic fun main(args: Array<String>) {
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        RulesetCache.loadRulesets(noMods = true)

        val baseline = DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val first = baseline.getCurrentPlayerCivilization().cities.first()
        val settings = baseline.quickTweaks!!.copy()
        CitySettings.setOrder(settings, first, CityDeploymentOrder().apply { campsFirst = false })
        CitySettings.editRecord(settings, first) { it.governor = GovernorRole.Scholar }
        val demo = DeploymentFixtures.reload(DeploymentFixtures.apply(baseline, settings))
        val (rome, second) = demo.getCurrentPlayerCivilization().cities.toList()
        check(demo.version.number == 1000034)
        check(rome.cityStats.baseStatTree.children["Governor"]?.totalStats?.science == 2f)
        check("Governor" !in second.cityStats.baseStatTree.children)

        val preset = QuickTweaksCatalog.capture(demo, "Governor and deployment")
        check(preset.formatVersion == 29 && preset.entries.any { it.deployment != null })
        check(QuickTweaksCatalog.preview(baseline, preset).all { it.problem == null })
        val moved = demo.quickTweaks!!.copy()
        CitySettings.editRecord(moved, second, moveGovernor = true) { it.governor = GovernorRole.Engineer }
        val reassigned = DeploymentFixtures.apply(demo, moved)
        val (oldCity, newCity) = reassigned.getCurrentPlayerCivilization().cities.toList()
        check("Governor" !in oldCity.cityStats.baseStatTree.children)
        check(CitySettings.record(oldCity)?.deploymentOrder?.campsFirst == false)
        check(newCity.cityStats.baseStatTree.children["Governor"]?.totalStats?.production == 2f)

        val paused = DeploymentFixtures.reload(DeploymentFixtures.apply(reassigned, moved.copy().apply {
            governorsDisabled = true
        }))
        val pausedCity = paused.getCurrentPlayerCivilization().cities.toList()[1]
        check(paused.version.number == 1000035)
        check(CitySettings.record(pausedCity)?.governor == GovernorRole.Engineer)
        check(GovernorRole.active(pausedCity) == null && "Governor" !in pausedCity.cityStats.baseStatTree.children)
        val pausedPreset = QuickTweaksCatalog.capture(paused, "Paused governor and deployment")
        check(pausedPreset.formatVersion == 30)
        check(QuickTweaksCatalog.preview(reassigned, pausedPreset).all { it.problem == null })
        val resumed = QuickTweaksCatalog.applyEntries(reassigned, pausedPreset.entries, false)
        check(resumed.governorsDisabled)
        QuickTweaksCatalog.remove(resumed, pausedPreset.entries.first { it.kind == GovernorRole.SETTINGS_KIND })
        val resumedCity = DeploymentFixtures.apply(paused, resumed).getCurrentPlayerCivilization().cities.toList()[1]
        check(resumedCity.cityStats.baseStatTree.children["Governor"]?.totalStats?.production == 2f)

        val restored = QuickTweaksCatalog.applyEntries(reassigned, preset.entries, false)
        check(restored.citySettings.getValue(rome.id).governor == GovernorRole.Scholar)
        check(second.id !in restored.citySettings)
        CitySettings.editRecord(restored, oldCity) { it.governor = null }
        check(restored.citySettings.getValue(rome.id).deploymentOrder?.campsFirst == false)
        QuickTweaksCatalog.remove(restored, preset.entries.first { it.citySetting != null })
        check(restored.citySettings.isEmpty() && restored.deployment != null)
        check(DeploymentFixtures.apply(demo, QuickTweaks()).quickTweaks?.hasChanges() != true)

        val output = FileHandle(args.single())
        UncivGame.Current.files.saveGame(demo, output)
        check(UncivGame.Current.files.loadGameFromFile(output).quickTweaks
            ?.citySettings?.get(rome.id)?.governor == GovernorRole.Scholar)
        println("PASS: assignment, city yields, transfer, unassignment, mixed preset, reset, saved demo (" +
            rome.name + ", " + second.name + "), pause/resume and mixed toggle preset")
        kotlin.system.exitProcess(0)
    }
}
