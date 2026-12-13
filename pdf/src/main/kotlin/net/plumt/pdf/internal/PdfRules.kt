package net.plumt.pdf.internal

import net.plumt.pdf.PdfOrientation
import net.plumt.pdf.PdfPageSize
import net.plumt.pdf.PdfSettings

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 페이지 크기·배치·축소 배율 규칙. 안드로이드 API 를 모른다. */
internal object PdfRules {

    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842

    /** 1인치 = 72pt. dpi 를 pt 당 픽셀로 바꿀 때 나눈다. */
    const val POINTS_PER_INCH = 72

    /** 원본 비율 페이지의 긴 변(pt). A4 긴 변과 같다. */
    const val FIT_LONG_SIDE_PT = A4_HEIGHT_PT

    /** 페이지 한 장에 넣는 비트맵 한 장의 최대 픽셀 수. ARGB_8888 로 약 16MB. */
    const val MAX_PAGE_PIXELS = 4_000_000L

    /**
     * 페이지 크기. 고정 크기는 방향을 반영하고, 원본 비율은 이미지와 여백으로 정한다.
     * 이미지 크기가 0 이하면 고정 크기는 세로, 원본 비율은 A4 세로로 본다.
     */
    fun pageBox(settings: PdfSettings, imageWidth: Int, imageHeight: Int): PdfPageBox =
        if (settings.pageSize == PdfPageSize.FitImage) {
            fitBox(settings.margin.pt, imageWidth, imageHeight)
        } else {
            fixedBox(settings, imageWidth, imageHeight)
        }

    private fun fitBox(margin: Int, imageWidth: Int, imageHeight: Int): PdfPageBox {
        if (imageWidth <= 0 || imageHeight <= 0) return PdfPageBox(A4_WIDTH_PT, A4_HEIGHT_PT)
        val content = (FIT_LONG_SIDE_PT - 2 * margin).coerceAtLeast(1)
        val scale = content.toDouble() / max(imageWidth, imageHeight)
        return PdfPageBox(
            widthPt = (imageWidth * scale).roundToInt().coerceAtLeast(1) + 2 * margin,
            heightPt = (imageHeight * scale).roundToInt().coerceAtLeast(1) + 2 * margin,
        )
    }

    private fun fixedBox(settings: PdfSettings, imageWidth: Int, imageHeight: Int): PdfPageBox {
        val size = settings.pageSize
        val landscape = when (settings.orientation) {
            PdfOrientation.Portrait -> false
            PdfOrientation.Landscape -> true
            // Auto — 가로로 긴 이미지만 가로 페이지
            else -> imageHeight > 0 && imageWidth > imageHeight
        }
        return if (landscape) PdfPageBox(size.heightPt, size.widthPt) else PdfPageBox(size.widthPt, size.heightPt)
    }

    /**
     * 여백 안에서 비율을 지켜 가운데 맞춘(contain) 이미지 자리.
     * 여백이 페이지보다 크면 여백을 무시하고 페이지 전체를 쓴다. 이미지 크기가 0 이하면 빈 사각형.
     */
    fun imageRect(page: PdfPageBox, marginPt: Int, imageWidth: Int, imageHeight: Int): PdfRect {
        if (imageWidth <= 0 || imageHeight <= 0) return PdfRect(0f, 0f, 0f, 0f)
        val margin = if (page.widthPt > 2 * marginPt && page.heightPt > 2 * marginPt) marginPt else 0
        val availableWidth = (page.widthPt - 2 * margin).toFloat()
        val availableHeight = (page.heightPt - 2 * margin).toFloat()
        val scale = min(availableWidth / imageWidth, availableHeight / imageHeight)
        val width = imageWidth * scale
        val height = imageHeight * scale
        val left = (page.widthPt - width) / 2f
        val top = (page.heightPt - height) / 2f
        return PdfRect(left, top, left + width, top + height)
    }

