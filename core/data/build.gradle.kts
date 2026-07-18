import java.io.File
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test

plugins { id("com.android.library"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.kapt") }
android { namespace = "com.workflowai.gemora.core.data"; compileSdk = 36; defaultConfig { minSdk = 24 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":core:model"))
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    kapt("androidx.room:room-compiler:2.8.4")
    implementation("androidx.datastore:datastore-preferences:1.2.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
kapt {
    correctErrorTypes = true
    arguments { arg("room.schemaLocation", "$projectDir/schemas") }
}

// Room/data tests also run in a forked worker; keep project bytecode in an
// ASCII-only temporary classpath for Windows legacy-code-page compatibility.
val asciiTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-data-unit-test")
val prepareAsciiDebugUnitTestClasspath = tasks.register<Sync>("prepareAsciiDebugUnitTestClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "bundleLibRuntimeToJarDebug", ":core:model:bundleLibRuntimeToJarDebug")
    into(asciiTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")) { into("test") }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) {
        into("data")
    }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) {
        into("model")
    }
}

val asciiReleaseTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-data-release-unit-test")
val prepareAsciiReleaseUnitTestClasspath = tasks.register<Sync>("prepareAsciiReleaseUnitTestClasspath") {
    dependsOn("compileReleaseUnitTestKotlin", "compileReleaseUnitTestJavaWithJavac", "bundleLibRuntimeToJarRelease", ":core:model:bundleLibRuntimeToJarRelease")
    into(asciiReleaseTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/releaseUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/releaseUnitTest/compileReleaseUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) {
        into("data")
    }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) {
        into("model")
    }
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
                        asciiRoot.resolve("data"),
                        asciiRoot.resolve("model"),
                    ),
            )
        }
    }
}
