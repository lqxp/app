import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val repoRoot: File = rootDir.parentFile
val cargoTarget = File(System.getenv("CARGO_TARGET_DIR") ?: "$repoRoot/target")
val hostLibDir = File(cargoTarget, "debug")

// Device libraries per build type. The interface is the same in both (the
// UI module generates the Kotlin from the host build); the release library
// has no plain-TCP transport and no test vectors, and is built for size.
val ndkFeatures = mapOf("debug" to "tor,direct", "release" to "tor")
val cargoNdk = ndkFeatures.mapValues { (type, features) ->
    tasks.register<Exec>("cargoNdk${type.replaceFirstChar(Char::uppercase)}") {
        val out = layout.buildDirectory.dir("generated/jniLibs/$type").get().asFile
        workingDir = repoRoot
        // Without inputs an Exec task with outputs is always up to date:
        // a Rust change would leave the old libraries in the APK. With
        // them, cargo-ndk runs only when the Rust sources change, and a
        // debug build after `clean` restores them from the build cache.
        inputs.files(
            File(repoRoot, "Cargo.toml"),
            File(repoRoot, "Cargo.lock"),
            fileTree(File(repoRoot, "crates")) { exclude("**/target/**") },
            fileTree(File(repoRoot, "third_party")) { exclude("**/target/**") },
            fileTree(File(repoRoot, "../lqxp/crates")) { exclude("**/target/**", "**/fuzz/**") },
            File(repoRoot, "../lqxp/Cargo.toml"),
        ).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.dir(out)
        outputs.cacheIf { type == "debug" }
        commandLine(
            "cargo", "ndk", "-t", "arm64-v8a", "-t", "x86_64", "-P", "26",
            "-o", out.path,
            // Separate target dirs: the two feature sets would rebuild each other.
            "build", "--locked", "--profile", if (type == "release") "release-app" else "release", "--lib", "-p", "qxp-ffi", "--features", features,
            "--target-dir", File(cargoTarget, "ndk-$type").path,
        )
    }
}

// Placeholder until the signed production configuration exists. Debug builds get fresh
// keys at every build, only the public half written; a debug build points at a local
// server instead with -Pqxp.localConfig=<signed config file>. Release builds copy the
// committed release/placeholder-server-config.qxcf (public keys only, NOT for production:
// the release build refuses to start without the production log key), so that two builds
// of one commit give the same APK.
val serverConfig = listOf("debug", "release").associateWith { type ->
    tasks.register<Exec>("serverConfig${type.replaceFirstChar(Char::uppercase)}") {
        dependsOn(":ui:cargoHost")
        val out = layout.buildDirectory.file("generated/assets/$type/server-config.qxcf").get().asFile
        val local = if (type == "debug") providers.gradleProperty("qxp.localConfig").orNull else null
        outputs.file(out)
        doFirst {
            out.parentFile.mkdirs()
            standardOutput = out.outputStream()
        }
        if (type == "release") {
            inputs.file(File(repoRoot, "release/placeholder-server-config.qxcf"))
            commandLine("cat", File(repoRoot, "release/placeholder-server-config.qxcf").path)
        } else if (local != null) commandLine("cat", local) else commandLine("$hostLibDir/qxp-test-config")
    }
}

android {
    namespace = "com.getqxchat.app"
    // The Compose 1.13 libraries (material3 1.5.0 line) require API 37.1
    // in their AAR metadata; the target stays 36.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    // The NDK cargo-ndk links with; AGP strips the libraries with it.
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.getqxchat.app"
        minSdk = 26
        targetSdk = 36
        // From the release tag in CI (vX.Y.Z -> X*10000 + Y*100 + Z), above
        // the qxp1 Tauri builds: Play only accepts an update of the same app
        // id with a larger code.
        val version = providers.gradleProperty("qxp.version").getOrElse("0.0.0")
        val (major, minor, patch) = version.split('.').map(String::toInt)
        versionCode = 2_000_000 + major * 10_000 + minor * 100 + patch
        versionName = version
        // Where the web client is served: its invitation links open this app. None by default (.invalid never resolves).
        manifestPlaceholders["webHost"] = providers.gradleProperty("qxp.webHost").getOrElse("qxchat.invalid")
        // Base64 SLH-DSA log key that signs the production configuration;
        // empty until it exists, and then every release build refuses to
        // start (a test configuration can never ship).
        val productionLogKey = providers.gradleProperty("qxp.productionLogKey").orElse("").get()
        require(productionLogKey.all { it.isLetterOrDigit() || it in "+/=" }) { "qxp.productionLogKey: base64 only" }
        buildConfigField("String", "PRODUCTION_LOG_KEY", "\"$productionLogKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The release keystore stays with the owner; the release workflow builds unsigned
            // (-Pqxp.unsignedRelease=true) and signs in its protected job.
            signingConfig = if (providers.gradleProperty("qxp.unsignedRelease").isPresent) null else signingConfigs.getByName("debug")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        for (type in listOf("debug", "release")) {
            getByName(type) {
                jniLibs.directories.add(layout.buildDirectory.dir("generated/jniLibs/$type").get().asFile.path)
                assets.directories.add(layout.buildDirectory.dir("generated/assets/$type").get().asFile.path)
            }
        }
    }
}