    /**
     * 페이지에 넣을 비트맵 크기. 그릴 자리를 [dpi] 로 채우는 크기지만 원본보다 크게 늘리지 않고,
     * 픽셀 수는 [maxPixels] 를 넘지 않게 비율을 지켜 줄인다. 각 변은 1 이상이다.
     * 배율은 자리의 두 변 중 원본 대비 큰 쪽으로 구한다 — 아주 가늘고 긴 이미지는 짧은 변 자리가 Float 에서 0 이 된다.
     */
    fun bitmapSize(
        rect: PdfRect,
        dpi: Int,
        imageWidth: Int,
        imageHeight: Int,
        maxPixels: Long = MAX_PAGE_PIXELS,
    ): PixelSize {
        if (imageWidth <= 0 || imageHeight <= 0) return PixelSize(1, 1)
        val pointsPerPixel = max(rect.width.toDouble() / imageWidth, rect.height.toDouble() / imageHeight)
        val wanted = pointsPerPixel * dpi / POINTS_PER_INCH
        // NaN·음수(이상한 자리·dpi)는 가장 작은 크기로 본다
        var factor = if (wanted > 0.0) min(1.0, wanted) else 0.0
        val area = imageWidth.toDouble() * imageHeight * factor * factor
        if (area > maxPixels) factor *= sqrt(maxPixels / area)
        return bounded(imageWidth * factor, imageHeight * factor, maxPixels)
    }

    /** 이미지 한 장의 페이지 계획. 이미지 크기는 EXIF 방향을 반영해 세운 크기다. */
    fun plan(settings: PdfSettings, imageWidth: Int, imageHeight: Int): PdfPagePlan {
        val page = pageBox(settings, imageWidth, imageHeight)
        val rect = imageRect(page, settings.margin.pt, imageWidth, imageHeight)
        return PdfPagePlan(page, rect, bitmapSize(rect, settings.quality.dpi, imageWidth, imageHeight))
    }

    /**
     * 디코딩 표본화 배율(2의 거듭제곱). 줄인 결과가 두 변 모두 목표 이상으로 남는 가장 큰 값이되,
     * 줄인 결과의 픽셀 수가 [maxPixels] 를 넘으면 넘지 않을 때까지 더 줄인다(이때는 목표보다 조금 작다).
     * 마지막 축소는 비트맵 변환이 한다. 크기가 0 이하면 1.
     */
    fun sampleSize(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
        maxPixels: Long = MAX_PAGE_PIXELS,
    ): Int {
        if (minOf(sourceWidth, sourceHeight, targetWidth, targetHeight) <= 0) return 1
        var size = 1
        while (size < MAX_SAMPLE_SIZE && sourceWidth / (size * 2) >= targetWidth && sourceHeight / (size * 2) >= targetHeight) {
            size *= 2
        }
        while (size < MAX_SAMPLE_SIZE && sampledPixels(sourceWidth, sourceHeight, size) > maxPixels) size *= 2
        return size
    }

    /** [size] 로 표본화한 디코딩 결과의 픽셀 수. 디코더마다 올림·내림이 달라 크게(올림) 잡는다. */
    fun sampledPixels(sourceWidth: Int, sourceHeight: Int, size: Int): Long {
        val s = size.toLong().coerceAtLeast(1)
        return ((sourceWidth + s - 1) / s) * ((sourceHeight + s - 1) / s)
    }

    /**
     * 내림한 픽셀 크기. 각 변은 1 이상이고, 한 변을 1 로 올려 픽셀 수가 [maxPixels] 를 넘게 되면
     * 긴 변을 잘라 넘지 않게 한다(아주 가늘고 긴 페이지·이미지). [maxPixels] 가 1 보다 작으면 1×1.
     */
    private fun bounded(width: Double, height: Double, maxPixels: Long): PixelSize {
        // 내림한 한 변. 1 미만·NaN 은 1, Int 를 넘으면 Int 끝
        fun side(value: Double): Int = if (value >= 1.0) floor(min(value, Int.MAX_VALUE.toDouble())).toInt() else 1
        val w = side(width)
        val h = side(height)
        if (w.toLong() * h <= maxPixels) return PixelSize(w, h)
        val cap = maxPixels.coerceAtLeast(1)
        val short = min(w, h).toLong().coerceAtMost(cap)
        val long = (cap / short).coerceAtMost(max(w, h).toLong())
        return if (w >= h) PixelSize(long.toInt(), short.toInt()) else PixelSize(short.toInt(), long.toInt())
    }

    /** 표본화 배율 상한. Int 끝 크기에서도 2배가 넘치지 않는다. */
    private const val MAX_SAMPLE_SIZE = 1 shl 30
}
