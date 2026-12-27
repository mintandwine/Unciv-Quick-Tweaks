package com.unciv.logic

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.testing.BaseTestRunner
import com.unciv.ui.components.extensions.equalizeColumns
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksMenuCrashTests {
    private fun row(vararg widths: Float) = Table().apply {
        for (width in widths) add(Actor()).width(width).height(10f)
        row()
    }
    private fun assertWidths(table: Table, vararg widths: Float) {
        table.pack()
        assertEquals(widths.size, table.columns)
        widths.forEachIndexed { index, width -> assertEquals(width, table.getColumnWidth(index), 0.01f) }
    }
    @Test fun `overview header and totals align when details are empty before first city`() {
        val header = row(10f, 20f, 30f)
        val details = Table()
        val totals = row(30f, 10f, 15f)
        equalizeColumns(details, header, totals)
        assertEquals(0, details.columns)
        assertWidths(header, 30f, 20f, 30f)
        assertWidths(totals, 30f, 20f, 30f)
    }
    @Test fun `different column counts are treated as zero width for absent columns`() {
        val header = row(10f, 20f, 30f)
        val shorter = row(50f)
        val totals = row(15f, 40f)
        equalizeColumns(header, shorter, totals)
        assertWidths(header, 50f, 40f, 30f)
        assertWidths(shorter, 50f)
        assertWidths(totals, 50f, 40f)
    }
    @Test fun `all empty or a single populated table require no adjustment`() {
        equalizeColumns()
        equalizeColumns(Table(), Table())
        val header = row(20f, 30f)
        equalizeColumns(Table(), header, Table())
        assertWidths(header, 20f, 30f)
    }
}
