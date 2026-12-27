package com.unciv.ui.screens.civilopediascreen

import com.unciv.json.json
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaksReviewException
import com.unciv.logic.files.UncivFiles
import com.unciv.ui.popups.Popup
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.utils.Concurrency
import com.unciv.utils.withGLContext

/** The original file is retained. Recovery creates a separate, clearly named save. */
class QuickTweaksReviewPopup(screen: BaseScreen, review: QuickTweaksReviewException) : Popup(screen) {
    private var busy = false

    init {
        addGoodSizedLabel("Review saved tweaks", 24).row()
        addGoodSizedLabel(review.issues.entries.joinToString("\n") { "${it.key}: ${it.value}" }).row()
        addGoodSizedLabel("Reset the affected tweaks and load a new copy, or cancel. Your original save will remain unchanged.").row()
        val message = addGoodSizedLabel("").actor
        val cancel = addCloseButton("Cancel").actor
        lateinit var reset: com.badlogic.gdx.scenes.scene2d.ui.TextButton
        reset = addButton("Reset affected tweaks and load") {
                if (busy) return@addButton
                busy = true
                cancel.isDisabled = true
                reset.isDisabled = true
                message.setText("Resetting and loading...")
                Concurrency.runOnNonDaemonThreadPool("Review Quick Tweaks") {
                    try {
                        val restored = json().fromJson(GameInfo::class.java, json().toJson(review.savedGame))
                        if (review.resetAll) restored.quickTweaks = null
                        else review.issues.keys.forEach { key ->
                            restored.quickTweaks?.units?.remove(key)
                            restored.quickTweaks?.eventRules?.remove(key.removePrefix("EventRule/"))
                            if (key.startsWith("OriginalAbilities/")) restored.quickTweaks?.originalAbilities?.remove(key.removePrefix("OriginalAbilities/"))
                            if (key.startsWith("TestMode/")) restored.quickTweaks?.testMode = null
                            if (key.startsWith("CitySettings/")) restored.quickTweaks?.citySettings?.remove(key.removePrefix("CitySettings/"))
                            if (key.startsWith("Deployment/")) restored.quickTweaks?.deployment = null
                            if (key.startsWith("NavalSlot/")) restored.quickTweaks?.navalSlot = null
                            if (key.startsWith("Garrison/")) restored.quickTweaks?.garrison = null
                            if (key.startsWith("WaterAccess/")) restored.quickTweaks?.waterAccess = null
                            restored.quickTweaks?.accessRules?.remove(key.removePrefix("AccessRule/"))
                            restored.quickTweaks?.abilityRules?.remove(key.removePrefix("AbilityRule/"))
                            restored.quickTweaks?.let { com.unciv.quicktweaks.batch1.TileRules.removeReviewIssue(it, key) }
                        }
                        restored.setTransients()
                        val retention = com.unciv.quicktweaks.storage.QuickTweaksSaveRetention
                        val folder = retention.saveFolder(screen.game.files)
                        val names = retention.reserveNames(screen.game.files, screen.game.settings,
                            restored.getCurrentPlayerCivilization().civName, restored.turns, includeBackup = false)
                        val save = folder.child(names.edited)
                        QuickTweaksController.writeNewSave(save, UncivFiles.gameInfoToString(restored))
                        screen.game.loadGame(restored, callFromLoadScreen = true)
                        retention.prune(folder, screen.game.settings, setOf(save.name()))
                    } catch (ex: Exception) {
                        withGLContext {
                            busy = false
                            cancel.isDisabled = false
                            reset.isDisabled = false
                            message.setText(ex.message ?: "Could not load the game.")
                            pack()
                        }
                    }
                }
        }.actor
    }

    override fun close() {
        if (!busy) super.close()
    }
}
