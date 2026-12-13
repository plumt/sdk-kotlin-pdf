package net.plumt.pdf.internal

import net.plumt.pdf.PdfMargin
import net.plumt.pdf.PdfOrientation
import net.plumt.pdf.PdfPageSize
import net.plumt.pdf.PdfQuality
import net.plumt.pdf.PdfSettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * 어떤 이미지 크기·페이지·여백·방향·dpi 에서도 지켜야 하는 배치 성질을 시드 고정 무작위 수천 건으로 확인한다.
 * 깨지면 이미지가 잘리거나 찌그러지거나 메모리 상한을 넘는다.
 */
class PdfRulesInvariantTest {

    private val random = Random(SEED)

    /** 실제 사진·스캔·파노라마·가늘고 긴 스크린숏을 고루 섞은 한 변. */
    private fun side(): Int = when (random.nextInt(5)) {
        0 -> random.nextInt(1, 64)
        1 -> random.nextInt(64, 5_000)
        2 -> random.nextInt(5_000, 20_000)
        3 -> random.nextInt(20_000, 100_001)
        else -> random.nextInt(1, 1_000_000)
    }

    private fun settings() = PdfSettings(
        pageSize = PdfPageSize.entries.random(random),
        margin = PdfMargin.entries.random(random),
        orientation = PdfOrientation.entries.random(random),
        quality = PdfQuality.entries.random(random),
    )

    @Test(timeout = 10_000)
    fun `배치 사각형은 늘 페이지 안·여백 안에서 가운데이고 한 쪽 여백에 닿는다`() {
        repeat(CASES) {
            val w = side()
            val h = side()
            val settings = settings()
            val plan = PdfRules.plan(settings, w, h)
            val page = plan.page
            val rect = plan.imageRect
            val label = "$w×$h $settings $plan"
            val margin = if (page.widthPt > 2 * settings.margin.pt && page.heightPt > 2 * settings.margin.pt) settings.margin.pt else 0
            assertTrue(label, rect.left >= margin - EPS && rect.top >= margin - EPS)
            assertTrue(label, rect.right <= page.widthPt - margin + EPS && rect.bottom <= page.heightPt - margin + EPS)
            assertEquals(label, rect.left - 0f, page.widthPt - rect.right, CENTER_EPS)
            assertEquals(label, rect.top - 0f, page.heightPt - rect.bottom, CENTER_EPS)
            // contain: 너비나 높이 중 하나는 여백 안을 꽉 채운다
            val fillsWidth = abs(rect.width - (page.widthPt - 2 * margin)) <= FILL_EPS
            val fillsHeight = abs(rect.height - (page.heightPt - 2 * margin)) <= FILL_EPS
            assertTrue(label, fillsWidth || fillsHeight)
        }
    }

    @Test(timeout = 10_000)
    fun `배치 사각형은 이미지 비율을 지킨다`() {
        repeat(CASES) {
            val w = side()
            val h = side()
            val rect = PdfRules.plan(settings(), w, h).imageRect
            // 두 변이 1pt 이상이면 비율 오차는 짧은 변 기준 Float 반올림 안이다
            if (rect.width >= 1f && rect.height >= 1f) {
                val expectedHeight = rect.width.toDouble() * h / w
                assertEquals("$w×$h $rect", expectedHeight, rect.height.toDouble(), max(RATIO_EPS * rect.height, 0.01))
            }
        }
    }

    @Test(timeout = 10_000)
    fun `페이지 크기는 고정 크기면 그 크기나 돌린 크기, 원본 비율이면 긴 변이 842pt 다`() {
        repeat(CASES) {
            val w = side()
            val h = side()
            val settings = settings()
            val page = PdfRules.pageBox(settings, w, h)
            val size = settings.pageSize
            if (size == PdfPageSize.FitImage) {
                assertEquals("$w×$h $settings $page", PdfRules.FIT_LONG_SIDE_PT, max(page.widthPt, page.heightPt))
                assertTrue("$w×$h $settings $page", min(page.widthPt, page.heightPt) >= 1 + 2 * settings.margin.pt)
            } else {
                assertTrue("$page", page == PdfPageBox(size.widthPt, size.heightPt) || page == PdfPageBox(size.heightPt, size.widthPt))
                when (settings.orientation) {
                    PdfOrientation.Portrait -> assertTrue(page.widthPt < page.heightPt)
                    PdfOrientation.Landscape -> assertTrue(page.widthPt > page.heightPt)
                    else -> assertEquals("$w×$h", w > h, page.widthPt > page.heightPt)
                }
            }
        }
    }

    @Test(timeout = 10_000)
    fun `비트맵은 원본보다 크지 않고 상한을 넘지 않으며 비율을 1px 안에서 지킨다`() {
        repeat(CASES) {
            val w = side()
            val h = side()
            val plan = PdfRules.plan(settings(), w, h)
            val size = plan.bitmapSize
            val label = "$w×$h $plan"
            assertTrue(label, size.width in 1..w && size.height in 1..h)
            assertTrue(label, size.pixels <= PdfRules.MAX_PAGE_PIXELS)
            if (size.width > 1 && size.height > 1) {
                // 같은 배율 f 로 w·f, h·f 를 내림한 값이다: [bw/w, (bw+1)/w) 와 [bh/h, (bh+1)/h) 가 겹친다
                val bw = size.width.toLong()
                val bh = size.height.toLong()
                assertTrue(label, bw * h < (bh + 1) * w && bh * w < (bw + 1) * h)
            }
        }
    }

    @Test(timeout = 10_000)
    fun `dpi 를 올리면 비트맵이 작아지지 않는다`() {
        repeat(CASES) {
            val w = side()
            val h = side()
            val rect = PdfRules.plan(settings(), w, h).imageRect
            val low = random.nextInt(1, 600)
            val high = low + random.nextInt(0, 600)
            val a = PdfRules.bitmapSize(rect, low, w, h)
            val b = PdfRules.bitmapSize(rect, high, w, h)
            assertTrue("$w×$h $rect $low→$high $a $b", b.width >= a.width && b.height >= a.height)
        }
    }

    @Test(timeout = 10_000)
    fun `표본화 배율은 2의 거듭제곱이고 결과가 상한 안이며 그 안에서 목표를 가장 덜 깎는다`() {
        repeat(CASES) {
            val w = side()
            val h = side()
            val target = PdfRules.plan(settings(), w, h).bitmapSize
            val sample = PdfRules.sampleSize(w, h, target.width, target.height)
            val label = "$w×$h→$target 표본 $sample"
            assertTrue(label, sample >= 1 && sample and (sample - 1) == 0)
            assertTrue(label, PdfRules.sampledPixels(w, h, sample) <= PdfRules.MAX_PAGE_PIXELS)
            if (sample > 1) {
                val half = sample / 2
                val keepsTarget = w / sample >= target.width && h / sample >= target.height
                // 목표를 지키며 줄였거나, 반으로 덜 줄이면 상한을 넘었다
                assertTrue(label, keepsTarget || PdfRules.sampledPixels(w, h, half) > PdfRules.MAX_PAGE_PIXELS)
            }
            // 한 번 더 줄여도 목표를 지키고 상한 안이면 그만큼 줄였어야 한다
            val more = sample * 2
            assertTrue(label, !(w / more >= target.width && h / more >= target.height))
        }
    }

    private companion object {
        const val SEED = 20_261_208
        const val CASES = 4_000
        const val EPS = 0.01f
        const val CENTER_EPS = 0.01f
        const val FILL_EPS = 0.05f
        const val RATIO_EPS = 1e-4
    }
}
