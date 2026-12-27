package com.unciv.quicktweaks.batch3

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.*
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.*
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.comfort.FocusedSelectBox as SelectBox
import com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.components.widgets.AutoScrollPane as ScrollPane
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.*

class AccessRulesPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    init {
        name = "Batch3-Rules"
        addGoodSizedLabel("Unit access, upgrades and promotions", 24).row()
        addGoodSizedLabel("Add choices with shared conditions. Original choices remain.").row()
        val rows = Table()
        val rules = info.quickTweaks?.accessRules?.values.orEmpty()
        if (rules.isEmpty()) QuickTweaksManagementUi.text(rows, "No access rules yet. New rule offers three kinds of changes.", stageToShowOn.width * 0.7f)
        for (rule in rules) {
            val card = Table()
            QuickTweaksManagementUi.text(card, rule.name, stageToShowOn.width * 0.7f)
            QuickTweaksManagementUi.text(card, AccessRules.description(rule, info.ruleset), stageToShowOn.width * 0.7f)
            val actions = Table()
            actions.add(QuickTweaksManagementUi.button("Edit", "Batch3-Edit-" + rule.id) {
                if (!busy) { navigateTo(AccessEditorPopup(pedia, info, category, entryName, rule.copy())) { target,current -> AccessRulesPopup(target,current,category,entryName) } }
            }).pad(4f)
            actions.add(QuickTweaksManagementUi.button("Remove", "Batch3-Remove-" + rule.id) {
                if (!busy) QuickTweaksManagementUi.confirm(pedia, "Remove this access rule? Acquired units and promotions stay.", "Remove rule") {
                    save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.accessRules.remove(rule.id) })
                }
            }).pad(4f)
            card.add(actions).left().row(); rows.add(card).left().padBottom(10f).row()
        }
        add(ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(stageToShowOn.width * 0.78f).height(stageToShowOn.height * 0.34f).row()
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Close")
        addButton("New rule") {
            if (!busy) { navigateTo(AccessEditorPopup(pedia, info, category, entryName, AccessRule())) { target,current -> AccessRulesPopup(target,current,category,entryName) } }
        }.actor.name = "Batch3-New"
    }
}

class AccessEditorPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String,
                        private val draft: AccessRule) : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val base = QuickTweaksCatalog.baseline(info)
    private val formWidth = stageToShowOn.width * 0.73f
    private val title = UncivTextField("Rule name", draft.name).apply { name = "Batch3-Name"; maxLength = 80 }
    private val type = SelectBox<String>(skin).apply {
        name = "Batch3-Type"; items = GdxArray(AccessRules.types.values.toTypedArray())
        selected = AccessRules.types[draft.type]
    }
    private val scope = SelectBox<String>(skin).apply {
        name = "Batch3-Scope"; setItems("My nation", "All nations"); selectedIndex = if (draft.scope == "my") 0 else 1
    }
    private val search = UncivTextField("Find receiving unit / group").apply { name = "Batch3-SourceSearch" }
    private val source = SelectBox<String>(skin).apply { name = "Batch3-Source" }
    private val conditionForm = com.unciv.quicktweaks.conditions.ConditionsTable(base,info,formWidth,"Batch3",draft.conditions.selection()) { refresh() }.apply {allowTile=false}
    private val equivalent = "Also offer these beside existing equivalent upgrades".toCheckBox(draft.alsoUpgrade)
    private val include = "Include prerequisite perks (still costs XP)".toCheckBox(draft.includePrerequisites)
    private val roots = "Make selected perks entry points (skip their prerequisites)".toCheckBox(draft.asRoots)
    private val selected = "".toLabel().apply { wrap = true }
    private lateinit var apply: TextButton
    private var sourceKeys = emptyList<String>()
    private var updating = false
    init {
        name = "Batch3-Editor"
        addGoodSizedLabel("Edit access rule", 24).row()
        val form = Table()
        fun row(label: String, actor: Actor) {
            val line = Table(); line.add(label.toLabel()).width(formWidth * 0.28f).left()
            line.add(actor).width(formWidth * 0.72f).height(35f)
            form.add(line).pad(4f).row()
        }
        form.add(title).width(formWidth).height(37f).pad(4f).row()
        row("Rule kind", type); row("Who receives it", scope)
        form.add(search).width(formWidth).height(35f).pad(4f).row()
        row("Receiving unit", source)
        form.add(QuickTweaksManagementUi.button("Choose units / perks", "Batch3-Choose") {
            if (!busy) AccessTargetsPopup(pedia, draft, base) { targets ->
                draft.targets = ArrayList(targets); refresh()
            }.open(force = true)
        }).pad(5f).height(40f).row()
        form.add(selected).width(formWidth).pad(4f).row()
        equivalent.name = "Batch3-Equivalent"; include.name = "Batch3-Include"; roots.name = "Batch3-Roots"
        for (box in listOf(equivalent, include, roots)) form.add(box).left().pad(4f).row()
        form.add(conditionForm).width(formWidth).row()
        form.add("Conditions combine with AND. Capital means currently owning the original capital, not a past conquest. Scroll for all fields.".toLabel().apply { wrap = true })
            .width(formWidth).pad(5f).row()
        add(ScrollPane(form, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(formWidth + 20f).height(stageToShowOn.height * 0.42f).row()
        add(message).width(formWidth).pad(5f).row()
        addCloseButton("Cancel")
        apply = addButton("Apply and reload") {
            refresh()
            if (!busy && !apply.isDisabled) save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.accessRules[draft.id] = draft.copy() })
        }.actor.apply { name = "Batch3-Apply" }
        val changed = object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refresh() } }
        for (actor in listOf(title, scope, source, equivalent, include, roots)) actor.addListener(changed)
        type.addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) {
                draft.type = AccessRules.types.keys.elementAt(type.selectedIndex); draft.targets.clear()
                draft.source = if (draft.type == "promotion") "@landMilitary" else ""
                search.text = ""; updateSources(); refresh()
            }
        })
        search.addListener(object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { updateSources(); refresh() } })
        updateSources(); refresh()
    }
    private fun updateSources() {
        updating = true
        val items = AccessRules.sources(draft, base).filterValues { it.contains(search.text.trim(), true) }
        sourceKeys = items.keys.toList(); source.items = GdxArray(items.values.toTypedArray())
        if (sourceKeys.isNotEmpty()) source.selectedIndex = sourceKeys.indexOf(draft.source).coerceAtLeast(0)
        updating = false
    }
    private fun refresh() {
        if (updating || !::apply.isInitialized || busy) return
        draft.name = title.text.trim(); draft.scope = if (scope.selectedIndex == 0) "my" else "all"
        draft.source = sourceKeys.getOrNull(source.selectedIndex) ?: ""
        source.isDisabled = draft.type == "unit"; search.isDisabled = draft.type == "unit"
        equivalent.isDisabled = draft.type != "unit"; include.isDisabled = draft.type != "promotion" || roots.isChecked
        roots.isDisabled = draft.type != "promotion"
        draft.alsoUpgrade = equivalent.isChecked; draft.includePrerequisites = include.isChecked; draft.asRoots = roots.isChecked
        draft.conditions.set(conditionForm.read())
        selected.setText("Selected (" + draft.targets.size + "): " + draft.targets.take(6).joinToString(", ") + if (draft.targets.size > 6) " …" else "")
        val error = AccessRules.problem(draft, base)
        message.setText(error ?: "Adds choices; native costs, XP and other requirements remain.")
        apply.isDisabled = error != null; pack()
    }
}

