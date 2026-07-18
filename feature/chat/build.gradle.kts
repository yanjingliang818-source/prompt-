import java.io.File
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test

plugins { id("com.android.library"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace = "com.workflowai.gemora.feature.chat"; compileSdk = 36; defaultConfig { minSdk = 24 }; buildFeatures { compose = true; buildConfig = true }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:parser"))
    implementation(project(":core:design"))
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")
}

// Keep the forked JVM test worker independent of the CJK workspace path on
// Windows, matching the other native modules' test setup.
val asciiTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-chat-unit-test")
val prepareAsciiDebugUnitTestClasspath = tasks.register<Sync>("prepareAsciiDebugUnitTestClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "bundleLibRuntimeToJarDebug", ":core:model:bundleLibRuntimeToJarDebug", ":core:parser:bundleLibRuntimeToJarDebug", ":core:design:bundleLibRuntimeToJarDebug")
    into(asciiTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")) { into("test") }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) { into("chat") }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) { into("model") }
    from(zipTree(project(":core:parser").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) { into("parser") }
    from(zipTree(project(":core:design").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) { into("design") }
}

val asciiReleaseTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-chat-release-unit-test")
val prepareAsciiReleaseUnitTestClasspath = tasks.register<Sync>("prepareAsciiReleaseUnitTestClasspath") {
    dependsOn(
        "compileReleaseUnitTestKotlin",
        "compileReleaseUnitTestJavaWithJavac",
        "bundleLibRuntimeToJarRelease",
        ":core:model:bundleLibRuntimeToJarRelease",
        ":core:parser:bundleLibRuntimeToJarRelease",
        ":core:design:bundleLibRuntimeToJarRelease",
    )
    into(asciiReleaseTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/releaseUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/releaseUnitTest/compileReleaseUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) { into("chat") }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) { into("model") }
    from(zipTree(project(":core:parser").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) { into("parser") }
    from(zipTree(project(":core:design").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) { into("design") }
}

tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest" || name == "testReleaseUnitTest") {
        val asciiRoot = if (name == "testDebugUnitTest") asciiTestRoot else asciiReleaseTestRoot
        val prepareClasspath = if (name == "testDebugUnitTest") {
            prepareAsciiDebugUnitTestClasspath
        } else {
            prepareAsciiReleaseUnitTestClasspath
        }
        dependsOn(prepareClasspath)
        val projectRoot = rootProject.projectDir.absolutePath
        doFirst {
            setClasspath(
                classpath.filter { !it.absolutePath.startsWith(projectRoot) } +
                    files(
                        asciiRoot.resolve("test"),
                        asciiRoot.resolve("chat"),
                        asciiRoot.resolve("model"),
                        asciiRoot.resolve("parser"),
                        asciiRoot.resolve("design"),
                    ),
            )
        }
    }
}
