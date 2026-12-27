package com.unciv.quicktweaks.eatch1

import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.catch3.EventRule
import com.unciv.quicktweaks.datch5.GovernorRole

/** Templates are editor defaults. Only the resulting Event rule is saved in the campaign. */
enum class StoryTemplate(
    val title: String,
    val hint: String,
    private val event: String,
    private val opening: String
) {
    PublicWorks(
        "Public works opening",
        "Choose an Improvement such as a canal. Describe who uses it first and what the work changes.",
        "improvement",
        "The foreman removes the barrier. Everyone waits to see who will go through first.\n\n" +
            "A child steps forward before the officials can decide."
    ),
    GovernorReport(
        "Governor's report",
        "Choose a Building and a governor. Write what the city accomplished and what the governor asks for next.",
        "building",
        "The governor lays the city's report on your desk. The opening went as planned.\n\n" +
            "The final page has one unfinished item, underlined twice."
    ),
    ResearchDispatch(
        "Research dispatch",
        "Choose a Technology. Give the discovery a witness, a practical use and an unanswered question.",
        "research",
        "The researchers ask you to stand clear of the workbench. This time, the demonstration succeeds.\n\n" +
            "\"Now, who should we teach first?\""
    ),
    GoldenAgeAddress(
        "Golden Age address",
        "Mark a Golden Age with a short speech about who made it possible and what they expect in return.",
        "golden",
        "The speaker waits for the applause to die down.\n\n" +
            "\"We can afford to do something we've been putting off. Let's hear what that should be.\""
    );

    fun draft() = EventRule().apply {
        name = title
        this.event = this@StoryTemplate.event
        effect = StoryPopups.EFFECT
        storyText = opening
        if (this@StoryTemplate == GovernorReport) governor = GovernorRole.Scholar
    }

    companion object {
        fun publicLedger(ruleset: Ruleset) = GovernorReport.draft().apply {
            name = "The first public ledger"
            target = "Monument".takeIf { it in ruleset.buildings }.orEmpty()
            effect = "grant"
            stat = "Culture"
            amount = 25
            storyText = "At the unveiling, the Scholar sets a second stone beside the Monument. " +
                "It lists what the city owes its builders, down to the last day's wages.\n\n" +
                "\"Leave room underneath,\" she tells the mason. \"When we've paid them, we'll carve that too.\""
        }
    }
}

