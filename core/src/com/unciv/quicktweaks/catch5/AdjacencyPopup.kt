package com.unciv.quicktweaks.catch5

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.quicktweaks.batch2.AbilityEditorPopup
import com.unciv.quicktweaks.catch3.EventRuleEditorPopup
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.quicktweaks.zatch2.QuickTweaksShortcut
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories

/** Friendly shortcuts; all editing, saving, presets and reset stay in existing modules. */
class AdjacencyPopup(screen:BaseScreen,info:GameInfo):QuickTweaksNavigationPopup(screen) {
    init {
        name="Catch5-Home";addGoodSizedLabel("Adjacency effects",25).row()
        addGoodSizedLabel("Improvement + nearby tile condition + effect.").row()
        addGoodSizedLabel("Continuous yields update with nearby tiles. Completion rewards happen only when built.").row()
        for (shortcut in shortcuts(screen, info)) {
            addButton(shortcut.title) {
                navigateTo(shortcut.editor()) { target, current -> AdjacencyPopup(target, current) }
            }.actor.name = shortcut.actorName
        }
        addGoodSizedLabel("Saved rules remain in Ability bundles / Event rules and All edits.").row()
        addCloseButton("Close")
    }

    companion object {
        internal fun shortcuts(screen: BaseScreen, info: GameInfo) = listOf(
            QuickTweaksShortcut("Continuous tile yields", "Catch5-Continuous", "nearby yield") {
                AbilityEditorPopup(screen, info, CivilopediaCategories.Unit, "", Adjacency.continuous(QuickTweaksCatalog.baseline(info)))
            },
            QuickTweaksShortcut("On completion reward", "Catch5-Completion", "improvement reward") {
                EventRuleEditorPopup(screen, info, CivilopediaCategories.Unit, "", Adjacency.completion())
            },
        )
    }
}
