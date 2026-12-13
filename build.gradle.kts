// Plugins are declared once here and applied in the modules that use them.
plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}

// ---- Versioning (never hardcoded) ----------------------------------------------------------------
// Each platform has its own version: <platform>-vX.Y.Z releases that platform, a plain vX.Y.Z
// every platform. Priority: -PversionName / -PversionCode (passed by the release workflow), then
// the higher of the platform's latest own tag and the latest plain tag, else "0.0.0" from source.
fun git(vararg args: String): String? = runCatching {
    val result = providers.exec {
        commandLine("git", *args)
        isIgnoreExitValue = true
    }
    if (result.result.get().exitValue == 0) result.standardOutput.asText.get().trim().ifEmpty { null } else null
}.getOrNull()

fun versionParts(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
fun higherVersion(a: String, b: String): String {
    val x = versionParts(a)
    val y = versionParts(b)
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
        if (d != 0) return if (d > 0) a else b
    }
    return a
}

val plainTagVersion: String? = git("describe", "--tags", "--abbrev=0", "--match", "v[0-9]*")?.removePrefix("v")

// DEV builds (-PksVariant=dev, KS-Suite "DEV and PROD side by side") install next to production.
val devVariant = providers.gradleProperty("ksVariant").orNull == "dev"

/** The tag a CI release run builds (vX.Y.Z or <platform>-vX.Y.Z), or null outside a tag run. */
val releaseTag: String? = providers.environmentVariable("GITHUB_REF_NAME").orNull
    ?.takeIf { providers.environmentVariable("GITHUB_REF_TYPE").orNull == "tag" }

/** Platforms: mac, windows (the tag prefixes). */
fun appVersionNameOf(platform: String): String = ReleaseVersions.choose(
    dev = devVariant,
    devVersion = providers.gradleProperty("ksDevVersion").orNull,
    tag = releaseTag,
    versionName = providers.gradleProperty("versionName").orNull,
) {
    listOfNotNull(
        plainTagVersion,
        git("describe", "--tags", "--abbrev=0", "--match", "$platform-v[0-9]*")?.removePrefix("$platform-v"),
    ).reduceOrNull(::higherVersion)
}

val appVersionCode: Int =
    providers.gradleProperty("versionCode").orNull?.toIntOrNull()
        ?: git("rev-list", "--count", "HEAD")?.toIntOrNull()
        ?: 1

for (platform in listOf("mac", "windows")) extra["appVersionName.$platform"] = appVersionNameOf(platform)
extra["appVersionCode"] = appVersionCode

// -PksCheckFiles=<folder> points the version checks at other built files.
val checkedFiles: String? = providers.gradleProperty("ksCheckFiles").orNull

// ---- The desktop installers ------------------------------------------------------------------------
// After a dmg or msi is built, the file itself and the app inside it must report this build's
// version. DEV builds are checked too, so the check runs on both runners before a release.
run {
    for ((module, platform, kind, task) in listOf(
        listOf(":desktop:mac", "mac", "dmg", "packageReleaseDmg"),
        listOf(":desktop:windows", "windows", "msi", "packageReleaseMsi"),
    )) {
        findProject(module)?.let { desktop ->
            val version = appVersionNameOf(platform)
            desktop.afterEvaluate {
                val check = tasks.register<CheckBuiltVersion>("checkBuiltVersion") {
                    this.kind.set(kind)
                    expected.set(version)
                    dev.set(devVariant)
                    files.from(checkedFiles ?: layout.buildDirectory.dir("compose/binaries/main-release/$kind"))
                    if (kind == "msi") appImage.from(layout.buildDirectory.dir("compose/binaries/main-release/app"))
                }
                tasks.matching { it.name == task }.configureEach { finalizedBy(check) }
            }
        }
    }
}

// The rules themselves, checked with every test run (:shared:check).
tasks.register<TestReleaseVersionRules>("testReleaseVersionRules")

object ReleaseVersions {
    private val PLAIN = Regex("""\d+\.\d+\.\d+""")
    private val TAG = Regex("""(?:[a-z-]+-)?v(\d+\.\d+\.\d+)""")

    fun choose(dev: Boolean, devVersion: String?, tag: String?, versionName: String?, fromGit: () -> String?): String {
        if (dev) devVersion?.takeIf { it.isNotBlank() }?.let { return it }
        if (!dev && tag != null) {
            return TAG.matchEntire(tag)?.groupValues?.get(1) ?: throw GradleException("Not a release tag: $tag")
        }
        val chosen = versionName?.takeIf { it.isNotBlank() } ?: fromGit() ?: "0.0.0"
        if (!dev && !PLAIN.matches(chosen)) throw GradleException("A production build needs a version X.Y.Z, not $chosen")
        return chosen
    }

    fun problem(file: String, expected: String, found: String?, dev: Boolean = false): String? = when {
        found.isNullOrBlank() -> "$file reports no version"
        !dev && "-dev" in found -> "$file reports the DEV version $found"
        found != expected -> "$file reports $found, not $expected"
        else -> null
    }
}

abstract class CheckBuiltVersion : DefaultTask() {
    @get:Input abstract val kind: Property<String>
    @get:Input abstract val expected: Property<String>
    @get:Input abstract val dev: Property<Boolean>
    @get:Internal abstract val files: ConfigurableFileCollection
    @get:Internal abstract val appImage: ConfigurableFileCollection

