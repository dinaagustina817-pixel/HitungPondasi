package id.beton.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ColumnTest {
    @Test fun tekanMurniDanTarikMurni() {
        val i = ColumnInput(nb = 4, nh = 4, db = 19.0)
        val ast = 12 * Mat.barArea(19.0)
        val sa = ColumnCalculator.analysis(i, true)
        assertEquals(0.85 * 30 * (250000 - ast) + 420 * ast, sa.p0, 1e-6)
        val d = sa.diagram()
        assertEquals(-420 * ast / 1e3, d.last().pn, 1e-6)
        // titik balance: εt = εy
        val b = sa.balanced()
        assertEquals(420.0 / 200000, b.epsT, 1e-9)
    }

    @Test fun kolomSrpmk() {
        val r = ColumnCalculator.calculate(ColumnInput(sumMnb = 300.0))
        println(r.report.toPlainText())
        assertTrue(r.loads.all { it.ratio > 0 && it.ratio < 1 })
    }

    @Test fun kolomLingkaranSpiral() {
        val r = ColumnCalculator.calculate(ColumnInput(circular = true, spiral = true, b = 500.0, nCircle = 8, db = 19.0))
        println(r.report.toPlainText())
        assertTrue(r.loads.isNotEmpty())
    }
}
