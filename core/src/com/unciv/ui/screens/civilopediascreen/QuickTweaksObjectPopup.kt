package com.unciv.ui.screens.civilopediascreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.ui.components.widgets.AutoScrollPane as ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.logic.*
import com.unciv.quicktweaks.storage.QuickTweaksSaveRetentionPopup
import com.unciv.quicktweaks.testmode.TestModePopup
import com.unciv.quicktweaks.zatch2.QuickTweaksShortcut
import com.unciv.models.ruleset.RulesetCache
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.extensions.toTextButton
import com.unciv.ui.components.input.onActivation
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.popups.Popup
import com.unciv.utils.Concurrency
import com.unciv.utils.withGLContext

/** Shared transaction UI for the additional editors and campaign settings. */
open class QuickTweaksSavePopup(
    protected val pedia: BaseScreen,
    protected val info: GameInfo,
    protected val category: CivilopediaCategories,
    protected val entryName: String
) : com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(pedia) {
    protected var busy = false
    protected val message = "".toLabel(Color.ORANGE).apply { wrap = true }
    protected fun save(tweaks: QuickTweaks, candidateEdit: ((GameInfo) -> Unit)? = null) {
        if (busy) return
        busy = true
        message.setText("Saving and reloading...")
        Concurrency.runOnNonDaemonThreadPool("Quick Tweaks") {
            try { QuickTweaksController.apply(pedia.game, info, tweaks, entryName, category, returnToMenu = pedia is com.unciv.ui.screens.worldscreen.WorldScreen || com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup.hasHome(pedia), candidateEdit = candidateEdit, onApplied = previous ?: if (pedia is CivilopediaScreen) ({ target, current -> target.game.pushScreen { CivilopediaScreen(current.ruleset,category,entryName) } }) else null) }
            catch (ex: Exception) {
                withGLContext { busy = false; message.setText(ex.message ?: "Could not save tweaks."); pack() }
            }
        }
    }
    override fun canNavigateBack() = !busy
    override fun close() { if (!busy) super.close() }
}

class QuickTweaksObjectPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val kind = category.name
    private val key = QuickTweaksObjects.key(kind, entryName)
    private val original = QuickTweaksObjects.find(RulesetCache.getComplexRuleset(info.gameParameters), kind, entryName)!!
    private val current = QuickTweaksObjects.find(info.ruleset, kind, entryName)!!
    private val fields = QuickTweaksObjects.fields(kind)
    private val inputs = LinkedHashMap<TweakField, UncivTextField>()
    private lateinit var apply: TextButton

    private fun currentValue(field: TweakField) = if (kind == "Nation")
        info.quickTweaks?.objects?.get(key)?.values?.get(field.key) ?: 0.0 else field.read(current)
    init {
        addGoodSizedLabel("Edit stats: $entryName", 24).row()
        addGoodSizedLabel(if (kind == "Nation") "Extra bonuses for $entryName only. Zero adds nothing."
            else "This campaign, all nations. Base values; other bonuses still apply.").row()
        val table = Table()
        table.defaults().pad(4f)
        listOf("Stat", "Original", "Current", "New").forEach { table.add(it.toLabel()) }
        table.row()
        for (field in fields) {
            val input = UncivTextField("", QuickTweaksObjects.number(currentValue(field))).apply {
                name = "QuickTweaks-${field.key}"
                maxLength = 12
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) { refreshValidation() }
                })
            }
            inputs[field] = input
            table.add(field.label.toLabel()).left()
            table.add(QuickTweaksObjects.number(field.read(original)).toLabel())
            table.add(QuickTweaksObjects.number(currentValue(field)).toLabel())
            table.add(input).width(110f).height(34f)
            table.row()
        }
        val scroll = ScrollPane(table, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) }
        add(scroll).height(stageToShowOn.height * 0.48f).row()
        addGoodSizedLabel("Scroll for more fields. Apply saves and reloads this turn.").row()
        add(message).width(stageToShowOn.width * 0.65f).pad(5f).row()
        addCloseButton("Cancel")
        addButton("Reset entry") {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.objects.remove(key) })
        }.actor.isDisabled = info.quickTweaks?.objects?.containsKey(key) != true
        apply = addButton("Apply and reload") {
            if (!busy) {
                val patch = draft()
                save((info.quickTweaks?.copy() ?: QuickTweaks()).also {
                    if (patch.values.isEmpty()) it.objects.remove(key) else it.objects[key] = patch
                })
            }
        }.actor
        refreshValidation()
    }
    private fun draft(): ObjectStatOverride = ObjectStatOverride().also { result ->
        for ((field, input) in inputs) {
            val value = input.text.trim().toDoubleOrNull()
            require(value != null && value.isFinite()) { "${field.label}: enter a number." }
            if (value == field.read(original)) continue
            require(value in field.minimum..field.maximum && (!field.whole || value % 1.0 == 0.0)) {
                "${field.label}: ${if (field.whole) "whole number " else ""}${QuickTweaksObjects.number(field.minimum)} to ${QuickTweaksObjects.number(field.maximum)}."
            }
            result.values[field.key] = value
        }
    }
    private fun refreshValidation() {
        if (!::apply.isInitialized || busy) return
        val error = try { draft(); null } catch (ex: IllegalArgumentException) { ex.message }
        message.setText(error ?: "")
        apply.isDisabled = error != null || inputs.all { (field, input) -> input.text.toDoubleOrNull() == currentValue(field) }
        pack()
    }
}

class QuickTweaksSettingsPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private var myNation = info.quickTweaks?.defaultMyNation ?: false
    init {
        addGoodSizedLabel("Quick Tweaks settings", 24).row()
        addGoodSizedLabel("Edits belong to this campaign; automatic save limits apply on this computer.").row()
        for (shortcut in shortcuts(pedia, info, category, entryName)) {
            addButton(shortcut.title) {
                if (!busy) navigateTo(shortcut.editor()) { target, current ->
                    QuickTweaksSettingsPopup(target, current, category, entryName)
                }
            }.actor.name = shortcut.actorName
        }
        val scope = "".toTextButton()
        fun label() = "Default for new unit edits: " + if (myNation) "my nation" else "all nations"
        scope.setText(label())
        scope.onActivation { if (!busy) { myNation = !myNation; scope.setText(label()) } }
        add(scope).pad(12f).row()
        val tweaks = info.quickTweaks
        addGoodSizedLabel("Edited unit types: ${tweaks?.units?.size ?: 0}; other entries: ${tweaks?.objects?.size ?: 0}").row()
        addGoodSizedLabel("Choose scope separately in each unit editor.\nBuildings and improvements affect all nations.\nNation bonuses affect the selected nation.").row()
        val management = Table()
        management.add("All edits".toTextButton().apply { onActivation { if (!busy) { navigateTo(QuickTweaksOverviewPopup(pedia, info, category, entryName)) { target,current -> QuickTweaksSettingsPopup(target,current,category,entryName) } } } }).pad(5f)
        management.add("Presets".toTextButton().apply { onActivation { if (!busy) { navigateTo(QuickTweaksPresetManagerPopup(pedia, info, category, entryName)) { target,current -> QuickTweaksSettingsPopup(target,current,category,entryName) } } } }).pad(5f)
        add(management).row()
        add("Tile rules".toTextButton().apply {
            name = "Batch1-Open"
            onActivation { if (!busy) { navigateTo(com.unciv.quicktweaks.batch1.TileRulesPopup(pedia, info, category, entryName)) { target,current -> QuickTweaksSettingsPopup(target,current,category,entryName) } } }
        }).pad(5f).row()
        add(message).width(stageToShowOn.width * 0.6f).row()
        addCloseButton("Cancel")
        addButton("Reset all edits") {
            if (!busy) {
                val confirmation = com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(pedia, showBack = false)
                confirmation.addGoodSizedLabel("Reset every Quick Tweaks edit in this campaign? A recovery save will be kept.").row()
                confirmation.addCloseButton("Cancel")
                confirmation.addButton("Reset all") {
                    confirmation.close()
                    save(QuickTweaks().also { it.defaultMyNation = myNation })
                }
                confirmation.open(force = true)
            }
        }
        addButton("Save settings") {
            save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.defaultMyNation = myNation })
        }
    }

    companion object {
        internal fun shortcuts(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String) = listOf(
            QuickTweaksShortcut("Automatic saves...", "QuickTweaks-AutomaticSaves", "autosave backup recovery limits") {
                QuickTweaksSaveRetentionPopup(screen)
            },
            QuickTweaksShortcut("Test mode...", "QuickTweaks-TestMode", "testing tools gold culture free technology") {
                TestModePopup(screen, info, category, entryName)
            },
        )
    }
}
