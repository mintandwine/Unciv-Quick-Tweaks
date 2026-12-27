package com.unciv.quicktweaks.datch4

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.logic.civilization.MapUnitAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.BFS
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.quicktweaks.testmode.TestMode
import com.unciv.quicktweaks.testmode.TestModeRule
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch3.FeaturePlanting
import kotlin.system.exitProcess

object RedeploymentChecks {
    @JvmStatic fun main(args: Array<String>) {
        val output = FileHandle(args.single())
        check(!output.exists())
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame().apply {
            settings = GameSettings()
            files = UncivFiles(Gdx.files)
        }
        RulesetCache.loadRulesets(noMods = true)
        val game = DeploymentFixtures.create()
        val player = game.getCurrentPlayerCivilization()
        val city = player.cities.first()
        val center = city.getCenterTile()
        val map = BFS(center) { tile ->
            tile.isLand && !tile.isImpassible() && (tile.getOwner() == null || tile.getOwner() == player)
        }.apply { stepToEnd() }
        val destinationTile = map.getReachedTiles().filter { it.getOwner() == null }
            .sortedWith(compareByDescending<com.unciv.logic.map.tile.Tile> { it.aerialDistanceTo(center) }
                .thenBy { it.position.x }.thenBy { it.position.y }).first()
        val distance = destinationTile.aerialDistanceTo(center)
        check(distance >= 8) { "Demo cities are too close: $distance" }
        val route = map.getPathTo(destinationTile).map { it.position }.toList()
        val destinationCity = player.addCity(destinationTile.position)
        for (endpoint in listOf(city, destinationCity)) {
            endpoint.cityConstructions.addBuilding("Monument")
            endpoint.cityConstructions.setCurrentConstruction("Granary")
        }
        player.tech.techsToResearch.add("Pottery")
        player.notifications.clear()
        val warrior = player.units.placeUnitNearTile(center.position, "Warrior")!!
        check(warrior.currentTile === center)
        warrior.instanceName = "A - Redeploy"
        warrior.currentMovement = 1f
        warrior.health = 71
        warrior.promotions.addPromotion("Shock I", isFree = true)
        player.addNotification("A: Research Mining in Test mode, then use Redeploy to transfer this Warrior to the distant city.",
            MapUnitAction(warrior), NotificationCategory.General, "Warrior")
        game.quickTweaks = QuickTweaks().apply {
            TileRules.upsert(this, Redeployment.template(game.ruleset).apply {
                allowed = arrayListOf("building:Monument")
                redeployByRoad = false
                workTechnology = "Mining"
            })
            testMode = TestModeRule()
            TileRules.upsert(this, FeaturePlanting.template(game.ruleset))
        }
        check(Redeployment.destinations(warrior).isEmpty())
        check(warrior.currentMovement < warrior.getMaxMovement())
        val originalDemo = UncivFiles.gameInfoToString(game)
        val preset = QuickTweaksCatalog.capture(game, "Outpost redeployment check")
        check(preset.formatVersion == 27 && QuickTweaksCatalog.preview(game, preset).all { it.problem == null })
        val reset = DeploymentFixtures.apply(game, QuickTweaks())
        check(reset.quickTweaks?.tileRules.isNullOrEmpty())
        val restored = DeploymentFixtures.apply(reset, QuickTweaksCatalog.applyEntries(reset, preset.entries, true))
        val loaded = DeploymentFixtures.reload(restored)
        check(loaded.version.number == 1000032)
        val origin = loaded.tileMap[center.position]
        val agent = origin.militaryUnit!!
        val destination = loaded.tileMap[destinationTile.position]
        val rule = loaded.quickTweaks!!.tileRules.getValue(Redeployment.TYPE)
        check(rule.workTechnology == "Mining")
        check(TileRules.validationError(rule.copy().apply { workTechnology = "Missing tech" }, loaded.ruleset) != null)
        check(!Redeployment.transfer(agent, destination))
        TestMode.research(loaded, "Mining")
        check(Redeployment.destinations(agent) == listOf(destination))
        rule.redeployByRoad = true
        check(!Redeployment.transfer(agent, destination))
        val cityOnMap = origin.getCity()!!
        for (position in route.drop(1).dropLast(1)) {
            val tile = loaded.tileMap[position]
            if (tile.getOwner() == null) cityOnMap.expansion.takeOwnership(tile)
            tile.setRoadStatus(RoadStatus.Road, agent.civ)
        }
        check(Redeployment.destinations(agent) == listOf(destination))
        val blocker = agent.civ.units.placeUnitNearTile(destination.position, "Warrior")!!
        check(blocker.currentTile === destination && !Redeployment.transfer(agent, destination))
        blocker.destroy()
        agent.attacksThisTurn = 1
        check(!Redeployment.transfer(agent, destination))
        agent.attacksThisTurn = 0
        agent.currentMovement = 0f
        check(!Redeployment.transfer(agent, destination))
        agent.currentMovement = 1f
        check(Redeployment.transfer(agent, destination))
        check(agent.currentTile === destination && agent.health == 71 && "Shock I" in agent.promotions.promotions)
        check(origin.militaryUnit == null)
        check(!agent.hasMovement() && agent.attacksThisTurn == agent.maxAttacksPerTurn())
        for (mod in listOf("DeCiv-Redux-7.4", "Fantasia-3.2")) {
            val ruleset = Ruleset().apply { load(FileHandle("mods/$mod/jsons")) }
            val modRule = Redeployment.template(ruleset)
            check(TileRules.validationError(modRule, ruleset) == null) { "Invalid default for $mod" }
            val building = ruleset.buildings.keys.first()
            modRule.allowed = arrayListOf("building:$building")
            modRule.workTechnology = ruleset.technologies.keys.first()
            check(TileRules.validationError(modRule, ruleset) == null) { "Invalid building endpoint for $mod" }
        }
        output.writeString(originalDemo, false)
        println("PASS: transfer between cities $distance tiles apart, Technology gating, partial movement, road link, occupied target, mixed preset and saves.")
        exitProcess(0)
    }
}
