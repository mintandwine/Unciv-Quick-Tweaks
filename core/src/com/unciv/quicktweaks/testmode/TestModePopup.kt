package com.unciv.quicktweaks.testmode

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.*

class TestModePopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val enable = "Enable Test mode (My nation)".toCheckBox(info.quickTweaks?.testMode != null).apply { name = "TestMode-Enabled" }
    private val move = "Newly purchased units can move immediately".toCheckBox(info.quickTweaks?.testMode?.purchasedUnitsMove ?: true).apply { name = "TestMode-Move" }
    private val search = UncivTextField("Find a Technology").apply { name = "TestMode-Search" }
    private val technology = FocusedSelectBox<String>(skin).apply { name = "TestMode-Technology" }
    private val options = info.ruleset.technologies.values.filterNot { it.isContinuallyResearchable() || info.getCurrentPlayerCivilization().tech.isResearched(it.name) }.map { it.name }.sorted()
    init {
        name = "TestMode-Editor"
        addGoodSizedLabel("Test mode", 24).row()
        add(enable).left().pad(5f).row(); add(move).left().pad(5f).row()
        add(search).width(stageToShowOn.width * 0.65f).height(35f).pad(4f).row()
        add(technology).width(stageToShowOn.width * 0.65f).height(35f).pad(4f).row()
        val gold = QuickTweaksManagementUi.button("+10,000 Gold", "TestMode-Gold") {
            save(draft()) { TestMode.grantGold(it) }
        }
        // Already formatted amount: do not let translation localize its digit groups separately.
        gold.setText("+10,000 Gold")
        val culture = QuickTweaksManagementUi.button("Add Culture", "TestMode-Culture") {
            save(draft()) { TestMode.grantCulture(it) }
        }.apply { setText("+10,000 Culture") }
        val research = QuickTweaksManagementUi.button("Research selected + prerequisites", "TestMode-Research") {
            val selected = technology.selected ?: return@button
            save(draft()) { TestMode.research(it, selected) }
        }
        add(Table().apply { add(gold).pad(4f).growX(); add(culture).pad(4f).growX() }).fillX().row()
        add(research).pad(5f).row()
        add("Tick Enable, then Apply or use a grant button. Each action saves/reloads.\nGold, Culture and researched technologies stay after disabling/reset; presets never repeat grants.\nOnly your nation is affected. Purchase costs and other requirements remain.".toLabel().apply { wrap = true })
            .width(stageToShowOn.width * 0.7f).pad(6f).row()
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Cancel")
        addButton("Apply and reload") { if (!busy) save(draft()) }.actor.name = "TestMode-Apply"
        fun refresh() {
            gold.isDisabled = !enable.isChecked; culture.isDisabled = !enable.isChecked; research.isDisabled = !enable.isChecked || technology.items.size == 0
            move.isDisabled = !enable.isChecked
        }
        val listener = object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refresh() } }
        enable.addListener(listener)
        search.addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) {
                technology.items = GdxArray(options.filter { it.contains(search.text.trim(), true) }.toTypedArray()); refresh()
            }
        })
        technology.items = GdxArray(options.toTypedArray()); refresh()
    }
    private fun draft() = (info.quickTweaks?.copy() ?: QuickTweaks()).also {
        it.testMode = if (enable.isChecked) TestModeRule().also { rule -> rule.purchasedUnitsMove = move.isChecked } else null
    }
}