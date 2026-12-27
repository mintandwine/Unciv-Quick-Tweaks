package com.unciv.quicktweaks.datch2

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.utils.Align
import com.unciv.logic.city.City
import com.unciv.logic.map.HexCoord
import com.unciv.logic.map.HexMath
import com.unciv.logic.map.tile.Tile
import com.unciv.logic.map.toHexCoord
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.input.onClick
import com.unciv.ui.components.tilegroups.TileGroup
import com.unciv.ui.components.tilegroups.TileGroupMap
import com.unciv.ui.components.tilegroups.TileSetStrings
import com.unciv.ui.components.widgets.ZoomableScrollPane
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.screens.basescreen.BaseScreen

internal fun deploymentTileLabel(tile: Tile): String {
    val name = if (tile.isCityCenter()) "City center" else tile.improvement.orEmpty()
    return name + " " + tile.position.toPrettyString()
}

/** The map is read-only. Picking a hex only changes the City editor draft. */
internal class PreferredDeploymentTilePopup(
    screen: BaseScreen,
    city: City,
    candidates: List<Tile>,
    current: HexCoord?,
    onPick: (HexCoord) -> Unit
) : QuickTweaksNavigationPopup(screen, showBack = false) {
    init {
        name = "CityDeployment-TilePicker"
        addGoodSizedLabel("Choose preferred tile", 24).row()
        addGoodSizedLabel("Pick an outlined tile to try first. Drag to pan or scroll to zoom.").row()

        val view = screen.game.worldScreen!!.selectedGameView
        val center = city.getCenterTile()
        val range = maxOf(city.getExpandRange(), city.getWorkRange())
        val tiles = LinkedHashSet<Tile>()
        center.forEachTileInDistance(range, { view.civView.hasExplored(view.getTile(it)) }) { tiles.add(it) }
        val eligible = candidates.filter { view.civView.hasExplored(view.getTile(it)) }.associateBy { it.position }
        tiles.addAll(eligible.values)
        val strings = TileSetStrings(city.civ.gameInfo.ruleset, screen.game.settings)
        val groups = tiles.map { TileGroup(view.getTile(it), strings) }
        val tileMap = center.tileMap
        val wrapped = if (tileMap.mapParameters.worldWrap) groups.filter { group ->
            val position = group.tileView.position()
            HexMath.getUnwrappedNearestTo(position, center.position, tileMap.maxLongitude).toHexCoord() != position
        }.toSet() else emptySet()

        val map = ZoomableScrollPane(20f, 20f).apply {
            style.background = ImageGetter.getWhiteDotDrawable().tint(Color.valueOf("111E2C"))
        }
        map.actor = TileGroupMap(map, groups, tileGroupsToUnwrap = wrapped)
        add(map).size(stageToShowOn.width * 0.76f, stageToShowOn.height * 0.46f).row()
        for (group in groups) group.update(view.civView)
        val selectable = groups.filter { it.tileView.position() in eligible }
        var selected = current?.let(eligible::get)
        val caption = "".toLabel().apply {
            name = "CityDeployment-TileSelection"
            setAlignment(Align.center)
        }
        add(caption).row()
        addCloseButton("Cancel").actor.name = "CityDeployment-TileCancel"
        val useTile = addButton("Use this tile") {
            val tile = selected ?: return@addButton
            close()
            onPick(tile.position)
        }.actor.apply { name = "CityDeployment-TileUse" }
        fun refresh() {
            useTile.isDisabled = selected == null
            caption.setText(selected?.let(::deploymentTileLabel) ?: "No tile selected")
            for (group in selectable) {
                val color = if (group.tileView.position() == selected?.position) Color.GOLD else Color.CYAN
                group.layerMisc.addHexOutline(color)
            }
        }
        for (group in selectable) {
            val tile = eligible.getValue(group.tileView.position())
            group.name = "CityDeployment-Tile" + tile.position.toPrettyString()
            group.onClick {
                selected = tile
                refresh()
            }
        }
        refresh()
        showListeners.add {
            val focus = selected?.position ?: center.position
            val group = groups.firstOrNull { it.tileView.position() == focus }
            validate()
            innerTable.validate()
            map.validate()
            if (group != null) map.scrollTo(
                group.x + group.width / 2, map.maxY - (group.y + group.height / 2), immediately = true
            )
            stageToShowOn.scrollFocus = map
        }
    }
}
