@file:OptIn(ExperimentalJsExport::class)

package id.beton.web

import id.beton.core.*

private fun d(o: dynamic, k: String, def: Double): Double {
    val v = o[k]
    if (v == null || v == undefined) return def
    val s = v.toString().trim().replace(',', '.')
    if (s.isEmpty()) return def
    return s.toDoubleOrNull() ?: throw IllegalArgumentException("Nilai \"$k\" tidak valid")
}
private fun dn(o: dynamic, k: String): Double? {
    val v = o[k]
    if (v == null || v == undefined) return null
    val s = v.toString().trim().replace(',', '.')
    return if (s.isEmpty()) null else s.toDoubleOrNull() ?: throw IllegalArgumentException("Nilai \"$k\" tidak valid")
}
private fun i(o: dynamic, k: String, def: Int): Int = d(o, k, def.toDouble()).toInt()
private fun ni(o: dynamic, k: String): Int? = dn(o, k)?.toInt()?.takeIf { it > 0 }
private fun s(o: dynamic, k: String, def: String = ""): String { val v = o[k]; return if (v == null || v == undefined) def else v.toString() }
private fun b(o: dynamic, k: String): Boolean = o[k] == true

private fun info(o: dynamic) = ProjectInfo(s(o, "project"), s(o, "element"), s(o, "engineer"))
private fun sys(o: dynamic) = FrameSystem.valueOf(s(o, "system", "SRPMK"))
private fun mat(o: dynamic, fc: Double, fyt: Double) = Materials(fc = d(o, "fc", fc), fy = d(o, "fy", 420.0), fyt = d(o, "fyt", fyt))

private fun obj(): dynamic = js("({})")
private fun arr(list: List<dynamic>): dynamic { val a: dynamic = js("[]"); list.forEach { a.push(it) }; return a }

/** Mengubah laporan Hitung Pondasi ke bentuk laporan yang sama dengan Hitung Beton. */
private fun fromPondasi(r: id.pondasi.core.Report, info: ProjectInfo): Report = Report(
    r.title.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }.replace("(footplate)", "(Footplate)"),
    r.sections.map { s ->
        ReportSection(s.title, s.lines.map { l ->
            when (l) {
                is id.pondasi.core.ReportLine.Value -> ReportLine.Value(l.label, l.formula, l.value, l.unit)
                is id.pondasi.core.ReportLine.Note -> ReportLine.Note(l.text)
                is id.pondasi.core.ReportLine.Check -> ReportLine.Check(l.label, l.demand, l.operator, l.capacity, l.ok, l.okText, l.ngText)
                is id.pondasi.core.ReportLine.Table -> ReportLine.Table(l.header, l.rows)
            }
        })
    },
    info,
)

private fun toJs(r: Report): String = JSON.stringify(toObj(r))

private fun toObj(r: Report): dynamic {
    val o = obj()
    o.title = r.title
    o.project = r.project.project; o.element = r.project.element; o.engineer = r.project.engineer
    o.allOk = r.allOk
    o.sections = arr(r.sections.map { sec ->
        val so = obj(); so.title = sec.title
        so.lines = arr(sec.lines.map { l ->
            val lo = obj()
            when (l) {
                is ReportLine.Value -> { lo.t = "v"; lo.label = l.label; lo.formula = l.formula; lo.value = l.value; lo.unit = l.unit }
                is ReportLine.Note -> { lo.t = "n"; lo.text = l.text }
                is ReportLine.Check -> { lo.t = "c"; lo.label = l.label; lo.demand = l.demand; lo.op = l.operator; lo.capacity = l.capacity; lo.ok = l.ok; lo.status = l.status }
                is ReportLine.Table -> { lo.t = "t"; lo.header = arr(l.header.map { it }); lo.rows = arr(l.rows.map { r2 -> arr(r2.map { it }) }) }
                is ReportLine.Chart -> {
                    lo.t = "g"; lo.title = l.title; lo.xLabel = l.xLabel; lo.yLabel = l.yLabel
                    lo.series = arr(l.series.map { se -> val x = obj(); x.name = se.name; x.dashed = se.dashed; x.xy = arr(se.xy.map { p -> arr(listOf(p.first, p.second)) }); x })
                    lo.points = arr(l.points.map { p -> val x = obj(); x.name = p.name; x.x = p.x; x.y = p.y; x.ok = p.ok; x })
                }
                is ReportLine.Drawing -> {
                    lo.t = "d"; lo.title = l.title; lo.w = l.width; lo.h = l.height
                    lo.items = arr(l.items.map { it ->
                        when (it) {
                            is ReportLine.Drawing.Rect -> arr(listOf("r", it.pen.name, it.x, it.y, it.w, it.h, it.t, it.r))
                            is ReportLine.Drawing.Circle -> arr(listOf("c", it.pen.name, it.cx, it.cy, it.r, it.t))
                            is ReportLine.Drawing.Line -> arr(listOf("l", it.pen.name, it.x1, it.y1, it.x2, it.y2, it.t))
                            is ReportLine.Drawing.Text -> arr(listOf("t", it.anchor, it.x, it.y, it.size, it.bold, it.text))
                        }
                    })
                }
            }
            lo
        })
        so
    })
    return o
}

