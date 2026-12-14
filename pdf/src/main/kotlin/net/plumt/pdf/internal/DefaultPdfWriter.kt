package net.plumt.pdf.internal

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.plumt.pdf.PdfSettings
import net.plumt.pdf.PdfWriteError
import net.plumt.pdf.PdfWriteResult
import net.plumt.pdf.PdfWriter
import java.io.IOException
import java.io.OutputStream

/** `PdfDocument` 로 이미지 PDF 를 만든다. 문서를 다 만든 뒤 출력에 한꺼번에 쓴다. */
internal class DefaultPdfWriter(
    private val contentResolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher,
    private val newDocument: () -> PageDocument,
) : PdfWriter {

    override suspend fun write(
        images: List<Uri>,
        output: OutputStream,
        settings: PdfSettings,
        onProgress: (Int) -> Unit,
    ): PdfWriteResult {
        // 호출자가 나중에 목록을 고쳐도 영향이 없도록 진입 때 복사한다
        val snapshot = images.toList()
        return run(snapshot, output, settings, onProgress)
    }

    private suspend fun run(
        images: List<Uri>,
        output: OutputStream,
        settings: PdfSettings,
        onProgress: (Int) -> Unit,
    ): PdfWriteResult = withContext(dispatcher) {
        if (images.isEmpty()) return@withContext PdfWriteResult.Failed(PdfWriteError.NoImages)
        if (images.size > PdfWriter.MAX_IMAGES) return@withContext PdfWriteResult.Failed(PdfWriteError.TooManyImages(PdfWriter.MAX_IMAGES))
        val document = newDocument()
        try {
            images.forEachIndexed { index, uri ->
                ensureActive()
                addPage(document, index, uri, settings)?.let { return@withContext PdfWriteResult.Failed(it) }
                onProgress(index + 1)
            }
            ensureActive()
            document.writeTo(output)
            // 쓰는 동안 취소됐으면 여기서 멈춘다. 취소된 withContext 는 결과를 버린다
            ensureActive()
            PdfWriteResult.Written(images.size)
        } catch (_: IOException) {
            // OK(값으로 변환): 저장 공간 부족·쓰기 실패는 호출자가 안내한다
            PdfWriteResult.Failed(PdfWriteError.OutputFailed)
        } finally {
            document.close()
        }
    }

    /** 이미지 한 장을 페이지로 더한다. 실패는 값으로 돌려준다. */
    private fun addPage(document: PageDocument, index: Int, uri: Uri, settings: PdfSettings): PdfWriteError? =
        when (val page = decodePage(uri, settings)) {
            is PageImage.Ready -> try {
                page.use { document.add(index + 1, it.plan, it.bitmap) }
                null
            } catch (_: OutOfMemoryError) {
                // OK(값으로 변환): 페이지에 그리다 메모리가 모자랐다 — 디코딩 실패와 같은 안내다
                PdfWriteError.ImageTooLarge(index)
            }
            PageImage.Unreadable -> PdfWriteError.UnreadableImage(index)
            PageImage.TooLarge -> PdfWriteError.ImageTooLarge(index)
        }

    /** 크기·방향을 먼저 읽고, 페이지 해상도에 맞춰 표본화 디코딩한 뒤 방향과 마지막 축소를 한 번에 한다. */
    private fun decodePage(uri: Uri, settings: PdfSettings): PageImage = try {
        val source = readSource(uri)
        if (source == null) {
            PageImage.Unreadable
        } else {
            val plan = PdfRules.plan(settings, source.width, source.height)
            val options = BitmapFactory.Options().apply {
                inSampleSize = PdfRules.sampleSize(source.width, source.height, plan.bitmapSize.width, plan.bitmapSize.height)
            }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?.let { PageImage.Ready(fit(it, source.orientation, plan), plan) }
                ?: PageImage.Unreadable
        }
    } catch (_: SecurityException) {
        // OK(값으로 변환): 읽기 권한이 끝난 이미지 — 몇 번째인지 호출자가 안내한다
        PageImage.Unreadable
    } catch (_: IOException) {
        // OK(값으로 변환): 지워진 원본(FileNotFoundException)·읽기 실패
        PageImage.Unreadable
    } catch (_: IllegalArgumentException) {
        // OK(값으로 변환): 제공자가 모르는 Uri("Unknown URL") — 지워진 원본과 같게 본다
        PageImage.Unreadable
    } catch (_: OutOfMemoryError) {
        // OK(값으로 변환): 상한을 둬도 기기 메모리가 모자랄 수 있다 — 앱을 죽이지 않고 알린다
        PageImage.TooLarge
    }

    /** 디코딩 없이 읽은 크기와 EXIF 방향. 크기는 방향대로 세운 값이다. 이미지가 아니면 null. */
    private fun readSource(uri: Uri): SourceImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val orientation = contentResolver.openInputStream(uri)?.use { ExifOrientation.read(it) } ?: ExifInterface.ORIENTATION_NORMAL
        val swaps = ExifOrientation.swapsAxes(orientation)
        return SourceImage(
            width = if (swaps) bounds.outHeight else bounds.outWidth,
            height = if (swaps) bounds.outWidth else bounds.outHeight,
            orientation = orientation,
        )
    }

    private class SourceImage(val width: Int, val height: Int, val orientation: Int)

    /** EXIF 방향대로 세우고 계획한 크기로 줄인 비트맵. 바뀌었으면 [decoded] 는 반납한다. */
    private fun fit(decoded: Bitmap, orientation: Int, plan: PdfPagePlan): Bitmap {
        val matrix = ExifOrientation.matrix(orientation) ?: Matrix()
        val swaps = ExifOrientation.swapsAxes(orientation)
        val uprightWidth = if (swaps) decoded.height else decoded.width
        val uprightHeight = if (swaps) decoded.width else decoded.height
        // 계획 크기는 두 변을 각각 내림한 값이다. 큰 쪽 배율을 따라야 두 변 모두 계획에서 1px 안에 든다
        val scale = maxOf(plan.bitmapSize.width.toFloat() / uprightWidth, plan.bitmapSize.height.toFloat() / uprightHeight)
        if (scale < 1f) matrix.postScale(scale, scale)
        if (matrix.isIdentity) return decoded
        val fitted = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (fitted !== decoded) decoded.recycle()
        return fitted
    }

    private sealed interface PageImage {
        class Ready(val bitmap: Bitmap, val plan: PdfPagePlan) : PageImage {
            inline fun use(block: (Ready) -> Unit) {
                try {
                    block(this)
                } finally {
                    bitmap.recycle()
                }
            }
        }

        data object Unreadable : PageImage
        data object TooLarge : PageImage
    }
}
