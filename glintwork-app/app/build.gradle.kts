import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

/** Turns CREDITS.md into the list the app shows. Fails the build if a name is missing. */
abstract class CreditsTask : DefaultTask() {
    @get:InputFile abstract val source: RegularFileProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        val text = source.get().asFile.readText()
        fun clean(s: String) = s.replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1").replace("**", "").replace("`", "").trim()
        val total = Regex("""\*\*(\d+) distinct""").find(text)?.groupValues?.get(1) ?: throw GradleException("CREDITS.md has no total")
        val lines = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        // Backup projects are credited in the app only if their code is used, as CREDITS.md says.
        val backup = Regex("""(?ms)^## Backup only.*?(?=^## )""").find(text)?.value.orEmpty()
        for (block in text.replace(backup, "").split(Regex("""(?m)^#{2,3} """)).drop(1)) {
            val head = Regex("""^\[([^\]]+)]\(([^)]+)\)""").find(block)
            if (head == null) {
                // Tables: notices found in single files, and fonts.
                val rows = block.lines().filter { it.startsWith("|") }.drop(2).map { r -> r.trim('|').split("|").map(::clean) }
                rows.forEach { lines += if (it.size == 3) "F\t${it[0]}\t${it[1]}\t${it[2]}" else "F\t${it[0]}\t${it[1]}, ${it[3]}\t${it[2]}" }
                continue
            }
            val (name, url) = head.destructured
            fun field(k: String) = Regex("""\*\*$k:\*\* (.+)""").find(block)?.groupValues?.get(1)?.let(::clean)
                ?: throw GradleException("$name has no \"$k\" in CREDITS.md")
            val note = block.lines().drop(1).filter { it.isNotBlank() && !it.startsWith("**") }.joinToString(" ", transform = ::clean)
            lines += listOf("P", name, url, field("License"), field("Copyright notice"), field("Planned use"), note).joinToString("\t")
            val groups = Regex("""(?m)^\*\*([^*(]+) \((\d+)\):\*\* (.+)$""").findAll(block).toList()
            if (groups.isEmpty()) throw GradleException("$name lists no people in CREDITS.md")
            for (g in groups) {
                val people = Regex("""\[([^\]]+)]\(([^)]+)\)|([^,\[]+)""").findAll(g.groupValues[3]).map { m ->
                    if (m.groupValues[3].isEmpty()) m.groupValues[1] to m.groupValues[2] else m.groupValues[3].trim() to ""
                }.filter { it.first.isNotEmpty() }.toList()
                if (people.size != g.groupValues[2].toInt()) throw GradleException("$name says ${g.groupValues[2]} ${g.groupValues[1]} but lists ${people.size}")
                people.forEach { lines += "N\t${it.first}\t${it.second}\t${g.groupValues[1]}"; if (g.groupValues[1] == "Contributors") seen += it.first.lowercase() }
            }
        }
        if (lines.count { it.startsWith("P\t") } < 9) throw GradleException("CREDITS.md is missing source projects")
        val spare = Regex("""\[([^\]]+)]\(""").findAll(backup.substringAfter("Contributors", "")).map { it.groupValues[1].lowercase() }.filter { it !in seen }.toSet()
        if (seen.size + spare.size != total.toInt()) throw GradleException("CREDITS.md says $total names but lists ${seen.size + spare.size}")
        lines.add(0, "T\t${seen.size}")
        logger.lifecycle("Credits: ${lines.count { it.startsWith("P\t") }} projects, ${seen.size} names")
        out.get().file("credits.tsv").asFile.writeText(lines.joinToString("\n"))
    }
}
val credits = tasks.register<CreditsTask>("credits") { source.set(rootProject.file("../CREDITS.md")) }
androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(credits, CreditsTask::out) } }

// The private key lives outside the project. Without it, a build is signed with this computer's test key and can't update a real one.
val keyFile = file(findProperty("signing") as String? ?: "${System.getProperty("user.home")}/Pixelation-signing-key/signing.properties")
val key = Properties().apply { if (keyFile.exists()) keyFile.inputStream().use(::load) }
// 1.2.3 becomes 10203. The updater does the same sum with a release's tag, so the tag must be v1.2.3.
val version = findProperty("version_name") as String? ?: "0.3.12"
val versionNumber = version.split(".").map(String::toInt).let { (a, b, c) -> require(b < 100 && c < 100); a * 10_000 + b * 100 + c }

android {
    namespace = "com.glintwork.app"
    compileSdk = 37
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "io.github.bryleepr0510.pixelation"; minSdk = 36; targetSdk = 37; versionCode = versionNumber; versionName = version; ndk { abiFilters += (findProperty("abi") as String? ?: "arm64-v8a") } }
    signingConfigs { if (!key.isEmpty) create("own") { storeFile = file(key.getProperty("storeFile")); storePassword = key.getProperty("storePassword"); keyAlias = key.getProperty("keyAlias"); keyPassword = key.getProperty("keyPassword") } }
    buildTypes { release {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug")
    } }
    packaging { resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF" }
    buildFeatures { compose = true; aidl = true; buildConfig = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.9.0")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    // Draws QR codes on the phone. Apache 2.0.
    implementation("com.google.zxing:core:3.5.3")
}
