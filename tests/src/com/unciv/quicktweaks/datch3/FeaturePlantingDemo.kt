package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaks
import com.unciv.logic.civilization.MapUnitAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import kotlin.system.exitProcess

object FeaturePlantingDemo {
    @JvmStatic fun main(args: Array<String>) {
        val output = FileHandle(args.single())
        check(!output.exists()) { "Demo already exists" }
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)

        val game = DeploymentFixtures.create()
        val player = game.getCurrentPlayerCivilization()
        val tiles = player.cities.first().getCenterTile().neighbors
            .filter { it.getOwner() == player && it.improvement == null }
            .sortedWith(compareBy({ it.position.x }, { it.position.y })).toList()
        val cases = listOf(
            "A - Forest" to "Use Plant Forest here. The Fort and Road stay on the tile.",
            "B - Jungle or Marsh" to "Use Plant Jungle or Add Marsh here. Reload to try the other Feature.",
            "C - Farm" to "This Farm blocks Plant Forest and Plant Jungle."
        )
        for ((index, case) in cases.withIndex()) {
            val tile = tiles[index]
            tile.setBaseTerrain(game.ruleset.terrains.getValue("Grassland"))
            if (index == 0) {
                tile.addTerrainFeature("Hill")
                tile.setImprovementBasic("Fort")
                tile.setRoadStatus(com.unciv.logic.map.tile.RoadStatus.Road, player)
            } else if (index == 2) {
                tile.setImprovementBasic("Farm")
            }
            val worker = player.units.placeUnitNearTile(tile.position, "Worker")!!
            check(worker.currentTile == tile)
            worker.instanceName = case.first
            player.addNotification(case.second, MapUnitAction(worker), NotificationCategory.General, "Worker")
        }
        game.quickTweaks = QuickTweaks().apply {
            TileRules.upsert(this, FeaturePlanting.template(game.ruleset).apply { allowed.add("Marsh") })
        }
        val text = UncivFiles.gameInfoToString(game)
        val loaded = UncivFiles.gameInfoFromString(text)
        val workers = loaded.getCurrentPlayerCivilization().units.getCivUnits().associateBy { it.instanceName }
        val rule = loaded.quickTweaks!!.tileRules.getValue(FeaturePlanting.ID)
        fun choices(label: String) = workers.getValue(label).let { TerrainWork.choices(rule, it, it.currentTile) }
        check(choices(cases[0].first) == listOf("Forest"))
        check(choices(cases[1].first) == listOf("Forest", "Jungle", "Marsh"))
        check(choices(cases[2].first).isEmpty())
        output.writeString(text, false)
        println("Verified named Worker locations and available planting actions.")
        exitProcess(0)
    }
}
