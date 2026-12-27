package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.QuickTweaks
import com.unciv.logic.civilization.MapUnitAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSettings
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import kotlin.system.exitProcess

object TerrainWorkDemo {
    @JvmStatic fun main(args: Array<String>) {
        val output = FileHandle(args.single())
        check(!output.exists()) { "Demo already exists" }
        Gdx.files = Lwjgl3Files()
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = GameSettings()
        UncivGame.Current.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets()
        val ruleset = RulesetCache.getValue("Fantasia-3.2")
        val game = DeploymentFixtures.create(GameParameters().apply {
            baseRuleset = ruleset.name
            startingEra = ruleset.eras.values.minBy { it.eraNumber }.name
            speed = ruleset.speeds.keys.first()
            difficulty = ruleset.difficulties.keys.first()
            numberOfCityStates = 0
            noBarbarians = true
            players.clear()
            ruleset.nations.values.filter { it.isMajorCiv }.take(2).forEachIndexed { index, nation ->
                players.add(Player(nation.name, if (index == 0) PlayerType.Human else PlayerType.AI))
            }
        })
        val player = game.getCurrentPlayerCivilization()
        val city = player.cities.first()
        player.addGold(200)
        player.tech.addTechnology("Astronomy", false)
        player.popupAlerts.clear()
        player.notifications.clear()
        player.tech.techsToResearch.add("Pottery")
        city.cityConstructions.setCurrentConstruction("Monument")
        val tiles = city.getCenterTile().neighbors.filter { it.getOwner() == player && it.improvement == null }
            .sortedWith(compareBy({ it.position.x }, { it.position.y })).toList()
        val cases = listOf(
            Triple("A - Timed Forest", "Worker", "A: Plant Forest in 2 turns. Leave the Worker here and advance twice."),
            Triple("B - Land conversion", "Worker", "B: Change to Plains. Forest, Fort and Road stay. End two turns."),
            Triple("C - Water conversion", "Work Boats", "C: Change Ocean to Canal. The Work Boats stay on the tile.")
        )
        for ((index, case) in cases.withIndex()) {
            val tile = tiles[index]
            tile.setBaseTerrain(game.ruleset.terrains.getValue(if (index == 2) "Ocean" else "Grassland"))
            if (index == 1) {
                tile.addTerrainFeature("Forest")
                tile.setImprovementBasic("Fort")
                tile.setRoadStatus(RoadStatus.Road, player)
            }
            val unit = player.units.placeUnitNearTile(tile.position, case.second)!!
            check(unit.currentTile == tile)
            unit.instanceName = case.first
            player.addNotification(case.third, MapUnitAction(unit), NotificationCategory.General, case.second)
        }
        game.quickTweaks = QuickTweaks().apply {
            TileRules.upsert(this, FeaturePlanting.template(game.ruleset).apply { workTurns = 2 })
            TileRules.upsert(this, TerrainConversion.template(game.ruleset).apply {
                workTurns = 2
                allowed.addAll(listOf("Canal", "Ocean", "Desert"))
            })
        }
        val text = UncivFiles.gameInfoToString(game)
        val loaded = UncivFiles.gameInfoFromString(text)
        val units = loaded.getCurrentPlayerCivilization().units.getCivUnits().associateBy { it.instanceName }
        for ((index, case) in cases.withIndex()) {
            val unit = units.getValue(case.first)
            val rule = loaded.quickTweaks!!.tileRules.getValue(if (index == 0) FeaturePlanting.ID else TerrainConversion.ID)
            val choices = TerrainWork.choices(rule, unit, unit.currentTile)
            val expected = listOf("Forest", "Plains", "Canal")[index]
            check(expected in choices) { case.first + " choices: " + choices }
            if (index == 1) check("Desert" !in choices)
        }
        output.writeString(text, false)
        println("Verified named Units for timed planting and land and water conversion.")
        exitProcess(0)
    }
}
