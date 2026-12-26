import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.jetbrains.compose.desktop.application.dsl.AotMode
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

val repoRoot: File = rootDir.parentFile
val cargoTarget = File(System.getenv("CARGO_TARGET_DIR") ?: "$repoRoot/target")
val hostLibDir = File(cargoTarget, "release")
// Laid out as Compose expects: `common/` for every OS, `linux-x64/` for this one.
val appResources = layout.buildDirectory.dir("generated/appResources")

// Same transport as Android: the app talks to the server only over Tor.
// The Kotlin bindings come with the shared UI module (../android/ui),
// generated there from the host library; the crate exports the same
// interface in every feature set, so they load this library too.
// -PqxpFfiFeatures=direct adds plain TCP to a local server, for soak runs
// only; release packaging refuses it.
val extraFfiFeatures: List<String> = providers.gradleProperty("qxpFfiFeatures").orNull
    ?.split(',')?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()
val directTransport = "direct" in extraFfiFeatures
val ffiFeatures = (listOf("tor", "bindgen") + extraFfiFeatures).joinToString(",")

val cargoRelease = tasks.register<Exec>("cargoRelease") {
    workingDir = repoRoot
    commandLine("cargo", "build", "--locked", "--release", "-p", "qxp-ffi", "--features", ffiFeatures)
}

// The library and the folder Compose loads it from, per OS. On Linux it ships stripped; the symbol table
// only serves server logs.
val hostOs = System.getProperty("os.name").lowercase()
val (ffiLib, ffiDir) = when {
    hostOs.startsWith("windows") -> "qxp_ffi.dll" to "windows-x64"
    hostOs.startsWith("mac") -> "libqxp_ffi.dylib" to if (System.getProperty("os.arch") == "aarch64") "macos-arm64" else "macos-x64"
    else -> "libqxp_ffi.so" to "linux-x64"
}
val nativeLib = tasks.register<Exec>("nativeLib") {
    dependsOn(cargoRelease)
    val built = File(cargoTarget, "release/$ffiLib")
    val out = appResources.get().file("$ffiDir/$ffiLib").asFile
    outputs.file(out)
    doFirst { out.parentFile.mkdirs() }
    if (ffiDir == "linux-x64") commandLine("strip", "-o", out.path, built.path) else commandLine("cmake", "-E", "copy", built.path, out.path)
}

val sourceDateEpoch = providers.environmentVariable("SOURCE_DATE_EPOCH")

// Spike only: a configuration signed with fresh keys; only public keys in it.
val spikeConfig = tasks.register<Exec>("spikeConfig") {
    dependsOn(cargoRelease)
    val out = appResources.get().file("common/spike-config.qxcf").asFile
    outputs.file(out)
    doFirst {
        out.parentFile.mkdirs()
        standardOutput = out.outputStream()
    }
    // Release packages (SOURCE_DATE_EPOCH set) copy the committed placeholder so that two builds
    // of one commit are identical; public keys only, NOT for production.
    if (sourceDateEpoch.isPresent) commandLine("cat", File(repoRoot, "release/placeholder-server-config.qxcf").path)
    else commandLine("$hostLibDir/qxp-test-config")
}

// The AOT cache (JEP 483, 514, 515) needs JDK 25; Gradle has to run on it or find it. ProGuard
// reads the JDK classes from jmods/, which Temurin 25 ships as a separate archive.
val jdk25: String = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    .get().metadata.installationPath.asFile.path

