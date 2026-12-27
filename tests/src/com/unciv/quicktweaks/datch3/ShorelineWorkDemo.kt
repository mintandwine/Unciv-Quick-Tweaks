package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.civilization.MapUnitAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.quicktweaks.testmode.TestMode
import com.unciv.quicktweaks.testmode.TestModeRule
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork
import kotlin.system.exitProcess

object ShorelineWorkDemo {
    @JvmStatic fun main(args: Array<String>) {
        val output = FileHandle(args.first())
        val withConditions = args.getOrNull(1) == "--conditions"
        check(!output.exists()) { "Demo already exists" }
        Gdx.files = Lwjgl3Files()
        val app = UncivGame()
        UncivGame.Current = app
        app.settings = GameSettings()
        app.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)

        val fixture = ShorelineFixture()
        val demo = fixture.demo()
        if (withConditions) {
            val tweaks = demo.quickTweaks!!
            tweaks.tileRules.getValue(ShorelineWork.ID).apply {
                workTechnology = "Mining"
                workAdjacent = "Coast"
            }
            tweaks.testMode = TestModeRule()
            val worker = fixture.player.units.getCivUnits().first { it.name == "Worker" }
            fixture.player.notifications.clear()
            fixture.player.addNotification(
                "A: Flood / Reclaim requires Mining. Use Quick Tweaks Test mode to research it. Then Flood to Coast on a tile touching existing Coast.",
                MapUnitAction(worker), NotificationCategory.General, "Worker"
            )
        }
        val saved = UncivFiles.gameInfoToString(demo)
        val game = UncivFiles.gameInfoFromString(saved)
        val player = game.getCurrentPlayerCivilization()
        val worker = player.units.getCivUnits().first { it.name == "Worker" }
        val boat = player.units.getCivUnits().first { it.name == "Work Boats" }
        val ship = player.units.getCivUnits().first { it.name == "Trireme" }
        val target = game.tileMap[fixture.target.position]
        check(!player.cities.first().isCoastal() && !ship.movement.canMoveTo(target))
        val rule = game.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
        val clearedForFlood = worker.currentTile.neighbors.filter { it.isLand && !it.isCityCenter() }.toList()
        check(clearedForFlood.size > 1)
        check(clearedForFlood.any { tile -> tile.neighbors.none { it.isWater } })
        if (withConditions) {
            check(TerrainWork.explain(rule, worker, "Coast") == "Requires Technology: Mining.")
            check(clearedForFlood.all { TerrainWork.choices(rule, worker, it).isEmpty() })
            TestMode.research(game, "Mining")
            check(clearedForFlood.any { !it.isAdjacentTo("Coast", player) })
            check(clearedForFlood.all { tile ->
                ("Coast" in TerrainWork.choices(rule, worker, tile)) == tile.isAdjacentTo("Coast", player)
            })
        } else check(clearedForFlood.all { "Coast" in TerrainWork.choices(rule, worker, it) })
        val promoted = player.units.getCivUnits().first { it.instanceName == "D - Terrain perk" }
        check("Coast" in TerrainWork.choices(rule, promoted, target))
        check(TerrainWork.start(ShorelineWork.ID, worker, target, "Coast"))
        check(player.cities.first().isCoastal() && ship.movement.canMoveTo(target))
        check(TerrainWork.start(ShorelineWork.ID, boat, target, "Grassland"))
        check(boat.terrainWork?.turnsLeft == 2)
        output.writeString(saved, false)
        println("Verified the shoreline demo at " + target.position.toPrettyString())
        exitProcess(0)
    }
}
