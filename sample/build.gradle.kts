import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// 발행하지 않는 확인용 앱. 소비 앱과 같은 조건(R8 전체 모드 + 리소스 축소, 앱 규칙은 기본 파일뿐)으로 release 를 만들어
// pdf 의 consumer-rules.pro 만으로 진입점 구현이 남는지 본다(기기 없이 dex 만 읽는다).
// 실기기에서는 버튼을 눌러 PDF 를 만들어 본다
android {
    namespace = "net.plumt.pdf.sample"
    compileSdk = 36

    defaultConfig {
        applicationId = "net.plumt.pdf.sample"
        // pdf 모듈과 같은 최소값
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            // 확인용이라 debug 키로 서명한다(CI 는 AGP 가 debug 키를 만든다)
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    lint {
        abortOnError = true
        checkDependencies = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(project(":pdf"))
}

/**
 * release APK 의 dex 를 dexdump 로 열어, 앱이 팩토리로 만들어 쓰는 SDK 클래스가 R8 뒤에도 남았는지 확인한다.
 * 클래스 이름은 R8 이 바꾸므로 mapping.txt 로 바뀐 이름을 찾고(지워졌으면 `R8$$REMOVED`), 그 이름이 dex 에 있는지 본다.
 * 진입점 구현·문서 어댑터·배치 규칙이 지워지면 release 에서만 PDF 가 안 만들어진다.
 */
abstract class VerifyR8KeptClasses : DefaultTask() {
    @get:InputFiles
    abstract val apkDirectory: DirectoryProperty

    @get:Internal
    abstract val loader: Property<BuiltArtifactsLoader>

    @get:InputFile
    abstract val dexdump: RegularFileProperty

    @get:InputFile
    abstract val mapping: RegularFileProperty

    /** 남아 있어야 하는 클래스 이름(점 표기) */
    @get:Input
    abstract val requiredClasses: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val artifacts = checkNotNull(loader.get().load(apkDirectory.get())) { "APK 목록을 읽지 못했다: ${apkDirectory.get()}" }
        val apk = File(artifacts.elements.single().outputFile)
        // 원래 이름 -> 바뀐 이름(mapping.txt 의 클래스 줄: `원래 -> 바뀐:`)
        val renamed = mapping.get().asFile.readLines().filter { !it.startsWith(" ") && !it.startsWith("#") && it.contains(" -> ") }
            .associate { it.substringBefore(" -> ") to it.substringAfter(" -> ").removeSuffix(":") }
        val wanted = requiredClasses.get().associateBy { name ->
            val target = renamed[name] ?: "없음"
            if (target.startsWith("R8\$\$REMOVED")) "지워짐:$name" else "L" + target.replace('.', '/') + ";"
        }
        val found = HashSet<String>()
        val work = temporaryDir.apply { deleteRecursively(); mkdirs() }
        ZipFile(apk).use { zip ->
            zip.entries().asSequence().filter { Regex("classes\\d*\\.dex").matches(it.name) }.forEach { entry ->
                val dex = File(work, entry.name)
                zip.getInputStream(entry).use { input -> dex.outputStream().use { input.copyTo(it) } }
                val process = ProcessBuilder(dexdump.get().asFile.absolutePath, "-l", "plain", dex.absolutePath)
                    .redirectErrorStream(false).start()
                process.inputStream.bufferedReader().forEachLine { line ->
                    val t = line.trim()
                    if (t.startsWith("Class descriptor")) {
                        t.substringAfter("'").substringBefore("'").takeIf { it in wanted }?.let { found += it }
                    }
                }
                check(process.waitFor() == 0) { "dexdump 실패: ${entry.name}" }
            }
        }
        val lines = wanted.map { (descriptor, name) -> "$name: ${if (descriptor in found) "OK" else "지워졌거나 dex 에 없다"}" }
        report.get().asFile.writeText("apk=${apk.name}\n" + lines.joinToString("\n") + "\n")
        val problems = lines.filterNot { it.endsWith(": OK") }
        check(problems.isEmpty()) {
            "R8 이 SDK 클래스를 지웠다(pdf 의 consumer-rules.pro 확인):\n" + problems.joinToString("\n")
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val sdk = androidComponents.sdkComponents.sdkDirectory
        val verify = tasks.register<VerifyR8KeptClasses>("verifyReleaseKeptClasses") {
            apkDirectory.set(variant.artifacts.get(SingleArtifact.APK))
            loader.set(variant.artifacts.getBuiltArtifactsLoader())
            dexdump.set(sdk.map { it.file("build-tools/${android.buildToolsVersion}/dexdump") })
            mapping.set(variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE))
            requiredClasses.set(
                listOf(
                    // PdfWriter.create 가 만드는 구현 — 앱이 인터페이스로만 부르므로 R8 이 팩토리 경로를 지우면 안 된다
                    "net.plumt.pdf.internal.DefaultPdfWriter",
                    "net.plumt.pdf.internal.AndroidPageDocument",
                    "net.plumt.pdf.internal.PdfRules",
                ),
            )
            report.set(layout.buildDirectory.file("reports/r8-kept-classes/release.txt"))
        }
        tasks.named("check") { dependsOn(verify) }
    }
}
