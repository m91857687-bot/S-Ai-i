import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

fun loadPropertiesFile(file: java.io.File): Properties = Properties().apply {
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val envConfig = loadPropertiesFile(rootProject.file(".env"))
val localConfig = loadPropertiesFile(rootProject.file("local.properties"))

fun configValue(name: String, defaultValue: String = ""): String {
    val envVal = envConfig.getProperty(name, "").trim().trim('"')
    if (envVal.isNotEmpty() && !envVal.startsWith("YOUR_")) return envVal
    val prop = (project.findProperty(name) as String?)?.trim()?.trim('"').orEmpty()
    if (prop.isNotEmpty() && !prop.startsWith("YOUR_")) return prop
    val sysEnvVal = System.getenv(name)?.trim()?.trim('"').orEmpty()
    if (sysEnvVal.isNotEmpty() && !sysEnvVal.startsWith("YOUR_")) return sysEnvVal
    val localVal = localConfig.getProperty(name, "").trim().trim('"')
    if (localVal.isNotEmpty() && !localVal.startsWith("YOUR_")) return localVal
    return defaultValue
}

fun buildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.sai.admin"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sai.admin"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "SUPABASE_URL",
            buildConfigString(configValue("SUPABASE_URL", "https://iznpbgobpxiznkflgueo.supabase.co").trimEnd('/'))
        )
        buildConfigField(
            "String",
            "SUPABASE_ANON_KEY",
            buildConfigString(configValue("SUPABASE_ANON_KEY", "sb_publishable_bbdXtbKStv8zOsGKuyjxOw_vXFUigVb"))
        )
        val adminGateway = configValue(
            "S_AI_ADMIN_GATEWAY_URL",
            configValue("S_AI_API_BASE_URL", "https://lucky-glade-a30e.m92748dot.workers.dev")
        ).trimEnd('/')
        buildConfigField(
            "String",
            "S_AI_ADMIN_GATEWAY_URL",
            buildConfigString(adminGateway)
        )
        buildConfigField(
            "String",
            "ADMIN_OWNER_EMAIL",
            buildConfigString("m70856991@gmail.com")
        )
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            val jarDir = file("/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7")
            if (jarDir.exists()) {
                test.systemProperty("robolectric.offline", "true")
                test.systemProperty("robolectric.dependency.dir", jarDir.absolutePath)
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.02.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    testImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    implementation(platform("io.github.jan-tennert.supabase:bom:3.2.6"))
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.ktor:ktor-client-android:3.3.1")
    implementation("io.ktor:ktor-client-content-negotiation:3.3.1")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.3.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.ktor:ktor-client-mock:3.3.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
