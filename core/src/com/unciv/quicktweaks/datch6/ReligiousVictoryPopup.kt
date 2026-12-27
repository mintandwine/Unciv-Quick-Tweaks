package com.unciv.quicktweaks.datch6

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class ReligiousVictoryPopup(screen: BaseScreen, info: GameInfo) :
    QuickTweaksSavePopup(screen, info, CivilopediaCategories.Unit, "") {
    init {
        name = "Datch6-Settings"
        val enabled = info.quickTweaks?.religiousVictory == true
        addGoodSizedLabel("Religious Victory", 24).row()
        addGoodSizedLabel("Found a religion and make it the majority in more than half the cities of every living major civilization, including yours.")
            .width(stageToShowOn.width * 0.65f).row()
        addGoodSizedLabel("Track progress under Victory status → Religious.").row()
        if (!info.isReligionEnabled()) addGoodSizedLabel("Religion is disabled in this campaign.").row()
        add(message).row()
        addButton(if (enabled) "Disable Religious Victory" else "Enable Religious Victory") {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).apply { religiousVictory = !enabled })
        }.actor.apply { name = "Datch6-Toggle"; isDisabled = !info.isReligionEnabled() }
    }
}

