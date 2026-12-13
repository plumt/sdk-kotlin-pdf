package net.plumt.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 값을 하나 더할 때 고치는 곳은 정의 한 곳이다. 그 정의에서 파생되는 문서(ERRORS.md·README·CHANGELOG)가 어긋나면 여기서 실패한다.
 */
class DocsConsistencyTest {

    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    private val errors = File(root, "ERRORS.md").readText()
    private val readme = File(root, "README.md").readText()
    private val changelog = File(root, "CHANGELOG.md").readText()
    private val version = File(root, "pdf/gradle.properties").readLines()
        .first { it.startsWith("VERSION_NAME=") }.substringAfter('=')

    @Test fun `버전은 SemVer 형식이다`() {
        assertTrue("버전 형식: $version", Regex("""[0-9]+\.[0-9]+\.[0-9]+""").matches(version))
    }

    @Test fun `README 설치 줄과 요약 표의 버전이 빌드 버전과 같다`() {
        val line = "net.plumt.pdf:pdf:$version"
        assertTrue("README 에 설치 줄이 없다: $line", readme.contains(line))
        val stale = Regex("""net\.plumt\.pdf:pdf:([0-9]+\.[0-9]+\.[0-9]+)""").findAll(readme)
            .filter { it.groupValues[1] != version }.map { it.value }.toList()
        assertTrue("README 의 설치 줄이 빌드 버전과 다르다: $stale", stale.isEmpty())
    }

    @Test fun `CHANGELOG 는 빈 Unreleased 로 시작하고 현재 버전을 적는다`() {
        assertTrue("CHANGELOG 에 [Unreleased] 가 없다", changelog.contains("### [Unreleased]"))
        assertTrue("CHANGELOG 에 $version 이 없다", changelog.contains("### [$version]"))
        val first = changelog.substringAfter("### [Unreleased]").lines().drop(1).first { it.isNotBlank() }
        assertTrue("[Unreleased] 아래가 비어 있지 않다: $first", first.startsWith("### ["))
    }

    @Test fun `ERRORS 는 모든 실패 이유와 예외 타입을 적는다`() {
        val reasons = listOf("NoImages", "TooManyImages", "UnreadableImage", "ImageTooLarge", "OutputFailed")
        val missing = reasons.filterNot { errors.contains("`$it`") }
        assertTrue("ERRORS.md 에 없는 실패 이유: $missing", missing.isEmpty())
        val types = listOf("PdfWriteResult.Failed", "CancellationException")
        val missingTypes = types.filterNot { errors.contains("`$it`") }
        assertTrue("ERRORS.md 에 없는 타입: $missingTypes", missingTypes.isEmpty())
    }

    @Test fun `ERRORS 의 실패 이유 표 행 수가 실패 이유 개수와 같다`() {
        val section = errors.substringAfter("## PdfWriteError").substringBefore("\n## ")
        val rows = section.lines().count { Regex("""^\| `[A-Za-z]+` \|""").containsMatchIn(it) }
        assertEquals("ERRORS.md 실패 이유 표의 행 수", 5, rows)
    }

    @Test fun `README 는 결과 하위 타입·값 클래스·가짜 구현을 적는다`() {
        val missing = listOf("Written", "Failed", "PdfWriteError", "FakePdfWriter", "PdfPageSize", "PdfMargin", "PdfOrientation", "PdfQuality")
            .filterNot { readme.contains(it) }
        assertTrue("README 에 없는 이름: $missing", missing.isEmpty())
        val values = PdfPageSize.entries.map { it.name } + PdfMargin.entries.map { it.name } +
            PdfOrientation.entries.map { it.name } + PdfQuality.entries.map { it.name }
        val missingValues = values.filterNot { readme.contains(it) }
        assertTrue("README 에 없는 설정 값: $missingValues", missingValues.isEmpty())
    }

    @Test fun `README 는 API 레벨 표와 알려진 한계를 둔다`() {
        assertTrue(readme.contains("## API 레벨별 동작"))
        assertTrue(readme.contains("## 알려진 한계"))
        assertTrue(readme.contains("| 24"))
    }

    @Test fun `README 는 1점0 전 호환 정책을 밝히고 진입점 생성 방식을 팩토리로 적는다`() {
        assertTrue(readme.contains("1.0.0 전까지는 마이너 버전에서도 공개 API 가 바뀔 수 있다"))
        assertTrue(readme.contains("PdfWriter.create("))
    }

    @Test fun `minSdk 는 README 와 빌드 설정이 같다`() {
        val minSdk = File(root, "pdf/build.gradle.kts").readText().let { Regex("""minSdk = ([0-9]+)""").find(it)!!.groupValues[1] }
        assertEquals("24", minSdk)
        assertTrue(readme.contains("minSdk 24"))
    }
}
