package id.beton.core

/** Satu baris pada laporan perhitungan. */
sealed interface ReportLine {
    /** Baris nilai: uraian, rumus/simbol, nilai, satuan. */
    data class Value(
        val label: String,
        val formula: String,
        val value: String,
        val unit: String = "",
    ) : ReportLine

    /** Baris teks bebas (keterangan, rumus umum). */
    data class Note(val text: String) : ReportLine

    /** Baris kontrol: syarat dan statusnya. */
    data class Check(
        val label: String,
        val demand: String,
        val operator: String,
        val capacity: String,
        val ok: Boolean,
        val okText: String = "AMAN (OK)",
        val ngText: String = "TIDAK AMAN (NG)",
    ) : ReportLine {
        val status: String get() = if (ok) okText else ngText
    }

    /** Tabel sederhana (mis. data tanah, koordinat tiang). */
    data class Table(val header: List<String>, val rows: List<List<String>>) : ReportLine

    /**
     * Grafik garis (mis. diagram interaksi P–M). Tiap seri adalah poligon (x, y);
     * [points] adalah titik beban yang ditandai.
     */
    data class Chart(
        val title: String,
        val xLabel: String,
        val yLabel: String,
        val series: List<Series>,
        val points: List<Point>,
    ) : ReportLine {
        data class Series(val name: String, val xy: List<Pair<Double, Double>>, val dashed: Boolean = false)
        data class Point(val name: String, val x: Double, val y: Double, val ok: Boolean)
    }

    /**
     * Gambar teknik berskala (mis. penampang dan penulangan). Koordinat dalam mm,
     * sumbu y ke bawah, kotak gambar [0, width] × [0, height]. Ukuran teks [Text.size]
     * juga dalam mm sehingga gambar dapat diskalakan utuh.
     */
    data class Drawing(val title: String, val width: Double, val height: Double, val items: List<Item>) : ReportLine {
        enum class Pen { CONCRETE, DARK, STIRRUP, BAR, HIDDEN, THIN, SOIL }
        sealed interface Item
        /** [t] = tebal garis (mm, 0 = garis tipis), [r] = jari-jari sudut. */
        data class Rect(val x: Double, val y: Double, val w: Double, val h: Double, val pen: Pen, val t: Double = 0.0, val r: Double = 0.0) : Item
        data class Circle(val cx: Double, val cy: Double, val r: Double, val pen: Pen, val t: Double = 0.0) : Item
        data class Line(val x1: Double, val y1: Double, val x2: Double, val y2: Double, val pen: Pen, val t: Double = 0.0) : Item
        /** [anchor]: "start", "middle", "end"; y = garis dasar teks. */
        data class Text(val x: Double, val y: Double, val text: String, val size: Double, val anchor: String = "middle", val bold: Boolean = false) : Item
    }
}

data class ReportSection(val title: String, val lines: List<ReportLine>)

data class Report(val title: String, val sections: List<ReportSection>, val project: ProjectInfo = ProjectInfo()) {
    val checks: List<ReportLine.Check>
        get() = sections.flatMap { s -> s.lines.filterIsInstance<ReportLine.Check>() }

    val allOk: Boolean get() = checks.all { it.ok }

    /** Laporan dalam bentuk teks polos (untuk dibagikan / diuji). */
    fun toPlainText(): String = buildString {
        appendLine(title)
        appendLine("=".repeat(title.length))
        for (s in sections) {
            appendLine()
            appendLine(s.title)
            for (l in s.lines) when (l) {
                is ReportLine.Value -> appendLine("  ${l.label}: ${l.formula} = ${l.value} ${l.unit}".trimEnd())
                is ReportLine.Note -> appendLine("  ${l.text}")
                is ReportLine.Check -> appendLine("  ${l.label}: ${l.demand} ${l.operator} ${l.capacity} → ${l.status}")
                is ReportLine.Table -> {
                    appendLine("  " + l.header.joinToString(" | "))
                    l.rows.forEach { appendLine("  " + it.joinToString(" | ")) }
                }
                is ReportLine.Chart -> appendLine("  [Grafik: ${l.title}]")
                is ReportLine.Drawing -> appendLine("  [Gambar: ${l.title}]")
            }
        }
    }
}

internal class SectionBuilder(private val title: String) {
    val lines = mutableListOf<ReportLine>()

    fun value(label: String, formula: String, v: Double, unit: String = "", digits: Int = 2): Double {
        lines += ReportLine.Value(label, formula, fmt(v, digits), unit)
        return v
    }

    fun text(label: String, formula: String, v: String, unit: String = "") {
        lines += ReportLine.Value(label, formula, v, unit)
    }

    fun note(t: String) { lines += ReportLine.Note(t) }

    fun check(
        label: String, demand: Double, op: String, capacity: Double, ok: Boolean, unit: String = "",
        okText: String = "AMAN (OK)", ngText: String = "TIDAK AMAN (NG)", digits: Int = 2,
    ): Boolean {
        val u = if (unit.isEmpty()) "" else " $unit"
        lines += ReportLine.Check(label, fmt(demand, digits) + u, op, fmt(capacity, digits) + u, ok, okText, ngText)
        return ok
    }

    fun table(header: List<String>, rows: List<List<String>>) { lines += ReportLine.Table(header, rows) }

    fun chart(c: ReportLine.Chart) { lines += c }

    fun drawing(d: ReportLine.Drawing) { lines += d }

    fun build() = ReportSection(title, lines.toList())
}

/** Identitas proyek yang dicetak pada kepala laporan. */
data class ProjectInfo(
    val project: String = "",
    val element: String = "",
    val engineer: String = "",
)

internal class ReportBuilder(private val title: String, private val project: ProjectInfo = ProjectInfo()) {
    private val sections = mutableListOf<ReportSection>()
    fun section(title: String, block: SectionBuilder.() -> Unit) {
        sections += SectionBuilder(title).apply(block).build()
    }
    fun build() = Report(title, sections.toList(), project)
}

/** Format angka dengan pemisah ribuan "," dan desimal "." (Kotlin murni, juga untuk JS). */
fun fmt(v: Double, digits: Int = 2): String {
    if (v.isNaN()) return "NaN"
    if (v.isInfinite()) return if (v > 0) "∞" else "-∞"
    var p = 1L
    repeat(digits) { p *= 10 }
    val neg = v < 0
    val scaled = kotlin.math.round(kotlin.math.abs(v) * p).toLong()
    val ip = scaled / p
    val fp = scaled % p
    val intStr = ip.toString().reversed().chunked(3).joinToString(",").reversed()
    val frac = if (digits > 0) "." + fp.toString().padStart(digits, '0') else ""
    val out = intStr + frac
    return if (neg && scaled != 0L) "-$out" else out
}
