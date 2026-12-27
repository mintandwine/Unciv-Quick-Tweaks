package com.unciv.quicktweaks.navigation

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.InputListener
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.popups.Popup
import com.unciv.ui.screens.basescreen.BaseScreen

typealias QuickTweaksReturn = (BaseScreen, com.unciv.logic.GameInfo) -> Unit

/** Local navigation and deliberate dismissal for every Quick Tweaks panel. */
open class QuickTweaksNavigationPopup(screen: BaseScreen, showBack: Boolean = true) : Popup(screen) {
    /** Session-only route; never stores live GameInfo in saves or presets. */
    var previous: QuickTweaksReturn? = null
    protected open fun canNavigateBack() = true

    fun navigateTo(next: QuickTweaksNavigationPopup,
                   rebuild: (BaseScreen, com.unciv.logic.GameInfo) -> QuickTweaksNavigationPopup) {
        val older = previous
        next.previous = { target, current -> rebuild(target,current).also { it.previous=older }.open() }
        close()
        next.open()
    }

    init {
        // addCloseButton enables native click-behind dismissal, so apply this when shown.
        // A click used to reactivate the game must not discard an unfinished editor.
        showListeners.add { clickBehindToClose = false }
        // Native popups wrap their content in another scroll pane. After its hover
        // listeners run, keep wheel focus on the innermost scrollable pane under the mouse.
        addListener(object : InputListener() {
            override fun enter(event: InputEvent, x: Float, y: Float, pointer: Int, fromActor: Actor?) {
                if (pointer != -1) return
                val pane = generateSequence(event.target) { it.parent }.filterIsInstance<ScrollPane>()
                    .firstOrNull { it.maxY > 0f || it.maxX > 0f }
                if (pane != null) event.stage.scrollFocus = pane
            }
        })
        if (showBack && screen.game.worldScreen != null) {
            addButton("Back to previous") {
                if (canNavigateBack()) {
                    val destination=previous
                    close()
                    screen.game.gameInfo?.let { destination?.invoke(screen,it) }
                }
            }.apply { actor.name="QuickTweaks-BackPrevious" }
            addButton("Back to Quick Tweaks") {
                if (canNavigateBack()) showHome(screen)
            }.apply { actor.name = "QuickTweaks-BackHome"; row() }
        }
    }

    companion object {
        fun hasHome(screen: BaseScreen) = screen.game.worldScreen?.stage?.actors?.any { it is QuickTweaksHomePopup } == true
        fun showHome(screen: BaseScreen, query: String = "") {
            val game = screen.game
            val world = game.worldScreen ?: return
            for (owner in listOf(screen, world).distinct())
                owner.stage.actors.filterIsInstance<QuickTweaksNavigationPopup>().toList().forEach { it.close() }
            if (game.getScreen() !== world) game.resetToWorldScreen()
            QuickTweaksHomePopup(world, query).open()
        }
    }
}