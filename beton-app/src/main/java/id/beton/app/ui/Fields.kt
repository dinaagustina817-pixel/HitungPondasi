package id.beton.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.beton.core.FrameSystem
import id.beton.core.Materials
import id.beton.core.ProjectInfo

/** Mengubah teks menjadi angka; menerima koma sebagai pemisah desimal. */
fun String.num(): Double? = trim().replace(',', '.').toDoubleOrNull()

class InputError(message: String) : Exception(message)

fun MutableState<String>.req(name: String): Double =
    value.num() ?: throw InputError("Nilai \"$name\" belum diisi atau tidak valid")

fun MutableState<String>.reqInt(name: String): Int =
    value.num()?.toInt()?.takeIf { it > 0 } ?: throw InputError("Nilai \"$name\" belum diisi atau tidak valid")

fun MutableState<String>.opt(): Double? = value.trim().takeIf { it.isNotEmpty() }?.num()
fun MutableState<String>.optInt(): Int? = opt()?.toInt()?.takeIf { it > 0 }

@Composable
fun NumField(label: String, state: MutableState<String>, unit: String = "", modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = state.value,
        onValueChange = { state.value = it },
        label = { Text(if (unit.isEmpty()) label else "$label ($unit)") },
        singleLine = true,
        isError = state.value.isNotBlank() && state.value.num() == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.padding(vertical = 2.dp),
    )
}

@Composable
fun TextField1(label: String, state: MutableState<String>, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(state.value, { state.value = it }, label = { Text(label) }, singleLine = true, modifier = modifier.padding(vertical = 2.dp))
}

@Composable
fun FieldRow(content: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        content(Modifier.weight(1f))
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(options: List<T>, selected: MutableState<T>, label: (T) -> String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected.value == o, { selected.value = o }, label = { Text(label(o)) }) }
    }
}

/** Identitas proyek & bahan yang dipakai bersama oleh semua form. */
class CommonForm {
    val project = mutableStateOf("")
    val element = mutableStateOf("")
    val engineer = mutableStateOf("")
    val system = mutableStateOf(FrameSystem.SRPMK)
    val fc = mutableStateOf("25")
    val fy = mutableStateOf("420")
    val fyt = mutableStateOf("280")

    fun info() = ProjectInfo(project.value.trim(), element.value.trim(), engineer.value.trim())
    fun materials() = Materials(fc = fc.req("fc'"), fy = fy.req("fy"), fyt = fyt.req("fyt"))
}

@Composable
fun CommonFields(f: CommonForm) {
    SectionCard("Identitas laporan") {
        TextField1("Nama proyek", f.project)
        FieldRow { m -> TextField1("Elemen (mis. B1 Lt.2)", f.element, m); TextField1("Perencana", f.engineer, m) }
    }
    SectionCard("Sistem struktur & bahan") {
        Choice(FrameSystem.entries, f.system) { it.label }
        Text(f.system.value.full, style = MaterialTheme.typography.bodySmall)
        FieldRow { m -> NumField("fc'", f.fc, "MPa", m); NumField("fy", f.fy, "MPa", m); NumField("fyt", f.fyt, "MPa", m) }
    }
}
