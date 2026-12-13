package net.plumt.pdf.internal

import net.plumt.pdf.PdfMargin
import net.plumt.pdf.PdfOrientation
import net.plumt.pdf.PdfPageSize
import net.plumt.pdf.PdfQuality
import net.plumt.pdf.PdfSettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 정답 고정표. 2026-12-08 에 손으로 계산한 값이다(계산식을 주석에 남긴다). 로직을 고쳐 이 표가 깨지면
 * 사용자가 받는 PDF 의 페이지 크기·배치·해상도가 바뀐 것이다 — 의도한 변경이면 이 표와 docs/DESIGN.md 를 같이 고친다.
 */
class PdfRulesGoldenTest {

    private val photo = 4000 to 3000

    @Test
    fun `A4 여백 36pt 에 4000×3000 사진은 가로 A4 에 697점33×523 으로 놓인다`() {
        val settings = PdfSettings(PdfPageSize.A4, PdfMargin.Normal, PdfOrientation.Auto, PdfQuality.Medium)
        val plan = PdfRules.plan(settings, photo.first, photo.second)
        // 가로로 긴 사진 → 가로 A4 842×595. 여백 안 770×523
        assertEquals(PdfPageBox(842, 595), plan.page)
        // 배율 = min(770/4000 = 0.1925, 523/3000 = 0.174333) = 0.174333 → 4000×0.174333 = 697.333 × 523
        // 왼쪽 = (842 − 697.333)/2 = 72.333, 위 = (595 − 523)/2 = 36
        assertEquals(72.333f, plan.imageRect.left, 0.01f)
        assertEquals(36f, plan.imageRect.top, 0.01f)
        assertEquals(769.667f, plan.imageRect.right, 0.01f)
        assertEquals(559f, plan.imageRect.bottom, 0.01f)
    }

    @Test
    fun `같은 자리의 dpi 별 비트맵 픽셀 수`() {
        // 원본 1px 당 pt = 523/3000. 배율 = 523/3000 × dpi/72
        val cases = listOf(
            // 100dpi: 0.242130 → 4000×0.242130 = 968.52, 3000×0.242130 = 726.39
            PdfQuality.Low to PixelSize(968, 726),
            // 150dpi: 0.363194 → 1452.78, 1089.58
            PdfQuality.Medium to PixelSize(1452, 1089),
            // 200dpi: 0.484259 → 1937.04, 1452.78 (2,812,524 픽셀 < 상한 4,000,000)
            PdfQuality.High to PixelSize(1937, 1452),
        )
        for ((quality, expected) in cases) {
            val plan = PdfRules.plan(PdfSettings(PdfPageSize.A4, PdfMargin.Normal, quality = quality), photo.first, photo.second)
            assertEquals(quality.name, expected, plan.bitmapSize)
        }
    }

    @Test
    fun `디코딩 표본화 배율`() {
        // 968×726: 4000/4 = 1000 ≥ 968, 3000/4 = 750 ≥ 726, /8 = 500 < 968 → 4
        assertEquals(4, PdfRules.sampleSize(4000, 3000, 968, 726))
        // 1452×1089: /2 = 2000×1500 은 목표 이상, /4 = 1000 < 1452 → 2 (300만 픽셀 ≤ 상한)
        assertEquals(2, PdfRules.sampleSize(4000, 3000, 1452, 1089))
        assertEquals(2, PdfRules.sampleSize(4000, 3000, 1937, 1452))
        // 목표 2070×1552 는 /2 = 2000 < 2070 이라 목표만 보면 1(1200만 픽셀)이지만 상한 400만에 걸려 2(300만)
        assertEquals(2, PdfRules.sampleSize(4000, 3000, 2070, 1552))
    }

    @Test
    fun `4800만 화소 사진은 상한에 맞춰 줄이고 디코딩도 상한 안에서 한다`() {
        // 8000×6000, 원본 비율 페이지·여백 0·200dpi: 페이지 842 × (6000×842/8000 = 631.5 → 632)
        val plan = PdfRules.plan(PdfSettings(PdfPageSize.FitImage, PdfMargin.None, quality = PdfQuality.High), 8000, 6000)
        assertEquals(PdfPageBox(842, 632), plan.page)
        // 자리 842×631.5, 배율 842/8000 × 200/72 = 0.292361 → 2339×1754 = 410만 픽셀 > 400만
        // 상한으로 줄이면 w×h = 4,000,000, h = 0.75w → w = √(5,333,333) = 2309.40, h = 1732.05
        assertEquals(PixelSize(2309, 1732), plan.bitmapSize)
        // 표본화: /2 = 4000×3000 은 목표 이상이지만 1200만 픽셀 > 상한 → /4 = 2000×1500(300만)
        assertEquals(4, PdfRules.sampleSize(8000, 6000, 2309, 1732))
    }

    @Test
    fun `이미지 비율 페이지는 긴 변이 842pt 다`() {
        val fit = PdfSettings(pageSize = PdfPageSize.FitImage, margin = PdfMargin.Normal)
        // 내용 긴 변 770, 짧은 변 3000×770/4000 = 577.5 → 578, 여백 72 를 더한다
        assertEquals(PdfPageBox(842, 650), PdfRules.pageBox(fit, 4000, 3000))
        // 여백 0: 3000×842/4000 = 631.5 → 632
        assertEquals(PdfPageBox(842, 632), PdfRules.pageBox(PdfSettings(pageSize = PdfPageSize.FitImage, margin = PdfMargin.None), 4000, 3000))
        // 정사각형 여백 18: 806 + 36 = 842
        assertEquals(PdfPageBox(842, 842), PdfRules.pageBox(PdfSettings(pageSize = PdfPageSize.FitImage, margin = PdfMargin.Narrow), 500, 500))
    }

    @Test
    fun `레터 가로 여백 18pt 에 정사각형은 576pt 로 가운데 놓인다`() {
        val plan = PdfRules.plan(PdfSettings(PdfPageSize.Letter, PdfMargin.Narrow, PdfOrientation.Landscape), 1000, 1000)
        assertEquals(PdfPageBox(792, 612), plan.page)
        // 여백 안 756×576 → 576×576, 왼쪽 (792 − 576)/2 = 108
        with(plan.imageRect) {
            assertEquals(108f, left, 0.01f)
            assertEquals(18f, top, 0.01f)
            assertEquals(684f, right, 0.01f)
            assertEquals(594f, bottom, 0.01f)
        }
    }

    @Test
    fun `A4 너비 정사각형의 dpi 별 픽셀`() {
        val rect = PdfRules.imageRect(PdfPageBox(595, 842), 0, 3000, 3000)
        // 595 × dpi / 72: 100 → 826.39, 150 → 1239.58, 200 → 1652.78
        assertEquals(PixelSize(826, 826), PdfRules.bitmapSize(rect, 100, 3000, 3000))
        assertEquals(PixelSize(1239, 1239), PdfRules.bitmapSize(rect, 150, 3000, 3000))
        assertEquals(PixelSize(1652, 1652), PdfRules.bitmapSize(rect, 200, 3000, 3000))
    }

    @Test
    fun `상한 상수`() {
        assertEquals(4_000_000L, PdfRules.MAX_PAGE_PIXELS)
    }
}