private fun run(json: String, f: (dynamic) -> Report): String = try {
    toJs(f(JSON.parse(json)))
} catch (e: Throwable) {
    val o = obj(); o.error = e.message ?: e.toString(); JSON.stringify(o)
}

@JsExport fun hitungBalok(json: String): String = run(json) { o ->
    BeamCalculator.calculate(BeamInput(
        project = info(o), system = sys(o), m = mat(o, 25.0, 280.0),
        b = d(o, "b", 300.0), h = d(o, "h", 500.0), cover = d(o, "cover", 40.0), dStirrup = d(o, "ds", 10.0),
        db = d(o, "db", 16.0), legs = i(o, "legs", 2), ln = d(o, "ln", 5.0), support = SupportType.valueOf(s(o, "support", "BOTH_ENDS")),
        muNegSupport = d(o, "muNegS", 0.0), muPosSupport = d(o, "muPosS", 0.0), muPosField = d(o, "muPosF", 0.0), muNegField = d(o, "muNegF", 0.0),
        vuSupport = d(o, "vuS", 0.0), vuField = d(o, "vuF", 0.0), wu = d(o, "wu", 0.0), tu = d(o, "tu", 0.0),
        nTopSupport = ni(o, "nTopS"), nBotSupport = ni(o, "nBotS"), nTopField = ni(o, "nTopF"), nBotField = ni(o, "nBotF"),
        sSupport = dn(o, "sS"), sField = dn(o, "sF"),
    )).report
}

@JsExport fun hitungKolom(json: String): String = run(json) { o ->
    val shape = s(o, "shape", "RECT")
    val circ = shape != "RECT"
    val loads = mutableListOf<ColumnLoad>()
    val la = o.loads
    val n = (la.length as Int)
    for (k in 0 until n) {
        val l = la[k]
        loads += ColumnLoad(s(l, "name", "Komb. ${k + 1}").ifBlank { "Komb. ${k + 1}" }, d(l, "pu", 0.0), d(l, "mux", 0.0), d(l, "muy", 0.0), d(l, "vux", 0.0), d(l, "vuy", 0.0))
    }
    ColumnCalculator.calculate(ColumnInput(
        project = info(o), system = sys(o), m = mat(o, 30.0, 420.0), circular = circ, spiral = shape == "SPIRAL",
        b = d(o, "b", 500.0), h = if (circ) d(o, "b", 500.0) else d(o, "h", 500.0), cover = d(o, "cover", 40.0),
        dTie = d(o, "dt", 10.0), db = d(o, "db", 19.0), nb = if (circ) 2 else i(o, "nb", 4).coerceAtLeast(2), nh = if (circ) 2 else i(o, "nh", 4).coerceAtLeast(2),
        nCircle = i(o, "nc", 8), legsX = i(o, "legsX", 4), legsY = i(o, "legsY", 4), lu = d(o, "lu", 3.5), k = d(o, "k", 1.0),
        sumMnb = d(o, "sumMnb", 0.0), sUser = dn(o, "s"), loads = loads,
    )).report
}

