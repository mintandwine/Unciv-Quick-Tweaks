package com.unciv.ui.screens.civilopediascreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.unciv.ui.components.widgets.AutoScrollPane as ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.logic.*
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.extensions.toTextButton
import com.unciv.ui.components.input.onActivation
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.popups.Popup

/** The same small popup controls are used for preset names and destructive confirmations. */
object QuickTweaksManagementUi {
    fun confirm(screen: BaseScreen, text: String, caption: String, action: () -> Unit) {
        val popup = com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(screen, showBack = false)
        popup.addGoodSizedLabel(text).row()
        val error = "".toLabel(Color.ORANGE).apply { wrap = true }
        popup.add(error).width(screen.stage.width * 0.6f).row()
        popup.addCloseButton("Cancel")
        popup.addButton(caption) {
            try { action(); popup.close() }
            catch (ex: Exception) { error.setText(ex.message ?: "Could not complete this action."); popup.pack() }
        }
        popup.open(force = true)
    }
    fun name(screen: BaseScreen, title: String, initial: String, action: (String) -> Unit) {
        val popup = com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(screen, showBack = false)
        popup.addGoodSizedLabel(title, 24).row()
        val input = UncivTextField("Preset name", initial).apply { name = "QuickTweaks-PresetName"; maxLength = 80 }
        popup.add(input).width(screen.stage.width * 0.55f).pad(12f).row()
        val error = "".toLabel(Color.ORANGE).apply { wrap = true }
        popup.add(error).width(screen.stage.width * 0.6f).row()
        popup.addCloseButton("Cancel")
        popup.addButton("Save name") {
            try { action(QuickTweaksCatalog.validName(input.text)); popup.close() }
            catch (ex: Exception) { error.setText(ex.message ?: "Could not save preset."); popup.pack() }
        }
        popup.open(force = true)
        screen.stage.keyboardFocus = input
    }
    fun button(text: String, actorName: String = "", action: () -> Unit): TextButton = text.toTextButton().also {
        it.name = actorName
        it.onActivation { action() }
    }
    fun text(table: Table, text: String, width: Float, color: Color = Color.WHITE) {
        table.add(text.toLabel(color).apply { wrap = true }).width(width).left().pad(5f).row()
    }
}

class QuickTweaksOverviewPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String, initialSearch: String = "", initialFilter: Int = 0)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val base = QuickTweaksCatalog.baseline(info)
    private val entries = QuickTweaksCatalog.entries(info)
    private val rows = Table()
    private val count = "".toLabel()
    private val search = UncivTextField("Search entries or changed stats").apply { name = "QuickTweaks-Search"; text=initialSearch }
    private val filter = SelectBox<String>(skin).apply {
        name = "QuickTweaks-Filter"
        setItems("All categories", "Units", "Buildings / Wonders", "Improvements", "Nations", "Tile rules", "Ability bundles", "Access / upgrades / promotions", "Owned-water access", "Test mode", "Original abilities", "Event rules", "Garrison eligibility", "Naval slot", "Deployment locations", "City settings")
        selectedIndex=initialFilter.coerceIn(0,items.size-1)
    }
    init {
        name = "QuickTweaks-Overview"
        addGoodSizedLabel("All edits in this campaign", 24).row()
        addGoodSizedLabel("Original -> edited base values. Gameplay bonuses still apply.").row()
        val tools = Table()
        tools.add(search).width(stageToShowOn.width * 0.30f).pad(5f)
        tools.add(filter).width(stageToShowOn.width * 0.24f).pad(5f)
        add(tools).row()
        add(count).pad(5f).row()
        val scroll = ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) }
        add(scroll).height(stageToShowOn.height * 0.42f).width(stageToShowOn.width * 0.8f).row()
        val reset = QuickTweaksManagementUi.button("Reset all edits") {
            if (!busy) QuickTweaksManagementUi.confirm(pedia, "Reset all campaign edits? A recovery save will be kept.", "Reset all") {
                save(QuickTweaks().also { it.defaultMyNation = info.quickTweaks?.defaultMyNation ?: false })
            }
        }
        reset.isDisabled = entries.isEmpty()
        tools.add(reset).width(stageToShowOn.width * 0.18f).pad(5f)
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Close")
        addButton("Presets") { if (!busy) { navigateTo(QuickTweaksPresetManagerPopup(pedia, info, category, entryName),returnHere()) } }
        addButton("Save as preset") { if (!busy) savePreset() }.actor.isDisabled = entries.isEmpty()
        val listener = object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refreshRows() } }
        search.addListener(listener); filter.addListener(listener)
        refreshRows()
    }
    private fun returnHere(): (BaseScreen,GameInfo) -> com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup {
        val query=search.text;val selection=filter.selectedIndex
        return { target,current -> QuickTweaksOverviewPopup(target,current,category,entryName,query,selection) }
    }
    private fun refreshRows() {
        rows.clear()
        val query = search.text.trim().lowercase()
        val shown = entries.filter {
            val matchesCategory = when (filter.selectedIndex) {
                1 -> it.kind == "Unit"; 2 -> it.kind == "Building"; 3 -> it.kind == "Improvement"; 4 -> it.kind == "Nation"; 5 -> it.kind == "TileRule"; 6 -> it.abilityRule != null; 7 -> it.accessRule != null; 8 -> it.waterAccess != null; 9 -> it.testMode != null; 10 -> it.originalAbility != null; 11 -> it.eventRule != null; 12 -> it.garrison != null; 13 -> it.navalSlot != null; 14 -> it.deployment != null; 15 -> it.citySetting != null; else -> true
            }
            matchesCategory && ("${it.name} ${it.kind} ${QuickTweaksCatalog.scopeLabel(it, info)} ${QuickTweaksCatalog.description(it, base)}").lowercase().contains(query)
        }
        count.setText("${shown.size} shown / ${entries.size} edited entries")
        val width = stageToShowOn.width * 0.75f
        if (shown.isEmpty()) QuickTweaksManagementUi.text(rows, if (entries.isEmpty()) "No active edits yet." else "No matching edits.", width)
        for (entry in shown) {
            val card = Table()
            card.name = "QuickTweaks-Row-${entry.key()}"
            QuickTweaksManagementUi.text(card, "${QuickTweaksCatalog.category(entry, base)}: ${entry.name} | ${QuickTweaksCatalog.scopeLabel(entry, info)}", width)
            QuickTweaksManagementUi.text(card, QuickTweaksCatalog.description(entry, base), width)
            val actions = Table()
            actions.add(QuickTweaksManagementUi.button("Edit", "QuickTweaks-Edit-${entry.key()}") {
                if (!busy) {
                    val older=previous;val rebuild=returnHere()
                    val back: com.unciv.quicktweaks.navigation.QuickTweaksReturn = { target,current -> rebuild(target,current).also { it.previous=older }.open() }
                    fun show(next: com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup) { close();next.previous=back;next.open() }
                    if (entry.kind == com.unciv.quicktweaks.datch6.CustomVictories.KIND) {
                        show(if (entry.name == com.unciv.quicktweaks.datch6.CustomVictories.HAPPINESS)
                            com.unciv.quicktweaks.datch6.HappinessVictoryPopup(pedia, info)
                        else com.unciv.quicktweaks.datch6.ReligiousVictoryPopup(pedia, info))
                        return@button
                    }
                    if (entry.kind == com.unciv.quicktweaks.eatch2.AiPreference.KIND) {
                        show(com.unciv.quicktweaks.eatch2.AiPreferencesPopup(pedia, info))
                        return@button
                    }
                    if (entry.kind == com.unciv.quicktweaks.datch5.GovernorEffectEdit.KIND) {
                        show(com.unciv.quicktweaks.datch5.GovernorEffectsPopup(pedia, info,
                            com.unciv.quicktweaks.datch5.GovernorRole.valueOf(entry.name)))
                        return@button
                    }
                    if (entry.kind == com.unciv.quicktweaks.datch5.GovernorRole.SETTINGS_KIND ||
                        entry.kind == com.unciv.quicktweaks.datch5.GovernorRole.CAPACITY_KIND) {
                        show(com.unciv.quicktweaks.datch5.GovernorsSettingsPopup(pedia, info))
                        return@button
                    }
                    if (entry.kind == com.unciv.quicktweaks.eatch1.StoryPopups.KIND) {
                        show(com.unciv.quicktweaks.eatch1.StoryPopupsMenu(pedia, info, category, entryName))
                        return@button
                    }
                    if (entry.eventRule != null) {
                        show(com.unciv.quicktweaks.catch3.EventRuleEditorPopup(pedia,info,category,entryName,entry.eventRule!!.copy()))
                        return@button
                    }
                    if (entry.originalAbility != null) {
                        show(com.unciv.quicktweaks.catch2.OriginalAbilityEditorPopup(pedia, info, category, entryName, entry.originalAbility!!.copy()))
                        return@button
                    }
                    if (entry.testMode != null) {
                        show(com.unciv.quicktweaks.testmode.TestModePopup(pedia, info, category, entryName))
                        return@button
                    }
                    if(entry.citySetting!=null){
                        val city=com.unciv.quicktweaks.city.CitySettings.find(info,entry.citySetting!!.cityId)
                        if(city==null || city.civ!=info.getCurrentPlayerCivilization()){
                            message.setText("This City is unavailable or belongs to another owner. Reset can remove the inactive override.")
                        }else{
                            close()
                            com.unciv.quicktweaks.city.CityQuickTweaks.edit(pedia,info,city.id,back)
                        }
                        return@button
                    }
                    if(entry.deployment!=null){
                        show(com.unciv.quicktweaks.datch2.DeploymentPopup(pedia,info,category,entryName))
                        return@button
                    }
                    if(entry.navalSlot!=null){
                        show(com.unciv.quicktweaks.datch1.navalslot.NavalSlotPopup(pedia,info,category,entryName))
                        return@button
                    }
                    if(entry.garrison!=null){
                        show(com.unciv.quicktweaks.datch1.GarrisonPopup(pedia,info,category,entryName))
                        return@button
                    }
                    if (entry.waterAccess != null) {
                        show(com.unciv.quicktweaks.batch4.WaterAccessPopup(pedia, info, category, entryName))
                        return@button
                    }
                    if (entry.accessRule != null) {
                        show(com.unciv.quicktweaks.batch3.AccessEditorPopup(pedia, info, category, entryName, entry.accessRule!!.copy()))
                        return@button
                    }
                    if (entry.tileRule != null) {
                        show(com.unciv.quicktweaks.batch1.TileRuleEditorPopup(pedia, info, category, entryName, entry.tileRule!!.copy()))
                        return@button
                    }
                    if (entry.abilityRule != null) {
                        show(com.unciv.quicktweaks.batch2.AbilityEditorPopup(pedia, info, category, entryName, entry.abilityRule!!.copy()))
                        return@button
                    }
                    val selectedCategory = CivilopediaCategories.valueOf(QuickTweaksCatalog.category(entry, base))
                    close()
                    pedia.game.pushScreen(onScreenCreated = { next: CivilopediaScreen ->
                        if (entry.kind == "Unit") QuickTweaksPopup(next, info, entry.name).also { it.previous=back }.open()
                        else QuickTweaksObjectPopup(next, info, selectedCategory, entry.name).also { it.previous=back }.open()
                    }) { CivilopediaScreen(info.ruleset, selectedCategory, entry.name) }
                }
            }).pad(5f)
            actions.add(QuickTweaksManagementUi.button("Reset", "QuickTweaks-Reset-${entry.key()}") {
                if (!busy) QuickTweaksManagementUi.confirm(pedia, "Reset ${entry.name} to its ruleset defaults?", "Reset entry") {
                    save((info.quickTweaks?.copy() ?: QuickTweaks()).also { QuickTweaksCatalog.remove(it, entry) })
                }
            }).pad(5f)
            actions.add(QuickTweaksManagementUi.button("Explain", "QuickTweaks-Explain-"+entry.key()) {
                if(!busy)navigateTo(com.unciv.quicktweaks.zatch1.RuleDiagnosticsPopup(pedia,info,entry.name),returnHere())
            }).pad(5f)
            card.add(actions).left().row()
            rows.add(card).left().padBottom(15f).row()
        }
        rows.invalidateHierarchy()
    }
    private fun savePreset() {
        QuickTweaksManagementUi.name(pedia, "Save current edits as preset", "New preset") { name ->
            QuickTweaksPresetStore(pedia.game.files.getLocalFile("presets")).save(QuickTweaksCatalog.capture(info, name))
            message.setText("Preset saved: $name")
        }
    }
}

class QuickTweaksPresetManagerPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val store = QuickTweaksPresetStore(screen.game.files.getLocalFile("presets"))
    private val rows = Table()
    init {
        name = "QuickTweaks-Presets"
        addGoodSizedLabel("Quick Tweaks presets", 24).row()
        addGoodSizedLabel("Reusable edits, stored separately from campaign saves.").row()
        val scroll = ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) }
        add(scroll).width(stageToShowOn.width * 0.8f).height(stageToShowOn.height * 0.48f).row()
        addGoodSizedLabel("To transfer presets, copy the files in QuickTweaks/presets.").row()
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Close")
        addButton("All edits") { navigateTo(QuickTweaksOverviewPopup(pedia, info, category, entryName)) { target,current -> QuickTweaksPresetManagerPopup(target,current,category,entryName) } }
        addButton("Save current edits") {
            QuickTweaksManagementUi.name(pedia, "Save current edits as preset", "New preset") { name ->
                store.save(QuickTweaksCatalog.capture(info, name)); refreshRows(); message.setText("Preset saved: $name")
            }
        }.actor.isDisabled = info.quickTweaks?.hasChanges() != true
        refreshRows()
    }
    private fun refreshRows() {
        rows.clear()
        val width = stageToShowOn.width * 0.75f
        val files = store.list()
        if (files.isEmpty()) QuickTweaksManagementUi.text(rows, "No presets yet. Save your campaign edits to create one.", width)
        for (record in files) {
            val card = Table()
            val preset = record.preset
            card.name = "QuickTweaks-Preset-${preset?.name ?: record.filename}"
            QuickTweaksManagementUi.text(card, preset?.let { "${it.name} | ${it.entries.size} entries | ${it.sourceRuleset}" }
                ?: "${record.filename}: ${record.problem}", width, if (preset == null) Color.ORANGE else Color.WHITE)
            val actions = Table()
            if (preset != null) {
                actions.add(QuickTweaksManagementUi.button("Preview / apply", "QuickTweaks-Preview-${preset.name}") {
                    navigateTo(QuickTweaksPresetPreviewPopup(pedia, info, category, entryName, preset)) { target,current -> QuickTweaksPresetManagerPopup(target,current,category,entryName) }
                }).pad(4f)
                actions.add(QuickTweaksManagementUi.button("Rename", "QuickTweaks-Rename-${preset.name}") {
                    QuickTweaksManagementUi.name(pedia, "Rename preset", preset.name) { name -> store.rename(record, name); refreshRows() }
                }).pad(4f)
                actions.add(QuickTweaksManagementUi.button("Overwrite", "QuickTweaks-Overwrite-${preset.name}") {
                    QuickTweaksManagementUi.confirm(pedia, "Replace preset ${preset.name} with this campaign's current edits?", "Overwrite preset") {
                        store.save(QuickTweaksCatalog.capture(info, preset.name), record.filename, overwrite = true)
                        refreshRows(); message.setText("Preset overwritten: ${preset.name}")
                    }
                }).pad(4f)
            }
            actions.add(QuickTweaksManagementUi.button("Delete", "QuickTweaks-Delete-${preset?.name ?: record.filename}") {
                QuickTweaksManagementUi.confirm(pedia, "Delete preset ${preset?.name ?: record.filename}? Campaign saves are unaffected.", "Delete preset") {
                    store.delete(record); refreshRows()
                }
            }).pad(4f)
            card.add(actions).left().row()
            rows.add(card).left().padBottom(16f).row()
        }
        rows.invalidateHierarchy()
    }
}

class QuickTweaksPresetPreviewPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String,
                                   private val preset: QuickTweaksPreset)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val choices = LinkedHashMap<QuickTweakEntry, CheckBox>()
    private val replace = "Replace all campaign edits (otherwise keep unrelated edits)".toCheckBox(false)
    private lateinit var apply: TextButton
    init {
        name = "QuickTweaks-Preview"
        addGoodSizedLabel("Preview: ${preset.name}", 24).row()
        addGoodSizedLabel("From: ${preset.sourceRuleset}. Target: ${info.gameParameters.baseRuleset}.").row()
        addGoodSizedLabel("Original -> preset base values. My nation follows the player here.").row()
        val rows = Table()
        val base = QuickTweaksCatalog.baseline(info)
        val preview = QuickTweaksCatalog.preview(info, preset)
        for ((index, item) in preview.withIndex()) {
            val card = Table()
            val entry = item.entry
            val check = "${QuickTweaksCatalog.category(entry, base)}: ${entry.name} | ${QuickTweaksCatalog.scopeLabel(entry, info)}".toCheckBox(item.problem == null)
            check.name = "QuickTweaks-Select-$index"
            check.isDisabled = item.problem != null
            check.addListener(object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refreshSelection() } })
            choices[entry] = check
            card.add(check).left().pad(5f).row()
            QuickTweaksManagementUi.text(card, QuickTweaksCatalog.description(entry, base), stageToShowOn.width * 0.74f)
            if (item.problem != null) QuickTweaksManagementUi.text(card, "Skipped: ${item.problem}", stageToShowOn.width * 0.74f, Color.ORANGE)
            rows.add(card).left().padBottom(12f).row()
        }
        val scroll = ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) }
        add(scroll).width(stageToShowOn.width * 0.82f).height(stageToShowOn.height * 0.38f).row()
        replace.name = "QuickTweaks-ReplaceAll"
        add(replace).pad(8f).row()
        addGoodSizedLabel("Selected entries replace whole matching edits, including their scope.").row()
        add(message).width(stageToShowOn.width * 0.7f).row()
        addCloseButton("Cancel")
        addButton("Back to presets") { if (!busy) { close(); previous?.invoke(pedia,info) ?: QuickTweaksPresetManagerPopup(pedia,info,category,entryName).open() } }
        apply = addButton("Apply selected") {
            if (!busy) {
                val selected = choices.filterValues { it.isChecked && !it.isDisabled }.keys.toList()
                if (replace.isChecked) QuickTweaksManagementUi.confirm(pedia, "Reset all current edits, then apply these ${selected.size} selected entries? A recovery save will be kept.", "Replace and apply") {
                    save(QuickTweaksCatalog.applyEntries(info, selected, replaceAll = true))
                } else save(QuickTweaksCatalog.applyEntries(info, selected, replaceAll = false))
            }
        }.actor
        refreshSelection()
    }
    private fun refreshSelection() {
        if (!::apply.isInitialized || busy) return
        val selected = choices.values.count { it.isChecked && !it.isDisabled }
        val invalid = choices.values.count { it.isDisabled }
        apply.isDisabled = selected == 0
        message.setText("$selected selected; $invalid incompatible entries skipped. Nothing changes until Apply.")
        pack()
    }
}
