plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.grav.app"
    compileSdk = 37
    ndkVersion = "28.2.13676358"
    defaultConfig {
        applicationId = "com.grav.app"; minSdk = 26; targetSdk = 35
        // Bump both for every GitHub release; the in-app updater compares versionName with the release tag.
        versionCode = 3; versionName = "0.3.0"
        buildConfigField("String", "UPDATE_REPO", "\"hachimkf/grav\"")
    }
    // Release key lives outside the repo (see scripts/release.sh). Updates install only when signed with the same key.
    val keystore = providers.gradleProperty("GRAV_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = providers.gradleProperty("GRAV_KEYSTORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("GRAV_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("GRAV_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.03.01"))
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    // Liquid-glass nav bar (same library and version as Mintline). Apache 2.0.
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
