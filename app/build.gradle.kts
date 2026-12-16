import java.io.File
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val appVersionName: String = rootProject.file("VERSION").also {
    require(it.isFile) { "VERSION file is missing at ${it.absolutePath}" }
}.readText().trim().also {
    require(it.isNotEmpty()) { "VERSION file is empty" }
}

val appVersionCode: Int = appVersionName.substringBefore('+').substringBefore('-').split('.').let { parts ->
    require(parts.size == 3) { "Invalid semantic version in VERSION: '$appVersionName' (expected MAJOR.MINOR.PATCH)" }
    val maj = parts[0].toInt()
    val min = parts[1].toInt()
    val pat = parts[2].toInt()
    require(maj >= 0 && min in 0..99 && pat in 0..99) {
        "Version numbers out of bounds in VERSION: '$appVersionName'"
    }
    (maj * 10000 + min * 100 + pat).also { code ->
        require(code >= 1) { "versionCode must be >= 1, got $code" }
    }
}

android {
    namespace = "com.yellowdking.threedkg"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yellowdking.threedkg"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val signingKeyFilePath = System.getenv("SIGNING_KEY_FILE")?.trim()
    val signingStorePassword = System.getenv("SIGNING_STORE_PASSWORD")
    val signingKeyAlias = System.getenv("SIGNING_KEY_ALIAS")
    val signingKeyPassword = System.getenv("SIGNING_KEY_PASSWORD")

    val resolvedKeyFile = signingKeyFilePath
        ?.takeIf { it.isNotEmpty() }
        ?.let { path ->
            val raw = File(path)
            when {
                raw.isAbsolute -> raw
                rootProject.file(path).isFile -> rootProject.file(path)
                else -> file(path)
            }
        }

    val hasReleaseSigning = resolvedKeyFile != null &&
        resolvedKeyFile.isFile &&
        !signingStorePassword.isNullOrBlank() &&
        !signingKeyAlias.isNullOrBlank() &&
        !signingKeyPassword.isNullOrBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = resolvedKeyFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
}
