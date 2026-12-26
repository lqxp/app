import java.security.MessageDigest

// The UI shared by the Android app and the desktop app: screens, theme,
// strings and state holders in commonMain; the binding to qxp-core
// (UniFFI over JNA, the same on Android and on a desktop JVM) in
// src/coreMain, compiled into both the android and the jvm targets.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// The desktop app depends on this module as com.getqxchat:ui from an included build.
group = "com.getqxchat"

val repoRoot: File = rootDir.parentFile
val cargoTarget = File(System.getenv("CARGO_TARGET_DIR") ?: "$repoRoot/target")
val hostLibDir = File(cargoTarget, "debug")
val uniffiOut = layout.buildDirectory.dir("generated/uniffi")
val testConfig = layout.buildDirectory.file("generated/test-config.qxcf")

// The Kotlin is generated from this host library, so every library loaded
// by the bindings (host and device) must export the same interface; the
// crate keeps every function and variant in every feature set for that.
val cargoHost = tasks.register<Exec>("cargoHost") {
    workingDir = repoRoot
    commandLine("cargo", "build", "-p", "qxp-ffi", "--features", "vectors,tor,direct,bindgen", "--lib", "--bins")
}

// Crates patched without a code review (third_party/README.md) must stay
// out of every build: the gate fails if a feature change pulls one in.
val checkUnverifiedCrates = tasks.register<Exec>("checkUnverifiedCrates") {
    workingDir = repoRoot
    commandLine("sh", "scripts/check-unverified-crates.sh")
}

// The server is built from the lqxp checkout the bindings build against
// (the same `../lqxp` as the Cargo workspace), unless QXP_BIN names
// a binary already built there.
val lqxpRoot = File(repoRoot, "../lqxp")
val qxpBin = System.getenv("QXP_BIN")?.let(::File) ?: File(cargoTarget, "lqxp/debug/qxp")
val cargoServer = tasks.register<Exec>("cargoServer") {
    onlyIf { System.getenv("QXP_BIN") == null }
    workingDir = lqxpRoot
    // Its own target dir: the server workspace has its own lock file.
    commandLine("cargo", "build", "--locked", "-p", "qxp-planes", "--bin", "qxp", "--target-dir", File(cargoTarget, "lqxp").path)
}

val uniffiBindings = tasks.register<Exec>("uniffiBindings") {
    dependsOn(cargoHost)
    workingDir = repoRoot
    // Without the library as input, Gradle keeps stale bindings after a
    // Rust change (an Exec task with outputs only is always up to date).
    inputs.file("$hostLibDir/libqxp_ffi.so")
    outputs.dir(uniffiOut)
    commandLine(
        "$hostLibDir/uniffi-bindgen", "generate",
        "--library", "$hostLibDir/libqxp_ffi.so",
        "--language", "kotlin", "--no-format",
        "--out-dir", uniffiOut.get().asFile.path,
    )
}

// Fresh keys at every build; only the public half is written.
val hostTestConfig = tasks.register<Exec>("hostTestConfig") {
    dependsOn(cargoHost)
    val out = testConfig.get().asFile
    outputs.file(out)
    doFirst {
        out.parentFile.mkdirs()
        standardOutput = out.outputStream()
    }
    commandLine("$hostLibDir/qxp-test-config")
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.getqxchat.ui"
        // The Compose 1.13 libraries (material3 1.5.0 line) require API 37.1
        // in their AAR metadata.
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 26
        androidResources { enable = true }
    }

    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.cmp.material3)
            implementation(libs.cmp.resources)
            implementation(libs.cmp.backhandler)
            // AppModel is a ViewModel built on a CoroutineScope; the apps create it.
            api(libs.lifecycle.viewmodel.compose)
            api(libs.coroutines.core)
        }
        androidMain {
            kotlin.srcDir(uniffiBindings)
            kotlin.srcDir("src/coreMain/kotlin")
            dependencies {
                // The app adds the Android build of JNA (an aar with the
                // native dispatch library).
                compileOnly(libs.jna)
            }
        }
        jvmMain {
            kotlin.srcDir(uniffiBindings)
            kotlin.srcDir("src/coreMain/kotlin")
            dependencies {
                implementation(libs.jna)
            }
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.cmp.ui.test)
            implementation(compose.desktop.currentOs)
            implementation(libs.zxing)
        }
    }
}

// Emoji art, too large for git and under other licences: read
// from the same cache as the web client (client/scripts/gen-emoji.ts), i.e.
// QXP_EMOJI_CACHE or the first `assets-cache/noto-anim` above this repository.
// A build without the cache fails, as the web build does.
fun emojiCache(): File = System.getenv("QXP_EMOJI_CACHE")?.let(::File)
    ?: generateSequence(repoRoot.absoluteFile) { it.parentFile }.map { File(it, "assets-cache/noto-anim") }.firstOrNull { it.isDirectory }
    ?: throw GradleException("no assets-cache/noto-anim above $repoRoot: set QXP_EMOJI_CACHE or run `bun scripts/gen-emoji.ts fetch && bun scripts/gen-emoji.ts pack` in the client")

