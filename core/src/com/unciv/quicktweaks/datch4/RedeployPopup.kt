package com.unciv.quicktweaks.datch4

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi
import com.unciv.ui.screens.worldscreen.WorldScreen

internal class RedeployPopup(world: WorldScreen, unit: MapUnit) :
    QuickTweaksNavigationPopup(world, showBack = false) {
    init {
        name = "Datch4-Destinations"
        addGoodSizedLabel(Redeployment.NAME, 24).row()
        val destinations = Redeployment.destinations(unit)
        val status = (if (destinations.isEmpty()) "No eligible destination is available." else
            "Choose a destination. Redeployment spends this Unit's remaining turn.").toLabel().apply { wrap = true }
        add(status).width(stageToShowOn.width * 0.62f).pad(5f).row()
        val rows = Table()
        for (tile in destinations) {
            val city = tile.getCity()?.name.orEmpty()
            val title = if (tile.isCityCenter()) city else tile.improvement + " · " + city
            val position = tile.position.toPrettyString()
            rows.add(QuickTweaksManagementUi.button("$title $position", "Datch4-Target-$position") {
                if (world.isPlayersTurn && Redeployment.transfer(unit, tile)) {
                    close()
                    world.mapHolder.setCenterPosition(tile.position, immediately = true, forceSelectUnit = unit)
                    world.shouldUpdate = true
                } else status.setText("This destination is no longer available.")
            }).fillX().pad(4f).row()
        }
        add(rows).row()
        addCloseButton("Cancel")
    }
}
