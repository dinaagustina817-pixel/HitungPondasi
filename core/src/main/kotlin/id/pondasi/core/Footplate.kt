package id.pondasi.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

/** Sumber daya dukung tanah izin. */
sealed interface BearingSource {
    /** Dari data SPT (Meyerhof, revisi Bowles, penurunan 25 mm). N diambil rata-rata Df … Df + B. */
    data class Spt(val layers: List<SoilLayer>, val nOverride: Double? = null) : BearingSource
    /** Daya dukung izin dimasukkan langsung, kN/m2. */
    data class Manual(val qa: Double) : BearingSource
}

/** Tulangan geser (sengkang) pada pelat pondasi. [dia] mm, [fyt] MPa, [sUser] jarak sengkang (mm) atau null = otomatis. */
data class FootingShear(val dia: Double = 10.0, val fyt: Double = 420.0, val sUser: Double? = null)

/**
 * Hasil desain sengkang. Satuan mm. Geser satu arah: sengkang dipasang dari muka kolom ([s0]) sampai tepi
 * pondasi dengan jarak [s] searah bentang dan [legs] kaki berjarak [legSpacing] melintang.
 * Geser pons: [lines] baris keliling kolom, baris pertama [s0] dari muka kolom, jarak antarbaris [s],
 * kaki sepanjang keliling berjarak ≤ [legSpacing].
 */
data class StirrupLayout(val dia: Double, val s: Double, val s0: Double, val legs: Int, val legSpacing: Double, val lines: Int, val reach: Double)

data class FootplateInput(
    val concrete: ConcreteParams = ConcreteParams(),
    val bx: Double, val by: Double,     // kolom, m
    val lx: Double, val ly: Double,     // pondasi, m
    val h: Double,                      // tebal pondasi, m
    val df: Double,                     // kedalaman dasar pondasi, m
    val ws: Double = 17.0,              // berat volume tanah, kN/m3
    val alphaS: Double = 40.0,
    val pu: Double, val mux: Double = 0.0, val muy: Double = 0.0,
    val bearing: BearingSource,
    val dPrime: Double = 0.075,         // m
    val sFlexX: Double? = null, val sFlexY: Double? = null,
    /** null = tanpa tulangan geser (geser dipikul beton saja). */
    val shear: FootingShear? = null,
)

data class FootplateResult(
    val qa: Double, val qmax: Double, val qmin: Double,
    val vux: Double, val phiVcx: Double, val vuy: Double, val phiVcy: Double,
    val vup: Double, val phiVnp: Double,
    val flexX: FlexureResult, val flexY: FlexureResult,
    val allOk: Boolean,
    val report: Report,
    val stirrupX: StirrupLayout? = null, val stirrupY: StirrupLayout? = null, val stirrupPunch: StirrupLayout? = null,
)

object FootplateCalculator {

    /** qa (kN/m2) dari N-SPT, Meyerhof (1956) revisi Bowles. */
    fun qaSpt(n: Double, b: Double, df: Double): Double {
        val kd = min(1 + 0.33 * df / b, 1.33)
        return if (b <= 1.2) n / 0.05 * kd else n / 0.08 * ((b + 0.3) / b).let { it * it } * kd
    }

