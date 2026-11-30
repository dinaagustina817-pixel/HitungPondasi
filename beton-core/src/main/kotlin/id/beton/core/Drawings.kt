package id.beton.core

import id.beton.core.ReportLine.Drawing
import id.beton.core.ReportLine.Drawing.Pen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Penyusun gambar berskala: primitif + garis ukur. Satuan mm. */
class DrawingBuilder(val width: Double) {
    /** Tinggi teks standar: gambar selebar [width] dirancang tampil ±640 px dengan teks ±11 px. */
    val fs = width / 58
    val items = mutableListOf<Drawing.Item>()
    var maxY = 0.0

    private fun y(v: Double) { if (v > maxY) maxY = v }
    fun rect(x: Double, y: Double, w: Double, h: Double, pen: Pen, t: Double = 0.0, r: Double = 0.0) { items += Drawing.Rect(x, y, w, h, pen, t, r); y(y + h) }
    fun circle(cx: Double, cy: Double, r: Double, pen: Pen, t: Double = 0.0) { items += Drawing.Circle(cx, cy, r, pen, t); y(cy + r) }
    fun line(x1: Double, y1: Double, x2: Double, y2: Double, pen: Pen = Pen.THIN, t: Double = 0.0) { items += Drawing.Line(x1, y1, x2, y2, pen, t); y(max(y1, y2)) }
    fun text(x: Double, y: Double, s: String, anchor: String = "middle", bold: Boolean = false, k: Double = 1.0) {
        items += Drawing.Text(x, y, s, fs * k, anchor, bold); y(y + fs * 0.3)
    }

    /** Garis ukur horizontal di bawah (off > 0) atau di atas (off < 0) titik x1..x2 pada ketinggian y. */
    fun dimH(x1: Double, x2: Double, y: Double, off: Double, label: String) {
        val yl = y + off
        val tk = fs * 0.35
        line(x1, y + (if (off > 0) fs * 0.2 else -fs * 0.2), x1, yl + (if (off > 0) tk else -tk))
        line(x2, y + (if (off > 0) fs * 0.2 else -fs * 0.2), x2, yl + (if (off > 0) tk else -tk))
        line(x1, yl, x2, yl)
        line(x1 - tk, yl + tk, x1 + tk, yl - tk, Pen.DARK); line(x2 - tk, yl + tk, x2 + tk, yl - tk, Pen.DARK)
        text((x1 + x2) / 2, if (off > 0) yl + fs * 1.15 else yl - fs * 0.35, label)
    }

    /** Garis ukur vertikal di kanan (off > 0) atau kiri (off < 0) dari titik y1..y2 pada posisi x. */
    fun dimV(y1: Double, y2: Double, x: Double, off: Double, label: String) {
        val xl = x + off
        val tk = fs * 0.35
        val sg = if (off > 0) 1 else -1
        line(x + sg * fs * 0.2, y1, xl + sg * tk, y1); line(x + sg * fs * 0.2, y2, xl + sg * tk, y2)
        line(xl, y1, xl, y2)
        line(xl - tk, y1 + tk, xl + tk, y1 - tk, Pen.DARK); line(xl - tk, y2 + tk, xl + tk, y2 - tk, Pen.DARK)
        text(xl + sg * fs * 0.4, (y1 + y2) / 2 + fs * 0.35, label, if (off > 0) "start" else "end")
    }

    /** Garis penunjuk dari (x1, y1) ke teks di (x2, y2). */
    fun leader(x1: Double, y1: Double, x2: Double, y2: Double, label: String, anchor: String) {
        line(x1, y1, x2, y2, Pen.DARK)
        circle(x1, y1, fs * 0.12, Pen.BAR)
        text(x2 + when (anchor) { "start" -> fs * 0.3; "end" -> -fs * 0.3; else -> 0.0 }, y2 + fs * 0.35, label, anchor)
    }

    fun build(title: String, minHeight: Double = 0.0) = Drawing(title, width, max(minHeight, maxY + fs * 0.6), items.toList())
}

private fun n0(v: Double) = fmt(v, 0)

