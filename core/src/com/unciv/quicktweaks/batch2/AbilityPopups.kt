package com.unciv.quicktweaks.batch2

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.*
import com.unciv.ui.components.widgets.AutoScrollPane as ScrollPane
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.*
import com.unciv.models.ruleset.unique.Unique
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.translations.getPlaceholderParameters
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.popups.Popup
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.*

class AbilityBundlesPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    init {
        name = "Batch2-Bundles"
        addGoodSizedLabel("Ability bundles", 25).row()
        addGoodSizedLabel("Add compatible abilities; original abilities and stats stay as they were.").row()
        val rows = Table()
        val rules = info.quickTweaks?.abilityRules?.values.orEmpty()
        if (rules.isEmpty()) QuickTweaksManagementUi.text(rows, "No active bundles. Start with the Golden Age example or make your own.", stageToShowOn.width * 0.7f)
        for (rule in rules) {
            val card = Table()
            QuickTweaksManagementUi.text(card, rule.name, stageToShowOn.width * 0.7f)
            QuickTweaksManagementUi.text(card, AbilityRules.description(rule, info.ruleset), stageToShowOn.width * 0.7f)
            val buttons = Table()
            buttons.add(QuickTweaksManagementUi.button("Edit", "Batch2-Edit-" + rule.id) {
                if (!busy) { navigateTo(AbilityEditorPopup(pedia, info, category, entryName, rule.copy())) { target,current -> AbilityBundlesPopup(target,current,category,entryName) } }
            }).pad(4f)
            buttons.add(QuickTweaksManagementUi.button("Remove", "Batch2-Remove-" + rule.id) {
                if (!busy) QuickTweaksManagementUi.confirm(pedia, "Remove this added ability bundle? Original abilities stay unchanged.", "Remove bundle") {
                    save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.abilityRules.remove(rule.id) })
                }
            }).pad(4f)
            card.add(buttons).left().row(); rows.add(card).left().padBottom(12f).row()
        }
        add(ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(stageToShowOn.width * 0.78f).height(stageToShowOn.height * 0.38f).row()
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Close")
        addButton("New bundle") {
            if (!busy) { navigateTo(AbilityEditorPopup(pedia, info, category, entryName, AbilityRule())) { target,current -> AbilityBundlesPopup(target,current,category,entryName) } }
        }.actor.name = "Batch2-New"
        addButton("Golden Age movement example") {
            if (!busy) { navigateTo(AbilityEditorPopup(pedia, info, category, entryName, AbilityRules.goldenAgeTemplate())) { target,current -> AbilityBundlesPopup(target,current,category,entryName) } }
        }.actor.name = "Batch2-GoldenExample"
    }
}

class AbilityEditorPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String,
                         private val draft: AbilityRule)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val base = QuickTweaksCatalog.baseline(info)
    private val width = stageToShowOn.width * 0.73f
    private val title = UncivTextField("Bundle name", draft.name).apply { name = "Batch2-Name"; maxLength = 80 }
    private val kind = SelectBox<String>(skin).apply {
        name = "Batch2-Kind"; items = GdxArray(AbilityRules.kinds.toTypedArray()); selected = draft.kind
    }
    private val target = SelectBox<String>(skin).apply { name = "Batch2-Target" }
    private val targetSearch = UncivTextField("Find a target by name or group").apply { name = "Batch2-TargetSearch" }
    private val scope = SelectBox<String>(skin).apply {
        name = "Batch2-Scope"; setItems("My nation", "All nations"); selectedIndex = if (draft.scope == "my") 0 else 1
    }
    private val conditionForm = com.unciv.quicktweaks.conditions.ConditionsTable(base,info,width,"Batch2",
        com.unciv.quicktweaks.conditions.RuleConditions.fromTags(draft.conditions)) { refresh() }
    private val effects = Table()
    private lateinit var apply: TextButton
    private var targetKeys = emptyList<String>()
    private var updating = false

    init {
        name = "Batch2-Editor"
        addGoodSizedLabel("Edit ability bundle", 25).row()
        val form = Table()
        form.add(title).width(width).height(38f).pad(4f).row()
        fun row(label: String, actor: Actor) {
            val line = Table(); line.add(label.toLabel()).left().width(width * 0.25f)
            line.add(actor).width(width * 0.75f).height(35f)
            form.add(line).pad(4f).row()
        }
        row("Target category", kind)
        form.add(targetSearch).width(width).height(34f).pad(4f).row()
        updateTargets()
        row("Apply to", target); row("Who receives it", scope)
        form.add(conditionForm).width(width).row()
        form.add("Conditions combine with AND. Original abilities remain. Scroll for the full list.".toLabel().apply { wrap = true })
            .width(width).pad(4f).row()
        form.add(QuickTweaksManagementUi.button("Add / borrow abilities", "Batch2-Borrow") {
            if (!busy) AbilityLibraryPopup(pedia, draft, base) { texts ->
                for (text in texts) if (text !in draft.effects) draft.effects.add(text)
                refreshEffects(); refresh()
            }.open(force = true)
        }).height(40f).pad(5f).row()
        form.add(effects).width(width).left().row()
        add(ScrollPane(form, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(width + 24f).height(stageToShowOn.height * 0.44f).row()
        add(message).width(width).pad(5f).row()
        addCloseButton("Cancel")
        apply = addButton("Apply and reload") {
            refresh()
            if (!busy && !apply.isDisabled) {
                val tweaks = info.quickTweaks?.copy() ?: QuickTweaks()
                tweaks.abilityRules[draft.id] = draft.copy()
                save(tweaks)
            }
        }.actor.apply { name = "Batch2-Apply" }
        val change = object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refresh() } }
        title.addListener(change); target.addListener(change); scope.addListener(change)

        kind.addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) {
                draft.kind = kind.selected; targetSearch.text = ""; draft.target = ""
                if (!AbilityRules.supportsMy(draft.kind)) scope.selectedIndex = 1
                updateTargets(); refresh()
            }
        })
        targetSearch.addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) { updateTargets(); refresh() }
        })
        refreshEffects(); refresh()
    }
    private fun updateTargets() {
        updating = true
        val choices = AbilityRules.targets(kind.selected, base).filterValues { it.contains(targetSearch.text.trim(), true) }
        targetKeys = choices.keys.toList()
        target.items = GdxArray(choices.values.toTypedArray())
        if (targetKeys.isNotEmpty()) target.selectedIndex = targetKeys.indexOf(draft.target).coerceAtLeast(0)
        updating = false
    }
    private fun refresh() {
        if (updating || !::apply.isInitialized || busy) return
        draft.name = title.text.trim(); draft.kind = kind.selected
        draft.target = targetKeys.getOrNull(target.selectedIndex) ?: ""
        draft.scope = if (AbilityRules.supportsMy(draft.kind) && scope.selectedIndex == 0) "my" else "all"
        scope.isDisabled = !AbilityRules.supportsMy(draft.kind)
        conditionForm.allowTile = AbilityRules.supportsMy(draft.kind) || draft.kind=="Improvement"
        draft.conditions = ArrayList(conditionForm.read().tags())
        val error = AbilityRules.validationError(draft, base)
        message.setText(error ?: "Adds " + draft.effects.size + " effect(s). Apply saves and reloads this turn.")
        apply.isDisabled = error != null; pack()
    }
    private fun refreshEffects() {
        effects.clear()
        if (draft.effects.isEmpty()) QuickTweaksManagementUi.text(effects, "No added effects yet. Use Add / borrow abilities.", width)
        for ((index, effect) in draft.effects.withIndex()) {
            QuickTweaksManagementUi.text(effects, effect, width)
            val actions = Table()
            actions.add(QuickTweaksManagementUi.button("Edit values", "Batch2-Values-" + index) {
                if (!busy) AbilityValuesPopup(pedia, draft, base, effect) { replacement ->
                    draft.effects[index] = replacement; refreshEffects(); refresh()
                }.open(force = true)
            }.apply { isDisabled = Unique(effect).params.isEmpty() }).pad(3f)
            actions.add(QuickTweaksManagementUi.button("Remove effect", "Batch2-DeleteEffect-" + index) {
                if (!busy) { draft.effects.removeAt(index); refreshEffects(); refresh() }
            }).pad(3f)
            effects.add(actions).left().padBottom(8f).row()
        }
    }
}

