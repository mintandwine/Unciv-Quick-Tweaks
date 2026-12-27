package com.unciv.quicktweaks.datch3

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.civilization.MapUnitAction
import com.unciv.logic.civilization.NotificationCategory
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.tile.RoadStatus
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.Player
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork

internal class ShorelineFixture(val game: GameInfo = DeploymentFixtures.create(GameParameters().apply {
    numberOfCityStates = 0
    noBarbarians = true
    players.clear()
    players.add(Player("Rome", PlayerType.Human))
    players.add(Player("Greece", PlayerType.AI))
})) {
    val player = game.getCurrentPlayerCivilization()
    val city = player.cities.first()
    val center = city.getCenterTile()
    val target = center.neighbors.first { it.getOwner() == player && it.neighbors.count() == 6 }
    private val outside = target.neighbors.filter { it !== center && it !in center.neighbors }.toList()
    val firstWater = outside.first { a -> outside.any { b -> b !== a && b !in a.neighbors } }
    val secondWater = outside.first { it !== firstWater && it !in firstWater.neighbors }
    val staging = target.neighbors.first { it !== center && it in center.neighbors && it.getOwner() == player }

    val rule = ShorelineWork.template(game.ruleset)

    init {
        for (water in listOf(firstWater, secondWater)) {
            city.expansion.takeOwnership(water)
            water.setBaseTerrain(game.ruleset.terrains.getValue("Coast"))
        }
        for (neighbor in staging.neighbors) {
            if (neighbor.isLand && !neighbor.isCityCenter() && neighbor.getOwner() == null)
                city.expansion.takeOwnership(neighbor)
        }
        check(!city.isCoastal())
        game.quickTweaks = QuickTweaks().apply { TileRules.upsert(this, rule) }
        for (tile in game.tileMap.values) tile.setExplored(player, true)
    }

    fun spawn(tile: Tile, name: String, label: String = name) =
        player.units.placeUnitNearTile(tile.position, name)!!.also {
            check(it.currentTile === tile)
            it.instanceName = label
        }

    fun demo(): GameInfo {
        val names = game.ruleset.terrains
        target.setBaseTerrain(names.getValue("Grassland"))
        target.addTerrainFeature("Forest")
        target.setImprovementBasic("Fort")
        target.setRoadStatus(RoadStatus.Road, player)
        target.setTileResource("Deer")
        val worker = spawn(staging, "Worker", "A - Flood the pass")
        val military = spawn(staging, "Warrior", "D - Terrain perk")
        military.promotions.addPromotion("Shock I", isFree = true)
        val boat = spawn(firstWater, "Work Boats", "B - Reclaim the pass")
        val ship = spawn(secondWater, "Trireme", "C - Sail through")
        player.tech.addTechnology("Sailing", false)
        player.tech.techsToResearch.add("Pottery")
        city.cityConstructions.setCurrentConstruction("Monument")
        player.popupAlerts.clear()
        player.notifications.clear()
        player.addNotification("A: Use Flood / Reclaim on the Forest at " + target.position.toPrettyString() + ". Flood to Coast opens the ship route.",
            MapUnitAction(worker), NotificationCategory.General, "Worker")
        player.addNotification("B: After flooding, use Reclaim as Grassland on " + target.position.toPrettyString() + " from here. This order takes 2 turns.",
            MapUnitAction(boat), NotificationCategory.General, "Work Boats")
        player.addNotification("C: Sail into the new Coast to see reclamation blocked. Move out so the Work Boats can finish.",
            MapUnitAction(ship), NotificationCategory.General, "Trireme")
        player.addNotification("D: This Warrior has Shock I, so it can also use Flood / Reclaim. Reload to start with this Unit.",
            MapUnitAction(military), NotificationCategory.General, "Warrior")
        rule.workPromotion = "Shock I"
        rule.workTurns = 0
        rule.reclaimTurns = 2
        rule.workTimes["Ocean"] = 4
        rule.rollBonusResource = true
        TileRules.upsert(game.quickTweaks!!, rule)
        return game
    }
}
