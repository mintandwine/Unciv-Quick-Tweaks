package com.unciv.quicktweaks.eatch2

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.stats.Stats
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import kotlin.system.exitProcess

object AiPreferencesChecks {
    @JvmStatic fun main(args: Array<String>) {
        try {
            verify(args)
        } catch (failure: Throwable) {
            failure.printStackTrace()
            exitProcess(1)
        }
        exitProcess(0)
    }

    private fun verify(args: Array<String>) {
        Gdx.files = Lwjgl3Files()
        val app = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        UncivGame.Current = app
        RulesetCache.loadRulesets(noMods = true)
        val base = app.files.loadGameFromFile(FileHandle(args[0]))
        val tweaks = base.quickTweaks!!.copy().apply {
            religiousVictory = false
            happinessVictory = null
            aiPreferences["RequestedLuxury"] = 3
            aiPreferences["Production"] = 150
            aiPreferences["Military"] = 50
            aiPreferences["Workers"] = 200
            storyPopups = true
        }
        val demo = DeploymentFixtures.apply(base, tweaks)
        val ai = demo.getAliveMajorCivs().single { it.isAI() }
        val weights = AiPreference.overrides(ai)
        check(AiPreference.overrides(demo.getCurrentPlayerCivilization()) == null)
        val yields = Stats().apply { production = 4f; faith = 2f }
        AiPreference.scaleBuildingYields(yields, weights)
        check(yields.production == 6f && yields.faith == 2f)
        check(AiPreference.Military.multiplier(weights) == 0.5f && AiPreference.Workers.multiplier(weights) == 2f)
        val mixed = QuickTweaksCatalog.capture(demo, "AI and stories")
        check(mixed.formatVersion == 33 && mixed.entries.size == 2)
        check(QuickTweaksCatalog.preview(base, mixed).all { it.problem == null })
        val entry = mixed.entries.single { it.kind == AiPreference.KIND }
        val invalid = entry.copy().apply { values["Military"] = 500.0 }
        check(QuickTweaksCatalog.validationError(base, base.ruleset, invalid) != null)
        val restored = QuickTweaksCatalog.applyEntries(base, mixed.entries, true)
        check(restored.aiPreferences == tweaks.aiPreferences && restored.storyPopups)

        val file = FileHandle(args[1])
        app.files.saveGame(demo, file)
        val loaded = app.files.loadGameFromFile(file)
        check(loaded.version.number == 1000038)
        check(loaded.quickTweaks?.aiPreferences == tweaks.aiPreferences)
        QuickTweaksCatalog.remove(restored, entry)
        check(restored.aiPreferences.isEmpty() && restored.storyPopups)
        val reset = DeploymentFixtures.apply(loaded, restored)
        for ((game, expected) in listOf(loaded to "Silver", reset to "Copper")) {
            game.nextTurn()
            val greece = game.getAliveMajorCivs().single { it.isAI() }
            check(greece.units.getCivUnits().any { it.name == "Worker" && it.currentTile.resource == expected }) {
                "Expected Worker on " + expected
            }
        }
        println("PASS: zero custom victories, saved preferences sent Greece's Worker to Silver; resetting sent it to Copper. AI-only scores, mixed presets and validation passed.")
    }
}

