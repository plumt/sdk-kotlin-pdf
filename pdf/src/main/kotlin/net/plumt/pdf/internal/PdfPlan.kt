package net.plumt.pdf.internal

/** 페이지 크기(pt). */
internal data class PdfPageBox(val widthPt: Int, val heightPt: Int)

/** 페이지 안의 사각형(pt). */
internal data class PdfRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** 픽셀 크기. */
internal data class PixelSize(val width: Int, val height: Int) {
    val pixels: Long get() = width.toLong() * height
}

/**
 * 이미지 한 장을 페이지 한 장으로 만드는 계획.
 *
 * @property page 페이지 크기
 * @property imageRect 이미지를 그릴 자리. 여백 안에서 비율을 지켜 가운데 맞춘다
 * @property bitmapSize 페이지에 넣을 비트맵 크기. 원본보다 크게 늘리지 않는다
 */
internal data class PdfPagePlan(
    val page: PdfPageBox,
    val imageRect: PdfRect,
    val bitmapSize: PixelSize,
)
