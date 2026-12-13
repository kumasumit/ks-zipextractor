import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Windows entry point and packaging (.msi).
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

val versionName = (rootProject.extra["appVersionName.windows"] as String).substringBefore('-')
val installerVersion = versionName.takeIf { (it.substringBefore('.').toIntOrNull() ?: 0) >= 1 } ?: "1.0.0"

val ARCHIVE_TYPES = mapOf(
    "zip" to "application/zip",
    "cbz" to "application/vnd.comicbook+zip",
    "rar" to "application/vnd.rar",
    "cbr" to "application/vnd.comicbook-rar",
    "7z" to "application/x-7z-compressed",
    "cb7" to "application/x-cb7",
    "tar" to "application/x-tar",
    "tgz" to "application/gzip",
    "tbz2" to "application/x-bzip2",
    "txz" to "application/x-xz",
    "gz" to "application/gzip",
    "bz2" to "application/x-bzip2",
    "xz" to "application/x-xz",
)

val dev = providers.gradleProperty("ksVariant").orNull == "dev"

compose.desktop {
    application {
        jvmArgs += listOf("-Dzipextractor.version=${rootProject.extra["appVersionName.windows"]}")
        if (dev) jvmArgs += listOf("-Dzipextractor.variant=dev")
        mainClass = "com.ks.zipextractor.windows.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = if (dev) "KS ZipExtractor DEV" else "KS ZipExtractor"
            packageVersion = installerVersion
            description = "KS ZipExtractor, a fast local-first archive extractor and creator"
            vendor = "KS-Suite"
            modules("java.prefs", "java.desktop", "java.net.http", "jdk.unsupported", "jdk.accessibility", "jdk.crypto.ec")
            windows {
                menu = true
                menuGroup = "KS-Suite"
                iconFile.set(project.file(if (dev) "packaging/icon-dev.ico" else "packaging/icon.ico"))
                shortcut = true
                dirChooser = true
                // Separate fixed UpgradeCodes for DEV vs PROD so they install cleanly side by side.
                upgradeUuid = if (dev) "a4e8c7f2-6d19-4b5a-9c38-1e7d5a8b204f" else "7c31b5e9-2a84-4d6e-b0f1-93e4a8c2d615"
                if (!dev) {
                    for ((ext, mime) in ARCHIVE_TYPES) fileAssociation(mime, ext, "Archive")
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

// Required by ks-utility release-version.mjs --app-image check.
tasks.matching { it.name == "packageReleaseMsi" }.configureEach { dependsOn("createReleaseDistributable") }

// Same-version DEV upgrades (scripts/msi-dev-upgrade.ps1); never applied to production .msi.
val allowDevUpgrade = tasks.register<Exec>("allowDevUpgradeInMsi") {
    description = "DEV .msi: a build of the same version replaces the older one, instead of error 1638."
    val isDev = dev
    val onWindows = org.gradle.internal.os.OperatingSystem.current().isWindows
    onlyIf { isDev && onWindows }
    val script = rootProject.file("scripts/msi-dev-upgrade.ps1").absolutePath
    val binaries = layout.buildDirectory.dir("compose/binaries").get().asFile.absolutePath
    commandLine(
        "powershell",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-Command",
        "\$ErrorActionPreference='Stop'; Get-ChildItem -Recurse '$binaries' -Filter *.msi | ForEach-Object { & powershell -NoProfile -ExecutionPolicy Bypass -File '$script' -Msi \$_.FullName; if (\$LASTEXITCODE -ne 0) { exit 1 }; & powershell -NoProfile -ExecutionPolicy Bypass -File '$script' -Msi \$_.FullName -Check; if (\$LASTEXITCODE -ne 0) { exit 1 } }",
    )
}
tasks.matching { it.name == "packageReleaseMsi" || it.name == "packageMsi" }.configureEach { finalizedBy(allowDevUpgrade) }
