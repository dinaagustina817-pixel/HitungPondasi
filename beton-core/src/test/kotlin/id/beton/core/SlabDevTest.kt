package id.beton.core

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SlabDevTest {
    @Test fun pelatDuaArah() {
        val r = SlabCalculator.calculate(SlabInput())
        println(r.report.toPlainText())
        // qu = 1.2(0.12·24 + 1.5) + 1.6·2.5 = 9.256
        assertEquals(9.256, r.qu, 1e-9)
        assertTrue(r.allOk)
    }

    @Test fun panjangPenyaluran() {
        val r = DevelopmentCalculator.calculate(DevelopmentInput(m = Materials(fc = 25.0, fy = 420.0), db = 16.0, cover = 40.0, spacing = 100.0))
        // cb = min(48, 50) = 48; (cb)/db = 3 → 2.5; ld = 420·0.8/(1.1·5·2.5)·16 = 390.98
        assertEquals(420 * 0.8 / (1.1 * sqrt(25.0) * 2.5) * 16, r.ld, 1e-6)
        assertEquals(0.24 * 420 / 5 * 16, r.ldh, 1e-6)
        assertEquals(1.3 * r.ld, r.lapTension, 1e-6)
        assertEquals(0.071 * 420 * 16, r.lapCompression, 1e-6)
    }
}
