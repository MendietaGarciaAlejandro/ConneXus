import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinxSerialization)
}

// ---------------------------------------------------------------------
// Configuración de Supabase
//
// Se lee de local.properties (que no se sube a git) o de variables de
// entorno, y se genera el objeto SupabaseConfig para el código común.
// Ver local.properties.example.
// ---------------------------------------------------------------------
val propiedadesLocales = Properties().apply {
    val archivo = rootProject.file("local.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}

fun configuracion(clave: String, variableEntorno: String): String =
    propiedadesLocales.getProperty(clave)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(variableEntorno)?.trim()
        ?: ""

val generarSupabaseConfig by tasks.registering {
    val url = configuracion("supabase.url", "SUPABASE_URL")
    val clave = configuracion("supabase.publishableKey", "SUPABASE_PUBLISHABLE_KEY")
    val salida = layout.buildDirectory.dir("generated/supabaseConfig/kotlin")

    inputs.property("url", url)
    inputs.property("clave", clave)
    outputs.dir(salida)

    doLast {
        require(url.startsWith("https://") && clave.isNotEmpty()) {
            "Falta la configuración de Supabase. Copia local.properties.example a " +
                "local.properties y rellena supabase.url y supabase.publishableKey."
        }
        require(!clave.startsWith("sb_secret_") && !clave.startsWith("eyJ")) {
            "supabase.publishableKey debe ser la clave sb_publishable_..., nunca una clave secreta."
        }
        val archivo = salida.get().file("org/connexuss/project/config/SupabaseConfig.kt").asFile
        archivo.parentFile.mkdirs()
        archivo.writeText(
            """
            |// Archivo generado por la tarea generarSupabaseConfig. No editar.
            |package org.connexuss.project.config
            |
            |object SupabaseConfig {
            |    const val URL = "$url"
            |    const val PUBLISHABLE_KEY = "$clave"
            |}
            |""".trimMargin()
        )
    }
}
android {
    namespace = "org.connexuss.project"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "org.connexuss.project"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    packaging {
        resources {
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }


    jvm("desktop")

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            commonWebpackConfig {
                mode = org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig.Mode.DEVELOPMENT
                outputFileName = "composeApp.js"
            }
        }
        compilerOptions {
            freeCompilerArgs.add("-Xwasm-use-new-exception-proposal")
            //freeCompilerArgs.add("-Xwasm-use-traps-instead-of-exceptions")
        }
        binaries.executable()

    }

    sourceSets {
        val desktopMain by getting

        commonMain {
            kotlin.srcDir(generarSupabaseConfig)
        }

        commonMain.dependencies {
            // Compose
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.preview)
            implementation(libs.compose.material)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons)
            implementation(libs.compose.resources)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.navigation.compose)

            // Kotlin
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)

            // Supabase y Ktor
            implementation(libs.supabase.auth)
            implementation(libs.supabase.functions)
            implementation(libs.supabase.postgrest)
            implementation(libs.supabase.realtime)
            implementation(libs.supabase.storage)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)

            // Cifrado y persistencia
            implementation(libs.cryptography.core)
            implementation(libs.settings.core)
            implementation(libs.settings.coroutines)
            implementation(libs.settings.serialization)
            implementation(libs.settings.noarg)
            implementation(libs.settings.observable)
        }

        androidMain.dependencies {
            implementation(libs.activity.compose)
            implementation(libs.coil.compose)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.cryptography.provider.jdk)
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.cryptography.provider.jdk)
        }

        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            implementation(libs.cryptography.provider.webcrypto)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

compose.desktop {
    application {
        mainClass = "org.connexuss.project.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.AppImage, TargetFormat.Rpm)
            //packageName = "org.connexuss.project"
            packageVersion = "1.0.0"
            windows {
                iconFile.set(project.file("src/commonMain/composeResources/drawable/connexus_windows.ico"))
                packageName = "ConneXus"
                // Para que no salga le icono de Java y salga el que yo quiero en la JVM

            }
            linux {
                iconFile.set(project.file("src/commonMain/composeResources/drawable/connexus_linux.png"))
                packageName = "ConneXus"
            }
        }
    }
}
