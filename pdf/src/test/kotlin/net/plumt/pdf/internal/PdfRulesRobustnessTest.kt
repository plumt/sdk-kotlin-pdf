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
import kotlin.random.Random

/**
 * 어떤 크기·설정·시각을 넣어도 규칙이 죽거나 멈추지 않는다. 이미지 크기는 디코더 머리말이 주는 값이라
 * 0·1·Int 끝·아주 가늘고 긴 값이 그대로 들어올 수 있다.
 */
class PdfRulesRobustnessTest {

    private val sides = listOf(Int.MIN_VALUE, -1, 0, 1, 2, 3, 100, 4000, 100_000, 1 shl 30, Int.MAX_VALUE)

    private val allSettings = PdfPageSize.entries.flatMap { size ->
        PdfMargin.entries.flatMap { margin ->
            PdfOrientation.entries.flatMap { orientation ->
                PdfQuality.entries.map { quality -> PdfSettings(size, margin, orientation, quality) }
            }
        }
    }

    private fun assertSane(plan: PdfPagePlan, label: String) {
        assertTrue("$label 페이지 ${plan.page}", plan.page.widthPt >= 1 && plan.page.heightPt >= 1)
        with(plan.imageRect) { assertFalse("$label 자리 $this", left.isNaN() || top.isNaN() || right.isNaN() || bottom.isNaN()) }
        assertTrue("$label 비트맵 ${plan.bitmapSize}", plan.bitmapSize.width >= 1 && plan.bitmapSize.height >= 1)
        assertTrue("$label 픽셀 ${plan.bitmapSize}", plan.bitmapSize.pixels <= PdfRules.MAX_PAGE_PIXELS)
    }

    @Test(timeout = 10_000)
    fun `0×0·1×1·1×100000·Int 끝 크기 이미지를 모든 설정으로 계획해도 예외가 없다`() {
        for (w in sides) for (h in sides) for (settings in allSettings) {
            val plan = PdfRules.plan(settings, w, h)
            assertSane(plan, "$w×$h $settings")
            val sample = PdfRules.sampleSize(w, h, plan.bitmapSize.width, plan.bitmapSize.height)
            assertTrue("$w×$h 표본 $sample", sample >= 1 && sample and (sample - 1) == 0)
        }
    }

    @Test(timeout = 10_000)
    fun `아주 가늘고 긴 이미지도 긴 변 해상도를 지킨다`() {
        // 예전에는 짧은 변 자리가 Float 에서 0 이 돼 1×Int 끝 이미지가 1×1 비트맵이 됐다
        val tall = PdfRules.plan(PdfSettings(), 1, Int.MAX_VALUE)
        assertTrue("세로 ${tall.bitmapSize}", tall.bitmapSize.height > 1_000)
        val wide = PdfRules.plan(PdfSettings(orientation = PdfOrientation.Landscape), Int.MAX_VALUE, 1)
        assertTrue("가로 ${wide.bitmapSize}", wide.bitmapSize.width > 1_000)
    }

    @Test(timeout = 10_000)
    fun `이상한 자리·dpi·상한에도 비트맵 크기는 1 이상이다`() {
        val rects = listOf(
            PdfRect(0f, 0f, 0f, 0f), PdfRect(10f, 10f, 0f, 0f), PdfRect(0f, 0f, Float.NaN, 10f),
            PdfRect(0f, 0f, Float.POSITIVE_INFINITY, 10f), PdfRect(0f, 0f, Float.MAX_VALUE, Float.MAX_VALUE),
        )
        val dpis = listOf(Int.MIN_VALUE, -1, 0, 1, 72, Int.MAX_VALUE)
        val maxes = listOf(-1L, 0L, 1L, PdfRules.MAX_PAGE_PIXELS, Long.MAX_VALUE)
        val cases = rects.flatMap { rect -> dpis.flatMap { dpi -> maxes.map { max -> Triple(rect, dpi, max) } } }
        for ((rect, dpi, max) in cases) {
            val size = PdfRules.bitmapSize(rect, dpi, 4000, 3000, max)
            assertTrue("$rect $dpi $max $size", size.width in 1..4000 && size.height in 1..3000)
            assertTrue("$rect $dpi $max $size", max < 1 || size.pixels <= max)
        }
    }

    @Test(timeout = 10_000)
    fun `표본화 배율은 Int 끝에서도 넘치지 않고 끝난다`() {
        val pairs = sides.flatMap { a -> sides.map { b -> a to b } }
        for ((w, h) in pairs) for ((tw, th) in pairs) {
            val sample = PdfRules.sampleSize(w, h, tw, th)
            assertTrue("$w×$h→$tw×$th $sample", sample >= 1 && sample and (sample - 1) == 0)
        }
    }

    @Test(timeout = 10_000)
    fun `무작위 크기·설정 1만 건도 예외 없이 계획한다`() {
        val random = Random(SEED)
        repeat(10_000) {
            val w = randomSide(random)
            val h = randomSide(random)
            val settings = allSettings[random.nextInt(allSettings.size)]
            assertSane(PdfRules.plan(settings, w, h), "$w×$h $settings")
        }
    }

    private fun randomSide(random: Random): Int = when (random.nextInt(4)) {
        0 -> random.nextInt(-2, 10)
        1 -> random.nextInt(1, 20_000)
        2 -> random.nextInt(1, 200_000)
        else -> random.nextInt()
    }

    private companion object {
        const val SEED = 20_261_208
    }
}
