package com.unciv.quicktweaks.storage

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.popups.Popup
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.utils.Concurrency
import com.unciv.utils.withGLContext

/** Device-wide preferences, independent of campaigns and presets; changing these creates no save. */
class QuickTweaksSaveRetentionPopup(private val screen: BaseScreen) : com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup(screen) {
    private val settings = screen.game.settings
    private val edited = UncivTextField("", QuickTweaksSaveRetention.checkedLimit(settings.quickTweaksEditedSavesToKeep).toString())
        .apply { name = "QuickTweaks-KeepEdited"; maxLength = 3 }
    private val recovery = UncivTextField("", QuickTweaksSaveRetention.checkedLimit(settings.quickTweaksRecoverySavesToKeep).toString())
        .apply { name = "QuickTweaks-KeepRecovery"; maxLength = 3 }
    private val status = "".toLabel(Color.ORANGE).apply { wrap = true }
    private lateinit var apply: TextButton
    private var busy = false

    private fun valid() = listOf(edited, recovery).all { (it.text.toIntOrNull() ?: 0) in 1..QuickTweaksSaveRetention.MAX_KEEP }
    init {
        name = "QuickTweaks-SaveRetention"
        addGoodSizedLabel("Automatic Quick Tweaks saves", 24).row()
        addGoodSizedLabel("Limits apply across all campaigns on this computer.").row()
        val table = Table()
        table.add("Edited saves to keep".toLabel()).left().pad(8f)
        table.add(edited).width(100f).row()
        table.add("Recovery saves to keep".toLabel()).left().pad(8f)
        table.add(recovery).width(100f).row()
        add(table).pad(8f).row()
        addGoodSizedLabel("Choose 1 to 100 of each. Oldest automatic saves are deleted.\nSaves you create or overwrite yourself are kept.\nNormal turn autosaves keep their existing game setting.").row()
        add(status).width(stageToShowOn.width * 0.65f).pad(8f).row()
        addCloseButton("Cancel")
        apply = addButton("Save limits and clean up") {
            if (!busy && valid()) {
                val oldEdited = settings.quickTweaksEditedSavesToKeep
                val oldRecovery = settings.quickTweaksRecoverySavesToKeep
                try {
                    settings.quickTweaksEditedSavesToKeep = edited.text.toInt()
                    settings.quickTweaksRecoverySavesToKeep = recovery.text.toInt()
                    settings.save()
                } catch (ex: Exception) {
                    settings.quickTweaksEditedSavesToKeep = oldEdited
                    settings.quickTweaksRecoverySavesToKeep = oldRecovery
                    status.setText("Could not save limits: " + ex.message)
                    return@addButton
                }
                busy = true; apply.isDisabled = true
                edited.isDisabled = true; recovery.isDisabled = true
                status.setText("Cleaning up older automatic saves...")
                Concurrency.runOnNonDaemonThreadPool("Quick Tweaks save cleanup") {
                    val result = try {
                        val count = QuickTweaksSaveRetention.prune(QuickTweaksSaveRetention.saveFolder(screen.game.files), settings)
                        "Limits saved. Removed " + count + " old automatic saves."
                    } catch (ex: Exception) { "Limits saved, but cleanup failed: " + ex.message }
                    withGLContext {
                        busy = false; edited.isDisabled = false; recovery.isDisabled = false
                        apply.isDisabled = !valid(); status.setText(result); pack()
                    }
                }
            }
        }.actor.apply { name = "QuickTweaks-SaveLimits" }
        val listener = object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) {
                if (!busy) {
                    apply.isDisabled = !valid()
                    status.setText(if (valid()) "" else "Enter whole numbers from 1 to 100.")
                }
            }
        }
        edited.addListener(listener); recovery.addListener(listener)
    }
    override fun canNavigateBack() = !busy
    override fun close() { if (!busy) super.close() }
}
