import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val googleWebClientId: String = localProps.getProperty("google.webClientId", "")
val welcomeEmailScriptUrl: String = localProps.getProperty("welcomeEmail.scriptUrl", "")
val iotHmacKey: String = localProps.getProperty("iot.hmacKey", "")
val syncScriptUrl: String = localProps.getProperty("sync.scriptUrl", "")
val syncHmacKey: String = localProps.getProperty("sync.hmacKey", "")

android {
    namespace = "com.example.temporaptor"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.temporaptor"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("String", "WELCOME_EMAIL_SCRIPT_URL", "\"$welcomeEmailScriptUrl\"")
        buildConfigField("String", "IOT_HMAC_KEY", "\"$iotHmacKey\"")
        buildConfigField("String", "SYNC_SCRIPT_URL", "\"$syncScriptUrl\"")
        buildConfigField("String", "SYNC_HMAC_KEY", "\"$syncHmacKey\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
