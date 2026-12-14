package net.plumt.pdf.internal

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import net.plumt.pdf.PdfMargin
import net.plumt.pdf.PdfOrientation
import net.plumt.pdf.PdfPageSize
import net.plumt.pdf.PdfQuality
import net.plumt.pdf.PdfSettings
import net.plumt.pdf.PdfWriteError
import net.plumt.pdf.PdfWriteResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.math.abs

/**
 * 만들기: 이미지 읽기 실패·거대한 머리말·메모리 부족·중간 실패·취소 시점·쓰기 실패·EXIF 8방향·진행률·문서 해제.
 * 어느 것도 예외로 새지 않고 값이 된다. `PdfDocument` 는 Robolectric 에서 만들 수 없어 가짜 문서로 바꾼다(실제 PDF 바이트는 실기기 검증).
 * 취소·진행 시점은 테스트 디스패처로 돌려 실제 스레드·시계에 기대지 않는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
// 기본(LEGACY) 그림자는 아무 바이트나 그림으로 읽는다 — 실제 디코더·행렬 변환으로 본다
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultPdfWriterTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** 고정된 예외를 던지는 이미지 제공자. 실제 기기에서는 바인더가 같은 예외를 옮긴다. */
    class ThrowingProvider : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = when (uri.lastPathSegment) {
            "revoked" -> throw SecurityException("permission revoked")
            "unknown" -> throw IllegalArgumentException("Unknown URL")
            "deleted" -> throw FileNotFoundException("deleted")
            "oom" -> throw OutOfMemoryError("decode")
            else -> null
        }
    }

    private class Recorded(val number: Int, val plan: PdfPagePlan, val width: Int, val height: Int, val colors: List<Int>)

    /** 받은 페이지를 기록하는 가짜 문서. 비트맵은 add 뒤 반납되므로 크기·색을 그때 읽어 둔다. */
    private inner class FakeDocument(
        val onAdd: (Int) -> Unit = {},
        val onWrite: (OutputStream) -> Unit = { it.write(FAKE_PDF) },
    ) : PageDocument {
        val pages = mutableListOf<Recorded>()
        var closed = false

        override fun add(number: Int, plan: PdfPagePlan, bitmap: Bitmap) {
            onAdd(number)
            val w = bitmap.width
            val h = bitmap.height
            // 위·아래·왼쪽·오른쪽 4분점 색
            val colors = listOf(bitmap.getPixel(w / 2, h / 4), bitmap.getPixel(w / 2, h * 3 / 4), bitmap.getPixel(w / 4, h / 2), bitmap.getPixel(w * 3 / 4, h / 2))
            pages += Recorded(number, plan, w, h, colors)
        }

        override fun writeTo(output: OutputStream) = onWrite(output)

        override fun close() {
            closed = true
        }
    }

    private fun TestScope.writer(document: FakeDocument) =
        DefaultPdfWriter(context.contentResolver, StandardTestDispatcher(testScheduler)) { document }

    @Before
    fun setUp() {
        Robolectric.buildContentProvider(ThrowingProvider::class.java).create(PROVIDER)
    }

    private fun png(name: String, width: Int, height: Int, color: Int = Color.RED): Uri {
        val file = File(context.cacheDir, name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file)
    }

    private fun file(name: String, bytes: ByteArray): Uri = Uri.fromFile(File(context.cacheDir, name).apply { writeBytes(bytes) })

    @Test
    fun `이미지가 없으면 만들지 않고 출력에 쓰지 않는다`() = runTest {
        val out = ByteArrayOutputStream()
        val document = FakeDocument()
        assertEquals(PdfWriteResult.Failed(PdfWriteError.NoImages), writer(document).write(emptyList(), out, PdfSettings()))
        assertEquals(0, out.size())
    }

    @Test
    fun `이미지마다 한 페이지를 쓰고 진행률을 알리고 문서를 닫는다`() = runTest {
        val progress = mutableListOf<Int>()
        val out = ByteArrayOutputStream()
        val document = FakeDocument()
        val result = writer(document).write(listOf(png("a.png", 400, 300), png("b.png", 300, 400)), out, PdfSettings()) {
            progress += it
        }
        assertEquals(PdfWriteResult.Written(2), result)
        assertEquals(listOf(1, 2), progress)
        // 가로로 긴 첫 장은 가로 A4, 세로로 긴 둘째 장은 세로 A4
        assertEquals(listOf(1 to PdfPageBox(842, 595), 2 to PdfPageBox(595, 842)), document.pages.map { it.number to it.plan.page })
        assertArrayEquals(FAKE_PDF, out.toByteArray())
        assertTrue(document.closed)
    }

    @Test
    fun `큰 이미지는 페이지 해상도로 줄여 넣는다`() = runTest {
        val document = FakeDocument()
        writer(document).write(listOf(png("big.png", 3000, 3000)), ByteArrayOutputStream(), PdfSettings(margin = PdfMargin.None, quality = PdfQuality.Low))
        // 595pt 정사각형 자리 x 100dpi / 72 = 826px
        assertEquals(826, document.pages.single().width)
    }

    @Test
    fun `읽을 수 없는 이미지 Uri 는 예외 없이 몇 번째인지 알리고 출력에 쓰지 않는다`() = runTest {
        val broken = listOf(
            Uri.EMPTY,
            Uri.parse("content://"),
            Uri.parse("content://no.such.provider/1"),
            Uri.parse("content://$PROVIDER/revoked"),
            Uri.parse("content://$PROVIDER/unknown"),
            Uri.parse("content://$PROVIDER/deleted"),
            Uri.parse("content://$PROVIDER/null"),
            Uri.parse("file:///no/such/file.png"),
            Uri.parse("http://example.com/a.png"),
            file("empty.png", ByteArray(0)),
            file("text.png", "not an image".toByteArray()),
            file("garbage.png", PNG_SIGNATURE + ByteArray(64) { it.toByte() }),
        )
        for (uri in broken) {
            val document = FakeDocument()
            val out = ByteArrayOutputStream()
            val result = writer(document).write(listOf(png("ok.png", 8, 8), uri), out, PdfSettings())
            assertEquals("Uri '$uri'", PdfWriteResult.Failed(PdfWriteError.UnreadableImage(1)), result)
            assertTrue(document.closed)
            assertEquals(0, out.size())
        }
    }

    @Test
    fun `거대한 크기를 말하는 머리말과 디코딩 메모리 부족은 값으로 끝난다`() = runTest {
        val huge = file("huge.png", pngHeader(60_000, 60_000))
        val maxInt = file("maxint.png", pngHeader(Int.MAX_VALUE, 1))
        for (uri in listOf(huge, maxInt)) {
            val result = writer(FakeDocument()).write(listOf(uri), ByteArrayOutputStream(), PdfSettings())
            assertTrue("$uri -> $result", result is PdfWriteResult.Failed)
        }
        val oom = writer(FakeDocument()).write(listOf(png("a.png", 8, 8), Uri.parse("content://$PROVIDER/oom")), ByteArrayOutputStream(), PdfSettings())
        assertEquals(PdfWriteResult.Failed(PdfWriteError.ImageTooLarge(1)), oom)
    }

    @Test
    fun `페이지에 그리다 메모리가 모자라면 그 순번의 너무 큰 이미지로 알린다`() = runTest {
        val document = FakeDocument(onAdd = { if (it == 2) throw OutOfMemoryError("draw") })
        val out = ByteArrayOutputStream()
        val result = writer(document).write(listOf(png("a.png", 8, 8), png("b.png", 8, 8)), out, PdfSettings())
        assertEquals(PdfWriteResult.Failed(PdfWriteError.ImageTooLarge(1)), result)
        assertTrue(document.closed)
        assertEquals(0, out.size())
    }

    @Test
    fun `중간 이미지가 실패하면 전체를 멈추고 진행률은 그 앞까지다`() = runTest {
        // 정책: 건너뛰지 않는다. 몇 쪽인지 알려 호출자가 빼고 다시 만든다
        val progress = mutableListOf<Int>()
        val document = FakeDocument()
        val images = listOf(png("a.png", 8, 8), png("b.png", 8, 8), Uri.parse("content://$PROVIDER/revoked"), png("d.png", 8, 8))
        val result = writer(document).write(images, ByteArrayOutputStream(), PdfSettings()) { progress += it }
        assertEquals(PdfWriteResult.Failed(PdfWriteError.UnreadableImage(2)), result)
        assertEquals(listOf(1, 2), progress)
        assertEquals(2, document.pages.size)
    }

    @Test
    fun `1장과 상한 경계 - 100장까지 쓰고 101장은 읽지 않고 실패한다`() = runTest {
        val over = writer(FakeDocument()).write(List(101) { Uri.parse("content://never/read") }, ByteArrayOutputStream(), PdfSettings())
        assertEquals(PdfWriteResult.Failed(PdfWriteError.TooManyImages(100)), over)
        for (count in listOf(1, 100)) {
            val image = png("p.png", 4, 4)
            val document = FakeDocument()
            val progress = mutableListOf<Int>()
            val result = writer(document).write(List(count) { image }, ByteArrayOutputStream(), PdfSettings()) { progress += it }
            assertEquals("$count", PdfWriteResult.Written(count), result)
            assertEquals((1..count).toList(), document.pages.map { it.number })
            assertEquals((1..count).toList(), progress)
        }
    }

    @Test
    fun `어느 시점에 취소해도 문서를 닫고 예외는 취소로 전파된다`() = runTest {
        val images = listOf(png("a.png", 8, 8), png("b.png", 8, 8), png("c.png", 8, 8))
        // 라벨, 쓰기 전에 끝나는지(출력이 비어야 한다)
        val points = listOf("첫 장" to true, "중간" to true, "마지막 장 뒤" to true, "쓰는 중" to false)
        for ((label, beforeWrite) in points) {
            lateinit var job: Job
            val document = when (label) {
                "첫 장" -> FakeDocument(onAdd = { if (it == 1) job.cancel() })
                "중간" -> FakeDocument(onAdd = { if (it == 2) job.cancel() })
                "마지막 장 뒤" -> FakeDocument(onAdd = { if (it == 3) job.cancel() })
                else -> FakeDocument(onWrite = { it.write(FAKE_PDF); job.cancel() })
            }
            val out = ByteArrayOutputStream()
            job = launch(start = CoroutineStart.LAZY) { writer(document).write(images, out, PdfSettings()) }
            job.start()
            job.join()
            assertTrue(label, job.isCancelled)
            assertTrue(label, document.closed)
            if (beforeWrite) assertEquals(label, 0, out.size())
        }
    }

    @Test
    fun `출력 쓰기 실패·디스크 가득은 OutputFailed 값이고 문서를 닫는다`() = runTest {
        val document = FakeDocument(onWrite = { throw IOException("ENOSPC (No space left on device)") })
        val result = writer(document).write(listOf(png("a.png", 8, 8)), ByteArrayOutputStream(), PdfSettings())
        assertEquals(PdfWriteResult.Failed(PdfWriteError.OutputFailed), result)
        assertTrue(document.closed)
    }

    @Test
    fun `출력 스트림은 닫지 않는다`() = runTest {
        var closed = false
        val out = object : ByteArrayOutputStream() {
            override fun close() {
                closed = true
            }
        }
        writer(FakeDocument()).write(listOf(png("a.png", 8, 8)), out, PdfSettings())
        assertTrue(!closed)
        assertEquals(FAKE_PDF.size, out.size())
    }

    @Test
    fun `호출 뒤 원본 목록을 고쳐도 호출 때의 목록으로 만든다`() = runTest {
        val images = mutableListOf(png("a.png", 8, 8), png("b.png", 8, 8))
        val document = FakeDocument()
        val deferred = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { writer(document).write(images, ByteArrayOutputStream(), PdfSettings()) }
        // 호출은 withContext 에서 멈춰 있다 — 이때 목록을 바꾼다
        images.clear()
        images += png("c.png", 8, 8)
        assertEquals(PdfWriteResult.Written(2), deferred.await())
        assertEquals(2, document.pages.size)
    }

    @Test
    fun `고정 크기와 원본 비율 페이지는 설정대로 계획한다`() = runTest {
        val document = FakeDocument()
        val settings = PdfSettings(PdfPageSize.Letter, PdfMargin.Normal, PdfOrientation.Landscape, PdfQuality.High)
        writer(document).write(listOf(png("a.png", 300, 400)), ByteArrayOutputStream(), settings)
        assertEquals(PdfPageBox(792, 612), document.pages.single().plan.page)
        val fit = FakeDocument()
        writer(fit).write(listOf(png("b.png", 400, 300)), ByteArrayOutputStream(), PdfSettings(PdfPageSize.FitImage, PdfMargin.None))
        assertEquals(PdfPageBox(842, 632), fit.pages.single().plan.page)
    }

    @Test
    fun `EXIF 8방향 모두 세운 크기로 계획하고 회전·뒤집기 결과가 일관된다`() = runTest {
        // 저장 픽셀 3000×1000, 왼쪽 절반 빨강·오른쪽 절반 파랑
        val stored = Bitmap.createBitmap(3000, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
            Canvas(this).drawRect(0f, 0f, 1500f, 1000f, Paint().apply { color = Color.RED })
        }
        // 기대 4분점 색(위·아래·왼쪽·오른쪽). 90도 계열은 세운 그림이 1000×3000 세로다
        val expected = mapOf(
            ExifInterface.ORIENTATION_NORMAL to listOf(null, null, RED, BLUE),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to listOf(null, null, BLUE, RED),
            ExifInterface.ORIENTATION_ROTATE_180 to listOf(null, null, BLUE, RED),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to listOf(null, null, RED, BLUE),
            ExifInterface.ORIENTATION_TRANSPOSE to listOf(RED, BLUE, null, null),
            ExifInterface.ORIENTATION_ROTATE_90 to listOf(RED, BLUE, null, null),
            ExifInterface.ORIENTATION_TRANSVERSE to listOf(BLUE, RED, null, null),
            ExifInterface.ORIENTATION_ROTATE_270 to listOf(BLUE, RED, null, null),
        )
        for ((orientation, colors) in expected) {
            val jpeg = File(context.cacheDir, "exif$orientation.jpg")
            jpeg.outputStream().use { stored.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            ExifInterface(jpeg.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
            val document = FakeDocument()
            val result = writer(document).write(listOf(Uri.fromFile(jpeg)), ByteArrayOutputStream(), PdfSettings())
            assertTrue("방향 $orientation → $result", result is PdfWriteResult.Written)
            val page = document.pages.single()
            val swaps = orientation >= ExifInterface.ORIENTATION_TRANSPOSE
            val upright = if (swaps) 1000 to 3000 else 3000 to 1000
            assertEquals("방향 $orientation", PdfRules.plan(PdfSettings(), upright.first, upright.second), page.plan)
            assertEquals("방향 $orientation", if (swaps) PdfPageBox(595, 842) else PdfPageBox(842, 595), page.plan.page)
            // 비트맵은 계획 크기에서 행렬 반올림 1px 안이다
            assertTrue("방향 $orientation ${page.width}×${page.height} ${page.plan.bitmapSize}", abs(page.width - page.plan.bitmapSize.width) <= 1)
            assertTrue("방향 $orientation ${page.width}×${page.height} ${page.plan.bitmapSize}", abs(page.height - page.plan.bitmapSize.height) <= 1)
            colors.forEachIndexed { i, color ->
                if (color != null) assertEquals("방향 $orientation 4분점 $i", color, dominant(page.colors[i]))
            }
        }
    }

    @Test
    fun `이미지는 계획 크기로 줄여 넣고 원본보다 키우지 않는다`() = runTest {
        val document = FakeDocument()
        writer(document).write(listOf(png("big.png", 4000, 3000), png("small.png", 40, 30)), ByteArrayOutputStream(), PdfSettings())
        val (big, small) = document.pages
        assertTrue(abs(big.width - big.plan.bitmapSize.width) <= 1)
        assertNotEquals(4000, big.width)
        assertEquals(40 to 30, small.width to small.height)
    }

    private fun dominant(color: Int): String = if (Color.red(color) > Color.blue(color)) RED else BLUE

    /** IHDR 까지만 있는 PNG. 크기는 말하지만 그림 데이터가 없다. */
    private fun pngHeader(width: Int, height: Int): ByteArray {
        val ihdr = ByteBuffer.allocate(IHDR_LENGTH).putInt(width).putInt(height).put(8).put(6).put(0).put(0).put(0).array()
        val type = "IHDR".toByteArray()
        val crc = CRC32().apply { update(type); update(ihdr) }.value.toInt()
        return ByteArrayOutputStream().apply {
            write(PNG_SIGNATURE)
            write(ByteBuffer.allocate(4).putInt(IHDR_LENGTH).array())
            write(type)
            write(ihdr)
            write(ByteBuffer.allocate(4).putInt(crc).array())
        }.toByteArray()
    }

    private companion object {
        const val PROVIDER = "pdf.test.images"
        const val IHDR_LENGTH = 13
        const val RED = "빨강"
        const val BLUE = "파랑"
        val FAKE_PDF = "%PDF-fake".toByteArray()
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
