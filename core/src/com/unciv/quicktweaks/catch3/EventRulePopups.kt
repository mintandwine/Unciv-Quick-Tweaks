package com.unciv.quicktweaks.catch3

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.*
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.*
import com.unciv.UncivGame
import com.unciv.quicktweaks.eatch1.StoryPopups
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.*

class EventRulesPopup(screen:BaseScreen,info:GameInfo,category:CivilopediaCategories,entryName:String)
    : QuickTweaksSavePopup(screen,info,category,entryName) {
    init {
        name="Catch3-Rules";addGoodSizedLabel("Event rules",25).row()
        addGoodSizedLabel("When -> If -> Do. Future real events only; no rewards on load.").row()
        val rows=Table();val width=stageToShowOn.width*0.73f
        val rules=info.quickTweaks?.eventRules?.values.orEmpty()
        if(rules.isEmpty())QuickTweaksManagementUi.text(rows,"No event rules. Choose an event, conditions and a compatible reward.",width)
        fun edit(rule:EventRule){if(!busy)navigateTo(EventRuleEditorPopup(pedia,info,category,entryName,rule.copy())){target,current->EventRulesPopup(target,current,category,entryName)}}
        for(rule in rules){
            val card=Table();QuickTweaksManagementUi.text(card,rule.name,width)
            QuickTweaksManagementUi.text(card,EventRules.description(rule),width,Color.LIGHT_GRAY)
            val actions=Table()
            actions.add(QuickTweaksManagementUi.button("Edit","Catch3-Edit-"+rule.id){edit(rule)}).pad(4f)
            actions.add(QuickTweaksManagementUi.button("Remove","Catch3-Remove-"+rule.id){
                if(!busy)QuickTweaksManagementUi.confirm(pedia,"Remove this event rule? Earned rewards and territory stay.","Remove rule"){
                    save((info.quickTweaks?.copy() ?: QuickTweaks()).also {it.eventRules.remove(rule.id)})
                }
            }).pad(4f)
            card.add(actions).left().row();rows.add(card).left().padBottom(10f).row()
        }
        add(AutoScrollPane(rows,skin).apply {setScrollingDisabled(true,false);setFadeScrollBars(false)}).width(width+20f).height(stageToShowOn.height*0.3f).row()
        add(message).width(width).row();addCloseButton("Close")
        addButton("New rule"){edit(EventRule())}.actor.name="Catch3-New"
    }
}

