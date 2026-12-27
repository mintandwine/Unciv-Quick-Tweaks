package com.unciv.quicktweaks.datch1.navalslot

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

class NavalSlotPopup(screen:BaseScreen,info:GameInfo,category:CivilopediaCategories,entryName:String)
    :QuickTweaksSavePopup(screen,info,category,entryName) {
    init {
        name="NavalSlot-Editor"
        val draft=info.quickTweaks?.navalSlot?.copy() ?: NavalSlotRule().apply {area="cityWater"}
        val enabled="Enable a separate naval military slot".toCheckBox(info.quickTweaks?.navalSlot!=null).apply {name="NavalSlot-Enabled"}
        val scope=FocusedSelectBox<String>(skin).apply {
            name="NavalSlot-Scope";setItems("My nation","All nations");selectedIndex=if(draft.scope=="my")0 else 1
        }
        val area=FocusedSelectBox<String>(skin).apply {
            name="NavalSlot-Area";setItems(*NavalSlots.areas.values.toTypedArray())
            selected=NavalSlots.areas.getValue(draft.area)
        }
        addGoodSizedLabel("Naval slot",24).row()
        add(enabled).left().pad(6f).row()
        add(scope).width(stageToShowOn.width*0.65f).pad(6f).row()
        add(area).width(stageToShowOn.width*0.65f).pad(6f).row()
        addGoodSizedLabel("One Land military + one Water military + one Civilian. Same civilization's units only. Normal embarkation, ocean access and territory rules still apply.").row()
        addGoodSizedLabel("In Cities, choose a unit icon. On water and active canals, click the tile again to cycle units. The ship defends first on water and canals.").row()
        addGoodSizedLabel("Garrison eligibility remains separate. City defense and city policy bonuses still use one garrison. No extra stacking on ordinary land.").row()
        addGoodSizedLabel("Separate affected military stacks before disabling, narrowing Area / Scope, gifting, or resetting all edits.").row()
        add(message).width(stageToShowOn.width*0.7f).row();addCloseButton("Cancel")
        addButton("Apply and reload"){
            if(!busy){
                draft.scope=if(scope.selectedIndex==0)"my" else "all"
                draft.area=NavalSlots.areas.keys.elementAt(area.selectedIndex)
                save((info.quickTweaks?.copy() ?: QuickTweaks()).also {it.navalSlot=if(enabled.isChecked)draft.copy() else null})
            }
        }.actor.name="NavalSlot-Apply"
    }
}