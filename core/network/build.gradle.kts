import java.io.File
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test

plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.workflowai.gemora.core.network"; compileSdk = 36; defaultConfig { minSdk = 24 }; buildFeatures { buildConfig = true }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":core:model"))
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

// Keep the forked JUnit worker away from the CJK workspace path. External
// dependency jars retain their normal Gradle-cache locations.
val asciiTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-network-unit-test")
val prepareAsciiDebugUnitTestClasspath = tasks.register<Sync>("prepareAsciiDebugUnitTestClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "bundleLibRuntimeToJarDebug", ":core:model:bundleLibRuntimeToJarDebug")
    into(asciiTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")) { into("test") }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) {
        into("network")
    }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) {
        into("model")
    }
}

val asciiReleaseTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-network-release-unit-test")
val prepareAsciiReleaseUnitTestClasspath = tasks.register<Sync>("prepareAsciiReleaseUnitTestClasspath") {
    dependsOn("compileReleaseUnitTestKotlin", "compileReleaseUnitTestJavaWithJavac", "bundleLibRuntimeToJarRelease", ":core:model:bundleLibRuntimeToJarRelease")
    into(asciiReleaseTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/releaseUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/releaseUnitTest/compileReleaseUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) {
        into("network")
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
                        asciiRoot.resolve("network"),
                        asciiRoot.resolve("model"),
                    ),
            )
        }
    }
}
