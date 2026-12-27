package com.unciv.quicktweaks.datch5

import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class GovernorsSettingsPopup(screen: BaseScreen, info: GameInfo) :
    QuickTweaksSavePopup(screen, info, CivilopediaCategories.Unit, "") {
    init {
        name = "Datch5-Settings"
        val disabled = info.quickTweaks?.governorsDisabled == true
        addGoodSizedLabel(if (disabled) "Governors are disabled" else "Governors are enabled", 24).row()
        addGoodSizedLabel("Assign governors in City Quick Tweaks. Disabling pauses bonuses and keeps appointments.")
            .width(stageToShowOn.width * 0.62f).row()
        val slots = UncivTextField("Base governor slots", (info.quickTweaks?.governorSlots ?: 1).toString())
            .apply { name = "Datch5-Slots"; maxLength = 2 }
        val policies = CheckBox("+1 slot per completed Policy branch", skin).apply {
            name = "Datch5-PolicySlots"
            isChecked = info.quickTweaks?.slotsFromPolicies == true
        }
        addGoodSizedLabel("Base governor slots (0–20)").row()
        add(slots).width(120f).row()
        add(policies).pad(5f).row()
        addGoodSizedLabel("Active slots for your nation: " +
            GovernorRole.capacity(info.getCurrentPlayerCivilization())).row()
        addButton("Governor role effects") {
            navigateTo(GovernorEffectsPopup(screen, info)) { target, current -> GovernorsSettingsPopup(target, current) }
        }.row()
        addButton("Governor event rules") {
            navigateTo(com.unciv.quicktweaks.catch3.EventRulesPopup(screen, info, CivilopediaCategories.Unit, "")) { target, current ->
                GovernorsSettingsPopup(target, current)
            }
        }.row()
        add(message).row()
        addButton("Apply and reload") {
            val count = slots.text.trim().toIntOrNull()
            if (count == null || count !in 0..GovernorRole.MAX_BASE_SLOTS) {
                message.setText("Enter a whole number from 0 to " + GovernorRole.MAX_BASE_SLOTS + ".")
                pack()
            } else save((info.quickTweaks?.copy() ?: QuickTweaks()).apply {
                governorSlots = count
                slotsFromPolicies = policies.isChecked
            })
        }.actor.name = "Datch5-ApplyCapacity"
        addButton(if (disabled) "Enable Governors" else "Disable Governors") {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).apply { governorsDisabled = !disabled })
        }.actor.name = "Datch5-Toggle"
    }
}
