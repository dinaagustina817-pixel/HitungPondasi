package id.beton.core

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Bentuk penampang beton (ditinjau terhadap satu sumbu lentur, serat atas = tekan). */
sealed interface Shape {
    /** Tinggi penampang searah lentur, mm. */
    val depth: Double
    val area: Double

    /** Luas dan jarak titik berat (dari serat atas) blok tekan setinggi a. */
    fun block(a: Double): Pair<Double, Double>

    /** Momen inersia bruto terhadap titik berat, mm⁴. */
    val inertia: Double

    data class Rect(val b: Double, val h: Double) : Shape {
        override val depth get() = h
        override val area get() = b * h
        override val inertia get() = b * h.pow(3) / 12
        override fun block(a: Double): Pair<Double, Double> {
            val aa = a.coerceIn(0.0, h)
            return b * aa to aa / 2
        }
    }

    data class Circle(val d: Double) : Shape {
        override val depth get() = d
        override val area get() = PI * d * d / 4
        override val inertia get() = PI * d.pow(4) / 64
        override fun block(a: Double): Pair<Double, Double> {
            val r = d / 2
            val aa = a.coerceIn(0.0, d)
            if (aa <= 0) return 0.0 to 0.0
            if (aa >= d) return area to r
            val th = acos((r - aa) / r)
            val ar = r * r * (th - sin(th) * cos(th))
            val yBar = 2.0 / 3.0 * r * sin(th).pow(3) / (th - sin(th) * cos(th)) // dari pusat ke arah serat tekan
            return ar to r - yBar
        }
    }
}

/** Satu lapis tulangan: jarak dari serat tekan (atas) dan luas total. */
data class SteelLayer(val depth: Double, val area: Double)

/** Hasil analisis satu posisi garis netral. */
data class SectionState(
    val c: Double, val a: Double, val pn: Double, val mn: Double, val epsT: Double, val phi: Double,
) {
    val phiPn get() = phi * pn
    val phiMn get() = phi * mn
}

/** Analisis penampang beton bertulang dengan kompatibilitas regangan (SNI 2847:2019 Ps. 22.2). */
class SectionAnalysis(
    val shape: Shape,
    val layers: List<SteelLayer>,
    val m: Materials,
    val spiral: Boolean = false,
    /** Pengali fy, mis. 1.25 untuk kuat lentur mungkin (Mpr). */
    val fyFactor: Double = 1.0,
) {
    private val fy = m.fy * fyFactor
    val beta1 = Mat.beta1(m.fc)
    val ast = layers.sumOf { it.area }
    val dt = layers.maxOf { it.depth }
    val p0 = 0.85 * m.fc * (shape.area - ast) + fy * ast            // N
    /** Batas atas kuat aksial nominal, Ps. 22.4.2.1. */
    val pnMax = (if (spiral) 0.85 else 0.80) * p0
    val pt = -fy * ast                                               // tarik murni, N

    /** Gaya & momen nominal (terhadap titik tengah tinggi penampang) untuk garis netral c (mm). */
    fun at(c: Double): SectionState {
        val h = shape.depth
        val a = minOf(beta1 * c, h)
        val (ac, yc) = shape.block(a)
        val cc = 0.85 * m.fc * ac
        var pn = cc
        var mn = cc * (h / 2 - yc)
        for (l in layers) {
            val eps = Mat.EPS_CU * (c - l.depth) / c
            var fs = (m.es * eps).coerceIn(-fy, fy)
            if (l.depth < a) fs -= 0.85 * m.fc // beton yang dipindahkan tulangan
            val f = fs * l.area
            pn += f
            mn += f * (h / 2 - l.depth)
        }
        val epsT = Mat.EPS_CU * (dt - c) / c
        val phi = Mat.phiFlexAxial(epsT, m.epsY, spiral)
        return SectionState(c, a, pn, mn, epsT, phi)
    }

    /** Garis netral untuk gaya aksial nominal tertentu (N, tekan positif) dengan bisection. */
    fun cForAxial(pn: Double): Double {
        var lo = 1e-3
        var hi = shape.depth * 50
        repeat(200) {
            val mid = sqrt(lo * hi)
            if (at(mid).pn > pn) hi = mid else lo = mid
        }
        return sqrt(lo * hi)
    }

    /** Kuat lentur murni (Pn = 0). */
    fun pureBending(): SectionState = at(cForAxial(0.0))

    /**
     * Diagram interaksi: daftar titik (Mn, Pn, φMn, φPn) dari tekan murni hingga tarik murni.
     * Satuan kN dan kNm.
     */
    fun diagram(n: Int = 60): List<DiagramPoint> {
        val h = shape.depth
        val out = mutableListOf<DiagramPoint>()
        out += DiagramPoint(0.0, p0 / 1e3, 0.0, phiC * pnMax / 1e3, Double.NEGATIVE_INFINITY)
        // c dari 3h turun ke ~0.02h, rapat di sekitar balance
        val cs = (0..n).map { i -> val t = i.toDouble() / n; 3 * h * (0.007 / 3.0).pow(t) }
        for (c in cs) {
            val s = at(c)
            val phiPn = minOf(s.phi * s.pn, phiC * pnMax)
            out += DiagramPoint(s.mn / 1e6, s.pn / 1e3, s.phi * s.mn / 1e6, phiPn / 1e3, s.epsT)
        }
        out += DiagramPoint(0.0, pt / 1e3, 0.0, 0.9 * pt / 1e3, Double.POSITIVE_INFINITY)
        return out
    }

    val phiC get() = if (spiral) 0.75 else 0.65

    /** Titik balance (εt = εy). */
    fun balanced(): SectionState = at(Mat.EPS_CU / (Mat.EPS_CU + m.epsY) * dt)
}

data class DiagramPoint(val mn: Double, val pn: Double, val phiMn: Double, val phiPn: Double, val epsT: Double)

internal object Interaction {
    /**
     * Rasio kapasitas radial: titik beban (mu, pu) dibandingkan dengan perpotongan garis dari titik asal
     * ke arah beban dengan kurva φ. Mengembalikan (φMn, φPn) pada perpotongan.
     */
    fun radialCapacity(curve: List<Pair<Double, Double>>, mu: Double, pu: Double): Pair<Double, Double> {
        val m = kotlin.math.abs(mu)
        val ang = kotlin.math.atan2(pu, m)
        val dx = cos(ang); val dy = sin(ang)
        var best = Double.POSITIVE_INFINITY
        for (i in 0 until curve.size - 1) {
            val (x1, y1) = curve[i]; val (x2, y2) = curve[i + 1]
            val ex = x2 - x1; val ey = y2 - y1
            val den = dx * ey - dy * ex
            if (kotlin.math.abs(den) < 1e-12) continue
            val t = (x1 * ey - y1 * ex) / den       // jarak sepanjang sinar
            val u = (x1 * dy - y1 * dx) / den       // parameter segmen
            if (t > 0 && u >= -1e-9 && u <= 1 + 1e-9 && t < best) best = t
        }
        return if (best.isInfinite()) 0.0 to 0.0 else best * dx to best * dy
    }

    /** φMn pada gaya aksial tertentu (interpolasi kurva φ). */
    fun momentAtAxial(curve: List<Pair<Double, Double>>, pu: Double): Double {
        var best = 0.0
        for (i in 0 until curve.size - 1) {
            val (x1, y1) = curve[i]; val (x2, y2) = curve[i + 1]
            if ((pu - y1) * (pu - y2) <= 0 && y1 != y2) {
                val x = x1 + (x2 - x1) * (pu - y1) / (y2 - y1)
                if (x > best) best = x
            }
        }
        return best
    }
}
