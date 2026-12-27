package com.unciv.quicktweaks.catch2

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.logic.*
import com.unciv.quicktweaks.catch2.extensions.OriginalDefinitions
import com.unciv.models.ruleset.unique.Unique
import com.unciv.quicktweaks.abilityediting.AbilityValuesPopup
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.*

class PolicyAbilitiesPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String, initialKind: Int = 0, initialSearch: String = "")
    : QuickTweaksSavePopup(screen,info,category,entryName) {
    init {
        name="Catch2-Policies";addGoodSizedLabel("Original abilities",25).row()
        addGoodSizedLabel("Choose a category. Native adoption, research and unit requirements stay.").row()
        val width=stageToShowOn.width*0.72f;val base=QuickTweaksCatalog.baseline(info)
        val search=UncivTextField("Find entry, group or ability").apply { name="Catch2-Search";text=initialSearch };val rows=Table()
        val kind=FocusedSelectBox<String>(skin).apply { name="Catch2-Kind";items=com.badlogic.gdx.utils.Array(OriginalDefinitions.labels.values.toTypedArray());selectedIndex=initialKind.coerceIn(0,OriginalAbilities.kinds.lastIndex) }
        fun refresh() {
            rows.clear();val query=search.text.trim()
            val selected=OriginalAbilities.kinds[kind.selectedIndex]
            for(policy in OriginalDefinitions.objects(selected,base).filter { (it.name+" "+OriginalDefinitions.subtitle(it)+" "+it.uniques.joinToString(" ")).contains(query,true) }.sortedBy {it.name}) {
                val edited=info.quickTweaks?.originalAbilities?.containsKey(selected+"/"+policy.name)==true
                val card=Table()
                card.add(QuickTweaksManagementUi.button(policy.name,"Catch2-"+selected+"-"+policy.name) {
                    if(!busy) {
                        val draft=info.quickTweaks?.originalAbilities?.get(selected+"/"+policy.name)?.copy() ?: OriginalAbilities.template(policy.name,base,selected)
                        val backKind=kind.selectedIndex;val backSearch=search.text
                        navigateTo(OriginalAbilityEditorPopup(pedia,info,category,entryName,draft)) { target,current -> PolicyAbilitiesPopup(target,current,category,entryName,backKind,backSearch) }
                    }
                }).left().pad(4f).row()
                QuickTweaksManagementUi.text(card,OriginalDefinitions.subtitle(policy)+(if(edited) " | Edited" else ""),width,Color.LIGHT_GRAY)
                rows.add(card).left().padBottom(5f).row()
            }
        }
        add(kind).width(width).pad(4f).row()
        add(search).width(width).pad(5f).row()
        add(AutoScrollPane(rows,skin).apply { setScrollingDisabled(true,false);setFadeScrollBars(false) }).width(width+20f).height(stageToShowOn.height*0.36f).row()
        addCloseButton("Close");val listener=object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){refresh()}};search.addListener(listener);kind.addListener(listener);refresh()
    }
}

class OriginalAbilityEditorPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String,
                                  private val draft: OriginalAbilityEdit) : QuickTweaksSavePopup(screen,info,category,entryName) {
    private val base=QuickTweaksCatalog.baseline(info)
    private val rows=Table()
    private val width=stageToShowOn.width*0.73f
    init {
        name="Catch2-Editor";addGoodSizedLabel(draft.kind+": "+draft.name,25).row()
        addGoodSizedLabel("Replace persistent effects. Native requirements and one-time rewards stay.").row()
        val scope=FocusedSelectBox<String>(skin).apply {
            name="Catch2-Scope";items=com.badlogic.gdx.utils.Array(OriginalAbilities.scopes.values.toTypedArray());selectedIndex=OriginalAbilities.scopes.keys.indexOf(draft.scope).coerceAtLeast(0)
            isDisabled=draft.kind=="Improvement"
            addListener(object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){draft.scope=OriginalAbilities.scopes.keys.toList()[selectedIndex]}})
        }
        add(scope).width(width).height(35f).pad(4f).row()
        add(AutoScrollPane(rows,skin).apply { setScrollingDisabled(true,false);setFadeScrollBars(false) }).width(width+20f).height(stageToShowOn.height*0.26f).row()
        add(QuickTweaksManagementUi.button("Borrow compatible effects","Catch2-Borrow") {
            if(!busy) PolicyEffectLibraryPopup(pedia,base,draft) { picked ->
                for(text in picked) if(text !in draft.effects()) draft.additions.add(text)
                refresh()
            }.open(force=true)
        }).pad(4f).row()
        add(message).width(width).pad(5f).row();addCloseButton("Cancel")
        addButton("Apply and reload") {
            if(!busy) {
                val problem=if(draft.isEmpty()) null else OriginalAbilities.problem(draft,base)
                if(problem!=null){message.setText(problem);pack()}
                else {
                    val tweaks=info.quickTweaks?.copy() ?: QuickTweaks();val key=OriginalAbilities.key(draft)
                    if(draft.isEmpty()) tweaks.originalAbilities.remove(key) else tweaks.originalAbilities[key]=draft.copy()
                    save(tweaks)
                }
            }
        }.actor.name="Catch2-Apply"
        refresh()
    }
    private fun values(effect:String,changed:(String)->Unit) {
        AbilityValuesPopup(pedia,effect,{OriginalAbilities.effectProblem(it,base,draft.kind,OriginalDefinitions.find(draft.kind,draft.name,base))},{ changed(it);refresh() },"Catch2").open(force=true)
    }
    private fun refresh() {
        rows.clear()
        for((index,original) in draft.originalEffects.withIndex()) {
            val current=draft.effect(index);val reason=OriginalAbilities.effectProblem(original,base,draft.kind,OriginalDefinitions.find(draft.kind,draft.name,base))
            QuickTweaksManagementUi.text(rows,"Original: "+original,width)
            if(current!=original) QuickTweaksManagementUi.text(rows,"Current: "+current.ifEmpty { "Disabled" },width,Color.GREEN)
            if(reason!=null) QuickTweaksManagementUi.text(rows,"Unchanged: "+reason,width,Color.LIGHT_GRAY)
            else {
                val actions=Table()
                actions.add(QuickTweaksManagementUi.button("Edit values","Catch2-Values-"+index) { if(!busy) values(current.ifEmpty {original}) {draft.set(index,it)} }.apply {isDisabled=Unique(original).params.isEmpty()}).pad(3f)
                actions.add(QuickTweaksManagementUi.button(if(current.isEmpty()) "Enable original" else "Disable","Catch2-Disable-"+index) { if(!busy){draft.set(index,if(current.isEmpty()) original else "");refresh()} }).pad(3f)
                actions.add(QuickTweaksManagementUi.button("Restore original","Catch2-Restore-"+index) { if(!busy){draft.changes.remove(index.toString());refresh()} }.apply {isDisabled=current==original}).pad(3f)
                rows.add(actions).left().padBottom(12f).row()
            }
        }
        for((index,text) in draft.additions.withIndex()) {
            QuickTweaksManagementUi.text(rows,"Added: "+text,width,Color.GREEN);val actions=Table()
            actions.add(QuickTweaksManagementUi.button("Edit values","Catch2-AddedValues-"+index) {if(!busy) values(text){draft.additions[index]=it}}.apply {isDisabled=Unique(text).params.isEmpty()}).pad(3f)
            actions.add(QuickTweaksManagementUi.button("Remove effect","Catch2-RemoveAdded-"+index){if(!busy){draft.additions.removeAt(index);refresh()}}).pad(3f)
            rows.add(actions).left().padBottom(12f).row()
        }
        if(draft.kind=="Technology") {
            val related=OriginalDefinitions.relatedImprovements(draft.name,base)
            if(related.isNotEmpty())QuickTweaksManagementUi.text(rows,"Related Improvement bonuses (All nations):",width,Color.LIGHT_GRAY)
            for(improvement in related) rows.add(QuickTweaksManagementUi.button(improvement.name,"Catch2-Related-"+improvement.name) {
                if(!busy) {
                    val next=info.quickTweaks?.originalAbilities?.get("Improvement/"+improvement.name)?.copy() ?: OriginalAbilities.template(improvement.name,base,"Improvement")
                    val parentDraft=draft.copy()
                    navigateTo(OriginalAbilityEditorPopup(pedia,info,category,entryName,next)) { target,current -> OriginalAbilityEditorPopup(target,current,category,entryName,parentDraft.copy()) }
                }
            }).left().pad(4f).row()
        }
        rows.invalidateHierarchy()
    }
}

private class PolicyEffectLibraryPopup(screen: BaseScreen, base: com.unciv.models.ruleset.Ruleset,
    draft: OriginalAbilityEdit, picked:(List<String>)->Unit) : QuickTweaksNavigationPopup(screen, showBack = false) {
    init {
        name="Catch2-Library";addGoodSizedLabel("Borrow compatible effects",24).row()
        addGoodSizedLabel("Compatible native effects from this category. Rewards and unlocks stay unchanged.").row()
        val width=stageToShowOn.width*0.71f;val search=UncivTextField("Search effect text or donor entry").apply {name="Catch2-LibrarySearch"}
        val source=FocusedSelectBox<String>(skin).apply {name="Catch2-Source";items=com.badlogic.gdx.utils.Array((listOf("All entries")+OriginalDefinitions.objects(draft.kind,base).map {it.name}.sorted()).toTypedArray())}
        val rows=Table();val chosen=linkedSetOf<String>();val choices=OriginalAbilities.library(base,draft.kind,OriginalDefinitions.find(draft.kind,draft.name,base))
        fun refresh(){
            rows.clear()
            for((text,donors) in choices.filter {(source.selectedIndex==0 || source.selected in it.second) && (it.first+" "+it.second.joinToString(" ")).contains(search.text.trim(),true)}) {
                rows.add("Select".toCheckBox(text in chosen){if(it)chosen.add(text) else chosen.remove(text)}.apply {name="Catch2-Choose-"+text;isDisabled=text in draft.effects()}).left().pad(3f).row()
                QuickTweaksManagementUi.text(rows,text,width);QuickTweaksManagementUi.text(rows,"From: "+donors.take(4).joinToString(", "),width,Color.LIGHT_GRAY)
            }
            rows.invalidateHierarchy()
        }
        add(source).width(width).pad(4f).row();add(search).width(width).pad(4f).row()
        add(AutoScrollPane(rows,skin).apply {setScrollingDisabled(true,false);setFadeScrollBars(false)}).width(width+20f).height(stageToShowOn.height*0.4f).row()
        addCloseButton("Cancel");addButton("Add selected abilities"){picked(chosen.toList());close()}.actor.name="Catch2-AddSelected"
        val listener=object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){refresh()}};search.addListener(listener);source.addListener(listener);refresh()
    }
}