package com.unciv.quicktweaks.city

import com.unciv.logic.GameInfo
import com.unciv.logic.city.City
import com.unciv.quicktweaks.datch2.CityDeploymentPopup
import com.unciv.quicktweaks.datch2.Deployment
import com.unciv.quicktweaks.datch2.DeploymentPopup
import com.unciv.quicktweaks.datch5.GovernorPopup
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.quicktweaks.navigation.QuickTweaksReturn
import com.unciv.ui.components.extensions.toTextButton
import com.unciv.ui.components.input.onActivation
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.cityscreen.CityScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksController
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi

/** Shared City context/routes; every City feature edits one canonical saved record. */
object CityQuickTweaks {
    fun reason(screen:BaseScreen,city:City):String? =
        if(city.civ!=city.civ.gameInfo.getCurrentPlayerCivilization())"Only your own City settings can be edited."
        else QuickTweaksController.unavailableReason(screen.game,city.civ.gameInfo.ruleset)

    fun host(screen:BaseScreen,info:GameInfo,id:String):BaseScreen {
        val game=screen.game
        val city=CitySettings.find(info,id) ?: return screen
        val current=game.getScreen()
        if(current is CityScreen && current.cityView.getCity().id==id && game.gameInfo===info)return current
        val world=game.worldScreen ?: return screen
        // pushScreen is deferred. Return the new host itself so its popup never attaches to the old World screen.
        val next=CityScreen(world.selectedGameView.getCityView(city))
        if(current is CityScreen)game.replaceCurrentScreen {next}
        else{
            if(current!==world)game.resetToWorldScreen()
            game.pushScreen {next}
        }
        return next
    }
    fun open(screen:BaseScreen,info:GameInfo,id:String){
        CityQuickTweaksPopup(host(screen,info,id),info,id).open()
    }
    fun edit(screen:BaseScreen,info:GameInfo,id:String,back:QuickTweaksReturn?=null){
        val parent=host(screen,info,id)
        val governor = CitySettings.find(info, id)?.let { CitySettings.record(it)?.governor }
        val editor = if (governor != null) GovernorPopup(parent, info, id) else CityDeploymentPopup(parent, info, id)
        editor.also {popup->
            if(back!=null)popup.previous={target,current->back(target.game.resetToWorldScreen(),current)}
        }.open()
    }
    fun button(screen:CityScreen)= "City Quick Tweaks".toTextButton().apply {
        name="CityQuickTweaks-Open"
        isDisabled=!screen.cityView.isOwnedByViewer()
        onActivation {open(screen,screen.game.gameInfo!!,screen.cityView.getCity().id)}
    }
    fun deploymentStatus(city:City):String=when {
        city.civ.gameInfo.quickTweaks?.deployment==null ->
            "Inactive: general Deployment locations is disabled. City changes are saved but will not take effect until it is enabled."
        Deployment.effective(city)==null ->
            "Inactive: general deployment Scope does not include this City's owner."
        else -> "Active: City order fields override the general order; Inherit follows the current general setting."
    }
}

class CityQuickTweaksPopup(screen:BaseScreen,info:GameInfo,private val cityId:String)
    :QuickTweaksNavigationPopup(screen,showBack=false) {
    init {
        name="CityQuickTweaks-Home"
        val city=CitySettings.find(info,cityId)
        addGoodSizedLabel("City Quick Tweaks - "+(city?.name ?: "City unavailable"),24).row()
        addGoodSizedLabel("City-specific settings. Inherit uses the current general setting.").row()
        if(city!=null){
            addGoodSizedLabel(CityQuickTweaks.deploymentStatus(city)).row()
            val existing=CitySettings.record(city)
            addGoodSizedLabel(existing?.let {CitySettings.description(it)} ?: "This City inherits all general settings.").row()
            val blocked=CityQuickTweaks.reason(screen,city)
            if(blocked!=null)addGoodSizedLabel(blocked).row()
            val edit=QuickTweaksManagementUi.button("Deployment order","CityQuickTweaks-Deployment"){
                navigateTo(CityDeploymentPopup(screen,info,cityId)){target,current->
                    CityQuickTweaksPopup(CityQuickTweaks.host(target,current,cityId),current,cityId)
                }
            }.apply {isDisabled=blocked!=null}
            add(edit).width(stageToShowOn.width*0.6f).pad(6f).row()
            val governor = QuickTweaksManagementUi.button("Governor", "CityQuickTweaks-Governor") {
                navigateTo(GovernorPopup(screen, info, cityId)) { target, current ->
                    CityQuickTweaksPopup(CityQuickTweaks.host(target, current, cityId), current, cityId)
                }
            }.apply { isDisabled = blocked != null }
            add(governor).width(stageToShowOn.width * 0.6f).pad(6f).row()
            val general=QuickTweaksManagementUi.button("General deployment settings","CityQuickTweaks-General"){
                navigateTo(DeploymentPopup(screen,info,CivilopediaCategories.Unit,"")){target,current->
                    CityQuickTweaksPopup(CityQuickTweaks.host(target,current,cityId),current,cityId)
                }
            }.apply {isDisabled=blocked!=null}
            add(general).width(stageToShowOn.width*0.6f).pad(6f).row()
        }
        addCloseButton("Back to City").actor.name="CityQuickTweaks-BackCity"
        addButton("Back to Quick Tweaks"){showHome(screen)}.actor.name="QuickTweaks-BackHome"
    }
}