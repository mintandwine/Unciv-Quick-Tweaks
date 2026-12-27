package com.unciv.quicktweaks.datch5

import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.city.CityQuickTweaks
import com.unciv.quicktweaks.city.CitySettings
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class GovernorPopup(screen: BaseScreen, info: GameInfo, private val cityId: String) :
    QuickTweaksSavePopup(screen, info, CivilopediaCategories.Unit, "") {
    init {
        name = "Datch5-Governor"
        previous = { target, current -> CityQuickTweaks.open(target, current, cityId) }
        val city = CitySettings.find(info, cityId)!!
        val width = stageToShowOn.width * 0.62f
        val current = CitySettings.record(city)?.governor
        val capacity = GovernorRole.capacity(city.civ)
        val appointments = GovernorRole.appointments(city.civ)
        val otherCity = appointments.singleOrNull()?.takeUnless { it === city }
        val move = capacity == 1 && otherCity != null
        val full = current == null && appointments.size >= capacity && !move
        addGoodSizedLabel("Governor - " + city.name, 24).row()
        addGoodSizedLabel("Appointments: " + appointments.size + " / " + capacity + " slots").width(width).row()
        addGoodSizedLabel(
            when {
                current != null -> "Appointed here: " + current.label(info.quickTweaks)
                full -> "No free slot. Unassign a governor or increase capacity in Quick Tweaks."
                move && otherCity != null -> "Assigning here moves the governor from " + otherCity.name + "."
                else -> "This City has no governor."
            }
        ).width(width).pad(5f).row()
        if (info.quickTweaks?.governorsDisabled == true)
            addGoodSizedLabel("Bonuses are paused. Enable Governors in Quick Tweaks.").width(width).row()
        for (role in GovernorRole.entries) {
            val effects = role.extraEffects(info.quickTweaks)
            if (effects.isNotEmpty()) addGoodSizedLabel(role.name + " also grants " + effects).width(width).row()
        }
        val options = listOf(null) + GovernorRole.entries
        val role = FocusedSelectBox<String>(skin).apply {
            name = "Datch5-Role"
            items = GdxArray(options.map { it?.label(info.quickTweaks) ?: "Unassigned" }.toTypedArray())
            selectedIndex = options.indexOf(current)
        }
        add("Role".toLabel()).left().row()
        add(role).width(width).height(40f).pad(5f).row()
        add(message).width(width).row()
        addCloseButton("Cancel")
        val apply = addButton("Apply and reload") {
            if (!busy) {
                val problem = CityQuickTweaks.reason(screen, city)
                if (problem != null) {
                    message.setText(problem)
                    pack()
                } else save((info.quickTweaks?.copy() ?: QuickTweaks()).also { tweaks ->
                    CitySettings.editRecord(tweaks, city, moveGovernor = move) { it.governor = options[role.selectedIndex] }
                })
            }
        }.actor.apply { name = "Datch5-Apply"; isDisabled = true }
        role.addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) {
                apply.isDisabled = full || options[role.selectedIndex] == current
            }
        })
    }
}