private class AbilityLibraryPopup(screen: BaseScreen, private val draft: AbilityRule,
                                  private val base: com.unciv.models.ruleset.Ruleset,
                                  private val picked: (List<String>) -> Unit) : com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(screen, showBack = false) {
    private val sourceKind = SelectBox<String>(skin).apply {
        name = "Batch2-SourceKind"; setItems("Common", "Unit", "Promotion", "Building", "Nation", "Improvement", "All content")
    }
    private val sourceName = SelectBox<String>(skin).apply { name = "Batch2-SourceName"; setItems("All") }
    private val search = UncivTextField("Search ability text or its source").apply { name = "Batch2-LibrarySearch" }
    private val rows = Table()
    private val chosen = linkedSetOf<String>()
    init {
        name = "Batch2-Library"
        addGoodSizedLabel("Borrow compatible abilities", 24).row()
        addGoodSizedLabel("Only supported effects for this target and its conditions are shown.").row()
        val tools = Table(); tools.add(sourceKind).width(stageToShowOn.width * 0.24f).pad(4f)
        tools.add(sourceName).width(stageToShowOn.width * 0.44f).pad(4f)
        add(tools).row(); add(search).width(stageToShowOn.width * 0.72f).pad(5f).row()
        add(ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(stageToShowOn.width * 0.76f).height(stageToShowOn.height * 0.42f).row()
        addCloseButton("Cancel")
        addButton("Add selected abilities") { picked(chosen.toList()); close() }.actor.name = "Batch2-AddSelected"
        sourceKind.addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) {
                val names = when (sourceKind.selected) {
                    "Unit" -> base.units.keys; "Promotion" -> base.unitPromotions.keys
                    "Building" -> base.buildings.keys; "Nation" -> base.nations.keys
                    "Improvement" -> base.tileImprovements.keys; else -> emptySet()
                }
                sourceName.items = GdxArray((listOf("All") + names.sorted()).toTypedArray()); refresh()
            }
        })
        val change = object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refresh() } }
        sourceName.addListener(change); search.addListener(change); refresh()
    }
    private fun refresh() {
        rows.clear()
        val choices = AbilityRules.library(draft, base, sourceKind.selected, sourceName.selected)
            .filter { (it.text + " " + it.sources.joinToString(" ")).contains(search.text.trim(), true) }
        if (choices.isEmpty()) QuickTweaksManagementUi.text(rows, "No compatible abilities match. Try another source or remove a condition.", stageToShowOn.width * 0.7f)
        for (choice in choices) {
            val card = Table()
            val checkbox = "Select".toCheckBox(choice.text in chosen) { checked -> if (checked) chosen.add(choice.text) else chosen.remove(choice.text) }
            checkbox.name = "Batch2-Choose-" + choice.text
            checkbox.isDisabled = choice.text in draft.effects
            card.add(checkbox).left().pad(3f).row()
            QuickTweaksManagementUi.text(card, choice.text, stageToShowOn.width * 0.69f)
            QuickTweaksManagementUi.text(card, "From: " + choice.sources.take(3).joinToString(", ") +
                (if (choice.sources.size > 3) " and more" else ""), stageToShowOn.width * 0.69f, Color.LIGHT_GRAY)
            rows.add(card).left().padBottom(12f).row()
        }
        rows.invalidateHierarchy()
    }
}

private fun AbilityValuesPopup(screen: BaseScreen, draft: AbilityRule,
    base: com.unciv.models.ruleset.Ruleset, effect: String, changed: (String)->Unit)
    = com.unciv.quicktweaks.abilityediting.AbilityValuesPopup(screen, effect, { replacement ->
        AbilityRules.effectProblem(replacement,draft.kind,draft.conditions,base) ?:
            if(replacement!=effect && replacement in draft.effects) "This effect is already in the bundle." else null
    }, changed)