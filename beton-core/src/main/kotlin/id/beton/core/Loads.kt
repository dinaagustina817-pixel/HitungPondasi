package id.beton.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Beban hidup merata minimum, SNI 1727:2020 Tabel 4.3-1 (kN/m²). */
enum class Occupancy(val label: String, val q: Double) {
    RESIDENTIAL("Hunian / rumah tinggal", 1.92),
    OFFICE("Kantor", 2.40),
    CLASSROOM("Ruang kelas sekolah", 1.92),
    CORRIDOR("Koridor di atas lantai pertama", 3.83),
    HOSPITAL("Rumah sakit – ruang pasien", 1.92),
    ASSEMBLY_FIXED("Ruang pertemuan – kursi tetap", 2.87),
    ASSEMBLY("Ruang pertemuan – lobi / panggung", 4.79),
    RETAIL("Toko eceran – lantai pertama", 4.79),
    PARKING("Garasi mobil penumpang", 1.92),
    STORAGE_LIGHT("Gudang ringan", 6.00),
}

enum class SiteClass(val label: String) { SA("SA (batuan keras)"), SB("SB (batuan)"), SC("SC (tanah keras)"), SD("SD (tanah sedang)"), SE("SE (tanah lunak)") }
enum class Exposure(val alpha: Double, val zg: Double) { B(7.0, 365.76), C(9.5, 274.32), D(11.5, 213.36) }
enum class ColumnPosition(val label: String, val extX: Boolean, val extY: Boolean) {
    INTERIOR("Kolom dalam", false, false),
    EDGE_X("Kolom tepi (ujung portal arah x)", true, false),
    EDGE_Y("Kolom tepi (ujung portal arah y)", false, true),
    CORNER("Kolom sudut", true, true),
}

data class LoadInput(
    val project: ProjectInfo = ProjectInfo(),
    // Denah grid
    val ncx: Int = 5, val ncy: Int = 4,          // jumlah as kolom arah x / y
    val sx: Double = 6.0, val sy: Double = 6.0,  // jarak as, m
    val stories: Int = 4,
    val h1: Double = 4.0, val h: Double = 3.6,   // tinggi lantai dasar / tipikal, m
    // Beban mati
    val slab: Double = 120.0,                    // tebal pelat, mm
    val sidl: Double = 1.5,                      // beban mati tambahan lantai (finishing, plafon, ME), kN/m²
    val wall: Double = 1.0,                      // dinding ekivalen merata, kN/m²
    val sidlRoof: Double = 1.0,
    val beamB: Double = 300.0, val beamH: Double = 500.0,
    val colB: Double = 500.0, val colH: Double = 500.0,
    val wc: Double = 24.0,
    // Beban hidup
    val occupancy: Occupancy = Occupancy.OFFICE,
    val roofLive: Double = 0.96,
    val liveInW: Double = 0.0,                   // fraksi beban hidup masuk berat seismik
    // Angin
    val windV: Double = 30.0,                    // kecepatan angin dasar, m/s
    val exposure: Exposure = Exposure.B,
    // Gempa
    val ss: Double = 0.8, val s1: Double = 0.35,
    val nBar: Double = 25.0,                     // N-SPT rata-rata 30 m teratas
    val siteOverride: SiteClass? = null,
    val riskCategory: Int = 2,
    val system: FrameSystem = FrameSystem.SRPMK,
    val tl: Double = 20.0,
    // Kolom yang ditinjau
    val position: ColumnPosition = ColumnPosition.INTERIOR,
    // Balok yang ditinjau (lantai 2, yang terbesar gaya gempanya)
    val beamAlongX: Boolean = true,
    val beamEdge: Boolean = false,               // balok tepi (memikul satu panel pelat)
    val beamEndSpan: Boolean = true,             // bentang ujung (true) atau bentang dalam
)

/** Gaya dalam terfaktor balok, siap dipakai di tab Balok. */
data class BeamForces(
    val muNegS: Double, val muPosS: Double, val muPosF: Double, val muNegF: Double,
    val vuS: Double, val vuF: Double, val wu: Double, val ln: Double,
)

data class LoadCombo(val name: String, val pu: Double, val mux: Double, val muy: Double, val vux: Double, val vuy: Double)

