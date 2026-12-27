package com.unciv.quicktweaks.navigation

import com.unciv.logic.QuickTweaksCatalog
import com.unciv.quicktweaks.batch1.TileRulesPopup
import com.unciv.quicktweaks.datch4.Redeployment
import com.unciv.quicktweaks.catch2.PolicyAbilitiesPopup
import com.unciv.quicktweaks.catch2.extensions.OriginalDefinitions
import com.unciv.quicktweaks.catch5.AdjacencyPopup
import com.unciv.quicktweaks.zatch2.QuickTweaksMenuSearch
import com.unciv.quicktweaks.zatch2.QuickTweaksShortcut
import com.unciv.ui.screens.civilopediascreen.*
import com.unciv.ui.screens.worldscreen.WorldScreen

/** One campaign entry point; editors share the same save transaction from either screen. */
class QuickTweaksHomePopup(private val world: WorldScreen, initialQuery: String = "") :
    QuickTweaksNavigationPopup(world, showBack = false) {
    init {
        name = "QuickTweaks-Home"
        val info = world.gameInfo
        val category = CivilopediaCategories.Unit
        addGoodSizedLabel("Quick Tweaks", 26).row()
        addGoodSizedLabel("Changes for this campaign. Choose what you want to edit.").row()
        addGoodSizedLabel("Active edits: " + QuickTweaksCatalog.entries(info).size +
            " | Tile rules: " + (info.quickTweaks?.tileRules?.size ?: 0)).row()
        val reason = QuickTweaksController.unavailableReason(world.game, info.ruleset)
        if (reason != null) addGoodSizedLabel(reason).row()
        val menu = QuickTweaksMenuSearch(skin, stageToShowOn.width * 0.68f, stageToShowOn.height * 0.58f, initialQuery)
        fun section(label: String, id: String, keywords: String = "", keepHome: Boolean = false, action: () -> Unit) {
            menu.addHeading(label, id, keywords = keywords, enabled = reason == null) {
                if (!keepHome) close()
                action()
            }
        }
        fun fromHome(next: QuickTweaksNavigationPopup) {
            val query = menu.query
            next.previous = { target, _ -> showHome(target, query) }
            next.open()
        }
        fun shortcuts(parent: String, links: List<QuickTweaksShortcut>) {
            for (link in links) {
                menu.addHeading(link.title, "Zatch2-" + link.actorName, parent, link.keywords, reason == null && link.enabled) {
                    close()
                    fromHome(link.editor())
                }
            }
        }
        val adjacency = "Adjacency effects"
        section(adjacency, "QuickTweaks-Home-Adjacency") { fromHome(AdjacencyPopup(world, info)) }
        shortcuts(adjacency, AdjacencyPopup.shortcuts(world, info))
        section("Story popups", "QuickTweaks-Home-Stories", "eatch quest plot dialogue text") {
            fromHome(com.unciv.quicktweaks.eatch1.StoryPopupsMenu(world, info, category, ""))
        }
        section("Event rules", "QuickTweaks-Home-Events") {
            fromHome(com.unciv.quicktweaks.catch3.EventRulesPopup(world,info,category,""))
        }
        section("Religious Victory", "QuickTweaks-Home-ReligiousVictory", "religion faith win condition") {
            fromHome(com.unciv.quicktweaks.datch6.ReligiousVictoryPopup(world, info))
        }
        section("AI preferences", "QuickTweaks-Home-AiPreferences", "automation strategy workers military yields") {
            fromHome(com.unciv.quicktweaks.eatch2.AiPreferencesPopup(world, info))
        }
        section("Happiness Victory", "QuickTweaks-Home-HappinessVictory", "golden age celebration win condition") {
            fromHome(com.unciv.quicktweaks.datch6.HappinessVictoryPopup(world, info))
        }
        section("Governors", "QuickTweaks-Home-Governors", "city appointment yield bonus") {
            fromHome(com.unciv.quicktweaks.datch5.GovernorsSettingsPopup(world, info))
        }
        section("Deployment locations", "QuickTweaks-Home-Deployment") {
            fromHome(com.unciv.quicktweaks.datch2.DeploymentPopup(world,info,category,""))
        }
        section(Redeployment.TITLE, "QuickTweaks-Home-Redeployment", "airlift airport transfer road outposts") {
            fromHome(TileRulesPopup.editor(world, info, category, "", Redeployment.template(info.ruleset)))
        }
        section("Naval slot (experimental)", "QuickTweaks-Home-NavalSlot") {
            fromHome(com.unciv.quicktweaks.datch1.navalslot.NavalSlotPopup(world,info,category,""))
        }
        section("Garrison eligibility", "QuickTweaks-Home-Garrison") {
            fromHome(com.unciv.quicktweaks.datch1.GarrisonPopup(world,info,category,""))
        }
        section("Owned-water access", "QuickTweaks-Home-Water") {
            fromHome(com.unciv.quicktweaks.batch4.WaterAccessPopup(world, info, category, ""))
        }
        section("Unit access / upgrades / promotions", "QuickTweaks-Home-Access", "borrow unit special unit promotion tree") {
            fromHome(com.unciv.quicktweaks.batch3.AccessRulesPopup(world, info, category, ""))
        }
        section("Ability bundles", "QuickTweaks-Home-Abilities", "borrow abilities") {
            fromHome(com.unciv.quicktweaks.batch2.AbilityBundlesPopup(world, info, category, ""))
        }
        val originalAbilities = "Original abilities"
        section(originalAbilities, "QuickTweaks-Home-Policies") {
            fromHome(PolicyAbilitiesPopup(world, info, category, ""))
        }
        for ((index, entry) in OriginalDefinitions.labels.entries.withIndex()) {
            menu.addHeading(entry.value, "Zatch2-Original-" + entry.key, originalAbilities, entry.key, reason == null) {
                close()
                fromHome(PolicyAbilitiesPopup(world, info, category, "", initialKind = index))
            }
        }
        val tileRules = "Tile rules"
        section(tileRules, "QuickTweaks-Home-Rules") {
            fromHome(TileRulesPopup(world, info, category, ""))
        }
        shortcuts(tileRules, TileRulesPopup.shortcuts(world, info, category, "").flatten().filter { it.title != Redeployment.TITLE })
        section("Edit unit / building / nation stats", "QuickTweaks-Home-Stats", keepHome = true) {
            world.game.pushScreen { CivilopediaScreen(info.ruleset, category) }
        }
        section("All edits", "QuickTweaks-Home-Edits") {
            fromHome(QuickTweaksOverviewPopup(world, info, category, ""))
        }
        section("Presets", "QuickTweaks-Home-Presets") {
            fromHome(QuickTweaksPresetManagerPopup(world, info, category, ""))
        }
        section("Rules check / explain", "QuickTweaks-Home-Check") {
            fromHome(com.unciv.quicktweaks.zatch1.RuleDiagnosticsPopup(world,info))
        }
        val settings = "Settings"
        section(settings, "QuickTweaks-Home-Settings") {
            fromHome(QuickTweaksSettingsPopup(world, info, category, ""))
        }
        shortcuts(settings, QuickTweaksSettingsPopup.shortcuts(world, info, category, ""))
        menu.refresh()
        add(menu).row()
        addCloseButton("Back to game")
    }
}
