import java.io.File
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test

plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.workflowai.gemora.core.model"; compileSdk = 36; defaultConfig { minSdk = 24 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies { testImplementation("junit:junit:4.13.2") }

// The workspace path contains CJK characters. On Windows/JDK 17, the forked
// JUnit worker can deserialize that path with the legacy code page and report
// ClassNotFoundException before any test executes. Keep production outputs in
// place, but give the model unit-test worker an ASCII-only classpath.
val asciiTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-model-unit-test")
val prepareAsciiDebugUnitTestClasspath = tasks.register<Sync>("prepareAsciiDebugUnitTestClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "compileDebugUnitTestJavaWithJavac", "bundleLibRuntimeToJarDebug")
    into(asciiTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/debugUnitTest/compileDebugUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"))) {
        into("model")
    }
}

val asciiReleaseTestRoot = File(System.getProperty("java.io.tmpdir"), "gemora-model-release-unit-test")
val prepareAsciiReleaseUnitTestClasspath = tasks.register<Sync>("prepareAsciiReleaseUnitTestClasspath") {
    dependsOn("compileReleaseUnitTestKotlin", "compileReleaseUnitTestJavaWithJavac", "bundleLibRuntimeToJarRelease")
    into(asciiReleaseTestRoot)
    from(layout.buildDirectory.dir("tmp/kotlin-classes/releaseUnitTest")) { into("test") }
    from(layout.buildDirectory.dir("intermediates/javac/releaseUnitTest/compileReleaseUnitTestJavaWithJavac/classes")) {
        into("test")
    }
    from(zipTree(layout.buildDirectory.file("intermediates/runtime_library_classes_jar/release/bundleLibRuntimeToJarRelease/classes.jar"))) {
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
                        asciiRoot.resolve("model"),
                    ),
            )
        }
    }
}
