import java.io.File
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test

plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.workflowai.gemora.core.parser"; compileSdk = 36; defaultConfig { minSdk = 24 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies { implementation(project(":core:model")); testImplementation("junit:junit:4.13.2") }

// The workspace path contains CJK characters. On this Windows/JDK combination
// Gradle's forked JUnit worker serializes that path with the legacy code page and
// then cannot load classes from it (ClassNotFoundException). Keep the production
// source tree untouched, but give the unit-test worker an ASCII-only classpath.
val asciiTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-parser-unit-test")
val prepareAsciiDebugUnitTestClasspath = tasks.register<Sync>("prepareAsciiDebugUnitTestClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "bundleLibRuntimeToJarDebug", ":core:model:bundleLibRuntimeToJarDebug")
    into(asciiTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")) { into("test") }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) { into("parser") }
    from(zipTree(project(":core:model").layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) { into("model") }
}

val asciiReleaseTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-parser-release-unit-test")
val prepareAsciiReleaseUnitTestClasspath = tasks.register<Sync>("prepareAsciiReleaseUnitTestClasspath") {
    dependsOn("compileReleaseUnitTestKotlin", "compileReleaseUnitTestJavaWithJavac", "bundleLibRuntimeToJarRelease", ":core:model:bundleLibRuntimeToJarRelease")
    into(asciiReleaseTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/releaseUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/releaseUnitTest/compileReleaseUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) {
        into("parser")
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
        // The Android test task adds its compiled classes late in
        // configuration. Rewrite after that has happened so the forked worker
        // never receives the CJK workspace path.
        doFirst {
            setClasspath(
                classpath.filter { !it.absolutePath.startsWith(projectRoot) } +
                    files(
                        asciiRoot.resolve("test"),
                        asciiRoot.resolve("parser"),
                        asciiRoot.resolve("model"),
                    ),
            )
        }
    }
}
