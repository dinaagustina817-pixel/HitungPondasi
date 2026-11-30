package id.beton.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.beton.core.BeamCalculator
import id.beton.core.BeamInput
import id.beton.core.Report
import id.beton.core.SupportType

class BeamForm {
    val common = CommonForm()
    val b = mutableStateOf("300"); val h = mutableStateOf("500"); val cover = mutableStateOf("40")
    val ds = mutableStateOf("10"); val db = mutableStateOf("16"); val legs = mutableStateOf("2")
    val ln = mutableStateOf("5"); val support = mutableStateOf(SupportType.BOTH_ENDS)
    val muNegS = mutableStateOf("120"); val muPosS = mutableStateOf("60")
    val muPosF = mutableStateOf("80"); val muNegF = mutableStateOf("0")
    val vuS = mutableStateOf("120"); val vuF = mutableStateOf("70")
    val wu = mutableStateOf("20"); val tu = mutableStateOf("0")
    val nTopS = mutableStateOf(""); val nBotS = mutableStateOf("")
    val nTopF = mutableStateOf(""); val nBotF = mutableStateOf("")
    val sS = mutableStateOf(""); val sF = mutableStateOf("")

    fun toInput() = BeamInput(
        project = common.info(), system = common.system.value, m = common.materials(),
        b = b.req("b"), h = h.req("h"), cover = cover.req("selimut"), dStirrup = ds.req("Ø sengkang"),
        db = db.req("D tulangan"), legs = legs.reqInt("kaki sengkang"), ln = ln.req("ln"), support = support.value,
        muNegSupport = muNegS.opt() ?: 0.0, muPosSupport = muPosS.opt() ?: 0.0,
        muPosField = muPosF.opt() ?: 0.0, muNegField = muNegF.opt() ?: 0.0,
        vuSupport = vuS.opt() ?: 0.0, vuField = vuF.opt() ?: 0.0, wu = wu.opt() ?: 0.0, tu = tu.opt() ?: 0.0,
        nTopSupport = nTopS.optInt(), nBotSupport = nBotS.optInt(), nTopField = nTopF.optInt(), nBotField = nBotF.optInt(),
        sSupport = sS.opt(), sField = sF.opt(),
    )
}

@Composable
fun BeamScreen(f: BeamForm, onResult: (Report) -> Unit) {
    val error = remember { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        CommonFields(f.common)
        SectionCard("Penampang") {
            FieldRow { m -> NumField("Lebar b", f.b, "mm", m); NumField("Tinggi h", f.h, "mm", m) }
            FieldRow { m -> NumField("Selimut", f.cover, "mm", m); NumField("Ø sengkang", f.ds, "mm", m) }
            FieldRow { m -> NumField("D tulangan", f.db, "mm", m); NumField("Kaki sengkang", f.legs, "", m) }
            FieldRow { m -> NumField("Bentang bersih ln", f.ln, "m", m) }
            Text("Kondisi tumpuan", style = MaterialTheme.typography.labelLarge)
            Choice(SupportType.entries, f.support) { it.label }
        }
        SectionCard("Gaya dalam terfaktor") {
            FieldRow { m -> NumField("Mu⁻ tumpuan", f.muNegS, "kNm", m); NumField("Mu⁺ tumpuan", f.muPosS, "kNm", m) }
            FieldRow { m -> NumField("Mu⁺ lapangan", f.muPosF, "kNm", m); NumField("Mu⁻ lapangan", f.muNegF, "kNm", m) }
            FieldRow { m -> NumField("Vu tumpuan", f.vuS, "kN", m); NumField("Vu lapangan", f.vuF, "kN", m) }
            FieldRow { m -> NumField("wu (1.2D+1.0L)", f.wu, "kN/m", m); NumField("Torsi Tu", f.tu, "kNm", m) }
        }
        SectionCard("Tulangan (kosongkan = otomatis)") {
            FieldRow { m -> NumField("Atas tumpuan", f.nTopS, "btg", m); NumField("Bawah tumpuan", f.nBotS, "btg", m) }
            FieldRow { m -> NumField("Atas lapangan", f.nTopF, "btg", m); NumField("Bawah lapangan", f.nBotF, "btg", m) }
            FieldRow { m -> NumField("s sengkang tumpuan", f.sS, "mm", m); NumField("s sengkang lapangan", f.sF, "mm", m) }
        }
        error.value?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
        Button(
            onClick = {
                error.value = null
                try { onResult(BeamCalculator.calculate(f.toInput()).report) } catch (e: Exception) { error.value = e.message }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) { Text("Hitung") }
    }
}
