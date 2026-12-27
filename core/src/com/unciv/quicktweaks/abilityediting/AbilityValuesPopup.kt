package com.unciv.quicktweaks.abilityediting

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.models.ruleset.unique.Unique
import com.unciv.models.translations.getPlaceholderParameters
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen

/** Shared main-parameter editor; native conditions are preserved exactly. */
class AbilityValuesPopup(screen: BaseScreen, effect: String, private val problem: (String)->String?,
                         private val changed: (String)->Unit, prefix: String = "Batch2") : QuickTweaksNavigationPopup(screen, showBack = false) {
    private val inputs=ArrayList<UncivTextField>()
    init {
        name=prefix+"-Values";addGoodSizedLabel("Change ability values",24).row()
        val unique=Unique(effect);val labels=unique.type!!.text.getPlaceholderParameters();val fields=Table()
        for((index,value) in unique.params.withIndex()) {
            val friendly=when(labels[index]) { "relativeAmount"->"Percentage";"amount","positiveAmount","nonNegativeAmount"->"Amount";"stats"->"Yields (example: +2 Science)";"cityFilter"->"Cities";else->labels[index] }
            fields.add(friendly.toLabel()).left().pad(5f)
            val input=UncivTextField("",value).apply { name=prefix+"-Parameter-"+index;maxLength=100 }
            inputs.add(input);fields.add(input).width(stageToShowOn.width*0.35f).height(38f).row()
        }
        add(AutoScrollPane(fields,skin).apply { setScrollingDisabled(true,false) }).height(stageToShowOn.height*0.3f).row()
        val error="".toLabel(Color.ORANGE).apply { wrap=true };add(error).width(stageToShowOn.width*0.65f).pad(5f).row()
        addCloseButton("Cancel")
        addButton("Use these values") {
            try {
                val replacement=AbilityRules.editValues(effect,inputs.map { it.text.trim() });val reason=problem(replacement)
                if(reason!=null) error.setText(reason) else {changed(replacement);close()}
            } catch(ex:Exception) { error.setText(ex.message ?: "Enter valid ability values.") }
            pack()
        }.actor.name=prefix+"-UseValues"
    }
}