package com.unciv.ui.screens.civilopediascreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksRules
import com.unciv.logic.UnitStat
import com.unciv.logic.UnitStatOverride
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.translations.tr
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.extensions.toTextButton
import com.unciv.ui.components.input.onActivation
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.popups.Popup
import com.unciv.ui.popups.ToastPopup
import com.unciv.utils.Concurrency
import com.unciv.utils.withGLContext

class QuickTweaksPopup(
    private val screen: CivilopediaScreen,
    private val info: GameInfo,
    private val unitName: String
) : com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(screen) {
    private val baseline = RulesetCache.getComplexRuleset(info.gameParameters).units.getValue(unitName)
    private val human = info.civilizations.first { it.isHuman() }
    private val current = QuickTweaksRules.unitFor(human, unitName)!!
    private var myNation = info.quickTweaks?.units?.get(unitName)?.let { it.targetCiv != null }
        ?: (info.quickTweaks?.defaultMyNation ?: false)
    private val initialScope = myNation
    private val inputs = LinkedHashMap<UnitStat, UncivTextField>()
    private val errorLabel = "".toLabel(Color.ORANGE).apply { wrap = true }
    private lateinit var applyButton: TextButton
    private lateinit var resetButton: TextButton
    private lateinit var cancelButton: TextButton
    private var busy = false

    init {
        addGoodSizedLabel("Edit stats: ${unitName.tr()}", 24).row()
        val scope = "".toTextButton()
        fun scopeText() = "Applies to: " + if (myNation) "my nation (${human.civName})" else "all nations"
        scope.setText(scopeText())
        scope.name = "QuickTweaks-Scope"
        scope.onActivation { if (!busy) { myNation = !myNation; scope.setText(scopeText()); refreshValidation() } }
        add(scope).pad(5f).row()
        addGoodSizedLabel("Base stats; promotions and bonuses still apply.").row()

        val table = Table()
        table.defaults().pad(5f)
        listOf("Stat", "Original", "Current", "New").forEach { table.add(it.toLabel()) }
        table.row()
        for (stat in UnitStat.entries) {
            val input = UncivTextField("", stat.value(current).toString()).apply {
                name = "QuickTweaks-${stat.name}"
                maxLength = 12
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) { refreshValidation() }
                })
            }
            inputs[stat] = input
            table.add(stat.label.toLabel()).left()
            table.add(stat.value(baseline).toString().toLabel())
            table.add(stat.value(current).toString().toLabel())
            table.add(input).width(110f).height(34f)
            table.row()
        }
        add(table).row()
        addGoodSizedLabel("Apply saves and reloads without ending your turn.").row()
        add(errorLabel).width(stageToShowOn.width * 0.6f).pad(8f).row()
        cancelButton = addCloseButton("Cancel").actor
        resetButton = addButton("Reset unit") { submit(reset = true) }.actor
        applyButton = addButton("Apply and reload") { submit(reset = false) }.actor
        refreshValidation()
    }

    private fun draft(): UnitStatOverride {
        val result = UnitStatOverride()
        for ((stat, input) in inputs) {
            val value = input.text.trim().toIntOrNull()
                ?: throw IllegalArgumentException("${stat.label}: enter a whole number.")
            if (value != stat.value(baseline)) stat.set(result, value)
        }
        QuickTweaksRules.validationError(baseline, result)?.let { throw IllegalArgumentException(it) }
        result.sourceFingerprint = QuickTweaksRules.fingerprint(baseline)
        result.targetCiv = if (myNation) human.civID else null
        return result
    }

    private fun refreshValidation() {
        if (!::applyButton.isInitialized || busy) return
        val error = try { draft(); null } catch (ex: IllegalArgumentException) { ex.message }
        val changed = myNation != initialScope || inputs.any { (stat, input) -> input.text.trim().toIntOrNull() != stat.value(current) }
        errorLabel.setText(error ?: "")
        applyButton.isDisabled = error != null || !changed
        resetButton.isDisabled = info.quickTweaks?.units?.containsKey(unitName) != true
        pack()
    }

    private fun submit(reset: Boolean) {
        if (busy) return
        val tweaks = info.quickTweaks?.copy() ?: QuickTweaks()
        try {
            if (reset) tweaks.units.remove(unitName)
            else {
                val values = draft()
                if (values.isEmpty()) tweaks.units.remove(unitName) else tweaks.units[unitName] = values
            }
        } catch (ex: IllegalArgumentException) {
            errorLabel.setText(ex.message)
            return
        }
        busy = true
        applyButton.isDisabled = true
        resetButton.isDisabled = true
        cancelButton.isDisabled = true
        inputs.values.forEach { it.isDisabled = true }
        errorLabel.setText("Saving and reloading...")
        Concurrency.runOnNonDaemonThreadPool("Quick Tweaks") {
            try {
                QuickTweaksController.apply(screen.game, info, tweaks, unitName, returnToMenu = com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup.hasHome(screen), onApplied = previous ?: { target,current -> target.game.pushScreen { CivilopediaScreen(current.ruleset,CivilopediaCategories.Unit,unitName) } })
            } catch (ex: Exception) {
                withGLContext {
                    busy = false
                    if (screen.game.getScreen() === screen) {
                        cancelButton.isDisabled = false
                        inputs.values.forEach { it.isDisabled = false }
                        refreshValidation()
                        errorLabel.setText(ex.message ?: "Could not apply tweaks; your previous game is unchanged.")
                        pack()
                    } else {
                        screen.game.getScreen()?.let { ToastPopup(ex.message ?: "Could not apply tweaks.", it) }
                    }
                }
            }
        }
    }

    override fun canNavigateBack() = !busy

    override fun close() {
        if (!busy) super.close()
    }
}
