package com.unciv.quicktweaks.comfort

import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.scenes.scene2d.ui.TextField
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.unciv.UncivGame

/** Display preference only. Native editing, selection and focus behavior remain intact. */
open class CursorTextField(text: String, style: TextFieldStyle) : TextField(text, style) {
    private fun blinkEnabled() = !UncivGame.isCurrentInitialized() || UncivGame.Current.settings.blinkTypingCursor

    override fun drawCursor(cursorPatch: Drawable, batch: Batch, font: BitmapFont, x: Float, y: Float) {
        if (blinkEnabled()) super.drawCursor(cursorPatch, batch, font, x, y)
    }

    override fun draw(batch: Batch, parentAlpha: Float) {
        super.draw(batch, parentAlpha)
        // Native layout has calculated cursor offsets even for an empty focused field.
        // Draw once every frame while focused, independent of the native blink phase.
        if (blinkEnabled() || !hasKeyboardFocus() || isDisabled) return
        val patch = style.cursor ?: return
        val background = backgroundDrawable
        super.drawCursor(patch, batch, style.font, x + (background?.leftWidth ?: 0f), y + getTextY(style.font, background))
    }
}