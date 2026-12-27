package com.unciv.quicktweaks.eatch1

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.QuickTweaksPreset
import com.unciv.logic.civilization.CityAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.stats.Stat
import com.unciv.quicktweaks.catch3.EventRules
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.city.CitySettingsFixtures
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch5.GovernorRole
import kotlin.system.exitProcess

object StoryTemplateChecks {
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
        val baseline = DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val player = baseline.getCurrentPlayerCivilization()
        val capital = player.cities.first()
        baseline.gameParameters.victoryTypes.addAll(baseline.ruleset.selectableVictories().map { it.name })
        for (template in StoryTemplate.entries) {
            val rule = template.draft()
            check(rule.id != template.draft().id)
            check(StoryPopups.hasStory(rule))
            if (EventRules.needsSource(rule.event)) {
                check(rule.target.isEmpty())
                rule.target = EventRules.targets(rule.event, baseline.ruleset).first()
            }
            check(EventRules.problem(rule, baseline.ruleset) == null) { "Invalid draft: " + template.title }
        }
        val ledger = StoryTemplate.publicLedger(baseline.ruleset)
        check(EventRules.problem(ledger, baseline.ruleset) == null)
        check(ledger.target == "Monument" && ledger.governor == GovernorRole.Scholar)
        check(ledger.id != StoryTemplate.publicLedger(baseline.ruleset).id)

        val tweaks = baseline.quickTweaks!!.copy().apply {
            storyPopups = true
            eventRules[ledger.id] = ledger
        }
        CitySettings.editRecord(tweaks, capital) { it.governor = GovernorRole.Scholar }
        player.notifications.clear()
        player.addNotification("Open Rome and purchase the Monument to read The first public ledger.",
            CityAction.withLocation(capital), NotificationCategory.General, "Monument")
        val demo = DeploymentFixtures.apply(baseline, tweaks)
        val mixed = QuickTweaksCatalog.capture(demo, "Ledger with governors and deployment")
        val preset = json().fromJson(QuickTweaksPreset::class.java, json().toJson(mixed))
        check(QuickTweaksCatalog.preview(baseline, preset).all { it.problem == null })
        val restored = QuickTweaksCatalog.applyEntries(baseline, preset.entries, true)
        check(restored.deployment != null && restored.storyPopups)
        check(restored.eventRules.getValue(ledger.id).storyText == ledger.storyText)
        check(restored.citySettings.getValue(capital.id).governor == GovernorRole.Scholar)

        val output = FileHandle(args.single())
        UncivGame.Current.files.saveGame(demo, output)
        val played = UncivGame.Current.files.loadGameFromFile(output)
        val civ = played.getCurrentPlayerCivilization()
        val (rome, antium) = civ.cities.toList()
        val culture = civ.getStatReserve(Stat.Culture)
        check(antium.cityConstructions.purchaseConstruction("Monument", -1, false))
        check(civ.getStatReserve(Stat.Culture) == culture && civ.popupAlerts.none(StoryPopups::isStoryAlert))
        check(rome.cityConstructions.purchaseConstruction("Monument", -1, false))
        check(civ.getStatReserve(Stat.Culture) == culture + 25)
        check(StoryPopups.pendingRule(civ, civ.popupAlerts.single(StoryPopups::isStoryAlert))?.storyText == ledger.storyText)

        val muted = DeploymentFixtures.apply(demo, tweaks.copy().apply { storyPopups = false })
        val mutedCiv = muted.getCurrentPlayerCivilization()
        val mutedCulture = mutedCiv.getStatReserve(Stat.Culture)
        check(mutedCiv.cities.first().cityConstructions.purchaseConstruction("Monument", -1, false))
        check(mutedCiv.getStatReserve(Stat.Culture) == mutedCulture + 25 && mutedCiv.popupAlerts.none(StoryPopups::isStoryAlert))

        QuickTweaksCatalog.remove(restored, preset.entries.single { it.eventRule?.id == ledger.id })
        check(ledger.id !in restored.eventRules && restored.deployment != null)
        println("PASS: template drafts, independent copies, mixed preset, reset, Scholar-only Monument reward and story, and muted reward.")
    }
}
