import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.security.MessageDigest
import java.util.zip.ZipFile

// macOS entry point and packaging (.dmg). Apple Silicon (arm64) only.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.ks.utility)
    implementation(libs.jna)
}

// jpackage needs MAJOR >= 1; untagged development builds package as 1.0.0.
val versionName = (rootProject.extra["appVersionName.mac"] as String).substringBefore('-')
val installerVersion = versionName.takeIf { (it.substringBefore('.').toIntOrNull() ?: 0) >= 1 } ?: "1.0.0"

// DEV builds (-PksVariant=dev) install side by side with production.
val dev = providers.gradleProperty("ksVariant").orNull == "dev"
val appName = if (dev) "KS ZipExtractor DEV" else "KS ZipExtractor"

compose.desktop {
    application {
        jvmArgs += listOf(
            "-Dzipextractor.version=${rootProject.extra["appVersionName.mac"]}",
            "-Dapple.awt.application.appearance=system",
        )
        if (dev) jvmArgs += listOf("-Dzipextractor.variant=dev")
        mainClass = "com.ks.zipextractor.mac.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = appName
            packageVersion = installerVersion
            description = "KS ZipExtractor, a fast local-first archive extractor and creator"
            vendor = "KS-Suite"
            modules("java.prefs", "java.desktop", "java.net.http", "jdk.unsupported", "jdk.crypto.ec")
            macOS {
                bundleID = if (dev) "com.ks.zipextractor.dev" else "com.ks.zipextractor"
                iconFile.set(project.file(if (dev) "packaging/icon-dev.icns" else "packaging/icon.icns"))
                appCategory = "public.app-category.utilities"
                infoPlist {
                    extraKeysRawXml = file("packaging/document-types.plist").readText()
                }
            }
        }
        buildTypes.release.proguard {
            isEnabled.set(true)
            obfuscate.set(false)
            configurationFiles.from(rootProject.file("shared/proguard/desktop.pro"))
        }
    }
}

// issue: ZE-006
// Packaging re-signs native libraries inside the app's jars. Every bundled native file that carries a
// `.sha256` sidecar must still match it in the packaged app, or the engine refuses to load it (RAR
// stopped working on macOS this way). Checked on the built .app before any .dmg is made.
fun registerNativeSidecarCheck(name: String, distributable: String, appDir: String) =
    tasks.register(name) {
        group = "verification"
        description = "Checks every packaged native library against its .sha256 sidecar."
        dependsOn(distributable)
        val app = layout.buildDirectory.dir(appDir)
        doLast {
            val jars = app.get().asFile.walkTopDown().filter { it.isFile && it.name.endsWith(".jar") }.toList()
            check(jars.isNotEmpty()) { "No packaged jars under ${app.get().asFile}" }
            var checked = 0
            val problems = mutableListOf<String>()
            for (jar in jars) ZipFile(jar).use { zip ->
                val entries = zip.entries().asSequence().map { it.name }.toSet()
                for (sidecar in entries.filter { it.startsWith("natives/") && it.endsWith(".sha256") }) {
                    val lib = sidecar.removeSuffix(".sha256")
                    if (lib !in entries) { problems += "${jar.name}: $lib missing"; continue }
                    val expected = zip.getInputStream(zip.getEntry(sidecar)).reader().readText().trim().lowercase()
                    val actual = MessageDigest.getInstance("SHA-256")
                        .digest(zip.getInputStream(zip.getEntry(lib)).readBytes())
                        .joinToString("") { "%02x".format(it) }
                    if (actual != expected) problems += "${jar.name}: $lib is $actual, sidecar says $expected"
                    checked++
                }
            }
            check(problems.isEmpty()) { "Packaged native libraries changed after build:\n" + problems.joinToString("\n") }
            check(checked > 0) { "No native library with a .sha256 sidecar found in the packaged app" }
            logger.lifecycle("Packaged native libraries match their sidecars ($checked checked)")
        }
    }

val checkNatives = registerNativeSidecarCheck("checkPackagedNatives", "createDistributable", "compose/binaries/main/app")
val checkReleaseNatives = registerNativeSidecarCheck("checkReleasePackagedNatives", "createReleaseDistributable", "compose/binaries/main-release/app")
tasks.matching { it.name == "packageDmg" }.configureEach { dependsOn(checkNatives) }
tasks.matching { it.name == "packageReleaseDmg" }.configureEach { dependsOn(checkReleaseNatives) }
