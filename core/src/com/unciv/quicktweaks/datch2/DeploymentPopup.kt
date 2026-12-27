package com.unciv.quicktweaks.datch2

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

class DeploymentPopup(screen:BaseScreen,info:GameInfo,category:CivilopediaCategories,entryName:String)
    :QuickTweaksSavePopup(screen,info,category,entryName) {
    init {
        name="Datch2-Editor"
        val draft=info.quickTweaks?.deployment?.copy() ?: Deployment.template(info.ruleset)
        val enabled="Enable deployment locations".toCheckBox(info.quickTweaks?.deployment!=null).apply {name="Datch2-Enabled"}
        val scope=FocusedSelectBox<String>(skin).apply {
            name="Datch2-Scope";setItems("My nation","All nations");selectedIndex=if(draft.scope=="my")0 else 1
        }
        val targets=Deployment.targets(info.ruleset)
        val target=FocusedSelectBox<String>(skin).apply {
            name="Datch2-Target";setItems(*targets.values.toTypedArray());selected=targets[draft.unitTarget] ?: items.first()
        }
        val shortcuts=linkedMapOf<String,List<String>>().apply {
            if("Citadel" in info.ruleset.tileImprovements)put("Citadel only",listOf("Citadel"))
            if("Citadel" in info.ruleset.tileImprovements && "Fort" in info.ruleset.tileImprovements)
                put("Citadel + Fort",listOf("Citadel","Fort"))
            put("Custom",emptyList())
        }
        val camps=FocusedSelectBox<String>(skin).apply {
            name="Datch2-Camps";setItems(*shortcuts.keys.toTypedArray())
            selected=shortcuts.entries.firstOrNull {it.key!="Custom" && it.value.toSet()==draft.improvements.toSet()}?.key ?: "Custom"
        }
        val priority=FocusedSelectBox<String>(skin).apply {
            name="Datch2-Priority";setItems("Camps first","City center first");selectedIndex=if(draft.campsFirst)0 else 1
        }
        val order=FocusedSelectBox<String>(skin).apply {
            name="Datch2-Order";setItems("Nearest first","Farthest first");selectedIndex=if(draft.farthestFirst)1 else 0
        }
        val summary="".toLabel().apply {name="Datch2-CampSummary";wrap=true}
        fun refresh(){summary.setText("Selected camps: "+draft.improvements.joinToString().ifEmpty {"None; choose Custom Improvements."})}
        fun changed(action:()->Unit)=object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){action()}}
        addGoodSizedLabel("Deployment locations",24).row()
        addGoodSizedLabel("General defaults for City-produced and purchased military units. Override an individual City order in City Quick Tweaks; disabling here pauses all City orders.").row()
        add(enabled).left().pad(4f).row()
        fun choice(label:String,actor:Actor){
            val row=Table();row.add(label.toLabel()).left().padRight(12f)
            row.add(actor).width(stageToShowOn.width*0.43f).fillX()
            add(row).pad(3f).row()
        }
        choice("Scope",scope);choice("Units",target);choice("Camps",camps)
        val custom=com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi.button("Choose custom Improvements"){
            val picker=QuickTweaksNavigationPopup(screen,showBack=false)
            picker.name="Datch2-CampPicker"
            picker.addGoodSizedLabel("Choose deployment Improvements",24).row()
            val search=UncivTextField("Search Improvements").apply {name="Datch2-CampSearch"}
            val rows=Table()
            val checks=Deployment.improvements(info.ruleset).associateWith {imp->
                imp.toCheckBox(imp in draft.improvements).apply {name="Datch2-Camp-"+imp}
            }
            fun filter(){
                rows.clear();checks.filterKeys {it.contains(search.text,ignoreCase=true)}.values.forEach {rows.add(it).left().pad(3f).row()}
            }
            search.addListener(changed {filter()})
            picker.add(search).width(stageToShowOn.width*0.60f).row()
            picker.add(AutoScrollPane(rows,skin).apply {setScrollingDisabled(true,false);setFadeScrollBars(false)})
                .width(stageToShowOn.width*0.65f).height(stageToShowOn.height*0.42f).row()
            picker.addCloseButton("Cancel")
            picker.addButton("Use selected"){
                val selected=checks.filterValues {it.isChecked}.keys
                if(selected.isNotEmpty()){
                    draft.improvements=ArrayList(selected);camps.selected="Custom";refresh();picker.close()
                }
            }.actor.name="Datch2-UseCamps"
            filter();picker.open(force=true)
        }
        add(custom).pad(4f).row()
        custom.name="Datch2-Custom";custom.isDisabled=camps.selected!="Custom"
        camps.addListener(changed {
            if(camps.selected!="Custom")draft.improvements=ArrayList(shortcuts.getValue(camps.selected))
            custom.isDisabled=camps.selected!="Custom";refresh()
        })
        add(summary).width(stageToShowOn.width*0.67f).pad(3f).row()
        choice("Priority",priority);choice("Distance",order)
        addGoodSizedLabel("Only owned, unpillaged camps in the producing City's territory. Skip blocked tiles; ties use x / y. Native fallback, costs, unlocks and City bonuses remain.").row()
        add(message).width(stageToShowOn.width*0.7f).row()
        addCloseButton("Cancel")
        addButton("Apply and reload"){
            if(!busy){
                draft.scope=if(scope.selectedIndex==0)"my" else "all"
                draft.unitTarget=targets.keys.elementAt(target.selectedIndex)
                draft.campsFirst=priority.selectedIndex==0;draft.farthestFirst=order.selectedIndex==1
                val error=if(enabled.isChecked)Deployment.problem(draft,info.ruleset) else null
                if(error!=null){message.setText(error);pack()}
                else save((info.quickTweaks?.copy() ?: QuickTweaks()).also {it.deployment=if(enabled.isChecked)draft.copy() else null})
            }
        }.actor.name="Datch2-Apply"
        refresh()
    }
}