class EventRuleEditorPopup(screen:BaseScreen,info:GameInfo,category:CivilopediaCategories,entryName:String,
    private val draft:EventRule):QuickTweaksSavePopup(screen,info,category,entryName) {
    private val base=QuickTweaksCatalog.baseline(info)
    private val width=stageToShowOn.width*0.74f
    private fun box(id:String,values:List<String>,selected:String)=FocusedSelectBox<String>(skin).apply {
        name="Catch3-"+id;items=GdxArray(values.toTypedArray());if(selected in values)this.selected=selected
    }
    private val title=UncivTextField("Rule name",draft.name).apply {name="Catch3-Name";maxLength=80}
    private val event=box("Event",EventRules.events.values.toList(),EventRules.events[draft.event]!!)
    private val storyText = TextArea(draft.storyText, skin).apply {
        name = "Eatch1-Text"
        messageText = "Enter the text to show"
        maxLength = StoryPopups.MAX_TEXT
        if (!UncivGame.Current.settings.blinkTypingCursor) setBlinkTime(86400f)
    }
    private val sourceSearch=UncivTextField("Find event source").apply {name="Catch3-SourceSearch"}
    private val source=box("Source",listOf("Choose source"),"Choose source")
    private val scope=box("Scope",EventRules.scopes.values.toList(),EventRules.scopes[draft.scope]!!)
    private val governor = box("Governor", listOf("Any City") + com.unciv.quicktweaks.datch5.GovernorRole.entries.map { it.name },
        draft.governor?.name ?: "Any City")
    private val effect=box("Effect",EventRules.effects.values.toList(),EventRules.effects[draft.effect]!!)
    private val amount=UncivTextField("",draft.amount.toString()).apply {name="Catch3-Amount";maxLength=6}
    private val stat=box("Yield",EventRules.yields,draft.stat)
    private val radius=UncivTextField("",draft.radius.toString()).apply {name="Catch3-Radius";maxLength=1}
    private val tiles=box("Tiles",listOf("Land","Water","All"),draft.tiles)
    private val owners=box("Ownership",EventRules.ownership.values.toList(),EventRules.ownership[draft.ownership]!!)
    private val unitSearch=UncivTextField("Find reward Unit").apply {name="Catch3-UnitSearch"}
    private val reward=box("Unit",listOf("Choose Unit"),"Choose Unit")
    private val count=UncivTextField("",draft.unitCount.toString()).apply {name="Catch3-Count";maxLength=2}
    private val conditionForm=com.unciv.quicktweaks.conditions.ConditionsTable(base,info,width,"Catch3",draft.conditions()){if(::apply.isInitialized)refresh()}
    private lateinit var apply:TextButton
    private var updating=false
    init {
        name="Catch3-Editor";addGoodSizedLabel("Edit event rule",25).row()
        val form=Table()
        fun row(label:String,actor:Actor){
            val line=Table();line.add(label.toLabel()).width(width*0.28f).left();line.add(actor).width(width*0.7f).height(38f)
            form.add(line).pad(3f).row()
        }
        row("Name",title);row("When",event);row("Find source",sourceSearch);row("Source",source);row("Applies to",scope)
        row("Governor in event City",governor);row("Do",effect);row("Amount (fixed)",amount);row("Stored yield",stat);row("Radius (0 to 5)",radius);row("Tiles",tiles);row("Ownership",owners)
        row("Find reward Unit",unitSearch);row("Reward Unit",reward);row("Unit count (1 to 10)",count)
        form.add("Story text".toLabel()).left().padTop(8f).row()
        form.add(storyText).width(width).height(105f).pad(4f).row()
        QuickTweaksManagementUi.text(form, "Choose Story popup for text alone. Add text to a reward to show it after the reward succeeds.", width)
        form.add(conditionForm).width(width).row()
        QuickTweaksManagementUi.text(form,"Culture bomb: Improvement tile or City center (Building / founding). City centers cannot be taken. Foreign claims keep native diplomatic penalties; Features stay.",width)
        QuickTweaksManagementUi.text(form,"Real events can repeat. Matching rules each apply. Science needs selected research. Unit rewards use native civilization equivalents, caps and legal placement; placement may fail. Defeat means the winning Unit; Heal / XP apply to that Unit. Expend means an actual consumed Unit. Apply / load never give rewards.",width)
        add(AutoScrollPane(form,skin).apply {setScrollingDisabled(true,false);setFadeScrollBars(false)}).width(width+20f).height(stageToShowOn.height*0.4f).row()
        add(message).width(width).pad(5f).row();addCloseButton("Cancel")
        apply=addButton("Apply and reload"){
            if(!busy){val rule=read();val error=EventRules.problem(rule,base)
                if(error!=null){message.setText(error);pack()}else save((info.quickTweaks?.copy() ?: QuickTweaks()).also {it.eventRules[rule.id]=rule})
            }
        }.actor.apply {name="Catch3-Apply"}
        val listener=object:ChangeListener(){override fun changed(event:ChangeEvent?,actor:Actor?){
            if(updating)return
            if(actor===this@EventRuleEditorPopup.event){refreshSources("");refreshEffects()}
            else if(actor===governor)refreshEffects()
            else if(actor===sourceSearch)refreshSources(source.selected.takeUnless {source.selectedIndex==0}.orEmpty())
            else if(actor===unitSearch)refreshUnits(reward.selected.takeUnless {reward.selectedIndex==0}.orEmpty())
            refresh()
        }}
        for(actor in listOf(title,event,sourceSearch,source,scope,governor,effect,amount,stat,radius,tiles,owners,unitSearch,reward,count,storyText))actor.addListener(listener)
        refreshSources(draft.target);refreshUnits(draft.rewardUnit);refreshEffects();refresh()
    }
    private fun eventKey()=EventRules.events.keys.toList()[event.selectedIndex]
    private fun refreshSources(selected:String){
        updating=true
        val choices=EventRules.targets(eventKey(),base).filter {it.contains(sourceSearch.text.trim(),true)}
        source.items=GdxArray((listOf(if(!EventRules.needsSource(eventKey()))"No source needed" else "Choose source")+choices).toTypedArray())
        if(selected in choices)source.selected=selected
        source.isDisabled=!EventRules.needsSource(eventKey());sourceSearch.isDisabled=source.isDisabled
        updating=false
    }
    private fun refreshEffects(){
        updating=true;val before=effect.selected
        governor.isDisabled = eventKey() !in EventRules.governorEvents
        if (governor.isDisabled) governor.selectedIndex = 0
        val values=EventRules.allowedEffects(eventKey(), governor.selectedIndex > 0).values.toList()
        effect.items=GdxArray(values.toTypedArray());if(before in values)effect.selected=before
        updating=false
    }
    private fun refreshUnits(selected:String){
        updating=true
        val choices=base.units.keys.filter {it.contains(unitSearch.text.trim(),true)}.sorted()
        reward.items=GdxArray((listOf("Choose Unit")+choices).toTypedArray())
        if(selected in choices)reward.selected=selected
        updating=false
    }
    private fun read()=draft.copy().also {
        it.name=title.text.trim();it.event=eventKey();it.target=if(source.selectedIndex==0)"" else source.selected
        it.scope=EventRules.scopes.keys.toList()[scope.selectedIndex]
        it.governor = com.unciv.quicktweaks.datch5.GovernorRole.entries.getOrNull(governor.selectedIndex - 1)
        it.effect=EventRules.effects.entries.first {p->p.value==effect.selected}.key
        it.storyText = storyText.text.trim()
        if (it.effect == StoryPopups.EFFECT) it.scope = "my"
        it.amount=amount.text.toIntOrNull() ?: 0;it.stat=stat.selected;it.radius=radius.text.toIntOrNull() ?: -1
        it.tiles=tiles.selected;it.ownership=EventRules.ownership.keys.toList()[owners.selectedIndex]
        it.rewardUnit=if(reward.selectedIndex==0)"" else reward.selected;it.unitCount=count.text.toIntOrNull() ?: 0
        conditionForm.allowTile=EventRules.hasTile(it.event);it.setConditions(conditionForm.read())
    }
    private fun refresh(){
        val rule=read();val claim=rule.effect=="claim"
        scope.isDisabled = rule.effect == StoryPopups.EFFECT
        amount.isDisabled=rule.effect !in setOf("grant","heal","xp");stat.isDisabled=rule.effect!="grant"
        radius.isDisabled=!claim;tiles.isDisabled=!claim;owners.isDisabled=!claim
        reward.isDisabled=rule.effect!="unit";count.isDisabled=reward.isDisabled;unitSearch.isDisabled=reward.isDisabled
        val error=EventRules.problem(rule,base);message.setText(error ?: "Future events only. Apply saves this rule; it does not trigger it.");apply.isDisabled=error!=null;pack()
    }
}