/** Posisi titik berjarak sama pada [a, b]. */
private fun spread(a: Double, b: Double, n: Int): List<Double> =
    if (n <= 1) listOf((a + b) / 2) else (0 until n).map { a + (b - a) * it / (n - 1) }

/** Indeks dalam [1, n−2] yang dipilih merata untuk [k] kaki tambahan. */
private fun innerPicks(n: Int, k: Int): List<Int> {
    if (k <= 0 || n <= 2) return emptyList()
    return (1..k).map { j -> (j * (n - 1).toDouble() / (k + 1)).roundToInt().coerceIn(1, n - 2) }.distinct()
}

/** Tata letak sengkang pondasi (mm): jarak [s], baris pertama [s0], jumlah baris [lines], jarak kaki [legSpacing], jangkauan [reach] dari muka kolom. */
data class FootStirrups(val dia: Double, val s: Double, val s0: Double, val lines: Int, val legSpacing: Double, val reach: Double)

object Drawings {

    /** Penampang balok tumpuan dan lapangan. */
    fun beam(i: BeamInput, top: Int, bot: Int, topF: Int, botF: Int, sS: Double, sF: Double, perLayer: Int, sc: Double): Drawing {
        val panel = max(i.b * 2.0, i.h * 0.9) + 120
        val dw = DrawingBuilder(panel * 2)
        val fs = dw.fs
        val oy = fs * 2.2
        val edge = i.cover + i.dStirrup + i.db / 2
        fun layers(n: Int): List<Pair<Double, Int>> {
            val out = mutableListOf<Pair<Double, Int>>(); var left = n; var k = 0
            while (left > 0) { val nn = min(left, perLayer); out += (edge + k * (i.db + sc)) to nn; left -= nn; k++ }
            return out
        }
        fun section(ox0: Double, name: String, nTop: Int, nBot: Int, s: Double) {
            val ox = ox0 + (panel - i.b) / 2 - fs * 1.2
            dw.text(ox0 + panel / 2, fs * 1.1, name, bold = true)
            dw.rect(ox, oy, i.b, i.h, Pen.CONCRETE)
            val c = i.cover + i.dStirrup / 2
            dw.rect(ox + c, oy + c, i.b - 2 * c, i.h - 2 * c, Pen.STIRRUP, i.dStirrup, i.dStirrup * 1.5)
            // kait 135° di sudut kiri atas
            val hk = max(6 * i.dStirrup, 75.0) / sqrt(2.0)
            val hx = ox + c + i.dStirrup * 1.2; val hy = oy + c + i.dStirrup * 1.2
            dw.line(hx, hy, hx + hk, hy + hk, Pen.STIRRUP, i.dStirrup)
            dw.line(hx + i.dStirrup * 1.4, hy - i.dStirrup * 0.2, hx + i.dStirrup * 1.4 + hk, hy + hk - i.dStirrup * 0.2, Pen.STIRRUP, i.dStirrup)
            val tl = layers(nTop).map { (y, n) -> oy + y to n }
            val bl = layers(nBot).map { (y, n) -> oy + i.h - y to n }
            // kaki sengkang tambahan (ikat silang)
            if (i.legs > 2) {
                val xsTop = spread(ox + edge, ox + i.b - edge, tl.first().second)
                val xs = if (xsTop.size > 2) innerPicks(xsTop.size, i.legs - 2).map { xsTop[it] } else spread(ox + edge, ox + i.b - edge, i.legs).drop(1).dropLast(1)
                for (x in xs) dw.line(x, tl.first().first - i.db / 2 - i.dStirrup / 2, x, bl.first().first + i.db / 2 + i.dStirrup / 2, Pen.STIRRUP, i.dStirrup)
            }
            for ((y, n) in tl + bl) for (x in spread(ox + edge, ox + i.b - edge, n)) dw.circle(x, y, i.db / 2, Pen.BAR)
            dw.dimH(ox, ox + i.b, oy + i.h, fs * 1.2, n0(i.b))
            dw.dimV(oy, oy + i.h, ox + i.b, fs * 1.2, n0(i.h))
            var ty = oy + i.h + fs * 4.0
            for (l in listOf("Atas: $nTop D${n0(i.db)}", "Bawah: $nBot D${n0(i.db)}", "Sengkang: ${i.legs}kaki Ø${n0(i.dStirrup)}-${n0(s)}")) {
                dw.text(ox0 + panel / 2, ty, l); ty += fs * 1.4
            }
        }
        section(0.0, "TUMPUAN", top, bot, sS)
        section(panel, "LAPANGAN", topF, botF, sF)
        dw.line(panel, fs * 0.3, panel, dw.maxY, Pen.HIDDEN)
        return dw.build("Penampang balok ${n0(i.b)}×${n0(i.h)} (selimut ${n0(i.cover)} mm)")
    }

