package com.unciv.quicktweaks.eatch1

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.civilization.AlertType
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PopupAlert
import com.unciv.quicktweaks.catch3.EventRule

object StoryPopups {
    const val KIND = "Story popups"
    const val ENABLED_NAME = "Enable story popups"
    const val EFFECT = "story"
    const val MAX_TEXT = 1600
    private const val MAX_PENDING = 4
    private const val ALERT_PREFIX = "quicktweaks-story/"

    fun enabled(game: GameInfo) = game.quickTweaks?.storyPopups == true && !game.gameParameters.isOnlineMultiplayer
    fun hasStory(rule: EventRule) = rule.effect == EFFECT || rule.storyText.isNotEmpty()
    fun usesFormat(tweaks: QuickTweaks) = tweaks.storyPopups || tweaks.eventRules.values.any(::hasStory)

    fun foundingExample() = EventRule().apply {
        id = "eatch1-founding-example"
        name = "The first lantern"
        event = "found"
        effect = EFFECT
        storyText = "The surveyor lights a lantern where the new square will stand.\n\n\"Leave it burning,\" she says. \"Someone will be looking for us by morning.\""
    }

    fun victoryExample() = EventRule().apply {
        id = "eatch1-victory-example"
        name = "The courier's purse"
        event = "defeat"
        target = "Military"
        effect = "grant"
        stat = "Gold"
        amount = 25
        storyText = "The courier comes out from behind the broken cart and presses a purse into your hand.\n\n\"For keeping the road open. The next wagon carries letters.\""
    }

    fun problem(rule: EventRule): String? = when {
        rule.effect == EFFECT && rule.storyText.isBlank() -> "Write the text to show in the popup."
        rule.storyText.length > MAX_TEXT -> "Keep story text within 1,600 characters."
        hasStory(rule) && !rule.id.all { it.isLetterOrDigit() || it in "-_." } -> "Invalid story rule ID."
        else -> null
    }

    fun isStoryAlert(alert: PopupAlert) = alert.type == AlertType.Event && alert.value.startsWith(ALERT_PREFIX)

    fun pendingRule(civ: Civilization, alert: PopupAlert): EventRule? =
        if (enabled(civ.gameInfo) && isStoryAlert(alert))
            civ.gameInfo.quickTweaks?.eventRules?.get(alert.value.removePrefix(ALERT_PREFIX))?.takeIf { it.storyText.isNotBlank() }
        else null

    /** A bounded queue for the active human player. Keep one pending alert per rule. */
    fun enqueue(civ: Civilization, id: String): Boolean {
        if (!civ.isHuman() || !enabled(civ.gameInfo)) return false
        val alert = PopupAlert(AlertType.Event, ALERT_PREFIX + id)
        if (pendingRule(civ, alert) == null) return false
        var pending = 0
        for (queued in civ.popupAlerts) {
            if (!isStoryAlert(queued)) continue
            if (queued.value == alert.value || ++pending >= MAX_PENDING) return false
        }
        civ.popupAlerts.add(alert)
        return true
    }
}
