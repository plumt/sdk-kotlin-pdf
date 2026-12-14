package net.plumt.pdf

import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.io.OutputStream

/**
 * 시험용 PDF 작성기. 이미지를 읽지 않고 [pdfBytes] 를 그대로 출력에 쓴다. 앱 단위 테스트가 [PdfWriter] 를 넣는 자리에 쓴다.
 *
 * 진짜 작성기처럼 이미지가 없으면 [PdfWriteError.NoImages] 를 돌려주고, 이미지마다 [PdfWriter.write] 의 `onProgress` 를 1부터 부른다. 장수 상한과 취소도 진짜 작성기와 같게 반영한다.
 * [failure] 를 정하면 쓰기 전에 그 실패를 [PdfWriteResult.Failed] 로 돌려준다.
 *
 * @param pdfBytes 출력에 쓸 바이트
 */
public class FakePdfWriter(
    private val pdfBytes: ByteArray = "%PDF-1.4\n%%EOF\n".toByteArray(Charsets.ISO_8859_1),
) : PdfWriter {

    private val imageLists = ArrayList<List<Uri>>()
    private val settingsList = ArrayList<PdfSettings>()

    /** 다음 [write] 가 돌려줄 실패. null 이면 성공한다. */
    @Volatile
    public var failure: PdfWriteError? = null

    /** 성공한 [write] 호출마다 받은 이미지 목록. */
    public val writtenImages: List<List<Uri>> @Synchronized get() = imageLists.toList()

    /** 성공한 [write] 호출마다 받은 설정. */
    public val writtenSettings: List<PdfSettings> @Synchronized get() = settingsList.toList()

    override suspend fun write(
        images: List<Uri>,
        output: OutputStream,
        settings: PdfSettings,
        onProgress: (Int) -> Unit,
    ): PdfWriteResult {
        val images = images.toList()
        if (images.isEmpty()) return PdfWriteResult.Failed(PdfWriteError.NoImages)
        if (images.size > PdfWriter.MAX_IMAGES) return PdfWriteResult.Failed(PdfWriteError.TooManyImages(PdfWriter.MAX_IMAGES))
        failure?.let { return PdfWriteResult.Failed(it) }
        images.indices.forEach {
            // 진짜 작성기처럼 페이지 사이에서 취소를 반영한다
            currentCoroutineContext().ensureActive()
            onProgress(it + 1)
        }
        currentCoroutineContext().ensureActive()
        try {
            output.write(pdfBytes)
        } catch (_: IOException) {
            // 진짜 작성기와 같게 출력 쓰기 실패는 값으로 돌려준다
            return PdfWriteResult.Failed(PdfWriteError.OutputFailed)
        }
        record(images, settings)
        return PdfWriteResult.Written(images.size)
    }

    @Synchronized
    private fun record(images: List<Uri>, settings: PdfSettings) {
        imageLists += images.toList()
        settingsList += settings
    }
}
