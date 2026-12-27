package com.unciv.quicktweaks.eatch2

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class AiPreferencesPopup(screen: BaseScreen, info: GameInfo) :
    QuickTweaksSavePopup(screen, info, CivilopediaCategories.Unit, "") {
    init {
        name = "Eatch2-Preferences"
        val width = stageToShowOn.width * 0.66f
        addGoodSizedLabel(AiPreference.KIND, 24).row()
        addGoodSizedLabel("Campaign-wide for AI major civilizations. 100% uses the usual score. Higher values make that choice more appealing.")
            .width(width).row()
        val rows = Table()
        val fields = AiPreference.entries.associateWith { preference ->
            val range = if (preference == AiPreference.RequestedLuxury) " (0–5)" else " (50–200%)"
            val current = info.quickTweaks?.aiPreferences?.get(preference.name) ?: preference.default
            val field = UncivTextField("", current.toString()).apply {
                name = "Eatch2-" + preference.name
                maxLength = 3
            }
            rows.add((preference.label + range).toLabel()).left().growX().pad(5f)
            rows.add(field).width(86f).pad(5f).row()
            field
        }
        add(AutoScrollPane(rows, skin).apply { setScrollingDisabled(true, false) })
            .width(width).height(stageToShowOn.height * 0.48f).row()
        add(message).width(width).row()
        addButton("Reset AI preferences") {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).apply { aiPreferences.clear() })
        }
        addButton("Apply and reload") {
            val overrides = LinkedHashMap<String, Int>()
            for ((preference, field) in fields) {
                val value = field.text.trim().toIntOrNull()
                if (value == null || value !in preference.range) {
                    message.setText(preference.label + " needs a whole number from " + preference.range.first + " to " + preference.range.last + ".")
                    pack()
                    return@addButton
                }
                if (value != preference.default) overrides[preference.name] = value
            }
            save((info.quickTweaks?.copy() ?: QuickTweaks()).apply { aiPreferences = overrides })
        }.actor.name = "Eatch2-ApplyPreferences"
    }
}

