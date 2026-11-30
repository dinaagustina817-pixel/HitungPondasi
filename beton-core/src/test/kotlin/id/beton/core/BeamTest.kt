package id.beton.core

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeamTest {
    /** Hitungan tangan: balok 300×500, 4D16 tarik tunggal, fc' 25, fy 420. */
    @Test fun lenturTulanganTunggal() {
        val m = Materials(fc = 25.0, fy = 420.0)
        val asT = 4 * Mat.barArea(16.0)
        val d = 500 - 40 - 10 - 8.0
        val sa = SectionAnalysis(Shape.Rect(300.0, 500.0), listOf(SteelLayer(d, asT)), m)
        val s = sa.pureBending()
        val a = asT * 420 / (0.85 * 25 * 300)
        val mnHand = asT * 420 * (d - a / 2) / 1e6 // momen thd. pusat tulangan = thd. tengah karena P = 0
        assertEquals(a, s.a, 1e-3)
        assertEquals(mnHand, s.mn / 1e6, 1e-3)
        assertEquals(0.9, s.phi, 1e-9)
    }

    @Test fun balokSrpmk() {
        val r = BeamCalculator.calculate(BeamInput())
        println(r.report.toPlainText())
        assertTrue(r.negSupport.state.phiMn / 1e6 >= 120.0)
        assertTrue(r.posSupport.state.mn >= 0.5 * r.negSupport.state.mn)
        assertTrue(r.allOk)
    }

    @Test fun lenturRangkapKompatibilitas() {
        // tulangan tekan belum leleh: periksa keseimbangan gaya Pn ≈ 0
        val m = Materials(fc = 30.0, fy = 420.0)
        val sa = SectionAnalysis(Shape.Rect(300.0, 500.0),
            listOf(SteelLayer(440.0, 6 * Mat.barArea(19.0)), SteelLayer(60.0, 2 * Mat.barArea(19.0))), m)
        val s = sa.pureBending()
        assertEquals(0.0, s.pn, 1.0)
        assertTrue(s.c > 0 && sqrt(s.c) > 0)
    }
}