    /** Penampang kolom persegi atau lingkaran. */
    fun column(i: ColumnInput, nBars: Int, rhoG: Double, sLo: Double, sOut: Double): Drawing {
        val tie = if (i.circular && i.spiral) "Spiral" else "Sengkang"
        val big = max(i.b, if (i.circular) i.b else i.h)
        val w = max(big * 1.9, 900.0)
        val dw = DrawingBuilder(w)
        val fs = dw.fs
        val edge = i.cover + i.dTie + i.db / 2
        val c = i.cover + i.dTie / 2
        val ox = (w - i.b) / 2 - fs * 1.2
        val oy = fs * 0.8
        if (i.circular) {
            val r = i.b / 2; val cx = ox + r; val cy = oy + r
            dw.circle(cx, cy, r, Pen.CONCRETE)
            dw.circle(cx, cy, r - c, Pen.STIRRUP, i.dTie)
            val rs = r - edge
            for (k in 0 until i.nCircle) {
                val a = -PI / 2 + 2 * PI * k / i.nCircle
                dw.circle(cx + rs * cos(a), cy + rs * sin(a), i.db / 2, Pen.BAR)
            }
            dw.dimH(ox, ox + i.b, oy + i.b, fs * 1.2, "D " + n0(i.b))
        } else {
            dw.rect(ox, oy, i.b, i.h, Pen.CONCRETE)
            dw.rect(ox + c, oy + c, i.b - 2 * c, i.h - 2 * c, Pen.STIRRUP, i.dTie, i.dTie * 1.5)
            val xs = spread(ox + edge, ox + i.b - edge, i.nb)
            val ys = spread(oy + edge, oy + i.h - edge, i.nh)
            val tx = i.dTie / 2 + i.db / 2
            // ikat silang: kaki arah x (horizontal) di baris tengah, kaki arah y (vertikal) di kolom tengah
            for (k in innerPicks(i.nh, i.legsX - 2)) dw.line(xs.first() - tx, ys[k], xs.last() + tx, ys[k], Pen.STIRRUP, i.dTie)
            for (k in innerPicks(i.nb, i.legsY - 2)) dw.line(xs[k], ys.first() - tx, xs[k], ys.last() + tx, Pen.STIRRUP, i.dTie)
            val hk = max(6 * i.dTie, 75.0) / sqrt(2.0)
            val hx = ox + c + i.dTie * 1.2; val hy = oy + c + i.dTie * 1.2
            dw.line(hx, hy, hx + hk, hy + hk, Pen.STIRRUP, i.dTie)
            dw.line(hx + i.dTie * 1.4, hy - i.dTie * 0.2, hx + i.dTie * 1.4 + hk, hy + hk - i.dTie * 0.2, Pen.STIRRUP, i.dTie)
            for ((r, y) in ys.withIndex()) {
                val row = if (r == 0 || r == ys.lastIndex) xs else listOf(xs.first(), xs.last())
                for (x in row) dw.circle(x, y, i.db / 2, Pen.BAR)
            }
            dw.dimH(ox, ox + i.b, oy + i.h, fs * 1.2, "b = " + n0(i.b))
            dw.dimV(oy, oy + i.h, ox + i.b, fs * 1.2, "h = " + n0(i.h))
        }
        var ty = dw.maxY + fs * 2.0
        val lines = mutableListOf("Tulangan: $nBars D${n0(i.db)} (ρg = ${fmt(rhoG * 100)}%)",
            "$tie: Ø${n0(i.dTie)}-${n0(sLo)} (daerah lo) / Ø${n0(i.dTie)}-${n0(sOut)} (luar lo)")
        if (!i.circular) lines += "Kaki sengkang: ${i.legsX} arah x, ${i.legsY} arah y"
        for (l in lines) { dw.text(w / 2, ty, l); ty += fs * 1.4 }
        return dw.build("Penampang kolom (selimut ${n0(i.cover)} mm)")
    }

