package com.unciv.ui.screens.civilopediascreen

import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksRules
import com.unciv.logic.UncivShowableException
import com.unciv.logic.files.UncivFiles
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.storage.QuickTweaksSaveRetention
import com.unciv.ui.popups.ToastPopup
import com.unciv.utils.withGLContext
import com.unciv.utils.withThreadPoolContext
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Owns the edit transaction, including guards which cannot be bypassed by another UI entry. */
object QuickTweaksController {
    private var applying = false

    fun unavailableReason(game: UncivGame, ruleset: Ruleset): String? {
        val info = game.gameInfo ?: return "Open a single-player game first."
        val world = game.worldScreen ?: return "Open a single-player game first."
        return when {
            info.ruleset !== ruleset -> "This is a ruleset preview, not the current game."
            info.gameParameters.isOnlineMultiplayer || info.civilizations.count { it.isHuman() } != 1 ->
                "Quick Tweaks is available in single-player games only."
            applying || !world.canChangeState || world.waitingForAutosave ||
                world.isNextTurnUpdateRunning() || world.autoPlay.isAutoPlaying() ->
                "Wait for your turn and stop autoplay before editing."
            else -> null
        }
    }

    /** Write to a new, distinct save; never overwrite the player's original save. */
    fun writeNewSave(file: FileHandle, contents: String) {
        check(!file.exists()) { "A save already exists with this name; it was not replaced." }
        val temporary = file.sibling(".${file.name()}.tmp")
        try {
            temporary.writeString(contents, false, "UTF-8")
            try {
                Files.move(temporary.file().toPath(), file.file().toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.file().toPath(), file.file().toPath())
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    suspend fun apply(game: UncivGame, expected: GameInfo, tweaks: QuickTweaks, unitName: String,
                      category: CivilopediaCategories = CivilopediaCategories.Unit, returnToMenu: Boolean = false, candidateEdit: ((GameInfo) -> Unit)? = null, onApplied: com.unciv.quicktweaks.navigation.QuickTweaksReturn? = null) {
        val originalWorld = game.worldScreen
        val snapshot = withGLContext {
            if (game.gameInfo !== expected) throw UncivShowableException("The current game changed. Reopen the editor.")
            unavailableReason(game, expected.ruleset)?.let { throw UncivShowableException(it) }
            val text = json().toJson(expected)
            applying = true
            originalWorld!!.isPlayersTurn = false
            text
        }
        var switching = false
        var createdSaves = emptySet<String>()
        try {
            val candidate = withThreadPoolContext {
                val candidate = QuickTweaksRules.candidate(snapshot, tweaks)
                candidateEdit?.invoke(candidate)
                val folder = QuickTweaksSaveRetention.saveFolder(game.files)
                val names = QuickTweaksSaveRetention.reserveNames(game.files, game.settings,
                    expected.getCurrentPlayerCivilization().civName, expected.turns)
                // The recovery snapshot also contains actions since the last ordinary save.
                val recoveryName = names.recovery
                val editedName = names.edited
                writeNewSave(folder.child(recoveryName), snapshot)
                writeNewSave(folder.child(editedName), UncivFiles.gameInfoToString(candidate))
                createdSaves = setOf(recoveryName, editedName)
                candidate
            }
            switching = true
            game.loadGame(candidate)
            // Prune only after successful load, protecting both newly written files.
            try {
                withThreadPoolContext {
                    QuickTweaksSaveRetention.prune(QuickTweaksSaveRetention.saveFolder(game.files), game.settings, createdSaves)
                }
            } catch (ex: Exception) {
                withGLContext { game.getScreen()?.let { ToastPopup("Edits applied, but automatic save cleanup failed: " + ex.message, it) } }
            }
            withGLContext {
                // The new entry computes button availability during construction.
                applying = false
                if (onApplied != null) onApplied(game.worldScreen!!,candidate)
                else if (returnToMenu) com.unciv.quicktweaks.navigation.QuickTweaksHomePopup(game.worldScreen!!).open()
                else game.pushScreen { CivilopediaScreen(candidate.ruleset, category, unitName) }
            }
        } catch (ex: Exception) {
            if (switching) {
                // loadGame can dispose old screens. Reconstruct rather than reusing disposed UI.
                val restored = withThreadPoolContext { UncivFiles.gameInfoFromString(snapshot) }
                game.loadGame(restored)
                withGLContext {
                    game.getScreen()?.let { ToastPopup("Could not apply tweaks. Your previous game was restored.", it) }
                }
            }
            throw ex
        } finally {
            withGLContext {
                if (game.worldScreen === originalWorld) originalWorld?.isPlayersTurn = true
                applying = false
            }
        }
    }
}
