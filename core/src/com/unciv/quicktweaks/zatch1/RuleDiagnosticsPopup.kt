package com.unciv.quicktweaks.zatch1

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.*
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi

/** No save callbacks, files, polling or retained diagnostic history. */
class RuleDiagnosticsPopup(screen:BaseScreen,private val info:GameInfo,initialSearch:String="") : QuickTweaksNavigationPopup(screen) {
    private val width=stageToShowOn.width*0.74f
    private val base=QuickTweaksCatalog.baseline(info)
    private val entries=QuickTweaksCatalog.entries(info)
    private val search=UncivTextField("Find rule, target or condition",initialSearch).apply {name="Zatch1-Search"}
    private val civs=info.civilizations.filter {!it.isBarbarian && !it.isSpectator()}
    private val mapUnit = screen.game.worldScreen?.takeIf { it.gameInfo === info }?.bottomUnitTable?.selectedUnit
    private val nation=FocusedSelectBox<String>(skin).apply {
        name="Zatch1-Nation";items=GdxArray(civs.map {it.civName}.toTypedArray())
        val initialNation = mapUnit?.civName ?: info.getCurrentPlayerCivilization().civName
        selectedIndex = civs.indexOfFirst { it.civName == initialNation }.coerceAtLeast(0)
    }
    private val context=FocusedSelectBox<String>(skin).apply {name="Zatch1-Context"}
    private var contexts=emptyList<GameContext>()
    private val rows=Table()
    init {
        name="Zatch1-Rules";addGoodSizedLabel("Rules check / explain",25).row()
        addGoodSizedLabel("Read-only. MET checks current conditions; events still wait for real gameplay.").row()
        add(nation).width(width).height(36f).pad(3f).row()
        add(context).width(width).height(36f).pad(3f).row()
        add(search).width(width).height(36f).pad(3f).row()
        add(AutoScrollPane(rows,skin).apply {setScrollingDisabled(true,false);setFadeScrollBars(false)})
            .width(width+20f).height(stageToShowOn.height*0.38f).row()
        addCloseButton("Close")
        nation.addListener(object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){updateContexts();refresh()}})
        val listener=object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){refresh()}}
        updateContexts(mapUnit?.id)
        context.addListener(listener);search.addListener(listener);refresh()
    }
    private fun updateContexts(selectedUnitId: Int? = null){
        val civ=civs.getOrNull(nation.selectedIndex) ?: return
        val labels=arrayListOf("Nation only");val states=arrayListOf(civ.state)
        for(city in civ.cities){labels.add("City: "+city.name);states.add(GameContext(city))}
        for(unit in civ.units.getCivUnits().filter {it.hasTile()}){
            labels.add("Unit: "+unit.name+" @ "+unit.currentTile.position);states.add(GameContext(unit))
        }
        contexts=states;context.items=GdxArray(labels.toTypedArray())
        context.selectedIndex = if (selectedUnitId == null) 0
            else states.indexOfFirst { it.relevantUnit?.id == selectedUnitId }.coerceAtLeast(0)
    }
    private fun refresh(){
        val state=contexts.getOrNull(context.selectedIndex) ?: return
        rows.clear();val query=search.text.trim()
        val shown=entries.filter {(it.name+" "+it.kind+" "+QuickTweaksCatalog.description(it,base)).contains(query,true)}
        if(shown.isEmpty())QuickTweaksManagementUi.text(rows,"No matching saved rules / edits.",width)
        for(entry in shown){
            QuickTweaksManagementUi.text(rows,entry.name+" | "+QuickTweaksCatalog.category(entry,base),width,Color.GOLD)
            for(line in RuleDiagnostics.explain(info,entry,state,base))
                QuickTweaksManagementUi.text(rows,line.status+": "+line.text,width,
                    if(line.status.contains("NOT") || line.status in setOf("REVIEW", "UNAVAILABLE"))Color.ORANGE else Color.LIGHT_GRAY)
        }
        rows.invalidateHierarchy()
    }
}