    /** Denah penulangan pelat satu panel. */
    fun slab(i: SlabInput, sx: Double, sy: Double): Drawing {
        val lx = i.lx * 1000; val ly = i.ly * 1000
        val w = lx * 1.9
        val dw = DrawingBuilder(w)
        val fs = dw.fs
        val ox = fs * 1.0; val oy = fs * 1.0
        dw.rect(ox, oy, lx, ly, Pen.CONCRETE)
        val beam = fs * 0.6
        // tumpuan: jepit = garis tebal (balok menerus), sendi = garis tipis
        fun edge(x1: Double, y1: Double, x2: Double, y2: Double, fixed: Boolean) = dw.line(x1, y1, x2, y2, if (fixed) Pen.DARK else Pen.THIN, if (fixed) beam else 0.0)
        val fxL = i.endsX != StripEnds.PIN_PIN; val fxR = i.endsX == StripEnds.FIX_FIX
        val fyT = i.endsY != StripEnds.PIN_PIN; val fyB = i.endsY == StripEnds.FIX_FIX
        edge(ox, oy, ox, oy + ly, fxL); edge(ox + lx, oy, ox + lx, oy + ly, fxR)
        edge(ox, oy, ox + lx, oy, fyT); edge(ox, oy + ly, ox + lx, oy + ly, fyB)
        val t = max(i.db, fs * 0.12)
        val inset = 50.0
        // hanya jalur tengah (±1/3 bentang) yang digambar
        val ysBar = generateSequence(oy + ly / 2 - ly / 6) { it + sx }.takeWhile { it <= oy + ly / 2 + ly / 6 + 1e-6 }.toList()
        val xsBar = generateSequence(ox + lx / 2 - lx / 6) { it + sy }.takeWhile { it <= ox + lx / 2 + lx / 6 + 1e-6 }.toList()
        val ox2 = sx / 4; val oy2 = sy / 4
        for (y in ysBar) {
            dw.line(ox + inset, y, ox + lx - inset, y, Pen.BAR, t)
            if (fxL) dw.line(ox + inset, y + ox2, ox + lx / 4, y + ox2, Pen.HIDDEN, t)
            if (fxR) dw.line(ox + lx - lx / 4, y + ox2, ox + lx - inset, y + ox2, Pen.HIDDEN, t)
        }
        for (x in xsBar) {
            dw.line(x, oy + inset, x, oy + ly - inset, Pen.BAR, t)
            if (fyT) dw.line(x + oy2, oy + inset, x + oy2, oy + ly / 4, Pen.HIDDEN, t)
            if (fyB) dw.line(x + oy2, oy + ly - ly / 4, x + oy2, oy + ly - inset, Pen.HIDDEN, t)
        }
        val tx = ox + lx + fs * 9
        val dia = "D${n0(i.db)}"
        if (fyT || fyB) dw.leader(xsBar.last() + oy2, oy + (if (fyT) ly / 8 else ly - ly / 8), tx, oy + ly * 0.08, "$dia-${n0(sy)} atas arah y", "start")
        dw.leader(ox + lx * 0.85, ysBar.first(), tx, oy + ly * 0.3, "$dia-${n0(sx)} bawah arah x", "start")
        if (fxL || fxR) dw.leader(ox + (if (fxR) lx - lx / 8 else lx / 8), ysBar.last() + ox2, tx, oy + ly * 0.55, "$dia-${n0(sx)} atas arah x", "start")
        dw.leader(xsBar.last(), oy + ly * 0.8, tx, oy + ly * 0.85, "$dia-${n0(sy)} bawah arah y", "start")
        dw.dimH(ox, ox + lx, oy + ly, fs * 1.3, "lx = " + fmt(i.lx) + " m")
        dw.dimV(oy, oy + ly, ox + lx, fs * 1.3, "ly = " + fmt(i.ly) + " m")
        return dw.build("Denah penulangan pelat ${fmt(i.lx)} × ${fmt(i.ly)} m")
    }

