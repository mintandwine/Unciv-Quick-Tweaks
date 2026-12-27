package com.unciv.quicktweaks.testmode

import com.unciv.models.stats.Stat
import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.civilization.AlertType
import com.unciv.logic.civilization.Civilization
import yairm210.purity.annotations.Readonly

class TestModeRule : IsPartOfGameInfoSerialization {
    var purchasedUnitsMove = true
    fun copy() = TestModeRule().also { it.purchasedUnitsMove = purchasedUnitsMove }
}

/** Saved permission only; one-off grants are explicit candidate edits, never preset side effects. */
object TestMode {
    const val KIND = "TestMode"
    const val NAME = "Testing tools"
    const val GOLD = 10000
    const val CULTURE = 10000
    @Readonly
    fun enabled(civ: Civilization) = civ.isHuman() && !civ.gameInfo.gameParameters.isOnlineMultiplayer && civ.gameInfo.quickTweaks?.testMode != null
    @Readonly
    fun purchaseMovement(civ: Civilization) = enabled(civ) && civ.gameInfo.quickTweaks!!.testMode!!.purchasedUnitsMove
    fun problem(game: GameInfo) = if (game.gameParameters.isOnlineMultiplayer || game.civilizations.count { it.isHuman() && it.civName != com.unciv.Constants.spectator } != 1)
        "Test mode requires a single-player campaign with one human nation." else null
    private fun player(game: GameInfo): Civilization {
        require(problem(game) == null) { problem(game)!! }
        val civ = game.getCurrentPlayerCivilization()
        require(enabled(civ)) { "Enable Test mode for your nation first." }
        return civ
    }
    fun grantGold(game: GameInfo) = grant(game, Stat.Gold, GOLD)
    fun grantCulture(game: GameInfo) = grant(game, Stat.Culture, CULTURE)
    private fun grant(game: GameInfo, stat: Stat, amount: Int) {
        val civ = player(game)
        require(civ.getStatReserve(stat) <= Int.MAX_VALUE - amount &&
            (stat != Stat.Culture || civ.totalCultureForContests <= Int.MAX_VALUE - amount)) {
            "$stat is already too high for this grant."
        }
        civ.addStat(stat, amount) // Native Culture progression and Policy-picker availability.
    }
    fun research(game: GameInfo, name: String) {
        val civ = player(game)
        val visiting = HashSet<String>(); val done = HashSet<String>(); val plan = ArrayList<String>()
        fun visit(technology: String) {
            val tech = game.ruleset.technologies[technology] ?: error("Technology is missing: $technology")
            require(!tech.isContinuallyResearchable()) { "Choose a non-repeating technology." }
            if (civ.tech.isResearched(technology) || technology in done) return
            require(visiting.add(technology)) { "This technology has a prerequisite cycle." }
            tech.prerequisites.sorted().forEach { visit(it) }
            visiting.remove(technology); done.add(technology); plan.add(technology)
        }
        visit(name) // Validate the entire graph before applying any grant.
        val previousAlerts = civ.popupAlerts.toSet()
        plan.forEach { civ.tech.addTechnology(it, showNotification = false) }
        // Keep existing alerts and other native rewards; avoid a stack of prerequisite research dialogs.
        civ.popupAlerts.removeAll { it.type == AlertType.TechResearched && it !in previousAlerts }
    }
    fun description(rule: TestModeRule) = "My nation | Explicit +10,000 Gold / +10,000 Culture / selected technology with prerequisites | " +
        if (rule.purchasedUnitsMove) "Newly purchased units retain movement" else "Normal purchase movement"
}