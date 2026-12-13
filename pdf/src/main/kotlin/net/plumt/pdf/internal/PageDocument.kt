package net.plumt.pdf.internal

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/** 페이지를 쌓아 PDF 로 쓰는 문서. 기본은 [AndroidPageDocument], 테스트는 가짜로 바꾼다. */
internal interface PageDocument {
    /** [number](1부터) 페이지를 [plan] 크기로 열고 비트맵을 그릴 자리에 그린 뒤 닫는다. */
    fun add(number: Int, plan: PdfPagePlan, bitmap: Bitmap)

    fun writeTo(output: OutputStream)

    fun close()
}

/** `android.graphics.pdf.PdfDocument` 위의 [PageDocument]. 페이지 좌표 단위는 pt 다. */
internal class AndroidPageDocument : PageDocument {
    private val document = PdfDocument()

    override fun add(number: Int, plan: PdfPagePlan, bitmap: Bitmap) {
        val page = document.startPage(PdfDocument.PageInfo.Builder(plan.page.widthPt, plan.page.heightPt, number).create())
        val rect = plan.imageRect
        page.canvas.drawBitmap(bitmap, null, RectF(rect.left, rect.top, rect.right, rect.bottom), DrawPaint)
        document.finishPage(page)
    }

    override fun writeTo(output: OutputStream) = document.writeTo(output)

    override fun close() = document.close()

    private companion object {
        val DrawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    }
}