kotlin {
    jvmToolchain(25)
    jvm()

    sourceSets {
        all {
            languageSettings.optIn("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        }
        commonMain.dependencies {
            implementation(libs.material3)
        }
        jvmMain {
            kotlin.srcDir(if (directTransport) "src/transportDirect/kotlin" else "src/transportTor/kotlin")
            dependencies {
                // The screens, theme, strings and state shared with Android.
                implementation("com.getqxchat:ui")
                implementation(libs.compose.ui)
                implementation(libs.jna)
                implementation(libs.coroutines.swing)
            }
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.ui.test)
        }
    }
}

// UI tests and screenshots render into an off-screen Skia surface: no window opens.
// -PscreensDir=<dir> writes the PNGs there (default build/screens).
tasks.named<Test>("jvmTest") {
    systemProperty("java.awt.headless", "true")
    systemProperty("qxp.screensDir", providers.gradleProperty("screensDir").getOrElse(layout.buildDirectory.dir("screens").get().asFile.path))
    // Times in the screenshots do not depend on the machine running them.
    systemProperty("user.timezone", "UTC")
    systemProperty("user.language", "en")
    // The vault tests load the debug host library the shared UI module builds its bindings from.
    dependsOn(gradle.includedBuild("android").task(":ui:cargoHost"))
    systemProperty("jna.library.path", File(cargoTarget, "debug").path)
    testLogging { events("passed", "failed"); showStandardStreams = false }
}

// Created by the Compose plugin after evaluation.
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(nativeLib, spikeConfig) }

// ProGuard writes every jar with the build time in its entries. Rewrite each one with the entries
// sorted by name and dated SOURCE_DATE_EPOCH, so that two builds of one commit give the same jars.
tasks.matching { it.name == "proguardReleaseJars" }.configureEach {
    doLast {
        val epoch = sourceDateEpoch.orNull?.toLong() ?: error("release builds need SOURCE_DATE_EPOCH")
        val stamp = LocalDateTime.ofEpochSecond(epoch, 0, ZoneOffset.UTC)
        outputs.files.asFileTree.matching { include("**/*.jar") }.forEach { jar ->
            val tmp = File(jar.path + ".repro")
            ZipFile(jar).use { zip ->
                ZipOutputStream(tmp.outputStream().buffered()).use { out ->
                    zip.entries().toList().sortedBy { it.name }.forEach { e ->
                        val n = ZipEntry(e.name).apply { setTimeLocal(stamp) }
                        out.putNextEntry(n)
                        if (!e.isDirectory) zip.getInputStream(e).use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }
            }
            check(jar.delete() && tmp.renameTo(jar))
        }
    }
}

tasks.matching { it.name.startsWith("packageRelease") }.configureEach {
    doFirst { checkNotNull(sourceDateEpoch.orNull) { "release packages need SOURCE_DATE_EPOCH" } }
    doFirst { check(!directTransport) { "release packages never carry the direct transport" } }
}

compose.desktop {
    application {
        mainClass = "com.getqxchat.desktop.MainKt"
        javaHome = jdk25
        // Base64 SLH-DSA log key that signs the production configuration, as on Android. Without
        // it every build shows the "not a signed release" banner.
        val productionLogKey = providers.gradleProperty("qxp.productionLogKey").orElse("").get()
        require(productionLogKey.all { it.isLetterOrDigit() || it in "+/=" }) { "qxp.productionLogKey: base64 only" }
        jvmArgs += "-Dqxp.productionLogKey=$productionLogKey"

        nativeDistributions {
            // The AppImage is packed by scripts/appimage.sh from the distributable app directory.
            targetFormats(TargetFormat.Rpm, TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "qxchat"
            // The release tag (vX.Y.Z) sets it in CI.
            packageVersion = providers.gradleProperty("qxp.version").getOrElse("1.0.0")
            appResourcesRootDir.set(appResources)
            // From `suggestRuntimeModules`; everything else is left out of the runtime image.
            modules("java.base", "java.desktop", "jdk.unsupported")
            // Text is drawn by Skia from our own fonts, never by the JRE.
            stripJreFonts = true
        }

        buildTypes.release {
            proguard {
                // The plugin default, 7.8.0, predates Kotlin 2.4 metadata support (added in 7.10.0).
                version.set("7.10.0")
                configurationFiles.from(project.file("proguard-rules.pro"))
            }
            // A training run records run-time profiles and addresses, so release builds ship
            // without its cache rather than publishing different bytes for one commit.
            aot { mode = AotMode.None }
        }
    }
}
