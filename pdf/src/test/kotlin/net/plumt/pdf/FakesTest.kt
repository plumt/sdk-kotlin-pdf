package net.plumt.pdf

import android.net.Uri
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FakesTest {

    private val images = listOf(Uri.parse("content://x/1"), Uri.parse("content://x/2"))

    @Test
    fun `가짜 작성기는 바이트를 쓰고 진행률을 알리고 호출을 기록한다`() = runTest {
        val fake = FakePdfWriter("PDF".toByteArray())
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        val settings = PdfSettings(PdfPageSize.Letter)
        val result = fake.write(images, out, settings) { progress += it }
        assertEquals(PdfWriteResult.Written(2), result)
        assertArrayEquals("PDF".toByteArray(), out.toByteArray())
        assertEquals(listOf(1, 2), progress)
        assertEquals(listOf(images), fake.writtenImages)
        assertEquals(listOf(settings), fake.writtenSettings)
    }

    @Test
    fun `가짜 작성기도 이미지가 없으면 실패하고 failure 를 정하면 쓰지 않는다`() = runTest {
        val fake = FakePdfWriter()
        val out = ByteArrayOutputStream()
        assertEquals(PdfWriteResult.Failed(PdfWriteError.NoImages), fake.write(emptyList(), out))
        fake.failure = PdfWriteError.UnreadableImage(1)
        assertEquals(PdfWriteResult.Failed(PdfWriteError.UnreadableImage(1)), fake.write(images, out))
        assertEquals(0, out.size())
        assertTrue(fake.writtenImages.isEmpty())
    }

    @Test
    fun `가짜 작성기도 출력 쓰기 실패를 값으로 돌려준다`() = runTest {
        val broken = object : OutputStream() {
            override fun write(b: Int) = throw IOException("full")
        }
        assertEquals(PdfWriteResult.Failed(PdfWriteError.OutputFailed), FakePdfWriter().write(images, broken))
    }

    @Test
    fun `결과 타입의 같음과 문자열`() {
        assertEquals(PdfWriteResult.Written(3), PdfWriteResult.Written(3))
        assertEquals(PdfWriteResult.Written(3).hashCode(), PdfWriteResult.Written(3).hashCode())
        assertEquals(PdfWriteResult.Failed(PdfWriteError.ImageTooLarge(2)), PdfWriteResult.Failed(PdfWriteError.ImageTooLarge(2)))
        assertEquals(PdfWriteResult.Failed(PdfWriteError.ImageTooLarge(2)).hashCode(), PdfWriteResult.Failed(PdfWriteError.ImageTooLarge(2)).hashCode())
        assertEquals(PdfWriteError.UnreadableImage(1).hashCode(), PdfWriteError.UnreadableImage(1).hashCode())
        assertTrue(PdfWriteError.UnreadableImage(1) != PdfWriteError.ImageTooLarge(1))
        assertEquals("Written(pageCount=3)", PdfWriteResult.Written(3).toString())
        assertEquals("Failed(error=UnreadableImage(index=1))", PdfWriteResult.Failed(PdfWriteError.UnreadableImage(1)).toString())
        assertEquals("ImageTooLarge(index=0)", PdfWriteError.ImageTooLarge(0).toString())
    }

    @Test
    fun `설정과 값 클래스의 같음·문자열·열거`() {
        assertEquals(PdfSettings(), PdfSettings())
        assertEquals(PdfSettings().hashCode(), PdfSettings().hashCode())
        assertTrue(PdfSettings() != PdfSettings(quality = PdfQuality.High))
        assertEquals("PdfSettings(pageSize=A4, margin=Narrow, orientation=Auto, quality=Medium)", PdfSettings().toString())
        assertEquals(listOf("A4", "Letter", "FitImage"), PdfPageSize.entries.map { it.name })
        assertEquals(listOf("None", "Narrow", "Normal"), PdfMargin.entries.map { it.name })
        assertEquals(listOf("Auto", "Portrait", "Landscape"), PdfOrientation.entries.map { it.name })
        assertEquals(listOf("Low", "Medium", "High"), PdfQuality.entries.map { it.name })
        assertEquals(PdfMargin.Normal.hashCode(), PdfMargin.Normal.hashCode())
        assertEquals("Landscape", PdfOrientation.Landscape.toString())
    }
}