// Noto Color Emoji COLRv1 (OFL 1.1), checked against the hash the web client
// pins (client/scripts/data/noto-color-emoji.sha256, googlefonts/noto-emoji @ 99701e0).
val emojiFontSha256 = "b8e25ea68db82f9e4d0aee921f4420be2be39887bd5c893a2ad98710531f9d0c"

// out/app/noto-animated-webp.zip as `bun scripts/gen-emoji.ts pack app` (client
// 10 fps pack, ImageMagick 7.1.2-36) wrote it; a new pack changes this line.
val emojiAnimationsSha256 = "afa785067770c08e3e724f2b40b1d05291f0f2a505dc472f2b9908a5cf5566e2"

// Compose takes one resource directory per source set, so these two are the
// android and jvm ones (both empty in src/); commonMain keeps src/commonMain.
// Each holds Noto Emoji Animation (CC BY 4.0): 879 animated WebP, 96 px,
// 15 fps, one file per emoji (files/emoji/anim/<code points>.webp). The
// desktop also gets the font; Android draws emoji with the system font.
fun emojiResources(name: String, font: Boolean) = tasks.register<Sync>(name) {
    val zip = provider { File(emojiCache(), "out/app/noto-animated-webp.zip") }
    val ttf = provider { File(emojiCache().parentFile, "noto-color-emoji/Noto-COLRv1.ttf") }
    from(zip.map { zipTree(it) }) { into("files/emoji/anim") }
    if (font) from(ttf) { into("font"); rename { "noto_color_emoji.ttf" } }
    // The files and hashes the build checks before it bundles anything.
    val pinned = listOf(zip.get() to emojiAnimationsSha256) + if (font) listOf(ttf.get() to emojiFontSha256) else emptyList()
    doFirst {
        for ((file, expected) in pinned) {
            val sum = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            if (sum != expected) throw GradleException("$file: sha256 $sum, expected $expected")
        }
    }
    into(layout.buildDirectory.dir("generated/emoji/$name"))
}
val androidEmoji = emojiResources("androidEmoji", font = false)
val jvmEmoji = emojiResources("jvmEmoji", font = true)

compose.resources {
    packageOfResClass = "com.getqxchat.ui.res"
    customDirectory("androidMain", androidEmoji.map { layout.projectDirectory.dir(it.destinationDir.path) })
    customDirectory("jvmMain", jvmEmoji.map { layout.projectDirectory.dir(it.destinationDir.path) })
}

// The emoji font check (EmojiFontTest) again with an empty fontconfig, so no
// system font can stand in for the bundled one.
tasks.register<Test>("jvmEmojiFontTest") {
    val unit = tasks.named<Test>("jvmTest").get()
    testClassesDirs = unit.testClassesDirs
    classpath = unit.classpath
    filter { includeTestsMatching("com.getqxchat.ui.EmojiFontTest") }
    val conf = layout.buildDirectory.file("generated/no-fonts.conf").get().asFile
    doFirst { conf.parentFile.mkdirs(); conf.writeText("<?xml version=\"1.0\"?>\n<fontconfig></fontconfig>\n") }
    environment("FONTCONFIG_FILE", conf.path)
    systemProperty("qxp.noSystemFonts", "true")
    systemProperty("java.awt.headless", "true")
}

tasks.named<Test>("jvmTest") {
    dependsOn(cargoHost, cargoServer, hostTestConfig, checkUnverifiedCrates)
    systemProperty("jna.library.path", hostLibDir.path)
    systemProperty("qxp.testConfig", testConfig.get().asFile.path)
    systemProperty("qxp.localServer", File(hostLibDir, "qxp-local-server").path)
    environment("QXP_BIN", qxpBin.path)
    // Compose tests render into an off-screen Skia surface; no window opens.
    systemProperty("java.awt.headless", "true")
    // Skia's pictures live outside the Java heap and are only freed when the heap asks for it, which a small heap under
    // these tests rarely does: the worker grew past 3 GB. A fresh JVM every 20 classes gives it all back.
    setForkEvery(20)
    environment("MALLOC_ARENA_MAX", "2")
    // Screenshots of M3ScreensTest go where QXP_SHOTS names (build/screenshots/android otherwise).
    System.getenv("QXP_SHOTS")?.let { systemProperty("qxp.shots", it) }
    // Times and dates in the screenshots in one locale, whatever the host's.
    jvmArgs("-Duser.language=en", "-Duser.country=US")
    testLogging { events("passed", "failed"); showStandardStreams = false }
}
