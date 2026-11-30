package id.beton.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Kondisi kedua ujung jalur pelat pada satu arah. */
enum class StripEnds(val label: String, val defl: Double, val mField: Double, val mSupport: Double) {
    // defl: koefisien lendutan (×q·l⁴/EI); mField/mSupport: koefisien momen (×q·l²)
    PIN_PIN("Sendi – sendi", 5.0 / 384, 1.0 / 8, 0.0),
    FIX_PIN("Jepit – sendi", 1.0 / 185, 9.0 / 128, 1.0 / 8),
    FIX_FIX("Jepit – jepit", 1.0 / 384, 1.0 / 24, 1.0 / 12),
}

data class SlabInput(
    val project: ProjectInfo = ProjectInfo(),
    val m: Materials = Materials(fc = 25.0, fy = 420.0),
    val lx: Double = 3.0,                // bentang pendek, m
    val ly: Double = 4.0,                // bentang panjang, m
    val h: Double = 120.0,               // mm
    val cover: Double = 20.0,
    val db: Double = 10.0,
    val endsX: StripEnds = StripEnds.FIX_FIX,   // jalur arah x (bentang lx)
    val endsY: StripEnds = StripEnds.FIX_FIX,
    val sdl: Double = 1.5,               // beban mati tambahan, kN/m²
    val ll: Double = 2.5,                // beban hidup, kN/m²
    // Momen input manual (kNm/m), null = metode jalur
    val mlx: Double? = null, val mly: Double? = null, val mtx: Double? = null, val mty: Double? = null,
    val sUserX: Double? = null, val sUserY: Double? = null,
)

data class SlabResult(val input: SlabInput, val qu: Double, val sx: Double, val sy: Double, val report: Report) {
    val allOk get() = report.allOk
}