@JsExport fun hitungPelat(json: String): String = run(json) { o ->
    val r = SlabInput(
        project = info(o), m = Materials(fc = d(o, "fc", 25.0), fy = d(o, "fy", 420.0)),
        lx = d(o, "lx", 3.0), ly = d(o, "ly", 4.0), h = d(o, "h", 120.0), cover = d(o, "cover", 20.0), db = d(o, "db", 10.0),
        endsX = StripEnds.valueOf(s(o, "endsX", "FIX_FIX")), endsY = StripEnds.valueOf(s(o, "endsY", "FIX_FIX")),
        sdl = d(o, "sdl", 0.0), ll = d(o, "ll", 0.0), mlx = dn(o, "mlx"), mly = dn(o, "mly"), mtx = dn(o, "mtx"), mty = dn(o, "mty"),
        sUserX = dn(o, "sx"), sUserY = dn(o, "sy"),
    )
    require(r.ly >= r.lx) { "ly harus ≥ lx (lx = bentang pendek)" }
    SlabCalculator.calculate(r).report
}

@JsExport fun hitungPenyaluran(json: String): String = run(json) { o ->
    DevelopmentCalculator.calculate(DevelopmentInput(
        project = info(o), m = Materials(fc = d(o, "fc", 25.0), fy = d(o, "fy", 420.0)),
        db = d(o, "db", 16.0), cover = d(o, "cover", 40.0), spacing = d(o, "spacing", 100.0), ktr = d(o, "ktr", 0.0),
        topBar = b(o, "top"), coating = Coating.valueOf(s(o, "coating", "NONE")), sideCoverHook = b(o, "sideCover"),
        confinedHook = b(o, "confined"), asRatio = d(o, "asRatio", 1.0), spliceFraction = d(o, "frac", 1.0),
    )).report
}

@JsExport fun hitungTelapak(json: String): String = run(json) { o ->
    val useSpt = s(o, "bearing", "SPT") == "SPT"
    val layers = mutableListOf<id.pondasi.core.SoilLayer>()
    if (useSpt) {
        val la = o.layers
        val n = (la.length as Int)
        require(n > 0) { "Data tanah SPT belum diisi" }
        for (k in 0 until n) {
            val l = la[k]
            layers += id.pondasi.core.SoilLayer(d(l, "z1", 0.0), d(l, "z2", 0.0), s(l, "desc", "Tanah"), d(l, "cu", 0.0),
                dn(l, "n") ?: throw IllegalArgumentException("N-SPT lapisan ${k + 1} belum diisi"))
        }
    }
    var inp = id.pondasi.core.FootplateInput(
        concrete = id.pondasi.core.ConcreteParams(
            fc = d(o, "fc", 25.0), fy = d(o, "fy", 420.0), wc = d(o, "wc", 24.0), beta1 = d(o, "beta1", 0.85),
            phiFlexure = d(o, "phiFlex", 0.9), rhoMin = d(o, "rhoMin", 0.0018), barDia = d(o, "barDia", 16.0), sMax = d(o, "sMax", 200.0),
        ),
        bx = d(o, "bx", 0.4), by = d(o, "by", 0.4), lx = d(o, "lx", 2.0), ly = d(o, "ly", 2.0), h = d(o, "h", 0.5),
        df = d(o, "df", 1.5), ws = d(o, "ws", 17.0), alphaS = d(o, "alphaS", 40.0),
        pu = d(o, "pu", 0.0), mux = d(o, "mux", 0.0), muy = d(o, "muy", 0.0),
        bearing = if (useSpt) id.pondasi.core.BearingSource.Spt(layers, dn(o, "nOverride")) else id.pondasi.core.BearingSource.Manual(d(o, "qa", 200.0)),
        dPrime = d(o, "dPrime", 0.075),
        shear = if (b(o, "shear")) id.pondasi.core.FootingShear(d(o, "shearDia", 10.0), d(o, "shearFyt", 420.0), dn(o, "shearS")) else null,
    )
    if (b(o, "auto")) inp = id.pondasi.core.FootplateCalculator.autoSize(inp)
        ?: throw IllegalArgumentException("tidak ditemukan ukuran yang memenuhi (maks. 8 m × 1.5 m)")
    val res = id.pondasi.core.FootplateCalculator.calculate(inp)
    val rep = fromPondasi(res.report, info(o))
    fun st(x: id.pondasi.core.StirrupLayout?) = x?.let { FootStirrups(it.dia, it.s, it.s0, it.lines, it.legSpacing, it.reach) }
    val no = if (rep.sections.last().title.startsWith("7.")) 8 else 7
    val drw = ReportSection("$no. GAMBAR PENULANGAN", listOf(
        Drawings.footplate(inp.lx, inp.ly, inp.bx, inp.by, inp.h, inp.df, inp.dPrime, inp.concrete.barDia, res.flexX.sUsed, res.flexY.sUsed,
            st(res.stirrupX), st(res.stirrupY), st(res.stirrupPunch)),
        ReportLine.Note("Denah: garis penuh = tulangan sejajar arah x (lapis paling bawah), garis putus-putus = tulangan sejajar arah y (lapis di atasnya)."),
        ReportLine.Note("d' = ${fmt(inp.dPrime * 1000, 0)} mm diukur sampai titik berat tulangan. Stek kolom mengikuti tulangan kolom dan ditekuk ≥ 12D di dasar pondasi."),
    ))
    rep.copy(sections = rep.sections + drw)
}

