import org.jetbrains.kotlin.gradle.dsl.JsModuleKind

plugins {
    kotlin("multiplatform")
}

kotlin {
    js(IR) {
        moduleName = "betoncore"
        browser { }
        binaries.executable()
        compilerOptions { moduleKind.set(JsModuleKind.MODULE_UMD) }
    }
    sourceSets {
        // Memakai ulang mesin perhitungan yang sama dengan aplikasi Android.
        val jsMain by getting {
            kotlin.srcDir("../beton-core/src/main/kotlin")
            kotlin.srcDir("../core/src/main/kotlin")   // pondasi telapak dari Hitung Pondasi
        }
    }
}

/** Menyalin hasil kompilasi + halaman web ke build/site (siap di-host, berjalan offline). */
tasks.register<Copy>("site") {
    dependsOn("compileProductionExecutableKotlinJs")
    from(layout.buildDirectory.dir("compileSync/js/main/productionExecutable/kotlin")) { include("*.js") }
    from("site")
    into(layout.buildDirectory.dir("site"))
}
