package com.unciv.quicktweaks.comfort

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.Skin
import com.badlogic.gdx.scenes.scene2d.utils.FocusListener

/** An open dropdown owns the wheel until it closes; outer hover panes cannot steal it. */
class FocusedSelectBox<T>(skin: Skin) : SelectBox<T>(skin) {
    init {
        scrollPane.addListener(object : FocusListener() {
            override fun scrollFocusChanged(event: FocusEvent, actor: Actor?, focused: Boolean) {
                // Native hide() disables the list before restoring the previous scroll focus.
                if (!focused && list.isTouchable && scrollPane.stage != null) event.cancel()
            }
        })
    }
}