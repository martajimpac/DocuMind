import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.marta.documind.shared"
        compileSdk = 37
        minSdk = 24
        androidResources { enable = true }
        withHostTest {}
    }

    // iOS app entry point: MainViewController() in iosMain. Building it needs macOS with Xcode.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.components.ui.tooling.preview)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.jetbrains.navigation.compose)
            implementation(project.dependencies.platform(libs.supabase.bom))
            implementation(libs.supabase.auth)
            implementation(libs.supabase.postgrest)
            implementation(libs.supabase.storage)
            // Same version supabase-kt already brings; used to call the DocuMind backend.
            implementation(libs.ktor.client.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.marta.documind.resources"
    generateResClass = always
}

// Mutation testing with PIT: ./gradlew :shared:pitest
// The PIT Gradle plugin does not support KMP + AGP 9 modules, so PIT runs from its command line
// with the classes and classpath of testAndroidHostTest. Report: shared/build/reports/pitest/index.html
val pitest by configurations.creating
dependencies { pitest(libs.pitest.command.line) }

tasks.register<JavaExec>("pitest") {
    group = "verification"
    description = "Runs mutation testing on the business logic of :shared with PIT."

    val hostTest = tasks.named<Test>("testAndroidHostTest").get()
    val testClasspath = hostTest.classpath
    // The test classpath gets the production code as a jar, and PIT only mutates class folders.
    val mainClassesDir = layout.buildDirectory.dir("classes/kotlin/android/main").get().asFile
    val classPathFile = layout.buildDirectory.file("pitest/classpath.txt").get().asFile
    val reportDir = layout.buildDirectory.dir("reports/pitest").get().asFile
    val sourceDirs = listOf("src/commonMain/kotlin", "src/androidMain/kotlin").map { file(it) }

    inputs.files(testClasspath).withPropertyName("testClasspath").withNormalizer(ClasspathNormalizer::class.java)
    outputs.dir(reportDir)
    classpath = pitest
    mainClass = "org.pitest.mutationtest.commandline.MutationCoverageReport"

    // Logic with tests: domain, data DTOs, navigation, ViewModels and UI helpers.
    val targetClasses = listOf(
        "com.marta.documind.domain.*",
        "com.marta.documind.data.remote.*",
        "com.marta.documind.navigation.*",
        "com.marta.documind.ui.screens.*",
        "com.marta.documind.ui.files.*",
        "com.marta.documind.ui.utils.*",
    )
    // Tests live in the same packages, so they are excluded explicitly. Compose layouts,
    // generated code and platform glue are not unit tested.
    val excludedClasses = listOf(
        "*Test",
        "*Test\$*",
        "com.marta.documind.testing.*",
        "com.marta.documind.resources.*",
        "*ComposableSingletons*",
        "*Screen*",
        "*Tab*",
        "*Section*",
        "*Layout*",
        "com.marta.documind.navigation.AppNavigation*",
        "com.marta.documind.navigation.Routes*",
        "com.marta.documind.navigation.*Route",
        "com.marta.documind.ui.screens.detail.ChatEntry*",
        "com.marta.documind.ui.screens.detail.RevenueRow*",
        "com.marta.documind.ui.screens.detail.LabTool*",
        "com.marta.documind.ui.files.PdfPicker_android*",
        "com.marta.documind.ui.utils.*_android*",
        "com.marta.documind.ui.utils.ObserveAsEvents*",
        "com.marta.documind.ui.utils.NotebookMessages*",
        "com.marta.documind.data.remote.HttpEngine*",
        "*\$\$serializer",
    )

    doFirst {
        classPathFile.parentFile.mkdirs()
        val entries = listOf(mainClassesDir) + testClasspath.files
        classPathFile.writeText(entries.joinToString("\n") { it.absolutePath })
    }
    args(
        "--classPathFile", classPathFile.absolutePath,
        "--mutableCodePaths", mainClassesDir.absolutePath,
        "--useClasspathJar", "true",
        "--targetClasses", targetClasses.joinToString(","),
        "--excludedClasses", excludedClasses.joinToString(","),
        "--targetTests", "com.marta.documind.*Test",
        "--sourceDirs", sourceDirs.joinToString(",") { it.absolutePath },
        "--reportDir", reportDir.absolutePath,
        "--outputFormats", "HTML,XML",
        "--timestampedReports", "false",
        "--threads", Runtime.getRuntime().availableProcessors().coerceAtMost(4).toString(),
        "--timeoutConst", "8000",
        // Code generated by the Kotlin and Compose compilers: mutating it only creates noise.
        // The @Composable helpers (formatFileSize, defaultPdfFileName) need UI tests, not unit tests.
        "--excludedMethods",
        "equals,hashCode,toString,component*,copy,copy\$default,formatFileSize,defaultPdfFileName",
        "--avoidCallsTo",
        "kotlin.jvm.internal,kotlin.ResultKt,kotlinx.coroutines.DebugStringsKt,androidx.compose.runtime.ComposerKt",
        // PIT defaults without NULL_RETURNS: in Kotlin it mostly hits the coroutine state machines.
        "--mutators",
        "CONDITIONALS_BOUNDARY,INCREMENTS,INVERT_NEGS,MATH,NEGATE_CONDITIONALS,VOID_METHOD_CALLS," +
            "EMPTY_RETURNS,FALSE_RETURNS,TRUE_RETURNS,PRIMITIVE_RETURNS",
    )
}
