package id.beton.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LoadTest {
    @Test fun koefisienSitus() {
        val sd = doubleArrayOf(1.6, 1.4, 1.2, 1.1, 1.0, 1.0)
        assertEquals(1.2, LoadCalculator.interp(doubleArrayOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5), sd, 0.75), 1e-12)
        assertEquals(1.3, LoadCalculator.interp(doubleArrayOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5), sd, 0.625), 1e-12)
        assertEquals(SiteClass.SD, LoadCalculator.siteClass(25.0))
        assertEquals('D', LoadCalculator.sdc(0.6, 0.3, 2, 0.4))
    }

    @Test fun gedungEmpatLantai() {
        val r = LoadCalculator.calculate(LoadInput(position = ColumnPosition.CORNER))
        println(r.report.toPlainText())
        // Ss 0.8 SD → Fa = 1.18; SDS = 2/3·0.944
        assertEquals(2.0 / 3 * 1.18 * 0.8, r.sds, 1e-9)
        assertTrue(r.baseShear > 0 && r.combos.size == 10)
    }
}
