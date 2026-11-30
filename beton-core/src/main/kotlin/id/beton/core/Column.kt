package id.beton.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Satu kombinasi beban kolom. kN, kNm. Mux = momen terhadap sumbu x (melentur arah h). */
data class ColumnLoad(
    val name: String,
    val pu: Double,
    val mux: Double,
    val muy: Double = 0.0,
    val vux: Double = 0.0,
    val vuy: Double = 0.0,
)

data class ColumnInput(
    val project: ProjectInfo = ProjectInfo(),
    val system: FrameSystem = FrameSystem.SRPMK,
    val m: Materials = Materials(fc = 30.0, fy = 420.0, fyt = 420.0),
    val circular: Boolean = false,
    val b: Double = 500.0,              // arah x, mm (lingkaran: diameter D)
    val h: Double = 500.0,              // arah y, mm
    val cover: Double = 40.0,
    val dTie: Double = 10.0,
    val db: Double = 19.0,
    val nb: Int = 4,                    // jumlah batang di sisi b (termasuk sudut)
    val nh: Int = 4,                    // jumlah batang di sisi h (termasuk sudut)
    val nCircle: Int = 8,               // jumlah batang kolom lingkaran
    val spiral: Boolean = false,        // kolom lingkaran dengan spiral
    val legsX: Int = 4,                 // kaki sengkang sejajar x (menahan geser arah x)
    val legsY: Int = 4,
    val lu: Double = 3.5,               // tinggi bersih kolom, m
    val k: Double = 1.0,                // faktor panjang efektif
    val betaDns: Double = 0.6,
    val sumMnb: Double = 0.0,           // ΣMnb balok di joint (kNm), 0 = tidak dicek
    val sUser: Double? = null,          // jarak sengkang daerah lo (mm), null = otomatis
    val loads: List<ColumnLoad> = listOf(
        ColumnLoad("Komb. 1", 1800.0, 120.0, 60.0, 80.0, 60.0),
        ColumnLoad("Komb. 2", 900.0, 180.0, 40.0, 110.0, 50.0),
    ),
)

data class ColumnLoadResult(val load: ColumnLoad, val muxD: Double, val muyD: Double, val ratio: Double, val method: String)

data class ColumnResult(
    val input: ColumnInput,
    val diagramX: List<DiagramPoint>,
    val diagramY: List<DiagramPoint>,
    val loads: List<ColumnLoadResult>,
    val rhoG: Double,
    val sLo: Double,
    val sOut: Double,
    val report: Report,
) {
    val allOk get() = report.allOk
}

object ColumnCalculator {

    private fun edge(i: ColumnInput) = i.cover + i.dTie + i.db / 2

    /** Lapis tulangan kolom persegi untuk lentur terhadap sumbu x (tinggi = h). */
    fun rectLayers(i: ColumnInput, aboutX: Boolean): List<SteelLayer> {
        val e = edge(i)
        val depth = if (aboutX) i.h else i.b
        val nFace = if (aboutX) i.nb else i.nh       // batang di muka tekan/tarik
        val nSide = if (aboutX) i.nh else i.nb       // batang di sisi samping (termasuk sudut)
        val ab = Mat.barArea(i.db)
        val rows = nSide
        return (0 until rows).map { r ->
            val y = e + (depth - 2 * e) * r / (rows - 1)
            val n = if (r == 0 || r == rows - 1) nFace else 2
            SteelLayer(y, n * ab)
        }
    }

    fun circleLayers(i: ColumnInput): List<SteelLayer> {
        val r = i.b / 2
        val rs = r - edge(i)
        val ab = Mat.barArea(i.db)
        return (0 until i.nCircle).map { k ->
            val ang = 2 * PI * k / i.nCircle
            SteelLayer(r - rs * cos(ang), ab)
        }
    }

    fun totalBars(i: ColumnInput) = if (i.circular) i.nCircle else 2 * i.nb + 2 * i.nh - 4

    fun analysis(i: ColumnInput, aboutX: Boolean, fyFactor: Double = 1.0): SectionAnalysis =
        if (i.circular) SectionAnalysis(Shape.Circle(i.b), circleLayers(i), i.m, i.spiral, fyFactor)
        else SectionAnalysis(
            if (aboutX) Shape.Rect(i.b, i.h) else Shape.Rect(i.h, i.b), rectLayers(i, aboutX), i.m, false, fyFactor,
        )

