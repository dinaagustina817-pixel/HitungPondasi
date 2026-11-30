package id.beton.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.beton.core.Coating
import id.beton.core.DevelopmentCalculator
import id.beton.core.DevelopmentInput
import id.beton.core.Materials
import id.beton.core.Report
import id.beton.core.SlabCalculator
import id.beton.core.SlabInput
import id.beton.core.StripEnds

class SlabForm {
    val common = CommonForm()
    val lx = mutableStateOf("3"); val ly = mutableStateOf("4"); val h = mutableStateOf("120")
    val cover = mutableStateOf("20"); val db = mutableStateOf("10")
    val endsX = mutableStateOf(StripEnds.FIX_FIX); val endsY = mutableStateOf(StripEnds.FIX_FIX)
    val sdl = mutableStateOf("1.5"); val ll = mutableStateOf("2.5")
    val mlx = mutableStateOf(""); val mly = mutableStateOf(""); val mtx = mutableStateOf(""); val mty = mutableStateOf("")
    val sx = mutableStateOf(""); val sy = mutableStateOf("")

    fun toInput() = SlabInput(
        project = common.info(), m = Materials(fc = common.fc.req("fc'"), fy = common.fy.req("fy")),
        lx = lx.req("lx"), ly = ly.req("ly"), h = h.req("h"), cover = cover.req("selimut"), db = db.req("D"),
        endsX = endsX.value, endsY = endsY.value, sdl = sdl.opt() ?: 0.0, ll = ll.opt() ?: 0.0,
        mlx = mlx.opt(), mly = mly.opt(), mtx = mtx.opt(), mty = mty.opt(), sUserX = sx.opt(), sUserY = sy.opt(),
    ).also { if (it.ly < it.lx) throw InputError("ly harus ≥ lx (lx = bentang pendek)") }
}

@Composable
private fun CalcButton(error: MutableState<String?>, calc: () -> Report, onResult: (Report) -> Unit) {
    error.value?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
    Button(onClick = {
        error.value = null
        try { onResult(calc()) } catch (e: Exception) { error.value = e.message }
    }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Hitung") }
}

@Composable
private fun Check(label: String, state: MutableState<Boolean>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(state.value, { state.value = it }); Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SlabScreen(f: SlabForm, onResult: (Report) -> Unit) {
    val error = remember { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard("Identitas laporan") {
            TextField1("Nama proyek", f.common.project)
            FieldRow { m -> TextField1("Elemen (mis. S1)", f.common.element, m); TextField1("Perencana", f.common.engineer, m) }
        }
        SectionCard("Bahan & geometri") {
            FieldRow { m -> NumField("fc'", f.common.fc, "MPa", m); NumField("fy", f.common.fy, "MPa", m) }
            FieldRow { m -> NumField("lx (pendek)", f.lx, "m", m); NumField("ly (panjang)", f.ly, "m", m) }
            FieldRow { m -> NumField("Tebal h", f.h, "mm", m); NumField("Selimut", f.cover, "mm", m); NumField("D", f.db, "mm", m) }
            Text("Tumpuan jalur arah x", style = MaterialTheme.typography.labelLarge)
            Choice(StripEnds.entries, f.endsX) { it.label }
            Text("Tumpuan jalur arah y", style = MaterialTheme.typography.labelLarge)
            Choice(StripEnds.entries, f.endsY) { it.label }
        }
        SectionCard("Beban") {
            FieldRow { m -> NumField("Beban mati tambahan", f.sdl, "kN/m²", m); NumField("Beban hidup", f.ll, "kN/m²", m) }
        }
        SectionCard("Momen manual (opsional, kNm/m)") {
            FieldRow { m -> NumField("Mlx", f.mlx, "", m); NumField("Mly", f.mly, "", m) }
            FieldRow { m -> NumField("Mtx", f.mtx, "", m); NumField("Mty", f.mty, "", m) }
            FieldRow { m -> NumField("s arah x", f.sx, "mm", m); NumField("s arah y", f.sy, "mm", m) }
            Text("Kosongkan momen untuk metode jalur otomatis, kosongkan s untuk jarak otomatis.", style = MaterialTheme.typography.bodySmall)
        }
        CalcButton(error, { SlabCalculator.calculate(f.toInput()).report }, onResult)
    }
}

class DevForm {
    val common = CommonForm()
    val db = mutableStateOf("16"); val cover = mutableStateOf("40"); val spacing = mutableStateOf("100"); val ktr = mutableStateOf("0")
    val top = mutableStateOf(false); val coating = mutableStateOf(Coating.NONE)
    val sideCover = mutableStateOf(false); val confined = mutableStateOf(false)
    val asRatio = mutableStateOf("1.0"); val frac = mutableStateOf("1.0")

    fun toInput() = DevelopmentInput(
        project = common.info(), m = Materials(fc = common.fc.req("fc'"), fy = common.fy.req("fy")),
        db = db.req("db"), cover = cover.req("selimut"), spacing = spacing.req("spasi"), ktr = ktr.opt() ?: 0.0,
        topBar = top.value, coating = coating.value, sideCoverHook = sideCover.value, confinedHook = confined.value,
        asRatio = asRatio.opt() ?: 1.0, spliceFraction = frac.opt() ?: 1.0,
    )
}

@Composable
fun DevScreen(f: DevForm, onResult: (Report) -> Unit) {
    val error = remember { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard("Identitas laporan") {
            TextField1("Nama proyek", f.common.project)
            FieldRow { m -> TextField1("Elemen", f.common.element, m); TextField1("Perencana", f.common.engineer, m) }
        }
        SectionCard("Bahan & tulangan") {
            FieldRow { m -> NumField("fc'", f.common.fc, "MPa", m); NumField("fy", f.common.fy, "MPa", m) }
            FieldRow { m -> NumField("Diameter db", f.db, "mm", m); NumField("Selimut bersih", f.cover, "mm", m) }
            FieldRow { m -> NumField("Spasi c/c", f.spacing, "mm", m); NumField("Ktr", f.ktr, "mm", m) }
            Check("Tulangan atas (beton segar > 300 mm di bawahnya)", f.top)
            Text("Pelapis tulangan", style = MaterialTheme.typography.labelLarge)
            Choice(Coating.entries, f.coating) { it.label }
            Check("Kait: selimut samping ≥ 65 mm & ekor ≥ 50 mm", f.sideCover)
            Check("Kait dikekang sengkang", f.confined)
        }
        SectionCard("Sambungan lewatan") {
            FieldRow { m -> NumField("As pasang / As perlu", f.asRatio, "", m); NumField("Fraksi disambung", f.frac, "", m) }
        }
        CalcButton(error, { DevelopmentCalculator.calculate(f.toInput()).report }, onResult)
    }
}
