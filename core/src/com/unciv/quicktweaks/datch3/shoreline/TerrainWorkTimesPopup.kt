package com.unciv.quicktweaks.datch3.shoreline

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.quicktweaks.datch3.TerrainWork
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.input.onChange
import com.unciv.ui.screens.basescreen.BaseScreen

internal class TerrainWorkTimesPopup(screen: BaseScreen, draft: TileRule, ruleset: Ruleset) :
    QuickTweaksNavigationPopup(screen, showBack = false) {
    init {
        name = "Datch3-WorkTimes"
        val shoreline = draft.type == ShorelineWork.TYPE
        addGoodSizedLabel("Work time by terrain", 24).row()
        addGoodSizedLabel(if (shoreline) "Set a time based on the target's current terrain."
            else "Set a time for an allowed destination.").row()
        val width = stageToShowOn.width * 0.66f
        val rows = Table()
        val choices = listOf("Use default") + TerrainWork.durations.map(TerrainWork::duration)
        val terrains = if (shoreline) TerrainWork.timeOverrides(draft, ruleset) else draft.allowed.sorted()
        if (terrains.isEmpty()) addGoodSizedLabel("Choose an allowed destination first.").row()
        for (terrain in terrains) {
            val box = FocusedSelectBox<String>(skin).apply {
                name = "Datch3-Time-" + terrain
                items = GdxArray(choices.toTypedArray())
                selectedIndex = (draft.workTimes[terrain] ?: -1) + 1
                onChange {
                    if (selectedIndex == 0) draft.workTimes.remove(terrain)
                    else draft.workTimes[terrain] = selectedIndex - 1
                }
            }
            rows.add(terrain.toLabel()).left().width(width * 0.56f).pad(4f)
            rows.add(box).width(width * 0.44f).pad(4f).row()
        }
        add(rows).row()
        addCloseButton("Done")
    }
}
