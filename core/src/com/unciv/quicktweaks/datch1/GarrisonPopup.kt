package com.unciv.quicktweaks.datch1

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

class GarrisonPopup(screen:BaseScreen,info:GameInfo,category:CivilopediaCategories,entryName:String)
    :QuickTweaksSavePopup(screen,info,category,entryName) {
    init {
        name="Datch1-Editor"
        val draft=info.quickTweaks?.garrison?.copy() ?: GarrisonRule()
        val enabled="Use custom garrison eligibility".toCheckBox(info.quickTweaks?.garrison!=null).apply {name="Datch1-Enabled"}
        val scope=FocusedSelectBox<String>(skin).apply {
            name="Datch1-Scope";setItems(*GarrisonEligibility.scopes.values.toTypedArray());selected=GarrisonEligibility.scopes.getValue(draft.scope)
        }
        val mode=FocusedSelectBox<String>(skin).apply {
            name="Datch1-Units";setItems(*GarrisonEligibility.modes.values.toTypedArray());selected=GarrisonEligibility.modes.getValue(draft.units)
        }
        addGoodSizedLabel("Garrison eligibility",24).row()
        add(enabled).left().pad(6f).row()
        add(scope).width(stageToShowOn.width*0.65f).pad(6f).row()
        add(mode).width(stageToShowOn.width*0.65f).pad(6f).row()
        addGoodSizedLabel("Eligible military units count for garrison policies, their maintenance exemption and city strength. Policies must still be adopted.").row()
        addGoodSizedLabel("City strength uses the original unit Strength x remaining health formula. Civilian and Air units are excluded. Naval slot is configured separately.").row()
        addGoodSizedLabel("Untick to restore native rules: Land military for policy eligibility; native city strength also counts a ship in the city.").row()
        add(message).width(stageToShowOn.width*0.7f).row()
        addCloseButton("Cancel")
        addButton("Apply and reload"){
            if(!busy){
                draft.scope=GarrisonEligibility.scopes.keys.elementAt(scope.selectedIndex)
                draft.units=GarrisonEligibility.modes.keys.elementAt(mode.selectedIndex)
                val error=GarrisonEligibility.problem(draft)
                if(error!=null){message.setText(error);pack()}
                else save((info.quickTweaks?.copy() ?: QuickTweaks()).also {it.garrison=if(enabled.isChecked)draft.copy() else null})
            }
        }.actor.name="Datch1-Apply"
    }
}