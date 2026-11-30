package id.beton.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class SupportType(val label: String, val ratio: Double) {
    SIMPLE("Tertumpu sederhana", 16.0),
    ONE_END("Satu ujung menerus", 18.5),
    BOTH_ENDS("Kedua ujung menerus", 21.0),
    CANTILEVER("Kantilever", 8.0),
}

/** Data balok persegi. Panjang mm (kecuali ln dalam m), gaya kN, momen kNm. */
data class BeamInput(
    val project: ProjectInfo = ProjectInfo(),
    val system: FrameSystem = FrameSystem.SRPMK,
    val m: Materials = Materials(),
    val b: Double = 300.0,
    val h: Double = 500.0,
    val cover: Double = 40.0,
    val dStirrup: Double = 10.0,
    val db: Double = 16.0,
    val legs: Int = 2,
    val ln: Double = 5.0,                 // bentang bersih, m
    val support: SupportType = SupportType.BOTH_ENDS,
    val muNegSupport: Double = 120.0,
    val muPosSupport: Double = 60.0,
    val muPosField: Double = 80.0,
    val muNegField: Double = 0.0,
    val vuSupport: Double = 120.0,
    val vuField: Double = 70.0,
    val wu: Double = 20.0,                // beban gravitasi terfaktor 1.2D + 1.0L, kN/m (untuk Ve)
    val tu: Double = 0.0,                 // momen torsi terfaktor, kNm
    // Jumlah tulangan pilihan pengguna (null = otomatis)
    val nTopSupport: Int? = null,
    val nBotSupport: Int? = null,
    val nTopField: Int? = null,
    val nBotField: Int? = null,
    // Jarak sengkang pilihan pengguna (null = otomatis), mm
    val sSupport: Double? = null,
    val sField: Double? = null,
)

data class BeamFlex(val nTension: Int, val nCompression: Int, val d: Double, val state: SectionState, val asT: Double, val asC: Double)

data class BeamResult(
    val input: BeamInput,
    val topSupport: Int, val botSupport: Int, val topField: Int, val botField: Int,
    val negSupport: BeamFlex, val posSupport: BeamFlex, val posField: BeamFlex, val negField: BeamFlex,
    val sSupport: Double, val sField: Double,
    val ve: Double,
    val report: Report,
) {
    val allOk get() = report.allOk
}

object BeamCalculator {

    private class Geo(val i: BeamInput) {
        val sc = max(25.0, i.db)                                   // spasi bersih antar tulangan
        val edge = i.cover + i.dStirrup + i.db / 2
        val perLayer = max(2, floor((i.b - 2 * i.cover - 2 * i.dStirrup + sc) / (i.db + sc)).toInt())

        /** Lapis tulangan diukur dari muka terdekat. */
        fun faceLayers(n: Int): List<Pair<Double, Double>> {
            val out = mutableListOf<Pair<Double, Double>>()
            var left = n; var k = 0
            while (left > 0) {
                val nn = min(left, perLayer)
                out += (edge + k * (i.db + sc)) to nn * Mat.barArea(i.db)
                left -= nn; k++
            }
            return out
        }

        fun centroid(n: Int): Double {
            val l = faceLayers(n)
            return l.sumOf { it.first * it.second } / l.sumOf { it.second }
        }

        /** Analisis lentur dengan [nT] tulangan tarik dan [nC] tulangan tekan. */
        fun analysis(nT: Int, nC: Int, fyFactor: Double = 1.0): SectionAnalysis {
            val layers = faceLayers(nT).map { SteelLayer(i.h - it.first, it.second) } +
                faceLayers(nC).map { SteelLayer(it.first, it.second) }
            return SectionAnalysis(Shape.Rect(i.b, i.h), layers, i.m, fyFactor = fyFactor)
        }

        fun flex(nT: Int, nC: Int): BeamFlex {
            val st = analysis(nT, nC).pureBending()
            return BeamFlex(nT, nC, i.h - centroid(nT), st, nT * Mat.barArea(i.db), nC * Mat.barArea(i.db))
        }