    fun calculate(i: FootplateInput): FootplateResult {
        val p = i.concrete
        val rb = ReportBuilder("PERHITUNGAN PONDASI TELAPAK (FOOTPLATE)")
        val z = (i.df - i.h).coerceAtLeast(0.0)
        val ok = mutableListOf<Boolean>()

        rb.section("DATA") {
            value("Kuat tekan beton", "fc'", p.fc, "MPa", 1)
            value("Kuat leleh baja tulangan", "fy", p.fy, "MPa", 0)
            value("Berat beton bertulang", "wc", p.wc, "kN/m³", 1)
            value("Lebar kolom arah x", "bx", i.bx, "m")
            value("Lebar kolom arah y", "by", i.by, "m")
            value("Lebar pondasi arah x", "Lx", i.lx, "m")
            value("Lebar pondasi arah y", "Ly", i.ly, "m")
            value("Tebal pondasi", "h", i.h, "m")
            value("Kedalaman dasar pondasi", "Df", i.df, "m")
            value("Tebal tanah di atas pondasi", "z = Df − h", z, "m")
            value("Berat volume tanah", "ws", i.ws, "kN/m³", 1)
            value("Posisi kolom (dalam = 40, tepi = 30, sudut = 20)", "αs", i.alphaS, "", 0)
            value("Gaya aksial terfaktor", "Pu", i.pu, "kN")
            value("Momen arah x terfaktor", "Mux", i.mux, "kNm")
            value("Momen arah y terfaktor", "Muy", i.muy, "kNm")
        }

        var qa = 0.0
        rb.section("1. DAYA DUKUNG TANAH IZIN") {
            when (val b = i.bearing) {
                is BearingSource.Manual -> qa = value("Daya dukung tanah izin (input)", "qa", b.qa, "kN/m²")
                is BearingSource.Spt -> {
                    val B = min(i.lx, i.ly)
                    note("Menurut Meyerhof (1956), revisi Bowles, untuk penurunan izin 25 mm :")
                    note("B ≤ 1.2 m : qa = N/0.05 · Kd      B > 1.2 m : qa = N/0.08 · [(B + 0.3)/B]² · Kd")
                    val nAuto = PileCalculator.averageN(b.layers, i.df, i.df + B)
                    val n = value("N-SPT rata-rata Df s.d. Df + B", if (b.nOverride != null) "N (input)" else "N = Σ(Li·N)/ΣLi", b.nOverride ?: nAuto)
                    value("Lebar pondasi terkecil", "B", B, "m")
                    value("Faktor kedalaman", "Kd = 1 + 0.33·Df/B ≤ 1.33", min(1 + 0.33 * i.df / B, 1.33), "", 3)
                    qa = value("Daya dukung tanah izin", "qa", qaSpt(n, B, i.df), "kN/m²")
                }
            }
        }

        var qmax = 0.0; var qmin = 0.0; var q = 0.0
        rb.section("2. KONTROL TEGANGAN TANAH") {
            val a = value("Luas dasar pondasi", "A = Lx · Ly", i.lx * i.ly, "m²", 3)
            val wx = value("Tahanan momen arah x", "Wx = 1/6 · Ly · Lx²", i.ly * i.lx * i.lx / 6, "m³", 3)
            val wy = value("Tahanan momen arah y", "Wy = 1/6 · Lx · Ly²", i.lx * i.ly * i.ly / 6, "m³", 3)
            q = value("Tekanan akibat berat pondasi dan tanah", "q = h·wc + z·ws", i.h * p.wc + z * i.ws, "kN/m²")
            val ex = value("Eksentrisitas arah x", "ex = Mux / Pu", if (i.pu > 0) i.mux / i.pu else 0.0, "m", 3)
            val ey = value("Eksentrisitas arah y", "ey = Muy / Pu", if (i.pu > 0) i.muy / i.pu else 0.0, "m", 3)
            ok += check("Kontrol eksentrisitas arah x (ex ≤ Lx/6)", abs(ex), "≤", i.lx / 6, abs(ex) <= i.lx / 6, "m", digits = 3)
            ok += check("Kontrol eksentrisitas arah y (ey ≤ Ly/6)", abs(ey), "≤", i.ly / 6, abs(ey) <= i.ly / 6, "m", digits = 3)
            qmax = value("Tegangan tanah maksimum", "qmax = Pu/A + Mux/Wx + Muy/Wy + q", i.pu / a + abs(i.mux) / wx + abs(i.muy) / wy + q, "kN/m²")
            qmin = value("Tegangan tanah minimum", "qmin = Pu/A − Mux/Wx − Muy/Wy + q", i.pu / a - abs(i.mux) / wx - abs(i.muy) / wy + q, "kN/m²")
            ok += check("Kontrol qmax ≤ qa", qmax, "≤", qa, qmax <= qa, "kN/m²")
            ok += check("Kontrol qmin ≥ 0", qmin, "≥", 0.0, qmin >= 0, "kN/m²", okText = "AMAN (OK) – tidak ada tegangan tarik", ngText = "TERJADI TEGANGAN TARIK")
        }

        val d = i.h - i.dPrime
        val betaC = maxOf(i.bx, i.by) / minOf(i.bx, i.by)

        val sh = i.shear
        val sqfc = sqrt(p.fc)
        val dmmAll = d * 1000
        fun SectionBuilder.depthChecks(punch: Boolean): Boolean {
            var good = check("Syarat tebal efektif agar sengkang efektif, d ≥ 150 mm (Ps. 22.6.7.1)", dmmAll, "≥", 150.0, dmmAll >= 150, "mm", digits = 0)
            if (punch) good = check("Syarat d ≥ 16·Øs (Ps. 22.6.7.1)", dmmAll, "≥", 16 * sh!!.dia, dmmAll >= 16 * sh.dia, "mm", digits = 0) && good
            return good
        }
        fun floor10(v: Double) = max(50.0, floor(v / 10) * 10)
        var stX: StirrupLayout? = null; var stY: StirrupLayout? = null; var stP: StirrupLayout? = null

        fun oneWay(title: String, isX: Boolean): Pair<Double, Double> {
            var vu = 0.0; var phiVc = 0.0
            rb.section(title) {
                val L = if (isX) i.lx else i.ly
                val Lo = if (isX) i.ly else i.lx
                val col = if (isX) i.bx else i.by
                val s = if (isX) "x" else "y"
                value("Jarak pusat tulangan thd. sisi luar beton", "d'", i.dPrime, "m", 3)
                value("Tebal efektif pondasi", "d = h − d'", d, "m", 3)
                val ax = value("Jarak bidang kritis thd. sisi luar", "a$s = (L$s − b$s − d)/2", (L - col - d) / 2, "m", 4)
                val qx = value("Tegangan tanah pada bidang kritis", "q$s = qmin + (L$s − a$s)/L$s · (qmax − qmin)", qmin + (L - ax) / L * (qmax - qmin), "kN/m²")
                vu = value("Gaya geser arah $s", "Vu$s = [(q$s + qmax)/2 − q] · a$s · L${if (isX) "y" else "x"}", ((qx + qmax) / 2 - q) * ax * Lo, "kN")
                val b = value("Lebar bidang geser", "b = L${if (isX) "y" else "x"}", Lo * 1000, "mm", 0)
                val dmm = value("Tebal efektif", "d", d * 1000, "mm", 0)
                value("Rasio sisi panjang thd. sisi pendek kolom", "βc", betaC, "", 3)
                val vc = Concrete.shearVc(this, p.fc, betaC, i.alphaS, b, dmm)
                value("Faktor reduksi kekuatan geser", "φ", p.phiShear)
                phiVc = value("Kuat geser pondasi", "φ · Vc", p.phiShear * vc, "kN")
                if (vu <= phiVc || sh == null) {
                    ok += check("Kontrol geser arah $s (Vu ≤ φ·Vc)", vu, "≤", phiVc, vu <= phiVc, "kN")
                    if (sh != null) note("Beton saja sudah cukup → tulangan geser arah $s tidak diperlukan.")
                } else {
                    note("Vu > φ·Vc → dipasang tulangan geser (sengkang) Ø${fmt(sh.dia, 0)}, fyt = ${fmt(sh.fyt, 0)} MPa (Ps. 22.5.10).")
                    ok += depthChecks(false)
                    val vc2 = value("Kuat geser beton bila ada sengkang (Ps. 22.5.5.1)", "Vc = min(0.17·√fc'·b·d·10⁻³; Vc di atas)", min(0.17 * sqfc * b * dmm / 1000, vc), "kN")
                    val vs = value("Kuat geser yang dipikul sengkang", "Vs = Vu/φ − Vc", max(0.0, vu / p.phiShear - vc2), "kN")
                    val vsMax = value("Batas kuat geser sengkang (Ps. 22.5.1.2)", "Vs,maks = 0.66·√fc'·b·d·10⁻³", 0.66 * sqfc * b * dmm / 1000, "kN")
                    ok += check("Kontrol Vs ≤ Vs,maks (jika NG perbesar tebal)", vs, "≤", vsMax, vs <= vsMax, "kN")
                    val sMax = value("Jarak sengkang maksimum (Ps. 9.7.6.2.2)",
                        if (vs > 0.33 * sqfc * b * dmm / 1000) "smax = min(d/4; 300)" else "smax = min(d/2; 600)",
                        if (vs > 0.33 * sqfc * b * dmm / 1000) min(dmm / 4, 300.0) else min(dmm / 2, 600.0), "mm", 0)
                    val ab = PI / 4 * sh.dia * sh.dia
                    val stMax = value("Jarak kaki sengkang melintang maksimum (Ps. 9.7.6.2.2)", "st ≤ min(d; 600)", min(dmm, 600.0), "mm", 0)
                    val legs = max(ceil((b - 150) / stMax).toInt() + 1, ceil(vs * 1000 * floor10(sMax) / (ab * sh.fyt * dmm)).toInt())
                    value("Jumlah kaki sengkang selebar b (agar s ≈ smax)", "n = maks[(b − 150)/st + 1; Vs·smax/(Ab·fyt·d)]", legs.toDouble(), "kaki", 0)
                    val st = value("Jarak kaki sengkang melintang", "st = (b − 150)/(n − 1)", (b - 150) / max(1, legs - 1), "mm", 0)
                    val av = value("Luas tulangan geser satu baris", "Av = n·π/4·Øs²", legs * ab, "mm²", 0)
                    val sReq = value("Jarak sengkang perlu", "s = Av·fyt·d/(Vs·10³)", av * sh.fyt * dmm / (vs * 1000), "mm", 0)
                    val sUse = value("Jarak sengkang digunakan", if (sh.sUser == null) "s (otomatis)" else "s (input)", sh.sUser ?: floor10(min(sReq, sMax)), "mm", 0)
                    phiVc = value("Kuat geser rencana dengan sengkang", "φ·Vn = φ·(Vc + Av·fyt·d/s·10⁻³)", p.phiShear * (vc2 + av * sh.fyt * dmm / sUse / 1000), "kN")
                    ok += check("Kontrol geser arah $s (Vu ≤ φ·Vn)", vu, "≤", phiVc, vu <= phiVc, "kN")
                    ok += check("Kontrol jarak sengkang", sUse, "≤", sMax, sUse <= sMax, "mm", digits = 0)
                    val reach = (L - col) / 2 * 1000
                    text("Digunakan sengkang arah $s", "", "Ø${fmt(sh.dia, 0)}-${fmt(sUse, 0)}, $legs kaki @ ${fmt(st, 0)} mm, dari muka kolom s.d. tepi (${fmt(reach, 0)} mm) di kedua sisi")
                    val lay = StirrupLayout(sh.dia, sUse, min(dmm / 2, sUse) / 2, legs, st, 0, reach)
                    if (isX) stX = lay else stY = lay
                }
            }
            return vu to phiVc
        }
        val (vux, phiVcx) = oneWay("3. TINJAUAN GESER ARAH X", true)
        val (vuy, phiVcy) = oneWay("4. TINJAUAN GESER ARAH Y", false)

        var vup = 0.0; var phiVnp = 0.0
        rb.section("5. TINJAUAN GESER DUA ARAH (PONS)") {
            value("Tebal efektif pondasi", "d", d, "m", 3)
            val cx = value("Lebar bidang geser pons arah x", "cx = bx + d", i.bx + d, "m", 3)
            val cy = value("Lebar bidang geser pons arah y", "cy = by + d", i.by + d, "m", 3)
            vup = value("Gaya geser pons", "Vup = (Lx·Ly − cx·cy) · [(qmax + qmin)/2 − q]", (i.lx * i.ly - cx * cy) * ((qmax + qmin) / 2 - q), "kN")
            val ap = value("Luas bidang geser pons", "Ap = 2 · (cx + cy) · d", 2 * (cx + cy) * d, "m²", 4)
            val bp = value("Lebar bidang geser pons", "bp = 2 · (cx + cy)", 2 * (cx + cy), "m", 3)
            value("Rasio sisi panjang thd. sisi pendek kolom", "βc", betaC, "", 3)
            val fp = Concrete.punchingFp(this, p.fc, betaC, i.alphaS, d, bp)
            value("Faktor reduksi kekuatan geser pons", "φ", p.phiShear)
            phiVnp = value("Kuat geser pons", "φ · Vnp = φ · Ap · fp · 10³", p.phiShear * ap * fp * 1000, "kN")
            if (vup <= phiVnp || sh == null) {
                ok += check("Kontrol geser pons (Vup ≤ φ·Vnp)", vup, "≤", phiVnp, vup <= phiVnp, "kN")
                if (sh != null) note("Beton saja sudah cukup → tulangan geser pons tidak diperlukan.")
            } else {
                note("Vup > φ·Vnp → dipasang sengkang keliling kolom Ø${fmt(sh.dia, 0)}, fyt = ${fmt(sh.fyt, 0)} MPa (Ps. 22.6.7 & 8.7.6).")
                ok += depthChecks(true)
                val bo = bp * 1000; val dm = dmmAll
                val vcS = value("Kuat geser beton bila ada sengkang (Tabel 22.6.6.1)", "Vc = min(0.17·√fc'·bo·d·10⁻³; Ap·fp·10³)",
                    min(0.17 * sqfc * bo * dm / 1000, ap * fp * 1000), "kN")
                val vnMax = value("Batas kuat geser nominal (Tabel 22.6.6.2)", "Vn,maks = 0.5·√fc'·bo·d·10⁻³", 0.5 * sqfc * bo * dm / 1000, "kN")
                ok += check("Kontrol Vup ≤ φ·Vn,maks (jika NG perbesar tebal)", vup, "≤", p.phiShear * vnMax, vup <= p.phiShear * vnMax, "kN")
                val vs = value("Kuat geser yang dipikul sengkang", "Vs = Vup/φ − Vc", max(0.0, vup / p.phiShear - vcS), "kN")
                val sMax = value("Jarak baris sengkang maksimum (Ps. 8.7.6.3)", "smax = d/2", dm / 2, "mm", 0)
                val ab = PI / 4 * sh.dia * sh.dia
                val legs = max(ceil(bo / dm).toInt(), ceil(vs * 1000 * floor10(sMax) / (ab * sh.fyt * dm)).toInt())
                value("Jumlah kaki sengkang per baris keliling (agar s ≈ d/2)", "n = maks[bo/d; Vs·smax/(Ab·fyt·d)]", legs.toDouble(), "kaki", 0)
                val st = value("Jarak kaki sengkang sepanjang keliling (≤ d, Ps. 8.7.6.3)", "st = bo/n", bo / legs, "mm", 0)
                val av = value("Luas tulangan geser satu baris keliling", "Av = n·π/4·Øs²", legs * ab, "mm²", 0)
                val sReq = value("Jarak baris sengkang perlu", "s = Av·fyt·d/(Vs·10³)", av * sh.fyt * dm / (vs * 1000), "mm", 0)
                val sUse = value("Jarak baris sengkang digunakan", if (sh.sUser == null) "s (otomatis)" else "s (input)", sh.sUser ?: floor10(min(sReq, sMax)), "mm", 0)
                val s0 = value("Baris pertama dari muka kolom (≤ d/2)", "s0 = min(d/2; s)", min(dm / 2, sUse), "mm", 0)
                phiVnp = value("Kuat geser pons rencana dengan sengkang", "φ·Vn = φ·(Vc + Av·fyt·d/s·10⁻³)", p.phiShear * min(vcS + av * sh.fyt * dm / sUse / 1000, vnMax), "kN")
                ok += check("Kontrol geser pons (Vup ≤ φ·Vn)", vup, "≤", phiVnp, vup <= phiVnp, "kN")
                ok += check("Kontrol jarak baris sengkang", sUse, "≤", sMax, sUse <= sMax, "mm", digits = 0)
                // Penampang kritis di luar daerah sengkang (Ps. 22.6.4.2): d/2 dari baris terluar, vc = 0.17√fc'
                note("Penampang kritis luar: d/2 di luar baris sengkang terluar, Vc = 0.17·√fc'·bo,luar·d (Ps. 22.6.4.2, Tabel 22.6.6.1).")
                val qn = (qmax + qmin) / 2 - q
                val bxm = i.bx * 1000; val bym = i.by * 1000
                val edgeMax = min(i.lx - i.bx, i.ly - i.by) / 2 * 1000
                var n = 1; var found = false; var rOut = 0.0; var vuOut = 0.0; var capOut = 0.0; var boOut = 0.0
                while (true) {
                    rOut = s0 + (n - 1) * sUse + dm / 2
                    if (rOut - dm / 2 > edgeMax) break
                    boOut = 2 * (bxm + bym) + 2 * PI * rOut
                    val ain = (bxm * bym + 2 * rOut * (bxm + bym) + PI * rOut * rOut) / 1e6
                    vuOut = max(0.0, (i.lx * i.ly - ain) * qn)
                    capOut = p.phiShear * 0.17 * sqfc * boOut * dm / 1000
                    if (vuOut <= capOut || rOut >= edgeMax) { found = vuOut <= capOut || rOut >= edgeMax; break }
                    n++
                }
                value("Jumlah baris sengkang", "nb", n.toDouble(), "baris", 0)
                value("Jarak baris terluar dari muka kolom", "x = s0 + (nb − 1)·s", s0 + (n - 1) * sUse, "mm", 0)
                value("Keliling penampang kritis luar", "bo,luar = 2(bx + by) + 2π·(x + d/2)", boOut, "mm", 0)
                ok += check("Kontrol penampang kritis luar (Vu,luar ≤ φ·0.17·√fc'·bo,luar·d)", vuOut, "≤", capOut, found, "kN",
                    ngText = "TIDAK AMAN – perbesar tebal / pondasi")
                text("Digunakan sengkang pons", "", "Ø${fmt(sh.dia, 0)}, $legs kaki per baris, $n baris: ${fmt(s0, 0)} + ${n - 1}×${fmt(sUse, 0)} mm dari muka kolom")
                stP = StirrupLayout(sh.dia, sUse, s0, legs, st, n, s0 + (n - 1) * sUse)
            }
        }

        fun flex(title: String, isX: Boolean, sIn: Double?): FlexureResult {
            lateinit var r: FlexureResult
            rb.section(title) {
                val L = if (isX) i.lx else i.ly
                val Lo = if (isX) i.ly else i.lx
                val col = if (isX) i.bx else i.by
                val s = if (isX) "x" else "y"
                val ax = value("Jarak tepi kolom thd. sisi luar pondasi", "a$s = (L$s − b$s)/2", (L - col) / 2, "m", 3)
                val qx = value("Tegangan tanah pada muka kolom", "q$s = qmin + (L$s − a$s)/L$s · (qmax − qmin)", qmin + (L - ax) / L * (qmax - qmin), "kN/m²")
                val mu = value("Momen yang terjadi pada pondasi", "Mu$s = ½ · a$s² · [q$s − q + ⅔ · (qmax − q$s)] · L${if (isX) "y" else "x"}",
                    0.5 * ax * ax * (qx - q + 2.0 / 3 * (qmax - qx)) * Lo, "kNm")
                r = Concrete.flexure(this, p, mu, Lo * 1000, i.h * 1000, i.dPrime * 1000, sIn)
                ok += r.ok
            }
            return r
        }
        val fx = flex("6.1 TULANGAN LENTUR ARAH X", true, i.sFlexX)
        val fy = flex("6.2 TULANGAN LENTUR ARAH Y", false, i.sFlexY)

        if (stX != null || stY != null || stP != null) rb.section("7. CATATAN TULANGAN GESER") {
            note("Sengkang berkait 135° (atau sengkang tertutup) harus mengait tulangan lentur bawah dan tulangan atas; pasang tulangan atas minimal tulangan susut (ρ = 0.0018).")
            note("Ujung sengkang diangkur penuh sesuai Ps. 25.7.1; tinggi sengkang = h − selimut atas − selimut bawah.")
        }
        return FootplateResult(qa, qmax, qmin, vux, phiVcx, vuy, phiVcy, vup, phiVnp, fx, fy, ok.all { it }, rb.build(), stX, stY, stP)
    }

    /**
     * Cari ukuran pondasi bujur sangkar terkecil (kelipatan 0.05 m) dan tebal terkecil (kelipatan 0.05 m)
     * yang memenuhi semua kontrol. Mengembalikan null bila tidak ditemukan sampai 8 m × 1.5 m.
     */
    fun autoSize(base: FootplateInput): FootplateInput? {
        var b = round(maxOf(base.bx, base.by, 0.6) * 20) / 20
        while (b <= 8.0 + 1e-9) {
            var h = 0.3
            while (h <= 1.5 + 1e-9 && h <= base.df) {
                val cand = base.copy(lx = b, ly = b, h = h)
                val r = calculate(cand)
                if (r.allOk) return cand
                // jika tegangan tanah gagal, menambah tebal tidak membantu → perbesar B
                if (r.qmax > r.qa || r.qmin < 0) break
                h = round((h + 0.05) * 100) / 100
            }
            b = round((b + 0.05) * 100) / 100
        }
        return null
    }
}
