package com.unciv.quicktweaks.datch5

import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.models.stats.Stat
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.input.onChange
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class GovernorEffectsPopup(screen: BaseScreen, info: GameInfo, initialRole: GovernorRole = GovernorRole.Engineer) :
    QuickTweaksSavePopup(screen, info, CivilopediaCategories.Unit, "") {
    init {
        name = "Governor-Effects"
        val width = stageToShowOn.width * 0.62f
        addGoodSizedLabel("Governor role effects", 24).row()
        addGoodSizedLabel("These bonuses go to the appointed City. For triggered effects, choose an active Governor under Event rules.")
            .width(width).row()
        val role = FocusedSelectBox<GovernorRole>(skin).apply {
            name = "Governor-EffectRole"
            items = GdxArray(GovernorRole.entries.toTypedArray())
            selected = initialRole
        }
        val stat = FocusedSelectBox<Stat>(skin).apply {
            name = "Governor-EffectYield"
            items = GdxArray(GovernorEffectEdit.supportedStats.toTypedArray())
        }
        val amount = UncivTextField("", "0").apply { maxLength = 3; name = "Governor-EffectAmount" }
        val production = UncivTextField("", "0").apply { maxLength = 3; name = "Governor-EffectProduction" }
        val example = CheckBox("Example reward: +10 Gold on completing a Building", skin)
        fun loadRole() {
            val edit = role.selected.effects(info.quickTweaks)
            stat.selected = edit.stat
            amount.text = edit.amount.toString()
            production.text = edit.buildingProduction.toString()
            example.isChecked = edit.exampleReward
        }
        role.onChange { loadRole() }
        loadRole()
        add(role).width(210f).row()
        addGoodSizedLabel("Base yield and amount (0–100)").row()
        add(stat).width(180f).row()
        add(amount).width(100f).row()
        addGoodSizedLabel("Production bonus for regular Buildings (0–100%)").row()
        add(production).width(100f).row()
        add(example).row()
        add(message).width(width).row()
        addButton("Reset role") {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).apply { governorEffects.remove(role.selected.name) })
        }
        addButton("Apply and reload") {
            val edit = GovernorEffectEdit(stat.selected, amount.text.trim().toIntOrNull() ?: -1,
                production.text.trim().toIntOrNull() ?: -1, example.isChecked)
            if (!edit.isValid()) {
                message.setText("Enter whole numbers from 0 to 100.")
                pack()
            } else save((info.quickTweaks?.copy() ?: QuickTweaks()).apply {
                if (edit == role.selected.effects(null)) governorEffects.remove(role.selected.name)
                else governorEffects[role.selected.name] = edit
            })
        }.actor.name = "Governor-EffectApply"
    }
}

