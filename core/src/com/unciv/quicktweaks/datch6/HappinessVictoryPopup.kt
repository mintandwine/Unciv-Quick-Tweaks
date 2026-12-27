package com.unciv.quicktweaks.datch6

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class HappinessVictoryPopup(screen: BaseScreen, info: GameInfo) :
    QuickTweaksSavePopup(screen, info, CivilopediaCategories.Unit, "") {
    init {
        name = "Datch6-Happiness"
        val current = info.quickTweaks?.happinessVictory
        val rule = current ?: HappinessVictoryRule()
        val width = stageToShowOn.width * 0.62f
        addGoodSizedLabel("Happiness Victory", 24).row()
        addGoodSizedLabel("Start Golden Ages and satisfy City luxury demands to start We Love the King Day celebrations. Each City celebration counts once when it starts.")
            .width(width).row()
        val ages = UncivTextField("", rule.goldenAges.toString()).apply { maxLength = 3; name = "Happiness-GoldenAges" }
        val celebrations = UncivTextField("", rule.celebrations.toString()).apply { maxLength = 3; name = "Happiness-Celebrations" }
        addGoodSizedLabel("Golden Ages started (1–100)").row()
        add(ages).width(100f).row()
        addGoodSizedLabel("We Love the King Day celebrations (1–100)").row()
        add(celebrations).width(100f).row()
        addGoodSizedLabel("Progress counts while enabled and is saved. See Victory status → Happiness.").width(width).row()
        add(message).width(width).row()
        addButton(if (current == null) "Enable Happiness Victory" else "Apply and reload") {
            val candidate = HappinessVictoryRule().apply {
                goldenAges = ages.text.trim().toIntOrNull() ?: 0
                this.celebrations = celebrations.text.trim().toIntOrNull() ?: 0
            }
            if (candidate.isValid()) save((info.quickTweaks?.copy() ?: QuickTweaks()).apply {
                happinessVictory = candidate
            }) else {
                message.setText("Enter a whole number from 1 to 100 for each target.")
                pack()
            }
        }.actor.name = "Happiness-Apply"
        if (current != null) addButton("Disable Happiness Victory") {
            save(info.quickTweaks!!.copy().apply { happinessVictory = null })
        }.actor.name = "Happiness-Disable"
    }
}