@JsExport fun hitungBeban(json: String): String = try {
    val o: dynamic = JSON.parse(json)
    val r = LoadCalculator.calculate(LoadInput(
        project = info(o), ncx = i(o, "ncx", 5), ncy = i(o, "ncy", 4), sx = d(o, "sx", 6.0), sy = d(o, "sy", 6.0),
        stories = i(o, "stories", 4), h1 = d(o, "h1", 4.0), h = d(o, "h", 3.6),
        slab = d(o, "slab", 120.0), sidl = d(o, "sidl", 1.5), wall = d(o, "wall", 1.0), sidlRoof = d(o, "sidlRoof", 1.0),
        beamB = d(o, "beamB", 300.0), beamH = d(o, "beamH", 500.0), colB = d(o, "colB", 500.0), colH = d(o, "colH", 500.0),
        occupancy = Occupancy.valueOf(s(o, "occupancy", "OFFICE")), roofLive = d(o, "roofLive", 0.96), liveInW = d(o, "liveInW", 0.0),
        windV = d(o, "windV", 30.0), exposure = Exposure.valueOf(s(o, "exposure", "B")),
        ss = d(o, "ss", 0.8), s1 = d(o, "s1", 0.35), nBar = d(o, "nBar", 25.0),
        siteOverride = s(o, "site", "AUTO").let { if (it == "AUTO") null else SiteClass.valueOf(it) },
        riskCategory = i(o, "risk", 2), system = sys(o), tl = d(o, "tl", 20.0),
        position = ColumnPosition.valueOf(s(o, "position", "INTERIOR")),
        beamAlongX = s(o, "beamDir", "X") == "X", beamEdge = s(o, "beamLine", "IN") == "EDGE",
        beamEndSpan = s(o, "beamSpan", "END") == "END",
    ))
    val out = toObj(r.report)
    fun c(x: LoadCombo): dynamic { val q = obj(); q.name = x.name; q.pu = x.pu; q.mux = x.mux; q.muy = x.muy; q.vux = x.vux; q.vuy = x.vuy; return q }
    out.combos = arr(r.combos.map { c(it) })
    out.footing = c(r.footing)
    val bm = obj(); val bf = r.beam
    bm.muNegS = bf.muNegS; bm.muPosS = bf.muPosS; bm.muPosF = bf.muPosF; bm.muNegF = bf.muNegF
    bm.vuS = bf.vuS; bm.vuF = bf.vuF; bm.wu = bf.wu; bm.ln = bf.ln
    out.beam = bm
    JSON.stringify(out)
} catch (e: Throwable) {
    val o = obj(); o.error = e.message ?: e.toString(); JSON.stringify(o)
}
