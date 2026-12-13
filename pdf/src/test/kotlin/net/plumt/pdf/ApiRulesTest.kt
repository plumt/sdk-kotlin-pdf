package net.plumt.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 공개 API 덤프(`pdf/api/pdf.api`)가 SDK 규칙을 어기지 않는지 본다 — 공개 enum·`DefaultImpls`·data class 의 `copy`/`componentN`·
 * 구현 클래스·내부 패키지 노출이 다시 생기면 여기서 실패한다. 닫힌 집합은 sealed 인터페이스, 열린 집합은 값 클래스다.
 */
class ApiRulesTest {

    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }

    private val lines: List<String> = File(root, "pdf/api/pdf.api").readLines()

    private fun publicTypes(): List<String> = lines.filter { it.startsWith("public ") && it.endsWith("{") }

    @Test fun `공개 enum 이 없다`() {
        val enums = publicTypes().filter { it.contains(": java/lang/Enum") }
        assertTrue("공개 enum: $enums", enums.isEmpty())
    }

    @Test fun `DefaultImpls 가 공개되지 않는다`() {
        val impls = publicTypes().filter { it.contains("\$DefaultImpls") }
        assertTrue("DefaultImpls 노출(jvm-default 확인): $impls", impls.isEmpty())
    }

    @Test fun `공개 data class 의 copy·componentN 이 없다`() {
        val members = lines.filter { Regex("""public (final )?fun (copy|component[0-9]+) """).containsMatchIn(it) }
        assertTrue("copy·componentN: $members", members.isEmpty())
    }

    @Test fun `닫힌 결과 타입은 sealed 인터페이스다`() {
        for (name in listOf("PdfWriteResult", "PdfWriteError")) {
            val line = publicTypes().firstOrNull { it.contains("net/plumt/pdf/$name ") || it.contains("net/plumt/pdf/$name:") }
            assertTrue("$name 이 공개 인터페이스가 아니다: $line", line != null && line.startsWith("public abstract interface class"))
        }
        val abstracts = publicTypes().filter { it.startsWith("public abstract class") }
        assertTrue("abstract class: $abstracts", abstracts.isEmpty())
    }

    @Test fun `구현 클래스와 내부 패키지가 공개되지 않는다`() {
        val leaked = publicTypes().filter { Regex("""/(Default|Real)[A-Za-z0-9_]*[ :]|Impl[ :]""").containsMatchIn(it) }
        assertTrue("구현 클래스 노출: $leaked", leaked.isEmpty())
        assertTrue("internal 패키지 노출", lines.none { it.contains("net/plumt/pdf/internal/") })
    }

    @Test fun `진입점 인터페이스마다 가짜 구현이 있고 진입점은 공개 생성자가 없다`() {
        assertTrue(publicTypes().any { it.startsWith("public abstract interface class net/plumt/pdf/PdfWriter ") })
        assertTrue(publicTypes().any { it.startsWith("public final class net/plumt/pdf/FakePdfWriter : net/plumt/pdf/PdfWriter ") })
    }

    @Test fun `값 클래스는 공개 생성자가 없다`() {
        for (name in listOf("PdfPageSize", "PdfMargin", "PdfOrientation", "PdfQuality")) {
            val start = lines.indexOfFirst { it.startsWith("public final class net/plumt/pdf/$name {") }
            assertTrue("$name 이 .api 에 없다", start >= 0)
            val body = lines.drop(start + 1).takeWhile { it != "}" }
            assertTrue("$name 에 공개 생성자: $body", body.none { it.contains("fun <init>") })
        }
    }

    private val allowedPrefixes = listOf("java/", "kotlin/", "kotlinx/", "android/", "androidx/", "net/plumt/pdf/")

    private fun foreignTypes(lines: List<String>): List<String> {
        val found = LinkedHashSet<String>()
        for (line in lines) {
            if (line.startsWith("public ") && line.endsWith("{") && line.contains(" class ")) {
                found += line.substringAfter(" class ").substringBefore(" ")
                line.substringAfter(" : ", "").removeSuffix(" {").split(", ").filter { it.isNotEmpty() }.forEach { found += it }
            } else {
                Regex("L([A-Za-z0-9_/$]+);").findAll(line).forEach { found += it.groupValues[1] }
            }
        }
        return found.filter { type -> allowedPrefixes.none { type.startsWith(it) } }
    }

    @Test fun `공개 API 의 모든 타입은 플랫폼·표준 라이브러리·이 SDK 것이다`() {
        val foreign = foreignTypes(lines)
        assertTrue(".api 에 허용 목록 밖 타입이 보인다: $foreign", foreign.isEmpty())
    }

    @Test fun `허용 목록 검사는 다른 벤더 타입을 잡는다`() {
        val synthetic = listOf(
            "public final class net/plumt/pdf/Thing : okhttp3/Callback {",
            "\tpublic fun <init> (Lcom/example/Config;Lorg/vendor/Client;)V",
            "}",
        )
        assertEquals(listOf("okhttp3/Callback", "com/example/Config", "org/vendor/Client"), foreignTypes(synthetic))
    }
}
