package id.beton.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.beton.core.ColumnCalculator
import id.beton.core.ColumnInput
import id.beton.core.ColumnLoad
import id.beton.core.Report

class LoadRow(name: String, pu: String, mux: String, muy: String, vux: String, vuy: String) {
    val name = mutableStateOf(name); val pu = mutableStateOf(pu)
    val mux = mutableStateOf(mux); val muy = mutableStateOf(muy)
    val vux = mutableStateOf(vux); val vuy = mutableStateOf(vuy)
    fun toLoad(k: Int) = ColumnLoad(name.value.ifBlank { "Komb. $k" }, pu.req("Pu komb. $k"),
        mux.opt() ?: 0.0, muy.opt() ?: 0.0, vux.opt() ?: 0.0, vuy.opt() ?: 0.0)
}

enum class ColShape(val label: String) { RECT("Persegi / persegi panjang"), TIED("Lingkaran (sengkang)"), SPIRAL("Lingkaran (spiral)") }

class ColumnForm {
    val common = CommonForm().apply { fc.value = "30"; fyt.value = "420" }
    val shape = mutableStateOf(ColShape.RECT)
    val b = mutableStateOf("500"); val h = mutableStateOf("500"); val cover = mutableStateOf("40")
    val dt = mutableStateOf("10"); val db = mutableStateOf("19")
    val nb = mutableStateOf("4"); val nh = mutableStateOf("4"); val nc = mutableStateOf("8")
    val legsX = mutableStateOf("4"); val legsY = mutableStateOf("4")
    val lu = mutableStateOf("3.5"); val k = mutableStateOf("1.0"); val sumMnb = mutableStateOf("")
    val s = mutableStateOf("")
    val loads = mutableStateListOf(
        LoadRow("Komb. 1", "1800", "120", "60", "80", "60"),
        LoadRow("Komb. 2", "900", "180", "40", "110", "50"),
    )

    fun toInput(): ColumnInput {
        if (loads.isEmpty()) throw InputError("Kombinasi beban belum diisi")
        val circ = shape.value != ColShape.RECT
        return ColumnInput(
            project = common.info(), system = common.system.value, m = common.materials(),
            circular = circ, spiral = shape.value == ColShape.SPIRAL,
            b = b.req(if (circ) "D" else "b"), h = if (circ) b.req("D") else h.req("h"),
            cover = cover.req("selimut"), dTie = dt.req("Ø sengkang"), db = db.req("D tulangan"),
            nb = if (circ) 2 else nb.reqInt("nb").coerceAtLeast(2), nh = if (circ) 2 else nh.reqInt("nh").coerceAtLeast(2),
            nCircle = if (circ) nc.reqInt("jumlah tulangan") else 8,
            legsX = legsX.reqInt("kaki x"), legsY = legsY.reqInt("kaki y"),
            lu = lu.req("lu"), k = k.req("k"), sumMnb = sumMnb.opt() ?: 0.0, sUser = s.opt(),
            loads = loads.mapIndexed { i, r -> r.toLoad(i + 1) },
        )
    }
}

@Composable
fun ColumnScreen(f: ColumnForm, onResult: (Report) -> Unit) {
    val error = remember { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        CommonFields(f.common)
        SectionCard("Penampang") {
            Choice(ColShape.entries, f.shape) { it.label }
            val circ = f.shape.value != ColShape.RECT
            if (circ) FieldRow { m -> NumField("Diameter D", f.b, "mm", m); NumField("Jumlah tulangan", f.nc, "btg", m) }
            else {
                FieldRow { m -> NumField("Lebar b (x)", f.b, "mm", m); NumField("Tinggi h (y)", f.h, "mm", m) }
                FieldRow { m -> NumField("Batang sisi b", f.nb, "btg", m); NumField("Batang sisi h", f.nh, "btg", m) }
                FieldRow { m -> NumField("Kaki sengkang x", f.legsX, "", m); NumField("Kaki sengkang y", f.legsY, "", m) }
            }
            FieldRow { m -> NumField("Selimut", f.cover, "mm", m); NumField("Ø sengkang", f.dt, "mm", m); NumField("D tulangan", f.db, "mm", m) }
            FieldRow { m -> NumField("Tinggi bersih lu", f.lu, "m", m); NumField("Faktor k", f.k, "", m) }
            FieldRow { m -> NumField("ΣMnb balok (SCWB)", f.sumMnb, "kNm", m); NumField("s sengkang lo", f.s, "mm", m) }
            Text("Kosongkan s untuk jarak otomatis, ΣMnb untuk melewati kontrol kolom kuat–balok lemah.", style = MaterialTheme.typography.bodySmall)
        }
        SectionCard("Kombinasi beban terfaktor") {
            f.loads.forEachIndexed { i, r ->
                FieldRow { m -> TextField1("Nama", r.name, m); NumField("Pu", r.pu, "kN", m) }
                FieldRow { m -> NumField("Mux", r.mux, "kNm", m); NumField("Muy", r.muy, "kNm", m) }
                FieldRow { m -> NumField("Vux", r.vux, "kN", m); NumField("Vuy", r.vuy, "kN", m) }
                TextButton(onClick = { f.loads.removeAt(i) }) { Text("Hapus ${r.name.value}") }
            }
            TextButton(onClick = { f.loads.add(LoadRow("Komb. ${f.loads.size + 1}", "", "0", "0", "0", "0")) }) { Text("+ Tambah kombinasi") }
        }
        error.value?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
        Button(
            onClick = {
                error.value = null
                try { onResult(ColumnCalculator.calculate(f.toInput()).report) } catch (e: Exception) { error.value = e.message }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) { Text("Hitung") }
    }
}