    /**
     * Denah dan potongan pondasi telapak. Ukuran dalam m kecuali [barDia] (mm), [sx]/[sy] = jarak
     * tulangan yang sejajar arah x / y (mm).
     */
    fun footplate(lxM: Double, lyM: Double, bxM: Double, byM: Double, hM: Double, dfM: Double, coverM: Double,
                  barDia: Double, sx: Double, sy: Double,
                  stX: FootStirrups? = null, stY: FootStirrups? = null, stP: FootStirrups? = null): Drawing {
        val lx = lxM * 1000; val ly = lyM * 1000; val bx = bxM * 1000; val by = byM * 1000
        val h = hM * 1000; val df = dfM * 1000; val cv = coverM * 1000
        val gap = lx * 0.6
        val w = lx * 2 + gap + lx * 0.35
        val dw = DrawingBuilder(w)
        val fs = dw.fs
        val t = max(barDia, fs * 0.12)
        // --- Denah ---
        val ox = fs * 0.8; val oy = fs * 2.2
        dw.text(ox + lx / 2, fs * 1.1, "DENAH", bold = true)
        dw.rect(ox, oy, lx, ly, Pen.CONCRETE)
        val inset = max(cv, 50.0)
        var y = oy + inset; while (y <= oy + ly - inset + 1e-6) { dw.line(ox + inset, y, ox + lx - inset, y, Pen.BAR, t); y += sx }
        var x = ox + inset; while (x <= ox + lx - inset + 1e-6) { dw.line(x, oy + inset, x, oy + ly - inset, Pen.HIDDEN, t); x += sy }
        dw.rect(ox + (lx - bx) / 2, oy + (ly - by) / 2, bx, by, Pen.DARK)
        dw.text(ox + lx / 2, oy + ly / 2 + fs * 0.35, "kolom", k = 0.85)
        val cxl = ox + (lx - bx) / 2; val cyt = oy + (ly - by) / 2
        val mk = fs * 0.22
        fun leg(x: Double, y: Double) = dw.rect(x - mk / 2, y - mk / 2, mk, mk, Pen.STIRRUP, mk * 0.35)
        // sengkang pons: baris keliling kolom
        if (stP != null) for (k in 0 until stP.lines) {
            val r = stP.s0 + k * stP.s
            val x1 = cxl - r; val x2 = cxl + bx + r; val y1 = cyt - r; val y2 = cyt + by + r
            val nx = max(1, kotlin.math.ceil((x2 - x1) / stP.legSpacing).toInt()); val ny = max(1, kotlin.math.ceil((y2 - y1) / stP.legSpacing).toInt())
            for (j in 0..nx) { val x = x1 + (x2 - x1) * j / nx; leg(x, y1); leg(x, y2) }
            for (j in 1 until ny) { val y = y1 + (y2 - y1) * j / ny; leg(x1, y); leg(x2, y) }
        }
        // sengkang geser satu arah: baris sejajar muka kolom dari muka kolom s.d. tepi
        fun oneWayPlan(st: FootStirrups, alongX: Boolean) {
            val across = if (alongX) ly else lx
            val nLeg = max(2, kotlin.math.ceil((across - 150) / st.legSpacing).toInt() + 1)
            var r = st.s0
            while (r <= st.reach - 50) {
                for (side in listOf(-1, 1)) for (j in 0 until nLeg) {
                    val t2 = 75 + (across - 150) * j / (nLeg - 1)
                    if (alongX) leg(if (side < 0) cxl - r else cxl + bx + r, oy + t2) else leg(ox + t2, if (side < 0) cyt - r else cyt + by + r)
                }
                r += st.s
            }
        }
        if (stX != null) oneWayPlan(stX, true)
        if (stY != null) oneWayPlan(stY, false)
        dw.dimH(ox, ox + lx, oy + ly, fs * 1.2, "Lx = " + fmt(lxM) + " m")
        dw.dimV(oy, oy + ly, ox + lx, fs * 1.0, "Ly = " + fmt(lyM))
        // --- Potongan (arah x) ---
        val px = ox + lx + gap
        val colTop = fs * 2.2
        val top = colTop + fs * 1.5 + max(0.0, df - h)
        val bot = top + h
        val ground = bot - df
        dw.text(px + lx / 2, fs * 1.1, "POTONGAN A-A", bold = true)
        dw.line(px - lx * 0.12, ground, px + lx * 1.12, ground, Pen.SOIL, fs * 0.15)
        dw.text(px - lx * 0.12, ground - fs * 0.4, "muka tanah", "start", k = 0.85)
        dw.rect(px, top, lx, h, Pen.CONCRETE)
        dw.rect(px + (lx - bx) / 2, colTop, bx, top - colTop, Pen.CONCRETE)
        // tulangan bawah arah x (garis, lapis terbawah) dan arah y (titik, di atasnya)
        val yb = bot - cv
        dw.line(px + inset, yb, px + lx - inset, yb, Pen.BAR, t)
        dw.line(px + inset, yb - 1.5 * fs, px + inset, yb, Pen.BAR, t)
        dw.line(px + lx - inset, yb - 1.5 * fs, px + lx - inset, yb, Pen.BAR, t)
        val dots = generateSequence(px + inset + sy / 2) { it + sy }.takeWhile { it <= px + lx - inset }.toList()
        for (d in dots) dw.circle(d, yb - barDia, max(barDia / 2, fs * 0.13), Pen.BAR)
        // stek kolom
        val cc = 40.0 + 10 + barDia / 2
        for (sx0 in listOf(px + (lx - bx) / 2 + cc, px + (lx + bx) / 2 - cc)) {
            val dir = if (sx0 < px + lx / 2) -1 else 1
            dw.line(sx0, colTop + fs * 0.3, sx0, yb - barDia * 2, Pen.DARK, t)
            dw.line(sx0, yb - barDia * 2, sx0 + dir * max(12 * barDia, 200.0), yb - barDia * 2, Pen.DARK, t)
        }
        val anySt = stX ?: stP ?: stY
        if (anySt != null) {
            val yt = top + 50 + barDia / 2
            dw.line(px + inset, yt, px + lx - inset, yt, Pen.BAR, t * 0.8)
            val pos = mutableSetOf<Double>()
            val sxs = stX ?: stP
            if (sxs != null) {
                var r = sxs.s0
                val reach = if (stX != null) stX.reach - 50 else stP!!.s0 + (stP.lines - 1) * stP.s + 1
                while (r <= reach) { pos += px + (lx - bx) / 2 - r; pos += px + (lx + bx) / 2 + r; r += sxs.s }
            }
            for (x0 in pos) if (x0 > px + inset && x0 < px + lx - inset) {
                dw.line(x0, yt, x0, yb, Pen.STIRRUP, max(anySt.dia, fs * 0.1))
            }
            val lx0 = pos.filter { it < px + lx / 2 && it > px + inset }.maxOrNull()
            if (lx0 != null) dw.leader(lx0, top + h * 0.45, px + lx * 0.2, top - fs * 1.2, "sengkang Ø${n0(anySt.dia)}-${n0(sxs?.s ?: anySt.s)}", "middle")
        }
        dw.leader(px + lx * 0.25, yb, px + lx * 0.25 - fs * 1.0, bot + fs * 2.3, "D${n0(barDia)}-${n0(sx)} arah x", "end")
        val dy = dots.lastOrNull { it < px + lx * 0.8 } ?: (px + lx * 0.7)
        dw.leader(dy, yb - barDia, dy + fs * 1.0, bot + fs * 2.3, "D${n0(barDia)}-${n0(sy)} arah y", "start")
        dw.leader(px + (lx + bx) / 2 - cc, colTop + fs * 0.9, px + lx * 0.85, colTop + fs * 0.2, "stek kolom", "start")
        dw.dimH(px, px + lx, bot, fs * 3.8, "Lx = " + fmt(lxM) + " m")
        dw.dimV(top, bot, px, -fs * 0.9, "h = " + n0(h))
        dw.dimV(ground, bot, px + lx, fs * 1.0, "Df = " + fmt(dfM))
        return dw.build("Penulangan pondasi telapak ${fmt(lxM)} × ${fmt(lyM)} m")
    }
}
