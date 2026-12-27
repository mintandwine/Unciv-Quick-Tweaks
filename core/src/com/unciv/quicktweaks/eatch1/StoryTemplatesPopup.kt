package com.unciv.quicktweaks.eatch1

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.GameInfo
import com.unciv.quicktweaks.catch3.EventRule
import com.unciv.quicktweaks.catch3.EventRuleEditorPopup
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi

internal class StoryTemplatesPopup(
    screen: BaseScreen,
    info: GameInfo,
    category: CivilopediaCategories,
    entryName: String
) : QuickTweaksNavigationPopup(screen) {

    init {
        name = "Eatch1-Templates"
        val width = stageToShowOn.width * 0.68f
        addGoodSizedLabel("Story templates", 25).row()
        addGoodSizedLabel("Choose a starting point, then edit its event and story text.").width(width).row()

        fun edit(rule: EventRule) {
            navigateTo(EventRuleEditorPopup(screen, info, category, entryName, rule)) { target, current ->
                StoryTemplatesPopup(target, current, category, entryName)
            }
        }

        val rows = Table()
        for (template in StoryTemplate.entries) {
            rows.add(QuickTweaksManagementUi.button(template.title, "Eatch1-Template-" + template.name) {
                edit(template.draft())
            }).width(width).padTop(8f).row()
            QuickTweaksManagementUi.text(rows, template.hint, width)
        }
        rows.add(QuickTweaksManagementUi.button("Example — The first public ledger", "Eatch1-Template-Example") {
            edit(StoryTemplate.publicLedger(info.ruleset))
        }).width(width).padTop(8f).row()
        QuickTweaksManagementUi.text(
            rows, "An active Scholar reports on a completed Monument. Earn 25 Culture.", width
        )
        add(AutoScrollPane(rows, skin).apply { setScrollingDisabled(true, false) })
            .width(width + 18f).height(stageToShowOn.height * 0.52f).row()
    }
}

