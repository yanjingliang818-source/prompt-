plugins { id("com.android.library"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace = "com.workflowai.gemora.feature.settings"; compileSdk = 36; defaultConfig { minSdk = 24 }; buildFeatures { compose = true }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies { implementation(project(":core:model")); implementation(project(":core:design")); implementation(platform("androidx.compose:compose-bom:2026.06.00")); implementation("androidx.compose.material3:material3"); implementation("androidx.compose.material:material-icons-extended") }