    private companion object {
        /** PowerShell that prints an msi's ProductVersion (§ stands for the dollar sign). */
        val MSI_VERSION_SCRIPT = """
param([string]§Msi)
§ErrorActionPreference = 'Stop'
§installer = New-Object -ComObject WindowsInstaller.Installer
§db = §installer.GetType().InvokeMember('OpenDatabase', 'InvokeMethod', §null, §installer, @(§Msi, 0))
§view = §db.GetType().InvokeMember('OpenView', 'InvokeMethod', §null, §db, @("SELECT Value FROM Property WHERE Property='ProductVersion'"))
§view.GetType().InvokeMember('Execute', 'InvokeMethod', §null, §view, §null) | Out-Null
§record = §view.GetType().InvokeMember('Fetch', 'InvokeMethod', §null, §view, §null)
§record.GetType().InvokeMember('StringData', 'GetProperty', §null, §record, @(1))
""".trimIndent()
    }

    private fun run(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val out = process.inputStream.bufferedReader().readText()
        if (process.waitFor() != 0) throw GradleException("${command.first()} failed: $out")
        return out
    }

    private fun appVersionIn(root: File): String? = root.walkTopDown().filter { it.extension == "cfg" }
        .flatMap { it.readLines().asSequence() }
        .firstNotNullOfOrNull { Regex("""-Dzipextractor\.version=(\S+)""").find(it)?.groupValues?.get(1) }

    @TaskAction fun check() {
        val extension = kind.get()
        val built = files.asFileTree.files.filter { it.extension == extension }
        if (built.isEmpty()) throw GradleException("No $extension to check in ${files.files}")
        val want = expected.get()
        val problems = mutableListOf<String>()
        fun see(what: String, found: String?, expectedHere: String = want) {
            logger.lifecycle("$what: $found")
            ReleaseVersions.problem(what, expectedHere, found, dev.get())?.let(problems::add)
        }
        val numbers = want.substringBefore('-')
        val installerNumbers = if (numbers.startsWith("0.")) "1.0.0" else numbers
        for (file in built) when (extension) {
            "dmg" -> {
                val mount = temporaryDir.resolve("mount").apply { mkdirs() }
                run("hdiutil", "attach", "-nobrowse", "-readonly", "-mountpoint", mount.path, file.path)
                try {
                    val app = mount.listFiles().orEmpty().single { it.extension == "app" }
                    see("${file.name} Info.plist CFBundleShortVersionString",
                        run("plutil", "-extract", "CFBundleShortVersionString", "raw", app.resolve("Contents/Info.plist").path).trim(), installerNumbers)
                    see("${file.name} app version", appVersionIn(app.resolve("Contents/app")))
                } finally {
                    run("hdiutil", "detach", mount.path)
                }
            }
            "msi" -> {
                val script = temporaryDir.resolve("msi-version.ps1").apply { writeText(MSI_VERSION_SCRIPT.replace('§', '$')) }
                see("${file.name} ProductVersion", run("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.path, file.absolutePath).trim().lines().last().trim(), installerNumbers)
                see("${file.name} app version", appImage.files.firstNotNullOfOrNull(::appVersionIn))
            }
        }
        if (problems.isNotEmpty()) throw GradleException("Release version check failed (expected $want): ${problems.joinToString("; ")}")
    }
}

abstract class TestReleaseVersionRules : DefaultTask() {
    @TaskAction fun test() {
        fun expect(what: String, want: Any?, got: Any?) {
            if (want != got) throw GradleException("$what: expected $want, got $got")
        }
        fun fails(what: String, block: () -> Unit) {
            if (runCatching(block).isSuccess) throw GradleException("$what: expected a failure")
        }
        val git = { "1.0.0" }
        expect("production ignores the DEV version", "1.0.1",
            ReleaseVersions.choose(false, "1.0.1-dev+9d9a815", "v1.0.1", "1.0.1", git))
        expect("production takes the tag", "1.0.1", ReleaseVersions.choose(false, null, "v1.0.1", "9.9.9", git))
        expect("a platform tag", "1.0.1", ReleaseVersions.choose(false, null, "mac-v1.0.1", null, git))
        expect("production without a tag", "1.0.1", ReleaseVersions.choose(false, "1.0.1-dev+abc", null, "1.0.1", git))
        expect("production from git", "1.0.0", ReleaseVersions.choose(false, null, null, null, git))
        expect("from source", "0.0.0", ReleaseVersions.choose(false, null, null, null) { null })
        expect("DEV takes the DEV version", "1.0.1-dev+abc1234", ReleaseVersions.choose(true, "1.0.1-dev+abc1234", null, "1.0.1", git))
        fails("a DEV version name on production") { ReleaseVersions.choose(false, null, null, "1.0.1-dev+abc", git) }
        fails("a tag that is not a release") { ReleaseVersions.choose(false, null, "v1.0.1-rc1", null, git) }
        expect("a right file", null, ReleaseVersions.problem("a.dmg", "1.0.1", "1.0.1"))
        expect("a right DEV file", null, ReleaseVersions.problem("a.dmg", "1.0.1-dev+abc", "1.0.1-dev+abc", dev = true))
        for (bad in listOf("1.0.1-dev+9d9a815", "1.0.0", "", null)) {
            if (ReleaseVersions.problem("a.dmg", "1.0.1", bad) == null) throw GradleException("accepted the version $bad")
        }
        logger.lifecycle("Release version rules: all cases pass")
    }
}
