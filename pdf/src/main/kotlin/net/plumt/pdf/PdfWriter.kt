package net.plumt.pdf

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import net.plumt.pdf.internal.AndroidPageDocument
import net.plumt.pdf.internal.DefaultPdfWriter
import net.plumt.pdf.internal.launchCallback
import java.io.OutputStream

/**
 * 이미지 여러 장으로 PDF 한 파일을 만든다. 이미지 한 장이 페이지 한 장이다.
 *
 * - EXIF 방향대로 세운다. 크기·방향·여백 규칙은 [PdfSettings] 를 따른다.
 * - 페이지 한 장에 넣는 비트맵은 약 400만 화소(ARGB_8888 로 약 16MB)를 넘지 않게 줄이고, 그린 뒤 바로 반납한다. 다만 플랫폼 `PdfDocument` 가
 *   끝난 페이지의 그림 기록을 문서를 닫을 때까지 들고 있어 메모리는 장수에 비례해 늘고 완료 뒤에 돌아온다. 에뮬레이터(API 36)에서
 *   [PdfQuality.High] 로 쟀을 때 장당 약 6.6MB(대부분 네이티브 힙)였고 100장에서 약 680MB 까지 올랐다. 장당 크기는 품질·해상도에 비례한다.
 *   그래서 한 번에 [MAX_IMAGES] 장까지만 받는다. 저사양 기기라면 [PdfQuality] 를 낮추거나 장수를 줄인다.
 * - 예상되는 실패는 던지지 않고 [PdfWriteResult.Failed] 로 돌려준다.
 * - 호출 형태는 `suspend` 함수와 콜백(Java·비코루틴용) 두 가지다. 둘은 같은 내부 로직을 쓴다.
 *
 * 만든 PDF 는 문서를 다 만든 뒤 [output] 에 한꺼번에 쓴다. 그래서 이미지 읽기 실패·취소는 출력에 아무것도 쓰지 않는다.
 */
public interface PdfWriter {
    /**
     * [images] 를 순서대로 한 장씩 페이지로 만들어 [output] 에 PDF 로 쓴다.
     *
     * 지정한 디스패처에서 돌고, 부른 코루틴을 취소하면 다음 페이지 전에 멈춘다. 취소는 [kotlinx.coroutines.CancellationException] 으로
     * 전파한다. 쓰는 중에 취소되면 [output] 에 쓰다 만 바이트가 남을 수 있으므로, 파일에 쓴다면 결과가 [PdfWriteResult.Written]
     * 이 아닐 때 지우는 것은 호출자 몫이다.
     *
     * @param images 읽을 수 있는 이미지 Uri 목록(`content://`·`file://`). 같은 Uri 를 여러 번 넣으면 페이지마다 따로 읽는다.
     *   [MAX_IMAGES] 장을 넘으면 읽지 않고 [PdfWriteError.TooManyImages] 로 돌려준다
     * @param output PDF 를 쓸 스트림. 닫지 않는다
     * @param settings 페이지 크기·여백·방향·해상도
     * @param onProgress 페이지를 하나 끝낼 때마다 끝낸 페이지 수(1부터)를 넘긴다. 디스패처 스레드에서 불린다
     */
    public suspend fun write(
        images: List<Uri>,
        output: OutputStream,
        settings: PdfSettings = PdfSettings(),
        onProgress: (Int) -> Unit = {},
    ): PdfWriteResult

    /**
     * [write] 의 콜백 형태. 작업은 생성 때 정한 디스패처에서 돌고, 진행률과 결과는 메인 스레드에서 [callback] 으로 온다.
     * 돌려받은 핸들로 취소하면 이후 콜백을 부르지 않는다(출력에 쓰다 만 바이트가 남을 수 있는 점은 [write] 와 같다).
     * 화면이 사라질 때 취소한다.
     */
    public fun write(
        images: List<Uri>,
        output: OutputStream,
        settings: PdfSettings,
        callback: PdfWriteCallback,
    ): PdfWriteHandle {
        // 호출자가 반환 직후 목록을 고쳐도 영향이 없도록 지금 복사한다
        val snapshot = images.toList()
        return launchCallback(callback) { progress -> write(snapshot, output, settings, progress) }
    }

    /** 기본 설정([PdfSettings])으로 [write] 의 콜백 형태를 부른다. */
    public fun write(images: List<Uri>, output: OutputStream, callback: PdfWriteCallback): PdfWriteHandle =
        write(images, output, PdfSettings(), callback)

    public companion object {
        /** 한 번에 받는 이미지 수의 상한. */
        public const val MAX_IMAGES: Int = 100

        /**
         * @param dispatcher 디코딩·그리기·쓰기를 돌릴 곳. 기본 [Dispatchers.IO]
         */
        @JvmStatic
        @JvmOverloads
        public fun create(context: Context, dispatcher: CoroutineDispatcher = Dispatchers.IO): PdfWriter =
            DefaultPdfWriter(context.applicationContext.contentResolver, dispatcher, ::AndroidPageDocument)
    }
}
