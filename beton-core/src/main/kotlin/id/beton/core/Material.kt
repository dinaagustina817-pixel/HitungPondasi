package id.beton.core

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/** Sistem rangka pemikul momen (SNI 1726 / SNI 2847:2019 Pasal 18). */
enum class FrameSystem(val label: String, val full: String) {
    SRPMB("SRPMB", "Sistem Rangka Pemikul Momen Biasa"),
    SRPMM("SRPMM", "Sistem Rangka Pemikul Momen Menengah"),
    SRPMK("SRPMK", "Sistem Rangka Pemikul Momen Khusus"),
}

/** Bahan beton dan baja tulangan. Satuan MPa. */
data class Materials(
    val fc: Double = 25.0,
    val fy: Double = 420.0,
    val fyt: Double = 280.0,
    val lambda: Double = 1.0,      // faktor beton ringan (1.0 = beton normal)
    val wc: Double = 24.0,         // berat isi beton, kN/m³
) {
    val es: Double get() = 200_000.0
    val ec: Double get() = 4700 * sqrt(fc)
    val epsY: Double get() = fy / es
}

internal object Mat {
    const val EPS_CU = 0.003

    /** β1 menurut SNI 2847:2019 Tabel 22.2.2.4.3. */
    fun beta1(fc: Double): Double = when {
        fc <= 28 -> 0.85
        fc >= 55 -> 0.65
        else -> 0.85 - 0.05 * (fc - 28) / 7
    }

    /** Faktor reduksi φ menurut regangan tarik εt (Tabel 21.2.2). */
    fun phiFlexAxial(epsT: Double, epsY: Double, spiral: Boolean): Double {
        val phiC = if (spiral) 0.75 else 0.65
        return when {
            epsT <= epsY -> phiC
            epsT >= epsY + 0.003 -> 0.90
            else -> phiC + (0.90 - phiC) * (epsT - epsY) / 0.003
        }
    }

    fun barArea(d: Double) = PI / 4 * d * d

    /** Jarak dibulatkan ke bawah kelipatan [step] mm, dibatasi [sMax], minimal [sMin]. */
    fun roundSpacing(sReq: Double, sMax: Double, step: Double = 10.0, sMin: Double = 50.0): Double {
        val s = minOf(sReq, sMax)
        return (floor(s / step) * step).coerceAtLeast(sMin)
    }

    fun nBars(asReq: Double, db: Double, nMin: Int = 2): Int = maxOf(nMin, ceil(asReq / barArea(db) - 1e-9).toInt())

    /** Teks φ untuk laporan sesuai kondisi regangan. */
    fun phiState(epsT: Double, epsY: Double): String = when {
        epsT <= epsY -> "terkendali tekan"
        epsT >= epsY + 0.003 -> "terkendali tarik"
        else -> "daerah transisi"
    }
}

internal fun SectionBuilder.materials(m: Materials, withFyt: Boolean = true) {
    value("Kuat tekan beton", "fc'", m.fc, "MPa", 1)
    value("Kuat leleh tulangan longitudinal", "fy", m.fy, "MPa", 0)
    if (withFyt) value("Kuat leleh tulangan transversal", "fyt", m.fyt, "MPa", 0)
    value("Modulus elastisitas baja", "Es", m.es, "MPa", 0)
    value("Modulus elastisitas beton", "Ec = 4700·√fc'", m.ec, "MPa", 0)
    value("Faktor beton ringan", "λ", m.lambda, "", 2)
    value("Faktor tinggi blok tekan", "β1", Mat.beta1(m.fc), "", 3)
}