for (type in listOf("debug", "release")) {
    val cap = type.replaceFirstChar(Char::uppercase)
    tasks.matching { it.name == "pre${cap}Build" }.configureEach {
        dependsOn(cargoNdk.getValue(type), serverConfig.getValue(type))
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation("${libs.jna.get()}@aar")
    implementation(libs.coroutines.core)
}

// A protected Android API without its permission compiles, then crashes (or does nothing) on
// the phone; a permission nothing uses is asked of the user's trust for no reason; a request
// nobody calls is never made. Fails the build on each, from the merged manifest.
val permissionNeeds = mapOf(
    "USE_BIOMETRIC" to """\bBiometricPrompt\b|\bBiometricManager\b""",
    "RECORD_AUDIO" to """\bAudioRecord\b""",
    "CAMERA" to """\bandroid\.hardware\.camera2\b|\bandroidx\.camera\b""",
    "MODIFY_AUDIO_SETTINGS" to """\baudio\??\.mode\s*=|setCommunicationDevice|startBluetoothSco""",
    "BLUETOOTH_CONNECT" to """\bandroid\.bluetooth\.""",
    "POST_NOTIFICATIONS" to """\.notify\(""",
    "USE_FULL_SCREEN_INTENT" to """\bsetFullScreenIntent\b""",
    "FOREGROUND_SERVICE" to """\bstartForeground\(""",
    "FOREGROUND_SERVICE_SPECIAL_USE" to """\bFOREGROUND_SERVICE_TYPE_SPECIAL_USE\b""",
    "FOREGROUND_SERVICE_MEDIA_PROJECTION" to """\bFOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION\b""",
    "FOREGROUND_SERVICE_MICROPHONE" to """\bFOREGROUND_SERVICE_TYPE_MICROPHONE\b""",
    "FOREGROUND_SERVICE_CAMERA" to """\bFOREGROUND_SERVICE_TYPE_CAMERA\b""",
    "FOREGROUND_SERVICE_PHONE_CALL" to """\bFOREGROUND_SERVICE_TYPE_PHONE_CALL\b""",
    "FOREGROUND_SERVICE_DATA_SYNC" to """\bFOREGROUND_SERVICE_TYPE_DATA_SYNC\b""",
    "VIBRATE" to """\bVibrator\b|\bVibratorManager\b""",
    "ACCESS_NETWORK_STATE" to """\bConnectivityManager\b""",
    // The network is the Rust core's, which the sources only show as its bindings.
    "INTERNET" to """\bcom\.getqxchat\.core\.""",
)

abstract class CheckPermissions : DefaultTask() {
    @get:InputFile abstract val manifest: RegularFileProperty
    @get:InputFiles abstract val sources: ConfigurableFileCollection
    @get:Input abstract val needs: MapProperty<String, String>

    @TaskAction
    fun check() {
        val xml = manifest.get().asFile.readText()
        val granted = Regex("""<uses-permission[^>]*?android:name="android\.permission\.(\w+)"""")
            .findAll(xml).map { it.groupValues[1] }.toSet()
        val files = sources.asFileTree.filter { it.extension == "kt" || it.extension == "java" }.files.sorted()
        check(files.isNotEmpty()) { "no source to check" }
        val lines = files.flatMap { f ->
            f.readLines().mapIndexed { i, l -> "${f.name}:${i + 1}" to l.substringBefore("//") }
                .filterNot { it.second.trimStart().let { l -> l.startsWith("*") || l.startsWith("/*") } }
        }
        fun use(permission: String) = needs.get()[permission]?.let { api -> lines.firstOrNull { Regex(api).containsMatchIn(it.second) }?.first }
        val faults = mutableListOf<String>()
        for (permission in needs.get().keys) {
            val at = use(permission) ?: continue
            if (permission !in granted) faults += "$permission is not in the merged manifest, but $at needs it"
        }
        for (permission in granted) {
            if (use(permission) == null) faults += "$permission is declared, but no code uses it"
        }
        // A service's type needs its own permission, or startForeground throws.
        for (type in Regex("""android:foregroundServiceType="([\w|]+)"""").findAll(xml).flatMap { it.groupValues[1].split('|') }) {
            val permission = "FOREGROUND_SERVICE_" + type.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").uppercase()
            if (permission !in granted) faults += "$permission is not in the merged manifest, but a service has the type $type"
        }
        // by name (ask*), a request function reached only from dead code passes.
        for ((at, line) in lines) {
            val name = Regex("""\bfun (ask[A-Z]\w*)""").find(line)?.groupValues?.get(1) ?: continue
            if (lines.count { Regex("""\b$name\b""").containsMatchIn(it.second) } < 2) faults += "$at: $name is never called"
        }
        if (faults.isNotEmpty()) throw GradleException(faults.joinToString("\n"))
    }
}

androidComponents.onVariants { variant ->
    val cap = variant.name.replaceFirstChar(Char::uppercase)
    val check = tasks.register<CheckPermissions>("check${cap}Permissions") {
        manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        sources.from("src/main", "../ui/src/commonMain", "../ui/src/coreMain", "../ui/src/androidMain")
        needs.set(permissionNeeds)
    }
    tasks.matching { it.name == "assemble$cap" }.configureEach { dependsOn(check) }
}
