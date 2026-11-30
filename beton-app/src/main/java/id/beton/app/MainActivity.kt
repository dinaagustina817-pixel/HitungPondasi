package id.beton.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.beton.app.ui.BeamForm
import id.beton.app.ui.BeamScreen
import id.beton.app.ui.ColumnForm
import id.beton.app.ui.ColumnScreen
import id.beton.app.ui.DevForm
import id.beton.app.ui.DevScreen
import id.beton.app.ui.ResultScreen
import id.beton.app.ui.SlabForm
import id.beton.app.ui.SlabScreen
import id.beton.core.Report

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object Beam : Screen
    data object Column : Screen
    data object Slab : Screen
    data object Dev : Screen
    data class Result(val report: Report, val from: Screen) : Screen
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App() {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val beamForm = remember { BeamForm() }
    val colForm = remember { ColumnForm() }
    val slabForm = remember { SlabForm() }
    val devForm = remember { DevForm() }
    val back: () -> Unit = {
        screen = when (val s = screen) {
            is Screen.Result -> s.from
            else -> Screen.Home
        }
    }
    BackHandler(enabled = screen != Screen.Home, onBack = back)

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(when (screen) {
                    Screen.Home -> "Hitung Beton"
                    Screen.Beam -> "Balok"
                    Screen.Column -> "Kolom"
                    Screen.Slab -> "Pelat"
                    Screen.Dev -> "Panjang Penyaluran"
                    is Screen.Result -> "Hasil Perhitungan"
                })
            },
            navigationIcon = {
                if (screen != Screen.Home) IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            when (val s = screen) {
                Screen.Home -> Home(onBeam = { screen = Screen.Beam }, onColumn = { screen = Screen.Column },
                    onSlab = { screen = Screen.Slab }, onDev = { screen = Screen.Dev })
                Screen.Beam -> BeamScreen(beamForm) { screen = Screen.Result(it, Screen.Beam) }
                Screen.Column -> ColumnScreen(colForm) { screen = Screen.Result(it, Screen.Column) }
                Screen.Slab -> SlabScreen(slabForm) { screen = Screen.Result(it, Screen.Slab) }
                Screen.Dev -> DevScreen(devForm) { screen = Screen.Result(it, Screen.Dev) }
                is Screen.Result -> ResultScreen(s.report)
            }
        }
    }
}

@Composable
private fun Home(onBeam: () -> Unit, onColumn: () -> Unit, onSlab: () -> Unit, onDev: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        MenuCard("Balok Persegi (SRPMB / SRPMM / SRPMK)",
            "Lentur tumpuan & lapangan (kompatibilitas regangan), syarat tulangan, geser desain kapasitas, torsi, tulangan otomatis.",
            onBeam)
        MenuCard("Kolom Persegi & Lingkaran (SRPMB / SRPMM / SRPMK)",
            "Diagram interaksi P–M, lentur dua arah (Bresler), kelangsingan, kolom kuat–balok lemah, geser, tulangan pengekang.",
            onColumn)
        MenuCard("Pelat Satu & Dua Arah",
            "Tebal minimum, pembebanan, momen metode jalur atau input, tulangan lentur & susut, kontrol geser.",
            onSlab)
        MenuCard("Panjang Penyaluran & Sambungan Lewatan",
            "ld tarik, kait standar ldh, penyaluran tekan, sambungan lewatan kelas A/B dan tekan.",
            onDev)
        Text(
            "Acuan: SNI 2847:2019. Hasil perhitungan wajib diperiksa oleh perencana yang berwenang.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun MenuCard(title: String, desc: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(desc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