        fun mpr(nT: Int, nC: Int): Double = analysis(nT, nC, 1.25).pureBending().mn / 1e6
    }

    /** Jumlah tulangan tarik minimum yang memenuhi φMn ≥ Mu, Mn ≥ mnMin, As ≥ As,min. */
    private fun designBars(g: Geo, mu: Double, nC: Int, mnMin: Double = 0.0): Int {
        val i = g.i
        val d0 = i.h - g.edge
        val asMin = max(0.25 * sqrt(i.m.fc) / i.m.fy, 1.4 / i.m.fy) * i.b * d0
        var n = Mat.nBars(asMin, i.db)
        while (n < 60) {
            val f = g.flex(n, nC)
            val asMinN = max(0.25 * sqrt(i.m.fc) / i.m.fy, 1.4 / i.m.fy) * i.b * f.d
            if (f.state.phiMn / 1e6 >= abs(mu) && f.state.mn / 1e6 >= mnMin && f.asT >= asMinN) return n
            n++
        }
        return n
    }

    fun calculate(i: BeamInput): BeamResult {
        val g = Geo(i)
        val sys = i.system
        val ratioFace = when (sys) { FrameSystem.SRPMK -> 0.5; FrameSystem.SRPMM -> 1.0 / 3; FrameSystem.SRPMB -> 0.0 }
        val ratioAny = when (sys) { FrameSystem.SRPMK -> 0.25; FrameSystem.SRPMM -> 0.2; FrameSystem.SRPMB -> 0.0 }

        // --- Penentuan jumlah tulangan ---
        var top = i.nTopSupport ?: designBars(g, i.muNegSupport, 2)
        var bot = i.nBotSupport ?: 2
        if (i.nBotSupport == null) {
            repeat(5) {
                val mnNeg = g.flex(top, bot).state.mn / 1e6
                bot = designBars(g, i.muPosSupport, top, ratioFace * mnNeg)
                if (i.nTopSupport == null) top = designBars(g, i.muNegSupport, bot)
            }
        }
        val mnNegS = g.flex(top, bot).state.mn / 1e6
        val mnPosS = g.flex(bot, top).state.mn / 1e6
        val mnMaxFace = max(mnNegS, mnPosS)
        var topF = i.nTopField ?: 2
        var botF = i.nBotField ?: 2
        repeat(3) {
            if (i.nBotField == null) botF = designBars(g, i.muPosField, topF, ratioAny * mnMaxFace)
            if (i.nTopField == null) topF = designBars(g, i.muNegField, botF, ratioAny * mnMaxFace)
        }

        val negS = g.flex(top, bot)
        val posS = g.flex(bot, top)
        val posF = g.flex(botF, topF)
        val negF = g.flex(topF, botF)

        val rb = ReportBuilder("Perhitungan Balok Beton Bertulang ${sys.label}", i.project)
        val ok = mutableListOf<Boolean>()
        val d = i.h - g.centroid(max(top, bot))

        rb.section("1. Data Perencanaan") {
            text("Sistem struktur", "", sys.full)
            text("Acuan", "", "SNI 2847:2019")
            materials(i.m)
            value("Lebar balok", "b", i.b, "mm", 0)
            value("Tinggi balok", "h", i.h, "mm", 0)
            value("Selimut beton", "cc", i.cover, "mm", 0)
            value("Diameter sengkang", "Øs", i.dStirrup, "mm", 0)
            value("Diameter tulangan longitudinal", "D", i.db, "mm", 0)
            value("Jumlah kaki sengkang", "nk", i.legs.toDouble(), "", 0)
            value("Bentang bersih", "ln", i.ln, "m")
            value("Spasi bersih minimum antar tulangan", "sc = maks(25, D)", g.sc, "mm", 0)
            value("Jumlah tulangan maksimum per lapis", "n = (b − 2cc − 2Øs + sc)/(D + sc)", g.perLayer.toDouble(), "batang", 0)
            note("Gaya dalam terfaktor (hasil analisis struktur):")
            table(listOf("Lokasi", "Mu⁻ (kNm)", "Mu⁺ (kNm)", "Vu (kN)"), listOf(
                listOf("Tumpuan", fmt(i.muNegSupport), fmt(i.muPosSupport), fmt(i.vuSupport)),
                listOf("Lapangan", fmt(i.muNegField), fmt(i.muPosField), fmt(i.vuField)),
            ))
            value("Momen torsi terfaktor", "Tu", i.tu, "kNm")
            value("Beban gravitasi terfaktor (1.2D + 1.0L)", "wu", i.wu, "kN/m")
        }

        rb.section("2. Persyaratan Dimensi") {
            val hMin = i.ln * 1000 / i.support.ratio * (0.4 + i.m.fy / 700)
            text("Kondisi tumpuan", "", i.support.label)
            value("Tinggi minimum tanpa hitungan lendutan (Tabel 9.3.1.1)", "hmin = ln/${fmt(i.support.ratio, 1)} · (0.4 + fy/700)", hMin, "mm", 0)
            check("Kontrol tinggi balok", i.h, "≥", hMin, i.h >= hMin, "mm", okText = "OK", ngText = "HITUNG LENDUTAN", digits = 0)
            value("Tinggi efektif (perkiraan)", "d", d, "mm", 0)
            if (sys == FrameSystem.SRPMK) {
                ok += check("Bentang bersih ln ≥ 4d (Ps. 18.6.2.1a)", i.ln * 1000, "≥", 4 * d, i.ln * 1000 >= 4 * d, "mm", digits = 0)
                val bMin = min(0.3 * i.h, 250.0)
                ok += check("Lebar bw ≥ min(0.3h; 250) (Ps. 18.6.2.1b)", i.b, "≥", bMin, i.b >= bMin, "mm", digits = 0)
            }
        }

        fun SectionBuilder.flex(title: String, mu: Double, f: BeamFlex, tensionFace: String, user: Int?) {
            note(title)
            val dEst = i.h - g.edge
            val phi = 0.9
            val rn = value("", "Rn = |Mu|·10⁶/(φ·b·d²), d ≈ h − cc − Øs − D/2 = ${fmt(dEst, 0)} mm", abs(mu) * 1e6 / (phi * i.b * dEst * dEst), "MPa", 4)
            val inner = 1 - 2 * rn / (0.85 * i.m.fc)
            val rho = if (inner > 0) 0.85 * i.m.fc / i.m.fy * (1 - sqrt(inner)) else Double.NaN
            value("Rasio tulangan perlu", "ρ = 0.85fc'/fy·[1 − √(1 − 2Rn/(0.85fc'))]", rho, "", 5)
            val asMin = max(0.25 * sqrt(i.m.fc) / i.m.fy, 1.4 / i.m.fy) * i.b * f.d
            value("Luas tulangan perlu", "As,perlu = ρ·b·d", rho * i.b * dEst, "mm²", 0)
            value("Luas tulangan minimum (Ps. 9.6.1.2)", "As,min = maks(0.25√fc'/fy; 1.4/fy)·b·d", asMin, "mm²", 0)
            text("Tulangan tarik ($tensionFace)", if (user == null) "otomatis" else "input", "${f.nTension} D${fmt(i.db, 0)}")
            text("Tulangan tekan", "", "${f.nCompression} D${fmt(i.db, 0)}")
            value("Luas tulangan tarik", "As", f.asT, "mm²", 0)
            value("Luas tulangan tekan", "As'", f.asC, "mm²", 0)
            value("Tinggi efektif", "d", f.d, "mm", 0)
            value("Garis netral (keseimbangan gaya, kompatibilitas regangan)", "c", f.state.c, "mm", 1)
            value("Tinggi blok tekan", "a = β1·c", f.state.a, "mm", 1)
            value("Regangan tulangan tarik terluar", "εt = 0.003·(dt − c)/c", f.state.epsT, "", 5)
            text("Kondisi penampang", "", Mat.phiState(f.state.epsT, i.m.epsY))
            value("Faktor reduksi", "φ", f.state.phi, "", 3)
            value("Kuat lentur nominal", "Mn", f.state.mn / 1e6, "kNm")
            val phiMn = value("Kuat lentur rencana", "φMn", f.state.phiMn / 1e6, "kNm")
            ok += check("Kontrol kuat lentur", abs(mu), "≤", phiMn, abs(mu) <= phiMn + 1e-9, "kNm")
            ok += check("Kontrol As ≥ As,min", f.asT, "≥", asMin, f.asT >= asMin - 1e-9, "mm²", digits = 0)
            ok += check("Kontrol daktilitas εt ≥ 0.004 (Ps. 9.3.3.1)", f.state.epsT, "≥", 0.004, f.state.epsT >= 0.004, digits = 4)
            if (sys == FrameSystem.SRPMK) {
                val rhoA = f.asT / (i.b * f.d)
                ok += check("Kontrol ρ ≤ 0.025 (Ps. 18.6.3.1)", rhoA, "≤", 0.025, rhoA <= 0.025, digits = 4)
            }
        }

        rb.section("3. Tulangan Lentur Daerah Tumpuan") {
            flex("a) Momen negatif tumpuan, Mu⁻ = ${fmt(i.muNegSupport)} kNm", i.muNegSupport, negS, "atas", i.nTopSupport)
            flex("b) Momen positif tumpuan, Mu⁺ = ${fmt(i.muPosSupport)} kNm", i.muPosSupport, posS, "bawah", i.nBotSupport)
        }
        rb.section("4. Tulangan Lentur Daerah Lapangan") {
            flex("a) Momen positif lapangan, Mu⁺ = ${fmt(i.muPosField)} kNm", i.muPosField, posF, "bawah", i.nBotField)
            flex("b) Momen negatif lapangan, Mu⁻ = ${fmt(i.muNegField)} kNm", i.muNegField, negF, "atas", i.nTopField)
        }

        if (sys != FrameSystem.SRPMB) rb.section("5. Persyaratan Tulangan Longitudinal ${sys.label}") {
            val ps = if (sys == FrameSystem.SRPMK) "18.6.3.2" else "18.4.2.2"
            val lf = if (sys == FrameSystem.SRPMK) "1/2" else "1/3"
            val la = if (sys == FrameSystem.SRPMK) "1/4" else "1/5"
            value("Mn⁻ tumpuan", "Mn⁻", mnNegS, "kNm")
            value("Mn⁺ tumpuan", "Mn⁺", mnPosS, "kNm")
            ok += check("Mn⁺ di muka joint ≥ $lf·Mn⁻ (Ps. $ps)", mnPosS, "≥", ratioFace * mnNegS, mnPosS >= ratioFace * mnNegS - 1e-6, "kNm")
            val mnMinAny = ratioAny * mnMaxFace
            for ((lbl, v) in listOf("Mn⁺ lapangan" to posF.state.mn / 1e6, "Mn⁻ lapangan" to negF.state.mn / 1e6)) {
                ok += check("$lbl ≥ $la·Mn maks di muka joint", v, "≥", mnMinAny, v >= mnMinAny - 1e-6, "kNm")
            }
            if (sys == FrameSystem.SRPMK) {
                val nMin = minOf(top, bot, topF, botF)
                ok += check("Minimal 2 batang menerus atas & bawah", nMin.toDouble(), "≥", 2.0, nMin >= 2, "batang", digits = 0)
            }
        }

        // --- Torsi ---
        val bw = i.b
        val acp = i.b * i.h
        val pcp = 2 * (i.b + i.h)
        val x1 = i.b - 2 * i.cover - i.dStirrup
        val y1 = i.h - 2 * i.cover - i.dStirrup
        val aoh = x1 * y1
        val ao = 0.85 * aoh
        val ph = 2 * (x1 + y1)
        val sqfc = sqrt(i.m.fc)
        var atS = 0.0
        var torsionNeeded = false
        rb.section("6. Torsi") {
            value("Luas penampang bruto", "Acp = b·h", acp, "mm²", 0)
            value("Keliling penampang", "pcp = 2(b + h)", pcp, "mm", 0)
            val tth = value("Momen torsi ambang (Ps. 22.7.4.1)", "Tth = 0.083λ√fc'·Acp²/pcp", 0.083 * i.m.lambda * sqfc * acp * acp / pcp / 1e6, "kNm", 3)
            val phiTth = value("", "φTth (φ = 0.75)", 0.75 * tth, "kNm", 3)
            torsionNeeded = i.tu > phiTth
            if (!torsionNeeded) {
                check("Tu ≤ φTth → pengaruh torsi diabaikan", i.tu, "≤", phiTth, true, "kNm", okText = "TORSI DIABAIKAN", digits = 3)
            } else {
                note("Tu > φTth → tulangan torsi diperlukan (torsi keseimbangan, θ = 45°).")
                value("Luas yang dibatasi sengkang", "Aoh = x1·y1 = ${fmt(x1, 0)}·${fmt(y1, 0)}", aoh, "mm²", 0)
                value("", "Ao = 0.85·Aoh", ao, "mm²", 0)
                value("Keliling sengkang", "ph = 2(x1 + y1)", ph, "mm", 0)
                val vuMax = max(i.vuSupport, i.vuField)
                val lhs = sqrt((vuMax * 1e3 / (bw * d)).let { it * it } + (i.tu * 1e6 * ph / (1.7 * aoh * aoh)).let { it * it })
                val rhs = 0.75 * (0.17 * i.m.lambda * sqfc + 0.66 * sqfc)
                ok += check("Kecukupan penampang (Ps. 22.7.7.1): √[(Vu/bw·d)² + (Tu·ph/1.7Aoh²)²] ≤ φ(Vc/bw·d + 0.66√fc')", lhs, "≤", rhs, lhs <= rhs, "MPa", digits = 3)
                atS = value("Tulangan torsi transversal (per kaki)", "At/s = Tu/(φ·2·Ao·fyt)", i.tu * 1e6 / (0.75 * 2 * ao * i.m.fyt), "mm²/mm", 4)
                val al = value("Tulangan torsi longitudinal", "Al = (At/s)·ph·(fyt/fy)", atS * ph * i.m.fyt / i.m.fy, "mm²", 0)
                val alMin = value("Al minimum", "Al,min = 0.42√fc'·Acp/fy − maks(At/s; 0.175bw/fyt)·ph·fyt/fy",
                    0.42 * sqfc * acp / i.m.fy - max(atS, 0.175 * bw / i.m.fyt) * ph * i.m.fyt / i.m.fy, "mm²", 0)
                val alUse = max(al, alMin)
                val nSide = Mat.nBars(alUse / 3, i.db, 1)
                note("Al = ${fmt(alUse, 0)} mm² dibagi merata di keliling: ±1/3 ditambahkan ke tulangan atas, 1/3 ke bawah, 1/3 tulangan samping.")
                text("Tulangan samping (badan), tiap sisi", "", "${(nSide + 1) / 2} D${fmt(i.db, 0)}")
                value("Jarak sengkang maksimum akibat torsi", "s ≤ min(ph/8; 300)", min(ph / 8, 300.0), "mm", 0)
            }
        }

        // --- Geser ---
        val av = i.legs * Mat.barArea(i.dStirrup)
        val supF = g.flex(top, bot); val supP = g.flex(bot, top)
        val mprNeg = g.mpr(top, bot); val mprPos = g.mpr(bot, top)
        val mnNeg = supF.state.mn / 1e6; val mnPos = supP.state.mn / 1e6
        val vg = i.wu * i.ln / 2
        val veSeis = when (sys) {
            FrameSystem.SRPMK -> (mprNeg + mprPos) / i.ln
            FrameSystem.SRPMM -> (mnNeg + mnPos) / i.ln
            FrameSystem.SRPMB -> 0.0
        }
        val ve = veSeis + vg
        val lo = 2 * i.h

        fun SectionBuilder.shear(vuIn: Double, hinge: Boolean, sUser: Double?): Double {
            var vu = vuIn
            var vcZero = false
            if (sys != FrameSystem.SRPMB) {
                val veZone = if (hinge) ve else max(0.0, ve - i.wu * lo / 1000)
                if (!hinge) value("Gaya geser rencana di ujung daerah sendi plastis", "Ve,2h = Ve − wu·2h", veZone, "kN")
                vu = value("Gaya geser rencana", "Vu = maks(Vu analisis; Ve)", max(vuIn, veZone), "kN")
                if (sys == FrameSystem.SRPMK && hinge) {
                    vcZero = veSeis >= 0.5 * ve
                    check("Geser akibat gempa ≥ 0.5·Ve → Vc = 0 (Ps. 18.6.5.2)", veSeis, if (vcZero) "≥" else "<", 0.5 * ve, true, "kN",
                        okText = if (vcZero) "Vc = 0" else "Vc DIPERHITUNGKAN")
                }
            } else value("Gaya geser rencana", "Vu", vu, "kN")
            val vc = if (vcZero) value("Kuat geser beton", "Vc = 0", 0.0, "kN")
            else value("Kuat geser beton (Ps. 22.5.5.1)", "Vc = 0.17λ√fc'·bw·d", 0.17 * i.m.lambda * sqfc * bw * d / 1e3, "kN")
            val phi = 0.75
            val vs = value("Kuat geser perlu tulangan", "Vs = Vu/φ − Vc", max(0.0, vu / phi - vc), "kN")
            val vsMax = 0.66 * sqfc * bw * d / 1e3
            ok += check("Kontrol dimensi Vs ≤ 0.66√fc'·bw·d (Ps. 22.5.1.2)", vs, "≤", vsMax, vs <= vsMax, "kN")
            value("Luas sengkang", "Av = nk·π/4·Øs²", av, "mm²", 1)
            val avsReq = value("", "Av/s perlu = Vs/(fyt·d)", vs * 1e3 / (i.m.fyt * d), "mm²/mm", 4)
            val needMin = hinge && sys == FrameSystem.SRPMK || vu > 0.5 * phi * vc
            val avsMin = if (needMin) value("Tulangan geser minimum (Ps. 9.6.3.3)", "Av/s min = maks(0.062√fc'; 0.35)·bw/fyt",
                max(0.062 * sqfc, 0.35) * bw / i.m.fyt, "mm²/mm", 4) else 0.0
            val avsT = if (torsionNeeded) value("Tambahan akibat torsi", "2·At/s", 2 * atS, "mm²/mm", 4) else 0.0
            val avsTot = value("Total perlu", "(Av + 2At)/s", max(avsReq, avsMin) + avsT, "mm²/mm", 4)
            val sCalc = value("Jarak sengkang perlu", "s = Av / (Av/s)", if (avsTot > 0) av / avsTot else Double.POSITIVE_INFINITY, "mm", 0)
            val sGen = if (vs <= 0.33 * sqfc * bw * d / 1e3) min(d / 2, 600.0) else min(d / 4, 300.0)
            val sMaxList = mutableListOf("umum" to sGen)
            if (hinge) when (sys) {
                FrameSystem.SRPMK -> sMaxList += "Ps. 18.6.4.4: min(d/4; 6D; 150)" to minOf(d / 4, 6 * i.db, 150.0)
                FrameSystem.SRPMM -> sMaxList += "Ps. 18.4.2.4: min(d/4; 8D; 24Øs; 300)" to minOf(d / 4, 8 * i.db, 24 * i.dStirrup, 300.0)
                FrameSystem.SRPMB -> {}
            } else if (sys != FrameSystem.SRPMB) sMaxList += (if (sys == FrameSystem.SRPMK) "Ps. 18.6.4.6: d/2" else "Ps. 18.4.2.4: d/2") to d / 2
            if (torsionNeeded) sMaxList += "torsi: min(ph/8; 300)" to min(ph / 8, 300.0)
            val sMax = sMaxList.minOf { it.second }
            value("Jarak sengkang maksimum [${sMaxList.joinToString("; ") { it.first }}]", "smax", sMax, "mm", 0)
            val s = value("Jarak sengkang digunakan", if (sUser == null) "s (otomatis)" else "s (input)",
                sUser ?: Mat.roundSpacing(min(sCalc, sMax), sMax), "mm", 0)
            text("Digunakan sengkang", "", "${i.legs}kaki Ø${fmt(i.dStirrup, 0)} - ${fmt(s, 0)}")
            val vsAct = av * i.m.fyt * d / s / 1e3
            val phiVn = value("Kuat geser rencana", "φVn = φ(Vc + Av·fyt·d/s)", phi * (vc + vsAct), "kN")
            ok += check("Kontrol kuat geser", vu, "≤", phiVn, vu <= phiVn + 1e-9, "kN")
            ok += check("Kontrol jarak sengkang", s, "≤", min(sCalc, sMax), s <= min(sCalc, sMax) + 1e-9, "mm", digits = 0)
            return s
        }

        var sS = 0.0; var sF = 0.0
        rb.section("7. Tulangan Geser Daerah Tumpuan (sendi plastis, lo = 2h = ${fmt(lo, 0)} mm)") {
            when (sys) {
                FrameSystem.SRPMK -> {
                    note("Geser desain kapasitas dari kuat lentur mungkin Mpr (fs = 1.25fy, φ = 1), Ps. 18.6.5.1:")
                    value("Mpr⁻ tumpuan", "Mpr⁻", mprNeg, "kNm")
                    value("Mpr⁺ tumpuan", "Mpr⁺", mprPos, "kNm")
                    value("Geser akibat gempa", "Ve,gempa = (Mpr⁻ + Mpr⁺)/ln", veSeis, "kN")
                }
                FrameSystem.SRPMM -> {
                    note("Geser dari kuat lentur nominal di ujung bentang (Ps. 18.4.2.3a):")
                    value("Mn⁻ tumpuan", "Mn⁻", mnNeg, "kNm")
                    value("Mn⁺ tumpuan", "Mn⁺", mnPos, "kNm")
                    value("Geser akibat momen ujung", "Ve,gempa = (Mn⁻ + Mn⁺)/ln", veSeis, "kN")
                }
                FrameSystem.SRPMB -> {}
            }
            if (sys != FrameSystem.SRPMB) {
                value("Geser gravitasi", "Vg = wu·ln/2", vg, "kN")
                value("Gaya geser desain kapasitas", "Ve = Ve,gempa + Vg", ve, "kN")
            }
            sS = shear(i.vuSupport, true, i.sSupport)
            if (sys != FrameSystem.SRPMB) note("Sengkang pertama dipasang ≤ 50 mm dari muka kolom.")
        }
        rb.section("8. Tulangan Geser Daerah Lapangan") {
            sF = shear(i.vuField, false, i.sField)
        }

        rb.section("9. Ringkasan Penulangan") {
            drawing(Drawings.beam(i, top, bot, topF, botF, sS, sF, g.perLayer, g.sc))
            table(listOf("Lokasi", "Atas", "Bawah", "Sengkang"), listOf(
                listOf("Tumpuan", "$top D${fmt(i.db, 0)}", "$bot D${fmt(i.db, 0)}", "${i.legs}Ø${fmt(i.dStirrup, 0)}-${fmt(sS, 0)}"),
                listOf("Lapangan", "$topF D${fmt(i.db, 0)}", "$botF D${fmt(i.db, 0)}", "${i.legs}Ø${fmt(i.dStirrup, 0)}-${fmt(sF, 0)}"),
            ))
            if (max(top, bot) > g.perLayer || max(topF, botF) > g.perLayer)
                note("Tulangan melebihi ${g.perLayer} batang dipasang dua lapis dengan spasi bersih vertikal ${fmt(g.sc, 0)} mm.")
            note("Panjang daerah tumpuan (sendi plastis) = 2h = ${fmt(lo, 0)} mm dari muka kolom.")
        }

        return BeamResult(i, top, bot, topF, botF, negS, posS, posF, negF, sS, sF, ve, rb.build())
    }
}
