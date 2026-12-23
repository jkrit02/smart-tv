plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
// Given by the release workflow (RELEASE_VERSION, the tag, and the release key) as environment variables;
// none of them on this machine. See ReleaseVersion and ReleaseKey in buildSrc/.
fun fromCi(name: String): String? = providers.environmentVariable(name).orNull
val releaseVersion = fromCi("RELEASE_VERSION")?.takeIf(String::isNotEmpty)?.let(ReleaseVersion::of)
val releaseKey = ReleaseKey.from(::fromCi)
android {
    namespace = "lab.shell"
    compileSdk = 35
    defaultConfig {
        applicationId = "lab.shell"
        minSdk = 26
        targetSdk = 35
        // A release's version from its tag (v1.4.2 is 1.4.2, versionCode 1004002); 0.1 for a build on this machine.
        versionCode = releaseVersion?.code ?: 1
        versionName = releaseVersion?.name ?: "0.1"
        // Nothing about a home or a TV is built in: it's all set on the TV.
    }
    signingConfigs {
        if (releaseKey != null) create("release") {
            storeFile = file(releaseKey.storeFile)
            storePassword = releaseKey.storePassword
            keyAlias = releaseKey.alias
            keyPassword = releaseKey.keyPassword
        }
    }
    buildTypes {
        // Release performance (R8, not debuggable), signed with the release key in CI and with the debug key
        // otherwise, so a build on this machine still installs over ADB.
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (releaseKey != null) "release" else "debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation(project(":document"))
    testImplementation("junit:junit:4.13.2")
}
