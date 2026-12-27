package com.unciv.quicktweaks.datch3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.*
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.*
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.city.CityDeploymentOrder
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.datch1.navalslot.NavalSlotRule
import com.unciv.quicktweaks.datch2.DeploymentFixtures
import com.unciv.quicktweaks.datch2.DeploymentRule

/** Creates one fixed, named demo save when run manually. */
object CanalPassageDemo {
    private fun spawn(civ: Civilization, name: String, label: String, tile: Tile): MapUnit =
        civ.units.placeUnitNearTile(tile.position, name)!!.also {
            check(it.currentTile == tile) { "Could not place " + label }
            it.instanceName = label
        }

    private fun coast(tile: Tile): Tile = tile.apply {
        baseTerrain = "Coast"
        removeImprovement()
        setTerrainTransients()
    }

    private fun waterEnds(tile: Tile): Pair<Tile, Tile> {
        val neighbors = tile.neighbors.filter { !it.isCityCenter() && it.improvement == null }
        val first = neighbors.first { from -> neighbors.any { it.aerialDistanceTo(from) == 2 } }
        val second = neighbors.first { it.aerialDistanceTo(first) == 2 }
        return coast(first) to coast(second)
    }

    @JvmStatic fun main(args: Array<String>) {
        val output = FileHandle(args.single())
        check(!output.exists()) { "Demo already exists" }
        Gdx.files = Lwjgl3Files()
        val app = UncivGame()
        UncivGame.Current = app
        app.settings = GameSettings()
        app.files = UncivFiles(Gdx.files)
        RulesetCache.loadRulesets(noMods = true)

        val game = DeploymentFixtures.create()
        val rome = game.getCurrentPlayerCivilization()
        val greece = game.civilizations.first { it.isMajorCiv() && !it.isHuman() }
        val capital = rome.cities.first()
        val crossing = capital.getTiles().first { it.improvement == "Fort" }
        val (from, to) = waterEnds(crossing)
        coast(capital.getCenterTile().neighbors.first {
            it.improvement == null && it.aerialDistanceTo(to) > 1
        })

        val repair = game.tileMap.values.first {
            it.getOwner() == null && !it.isCityCenter() && it.neighbors.count() == 6 &&
                it.aerialDistanceTo(crossing) >= 4 && it.aerialDistanceTo(capital.getCenterTile()) in 3..5 &&
                it.aerialDistanceTo(greece.cities.first().getCenterTile()) >= 5
        }
        capital.expansion.takeOwnership(repair)
        repair.setImprovementBasic("Fort")
        val (repairFrom, repairTo) = waterEnds(repair)
        val battleTile = greece.cities.first().getTiles().first { it.improvement == "Fort" }
        val battleWater = coast(battleTile.neighbors.first { it.improvement == null && !it.isCityCenter() })
        battleWater.getCity()?.expansion?.relinquishOwnership(battleWater)

        val tweaks = QuickTweaks().apply {
            TileRules.upsert(this, CanalPassage.template(game.ruleset).apply {
                allowed = arrayListOf("Fort")
                builders = "all"
            })
            navalSlot = NavalSlotRule().apply { area = "cityWater"; scope = "all" }
            deployment = DeploymentRule().apply {
                unitTarget = "@waterMilitary"
                campsFirst = false
                improvements = arrayListOf("Fort")
            }
        }
        CitySettings.setOrder(tweaks, capital, CityDeploymentOrder().apply { preferredTile = crossing.position })
        game.quickTweaks = tweaks
        rome.addGold(1500)
        rome.tech.addTechnology("Sailing", false)
        rome.diplomacyFunctions.makeCivilizationsMeet(greece)
        rome.getDiplomacyManager(greece)!!.declareWar()

        val traveler = spawn(rome, "Trireme", "A - Crossing", from)
        spawn(rome, "Warrior", "A - Fort guard", crossing)
        val repairWorker = spawn(rome, "Worker", "B - Repair worker", repair)
        val stranded = spawn(rome, "Trireme", "B - Ship leaving", repair)
        val waiting = spawn(rome, "Trireme", "B - Waiting ship", repairFrom)
        repair.setPillaged()
        spawn(greece, "Warrior", "C - Land defender", battleTile)
        val defender = spawn(greece, "Trireme", "C - Ship defends first", battleTile).apply { health = 1 }
        val attacker = spawn(rome, "Battleship", "C - Attack here", battleWater)

        for (tile in game.tileMap.values) tile.setExplored(rome, true)
        for (civ in game.civilizations) {
            civ.cache.updateViewableTiles()
            civ.popupAlerts.clear()
            civ.notifications.clear()
        }
        rome.addNotification("A: Sail across the guarded Fort to the other water tile " + to.position.toPrettyString() +
            ". Stop on the Fort to test sharing. Reload to test purchasing a Trireme in Rome.",
            MapUnitAction(traveler), NotificationCategory.General, "Trireme")
        rome.addNotification("B: The pillaged Fort blocks the waiting ship. Sail the ship on it to " +
            repairTo.position.toPrettyString() + ", then use the Worker's Repair action.",
            MapUnitAction(repairWorker), NotificationCategory.General, "Worker")
        rome.addNotification("C: Attack the nearby Greek Fort with this Battleship. The 1 HP ship defends first.",
            MapUnitAction(attacker), NotificationCategory.General, "Battleship")

        check(traveler.movement.canReach(to))
        check(!waiting.movement.canMoveTo(repair) && stranded.movement.canMoveTo(repairTo))
        check((Battle.getMapCombatantOfTile(battleTile) as MapUnitCombatant).unit == defender)
        val text = UncivFiles.gameInfoToString(game)
        val loaded = UncivFiles.gameInfoFromString(text)
        val city = loaded.getCurrentPlayerCivilization().cities.first()
        check(city.cityConstructions.purchaseConstruction("Trireme", -1, false))
        check(loaded.tileMap[crossing.position].extraNavalUnit?.name == "Trireme")
        output.writeString(text, false)
        println("Canal crossing " + from.position.toPrettyString() + " -> " + crossing.position.toPrettyString() +
            " -> " + to.position.toPrettyString())
        println("Repair Fort " + repair.position.toPrettyString() + ", exit " + repairTo.position.toPrettyString())
        println("Combat Fort " + battleTile.position.toPrettyString())
    }
}