object SlabCalculator {
    fun calculate(i: SlabInput): SlabResult {
        val rb = ReportBuilder("Perhitungan Pelat Beton Bertulang", i.project)
        val ok = mutableListOf<Boolean>()
        val beta = i.ly / i.lx
        val oneWay = beta > 2
        var qu = 0.0
        var mlx = 0.0; var mly = 0.0; var mtx = 0.0; var mty = 0.0

        rb.section("1. Data Perencanaan") {
            text("Acuan", "", "SNI 2847:2019")
            materials(i.m, withFyt = false)
            value("Bentang pendek", "lx", i.lx, "m")
            value("Bentang panjang", "ly", i.ly, "m")
            value("Tebal pelat", "h", i.h, "mm", 0)
            value("Selimut beton", "cc", i.cover, "mm", 0)
            value("Diameter tulangan", "D", i.db, "mm", 0)
            text("Tumpuan jalur arah x / y", "", "${i.endsX.label} / ${i.endsY.label}")
            value("Rasio bentang", "β = ly/lx", beta, "", 2)
            text("Jenis pelat", "", if (oneWay) "Pelat satu arah (β > 2)" else "Pelat dua arah (β ≤ 2)")
        }

        rb.section("2. Tebal Minimum") {
            val f = 0.4 + i.m.fy / 700
            if (oneWay) {
                val ratio = when (i.endsX) { StripEnds.PIN_PIN -> 20.0; StripEnds.FIX_PIN -> 24.0; StripEnds.FIX_FIX -> 28.0 }
                val hmin = value("Tebal minimum pelat satu arah (Tabel 7.3.1.1)", "hmin = l/${fmt(ratio, 0)}·(0.4 + fy/700)", i.lx * 1000 / ratio * f, "mm", 0)
                ok += check("Kontrol tebal pelat", i.h, "≥", hmin, i.h >= hmin, "mm", okText = "OK", ngText = "HITUNG LENDUTAN", digits = 0)
            } else {
                note("Pelat dua arah dengan balok kaku (αfm > 2), Ps. 8.3.1.2:")
                val hmin = value("", "hmin = ln·(0.8 + fy/1400)/(36 + 9β) ≥ 90", max(90.0, i.ly * 1000 * (0.8 + i.m.fy / 1400) / (36 + 9 * beta)), "mm", 0)
                ok += check("Kontrol tebal pelat", i.h, "≥", hmin, i.h >= hmin, "mm", okText = "OK", ngText = "HITUNG LENDUTAN", digits = 0)
            }
        }

        rb.section("3. Pembebanan") {
            val sw = value("Berat sendiri pelat", "qsw = h·wc", i.h / 1000 * i.m.wc, "kN/m²", 3)
            val d = value("Beban mati total", "qD = qsw + SDL", sw + i.sdl, "kN/m²", 3)
            value("Beban hidup", "qL", i.ll, "kN/m²", 3)
            val q1 = value("", "1.4·qD", 1.4 * d, "kN/m²", 3)
            val q2 = value("", "1.2·qD + 1.6·qL", 1.2 * d + 1.6 * i.ll, "kN/m²", 3)
            qu = value("Beban terfaktor", "qu = maks", max(q1, q2), "kN/m²", 3)
        }

        rb.section("4. Momen Rencana (per meter lebar)") {
            val manual = listOf(i.mlx, i.mly, i.mtx, i.mty).any { it != null }
            if (manual) {
                note("Momen diambil dari input pengguna (hasil analisis struktur).")
                mlx = value("Momen lapangan arah x", "Mlx", i.mlx ?: 0.0, "kNm/m", 3)
                mly = value("Momen lapangan arah y", "Mly", i.mly ?: 0.0, "kNm/m", 3)
                mtx = value("Momen tumpuan arah x", "Mtx", i.mtx ?: 0.0, "kNm/m", 3)
                mty = value("Momen tumpuan arah y", "Mty", i.mty ?: 0.0, "kNm/m", 3)
            } else if (oneWay) {
                note("Pelat satu arah: seluruh beban dipikul jalur arah x (bentang pendek).")
                mlx = value("Momen lapangan", "Mlx = c·qu·lx², c = ${fmt(i.endsX.mField, 4)}", i.endsX.mField * qu * i.lx * i.lx, "kNm/m", 3)
                mtx = value("Momen tumpuan", "Mtx = c·qu·lx², c = ${fmt(i.endsX.mSupport, 4)}", i.endsX.mSupport * qu * i.lx * i.lx, "kNm/m", 3)
            } else {
                note("Metode jalur (Grashof): beban dibagi sehingga lendutan pusat jalur x dan y sama.")
                val kx = i.endsX.defl * i.lx.pow(4); val ky = i.endsY.defl * i.ly.pow(4)
                val qx = value("Beban jalur arah x", "qx = qu·ky·ly⁴/(kx·lx⁴ + ky·ly⁴)", qu * ky / (kx + ky), "kN/m²", 3)
                val qy = value("Beban jalur arah y", "qy = qu − qx", qu - qx, "kN/m²", 3)
                mlx = value("Momen lapangan arah x", "Mlx = c·qx·lx², c = ${fmt(i.endsX.mField, 4)}", i.endsX.mField * qx * i.lx * i.lx, "kNm/m", 3)
                mtx = value("Momen tumpuan arah x", "Mtx = c·qx·lx², c = ${fmt(i.endsX.mSupport, 4)}", i.endsX.mSupport * qx * i.lx * i.lx, "kNm/m", 3)
                mly = value("Momen lapangan arah y", "Mly = c·qy·ly², c = ${fmt(i.endsY.mField, 4)}", i.endsY.mField * qy * i.ly * i.ly, "kNm/m", 3)
                mty = value("Momen tumpuan arah y", "Mty = c·qy·ly², c = ${fmt(i.endsY.mSupport, 4)}", i.endsY.mSupport * qy * i.ly * i.ly, "kNm/m", 3)
                note("Metode jalur tidak memperhitungkan kekakuan puntir pelat, sehingga momen lapangan cenderung konservatif.")
            }
        }

        val rhoMin = if (i.m.fy >= 420) max(0.0018 * 420 / i.m.fy, 0.0014) else 0.0020
        val asMin = rhoMin * 1000 * i.h
        val sMaxMain = if (oneWay) min(3 * i.h, 450.0) else min(2 * i.h, 450.0)
        val sMaxShr = min(5 * i.h, 450.0)
        val dx = i.h - i.cover - i.db / 2
        val dy = dx - i.db
        val ab = Mat.barArea(i.db)

        fun SectionBuilder.reinf(name: String, mu: Double, d: Double, sMax: Double, sUser: Double?): Double {
            note("$name, Mu = ${fmt(mu, 3)} kNm/m, d = ${fmt(d, 0)} mm")
            val rn = mu * 1e6 / (0.9 * 1000 * d * d)
            val inner = 1 - 2 * rn / (0.85 * i.m.fc)
            val rho = if (inner > 0) 0.85 * i.m.fc / i.m.fy * (1 - sqrt(inner)) else Double.NaN
            value("", "Rn = Mu/(φ·b·d²), φ = 0.9", rn, "MPa", 4)
            val asReq = value("Luas tulangan perlu", "As = maks(ρ·b·d; As,min)", max(rho * 1000 * d, asMin), "mm²/m", 0)
            val s = value("Jarak tulangan", if (sUser == null) "s = π/4·D²·1000/As (dibulatkan)" else "s (input)",
                sUser ?: Mat.roundSpacing(ab * 1000 / asReq, sMax, 10.0, 50.0), "mm", 0)
            val asP = ab * 1000 / s
            text("Digunakan", "", "D${fmt(i.db, 0)} - ${fmt(s, 0)}  (As = ${fmt(asP, 0)} mm²/m)")
            val a = asP * i.m.fy / (0.85 * i.m.fc * 1000)
            val c = a / Mat.beta1(i.m.fc)
            val epsT = 0.003 * (d - c) / c
            val phi = Mat.phiFlexAxial(epsT, i.m.epsY, false)
            val phiMn = value("Kuat lentur rencana", "φMn = φ·As·fy·(d − a/2), a = ${fmt(a, 1)} mm, φ = ${fmt(phi, 2)}",
                phi * asP * i.m.fy * (d - a / 2) / 1e6, "kNm/m", 3)
            ok += check("Kontrol lentur", mu, "≤", phiMn, mu <= phiMn + 1e-9, "kNm/m", digits = 3)
            ok += check("Kontrol jarak s ≤ smax", s, "≤", sMax, s <= sMax, "mm", digits = 0)
            ok += check("Kontrol As ≥ As,min", asP, "≥", asMin, asP >= asMin - 1e-6, "mm²/m", digits = 0)
            return s
        }

        var sx = 0.0; var sy = 0.0
        rb.section("5. Penulangan Lentur") {
            value("Rasio tulangan minimum (Ps. 7.6.1.1 / 8.6.1.1)", "ρmin", rhoMin, "", 4)
            value("Luas tulangan minimum", "As,min = ρmin·b·h", asMin, "mm²/m", 0)
            value("Jarak maksimum tulangan pokok", "smax", sMaxMain, "mm", 0)
            sx = min(reinf("Tumpuan arah x", mtx, dx, sMaxMain, i.sUserX), reinf("Lapangan arah x", mlx, dx, sMaxMain, i.sUserX))
            if (oneWay && listOf(i.mly, i.mty).all { it == null }) {
                note("Arah y: tulangan susut & suhu (Ps. 24.4.3).")
                val s = value("Jarak tulangan susut", "s = π/4·D²·1000/As,min ≤ min(5h; 450)", Mat.roundSpacing(ab * 1000 / asMin, sMaxShr), "mm", 0)
                text("Digunakan", "", "D${fmt(i.db, 0)} - ${fmt(s, 0)}")
                sy = s
            } else {
                sy = min(reinf("Tumpuan arah y", mty, dy, sMaxMain, i.sUserY), reinf("Lapangan arah y", mly, dy, sMaxMain, i.sUserY))
            }
        }

        rb.section("6. Kontrol Geser") {
            val vu = value("Gaya geser terfaktor (per meter)", "Vu = qu·lx/2", qu * i.lx / 2, "kN/m")
            val phiVc = value("Kuat geser beton", "φVc = 0.75·0.17λ√fc'·b·d", 0.75 * 0.17 * i.m.lambda * sqrt(i.m.fc) * 1000 * dx / 1e3, "kN/m")
            ok += check("Kontrol geser Vu ≤ φVc", vu, "≤", phiVc, vu <= phiVc, "kN/m")
        }

        rb.section("7. Ringkasan") {
            table(listOf("Arah", "Tulangan"), listOf(
                listOf("x (bentang pendek, lapis luar)", "D${fmt(i.db, 0)} - ${fmt(sx, 0)}"),
                listOf("y (bentang panjang, lapis dalam)", "D${fmt(i.db, 0)} - ${fmt(sy, 0)}"),
            ))
            drawing(Drawings.slab(i, sx, sy))
            note("Garis penuh = tulangan bawah; garis putus-putus = tulangan atas di tumpuan jepit, dipasang sepanjang ¼ bentang dari muka tumpuan.")
            note("Tepi tebal = tumpuan jepit/menerus, tepi tipis = tumpuan sendi. Pada gambar hanya jalur tengah yang digambar; tulangan dipasang di seluruh panel.")
        }
        return SlabResult(i, qu, sx, sy, rb.build())
    }
}
