package com.unciv.quicktweaks.zatch2

import com.badlogic.gdx.scenes.scene2d.ui.Skin
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.models.translations.tr
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.input.onChange
import com.unciv.ui.components.widgets.AutoScrollPane
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.civilopediascreen.QuickTweaksManagementUi

/** A fixed menu action that can also be reached from the home search. */
internal class QuickTweaksShortcut(
    val title: String,
    val actorName: String,
    val keywords: String = "",
    val enabled: Boolean = true,
    val editor: () -> QuickTweaksNavigationPopup,
)

/** Searches menu headings and a few common terms for them. */
internal class QuickTweaksMenuSearch(skin: Skin, width: Float, height: Float, initialQuery: String) : Table(skin) {
    private class Heading(
        val title: String,
        val actorName: String,
        val parent: String?,
        keywords: String,
        val enabled: Boolean,
        val open: () -> Unit,
    ) {
        val searchText = listOfNotNull(title, title.tr(), parent, parent?.tr(), keywords).joinToString(" ")
    }

    private val headings = mutableListOf<Heading>()
    private val search = UncivTextField("Search Quick Tweaks", initialQuery).apply { name = "Zatch2-Search" }
    val query: String get() = search.text
    private val rows = Table()
    private val scroll = AutoScrollPane(rows, skin).apply {
        setScrollingDisabled(true, false)
        setFadeScrollBars(false)
    }

    init {
        add(search).width(width).fillX().pad(4f).row()
        add(scroll).width(width).height(height).row()
        search.onChange { refresh() }
    }

    fun addHeading(
        title: String,
        actorName: String,
        parent: String? = null,
        keywords: String = "",
        enabled: Boolean = true,
        open: () -> Unit,
    ) {
        headings.add(Heading(title, actorName, parent, keywords, enabled, open))
    }

    fun refresh() {
        val words = query.split(Regex("\\s+")).filter { it.isNotBlank() }
        val matches = if (words.isEmpty()) headings.filter { it.parent == null } else headings.filter { heading ->
            words.all { heading.searchText.contains(it, ignoreCase = true) }
        }
        rows.clear()
        for (heading in matches) {
            val label = heading.parent?.let { it.tr() + " / " + heading.title.tr() } ?: heading.title
            val button = QuickTweaksManagementUi.button(label, heading.actorName, heading.open)
            button.isDisabled = !heading.enabled
            button.label.setWrap(true)
            rows.add(button).growX().minHeight(38f).pad(2f).row()
        }
        if (matches.isEmpty()) {
            rows.add("No matching menu headings".toLabel().apply { name = "Zatch2-NoMatches" }).pad(10f).row()
        }
        rows.top()
        scroll.layout()
        scroll.scrollY = 0f
        scroll.updateVisualScroll()
    }
}