data class LoadResult(
    val report: Report,
    val combos: List<LoadCombo>,
    val footing: LoadCombo,
    val baseShear: Double, val sds: Double, val sd1: Double, val w: Double,
    val beam: BeamForces,
)

object LoadCalculator {
    private val SS_PTS = doubleArrayOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5)
    private val S1_PTS = doubleArrayOf(0.1, 0.2, 0.3, 0.4, 0.5, 0.6)
    private val FA = mapOf(
        SiteClass.SA to doubleArrayOf(0.8, 0.8, 0.8, 0.8, 0.8, 0.8),
        SiteClass.SB to doubleArrayOf(0.9, 0.9, 0.9, 0.9, 0.9, 0.9),
        SiteClass.SC to doubleArrayOf(1.3, 1.3, 1.2, 1.2, 1.2, 1.2),
        SiteClass.SD to doubleArrayOf(1.6, 1.4, 1.2, 1.1, 1.0, 1.0),
        SiteClass.SE to doubleArrayOf(2.4, 1.7, 1.3, 1.1, 0.9, 0.8),
    )
    private val FV = mapOf(
        SiteClass.SA to doubleArrayOf(0.8, 0.8, 0.8, 0.8, 0.8, 0.8),
        SiteClass.SB to doubleArrayOf(0.8, 0.8, 0.8, 0.8, 0.8, 0.8),
        SiteClass.SC to doubleArrayOf(1.5, 1.5, 1.5, 1.5, 1.5, 1.4),
        SiteClass.SD to doubleArrayOf(2.4, 2.2, 2.0, 1.9, 1.8, 1.7),
        SiteClass.SE to doubleArrayOf(4.2, 3.3, 2.8, 2.4, 2.2, 2.0),
    )

    internal fun interp(xs: DoubleArray, ys: DoubleArray, x: Double): Double {
        if (x <= xs.first()) return ys.first()
        if (x >= xs.last()) return ys.last()
        for (k in 0 until xs.size - 1) if (x <= xs[k + 1]) return ys[k] + (ys[k + 1] - ys[k]) * (x - xs[k]) / (xs[k + 1] - xs[k])
        return ys.last()
    }

    fun siteClass(nBar: Double) = when { nBar > 50 -> SiteClass.SC; nBar >= 15 -> SiteClass.SD; else -> SiteClass.SE }

    /** KDS (SNI 1726:2019 Tabel 8 & 9), diambil yang paling berat. */
    fun sdc(sds: Double, sd1: Double, rc: Int, s1: Double): Char {
        val high = rc == 4
        val a = when { sds < 0.167 -> 'A'; sds < 0.33 -> if (high) 'C' else 'B'; sds < 0.50 -> if (high) 'D' else 'C'; else -> 'D' }
        val b = when { sd1 < 0.067 -> 'A'; sd1 < 0.133 -> if (high) 'C' else 'B'; sd1 < 0.20 -> if (high) 'D' else 'C'; else -> 'D' }
        var k = maxOf(a, b)
        if (s1 >= 0.75) k = if (high) 'F' else 'E'
        return k
    }

    fun calculate(i: LoadInput): LoadResult {
        require(i.ncx >= 2 && i.ncy >= 2) { "Jumlah as kolom minimal 2 di tiap arah" }
        require(i.stories >= 1) { "Jumlah lantai minimal 1" }
        val rb = ReportBuilder("Perhitungan Pembebanan Gedung & Gaya Kolom", i.project)
        val lx = i.sx * (i.ncx - 1)
        val ly = i.sy * (i.ncy - 1)
        val area = lx * ly
        val n = i.stories
        val hs = (1..n).map { if (it == 1) i.h1 else i.h }
        val z = hs.runningReduce { a, b -> a + b }
        val hn = z.last()
        val nCol = i.ncx * i.ncy

        // ---------- Beban gravitasi ----------
        val slabW = i.slab / 1000 * i.wc
        val beamLen = i.ncy * lx + i.ncx * ly
        val beamW = beamLen * i.beamB / 1000 * max(0.0, i.beamH - i.slab) / 1000 * i.wc
        val beamEq = beamW / area
        val colW = { hh: Double -> i.colB / 1000 * i.colH / 1000 * hh * i.wc }
        val qDfloor = slabW + i.sidl + i.wall + beamEq
        val qDroof = slabW + i.sidlRoof + beamEq
        val qL = i.occupancy.q
        val wLevel = DoubleArray(n)
        rb.section("1. Data Gedung") {
            text("Acuan", "", "SNI 1727:2020 (beban), SNI 1726:2019 (gempa)")
            value("Jumlah as kolom arah x × y", "nx × ny", i.ncx.toDouble(), "× ${i.ncy}", 0)
            value("Jarak as kolom", "sx; sy", i.sx, "; ${fmt(i.sy)} m")
            value("Panjang × lebar gedung", "Lx = sx(nx − 1); Ly", lx, "× ${fmt(ly)} m")
            value("Luas lantai", "A = Lx·Ly", area, "m²")
            value("Jumlah lantai", "n", n.toDouble(), "", 0)
            value("Tinggi lantai dasar / tipikal", "h1; h", i.h1, "; ${fmt(i.h)} m")
            value("Tinggi gedung", "hn", hn, "m")
            value("Jumlah kolom per lantai", "N = nx·ny", nCol.toDouble(), "", 0)
        }
        rb.section("2. Beban Mati (D) dan Beban Hidup (L), SNI 1727:2020") {
            value("Berat sendiri pelat", "t·wc = ${fmt(i.slab, 0)} mm · ${fmt(i.wc, 0)}", slabW, "kN/m²", 3)
            value("Beban mati tambahan lantai (finishing, plafon, ME)", "SIDL", i.sidl, "kN/m²", 3)
            value("Dinding (merata ekivalen)", "qw", i.wall, "kN/m²", 3)
            value("Panjang balok total per lantai", "Σl = ny·Lx + nx·Ly", beamLen, "m")
            value("Berat balok per lantai", "Σl·b·(h − t)·wc", beamW, "kN")
            value("Balok sebagai beban merata ekivalen", "Wbalok/A", beamEq, "kN/m²", 3)
            value("Beban mati lantai tipikal", "qD = pelat + SIDL + dinding + balok", qDfloor, "kN/m²", 3)
            value("Beban mati atap", "qD,atap = pelat + SIDL atap + balok", qDroof, "kN/m²", 3)
            text("Fungsi ruang (Tabel 4.3-1)", "", i.occupancy.label)
            value("Beban hidup lantai", "qL", qL, "kN/m²", 2)
            value("Beban hidup atap", "qLr", i.roofLive, "kN/m²", 2)
            note("Beban hidup tidak direduksi (konservatif).")
            value("Berat kolom satu lantai (tipikal)", "N·b·h·hkolom·wc", nCol * colW(i.h), "kN")
            val rows = mutableListOf<List<String>>()
            for (k in 0 until n) {
                val roof = k == n - 1
                val qD = if (roof) qDroof else qDfloor
                val colHalf = nCol * (colW(hs[k]) / 2 + if (!roof) colW(hs[k + 1]) / 2 else 0.0)
                val dl = qD * area + colHalf
                val ll = (if (roof) i.roofLive else qL) * area
                wLevel[k] = dl + i.liveInW * ll
                rows += listOf(if (roof) "Atap" else "Lantai ${k + 2}", fmt(z[k]), fmt(dl, 1), fmt(ll, 1), fmt(wLevel[k], 1))
            }
            note("Berat tiap tingkat (kolom setengah tinggi di atas dan di bawah lantai):")
            table(listOf("Tingkat", "z (m)", "D (kN)", "L (kN)", "W seismik (kN)"), rows)
            value("Fraksi beban hidup dalam berat seismik", "", i.liveInW, "", 2)
        }
        val wTot = wLevel.sum()

        // ---------- Gempa ----------
        val site = i.siteOverride ?: siteClass(i.nBar)
        val fa = interp(SS_PTS, FA.getValue(site), i.ss)
        val fv = interp(S1_PTS, FV.getValue(site), i.s1)
        val sms = fa * i.ss; val sm1 = fv * i.s1
        val sds = 2.0 / 3 * sms; val sd1 = 2.0 / 3 * sm1
        val ie = when (i.riskCategory) { 3 -> 1.25; 4 -> 1.5; else -> 1.0 }
        val kds = sdc(sds, sd1, i.riskCategory, i.s1)
        val (r, omega, cd) = when (i.system) {
            FrameSystem.SRPMK -> Triple(8.0, 3.0, 5.5)
            FrameSystem.SRPMM -> Triple(5.0, 3.0, 4.5)
            FrameSystem.SRPMB -> Triple(3.0, 3.0, 2.5)
        }
        val rho = if (kds >= 'D') 1.3 else 1.0
        val ct = 0.0466; val xexp = 0.9
        val ta = ct * hn.pow(xexp)
        val cu = interp(doubleArrayOf(0.1, 0.15, 0.2, 0.3, 0.4), doubleArrayOf(1.7, 1.6, 1.5, 1.4, 1.4), sd1)
        val t = ta
        val csCalc = sds / (r / ie)
        val csMax = if (t <= i.tl) sd1 / (t * r / ie) else sd1 * i.tl / (t * t * r / ie)
        var csMin = max(0.044 * sds * ie, 0.01)
        if (i.s1 >= 0.6) csMin = max(csMin, 0.5 * i.s1 / (r / ie))
        val cs = max(min(csCalc, csMax), csMin)
        val v = cs * wTot
        val kExp = when { t <= 0.5 -> 1.0; t >= 2.5 -> 2.0; else -> 1 + (t - 0.5) / 2 }
        val wzk = (0 until n).map { wLevel[it] * z[it].pow(kExp) }
        val fx = wzk.map { v * it / wzk.sum() }
        val storyV = (0 until n).map { k -> fx.drop(k).sum() }

        rb.section("3. Beban Gempa (E), Statik Ekivalen SNI 1726:2019") {
            value("Parameter percepatan batuan dasar periode pendek", "Ss", i.ss, "g", 3)
            value("Parameter percepatan batuan dasar periode 1 detik", "S1", i.s1, "g", 3)
            if (i.siteOverride == null) value("N-SPT rata-rata 30 m teratas", "N̄", i.nBar, "", 1)
            text("Kelas situs (Tabel 5)", if (i.siteOverride == null) "N̄ > 50: SC; 15–50: SD; < 15: SE" else "input", site.label)
            value("Koefisien situs (Tabel 6)", "Fa", fa, "", 3)
            value("Koefisien situs (Tabel 7)", "Fv", fv, "", 3)
            if (site == SiteClass.SE && i.ss >= 1.0 || site == SiteClass.SD && i.s1 >= 0.2 || site == SiteClass.SE && i.s1 >= 0.2)
                note("Perhatian: untuk kelas situs ini Ps. 6.10.1 dapat mensyaratkan analisis respons spesifik situs atau pengecualian Ps. 11.4.8 ASCE; nilai Fa/Fv di sini dari tabel.")
            value("", "SMS = Fa·Ss", sms, "g", 3)
            value("", "SM1 = Fv·S1", sm1, "g", 3)
            value("Parameter percepatan spektral desain", "SDS = 2/3·SMS", sds, "g", 3)
            value("", "SD1 = 2/3·SM1", sd1, "g", 3)
            value("Kategori risiko", "", i.riskCategory.toDouble(), "", 0)
            value("Faktor keutamaan gempa", "Ie", ie, "", 2)
            text("Kategori Desain Seismik (Tabel 8 & 9)", "KDS", kds.toString())
            text("Sistem penahan gaya gempa", "", i.system.full)
            value("Koefisien modifikasi respons", "R", r, "", 1)
            value("Faktor kuat lebih", "Ω0", omega, "", 1)
            value("Faktor pembesaran defleksi", "Cd", cd, "", 1)
            val allowed = when (i.system) { FrameSystem.SRPMK -> true; FrameSystem.SRPMM -> kds <= 'C'; FrameSystem.SRPMB -> kds <= 'B' }
            lines += ReportLine.Check("Batasan sistem struktur (Tabel 12)", i.system.label, "untuk KDS", kds.toString(), allowed,
                "DIIZINKAN", "TIDAK DIIZINKAN – GUNAKAN SISTEM LAIN")
            value("Faktor redundansi", "ρ", rho, "", 1)
            value("Periode fundamental pendekatan", "Ta = Ct·hn^x = 0.0466·hn^0.9", ta, "detik", 3)
            value("Batas atas koefisien periode", "Cu", cu, "", 2)
            note("Periode yang dipakai T = Ta (tanpa analisis modal). Batas Cu·Ta = ${fmt(cu * ta, 3)} detik berlaku bila T dari analisis.")
            value("", "Cs = SDS/(R/Ie)", csCalc, "", 4)
            value("Cs maksimum", "Cs,maks = SD1/(T·R/Ie)", csMax, "", 4)
            value("Cs minimum", "Cs,min = maks(0.044·SDS·Ie; 0.01)" + if (i.s1 >= 0.6) "; 0.5·S1/(R/Ie)" else "", csMin, "", 4)
            value("Koefisien respons seismik", "Cs", cs, "", 4)
            value("Berat seismik efektif total", "W", wTot, "kN", 1)
            value("Gaya geser dasar seismik", "V = Cs·W", v, "kN", 1)
            value("Eksponen distribusi", "k", kExp, "", 2)
            note("Distribusi vertikal Fx = Cvx·V, Cvx = wx·hx^k / Σ(wi·hi^k), sama untuk arah x dan y.")
            table(listOf("Tingkat", "z (m)", "W (kN)", "Fx (kN)", "Vx tingkat (kN)"), (n - 1 downTo 0).map { k ->
                listOf(if (k == n - 1) "Atap" else "Lantai ${k + 2}", fmt(z[k]), fmt(wLevel[k], 1), fmt(fx[k], 1), fmt(storyV[k], 1))
            })
        }

        // ---------- Angin ----------
        val kd = 0.85; val g = 0.85
        fun kz(zz: Double) = 2.01 * (max(zz, 4.57) / i.exposure.zg).pow(2 / i.exposure.alpha)
        fun qz(zz: Double) = 0.613 * kz(zz) * kd * i.windV * i.windV / 1000 // kN/m²
        fun cpLee(lOverB: Double) = when { lOverB <= 1 -> -0.5; lOverB >= 4 -> -0.2; lOverB <= 2 -> -0.5 + 0.2 * (lOverB - 1); else -> -0.3 + 0.05 * (lOverB - 2) }
        val qh = qz(hn)
        val windF = Array(2) { DoubleArray(n) }
        rb.section("4. Beban Angin (W), SNI 1727:2020 Prosedur Pengarah") {
            value("Kecepatan angin dasar", "V", i.windV, "m/s", 1)
            text("Kategori eksposur", "", i.exposure.name)
            value("Faktor arah angin", "Kd", kd, "", 2)
            value("Faktor topografi / elevasi tanah", "Kzt; Ke", 1.0, "", 2)
            value("Faktor efek tiupan angin (bangunan kaku)", "G", g, "", 2)
            value("Koefisien tekanan dinding di sisi angin datang", "Cp", 0.8, "", 2)
            note("Tekanan velositas qz = 0.613·Kz·Kzt·Kd·Ke·V² (N/m²), Kz = 2.01·(z/zg)^(2/α), z ≥ 4.57 m. Tekanan internal saling meniadakan untuk gaya lateral total.")
            value("Tekanan velositas di puncak", "qh", qh, "kN/m²", 3)
            for ((d, name) in listOf(0 to "x", 1 to "y")) {
                val b = if (d == 0) ly else lx
                val l = if (d == 0) lx else ly
                val cpl = cpLee(l / b)
                value("Angin arah $name: lebar bidang tangkap B, panjang L", "B; L/B", b, "m; L/B = ${fmt(l / b)}", 2)
                value("Koefisien dinding di sisi angin pergi", "Cp,lee", cpl, "", 2)
                for (k in 0 until n) {
                    val trib = hs[k] / 2 + if (k < n - 1) hs[k + 1] / 2 else 0.0
                    windF[d][k] = (qz(z[k]) * g * 0.8 + qh * g * abs(cpl)) * b * trib
                }
            }
            table(listOf("Tingkat", "z (m)", "qz (kN/m²)", "Fw,x (kN)", "Fw,y (kN)"), (n - 1 downTo 0).map { k ->
                listOf(if (k == n - 1) "Atap" else "Lantai ${k + 2}", fmt(z[k]), fmt(qz(z[k]), 3), fmt(windF[0][k], 1), fmt(windF[1][k], 1))
            })
            value("Gaya geser dasar angin arah x", "ΣFw,x", windF[0].sum(), "kN", 1)
            value("Gaya geser dasar angin arah y", "ΣFw,y", windF[1].sum(), "kN", 1)
        }

        // ---------- Gaya pada kolom yang ditinjau (lantai dasar) ----------
        val pos = i.position
        val tribX = if (pos.extX) i.sx / 2 else i.sx
        val tribY = if (pos.extY) i.sy / 2 else i.sy
        val at = tribX * tribY
        val pD = at * (qDfloor * (n - 1) + qDroof) + (0 until n).sumOf { colW(hs[it]) }
        val pL = at * (qL * (n - 1) + i.roofLive)

        /** Metode portal: geser, momen dasar, aksial akibat guling di kolom lantai dasar. */
        data class Lat(val v: Double, val m: Double, val p: Double)
        fun portal(forces: List<Double>, dirX: Boolean): Lat {
            val nFrames = if (dirX) i.ncy else i.ncx
            val nIn = if (dirX) i.ncx else i.ncy
            val ext = if (dirX) pos.extX else pos.extY
            val lFrame = if (dirX) lx else ly
            val vBase = forces.sum() / nFrames
            val vc = if (ext) vBase / (2 * (nIn - 1)) else vBase / (nIn - 1)
            val m = vc * 0.6 * hs[0]
            val otm = forces.indices.sumOf { forces[it] * z[it] } / nFrames
            val p = if (ext) otm / lFrame else 0.0
            return Lat(vc, m, p)
        }
        val ex = portal(fx, true); val ey = portal(fx, false)
        val wx = portal(windF[0].toList(), true); val wy = portal(windF[1].toList(), false)

        val combos = mutableListOf<LoadCombo>()
        rb.section("5. Gaya pada Kolom yang Ditinjau (lantai dasar)") {
            text("Posisi kolom", "", pos.label)
            value("Luas tributari", "At = ${fmt(tribX)} × ${fmt(tribY)}", at, "m²")
            value("Gaya aksial beban mati", "PD = At·(qD·(n−1) + qD,atap) + berat kolom", pD, "kN", 1)
            value("Gaya aksial beban hidup", "PL = At·(qL·(n−1) + qLr)", pL, "kN", 1)
            note("Gaya lateral dibagi ke portal dengan metode portal: kolom tepi menerima setengah geser kolom dalam; titik belok kolom lantai dasar 0.6h dari dasar; gaya aksial akibat guling hanya pada kolom tepi portal.")
            table(listOf("Beban", "V (kN)", "M dasar (kNm)", "P guling (kN)"), listOf(
                listOf("Gempa arah x (Ex)", fmt(ex.v), fmt(ex.m), fmt(ex.p)),
                listOf("Gempa arah y (Ey)", fmt(ey.v), fmt(ey.m), fmt(ey.p)),
                listOf("Angin arah x (Wx)", fmt(wx.v), fmt(wx.m), fmt(wx.p)),
                listOf("Angin arah y (Wy)", fmt(wy.v), fmt(wy.m), fmt(wy.p)),
            ))
            note("Gaya lateral arah x melentur kolom terhadap sumbu y (Muy, Vux); arah y terhadap sumbu x (Mux, Vuy).")
        }

        rb.section("6. Kombinasi Beban (SNI 1727:2020 Ps. 2.3 dan SNI 1726:2019 Ps. 4.2.2)") {
            note("Pengaruh gempa E = ρ·QE ± 0.2·SDS·D; arah ortogonal 100% + 30%.")
            fun add(name: String, p: Double, mx: Double, my: Double, vx: Double, vy: Double) {
                combos += LoadCombo(name, p, mx, my, vx, vy)
            }
            add("1.4D", 1.4 * pD, 0.0, 0.0, 0.0, 0.0)
            add("1.2D + 1.6L", 1.2 * pD + 1.6 * pL, 0.0, 0.0, 0.0, 0.0)
            for ((tag, fX, fY) in listOf(Triple("Ex + 0.3Ey", 1.0, 0.3), Triple("0.3Ex + Ey", 0.3, 1.0))) {
                val mx = rho * (fY * ey.m); val my = rho * (fX * ex.m)
                val vx = rho * fX * ex.v; val vy = rho * fY * ey.v
                val pe = rho * (fX * ex.p + fY * ey.p)
                add("(1.2+0.2SDS)D + L + $tag", (1.2 + 0.2 * sds) * pD + pL + pe, mx, my, vx, vy)
                add("(0.9−0.2SDS)D − ($tag)", (0.9 - 0.2 * sds) * pD - pe, mx, my, vx, vy)
            }
            for ((tag, w) in listOf("Wx" to wx, "Wy" to wy)) {
                val isX = tag == "Wx"
                val mx = if (isX) 0.0 else w.m; val my = if (isX) w.m else 0.0
                val vx = if (isX) w.v else 0.0; val vy = if (isX) 0.0 else w.v
                add("1.2D + L + $tag", 1.2 * pD + pL + w.p, mx, my, vx, vy)
                add("0.9D − ($tag)", 0.9 * pD - w.p, mx, my, vx, vy)
            }
            table(listOf("Kombinasi", "Pu (kN)", "Mux (kNm)", "Muy (kNm)", "Vux (kN)", "Vuy (kN)"),
                combos.map { listOf(it.name, fmt(it.pu, 1), fmt(it.mux), fmt(it.muy), fmt(it.vux), fmt(it.vuy)) })
        }
        val footing = combos.maxBy { it.pu }

        // ---------- Balok ----------
        var beam = BeamForces(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        rb.section("7. Gaya Dalam Balok (lantai 2), Metode Koefisien SNI 2847:2019 Ps. 6.5") {
            val l = if (i.beamAlongX) i.sx else i.sy           // bentang as balok
            val lp = if (i.beamAlongX) i.sy else i.sx          // bentang panel tegak lurus balok
            val colAlong = (if (i.beamAlongX) i.colB else i.colH) / 1000
            val ln = l - colAlong
            val nSpan = if (i.beamAlongX) i.ncx - 1 else i.ncy - 1
            text("Balok yang ditinjau", "", "${if (i.beamAlongX) "Arah x" else "Arah y"}, ${if (i.beamEdge) "balok tepi" else "balok dalam"}, ${if (i.beamEndSpan) "bentang ujung" else "bentang dalam"}")
            value("Bentang as / bentang bersih", "l; ln = l − kolom", l, "m; ln = ${fmt(ln)} m")
            val lShort = min(l, lp); val lLong = max(l, lp)
            val panels = if (i.beamEdge) 1.0 else 2.0
            val coefTrib = if (l >= lp) lShort / 2 * (1 - (lShort / lLong).pow(2) / 3) else lShort / 3
            note(if (l >= lp) "Beban pelat ke balok berbentuk trapesium; lebar ekivalen momen = lx/2·[1 − ⅓(lx/ly)²] per panel."
                 else "Beban pelat ke balok berbentuk segitiga; lebar ekivalen momen = lx/3 per panel.")
            val bEq = value("Lebar ekivalen pelat yang dipikul", "be = ${fmt(panels, 0)} × ${fmt(coefTrib, 3)}", panels * coefTrib, "m", 3)
            val self = value("Berat sendiri balok", "b·(h − t)·wc", i.beamB / 1000 * max(0.0, i.beamH - i.slab) / 1000 * i.wc, "kN/m", 3)
            val wD = value("Beban mati balok", "wD = (pelat + SIDL + dinding)·be + berat balok", (slabW + i.sidl + i.wall) * bEq + self, "kN/m", 3)
            val wL = value("Beban hidup balok", "wL = qL·be", qL * bEq, "kN/m", 3)
            val wu1 = value("", "wu1 = 1.2wD + 1.6wL", 1.2 * wD + 1.6 * wL, "kN/m", 3)
            val wuE = value("", "wuE = (1.2 + 0.2SDS)wD + 1.0wL", (1.2 + 0.2 * sds) * wD + wL, "kN/m", 3)
            val wu2 = value("Beban gravitasi untuk geser kapasitas (tab Balok)", "wu = 1.2wD + 1.0wL", 1.2 * wD + wL, "kN/m", 3)
            val cNeg = when { !i.beamEndSpan -> 11.0; nSpan <= 2 -> 9.0; else -> 10.0 }
            val cPos = if (i.beamEndSpan) 14.0 else 16.0
            val cV = if (i.beamEndSpan) 1.15 else 1.0
            note("Koefisien: momen negatif tumpuan wu·ln²/${fmt(cNeg, 0)}, momen positif lapangan wu·ln²/${fmt(cPos, 0)}, geser ${fmt(cV, 2)}·wu·ln/2 (Tabel 6.5.2 dan 6.5.4). Syarat: ≥ 2 bentang hampir sama, beban merata, L ≤ 3D.")
            // Momen gempa balok dari metode portal (joint lantai 2)
            val nFrames = if (i.beamAlongX) i.ncy else i.ncx
            val nIn = if (i.beamAlongX) i.ncx else i.ncy
            val v1 = storyV[0] / nFrames / (2 * (nIn - 1))
            val v2 = (if (n > 1) storyV[1] else 0.0) / nFrames / (2 * (nIn - 1))
            val hAbove = if (n > 1) hs[1] else 0.0
            val mE = value("Momen gempa balok di muka joint (metode portal)", "ME = Vtepi,1·0.4h1 + Vtepi,2·h2/2", v1 * 0.4 * hs[0] + v2 * hAbove / 2, "kNm")
            val mGneg1 = wu1 * ln * ln / cNeg
            val mGnegE = wuE * ln * ln / cNeg
            val muNegS = value("Mu⁻ tumpuan", "maks(wu1·ln²/${fmt(cNeg, 0)}; wuE·ln²/${fmt(cNeg, 0)} + ρ·ME)", max(mGneg1, mGnegE + rho * mE), "kNm")
            val wDmin = (0.9 - 0.2 * sds) * wD
            val muPosS = value("Mu⁺ tumpuan (gempa membalik momen)", "maks(0; ρ·ME − (0.9 − 0.2SDS)wD·ln²/${fmt(cNeg, 0)})", max(0.0, rho * mE - wDmin * ln * ln / cNeg), "kNm")
            val muPosF = value("Mu⁺ lapangan", "maks(wu1; wuE)·ln²/${fmt(cPos, 0)}", max(wu1, wuE) * ln * ln / cPos, "kNm")
            value("Mu⁻ lapangan", "", 0.0, "kNm")
            val vE = 2 * rho * mE / ln
            val vuS = value("Vu tumpuan", "maks(${fmt(cV, 2)}·wu1·ln/2; ${fmt(cV, 2)}·wuE·ln/2 + 2ρME/ln)", max(cV * wu1 * ln / 2, cV * wuE * ln / 2 + vE), "kN")
            val x = 2 * i.beamH / 1000
            val vuF = value("Vu lapangan (2h dari muka tumpuan)", "maks(wu1; wuE)·(${fmt(cV, 2)}·ln/2 − 2h) + 2ρME/ln", max(0.0, max(wu1, wuE) * (cV * ln / 2 - x)) + vE, "kN")
            note("Torsi Tu tidak dihitung di sini (balok tepi dapat menerima torsi kompatibilitas dari pelat); isi manual bila perlu.")
            beam = BeamForces(muNegS, muPosS, muPosF, 0.0, vuS, vuF, wu2, ln)
        }
        rb.section("8. Ringkasan") {
            text("Pu maksimum", footing.name, fmt(footing.pu, 1) + " kN")
            val mMax = combos.maxBy { max(it.mux, it.muy) }
            text("Momen maksimum", mMax.name, "Mux ${fmt(mMax.mux)} / Muy ${fmt(mMax.muy)} kNm")
            text("Gaya geser dasar gempa", "V", fmt(v, 1) + " kN (${fmt(100 * v / wTot)}% W)")
            note("Hasil ini adalah perkiraan untuk pra-desain gedung beraturan. Untuk desain akhir gunakan analisis struktur 3D, cek ketidakberaturan, simpangan antar lantai dan efek P-Δ.")
        }
        return LoadResult(rb.build(), combos, footing, v, sds, sd1, wTot, beam)
    }
}
