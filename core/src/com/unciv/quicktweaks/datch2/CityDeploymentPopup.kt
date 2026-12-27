package com.unciv.quicktweaks.datch2

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Align
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.city.*
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.extensions.toTextButton
import com.unciv.ui.components.input.onActivation
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.*

class CityDeploymentPopup(screen:BaseScreen,info:GameInfo,private val cityId:String,draft:CityDeploymentOrder?=null)
    :QuickTweaksSavePopup(screen,info,CivilopediaCategories.Unit,"") {
    init {
        name="CityDeployment-Editor"
        previous={target,current->CityQuickTweaks.open(target,current,cityId)}
        val city=CitySettings.find(info,cityId)!!
        val initial=draft?.copy() ?: CitySettings.record(city)?.deploymentOrder?.copy() ?: CityDeploymentOrder()
        val priority=FocusedSelectBox<String>(skin).apply {
            name="CityDeployment-Priority";setItems("Inherit general setting","Camps first","City center first")
            selectedIndex=when(initial.campsFirst){null->0;true->1;false->2}
        }
        val distance=FocusedSelectBox<String>(skin).apply {
            name="CityDeployment-Distance";setItems("Inherit general setting","Nearest first","Farthest first")
            selectedIndex=when(initial.farthestFirst){null->0;false->1;true->2}
        }
        var draftTile = initial.preferredTile
        val eligibleTiles = Deployment.effective(city)?.let { Deployment.candidates(city, it) }.orEmpty()
        fun selection()=CityDeploymentOrder().apply {
            preferredTile = draftTile
            campsFirst=when(priority.selectedIndex){1->true;2->false;else->null}
            farthestFirst=when(distance.selectedIndex){1->false;2->true;else->null}
        }
        val preview="".toLabel().apply {name="CityDeployment-Preview";wrap=true}
        fun refresh(){
            val general=info.quickTweaks?.deployment
            val values=selection()
            val first=values.campsFirst ?: general?.campsFirst
            val far=values.farthestFirst ?: general?.farthestFirst
            preview.setText("Automatic order: "+when(first){null->"General disabled";true->"Camps first";false->"City center first"}+
                " / "+when(far){null->"General disabled";true->"Farthest first";false->"Nearest first"})
        }
        val listener=object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){refresh()}}
        priority.addListener(listener);distance.addListener(listener)
        addGoodSizedLabel("Deployment order - "+city.name,24).row()
        if (eligibleTiles.isEmpty()) addGoodSizedLabel(CityQuickTweaks.deploymentStatus(city)).row()

        add(Table().apply {
            defaults().pad(5f)
            add("Priority".toLabel()).left()
            add(priority).width(stageToShowOn.width * 0.48f).row()
            add("Distance".toLabel()).left()
            add(distance).width(stageToShowOn.width * 0.48f)
        }).row()
        add(preview).width(stageToShowOn.width*0.7f).pad(6f).row()

        val preferredLabel = "".toLabel().apply {
            name = "CityDeployment-PreferredTile"
            wrap = true
            setAlignment(Align.center)
        }
        val clearTile = "Clear preferred tile".toTextButton().apply { name = "CityDeployment-ClearTile" }
        fun refreshPreferredTile() {
            val position = draftTile
            val tile = eligibleTiles.firstOrNull { it.position == position }
            val value = when {
                position == null -> "None"
                tile != null -> deploymentTileLabel(tile)
                else -> position.toPrettyString() + " (inactive)"
            }
            preferredLabel.setText("Preferred tile: " + value)
            clearTile.isDisabled = position == null
        }
        val chooseTile = QuickTweaksManagementUi.button("Choose on map", "CityDeployment-ChooseTile") {
            if (!busy) PreferredDeploymentTilePopup(screen, city, eligibleTiles, draftTile) {
                draftTile = it
                refreshPreferredTile()
            }.open(force = true)
        }.apply { isDisabled = eligibleTiles.isEmpty() }
        clearTile.onActivation {
            if (!busy) {
                draftTile = null
                refreshPreferredTile()
            }
        }
        add(preferredLabel).width(stageToShowOn.width * 0.7f).row()
        add(Table().apply {
            add(chooseTile).padRight(8f)
            add(clearTile)
        }).padBottom(5f).row()
        refreshPreferredTile()
        val general=QuickTweaksManagementUi.button("General deployment settings","CityDeployment-General"){
            val unsaved=selection()
            val older=previous
            navigateTo(DeploymentPopup(screen,info,CivilopediaCategories.Unit,"")){target,current->
                CityDeploymentPopup(CityQuickTweaks.host(target,current,cityId),current,cityId,unsaved).also {it.previous=older}
            }
        }
        add(general).width(stageToShowOn.width*0.6f).pad(6f).row()
        add(message).width(stageToShowOn.width*0.7f).row()
        addCloseButton("Cancel")
        addButton("Apply and reload"){
            if(!busy){
                val blocked=CityQuickTweaks.reason(screen,city)
                if(blocked!=null){message.setText(blocked);pack()}
                else{
                    val tweaks=info.quickTweaks?.copy() ?: QuickTweaks()
                    CitySettings.setOrder(tweaks,city,selection());save(tweaks)
                }
            }
        }.actor.name="CityDeployment-Apply"
        refresh()
    }
}