    private fun phiCurve(d: List<DiagramPoint>) = d.map { it.phiMn to it.phiPn }

    fun calculate(i: ColumnInput): ColumnResult {
        require(i.loads.isNotEmpty()) { "Kombinasi beban belum diisi" }
        val sys = i.system
        val fc = i.m.fc
        val sqfc = sqrt(fc)
        val ag = if (i.circular) PI * i.b * i.b / 4 else i.b * i.h
        val ab = Mat.barArea(i.db)
        val nBars = totalBars(i)
        val ast = nBars * ab
        val rhoG = ast / ag
        val sx = analysis(i, true)
        val sy = analysis(i, false)
        val dgx = sx.diagram()
        val dgy = if (i.circular) dgx else sy.diagram()
        val cx = phiCurve(dgx); val cy = phiCurve(dgy)
        val phiPnMax = sx.phiC * sx.pnMax / 1e3
        val phiP0 = sx.phiC * sx.p0 / 1e3
        val ok = mutableListOf<Boolean>()
        val spiralLike = i.circular && i.spiral
        val tieName = if (spiralLike) "spiral" else "sengkang"
        val dimTxt = if (i.circular) "D${fmt(i.b, 0)}" else "${fmt(i.b, 0)}×${fmt(i.h, 0)}"

        val rb = ReportBuilder("Perhitungan Kolom Beton Bertulang ${sys.label} ($dimTxt)", i.project)

        rb.section("1. Data Perencanaan") {
            text("Sistem struktur", "", sys.full)
            text("Acuan", "", "SNI 2847:2019")
            materials(i.m)
            if (i.circular) {
                value("Diameter kolom", "D", i.b, "mm", 0)
                text("Tulangan transversal", "", if (i.spiral) "Spiral" else "Sengkang lingkaran")
            } else {
                value("Lebar kolom (arah x)", "b", i.b, "mm", 0)
                value("Tinggi kolom (arah y)", "h", i.h, "mm", 0)
                value("Jumlah batang sisi b / sisi h (termasuk sudut)", "nb / nh", i.nb.toDouble(), "/ ${i.nh}", 0)
            }
            value("Selimut beton", "cc", i.cover, "mm", 0)
            value("Diameter $tieName", "Øs", i.dTie, "mm", 0)
            value("Diameter tulangan longitudinal", "D", i.db, "mm", 0)
            text("Tulangan longitudinal", "", "$nBars D${fmt(i.db, 0)}")
            value("Luas penampang bruto", "Ag", ag, "mm²", 0)
            value("Luas tulangan total", "Ast", ast, "mm²", 0)
            value("Tinggi bersih kolom", "lu", i.lu, "m")
            note("Kombinasi beban terfaktor:")
            table(listOf("Komb.", "Pu (kN)", "Mux (kNm)", "Muy (kNm)", "Vux (kN)", "Vuy (kN)"),
                i.loads.map { listOf(it.name, fmt(it.pu), fmt(it.mux), fmt(it.muy), fmt(it.vux), fmt(it.vuy)) })
        }

        rb.section("2. Persyaratan Dimensi & Tulangan") {
            val rMax = if (sys == FrameSystem.SRPMK) 0.06 else 0.08
            value("Rasio tulangan", "ρg = Ast/Ag", rhoG, "", 4)
            ok += check("ρg ≥ 1% (Ps. 10.6.1.1)", rhoG, "≥", 0.01, rhoG >= 0.01 - 1e-9, digits = 4)
            ok += check("ρg ≤ ${fmt(rMax * 100, 0)}% (Ps. ${if (sys == FrameSystem.SRPMK) "18.7.4.1" else "10.6.1.1"})", rhoG, "≤", rMax, rhoG <= rMax, digits = 4)
            val nMin = if (i.circular) 6 else 4
            ok += check("Jumlah batang minimum (Ps. 10.7.3.1)", nBars.toDouble(), "≥", nMin.toDouble(), nBars >= nMin, "batang", digits = 0)
            val e = edge(i)
            val clear = if (i.circular) 2 * PI * (i.b / 2 - e) / i.nCircle - i.db
            else min((i.b - 2 * e) / (i.nb - 1), (i.h - 2 * e) / (i.nh - 1)) - i.db
            val cMin = max(40.0, 1.5 * i.db)
            ok += check("Spasi bersih tulangan ≥ maks(40; 1.5D) (Ps. 25.2.3)", clear, "≥", cMin, clear >= cMin, "mm", digits = 0)
            if (sys == FrameSystem.SRPMK) {
                val dmin = if (i.circular) i.b else min(i.b, i.h)
                ok += check("Dimensi terkecil ≥ 300 mm (Ps. 18.7.2.1a)", dmin, "≥", 300.0, dmin >= 300, "mm", digits = 0)
                if (!i.circular) {
                    val ratio = min(i.b, i.h) / max(i.b, i.h)
                    ok += check("Rasio dimensi ≥ 0.4 (Ps. 18.7.2.1b)", ratio, "≥", 0.4, ratio >= 0.4, digits = 2)
                }
            }
        }

        // --- Kelangsingan (rangka tak bergoyang) ---
        val deltas = DoubleArray(2) { 1.0 }
        rb.section("3. Pengaruh Kelangsingan (rangka tak bergoyang, Ps. 6.6.4)") {
            value("Faktor panjang efektif", "k", i.k, "", 2)
            for ((idx, ax) in listOf("x", "y").withIndex()) {
                val dim = if (i.circular) i.b else if (idx == 0) i.h else i.b
                val r = if (i.circular) 0.25 * i.b else 0.3 * dim
                val shape = if (i.circular) Shape.Circle(i.b) else if (idx == 0) Shape.Rect(i.b, i.h) else Shape.Rect(i.h, i.b)
                if (i.circular && idx == 1) { deltas[1] = deltas[0]; break }
                note("Lentur terhadap sumbu $ax:")
                value("Jari-jari girasi", if (i.circular) "r = 0.25D" else "r = 0.3·${if (idx == 0) "h" else "b"}", r, "mm", 1)
                val sl = value("Rasio kelangsingan", "k·lu/r", i.k * i.lu * 1000 / r, "", 1)
                if (sl <= 22) {
                    check("k·lu/r ≤ 22 → kolom pendek, kelangsingan diabaikan", sl, "≤", 22.0, true, okText = "KOLOM PENDEK", digits = 1)
                } else {
                    note("k·lu/r > 22 → momen diperbesar (Cm = 1.0, konservatif).")
                    val ei = value("Kekakuan efektif", "EI = 0.4·Ec·Ig/(1 + βdns), βdns = ${fmt(i.betaDns)}", 0.4 * i.m.ec * shape.inertia / (1 + i.betaDns) / 1e9, "kNm²", 0)
                    val pc = value("Beban tekuk kritis", "Pc = π²·EI/(k·lu)²", PI * PI * ei / (i.k * i.lu).pow(2), "kN", 0)
                    val puMax = i.loads.maxOf { it.pu }
                    val den = 1 - puMax / (0.75 * pc)
                    ok += check("Pu maks < 0.75Pc", puMax, "<", 0.75 * pc, den > 0, "kN")
                    deltas[idx] = value("Faktor pembesaran momen", "δ = Cm/(1 − Pu/0.75Pc) ≥ 1", if (den > 0) max(1.0, 1 / den) else 99.0, "", 3)
                }
            }
        }

        // --- Kuat aksial-lentur ---
        val results = mutableListOf<ColumnLoadResult>()
        rb.section("4. Diagram Interaksi & Kontrol Aksial-Lentur") {
            value("Kuat aksial nominal tekan murni", "P0 = 0.85fc'(Ag − Ast) + fy·Ast", sx.p0 / 1e3, "kN")
            value("Kuat aksial nominal maksimum (Ps. 22.4.2.1)", "Pn,max = ${if (spiralLike) "0.85" else "0.80"}·P0", sx.pnMax / 1e3, "kN")
            value("Faktor reduksi terkendali tekan", "φ", sx.phiC, "", 2)
            value("Kuat aksial rencana maksimum", "φPn,max", phiPnMax, "kN")
            val bx = sx.balanced()
            value("Kondisi seimbang sumbu x", "Pb", bx.pn / 1e3, "kN")
            value("", "Mb", bx.mn / 1e6, "kNm")
            value("Kuat lentur murni sumbu x", "φMn (Pn = 0)", Interaction.momentAtAxial(cx, 0.0), "kNm")
            if (!i.circular) value("Kuat lentur murni sumbu y", "φMn (Pn = 0)", Interaction.momentAtAxial(cy, 0.0), "kNm")
            if (i.circular) note("Kolom lingkaran simetris: momen ditinjau sebagai resultan Mu = √(Mux² + Muy²).")
            else note("Lentur dua arah: metode beban resiprokal Bresler bila Pu ≥ 0.1fc'·Ag, metode kontur beban linier bila Pu < 0.1fc'·Ag.")

            val rows = mutableListOf<List<String>>()
            for (ld in i.loads) {
                val m2min = ld.pu * (15 + 0.03 * (if (i.circular) i.b else i.h)) / 1e3
                val m2minY = ld.pu * (15 + 0.03 * (if (i.circular) i.b else i.b)) / 1e3
                val mux = if (deltas[0] > 1) deltas[0] * max(abs(ld.mux), m2min) else abs(ld.mux)
                val muy = if (deltas[1] > 1) deltas[1] * max(abs(ld.muy), m2minY) else abs(ld.muy)
                val ratio: Double
                val method: String
                if (i.circular) {
                    val mu = sqrt(mux * mux + muy * muy)
                    val (mc, pc) = Interaction.radialCapacity(cx, mu, ld.pu)
                    val dist = sqrt(mu * mu + ld.pu * ld.pu)
                    ratio = dist / sqrt(mc * mc + pc * pc)
                    method = "Radial"
                } else if (ld.pu >= 0.1 * fc * ag / 1e3 && mux > 1e-6 && muy > 1e-6) {
                    val px = Interaction.radialCapacity(cx, mux, ld.pu).second
                    val py = Interaction.radialCapacity(cy, muy, ld.pu).second
                    val pni = 1 / (1 / px + 1 / py - 1 / phiP0)
                    ratio = ld.pu / min(pni, phiPnMax)
                    method = "Bresler (φPn = ${fmt(min(pni, phiPnMax), 0)} kN)"
                } else if (mux <= 1e-6 || muy <= 1e-6) {
                    val (c, mu) = if (muy <= 1e-6) cx to mux else cy to muy
                    val (mc, pc) = Interaction.radialCapacity(c, mu, ld.pu)
                    ratio = sqrt(mu * mu + ld.pu * ld.pu) / sqrt(mc * mc + pc * pc)
                    method = "Uniaksial"
                } else {
                    val mnx = Interaction.momentAtAxial(cx, ld.pu)
                    val mny = Interaction.momentAtAxial(cy, ld.pu)
                    ratio = mux / mnx + muy / mny
                    method = "Kontur (φMnx = ${fmt(mnx, 0)}, φMny = ${fmt(mny, 0)})"
                }
                val good = ratio <= 1.0 + 1e-9 && ld.pu <= phiPnMax + 1e-9
                results += ColumnLoadResult(ld, mux, muy, ratio, method)
                rows += listOf(ld.name, fmt(ld.pu), fmt(mux), fmt(muy), method, fmt(ratio, 3), if (good) "OK" else "NG")
            }
            note("Momen rencana sudah termasuk pembesaran momen bila ada (M ≥ M2,min = Pu(15 + 0.03h)).")
            table(listOf("Komb.", "Pu", "Mux", "Muy", "Metode", "Rasio", "Status"), rows)
            for (r in results) ok += check("Rasio kapasitas ${r.load.name}", r.ratio, "≤", 1.0, r.ratio <= 1.0 + 1e-9, digits = 3)
            val puMax = i.loads.maxOf { it.pu }
            ok += check("Pu maks ≤ φPn,max", puMax, "≤", phiPnMax, puMax <= phiPnMax + 1e-9, "kN")

            fun series(d: List<DiagramPoint>) = listOf(
                ReportLine.Chart.Series("Nominal (Mn, Pn)", d.map { it.mn to it.pn }, dashed = true),
                ReportLine.Chart.Series("Rencana (φMn, φPn)", d.map { it.phiMn to it.phiPn }),
            )
            chart(ReportLine.Chart("Diagram interaksi sumbu x", "M (kNm)", "P (kN)", series(dgx),
                results.map { ReportLine.Chart.Point(it.load.name, if (i.circular) sqrt(it.muxD * it.muxD + it.muyD * it.muyD) else it.muxD, it.load.pu, it.ratio <= 1) }))
            if (!i.circular) chart(ReportLine.Chart("Diagram interaksi sumbu y", "M (kNm)", "P (kN)", series(dgy),
                results.map { ReportLine.Chart.Point(it.load.name, it.muyD, it.load.pu, it.ratio <= 1) }))
            table(listOf("εt", "φMn x (kNm)", "φPn (kN)", "Mn x (kNm)", "Pn (kN)"),
                dgx.filterIndexed { k, _ -> k % 6 == 0 || k == dgx.size - 1 }.map {
                    listOf(if (it.epsT.isInfinite()) "-" else fmt(it.epsT, 4), fmt(it.phiMn), fmt(it.phiPn), fmt(it.mn), fmt(it.pn))
                })
        }

        // --- Kolom kuat balok lemah ---
        if (sys == FrameSystem.SRPMK) rb.section("5. Kolom Kuat – Balok Lemah (Ps. 18.7.3.2)") {
            if (i.sumMnb <= 0) note("ΣMnb balok belum diisi; kontrol tidak dilakukan.")
            else {
                val nomX = dgx.map { it.mn to it.pn }
                val mnc = i.loads.minOf { Interaction.momentAtAxial(nomX, it.pu) }
                value("Mn kolom terkecil pada rentang Pu (sumbu x)", "Mnc", mnc, "kNm")
                val sum = value("", "ΣMnc = 2·Mnc (kolom atas & bawah sama)", 2 * mnc, "kNm")
                value("Jumlah kuat lentur balok di joint", "ΣMnb", i.sumMnb, "kNm")
                ok += check("ΣMnc ≥ 1.2·ΣMnb", sum, "≥", 1.2 * i.sumMnb, sum >= 1.2 * i.sumMnb, "kNm")
            }
        }

        // --- Geser & tulangan transversal ---
        val dimMin = if (i.circular) i.b else min(i.b, i.h)
        val dimMax = if (i.circular) i.b else max(i.b, i.h)
        val lo = when (sys) {
            FrameSystem.SRPMB -> 0.0
            else -> maxOf(dimMax, i.lu * 1000 / 6, 450.0)
        }
        val abT = Mat.barArea(i.dTie)
        var sLo = Double.POSITIVE_INFINITY
        var sOut = Double.POSITIVE_INFINITY
        val sec = if (sys == FrameSystem.SRPMK) "6" else "5"
        rb.section("$sec. Geser dan Tulangan Transversal") {
            if (lo > 0) value("Panjang daerah lo (Ps. ${if (sys == FrameSystem.SRPMK) "18.7.5.1" else "18.4.3.3"})", "lo = maks(dimensi maks; lu/6; 450)", lo, "mm", 0)
            val puMinAll = i.loads.minOf { it.pu }
            val dirs = if (i.circular) listOf("x") else listOf("x", "y")
            for (ax in dirs) {
                val isX = ax == "x"
                val bw = if (i.circular) i.b else if (isX) i.h else i.b     // lebar tegak lurus arah geser
                val depth = if (i.circular) i.b else if (isX) i.b else i.h
                val dEff = if (i.circular) 0.8 * i.b else depth - edge(i)
                val legs = if (i.circular) 2 else if (isX) i.legsX else i.legsY
                val vuA = i.loads.maxOf { if (isX) abs(it.vux) else abs(it.vuy) }
                note("Geser arah $ax:")
                value("Lebar / tinggi efektif", "bw; d", bw, "; ${fmt(dEff, 0)} mm", 0)
                val anal = analysis(i, !isX, if (sys == FrameSystem.SRPMK) 1.25 else 1.0)
                val nom = anal.diagram().map { it.mn to it.pn }
                val mEnd = i.loads.maxOf { Interaction.momentAtAxial(nom, it.pu) }
                var ve = 0.0
                if (sys != FrameSystem.SRPMB) {
                    value(if (sys == FrameSystem.SRPMK) "Mpr maks pada rentang Pu (1.25fy, φ = 1)" else "Mn maks pada rentang Pu",
                        if (sys == FrameSystem.SRPMK) "Mpr" else "Mn", mEnd, "kNm")
                    ve = value("Geser desain kapasitas", "Ve = 2·M/lu", 2 * mEnd / i.lu, "kN")
                }
                val vu = value("Gaya geser rencana", "Vu = maks(Vu analisis; Ve)", max(vuA, ve), "kN")
                val vcZero = sys == FrameSystem.SRPMK && puMinAll * 1e3 < ag * fc / 20
                val vc = if (vcZero) {
                    note("Pu min < Ag·fc'/20 dan geser didominasi gempa → Vc = 0 di daerah lo (Ps. 18.7.6.2.1).")
                    0.0
                } else value("Kuat geser beton (Ps. 22.5.6.1)", "Vc = 0.17(1 + Nu/14Ag)λ√fc'·bw·d, Nu = Pu min",
                    0.17 * (1 + puMinAll * 1e3 / (14 * ag)) * i.m.lambda * sqfc * bw * dEff / 1e3, "kN")
                val vs = value("", "Vs = Vu/φ − Vc", max(0.0, vu / 0.75 - vc), "kN")
                val vsMax = 0.66 * sqfc * bw * dEff / 1e3
                ok += check("Kontrol dimensi Vs ≤ 0.66√fc'·bw·d", vs, "≤", vsMax, vs <= vsMax, "kN")
                val av = legs * abT
                val sV = value("Jarak $tieName perlu akibat geser", "s = Av·fyt·d/Vs, Av = $legs·π/4·Øs²",
                    if (vs > 0) av * i.m.fyt * dEff / (vs * 1e3) else Double.POSITIVE_INFINITY, "mm", 0)
                sLo = min(sLo, sV)
                sOut = min(sOut, sV)
            }

            note("Persyaratan tulangan transversal ${sys.label}:")
            val e = i.cover
            when (sys) {
                FrameSystem.SRPMK -> {
                    val achDim1 = if (i.circular) i.b - 2 * e else i.b - 2 * e
                    val achDim2 = if (i.circular) i.b - 2 * e else i.h - 2 * e
                    val ach = value("Luas inti (ke tepi luar $tieName)", "Ach", if (i.circular) PI * achDim1 * achDim1 / 4 else achDim1 * achDim2, "mm²", 0)
                    val puMax = i.loads.maxOf { it.pu }
                    if (spiralLike) {
                        val dc = achDim1
                        val rhoS = value("Rasio spiral perlu (Ps. 18.7.5.4)", "ρs = maks(0.45(Ag/Ach − 1)fc'/fyt; 0.12fc'/fyt)",
                            max(0.45 * (ag / ach - 1) * fc / i.m.fyt, 0.12 * fc / i.m.fyt), "", 5)
                        val sAsh = value("Jarak spiral perlu", "s = 4·Asp/(Dc·ρs)", 4 * abT / (dc * rhoS), "mm", 0)
                        sLo = min(sLo, sAsh)
                    } else {
                        for ((ax, bc, legs) in if (i.circular) listOf(Triple("", achDim1, 2)) else
                            listOf(Triple("x", achDim2, i.legsX), Triple("y", achDim1, i.legsY))) {
                            val kk = max(0.3 * (ag / ach - 1) * fc / i.m.fyt, 0.09 * fc / i.m.fyt)
                            val extra = if (puMax * 1e3 > 0.3 * ag * fc || fc > 70) {
                                val kf = max(1.0, fc / 175 + 0.6)
                                val nl = totalBars(i).toDouble()
                                val kn = nl / (nl - 2)
                                0.2 * kf * kn * puMax * 1e3 / (i.m.fyt * ach)
                            } else 0.0
                            val req = max(kk, extra)
                            value("Ash/(s·bc) perlu arah $ax (Ps. 18.7.5.4)", "maks(0.3(Ag/Ach − 1)fc'/fyt; 0.09fc'/fyt${if (extra > 0) "; 0.2kf·kn·Pu/(fyt·Ach)" else ""})", req, "", 5)
                            val sAsh = value("Jarak sengkang perlu arah $ax", "s = $legs·Ab/(bc·Ash/(s·bc)), bc = ${fmt(bc, 0)}", legs * abT / (bc * req), "mm", 0)
                            sLo = min(sLo, sAsh)
                        }
                    }
                    val legsMin = if (i.circular) 2 else min(i.legsX, i.legsY)
                    val hx = if (i.circular) i.b - 2 * e else (max(i.b, i.h) - 2 * e) / max(1, legsMin - 1)
                    value("Spasi horizontal kaki pengikat", "hx", hx, "mm", 0)
                    ok += check("hx ≤ 350 mm (Ps. 18.7.5.2)", hx, "≤", 350.0, hx <= 350, "mm", digits = 0)
                    val so = value("", "so = 100 + (350 − hx)/3, 100 ≤ so ≤ 150", (100 + (350 - hx) / 3).coerceIn(100.0, 150.0), "mm", 0)
                    val sMax = value("Jarak maksimum di lo (Ps. 18.7.5.3)", "min(dimensi min/4; 6D; so)", minOf(dimMin / 4, 6 * i.db, so), "mm", 0)
                    sLo = min(sLo, sMax)
                    sOut = min(sOut, value("Jarak maksimum di luar lo (Ps. 18.7.5.5)", "min(6D; 150)", min(6 * i.db, 150.0), "mm", 0))
                }
                FrameSystem.SRPMM -> {
                    val sMax = value("Jarak maksimum di lo (Ps. 18.4.3.3)", "so = min(8D; 24Øs; dimensi min/2; 300)", minOf(8 * i.db, 24 * i.dTie, dimMin / 2, 300.0), "mm", 0)
                    sLo = min(sLo, sMax)
                    sOut = min(sOut, value("Jarak maksimum di luar lo (Ps. 25.7.2.1)", "min(16D; 48Øs; dimensi min)", minOf(16 * i.db, 48 * i.dTie, dimMin), "mm", 0))
                }
                FrameSystem.SRPMB -> {
                    val sMax = value("Jarak sengkang maksimum (Ps. 25.7.2.1)", "min(16D; 48Øs; dimensi min)", minOf(16 * i.db, 48 * i.dTie, dimMin), "mm", 0)
                    sLo = min(sLo, sMax); sOut = min(sOut, sMax)
                }
            }
            val sAuto = Mat.roundSpacing(sLo, sLo, 5.0, 50.0)
            val sUse = value("Jarak $tieName digunakan di daerah lo", if (i.sUser == null) "s (otomatis)" else "s (input)", i.sUser ?: sAuto, "mm", 0)
            ok += check("Kontrol jarak $tieName daerah lo", sUse, "≤", sLo, sUse <= sLo + 1e-9, "mm", digits = 0)
            if (spiralLike) {
                val clr = sUse - i.dTie
                ok += check("Spasi bersih spiral 25–75 mm (Ps. 25.7.3.3)", clr, "≤", 75.0, clr in 25.0..75.0, "mm", digits = 0)
            }
            val sOutUse = value("Jarak $tieName digunakan di luar lo", "s", Mat.roundSpacing(sOut, sOut, 5.0, 50.0), "mm", 0)
            sLo = sUse; sOut = sOutUse
            val legsTxt = if (i.circular) "" else " (${i.legsX} kaki arah x, ${i.legsY} kaki arah y)"
            text("Digunakan $tieName", "", "Ø${fmt(i.dTie, 0)}-${fmt(sUse, 0)} (lo) / Ø${fmt(i.dTie, 0)}-${fmt(sOutUse, 0)} (luar lo)$legsTxt")
        }

        rb.section("${if (sys == FrameSystem.SRPMK) "7" else "6"}. Ringkasan") {
            table(listOf("Item", "Hasil"), listOf(
                listOf("Penampang", dimTxt),
                listOf("Tulangan longitudinal", "$nBars D${fmt(i.db, 0)} (ρg = ${fmt(rhoG * 100)}%)"),
                listOf("Tulangan transversal lo", "Ø${fmt(i.dTie, 0)}-${fmt(sLo, 0)}" + if (lo > 0) " sepanjang ${fmt(lo, 0)} mm" else ""),
                listOf("Tulangan transversal luar lo", "Ø${fmt(i.dTie, 0)}-${fmt(sOut, 0)}"),
                listOf("Rasio kapasitas maks", fmt(results.maxOf { it.ratio }, 3)),
            ))
            drawing(Drawings.column(i, nBars, rhoG, sLo, sOut))
        }

        return ColumnResult(i, dgx, dgy, results, rhoG, sLo, sOut, rb.build())
    }
}
