package net.plumt.pdf.internal

import net.plumt.pdf.PdfMargin
import net.plumt.pdf.PdfOrientation
import net.plumt.pdf.PdfPageSize
import net.plumt.pdf.PdfQuality
import net.plumt.pdf.PdfSettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfRulesTest {

    @Test
    fun `A4 세로 이미지는 세로 페이지다`() {
        assertEquals(PdfPageBox(595, 842), PdfRules.pageBox(PdfSettings(), 3000, 4000))
    }

    @Test
    fun `자동 방향은 가로로 긴 이미지만 가로 페이지로 돌린다`() {
        assertEquals(PdfPageBox(842, 595), PdfRules.pageBox(PdfSettings(), 4000, 3000))
        assertEquals(PdfPageBox(595, 842), PdfRules.pageBox(PdfSettings(), 3000, 3000))
    }

    @Test
    fun `방향을 고정하면 이미지 모양을 따르지 않는다`() {
        val portrait = PdfSettings(pageSize = PdfPageSize.Letter, orientation = PdfOrientation.Portrait)
        val landscape = PdfSettings(pageSize = PdfPageSize.Letter, orientation = PdfOrientation.Landscape)
        assertEquals(PdfPageBox(612, 792), PdfRules.pageBox(portrait, 4000, 3000))
        assertEquals(PdfPageBox(792, 612), PdfRules.pageBox(landscape, 3000, 4000))
    }

    @Test
    fun `원본 비율 페이지는 긴 변이 A4 긴 변이고 여백을 더한다`() {
        val settings = PdfSettings(pageSize = PdfPageSize.FitImage, margin = PdfMargin.Normal)
        // 내용 긴 변 = 842 - 72 = 770, 짧은 변 = 770 * 3 / 4 = 577.5 → 578
        assertEquals(PdfPageBox(578 + 72, 842), PdfRules.pageBox(settings, 3000, 4000))
        assertEquals(PdfPageBox(842, 842), PdfRules.pageBox(settings, 10, 10))
    }

    @Test
    fun `크기를 모르는 이미지는 A4 세로로 본다`() {
        assertEquals(PdfPageBox(595, 842), PdfRules.pageBox(PdfSettings(pageSize = PdfPageSize.FitImage), 0, 10))
        assertEquals(PdfPageBox(595, 842), PdfRules.pageBox(PdfSettings(), -1, 10))
    }

    @Test
    fun `이미지 자리는 여백 안에서 비율을 지켜 가운데 맞춘다`() {
        val rect = PdfRules.imageRect(PdfPageBox(595, 842), marginPt = 18, imageWidth = 1000, imageHeight = 1000)
        // 가용 559×806, 정사각형이라 559×559, 위아래로 (842-559)/2 = 141.5
        assertEquals(PdfRect(18f, 141.5f, 577f, 700.5f), rect)
    }

    @Test
    fun `세로로 긴 이미지는 높이를 채우고 좌우를 남긴다`() {
        val rect = PdfRules.imageRect(PdfPageBox(842, 595), marginPt = 0, imageWidth = 100, imageHeight = 200)
        assertEquals(595f, rect.height, 0.001f)
        assertEquals(297.5f, rect.width, 0.001f)
        assertEquals((842 - 297.5f) / 2, rect.left, 0.001f)
    }

    @Test
    fun `여백이 페이지보다 크면 여백을 무시한다`() {
        val rect = PdfRules.imageRect(PdfPageBox(50, 50), marginPt = 36, imageWidth = 10, imageHeight = 10)
        assertEquals(PdfRect(0f, 0f, 50f, 50f), rect)
    }

    @Test
    fun `크기를 모르는 이미지의 자리는 비어 있다`() {
        assertEquals(PdfRect(0f, 0f, 0f, 0f), PdfRules.imageRect(PdfPageBox(595, 842), 18, 0, 0))
    }

    @Test
    fun `비트맵은 그릴 자리를 dpi 로 채우는 크기다`() {
        // 너비 72pt × 150dpi / 72 = 150px
        val size = PdfRules.bitmapSize(PdfRect(0f, 0f, 72f, 144f), dpi = 150, imageWidth = 1000, imageHeight = 2000)
        assertEquals(PixelSize(150, 300), size)
    }

    @Test
    fun `원본보다 크게 늘리지 않는다`() {
        val size = PdfRules.bitmapSize(PdfRect(0f, 0f, 595f, 842f), dpi = 200, imageWidth = 100, imageHeight = 141)
        assertEquals(PixelSize(100, 141), size)
    }

    @Test
    fun `픽셀 수 상한을 넘으면 비율을 지켜 줄인다`() {
        val size = PdfRules.bitmapSize(PdfRect(0f, 0f, 595f, 842f), 600, 8000, 8000, maxPixels = 1_000_000)
        assertEquals(PixelSize(1000, 1000), size)
        assertTrue(PdfRules.bitmapSize(PdfRect(0f, 0f, 842f, 842f), 600, 20000, 20000).pixels <= PdfRules.MAX_PAGE_PIXELS)
    }

    @Test
    fun `비트맵 크기는 1 이상이다`() {
        assertEquals(PixelSize(1, 1), PdfRules.bitmapSize(PdfRect(0f, 0f, 0f, 0f), 150, 100, 100))
        assertEquals(PixelSize(1, 1), PdfRules.bitmapSize(PdfRect(0f, 0f, 10f, 10f), 150, 0, 100))
    }

    @Test
    fun `계획은 크기와 자리와 비트맵을 함께 낸다`() {
        val plan = PdfRules.plan(PdfSettings(margin = PdfMargin.None, quality = PdfQuality.Low), 4000, 3000)
        assertEquals(PdfPageBox(842, 595), plan.page)
        // 842×631.5 가 595 높이에 맞아 793.33×595, 100dpi 로 1101.85px
        assertEquals(1101, plan.bitmapSize.width)
        assertEquals(826, plan.bitmapSize.height)
    }

    @Test
    fun `표본화 배율은 두 변 모두 목표 이상으로 남는 가장 큰 2의 거듭제곱이다`() {
        assertEquals(4, PdfRules.sampleSize(4000, 3000, 1000, 750))
        assertEquals(2, PdfRules.sampleSize(4000, 3000, 1001, 750))
        assertEquals(1, PdfRules.sampleSize(1000, 1000, 1000, 1000))
        assertEquals(1, PdfRules.sampleSize(0, 1000, 10, 10))
        assertEquals(1, PdfRules.sampleSize(1000, 1000, 0, 10))
    }
}
