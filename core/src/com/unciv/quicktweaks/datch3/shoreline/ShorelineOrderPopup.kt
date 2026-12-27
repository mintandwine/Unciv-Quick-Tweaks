package com.unciv.quicktweaks.datch3.shoreline

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.logic.map.tile.Tile
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.datch3.TerrainWork
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi
import com.unciv.ui.screens.worldscreen.WorldScreen

internal class ShorelineOrderPopup(world: WorldScreen, unit: MapUnit, rule: TileRule) :
    QuickTweaksNavigationPopup(world, showBack = false) {
    init {
        name = "Datch3-ShorelineOrder"
        addGoodSizedLabel(ShorelineWork.NAME, 24).row()
        addGoodSizedLabel("Work from here on an adjacent tile. Features, resources, improvements and roads on the target are cleared.").row()
        if (rule.rollBonusResource) addGoodSizedLabel("The new terrain can receive a random bonus resource.").row()
        val status = "".toLabel().apply { wrap = true }
        val origin = unit.currentTile
        val width = stageToShowOn.width * 0.70f
        val rows = Table()
        val targets = origin.neighbors.sortedBy { origin.tileMap.getNeighborTileClockPosition(origin, it) }
        for (tile in targets) {
            val destinations = TerrainWork.choices(rule, unit, tile)
            if (destinations.isEmpty()) continue
            QuickTweaksManagementUi.text(rows, label(origin, tile), width)
            for (name in destinations) {
                val title = ShorelineWork.title(tile.ruleset.terrains.getValue(name))
                val time = TerrainWork.duration(TerrainWork.workTurns(rule, unit, tile, name))
                rows.add(QuickTweaksManagementUi.button("$title ($time)", "Datch3-Shoreline-" + tile.position.toPrettyString() + name) {
                    if (TerrainWork.start(rule.id, unit, tile, name)) {
                        close()
                        world.shouldUpdate = true
                    } else {
                        status.setText(TerrainWork.startProblem(rule, unit, tile, name) ?: "The order is no longer available.")
                    }
                }).width(width).pad(3f).row()
            }
        }
        add(rows).row()
        add(status).width(width).pad(4f).row()
        addCloseButton("Cancel")
    }

    private fun label(origin: Tile, target: Tile): String {
        val clock = origin.tileMap.getNeighborTileClockPosition(origin, target)
        return target.lastTerrain.name + " " + target.position.toPrettyString() + " · " + clock + " o'clock"
    }
}
