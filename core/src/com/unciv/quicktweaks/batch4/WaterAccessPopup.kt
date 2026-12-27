package com.unciv.quicktweaks.batch4

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

class WaterAccessPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    init {
        name = "Batch4-Editor"
        val draft = info.quickTweaks?.waterAccess?.copy() ?: WaterAccessRule()
        val scope = FocusedSelectBox<String>(skin).apply {
            name = "Batch4-Scope"; setItems("My nation", "All nations"); selectedIndex = if (draft.scope == "my") 0 else 1
        }
        val buildings = "Allow coastal buildings / wonders".toCheckBox(draft.buildings).apply { name = "Batch4-Buildings" }
        val units = "Allow naval units / water Great People".toCheckBox(draft.units).apply { name = "Batch4-Units" }
        addGoodSizedLabel("Owned-water access", 24).row()
        addGoodSizedLabel("A city with its own non-lake water tile can use the selected construction permissions.").row()
        add(scope).width(stageToShowOn.width * 0.6f).pad(6f).row()
        add(buildings).left().pad(6f).row(); add(units).left().pad(6f).row()
        add("Ships and water Great People use the nearest legal owned water tile, then coordinate order.\nNo free tile: placement fails normally. Lakes grant no extra access.\nHarbor connections use that same nearest owned water endpoint (ignoring unit occupancy).\nNormal coastal cities keep their existing placement/routes. Costs, technology and other requirements remain.\nUntick both to disable. Reset does not remove completed buildings or units.".toLabel().apply { wrap = true })
            .width(stageToShowOn.width * 0.7f).pad(8f).row()
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Cancel")
        addButton("Apply and reload") {
            if (!busy) {
                draft.scope = if (scope.selectedIndex == 0) "my" else "all"
                draft.buildings = buildings.isChecked; draft.units = units.isChecked
                val rule = draft.takeIf { it.buildings || it.units }
                val error = rule?.let { WaterAccess.problem(it, info.ruleset) }
                if (error != null) { message.setText(error); pack() }
                else save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.waterAccess = rule?.copy() })
            }
        }.actor.name = "Batch4-Apply"
    }
}