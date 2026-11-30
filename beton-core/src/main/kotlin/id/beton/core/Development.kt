package id.beton.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class Coating(val label: String, val psi: Double) {
    NONE("Tanpa pelapis", 1.0),
    EPOXY_SMALL_COVER("Epoksi, selimut < 3db atau spasi < 6db", 1.5),
    EPOXY("Epoksi lainnya", 1.2),
}

data class DevelopmentInput(
    val project: ProjectInfo = ProjectInfo(),
    val m: Materials = Materials(),
    val db: Double = 16.0,
    val cover: Double = 40.0,           // selimut bersih ke tulangan (mm)
    val spacing: Double = 100.0,        // spasi pusat ke pusat (mm)
    val ktr: Double = 0.0,
    val topBar: Boolean = false,
    val coating: Coating = Coating.NONE,
    val sideCoverHook: Boolean = false, // selimut samping ≥ 65 mm & selimut ekor kait ≥ 50 mm (ψc = 0.7)
    val confinedHook: Boolean = false,  // kait dikekang sengkang (ψr = 0.8)
    val asRatio: Double = 1.0,          // As terpasang / As perlu (untuk kelas sambungan)
    val spliceFraction: Double = 1.0,   // fraksi tulangan yang disambung pada satu lokasi
)

data class DevelopmentResult(val ld: Double, val ldh: Double, val ldc: Double, val lapTension: Double, val lapCompression: Double, val report: Report)

object DevelopmentCalculator {
    fun calculate(i: DevelopmentInput): DevelopmentResult {
        val rb = ReportBuilder("Panjang Penyaluran & Sambungan Lewatan D${fmt(i.db, 0)}", i.project)
        val sq = min(sqrt(i.m.fc), 8.3)
        val fy = i.m.fy
        var ld = 0.0; var ldh = 0.0; var ldc = 0.0; var lapT = 0.0; var lapC = 0.0
        rb.section("1. Data") {
            materials(i.m, withFyt = false)
            value("Diameter tulangan", "db", i.db, "mm", 0)
            value("Selimut bersih", "cc", i.cover, "mm", 0)
            value("Spasi pusat ke pusat", "s", i.spacing, "mm", 0)
            value("Indeks tulangan transversal", "Ktr", i.ktr, "mm", 1)
            value("", "√fc' (≤ 8.3, Ps. 25.4.1.4)", sq, "MPa", 3)
        }
        rb.section("2. Penyaluran Batang Tarik (Ps. 25.4.2.3)") {
            val psiT = value("Faktor lokasi", "ψt", if (i.topBar) 1.3 else 1.0, "", 2)
            val psiE = value("Faktor pelapis (${i.coating.label})", "ψe", i.coating.psi, "", 2)
            val psiTE = value("", "ψt·ψe ≤ 1.7", min(psiT * psiE, 1.7), "", 2)
            val psiS = value("Faktor ukuran", "ψs (0.8 untuk ≤ D19)", if (i.db <= 19) 0.8 else 1.0, "", 2)
            val cb = value("Selimut / setengah spasi terkecil", "cb = min(cc + db/2; s/2)", min(i.cover + i.db / 2, i.spacing / 2), "mm", 1)
            val conf = value("", "(cb + Ktr)/db ≤ 2.5", min((cb + i.ktr) / i.db, 2.5), "", 3)
            ld = value("Panjang penyaluran tarik", "ld = fy·ψt·ψe·ψs/(1.1λ√fc'·(cb+Ktr)/db)·db ≥ 300",
                max(300.0, fy * psiTE * psiS / (1.1 * i.m.lambda * sq * conf) * i.db), "mm", 0)
        }
        rb.section("3. Penyaluran Kait Standar Tarik (Ps. 25.4.3)") {
            val psiE = if (i.coating == Coating.NONE) 1.0 else 1.2
            val psiC = value("Faktor selimut", "ψc", if (i.sideCoverHook) 0.7 else 1.0, "", 2)
            val psiR = value("Faktor pengekangan", "ψr", if (i.confinedHook) 0.8 else 1.0, "", 2)
            ldh = value("Panjang penyaluran kait", "ldh = 0.24fy·ψe·ψc·ψr/(λ√fc')·db ≥ maks(8db; 150)",
                max(max(8 * i.db, 150.0), 0.24 * fy * psiE * psiC * psiR / (i.m.lambda * sq) * i.db), "mm", 0)
            value("Panjang ekor kait 90°", "12db", 12 * i.db, "mm", 0)
        }
        rb.section("4. Penyaluran Batang Tekan (Ps. 25.4.9)") {
            ldc = value("Panjang penyaluran tekan", "ldc = maks(0.24fy/(λ√fc'); 0.043fy)·db ≥ 200",
                max(200.0, max(0.24 * fy / (i.m.lambda * sq), 0.043 * fy) * i.db), "mm", 0)
        }
        rb.section("5. Sambungan Lewatan") {
            val classA = i.asRatio >= 2 && i.spliceFraction <= 0.5
            text("Kelas sambungan tarik (Tabel 25.5.2.1)", "As,pasang/As,perlu = ${fmt(i.asRatio)}; fraksi disambung = ${fmt(i.spliceFraction)}", if (classA) "Kelas A" else "Kelas B")
            lapT = value("Sambungan lewatan tarik", if (classA) "lst = 1.0·ld ≥ 300" else "lst = 1.3·ld ≥ 300", max(300.0, (if (classA) 1.0 else 1.3) * ld), "mm", 0)
            var lc = if (fy <= 420) 0.071 * fy * i.db else (0.13 * fy - 24) * i.db
            if (i.m.fc < 21) lc *= 4.0 / 3
            lapC = value("Sambungan lewatan tekan (Ps. 25.5.5.1)", if (fy <= 420) "lsc = 0.071fy·db ≥ 300" else "lsc = (0.13fy − 24)·db ≥ 300", max(300.0, lc), "mm", 0)
            table(listOf("Jenis", "Panjang (mm)", "Dibulatkan (mm)"), listOf(
                listOf("Penyaluran tarik ld", fmt(ld, 0), fmt(ceil50(ld), 0)),
                listOf("Kait standar ldh", fmt(ldh, 0), fmt(ceil50(ldh), 0)),
                listOf("Penyaluran tekan ldc", fmt(ldc, 0), fmt(ceil50(ldc), 0)),
                listOf("Lewatan tarik", fmt(lapT, 0), fmt(ceil50(lapT), 0)),
                listOf("Lewatan tekan", fmt(lapC, 0), fmt(ceil50(lapC), 0)),
            ))
        }
        return DevelopmentResult(ld, ldh, ldc, lapT, lapC, rb.build())
    }

    private fun ceil50(v: Double) = kotlin.math.ceil(v / 50) * 50
}