private class AccessTargetsPopup(screen: BaseScreen, private val draft: AccessRule, private val base: Ruleset,
                                 private val chosen: (List<String>) -> Unit) : QuickTweaksNavigationPopup(screen, showBack = false) {
    private val search = UncivTextField("Search names or descriptions").apply { name = "Batch3-TargetSearch" }
    private val rows = Table()
    private val selected = draft.targets.toMutableSet()
    init {
        name = "Batch3-Targets"
        addGoodSizedLabel(if (draft.type == "promotion") "Choose promotion perks" else "Choose target units", 24).row()
        addGoodSizedLabel("Use your current ruleset's content. Tick several choices if wanted.").row()
        add(search).width(stageToShowOn.width * 0.7f).height(38f).pad(5f).row()
        add(ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(stageToShowOn.width * 0.76f).height(stageToShowOn.height * 0.34f).row()
        addCloseButton("Cancel")
        addButton("Use selected") { chosen(selected.sorted()); close() }.actor.name = "Batch3-UseTargets"
        search.addListener(object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refresh() } })
        refresh()
    }
    private fun refresh() {
        rows.clear()
        for (name in AccessRules.choices(draft, base)) {
            val detail = if (draft.type == "promotion") base.unitPromotions.getValue(name).let {
                "Requires: " + it.prerequisites.joinToString(", ").ifEmpty { "none" } + " | " + it.uniques.joinToString("; ")
            } else base.units.getValue(name).let {
                it.unitType + " | " + (it.uniqueTo?.let { nation -> "Unique to " + nation } ?: "Shared unit") +
                    (it.replaces?.let { original -> " | Replaces " + original } ?: "")
            }
            if (!(name + " " + detail).contains(search.text.trim(), true)) continue
            val card = Table()
            val box = "Select".toCheckBox(name in selected) { checked -> if (checked) selected.add(name) else selected.remove(name) }
            box.name = "Batch3-Target-" + name; card.add(box).left().pad(4f).row()
            QuickTweaksManagementUi.text(card, name, stageToShowOn.width * 0.69f)
            QuickTweaksManagementUi.text(card, detail, stageToShowOn.width * 0.69f, Color.LIGHT_GRAY)
            rows.add(card).left().padBottom(10f).row()
        }
        rows.invalidateHierarchy()
    }
}