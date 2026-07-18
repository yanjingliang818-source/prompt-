import java.util.Properties
import java.io.File
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signingPropertiesFile = rootProject.file("../.tooling/signing/signing.properties")
val signingProperties = Properties().apply {
    if (signingPropertiesFile.exists()) signingPropertiesFile.inputStream().use(::load)
}

android {
    namespace = "com.workflowai.gemora"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.workflowai.gemora.native"
        minSdk = 24
        targetSdk = 36
        versionCode = 240
        versionName = "2.3.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (signingPropertiesFile.exists()) {
            create("localSelfUse") {
                storeFile = rootProject.file("../.tooling/signing/gemora-selfuse.keystore")
                storePassword = System.getenv("GEMORA_KEYSTORE_PASSWORD")
                    ?: signingProperties.getProperty("storePassword")
                keyAlias = System.getenv("GEMORA_KEY_ALIAS")
                    ?: signingProperties.getProperty("keyAlias")
                keyPassword = System.getenv("GEMORA_KEY_PASSWORD")
                    ?: signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Keep the first self-use release unminified. This avoids toolchain metadata
            // rewriting while the native renderer and Room schema are still evolving.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("localSelfUse")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:parser"))
    implementation(project(":core:data"))
    implementation(project(":core:network"))
    implementation(project(":core:design"))
    implementation(project(":feature:matrix"))
    implementation(project(":feature:chat"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:settings"))

    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// The repository path contains CJK characters.  On Windows the forked JUnit
// worker can deserialize that path with the legacy code page and report
// ClassNotFoundException before any test executes.  Keep production outputs in
// place, but give the two small app unit-test classes an ASCII-only copy of the
// app bytecode (external Gradle-cache dependencies retain their normal paths).
val asciiAppTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-app-unit-test")
val prepareAsciiAppDebugUnitTestClasspath = tasks.register<Sync>("prepareAsciiAppDebugUnitTestClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "compileDebugKotlin", ":core:model:bundleLibRuntimeToJarDebug")
    into(asciiAppTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { into("app") }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) {
        into("model")
    }
}

val asciiAppReleaseTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-app-release-unit-test")
val prepareAsciiAppReleaseUnitTestClasspath = tasks.register<Sync>("prepareAsciiAppReleaseUnitTestClasspath") {
    dependsOn("compileReleaseUnitTestKotlin", "compileReleaseUnitTestJavaWithJavac", "compileReleaseKotlin", ":core:model:bundleLibRuntimeToJarRelease")
    into(asciiAppReleaseTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/releaseUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/releaseUnitTest/compileReleaseUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(layout.buildDirectory.dir("tmp/kotlin-classes/release")) { into("app") }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) {
        into("model")
    }
}

tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest" || name == "testReleaseUnitTest") {
        val asciiRoot = if (name == "testDebugUnitTest") asciiAppTestRoot else asciiAppReleaseTestRoot
        val prepareClasspath = if (name == "testDebugUnitTest") {
            prepareAsciiAppDebugUnitTestClasspath
        } else {
            prepareAsciiAppReleaseUnitTestClasspath
        }
        dependsOn(prepareClasspath)
        val projectRoot = rootProject.projectDir.absolutePath
        doFirst {
            setClasspath(
                classpath.filter { !it.absolutePath.startsWith(projectRoot) } +
                    files(
                        asciiRoot.resolve("test"),
                        asciiRoot.resolve("app"),
                        asciiRoot.resolve("model"),
                    ),
            )
        }
    }
}
