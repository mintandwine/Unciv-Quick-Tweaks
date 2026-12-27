package com.unciv.quicktweaks.eatch1

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.quicktweaks.catch3.EventRule
import com.unciv.quicktweaks.catch3.EventRuleEditorPopup
import com.unciv.quicktweaks.catch3.EventRulesPopup
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi
import com.unciv.ui.screens.civilopediascreen.QuickTweaksSavePopup

internal class StoryPopupsMenu(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String) :
    QuickTweaksSavePopup(screen, info, category, entryName) {

    private fun edit(rule: EventRule) {
        if (!busy) navigateTo(EventRuleEditorPopup(pedia, info, category, entryName, rule.copy())) { target, current ->
            StoryPopupsMenu(target, current, category, entryName)
        }
    }

    init {
        name = "Eatch1-Menu"
        addGoodSizedLabel(StoryPopups.KIND, 25).row()
        val enabled = StoryPopups.enabled(info)
        addGoodSizedLabel(if (enabled) "Story popups are on" else "Story popups are off").row()
        val width = stageToShowOn.width * 0.68f
        val menu = Table()
        val stories = info.quickTweaks?.eventRules?.values.orEmpty().filter(StoryPopups::hasStory)
        for (rule in stories) {
            menu.add(QuickTweaksManagementUi.button(rule.name, "Eatch1-Edit-" + rule.id) { edit(rule) })
                .width(width).pad(4f).row()
        }
        if (stories.isEmpty()) QuickTweaksManagementUi.text(menu, "No stories in this campaign.", width)
        add(AutoScrollPane(menu, skin).apply { setScrollingDisabled(true, false) })
            .width(width + 18f).height(stageToShowOn.height * 0.23f).row()
        addButton("Story templates") {
            if (!busy) navigateTo(StoryTemplatesPopup(pedia, info, category, entryName)) { target, current ->
                StoryPopupsMenu(target, current, category, entryName)
            }
        }.apply {
            actor.name = "Eatch1-OpenTemplates"
            row()
        }
        addButton("New story popup") {
            edit(EventRule().apply { name = "New story"; event = "found"; effect = StoryPopups.EFFECT })
        }.actor.name = "Eatch1-New"
        addButton("Founding example") { edit(StoryPopups.foundingExample()) }.actor.name = "Eatch1-Founding"
        addButton("Victory example") { edit(StoryPopups.victoryExample()) }.actor.name = "Eatch1-Victory"
        addButton("Event rules") {
            if (!busy) navigateTo(EventRulesPopup(pedia, info, category, entryName)) { target, current ->
                StoryPopupsMenu(target, current, category, entryName)
            }
        }
        add(message).width(width).pad(5f).row()
        addCloseButton("Close")
        addButton(if (enabled) "Disable story popups" else StoryPopups.ENABLED_NAME) {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.storyPopups = !enabled })
        }.actor.name = "Eatch1-Toggle"
    }
}
