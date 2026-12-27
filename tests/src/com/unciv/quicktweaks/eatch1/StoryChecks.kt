package com.unciv.quicktweaks.eatch1

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.QuickTweaksPreset
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.MapUnitAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.catch3.EventRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch3.FeaturePlanting
import kotlin.system.exitProcess

object StoryChecks {
    const val SETTLER = "A - Found a city"
    const val ATTACKER = "B - Escort the courier"
    const val DEFENDER = "Road ambusher"

    @JvmStatic fun main(args: Array<String>) {
        val output = FileHandle(args.single())
        check(!output.exists())
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        RulesetCache.loadRulesets(noMods = true)
        val initial = DeploymentFixtures.create()
        val player = initial.getCurrentPlayerCivilization()
        val enemy = initial.civilizations.first { it.isMajorCiv() && it != player }
        val capital = player.cities.first()
        val center = capital.getCenterTile()
        player.diplomacyFunctions.makeCivilizationsMeet(enemy)
        player.getDiplomacyManager(enemy)!!.declareWar()
        val site = initial.tileMap.values.first { it.getOwner() == null && it.canBeSettled(player) &&
            it.aerialDistanceTo(center) in 4..6 && enemy.cities.all { city -> it.aerialDistanceTo(city.getCenterTile()) >= 5 } }
        val origin = center.neighbors.first { tile -> tile.getOwner() == player &&
            tile.neighbors.any { it.getOwner() == null && it !== site } }
        val road = origin.neighbors.first { it.getOwner() == null && it !== site }
        val settler = player.units.placeUnitNearTile(site.position, "Settler")!!.apply { instanceName = SETTLER }
        val attacker = player.units.placeUnitNearTile(origin.position, "Rifleman")!!.apply { instanceName = ATTACKER }
        val defender = enemy.units.placeUnitNearTile(road.position, "Warrior")!!.apply {
            instanceName = DEFENDER
            health = 1
        }
        check(settler.currentTile === site && attacker.currentTile === origin && defender.currentTile === road)
        for (civ in listOf(player, enemy)) civ.popupAlerts.clear()
        for (tile in initial.tileMap.values) tile.setExplored(player, true)
        player.notifications.clear()
        player.addNotification("A: Select the Settler and use Found city to read the story scene.",
            MapUnitAction(settler), NotificationCategory.General, "Settler")
        player.addNotification("B: Select the Rifleman and attack the adjacent 1 HP Warrior. The reward is 25 Gold.",
            MapUnitAction(attacker), NotificationCategory.General, "Rifleman")

        val founding = StoryPopups.foundingExample()
        val victory = StoryPopups.victoryExample()
        for (rule in listOf(founding, victory)) {
            val problem = EventRules.problem(rule, initial.ruleset)
            check(problem == null) { rule.name + ": " + problem }
        }
        val fresh = DeploymentFixtures.apply(initial, QuickTweaks().apply {
            storyPopups = true
            for (rule in listOf(founding, victory)) eventRules[rule.id] = rule
            TileRules.upsert(this, FeaturePlanting.template(initial.ruleset))
        })
        val demo = UncivFiles.gameInfoToString(fresh)
        val preset = json().fromJson(QuickTweaksPreset::class.java, json().toJson(QuickTweaksCatalog.capture(fresh, "Story mix")))
        check(preset.formatVersion == 28 && preset.entries.size == 4)
        check(QuickTweaksCatalog.preview(fresh, preset).all { it.problem == null })
        val reset = DeploymentFixtures.apply(fresh, QuickTweaks())
        val installed = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        val game = DeploymentFixtures.reload(installed)
        check(game.version.number == 1000033 && StoryPopups.enabled(game))
        check(game.quickTweaks!!.eventRules.getValue(founding.id).storyText == founding.storyText)
        val human = game.getCurrentPlayerCivilization()
        check(human.popupAlerts.none(StoryPopups::isStoryAlert))
        val gold = human.gold
        val founder = human.units.getCivUnits().single { it.instanceName == SETTLER }
        human.addCity(founder.currentTile.position, founder)
        check(human.gold == gold)
        val opening = human.popupAlerts.single(StoryPopups::isStoryAlert)
        check(StoryPopups.pendingRule(human, opening)?.id == founding.id)
        check(!StoryPopups.enqueue(human, founding.id))
        defeat(game)
        check(human.gold == gold + 25)
        check(human.popupAlerts.filter(StoryPopups::isStoryAlert).map { StoryPopups.pendingRule(human, it)?.id } ==
            listOf(founding.id, victory.id))
        val pendingReload = DeploymentFixtures.reload(game).getCurrentPlayerCivilization()
        check(pendingReload.popupAlerts.count(StoryPopups::isStoryAlert) == 2 && pendingReload.gold == gold + 25)

        val muted = DeploymentFixtures.apply(fresh, fresh.quickTweaks!!.copy().apply { storyPopups = false })
        val mutedHuman = muted.getCurrentPlayerCivilization()
        val mutedGold = mutedHuman.gold
        mutedHuman.addCity(site.position)
        defeat(muted)
        check(mutedHuman.gold == mutedGold + 25 && mutedHuman.popupAlerts.none(StoryPopups::isStoryAlert))

        output.writeString(demo, false)
        println("PASS: native founding story, successful linked defeat reward, mute, deduplication, pending reload, mixed preset.")
        exitProcess(0)
    }

    fun defeat(game: com.unciv.logic.GameInfo) {
        val attacker = game.getCurrentPlayerCivilization().units.getCivUnits().single { it.instanceName == ATTACKER }
        val defender = game.civilizations.asSequence().flatMap { it.units.getCivUnits().asSequence() }
            .single { it.instanceName == DEFENDER }
        Battle.attack(MapUnitCombatant(attacker), MapUnitCombatant(defender))
        check(defender.isDestroyed)
    }
}
