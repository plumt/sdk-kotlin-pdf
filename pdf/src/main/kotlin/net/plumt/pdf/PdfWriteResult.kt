package net.plumt.pdf

/**
 * [PdfWriter.write] 의 결과. 예상되는 실패(읽을 수 없는 이미지·메모리 부족·출력 쓰기 실패)는 던지지 않고 [Failed] 로 돌려준다.
 * 틀린 인자는 던지지 않고, 코루틴 취소는 그대로 전파한다. 반드시 결과를 확인한다 — 버리면 실패가 성공처럼 보인다.
 */
public sealed interface PdfWriteResult {
    /**
     * PDF 를 출력에 다 썼다.
     *
     * @property pageCount 쓴 페이지 수(넘긴 이미지 수와 같다)
     */
    public class Written(public val pageCount: Int) : PdfWriteResult {
        override fun equals(other: Any?): Boolean = other is Written && pageCount == other.pageCount
        override fun hashCode(): Int = pageCount
        override fun toString(): String = "Written(pageCount=$pageCount)"
    }

    /**
     * 만들지 못했다. 출력에는 아무것도 쓰지 않았거나, [PdfWriteError.OutputFailed] 면 쓰다 만 바이트가 있을 수 있다.
     *
     * @property error 실패 이유
     */
    public class Failed(public val error: PdfWriteError) : PdfWriteResult {
        override fun equals(other: Any?): Boolean = other is Failed && error == other.error
        override fun hashCode(): Int = error.hashCode()
        override fun toString(): String = "Failed(error=$error)"
    }
}

/** PDF 만들기 실패 이유. 예외 대신 값으로 돌려준다. */
public sealed interface PdfWriteError {
    /** 넘긴 이미지가 없다. */
    public data object NoImages : PdfWriteError

    /**
     * 이미지가 [PdfWriter.MAX_IMAGES] 장을 넘는다. 아무것도 읽거나 쓰지 않는다.
     *
     * @property limit 허용하는 최대 장수
     */
    public class TooManyImages(public val limit: Int) : PdfWriteError {
        override fun equals(other: Any?): Boolean = other is TooManyImages && limit == other.limit
        override fun hashCode(): Int = limit
        override fun toString(): String = "TooManyImages(limit=$limit)"
    }

    /**
     * 이미지를 읽지 못했다 — 지워졌거나 읽기 권한이 끝났거나 이미지가 아니다.
     *
     * @property index 넘긴 목록에서 몇 번째인지(0부터)
     */
    public class UnreadableImage(public val index: Int) : PdfWriteError {
        override fun equals(other: Any?): Boolean = other is UnreadableImage && index == other.index
        override fun hashCode(): Int = index
        override fun toString(): String = "UnreadableImage(index=$index)"
    }

    /**
     * 이미지를 디코딩하거나 페이지에 그리다 메모리가 모자랐다.
     *
     * @property index 넘긴 목록에서 몇 번째인지(0부터)
     */
    public class ImageTooLarge(public val index: Int) : PdfWriteError {
        override fun equals(other: Any?): Boolean = other is ImageTooLarge && index == other.index
        override fun hashCode(): Int = index
        override fun toString(): String = "ImageTooLarge(index=$index)"
    }

    /** 출력 스트림에 쓰지 못했다(저장 공간 부족 등). 출력에 쓰다 만 바이트가 남을 수 있다. */
    public data object OutputFailed : PdfWriteError
}
