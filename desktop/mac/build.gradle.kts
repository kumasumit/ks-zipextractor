import org.jetbrains.compose.desktop.application.dsl.TargetFormat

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
